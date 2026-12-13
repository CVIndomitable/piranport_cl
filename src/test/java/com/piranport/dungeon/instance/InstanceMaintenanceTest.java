package com.piranport.dungeon.instance;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class InstanceMaintenanceTest {
    private static final long NOW = TimeUnit.DAYS.toMillis(20000);
    private static final long OLD = NOW - TimeUnit.DAYS.toMillis(30);
    private final DungeonInstance instance = new DungeonInstance(UUID.randomUUID(), "1-1", 0);

    @Test void bossHistoryIsOrderedAndFrozenAcrossReload() {
        instance.addClearedNode("Z");
        instance.addClearedNode("A");
        assertTrue(instance.freezeBossHistory("B"));
        instance.addClearedNode("C");
        var restored = DungeonInstance.load(instance.save());
        assertFalse(restored.freezeBossHistory("B"));
        assertEquals(java.util.List.of("Z", "A"), restored.bossHistory("B"));
    }

    private boolean eligible(int days) {
        return InstanceMaintenance.eligible(instance, NOW, days, OLD, false, false);
    }

    @Test void manualFiltersNeverExpireAnInstanceAutomatically() {
        instance.visit(OLD);
        for (var state : DungeonInstance.State.values()) {
            instance.setState(state);
            boolean idle = state == DungeonInstance.State.SUSPENDED || state == DungeonInstance.State.COMPLETED;
            assertEquals(idle, eligible(7));
            assertEquals(idle, eligible(30));
            assertFalse(eligible(90));
            assertFalse(eligible(0));
        }
        instance.setState(DungeonInstance.State.COMPLETED);
        assertFalse(InstanceMaintenance.eligible(instance, NOW - 1, 30, OLD, false, false));
        assertEquals(OLD, DungeonInstance.load(instance.save()).lastVisit());
    }

    @Test void changingConditionsCancelConfirmation() {
        instance.setState(DungeonInstance.State.SUSPENDED);
        instance.visit(OLD);
        assertTrue(eligible(30));
        assertFalse(InstanceMaintenance.eligible(instance, NOW, 30, OLD, true, false));
        assertFalse(InstanceMaintenance.eligible(instance, NOW, 30, OLD, false, true));
        instance.visit(OLD + 1);
        assertFalse(eligible(7));
        instance.visit(OLD);
        instance.reserveReconnect(UUID.randomUUID(), NOW, 300);
        assertFalse(eligible(30));
    }

    @Test void legacyWorldStartsFreshAndRetainsItsRegionCounter() {
        var tag = instance.save();
        tag.remove("LastVisit");
        var list = new ListTag();
        list.add(tag);
        var world = new CompoundTag();
        world.put("Instances", list);
        world.putInt("NextIndex", 20);
        var manager = DungeonInstanceManager.load(world, null);
        assertTrue(manager.isDirty());
        var loaded = manager.getInstance(instance.getInstanceId());
        assertEquals(0, InstanceMaintenance.idleDays(loaded, System.currentTimeMillis()));
        manager.sweepLeaks();
        assertSame(loaded, manager.getInstance(instance.getInstanceId()));
        manager.cleanupInstance(instance.getInstanceId());
        assertNull(manager.getInstance(instance.getInstanceId()));
        assertEquals(20, manager.save(new CompoundTag(), null).getInt("NextIndex"));
    }
}
