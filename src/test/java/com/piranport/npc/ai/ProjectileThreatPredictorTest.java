package com.piranport.npc.ai;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectileThreatPredictorTest {
    @Test
    void detectsProjectileApproachingShipHitBox() {
        assertTrue(ProjectileThreatPredictor.willIntersect(
                Vec3.ZERO, Vec3.ZERO, 1.5, 2.0,
                new Vec3(8, 1, 0), new Vec3(-1, 0, 0), 0.25, 8));
    }

    @Test
    void ignoresProjectilePassingBesideShip() {
        assertFalse(ProjectileThreatPredictor.willIntersect(
                Vec3.ZERO, Vec3.ZERO, 1.5, 2.0,
                new Vec3(8, 1, 2), new Vec3(-1, 0, 0), 0.25, 8));
    }

    @Test
    void ignoresProjectileMovingAwayFromShip() {
        assertFalse(ProjectileThreatPredictor.willIntersect(
                Vec3.ZERO, Vec3.ZERO, 1.5, 2.0,
                new Vec3(2, 1, 0), new Vec3(1, 0, 0), 0.25, 8));
    }

    @Test
    void ignoresProjectilePassingAboveShip() {
        assertFalse(ProjectileThreatPredictor.willIntersect(
                Vec3.ZERO, Vec3.ZERO, 1.5, 2.0,
                new Vec3(8, 4, 0), new Vec3(-1, 0, 0), 0.25, 8));
    }
}
