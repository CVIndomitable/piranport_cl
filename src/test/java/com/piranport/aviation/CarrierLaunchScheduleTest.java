package com.piranport.aviation;

import com.piranport.aviation.CarrierLaunchSchedule.Wing;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CarrierLaunchScheduleTest {
    @Test
    void startsReadyAndCountsOnlyValidTargetTicksAcrossSaveAndReload() {
        for (int interval : new int[]{160, 200}) {
            var data = new CompoundTag();
            var deck = new CarrierLaunchSchedule(data);
            assertFalse(deck.ready(false, 0));
            assertTrue(deck.ready(true, 0));
            assertEquals(1, deck.openWindow(false, interval, 2, id -> true));
            for (int i = 1; i < interval; i++) assertFalse(deck.ready(true, 0));
            var restored = new CarrierLaunchSchedule(data.copy());
            for (int i = 0; i < 300; i++) assertFalse(restored.ready(false, 0));
            assertTrue(restored.ready(true, 0));
        }
    }

    @Test
    void failedLaunchDoesNotConsumeRegularReadinessOrCreateAnExtraTutorialWindow() {
        for (boolean tutorial : new boolean[]{false, true}) {
            var deck = new CarrierLaunchSchedule(new CompoundTag());
            deck.openWindow(tutorial, 200, 2, id -> false);
            deck.launchFailed(tutorial);
            if (tutorial) waitForWindow(deck, 1200);
            else assertTrue(deck.ready(true, 0));
        }
    }

    @Test
    void configurableDelayOpensOnTheLastTickNotOneLater() {
        var deck = new CarrierLaunchSchedule(new CompoundTag());
        for (int i = 1; i < 100; i++) assertFalse(deck.ready(true, 100));
        assertTrue(deck.ready(true, 100));
    }

    @Test
    void firstSortieAndFastReturnsKeepEveryAirWingIntact() {
        verifyWing(Wing.LIGHT, 1, 1, 0, 1);
        verifyWing(Wing.BASIC, 1, 1, 1, 1);
        verifyWing(Wing.ADVANCED, 2, 2, 2, 1);
        verifyWing(Wing.ARMORED, 2, 1, 2, 1);
        verifyWing(Wing.TAIHOU, 2, 3, 2, 2);
        verifyWing(Wing.SHINANO, 2, 1, 3, 1);
        verifyWing(Wing.ZUIKAKU_SHOUKAKU, 2, 2, 3, 3);
    }

    private static void verifyWing(Wing wing, int tier, int fighters, int bombers, int torpedoBombers) {
        assertEquals(fighters + bombers + torpedoBombers, wing.size);
        for (boolean enemy : new boolean[]{false, true}) {
            var data = new CompoundTag();
            for (int i = 0; i < wing.size; i++) {
                var deck = new CarrierLaunchSchedule(data);
                int slot = deck.nextSlot(wing, wing.size, () -> enemy);
                int expected = enemy ? i : (i + fighters) % wing.size;
                assertEquals(expected, slot);
                String type = expected < fighters ? "fighter" : expected < fighters + bombers ? "bomber" : "torpedo_bomber";
                assertEquals("piranportr:deep_sea_" + type + "_" + tier, wing.itemId(slot));
                deck.release(launch(deck, slot));
                data = data.copy();
            }
        }
    }

    @Test
    void tutorialOpensOnePairedWindowAndNeverRefillsBetweenWindows() {
        var deck = new CarrierLaunchSchedule(new CompoundTag());
        assertTrue(deck.ready(true, 0));
        assertEquals(2, deck.openWindow(true, 200, 2, id -> true));
        assertEquals(1, deck.nextSlot(Wing.LIGHT, 2, () -> false));
        UUID torpedo = launch(deck, 1);
        assertEquals(0, deck.nextSlot(Wing.LIGHT, 2, () -> fail("只剩一型不需要重复查敌机")));
        UUID fighter = launch(deck, 0);
        assertEquals(-1, deck.nextSlot(Wing.LIGHT, 2, () -> true));
        waitForWindow(deck, 1200);
        assertEquals(0, deck.openWindow(true, 200, 2, id -> true));
        deck.release(torpedo);
        waitForWindow(deck, 1200);
        assertEquals(1, deck.openWindow(true, 200, 2, id -> true));
        assertEquals(1, deck.nextSlot(Wing.LIGHT, 2, () -> true));
        assertTrue(deck.contains(fighter));
    }

    @Test
    void fullDeckWaitsForActualReleaseAndIgnoresLateCallbacks() {
        var data = new CompoundTag();
        var deck = new CarrierLaunchSchedule(data);
        UUID first = launch(deck, 0);
        UUID second = launch(deck, 1);
        assertEquals(0, deck.openWindow(false, 200, 2, id -> true));
        var restored = new CarrierLaunchSchedule(data.copy());
        restored.release(UUID.randomUUID());
        assertFalse(restored.ready(true, 0));
        restored.release(first);
        assertTrue(restored.ready(true, 0));
        assertEquals(1, restored.openWindow(false, 200, 2, id -> true));
        assertEquals(0, restored.nextSlot(Wing.LIGHT, 2, () -> false));
        UUID replacement = launch(restored, 0);
        restored.release(first);
        assertTrue(restored.contains(replacement));
        assertTrue(restored.contains(second));
        assertFalse(restored.contains(first));
        assertFalse(restored.ready(true, 0));
    }

    @Test
    void onlyConsecutiveUntrackedAbsencesReclaimAnOrphanedSlot() {
        var deck = new CarrierLaunchSchedule(new CompoundTag());
        UUID missing = launch(deck, 0);
        UUID tracked = launch(deck, 1);
        deck.openWindow(false, 200, 2, id -> false);
        deck.openWindow(false, 200, 2, id -> true);
        for (int i = 0; i < 2; i++) assertEquals(0, deck.openWindow(false, 200, 2, tracked::equals));
        assertTrue(deck.contains(missing));
        assertEquals(1, deck.openWindow(false, 200, 2, tracked::equals));
        assertFalse(deck.contains(missing));
        assertTrue(deck.contains(tracked));
    }

    private static UUID launch(CarrierLaunchSchedule deck, int slot) {
        UUID id = UUID.randomUUID();
        deck.reserve(slot, id);
        assertTrue(deck.contains(id));
        deck.launched(slot);
        return id;
    }

    private static void waitForWindow(CarrierLaunchSchedule deck, int interval) {
        for (int i = 1; i < interval; i++) assertFalse(deck.ready(true, 0));
        assertTrue(deck.ready(true, 0));
    }
}
