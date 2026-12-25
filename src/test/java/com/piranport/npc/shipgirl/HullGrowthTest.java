package com.piranport.npc.shipgirl;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HullGrowthTest {
    @Test void variantsBelongToOneCharacter() {
        assertEquals(15, ShipGirlRoster.CHANGCHUN.alternative());
        assertEquals(7, ShipGirlRoster.DANYANG.alternative());
        assertEquals(9, ShipGirlRoster.FUBUKI.alternative());
        assertEquals(11, ShipGirlRoster.KUMANO.alternative());
        assertEquals(4, java.util.Arrays.stream(ShipGirlRoster.values())
                .filter(girl -> girl.alternative() != 0).count());
    }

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
