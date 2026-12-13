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
    void reconnectReservationAloneDoesNotGrantStageRewards() {
        UUID member = UUID.randomUUID();
        var instance = instance(0, member);
        instance.reserveReconnect(member, 1000, 300);
        assertTrue(DungeonInstanceManager.presentMembers(instance, id -> null, id -> true).isEmpty());
    }

    @Test
    void onlyAnotherPlayerInTheSameUnfinishedRegionBlocksReset() {
        UUID requester = UUID.randomUUID(), other = UUID.randomUUID();
        var instance = instance(0, requester);
        var dungeon = DungeonEventHandler.DUNGEON_DIMENSION;
        var pos = new BlockPos(instance.getRegionOriginX() + 1024, 64, instance.getRegionOriginZ() + 512);
        assertFalse(DungeonInstanceManager.blocksReset(instance, requester, requester, dungeon, pos));
        assertFalse(DungeonInstanceManager.blocksReset(instance, requester, other, Level.OVERWORLD, pos));
        assertFalse(DungeonInstanceManager.blocksReset(instance, requester, other, dungeon,
                pos.offset(com.piranport.dungeon.DungeonConstants.REGION_SIZE, 0, 0)));
        assertTrue(DungeonInstanceManager.blocksReset(instance, requester, other, dungeon, pos));
        instance.setState(DungeonInstance.State.COMPLETED);
        assertFalse(DungeonInstanceManager.blocksReset(instance, requester, other, dungeon, pos));
    }

    @Test
    void reconnectReservationSurvivesSaveAndExpiresAtDeadline() {
        UUID returning = UUID.randomUUID();
        UUID expired = UUID.randomUUID();
        DungeonInstance instance = instance(0, returning, expired);
        instance.reserveReconnect(returning, 1000, 300);
        instance.reserveReconnect(expired, 1000, 300);
        DungeonInstance restored = DungeonInstance.load(instance.save());

        assertTrue(restored.consumeReconnect(returning, 300999, 3, 4));
        assertFalse(restored.consumeReconnect(returning, 300999, 3, 4));
        assertFalse(restored.consumeReconnect(expired, 301000, 0, 4));
        assertEquals(java.util.Set.of(returning, expired), restored.getPlayerUuids());
    }

    @Test
    void reconnectCannotExceedOnlineCapacity() {
        UUID player = UUID.randomUUID();
        DungeonInstance instance = instance(0, player);
        instance.reserveReconnect(player, 1000, 300);
        assertFalse(instance.consumeReconnect(player, 2000, 4, 4));
        assertFalse(instance.consumeReconnect(player, 2000, 0, 4));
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
