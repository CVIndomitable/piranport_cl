package com.piranport.combat;

import com.piranport.combat.cannon.impact.ProjectileImpactResolver;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BattleDamageTest {
    @Test
    void countOnlyLostHealth() {
        assertEquals(3, HitNotifier.healthLost(3, 0, 70));
        assertEquals(0, HitNotifier.healthLost(20, 20, 10));
        assertEquals(0, HitNotifier.healthLost(20, 15, 0));
        assertEquals(1.25f, HitNotifier.healthLost(20, 18.75f, 1.25f));
        assertEquals(0, HitNotifier.healthLost(20, 19, Float.NaN));
    }

    @Test
    void onlyLargeApAgainstSmallShipOverpenetrates() {
        assertFalse(ProjectileImpactResolver.isOverpenetration(true, 8));
        assertFalse(ProjectileImpactResolver.isOverpenetration(false, 9));
        assertTrue(ProjectileImpactResolver.isOverpenetration(true, 9));
    }
}
