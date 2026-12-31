package com.piranport.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WaterBuoyancyTest {
    @Test
    void deepWaterReversesSinkingAndRespectsSpeedCap() {
        assertEquals(0.04, WaterBuoyancy.surfaceSpeed(-0.7, 0.5, 1), 1e-9);
        assertEquals(0.6, WaterBuoyancy.surfaceSpeed(0.59, 1, 1), 1e-9);
    }

    @Test
    void riseStopsAtSurfaceWithoutOvershooting() {
        assertEquals(0.03, WaterBuoyancy.surfaceSpeed(0.4, 0.5, 0.08), 1e-9);
        assertEquals(0, WaterBuoyancy.surfaceSpeed(0.03, 0.5, 0.05));
        assertEquals(0, WaterBuoyancy.surfaceSpeed(-0.02, 0.5, 0.03));
    }
}
