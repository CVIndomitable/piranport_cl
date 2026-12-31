package com.piranport.handler;

import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RadarAirTargetTest {
    @Test
    void shortJumpAndFreshTakeoffDoNotAccumulateAcrossLandings() {
        assertFalse(RadarAirTarget.longEnough(null, 500));
        assertFalse(RadarAirTarget.longEnough(500, 518));
        assertTrue(RadarAirTarget.longEnough(500, 519));
        assertTrue(RadarAirTarget.longEnough(500, 550));
        assertFalse(RadarAirTarget.longEnough(551, 552));
    }

    @Test
    void clearanceUsesFeetAndWholeFootprintEvenBelowSeaLevel() {
        AABB feet = RadarAirTarget.belowFeet(new AABB(1, -10, 2, 2, -8, 3));
        assertFalse(feet.intersects(new AABB(1, -14, 2, 2, -13, 3)));
        assertTrue(feet.intersects(new AABB(1.9, -14, 2, 3, -12.5, 3)));
        assertFalse(feet.intersects(new AABB(2, -12, 2, 3, -11, 3)));
        assertFalse(feet.intersects(new AABB(1, -10, 2, 2, -9, 3)));
    }
}
