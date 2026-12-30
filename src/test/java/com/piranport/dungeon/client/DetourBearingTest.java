package com.piranport.dungeon.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DetourBearingTest {
    @Test
    void eastboundFromPlatformAndAfterTurning() {
        String prefix = "hud.piranportr.dungeon.detour.";
        assertEquals(prefix + "ahead", DetourBearing.key(344, 0, -90));
        assertEquals(prefix + "left", DetourBearing.key(344, 0, 0));
        assertEquals(prefix + "right", DetourBearing.key(344, 0, 180));
        assertEquals(prefix + "behind", DetourBearing.key(344, 0, 90));
        assertEquals(prefix + "ahead", DetourBearing.key(344, 0, 630));
    }

    @Test
    void diagonalTargetsFacingSouth() {
        String prefix = "hud.piranportr.dungeon.detour.";
        assertEquals(prefix + "ahead_left", DetourBearing.key(1, 1, 0));
        assertEquals(prefix + "ahead_right", DetourBearing.key(-1, 1, 0));
        assertEquals(prefix + "back_left", DetourBearing.key(1, -1, 0));
        assertEquals(prefix + "back_right", DetourBearing.key(-1, -1, 0));
    }
}
