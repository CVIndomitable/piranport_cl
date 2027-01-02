package com.piranport.npc.ai;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DeepOceanGunneryTest {
    @Test void distantTargetsDoNotTriggerFire() {
        for (double drag : new double[]{0, 0.015}) {
            assertTrue(Double.isNaN(DeepOceanGunnery.solve(100, 0, 1.5, .05, drag, 200)));
            assertTrue(Double.isNaN(DeepOceanGunnery.solve(20, 0, 1.5, .05, drag, 5)));
        }
    }

    @Test void samplesOnlyContinuousObservationsOfOneTarget() {
        var track = new DeepOceanGunnery.TargetTrack();
        assertFalse(track.observe(1, 10, Vec3.ZERO));
        assertFalse(track.observe(1, 10, Vec3.ZERO));
        assertTrue(track.observe(1, 11, new Vec3(0, 0, .1)));
        assertEquals(.1, track.velocity().z, 1e-9);
        assertFalse(track.observe(2, 12, new Vec3(1, 0, 0)));
        assertTrue(track.observe(2, 13, new Vec3(.8, 0, 0)));
        assertEquals(-.2, track.velocity().x, 1e-9);
        assertEquals(0, track.velocity().z, 1e-9);
        assertFalse(track.observe(2, 15, Vec3.ZERO));
        assertFalse(track.observe(2, 16, new Vec3(100, 0, 0)));
        track.clear();
        assertFalse(track.observe(2, 17, new Vec3(100, 0, 0)));
    }

    @Test void crossingTargetIsLedAtEyeHeight() {
        Vec3 origin = new Vec3(50, 64, -20);
        Vec3 eye = origin.add(28, .1, 0);
        Vec3 velocity = new Vec3(0, 0, .1);
        var shot = DeepOceanGunnery.predict(origin, eye, velocity, 1.5, .05, 0, 200, 1);
        assertNotNull(shot);
        assertEquals(2.25, shot.point().z - eye.z, .02);
        assertEquals(eye.y, shot.point().y, 1e-9);
        assertTrue(shot.direction().y > eye.y - origin.y);
        verifyIntercept(origin, eye, velocity, shot, 0, 1);
    }

    @Test void movingTargetUsesActualDragAndTimeScale() {
        Vec3 origin = new Vec3(-15, 64, 5);
        Vec3 eye = origin.add(18, 1, 3);
        Vec3 velocity = new Vec3(-.08, .02, .1);
        for (int timeScale : new int[]{1, 2}) {
            var shot = DeepOceanGunnery.predict(origin, eye, velocity, 1.5, .05, .015, 200, timeScale);
            assertNotNull(shot);
            verifyIntercept(origin, eye, velocity, shot, .015, timeScale);
        }
    }

    @Test void rejectsUnreachableLeadEvenIfCurrentPositionIsInRange() {
        Vec3 eye = new Vec3(32, .1, 0);
        var still = DeepOceanGunnery.predict(Vec3.ZERO, eye, Vec3.ZERO, 1.5, .05, 0, 200, 1);
        assertNotNull(still);
        assertEquals(eye, still.point());
        assertNull(DeepOceanGunnery.predict(Vec3.ZERO, eye, new Vec3(.2, 0, 0), 1.5, .05, 0, 200, 1));
    }

    @Test void selectsFirstInterceptEvenWhenTargetCrossesAndExitsWithinOneTick() {
        var shot = DeepOceanGunnery.predict(Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(-4, 0, 0),
                1.5, .05, 0, 200, 1);
        assertNotNull(shot);
        assertEquals(1 / 5.5, shot.flightTicks(), 1e-9);
        assertTrue(shot.direction().x > 0);
    }

    // 用实际逐段位移验证弹丸和移动眼位同时抵达，不复用解算器的可达球公式。
    private static void verifyIntercept(Vec3 origin, Vec3 eye, Vec3 velocity, DeepOceanGunnery.Shot shot,
                                        double drag, int timeScale) {
        Vec3 position = origin;
        Vec3 motion = shot.direction().normalize().scale(1.5);
        for (double left = shot.flightTicks(); left > 0; left -= timeScale) {
            motion = motion.scale(1 / (1 + drag));
            position = position.add(motion.scale(Math.min(1, left / timeScale)));
            motion = motion.scale(.99F).add(0, -.05, 0);
        }
        assertEquals(0, position.distanceTo(shot.point()), 1e-8);
        assertEquals(0, position.distanceTo(eye.add(velocity.scale(shot.flightTicks()))), 1e-8);
    }

    @Test void verifyTrajectoryAgainstTickSimulation() {
        for (double drag : new double[]{0, 0.015}) {
            for (double height : new double[]{-2, 0, 2}) {
                double aim = DeepOceanGunnery.solve(20, height, 1.5, .05, drag, 200);
                assertTrue(Double.isFinite(aim));
                double vx = 30 / Math.hypot(20, aim), vy = vx * aim / 20;
                double x = 0, y = 0;
                for (int i = 0; i < 200; i++) {
                    vx /= 1 + drag;
                    vy /= 1 + drag;
                    if (x + vx >= 20) break;
                    x += vx;
                    y += vy;
                    vx *= .99F;
                    vy = vy * .99F - .05;
                }
                assertTrue(x + vx >= 20);
                assertEquals(height, y + (20 - x) * vy / vx, .002);
            }
        }
    }
}
