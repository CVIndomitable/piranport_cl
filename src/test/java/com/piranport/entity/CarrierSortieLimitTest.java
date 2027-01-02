package com.piranport.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CarrierSortieLimitTest {
    @Test
    void supportsDistantStrikesAtLowSimulationDistanceWithoutReducingLongerLimits() {
        assertEquals(240.0, AircraftFlight.sortieLimit(96, 176, 64));
        assertEquals(256.0, AircraftFlight.sortieLimit(96, 192, 64));
        assertEquals(288.0, AircraftFlight.sortieLimit(288, 192, 64));
        assertEquals(332.8, AircraftFlight.sortieLimit(96, 192 * 1.4, 64), 1e-6);
    }
}
