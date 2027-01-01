package com.piranport.entity;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FighterBomberPatrolTest {
    @Test
    void regroupRequiresBothCruiseAltitudeAndOrbitRange() {
        Vec3 center = new Vec3(100, 60, 40);
        assertFalse(AircraftFlight.insidePatrolArea(new Vec3(108, 62, 40), center, 78, 8));
        assertFalse(AircraftFlight.insidePatrolArea(new Vec3(140, 78, 40), center, 78, 8));
        assertTrue(AircraftFlight.insidePatrolArea(new Vec3(108, 78, 40), center, 78, 8));
    }
}
