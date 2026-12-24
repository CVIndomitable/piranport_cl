package com.piranport.npc.shipgirl;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FollowerRadarTest {
    @Test
    void virtualRadarAndSeparateChannels() {
        assertEquals(new FollowerRadar(0, 0), FollowerRadar.ranges(false, 0, 0, 120));
        assertEquals(new FollowerRadar(16, 16), FollowerRadar.ranges(true, 0, 0, 120));
        assertEquals(new FollowerRadar(0, 48), FollowerRadar.ranges(true, 0, 32, 120));
        assertEquals(new FollowerRadar(80, 0), FollowerRadar.ranges(true, 64, 0, 120));
        assertEquals(new FollowerRadar(80, 120), FollowerRadar.ranges(true, 64, 128, 120));
    }
}
