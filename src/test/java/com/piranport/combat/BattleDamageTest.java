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
    void confirmOnlyTheLethalShotWhenDragonReturnsAtOneHealth() {
        int downed = HitNotifier.finishFlag(true);
        assertEquals(downed, HitNotifier.confirmedFinish(downed, true, true));
        assertEquals(0, HitNotifier.confirmedFinish(0, true, true), "同刻非致命命中不能分到击杀");
        assertEquals(0, HitNotifier.confirmedFinish(downed, true, false), "普通保命和未返航的残血目标不报击杀");
        int sunk = HitNotifier.finishFlag(false);
        assertEquals(sunk, HitNotifier.confirmedFinish(sunk, false, false), "栖息时直接死亡仍按原战果结算");
    }

    @Test
    void onlyLargeApAgainstSmallShipOverpenetrates() {
        assertFalse(ProjectileImpactResolver.isOverpenetration(true, 8));
        assertFalse(ProjectileImpactResolver.isOverpenetration(false, 9));
        assertTrue(ProjectileImpactResolver.isOverpenetration(true, 9));
    }
}
