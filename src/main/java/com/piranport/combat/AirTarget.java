package com.piranport.combat;

import com.piranport.PiranPort;
import com.piranport.entity.AircraftEntity;
import com.piranport.npc.deepocean.DeepOceanSubmarineEntity;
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

    private enum Flight { EXCLUDED, FLYING, UNKNOWN }

    private static Flight classify(LivingEntity entity) {
        if (entity.onGround() || entity.isInWater() || entity.isUnderWater() || entity.isInLava()
                || entity.isPassenger() || entity instanceof DeepOceanSubmarineEntity
                || entity.getType().is(BLACKLIST)) return Flight.EXCLUDED;
        // 明确停飞优先于白名单。部分模组的鱼也实现 FlyingAnimal，但始终返回 false。
        if (entity instanceof Bat bat && bat.isResting()) return Flight.EXCLUDED;
        if (entity instanceof FlyingAnimal animal) return animal.isFlying() ? Flight.FLYING : Flight.EXCLUDED;
        if (entity.getType().is(WHITELIST) || entity.isFallFlying() || entity instanceof FlyingMob
                || entity instanceof Vex || (entity instanceof Mob mob
                && (mob.getNavigation() instanceof FlyingPathNavigation
                || mob.getMoveControl() instanceof FlyingMoveControl))) return Flight.FLYING;
        return Flight.UNKNOWN;
    }

    public static boolean matches(Entity entity) {
        if (entity instanceof AircraftEntity) return true;
        if (!(entity instanceof LivingEntity living)) return false;
        return switch (classify(living)) {
            case EXCLUDED -> false;
            case FLYING -> true;
            case UNKNOWN -> {
                var time = living.getExistingDataOrNull(ModAttachmentTypes.AIR_TIME.get());
                yield time != null && time.qualifies();
            }
        };
    }

    static double clearance(AABB box, Iterable<VoxelShape> obstacles) {
        return -Shapes.collide(Direction.Axis.Y, box, obstacles, -3);
    }

    /** 每个未知离地生物每 tick 只测一次净空，避免多名玩家和多枚导弹反复扫描方块。 */
    public static void tick(LivingEntity entity) {
        var key = ModAttachmentTypes.AIR_TIME.get();
        if (classify(entity) != Flight.UNKNOWN) {
            if (entity.hasData(key)) entity.removeData(key);
            return;
        }
        AABB box = entity.getBoundingBox();
        AABB below = new AABB(box.minX, box.minY - 3, box.minZ, box.maxX, box.minY, box.maxZ);
        double clearance = clearance(box, entity.level().getBlockCollisions(entity, below));
        if (clearance < 1) {
            if (entity.hasData(key)) entity.removeData(key);
            return;
        }
        entity.getData(key).tick(clearance);
    }
}
