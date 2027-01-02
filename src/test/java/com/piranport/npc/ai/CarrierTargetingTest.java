package com.piranport.npc.ai;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CarrierTargetingTest {
    @Test
    void usesConfiguredDistanceAndWeatherInsteadOfVanillaSightLimit() {
        for (double base : new double[]{176, 192}) {
            assertTrue(CarrierTargeting.inRange(129 * 129, base));
            assertTrue(CarrierTargeting.inRange(base * base, base));
            assertFalse(CarrierTargeting.inRange((base + 1) * (base + 1), base));
            assertFalse(CarrierTargeting.inRange(120 * 120, base * 0.6));
            assertTrue(CarrierTargeting.inRange(224 * 224, base * 1.4));
        }
        assertFalse(CarrierTargeting.inRange(0, 0));
        assertFalse(CarrierTargeting.inRange(180 * 180, 176));
        assertTrue(CarrierTargeting.inRange(180 * 180, 192));
    }

    @Test
    void observationIsConsecutiveAndPerShipAndPlayer() {
        var contacts = new CarrierTargeting.Contacts();
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        for (int tick = 1; tick <= 19; tick++) {
            contacts.seen(first, tick);
            contacts.seen(first, tick);
            assertFalse(contacts.confirmed(first, tick));
        }
        // 第 20 刻被岛挡住，重新出现后须完整目击。
        for (int tick = 21; tick <= 39; tick++) contacts.seen(first, tick);
        assertFalse(contacts.confirmed(first, 39));
        contacts.seen(first, 40);
        assertTrue(contacts.confirmed(first, 40));
        assertFalse(new CarrierTargeting.Contacts().confirmed(first, 40));
        contacts.seen(second, 40);
        assertFalse(contacts.confirmed(second, 40));
        assertFalse(contacts.confirmed(first, 41));
        contacts.seen(first, 45);
        assertTrue(contacts.confirmed(first, 45));
        contacts.seen(first, 166);
        assertFalse(contacts.confirmed(first, 166));
    }
}
