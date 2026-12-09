package com.piranport.npc.ai;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DeepOceanMovementPhysicsTest {
    @Test
    void acceleratesGraduallyTowardCruiseVelocity() {
        Vec3 next = DeepOceanMovementPhysics.approachVelocity(Vec3.ZERO,
                new Vec3(0.12, 0, 0), 0.03, 0.02);

        assertEquals(0.03, next.x, 1.0E-9);
        assertEquals(0.0, next.z, 1.0E-9);
    }

    @Test
    void brakesBeforeEstablishingReverseVelocity() {
        Vec3 next = new Vec3(0.12, 0, 0);
        Vec3 reverse = new Vec3(-0.12, 0, 0);
        for (int i = 0; i < 6; i++) {
            next = DeepOceanMovementPhysics.approachVelocity(next, reverse, 0.03, 0.02);
        }

        assertEquals(0.0, next.x, 1.0E-9);
        next = DeepOceanMovementPhysics.approachVelocity(next, reverse, 0.03, 0.02);
        assertEquals(-0.03, next.x, 1.0E-9);
    }

    @Test
    void reducesSpeedWhenSteeringTowardRest() {
        Vec3 next = DeepOceanMovementPhysics.approachVelocity(new Vec3(0.08, 0, 0),
                Vec3.ZERO, 0.03, 0.02);

        assertEquals(0.06, next.x, 1.0E-9);
    }
}
