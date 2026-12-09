package com.piranport.npc.ai;

import com.piranport.config.ModCommonConfig;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.npc.deepocean.DeepOceanSubmarineEntity;
import net.minecraft.world.phys.Vec3;

/** Shared horizontal acceleration and braking for deep-ocean ship steering. */
public final class DeepOceanMovementPhysics {
    private DeepOceanMovementPhysics() {}

    public static Vec3 approachVelocity(Vec3 current, Vec3 desired,
                                        double acceleration, double deceleration) {
        Vec3 currentHorizontal = new Vec3(current.x, 0, current.z);
        Vec3 desiredHorizontal = new Vec3(desired.x, 0, desired.z);
        Vec3 difference = desiredHorizontal.subtract(currentHorizontal);
        double distance = difference.length();
        if (distance < 1.0E-6) return desiredHorizontal;

        boolean hasCurrentMotion = currentHorizontal.lengthSqr() > 1.0E-6;
        boolean braking = desiredHorizontal.lengthSqr() < currentHorizontal.lengthSqr()
                || hasCurrentMotion && currentHorizontal.dot(desiredHorizontal) <= 0.0;
        double step = Math.max(0.0, braking ? deceleration : acceleration);
        if (distance <= step) return desiredHorizontal;
        return currentHorizontal.add(difference.scale(step / distance));
    }

    public static void steer(AbstractDeepOceanEntity ship, Vec3 desiredHorizontalVelocity) {
        Vec3 current = ship.getDeltaMovement();
        double acceleration = accelerationFor(ship);
        double deceleration = decelerationFor(ship);
        Vec3 horizontal = approachVelocity(current, desiredHorizontalVelocity, acceleration, deceleration);
        ship.setDeltaMovement(horizontal.x, current.y, horizontal.z);
    }

    private static double accelerationFor(AbstractDeepOceanEntity ship) {
        if (ship instanceof DeepOceanSubmarineEntity) {
            return ModCommonConfig.DEEP_OCEAN_SUBMARINE_ACCELERATION.get();
        }
        if (ship.getBbWidth() <= 1.5) return ModCommonConfig.DEEP_OCEAN_SMALL_ACCELERATION.get();
        if (ship.getBbWidth() <= 1.8) return ModCommonConfig.DEEP_OCEAN_MEDIUM_ACCELERATION.get();
        return ModCommonConfig.DEEP_OCEAN_LARGE_ACCELERATION.get();
    }

    private static double decelerationFor(AbstractDeepOceanEntity ship) {
        if (ship instanceof DeepOceanSubmarineEntity) {
            return ModCommonConfig.DEEP_OCEAN_SUBMARINE_DECELERATION.get();
        }
        if (ship.getBbWidth() <= 1.5) return ModCommonConfig.DEEP_OCEAN_SMALL_DECELERATION.get();
        if (ship.getBbWidth() <= 1.8) return ModCommonConfig.DEEP_OCEAN_MEDIUM_DECELERATION.get();
        return ModCommonConfig.DEEP_OCEAN_LARGE_DECELERATION.get();
    }
}
