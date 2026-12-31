package com.piranport.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AirTimeTest {
    private static void hold(AirTime time, double clearance, int ticks) {
        for (int i = 0; i < ticks; i++) time.update(false, clearance);
    }

    @Test
    void thresholdsAreInclusiveAndRequireTheFullDuration() {
        for (int height = 1; height <= 3; height++) {
            int ticks = switch (height) { case 1 -> 200; case 2 -> 100; default -> 20; };
            AirTime time = new AirTime();
            hold(time, height, ticks - 1);
            assertFalse(time.airborne(false));
            time.update(false, height);
            assertTrue(time.airborne(false));
            time.update(false, 0);
            assertFalse(time.airborne(false));
            hold(time, height - 0.01, ticks);
            assertFalse(time.airborne(false));
        }
    }

    @Test
    void risingCannotBorrowTimeFromALowerBand() {
        AirTime time = new AirTime();
        hold(time, 1.5, 110);
        hold(time, 2.5, 30);
        hold(time, 3, 19);
        assertFalse(time.airborne(false));
        time.update(false, 3);
        assertTrue(time.airborne(false));
        time.update(false, 2);
        assertFalse(time.airborne(false));
    }

    @Test
    void droppingOnlyResetsTheHigherBands() {
        AirTime time = new AirTime();
        hold(time, 3, 99);
        time.update(false, 2);
        assertTrue(time.airborne(false));
        time.update(false, 1);
        assertFalse(time.airborne(false));
        hold(time, 1, 99);
        assertTrue(time.airborne(false));
        time.update(false, 0.99);
        assertFalse(time.airborne(false));
    }

    @Test
    void landingPausesImmediatelyAndOnlyContinuousGroundTimeDemotes() {
        AirTime time = new AirTime();
        time.beginCandidate(true);
        assertTrue(time.airborne(false));
        assertFalse(time.airborne(true));
        for (int i = 0; i < 199; i++) time.update(true, 0);
        assertTrue(time.flyingCandidate());
        time.update(false, 0.25);
        assertTrue(time.airborne(false));
        for (int i = 0; i < 199; i++) time.update(true, 0);
        assertTrue(time.flyingCandidate());
        time.update(true, 0);
        assertTrue(time.isCandidate());
        assertFalse(time.flyingCandidate());
        time.beginCandidate(true);
        assertFalse(time.airborne(false));
        hold(time, 3, 19);
        assertFalse(time.airborne(false));
        time.update(false, 3);
        assertTrue(time.airborne(false));
    }

    @Test
    void groundCandidateMustProveFlightButMayThenFlyLow() {
        for (int height = 1; height <= 3; height++) {
            int ticks = switch (height) { case 1 -> 200; case 2 -> 100; default -> 20; };
            AirTime time = new AirTime();
            time.beginCandidate(false);
            hold(time, height, ticks - 1);
            time.update(true, 0);
            hold(time, height, ticks - 1);
            assertFalse(time.airborne(false));
            time.update(false, height);
            assertTrue(time.flyingCandidate());
            hold(time, 0.2, 300);
            assertTrue(time.airborne(false));
        }
    }

    @Test
    void newFlightSignalCannotInheritUnknownClearanceTime() {
        AirTime time = new AirTime();
        hold(time, 3, 19);
        time.beginCandidate(false);
        time.update(false, 3);
        assertFalse(time.airborne(false));
    }
}
