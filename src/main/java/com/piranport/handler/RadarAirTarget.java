package com.piranport.handler;

import com.piranport.aviation.combat.TargetResolution;
import com.piranport.registry.ModAttachmentTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.phys.AABB;

/** 玩家雷达的空中分层。舰载机由独立扫描处理。 */
public final class RadarAirTarget {
    private static final int MIN_AIR_TICKS = 20;
    private static final double MIN_CLEARANCE = 3.0;

    private RadarAirTarget() {}

    // 两次扫描之间可能已经落地又起跳，必须按实体 tick 记录，不能靠扫描次数推断。
    public static void tick(LivingEntity entity) {
        var key = ModAttachmentTypes.RADAR_AIR_START.get();
        if (!freeOfSupport(entity)) {
            if (entity.hasData(key)) entity.removeData(key);
        } else if (!entity.hasData(key)) {
            entity.setData(key, entity.tickCount);
        }
    }

    private static boolean freeOfSupport(LivingEntity entity) {
        return !entity.onGround() && !entity.isInWater() && !entity.isInLava() && !entity.isPassenger();
    }

    static boolean matches(LivingEntity entity) {
        if (!freeOfSupport(entity)) return false;
        if (entity instanceof Bat bat) return !bat.isResting();
        if (entity instanceof FlyingAnimal animal) return animal.isFlying();
        if (entity.isFallFlying() || TargetResolution.isAirborneTarget(entity)
                || entity instanceof EnderDragon || entity instanceof WitherBoss || entity instanceof Blaze) return true;

        Integer start = entity.getExistingDataOrNull(ModAttachmentTypes.RADAR_AIR_START.get());
        if (!longEnough(start, entity.tickCount)) return false;
        // 仅在扫描持续滞空的普通生物时检查脚下碰撞，兼容台阶和悬空平台。
        return !entity.level().getBlockCollisions(entity, belowFeet(entity.getBoundingBox())).iterator().hasNext();
    }

    static boolean longEnough(Integer start, int now) {
        return start != null && now - start + 1 >= MIN_AIR_TICKS;
    }

    static AABB belowFeet(AABB box) {
        return new AABB(box.minX, box.minY - MIN_CLEARANCE, box.minZ, box.maxX, box.minY, box.maxZ);
    }
}
