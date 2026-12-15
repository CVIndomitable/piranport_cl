package com.piranport.npc.ai;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 直接给定航速的水面移动绕过了原版寻路，需要同时更新船体朝向。 */
public final class ShipMovement {
    private ShipMovement() {}

    public static void setHorizontalVelocity(LivingEntity ship, Vec3 velocity) {
        ship.setDeltaMovement(velocity.x, ship.getDeltaMovement().y, velocity.z);
        faceMovement(ship);
    }

    public static void faceMovement(LivingEntity ship) {
        Vec3 velocity = ship.getDeltaMovement();
        // 停船或仅有上下浮动时保持原航向。头部继续由注视目标控制，允许侧视。
        if (velocity.horizontalDistanceSqr() < 1.0E-8) return;
        float yaw = yawToward(velocity.x, velocity.z);
        ship.setYRot(yaw);
        ship.setYBodyRot(yaw);
    }

    public static float yawToward(double x, double z) {
        return (float) Math.toDegrees(Math.atan2(-x, z));
    }
}
