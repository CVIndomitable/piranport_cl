package com.piranport.combat;

import com.piranport.PiranPort;
import com.piranport.entity.AircraftEntity;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.registry.ModAttachmentTypes;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 只判定是否属于空中层。阵营、射程、相对玩家的高度由各索敌入口处理。 */
public final class AirTarget {
    private static final TagKey<EntityType<?>> BLACKLIST = tag("air_radar_blacklist");
    private static final TagKey<EntityType<?>> WHITELIST = tag("air_radar_whitelist");

    private AirTarget() {}

    private static TagKey<EntityType<?>> tag(String name) {
        return TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, name));
    }

    private enum Flight { EXCLUDED, DIRECT, CANDIDATE, UNKNOWN }

    private static Flight classify(LivingEntity entity, AirTime time) {
        // 深海舰船跃出水面规避时，脚下至海床的净空不能算作飞行。
        if (entity instanceof AbstractDeepOceanEntity) return Flight.EXCLUDED;
        // 水体和雨水分开判断。落地只暂停对空，不能在这里清掉连续落地计时。
        if (entity.getType().is(BLACKLIST) || entity.isPassenger() || entity.isInWater()
                || entity.isUnderWater() || entity.isInLava()) return Flight.EXCLUDED;
        if (entity.getType().is(WHITELIST) || entity.isFallFlying()
                || entity instanceof FlyingMob || entity instanceof Vex) return Flight.DIRECT;
        if (time != null && time.isCandidate()) return Flight.CANDIDATE;
        if (entity instanceof FlyingAnimal || (entity instanceof Mob mob
                && (mob.getNavigation() instanceof FlyingPathNavigation
                || mob.getMoveControl() instanceof FlyingMoveControl))) return Flight.CANDIDATE;
        return Flight.UNKNOWN;
    }

    private static boolean offGroundAndFlying(LivingEntity entity) {
        if (entity.onGround() || entity instanceof Bat bat && bat.isResting()) return false;
        return !(entity instanceof FlyingAnimal animal) || animal.isFlying();
    }

    public static boolean matches(Entity entity) {
        if (entity instanceof AircraftEntity) return true;
        if (!(entity instanceof LivingEntity living)) return false;
        return matches(living, living.getExistingDataOrNull(ModAttachmentTypes.AIR_TIME.get()));
    }

    static boolean matches(LivingEntity living, AirTime time) {
        return switch (classify(living, time)) {
            case EXCLUDED -> false;
            case DIRECT -> offGroundAndFlying(living);
            case CANDIDATE -> time != null && time.isCandidate()
                    ? time.airborne(living.onGround()) : offGroundAndFlying(living);
            case UNKNOWN -> time != null && time.airborne(living.onGround());
        };
    }

    static double clearance(AABB box, Iterable<VoxelShape> obstacles) {
        return -Shapes.collide(Direction.Axis.Y, box, obstacles, -3);
    }

    /** 计时只在服务端实体 tick 末尾推进一次，多次索敌不会缩短等待时间。 */
    public static void tick(LivingEntity entity) {
        var key = ModAttachmentTypes.AIR_TIME.get();
        var time = entity.getExistingDataOrNull(key);
        Flight flight = classify(entity, time);
        if (flight == Flight.EXCLUDED || flight == Flight.DIRECT) {
            if (time != null) entity.removeData(key);
            return;
        }
        if (flight == Flight.CANDIDATE && (time == null || !time.isCandidate())) {
            time = entity.getData(key);
            time.beginCandidate(offGroundAndFlying(entity));
        }

        boolean grounded = entity.onGround();
        // 已确认在飞的可疑目标可以低飞，只有连续落地才降级，无需检测脚下方块。
        double height = grounded || (time != null && time.flyingCandidate()) ? 0 : measureClearance(entity);
        if (flight == Flight.UNKNOWN && height < 1) {
            if (time != null) entity.removeData(key);
            return;
        }
        if (time == null) time = entity.getData(key);
        time.update(grounded, height);
    }

    private static double measureClearance(LivingEntity entity) {
        AABB box = entity.getBoundingBox();
        AABB below = new AABB(box.minX, box.minY - 3, box.minZ, box.maxX, box.minY, box.maxZ);
        return clearance(box, entity.level().getBlockCollisions(entity, below));
    }
}
