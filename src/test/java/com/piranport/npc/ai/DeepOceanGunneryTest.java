package com.piranport.npc.ai;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DeepOceanGunneryTest {
    @Test void distantTargetsDoNotTriggerFire() {
        for (double drag : new double[]{0, 0.015}) {
            assertTrue(Double.isNaN(DeepOceanGunnery.solve(100, 0, 1.5, .05, drag, 200)));
            assertTrue(Double.isNaN(DeepOceanGunnery.solve(20, 0, 1.5, .05, drag, 5)));
        }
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
