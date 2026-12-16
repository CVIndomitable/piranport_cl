package com.piranport.dungeon.instance;

import com.piranport.dungeon.event.DungeonEventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** 验证在线参与者位置才是暂停/恢复的依据，通关不会丢失实例存档。 */
class DungeonInstanceLifecycleTest {
    @Test
    void chartKeepsDistinctPortalPositionsPerNodeAcrossReload() {
        var source = instance(0, UUID.randomUUID());
        source.beginNode("A");
        var first = new BlockPos(-128, 64, 77);
        source.recordPortal("A", first);
        source.recordPortal("A", first.south(14));
        source.recordEnemySpawn("A", first.east(40));
        source.recordPortal("A", first);
        var loaded = DungeonInstance.load(source.save());
        assertEquals(java.util.Set.of(first, first.south(14)), loaded.chartPortals("A"));
        assertTrue(loaded.chartPortals("B").isEmpty());
        assertEquals(java.util.Set.of(first.east(40)), loaded.chartSpawns("A"));
    }

    @Test
    void clearIncludesMembersAcrossNodesAndExcludesOfflineAndDepartedPlayers() {
        UUID first = UUID.randomUUID(), second = UUID.randomUUID(), away = UUID.randomUUID();
        var instance = instance(0, first, second, away, UUID.randomUUID());
        var a = new BlockPos(instance.getRegionOriginX() + 512, 64, instance.getRegionOriginZ() + 512);
        var b = a.offset(1024, 0, 0);
        var online = java.util.Map.of(first, a, second, b, away, a.offset(4096, 0, 0), UUID.randomUUID(), a);
        var present = DungeonInstanceManager.presentMembers(instance, online::get,
                pos -> DungeonInstanceManager.isInsideInstance(instance, DungeonEventHandler.DUNGEON_DIMENSION, pos));
        assertEquals(2, present.size());
        assertTrue(present.containsAll(java.util.List.of(a, b)));
    }

    @Test
    void staleBossSnapshotCannotExcludeCurrentMembers() {
        UUID member = UUID.randomUUID();
        var tag = instance(0, member).save();
        tag.put("BossParticipants", new ListTag());
        var loaded = DungeonInstance.load(tag);
        assertEquals(java.util.List.of(member), DungeonInstanceManager.presentMembers(loaded, id -> id, id -> true));
        assertFalse(loaded.save().contains("BossParticipants"));
    }

    @Test
    void oneParticipantLeavingDoesNotSuspendOtherParticipants() {
        UUID departing = UUID.randomUUID();
        UUID remaining = UUID.randomUUID();
        DungeonInstance source = instance(0, departing, remaining);
        DungeonInstanceManager manager = manager(source);
        DungeonInstance instance = manager.getInstance(source.getInstanceId());

        manager.refreshPlayerPresence(departing, (ignored, uuid) -> true);
        assertEquals(DungeonInstance.State.ACTIVE, instance.getState());

        // 模拟登出回调仍可在 PlayerList 中查到正在离开的最后一人。
        manager.refreshPlayerPresence(remaining, (ignored, uuid) -> uuid.equals(remaining));
        assertEquals(DungeonInstance.State.SUSPENDED, instance.getState());
        assertEquals(2, instance.getPlayerUuids().size(), "退出不删除历史参与者和重连身份");
    }

    @Test
    void lastParticipantLeavingSuspendsAndReturningResumes() {
        UUID player = UUID.randomUUID();
        DungeonInstance source = instance(0, player);
        DungeonInstanceManager manager = manager(source);
        DungeonInstance instance = manager.getInstance(source.getInstanceId());

        manager.refreshPlayerPresence(null, (ignored, uuid) -> false);
        assertEquals(DungeonInstance.State.SUSPENDED, instance.getState());
        manager.refreshPlayerPresence(null, (ignored, uuid) -> true);
        assertEquals(DungeonInstance.State.ACTIVE, instance.getState());
        assertEquals("checkpoint_a", instance.getLatestCheckpointFor(player));
    }

    @Test
    void previousParticipationInAnotherInstanceCannotKeepItActive() {
        UUID player = UUID.randomUUID();
        DungeonInstance first = instance(0, player);
        DungeonInstance second = instance(1, player);
        DungeonInstanceManager manager = manager(first, second);
        BlockPos currentPosition = new BlockPos(second.getUsableMinX(), 64, second.getUsableMinZ());

        manager.refreshPlayerPresence(null, (instance, uuid) ->
                DungeonInstanceManager.isInsideInstance(instance,
                        DungeonEventHandler.DUNGEON_DIMENSION, currentPosition));

        assertEquals(DungeonInstance.State.SUSPENDED,
                manager.getInstance(first.getInstanceId()).getState());
        assertEquals(DungeonInstance.State.ACTIVE,
                manager.getInstance(second.getInstanceId()).getState());
        assertFalse(DungeonInstanceManager.isInsideInstance(second, Level.OVERWORLD, currentPosition));
        assertFalse(DungeonInstanceManager.isInsideInstance(first,
                DungeonEventHandler.DUNGEON_DIMENSION, new BlockPos(-1, 64, 512)));
    }

