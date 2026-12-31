package com.piranport.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AirTimeTest {
    private static void hold(AirTime time, double clearance, int ticks) {
        for (int i = 0; i < ticks; i++) time.tick(clearance);
    }

    @Test
    void thresholdsAreInclusiveAndRequireTheFullDuration() {
        for (int height = 1; height <= 3; height++) {
            int ticks = switch (height) { case 1 -> 200; case 2 -> 100; default -> 20; };
            AirTime time = new AirTime();
            hold(time, height, ticks - 1);
            assertFalse(time.qualifies());
            time.tick(height);
            assertTrue(time.qualifies());
            time.tick(0);
            assertFalse(time.qualifies());
            hold(time, height - 0.01, ticks);
            assertFalse(time.qualifies());
        }
    }

    @Test
    void risingCannotBorrowTimeFromALowerBand() {
        AirTime time = new AirTime();
        hold(time, 1.5, 110);
        hold(time, 2.5, 30);
        hold(time, 3, 19);
        assertFalse(time.qualifies());
        time.tick(3);
        assertTrue(time.qualifies());
        time.tick(2);
        assertFalse(time.qualifies());
    }

    @Test
    void droppingOnlyResetsTheHigherBands() {
        AirTime time = new AirTime();
        hold(time, 3, 99);
        time.tick(2);
        assertTrue(time.qualifies());
        time.tick(1);
        assertFalse(time.qualifies());
        hold(time, 1, 99);
        assertTrue(time.qualifies());
        time.tick(0.99);
        assertFalse(time.qualifies());
    }
}
