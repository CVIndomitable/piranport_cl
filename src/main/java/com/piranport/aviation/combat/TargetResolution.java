package com.piranport.aviation.combat;

import com.piranport.aviation.FireControlManager;
import com.piranport.combat.CombatTargeting;
import com.piranport.combat.FriendlyFireHelper;
import com.piranport.config.ModEquipmentConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * 攻击策略共用的目标解析骨架。
 *
 * <p>手动火控锁定优先，其次自动索敌；SPREAD 模式取最近目标。敌对判据统一走
 * {@link CombatTargeting#isHostileTarget}，不在各策略里另写一套。
 */
public final class TargetResolution {
    private TargetResolution() {}

    public static boolean isAirborneTarget(Entity entity) {
        // 判定必须覆盖「实际会飞」的四类目标，不能只看 FlyingMob：
        // - 本模组飞机是 Entity，不是 LivingEntity/Mob；
        // - 原版 Phantom/Ghast 继承 FlyingMob，Vex 只继承 Monster；
        // - 原版蜜蜂/鹦鹉/悦灵与女仆模组野生妖精实现 FlyingAnimal（EntityFairy 直接继承 Monster）；
        // - 其他模组的飞行怪通常使用 FlyingPathNavigation，作为最后一道通用兜底。
        // WHY 用导航类型兜底：不同模组没有统一的「会飞」接口，但飞行 AI 基本都要挂飞行导航；
        // 这比按注册名硬编码兼容列表更稳，也不会把地面怪误判为空中目标。
        return entity instanceof com.piranport.entity.AircraftEntity
                || entity instanceof FlyingMob
                || entity instanceof FlyingAnimal
                || entity instanceof Vex
                || (entity instanceof Mob mob && (mob.getNavigation() instanceof FlyingPathNavigation
                        || mob.getMoveControl() instanceof FlyingMoveControl));
    }

    @Nullable
    public static <T extends Entity> T resolveLocked(AircraftAttackContext ctx, Player owner,
                                                      Predicate<Entity> predicate, Class<T> castTo) {
        ServerLevel level = ctx.serverLevel();
        if (level == null) return null;
        List<UUID> locks = FireControlManager.getTargets(owner.getUUID());
        if (locks.isEmpty()) return null;
        if (ctx.attackMode() == com.piranport.component.AircraftAttackMode.SPREAD) {
            return locks.stream()
                    .map(level::getEntity)
                    .filter(entity -> entity != null && entity.isAlive() && predicate.test(entity)
                            && com.piranport.dungeon.instance.DungeonNodeBoundary.sameNode(ctx.self(), entity))
                    .map(castTo::cast)
                    .min(Comparator.comparingDouble(ctx::distanceToEntity))
                    .orElse(null);
        }
        for (UUID uuid : locks) {
            Entity entity = level.getEntity(uuid);
            if (entity != null && entity.isAlive() && predicate.test(entity)
                    && com.piranport.dungeon.instance.DungeonNodeBoundary.sameNode(ctx.self(), entity)) return castTo.cast(entity);
        }
        return null;
    }

    @Nullable
    public static <T extends Entity> T autoSeek(AircraftAttackContext ctx, Class<T> rangeClass,
                                                Predicate<T> predicate, double range) {
        ServerLevel level = ctx.serverLevel();
        if (level == null) return null;
        AABB box = ctx.boundingBox().inflate(range);
        return level.getEntitiesOfClass(rangeClass, box, target -> predicate.test(target)
                        && com.piranport.dungeon.instance.DungeonNodeBoundary.sameNode(ctx.self(), target))
                .stream()
                .min(Comparator.comparingDouble(ctx::distanceToEntitySqr))
                .orElse(null);
    }

    /** 对海/对地攻击目标：手动锁定优先，自动索敌只找敌对地面目标。 */
    @Nullable
    public static LivingEntity resolveGroundTarget(AircraftAttackContext ctx, Player owner) {
        return resolveGroundTarget(ctx, owner, entity -> true);
    }

    /** 对海/对地攻击目标，附加调用方过滤（例如火箭机排除水下单位）。 */
    @Nullable
    public static LivingEntity resolveGroundTarget(AircraftAttackContext ctx, Player owner,
                                                   Predicate<LivingEntity> filter) {
        LivingEntity locked = resolveLocked(ctx, owner,
                entity -> entity instanceof LivingEntity living
                        && !isAirborneTarget(living) && filter.test(living),
                LivingEntity.class);
        if (locked != null) return locked;
        if (!FireControlManager.getTargets(owner.getUUID()).isEmpty()) return null;
        if (ctx.hasEverHadFireControl()) return null;
        return autoSeek(ctx, LivingEntity.class,
                entity -> entity.isAlive() && entity != owner
                        && CombatTargeting.isHostileTarget(owner, entity)
                        && !(entity instanceof Mob mob && mob.isNoAi())
                        && !isAirborneTarget(entity)
                        && filter.test(entity),
                ModEquipmentConfig.AIRCRAFT_AUTONOMOUS_SEEK_RANGE.get());
    }

    /** 战斗机目标：只接受空中目标；手动锁定优先且不受高度限制，自动索敌只找高于玩家的敌对飞机。 */
    @Nullable
    public static Entity resolveFighterTarget(AircraftAttackContext ctx, Player owner) {
        Entity locked = resolveLocked(ctx, owner,
                TargetResolution::isAirborneTarget,
                Entity.class);
        if (locked != null) return locked;
        if (!FireControlManager.getTargets(owner.getUUID()).isEmpty()) return null;
        return autoSeek(ctx, Entity.class,
                entity -> entity.isAlive() && entity != ctx.self()
                        && isAirborneTarget(entity)
                        // 自动索敌只追高于玩家的目标：玩家脚下洞穴/坑里的飞行怪会让战斗机钻地；
                        // 低于或同高度的目标不自动打，但手动火控锁定不受此限制（《航空/24》）。
                        && entity.getY() > owner.getY()
                        && !entity.isAlliedTo(owner)
                        && !FriendlyFireHelper.shouldBlockHit(entity, owner)
                        && (CombatTargeting.isHostileTarget(owner, entity) || entity instanceof FlyingMob),
                ModEquipmentConfig.AIRCRAFT_AUTONOMOUS_SEEK_RANGE.get());
    }

    /** 自主机枪战斗机：争夺制空，包含原版和其他模组的 FlyingMob。 */
    @Nullable
    public static Entity resolveAutonomousFighterTarget(AircraftAttackContext ctx) {
        ServerLevel level = ctx.serverLevel();
        if (level == null) return null;
        AABB box = ctx.boundingBox().inflate(ModEquipmentConfig.AIRCRAFT_AUTONOMOUS_SEEK_RANGE.get());
        return level.getEntitiesOfClass(Entity.class, box,
                        entity -> entity.isAlive() && entity != ctx.self()
                                && (ctx.self() instanceof com.piranport.entity.AircraftEntity aircraft
                                        && aircraft.isFollowerAircraft()
                                        ? entity instanceof com.piranport.entity.AircraftEntity enemy
                                                && enemy.isAutonomous() && !enemy.isFollowerAircraft()
                                        : isAutonomousFighterPrey(entity)))
                .stream()
                .min(Comparator.comparingDouble(ctx::distanceToEntitySqr))
                .orElse(null);
    }

    /**
     * 自主战斗机（深海 GUN 机种）的猎物判定。
     *
     * <p>只争夺制空：玩家所属飞机（有 ownerUUID）与中立生物。
     * 玩家本体不是 {@link Mob}、深海水面舰船是 {@link Enemy}、其他深海自主飞机
     * 的 ownerUUID 为 null，三者都会被排除；这样战斗机既不会去咬舰船，
     * 也不会越过「只打飞机和路人」的边界去打玩家本体。
     *
     * <p>随从舰娘（{@code ShipGirlEntity}）是普通 {@code Mob} 且不是 {@code Enemy}，
     * 但属于玩家阵营，不能被当成中立生物误伤。
     */
    private static boolean isAutonomousFighterPrey(Entity entity) {
        if (entity instanceof com.piranport.entity.AircraftEntity other) {
            // 自主飞机没有 ownerUUID；有主的才是玩家飞机
            return other.isFollowerAircraft() || !other.isAutonomous() && other.getOwnerUUID() != null;
        }
        return entity instanceof Mob mob && !(mob instanceof Enemy) && !mob.isNoAi()
                && !(mob instanceof com.piranport.npc.shipgirl.ShipGirlEntity);
    }
}
