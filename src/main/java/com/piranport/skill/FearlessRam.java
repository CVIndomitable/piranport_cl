package com.piranport.skill;

import com.piranport.combat.FriendlyFireHelper;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.npc.shipgirl.ShipGirlEntity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 无畏撞击只扩大技能的检测范围，不改实体的物理碰撞箱。 */
final class FearlessRam {
    private static final Map<ServerPlayer, Sample> PREVIOUS = new WeakHashMap<>();
    private static final Set<LivingEntity> TELEPORTED = new HashSet<>();
    private static final List<LivingEntity> FAST_TARGETS = new ArrayList<>();
    // 仅是候选查询的分界，不是速度上限。超过此位移的目标可能已穿过并离开查询框。
    private static final double LOCAL_REACH = 2.0;
    private static final double EPSILON = 1.0e-7;

    private FearlessRam() {}

    record Sample(ResourceKey<Level> dimension, long tick, Vec3 position) {
        Vec3 motion(ResourceKey<Level> current, long now, Vec3 end) {
            return dimension.equals(current) && now == tick + 1 ? end.subtract(position) : null;
        }
    }

    static void resetPlayer(ServerPlayer player) {
        PREVIOUS.remove(player);
    }

    static void skipTeleport(LivingEntity entity) {
        TELEPORTED.add(entity);
    }

    static void observe(LivingEntity entity) {
        // 玩家移动包在实体 tick 外处理，xo 已重置。只记录罕见的高速目标，普通生物不分配快照。
        if (entity instanceof ServerPlayer player) {
            Sample previous = PREVIOUS.get(player);
            if (previous != null && outsideLocalReach(player, previous.position.x, previous.position.y, previous.position.z)) {
                FAST_TARGETS.add(player);
            }
        } else if (outsideLocalReach(entity, entity.xo, entity.yo, entity.zo)) {
            FAST_TARGETS.add(entity);
        }
    }

    private static boolean outsideLocalReach(LivingEntity entity, double x, double y, double z) {
        return Math.abs(entity.getX() - x) > LOCAL_REACH || Math.abs(entity.getY() - y) > LOCAL_REACH
                || Math.abs(entity.getZ() - z) > LOCAL_REACH;
    }

    private static Vec3 motion(LivingEntity entity) {
        if (TELEPORTED.contains(entity) || entity.tickCount == 0) return null;
        if (entity instanceof ServerPlayer player) {
            Sample previous = PREVIOUS.get(player);
            return previous == null ? null : previous.motion(player.level().dimension(),
                    player.level().getGameTime(), player.position());
        }
        return entity.position().subtract(entity.xo, entity.yo, entity.zo);
    }

    static void finishTick(List<ServerPlayer> players) {
        // 未附魔的玩家也可能成为下一刻的目标，不能只记录技能持有者。
        for (ServerPlayer player : players) {
            PREVIOUS.put(player, new Sample(player.level().dimension(), player.level().getGameTime(), player.position()));
        }
        FAST_TARGETS.clear();
        TELEPORTED.clear();
    }

    static void clear() {
        PREVIOUS.clear();
        FAST_TARGETS.clear();
        TELEPORTED.clear();
    }

    static boolean hit(LivingEntity user) {
        Vec3 movement = motion(user);
        if (movement == null || !(user.level() instanceof ServerLevel level)) return false;
        var rule = new Rule(ModEquipmentConfig.RAM_CLOSING_SPEED.get(),
                ModEquipmentConfig.RAM_HORIZONTAL_MARGIN.get(), ModEquipmentConfig.RAM_VERTICAL_MARGIN.get());
        AABB box = user.getBoundingBox();
        AABB search = box.expandTowards(movement.scale(-1)).inflate(rule.horizontal + LOCAL_REACH + EPSILON,
                rule.vertical + LOCAL_REACH + EPSILON, rule.horizontal + LOCAL_REACH + EPSILON);
        var targets = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, search));
        for (LivingEntity fast : FAST_TARGETS) {
            if (fast.level() == level && !search.intersects(fast.getBoundingBox())) targets.add(fast);
        }
        boolean hit = false;
        int armor = user.getArmorValue();
        for (LivingEntity target : targets) {
            if (target == user || !target.isAlive() || target.isSpectator()) continue;
            Vec3 otherMotion = motion(target);
            if (otherMotion == null || !rule.contacts(box, movement, target.getBoundingBox(), otherMotion)
                    || !DungeonNodeBoundary.sameNode(user, target) || FriendlyFireHelper.shouldBlockHit(target, user)
                    || user.isAlliedTo(target) || sharesOwner(user, target)) continue;
            var source = user instanceof ServerPlayer player ? user.damageSources().playerAttack(player)
                    : user.damageSources().mobAttack(user);
            hit |= target.hurt(source, armor);
        }
        if (hit) {
            level.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.ANVIL_LAND,
                    SoundSource.PLAYERS, 0.65F, 1.35F);
        }
        return hit;
    }

    private static boolean sharesOwner(LivingEntity attacker, LivingEntity target) {
        if (!(target instanceof ShipGirlEntity follower) || follower.getFollowerOwner() == null
                || !(attacker.level() instanceof ServerLevel level)) return false;
        Entity owner = level.getEntity(follower.getFollowerOwner());
        return owner == attacker || owner != null && attacker.isAlliedTo(owner);
    }

    record Rule(double minSpeed, double horizontal, double vertical) {
        boolean contacts(AABB user, Vec3 movement, AABB target, Vec3 otherMovement) {
            // 固定目标在本刻末的位置，将双方运动化为一个相对线段。方向取刻首，防止穿过后反向。
            Vec3 relative = movement.subtract(otherMovement);
            Vec3 end = user.getCenter();
            Vec3 start = end.subtract(relative);
            Vec3 toward = target.getCenter().subtract(start);
            double distance = Math.hypot(toward.x, toward.z);
            double dot = relative.x * toward.x + relative.z * toward.z;
            if (distance <= EPSILON || dot < (minSpeed - EPSILON) * distance) return false;

            // 将使用者半尺寸并入目标，检测相同时间点的重叠，而非两条轨迹各自包围盒相交。
            AABB contact = target.inflate((user.maxX - user.minX) * 0.5 + horizontal + EPSILON,
                    (user.maxY - user.minY) * 0.5 + vertical + EPSILON,
                    (user.maxZ - user.minZ) * 0.5 + horizontal + EPSILON);
            return contact.contains(start) || contact.contains(end) || contact.clip(start, end).isPresent();
        }
    }
}
