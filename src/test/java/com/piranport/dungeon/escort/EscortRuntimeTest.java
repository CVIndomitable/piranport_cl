package com.piranport.dungeon.escort;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EscortRuntimeTest {
    @Test
    void twoWavesHoldAt144BlocksAndNeverHoldForTheLastWave() {
        assertFalse(EscortRuntime.atWaveLine(1, 2, 143.9 / 320, false));
        assertTrue(EscortRuntime.atWaveLine(1, 2, 144.0 / 320, false));
        assertTrue(EscortRuntime.atWaveLine(1, 2, 143.9 / 320, true));
        assertFalse(EscortRuntime.atWaveLine(2, 2, 0.75, false));
        assertFalse(EscortRuntime.atWaveLine(2, 2, 1, false));
    }

    @Test
    void thirdWaveUsesThe240BlockLine() {
        assertFalse(EscortRuntime.atWaveLine(2, 3, 239.9 / 320, false));
        assertTrue(EscortRuntime.atWaveLine(2, 3, 240.0 / 320, false));
        assertFalse(EscortRuntime.atWaveLine(3, 3, 1, false));
    }
}
