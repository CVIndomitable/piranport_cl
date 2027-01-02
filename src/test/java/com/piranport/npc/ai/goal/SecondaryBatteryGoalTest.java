package com.piranport.npc.ai.goal;

import com.piranport.npc.ai.CarrierTargeting;
import com.piranport.npc.ai.DeepOceanGunnery;
import com.piranport.npc.ai.NpcCombatTuning;
import com.piranport.npc.ai.NpcCombatTuning.SecondaryBattery;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static com.piranport.npc.ai.goal.SecondaryBatteryGoal.inRange;
import static org.junit.jupiter.api.Assertions.*;

class SecondaryBatteryGoalTest {
    @Test
    void precisionEndsAtEightAndOnlyBattleshipsKeepFiring() {
        for (var gun : SecondaryBattery.values()) {
            assertTrue(inRange(8 * 8, gun.closeRange()));
            assertFalse(inRange(Math.nextUp(64.0), gun.closeRange()));
            assertEquals(80, gun.cooldown());
            assertEquals(3.8f, gun.speed(true));
            assertEquals(0.05f, gun.inaccuracy(true));
        }
        assertFalse(inRange(9 * 9, SecondaryBattery.CARRIER.range()));
        assertEquals(2f, SecondaryBattery.CARRIER.damage());
        for (var gun : new SecondaryBattery[]{SecondaryBattery.BATTLESHIP, SecondaryBattery.HIGH_BATTLESHIP}) {
            assertTrue(inRange(24 * 24, gun.range()));
            assertFalse(inRange(Math.nextUp(576.0), gun.range()));
            assertEquals(NpcCombatTuning.shellSpeed(), gun.speed(false));
            assertEquals(NpcCombatTuning.shellInaccuracy(), gun.inaccuracy(false));
        }
        assertEquals(3f, SecondaryBattery.BATTLESHIP.damage());
        assertEquals(4f, SecondaryBattery.HIGH_BATTLESHIP.damage());
        assertFalse(inRange(0, 0));
    }

    @Test
    void closeShotReachesCurrentEyeWithinThreeTicks() {
        Vec3 eye = new Vec3(8, -0.8, 0);
        var shot = DeepOceanGunnery.predict(Vec3.ZERO, eye, Vec3.ZERO,
                SecondaryBattery.CARRIER.speed(true), 0.05, 0, 200, 1);
        assertNotNull(shot);
        assertEquals(eye, shot.point());
        assertTrue(shot.flightTicks() > 2 && shot.flightTicks() < 3);
        assertTrue(shot.direction().y > eye.y);
    }

    @Test
    void crossingContactsAreConfirmedSeparatelyAndNeverSharedWithMainFire() {
        var local = new CarrierTargeting.Contacts();
        var main = new CarrierTargeting.Contacts();
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        for (int tick = 1; tick <= 19; tick++) {
            assertFalse(local.observe(first, tick));
            assertFalse(local.observe(second, tick));
        }
        assertTrue(local.observe(second, 20));
        assertTrue(local.observe(first, 20));
        assertFalse(main.observe(first, 20));
        local.forgetExpired(141);
        assertFalse(local.observe(first, 141));
    }
}
