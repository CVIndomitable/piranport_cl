package com.piranport.npc.ai;

import net.minecraft.world.phys.Vec3;

/** Predicts whether a moving projectile crosses a moving ship's hit box within a short horizon. */
public final class ProjectileThreatPredictor {
    private static final double SAMPLE_INTERVAL = 0.25;

    private ProjectileThreatPredictor() {}

    public static boolean willIntersect(Vec3 targetPosition, Vec3 targetVelocity,
                                        double targetWidth, double targetHeight,
                                        Vec3 projectilePosition, Vec3 projectileVelocity,
                                        double projectileWidth, double horizonTicks) {
        Vec3 relativeVelocity = projectileVelocity.subtract(targetVelocity);
        if (relativeVelocity.lengthSqr() < 1.0E-6 || horizonTicks <= 0.0) return false;

        double halfWidth = Math.max(0.1, (targetWidth + projectileWidth) * 0.5);
        double halfProjectileHeight = Math.max(0.05, projectileWidth * 0.5);
        double minY = -halfProjectileHeight;
        double maxY = targetHeight + halfProjectileHeight;
        int samples = Math.max(1, (int) Math.ceil(horizonTicks / SAMPLE_INTERVAL));
        Vec3 relativePosition = projectilePosition.subtract(targetPosition);

        for (int sample = 0; sample <= samples; sample++) {
            double ticks = horizonTicks * sample / samples;
            Vec3 predicted = relativePosition.add(relativeVelocity.scale(ticks));
            if (Math.abs(predicted.x) <= halfWidth
                    && Math.abs(predicted.z) <= halfWidth
                    && predicted.y >= minY && predicted.y <= maxY) {
                return true;
            }
        }
        return false;
    }
}
