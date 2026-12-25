package com.piranport.npc.shipgirl;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HullGrowthTest {
    @Test void growthEndpoints() {
        int[] health = {26, 38, 50, 15};
        int[] load = {96, 112, 130, 88};
        for (var hull : ShipGirlRoster.Hull.values()) {
            assertEquals(health[hull.ordinal()], hull.health(100));
            assertEquals(load[hull.ordinal()], hull.maxLoad(100));
        }
        assertEquals(0.82, ShipGirlRoster.Hull.speedScale(1));
        assertEquals(1, ShipGirlRoster.Hull.speedScale(100));
    }
}