    @Test
    void completedInstanceAndCheckpointRemainSavedWithoutRepeatedSettlement() {
        UUID player = UUID.randomUUID();
        DungeonInstance source = instance(0, player);
        DungeonInstanceManager manager = manager(source);
        UUID instanceId = source.getInstanceId();

        assertTrue(manager.completeInstance(instanceId));
        long endTime = manager.getInstance(instanceId).getEndTimeMillis();
        assertFalse(manager.completeInstance(instanceId));
        manager.refreshPlayerPresence(null, (ignored, uuid) -> false);
        manager.refreshPlayerPresence(null, (ignored, uuid) -> true);
        manager.sweepLeaks();

        DungeonInstanceManager restored = DungeonInstanceManager.load(
                manager.save(new CompoundTag(), null), null);
        DungeonInstance completed = restored.getInstance(instanceId);
        assertNotNull(completed);
        assertEquals(DungeonInstance.State.COMPLETED, completed.getState());
        assertEquals(endTime, completed.getEndTimeMillis());
        assertTrue(completed.getClearedNodes().contains("node_a"));
        assertEquals("checkpoint_a", completed.getLatestCheckpointFor(player));
        assertEquals(source.getInstanceIndex(), completed.getInstanceIndex());
    }

    @Test
    void multiplayerRevisitAcrossSaveAndCleanup() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        var source = instance(9, a, b);
        var other = instance(1, a);
        var mgr = manager(source, other);
        var dimension = DungeonEventHandler.DUNGEON_DIMENSION;
        var pos = new BlockPos(source.getRegionOriginX(), 64, source.getRegionOriginZ());
        var current = mgr.memberAt(a, dimension, pos);
        assertSame(mgr.getInstance(source.getInstanceId()), current);
        assertSame(current, mgr.memberAt(b, dimension, pos));
        assertNull(mgr.memberAt(a, Level.OVERWORLD, pos));
        assertNull(mgr.memberAt(UUID.randomUUID(), dimension, pos));
        var previous = mgr.activeInstances();
        mgr.reconcile(java.util.Set.of(current));
        assertEquals(2, previous.size());
        assertEquals(java.util.List.of(current), mgr.activeInstances());
        mgr.reconcile(java.util.Set.of());
        assertTrue(mgr.activeInstances().isEmpty());
        mgr.reconcile(java.util.Set.of(mgr.memberAt(b, dimension, pos)));
        assertEquals(DungeonInstance.State.ACTIVE, current.getState());
        assertTrue(mgr.completeInstance(current.getInstanceId()));
        var restored = DungeonInstanceManager.load(mgr.save(new CompoundTag(), null), null);
        var revisit = restored.memberAt(a, dimension, pos);
        restored.reconcile(java.util.Set.of(revisit));
        assertEquals(DungeonInstance.State.COMPLETED, revisit.getState());
        assertTrue(restored.activeInstances().isEmpty());
        restored.cleanupInstance(current.getInstanceId());
        assertNull(restored.memberAt(b, dimension, pos));
    }

    @Test
    void historicalRegionLookupBaseline() {
        // 只断言结果和快照复用，耗时留给同机比较，避免不同机器上的脆弱阈值。
        UUID owner = UUID.randomUUID();
        for (int count : new int[]{16, 1024}) {
            var history = new DungeonInstance[count];
            var positions = new BlockPos[count];
            for (int i = 0; i < count; i++) {
                history[i] = instance(i, owner);
                history[i].setState(DungeonInstance.State.SUSPENDED);
                positions[i] = new BlockPos(history[i].getRegionOriginX(), 64, history[i].getRegionOriginZ());
            }
            var mgr = manager(history);
            mgr.resumeInstance(history[0].getInstanceId());
            var snapshot = mgr.activeInstances();
            assertEquals(1, snapshot.size());
            long start = 0;
            int hits = 0;
            for (int i = 0; i < 120000; i++) {
                if (i == 20000) start = System.nanoTime();
                int index = i % count;
                var found = mgr.memberAt(owner, DungeonEventHandler.DUNGEON_DIMENSION, positions[index]);
                if (found != null && found.getInstanceIndex() == index) hits++;
            }
            long elapsed = System.nanoTime() - start;
            assertEquals(120000, hits);
            assertSame(snapshot, mgr.activeInstances());
            System.out.printf("regions=%d lookups=100000 elapsed_ns=%d%n", count, elapsed);
        }
    }

    private static DungeonInstance instance(int index, UUID... players) {
        DungeonInstance instance = new DungeonInstance(UUID.randomUUID(), "test_stage", index);
        instance.setState(DungeonInstance.State.ACTIVE);
        instance.setCurrentNode("node_a");
        instance.addClearedNode("node_a");
        for (UUID player : players) {
            instance.addPlayer(player);
            instance.markCheckpointReached(player, "checkpoint_a");
        }
        return instance;
    }

    private static DungeonInstanceManager manager(DungeonInstance... instances) {
        ListTag entries = new ListTag();
        for (DungeonInstance instance : instances) entries.add(instance.save());
        CompoundTag tag = new CompoundTag();
        tag.put("Instances", entries);
        tag.putInt("NextIndex", instances.length);
        return DungeonInstanceManager.load(tag, null);
    }
}
