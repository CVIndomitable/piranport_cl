package com.piranport.dungeon.instance;

import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.SceneData;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.data.TerrainType;
import com.piranport.dungeon.data.TestNodes;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.ListTag;

import java.util.UUID;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LegacyTerrainReservationTest {
    @Test
    void reusePreservesProgressAndSerializesEachTenantSeparately() {
        var stage = stage("1-1");
        DungeonRegistry.INSTANCE.load(Map.of(), Map.of("1-1", stage), Map.of());
        try {
            var manager = new DungeonInstanceManager();
            var first = manager.createInstanceForLectern("1-1", BlockPos.ZERO, "minecraft:overworld");
            var second = manager.createInstanceForLectern("1-1", BlockPos.ZERO.above(), "minecraft:overworld");
            assertFalse(first.leased());
            assertTrue(manager.acquire(first, "A"));
            var a = first.arenas.get("A");
            var origin = first.getNodeSpawnPos("A");
            long epoch = a.epoch;
            assertTrue(manager.acquire(first, "A"));
            assertEquals(epoch, a.epoch);
            assertTrue(manager.acquire(first, "B"));
            var other = first.getNodeSpawnPos("B");
            assertNotEquals(origin, other);
            assertTrue(first.beginNode("A"));
            assertTrue(first.clearNode("A"));
            first.recordPortal("A", origin.east(8));
            first.recordEnemySpawn("A", origin.west(13));
            first.setNodeWaveTotal("A", 3);
            first.setNodeWave("A", 2);
            var sample = sample(origin);
            first.exploration(sample.getCompound("Inventory"));
            var uuid = sample.getUUID("UUID");
            a.parked.put(uuid, a.local(sample));
            manager.release(first, "A");
            assertSame(first, manager.at(other));
            assertNull(manager.at(origin));
            assertTrue(manager.acquire(second, "B"));
            assertSame(second, manager.at(origin));
            assertTrue(second.arenas.get("B").epoch > epoch);
            assertTrue(second.arenas.get("B").parked.isEmpty());
            var loaded = restore(manager);
            var old = loaded.getInstance(first.getInstanceId());
            var live = loaded.getInstance(second.getInstanceId());
            assertTrue(loaded.acquire(old, "A"));
            var moved = old.getNodeSpawnPos("A");
            assertNotEquals(origin, moved);
            assertSame(live, loaded.at(origin));
            assertSame(old, loaded.at(other));
            assertSame(old, loaded.at(moved));
            assertEquals("A", old.nodeAt(moved));
            assertEquals("B", old.nodeAt(other));
            assertNull(old.nodeAt(origin));
            var restored = old.arenas.get("A");
            var world = restored.world(restored.parked.get(uuid));
            var expected = sample(moved);
            expected.putUUID("UUID", uuid);
            assertEquals(expected, world);
            assertEquals(8, old.exploration().getInt("Remaining"));
            assertTrue(old.getClearedNodes().contains("A"));
            assertEquals(2, old.getNodeWave("A"));
            assertEquals(Set.of(moved.east(8)), old.chartPortals("A"));
            assertEquals(Set.of(moved.west(13)), old.chartSpawns("A"));
            assertEquals(BlockPos.ZERO, old.getLecternPos());
            assertEquals(3, loaded.save(new CompoundTag(), null).getList("NodePool", 10).size());
        } finally {
            DungeonRegistry.INSTANCE.load(Map.of(), Map.of(), Map.of());
        }
    }

    @Test
    void reservationAndClaimSurviveRestartsAndTheNextKeyGetsItsOwnRegion() {
        var stage = stage("test");
        DungeonRegistry.INSTANCE.load(Map.of(), Map.of("test", stage), Map.of());
        try {
            var reservation = new DungeonInstance(UUID.randomUUID(), "test", 0);
            var oldSave = new CompoundTag();
            var reservations = new ListTag();
            reservations.add(reservation.save());
            oldSave.put("ReservedRegions", reservations);
            oldSave.putInt("NextIndex", 1);
            var manager = DungeonInstanceManager.load(oldSave, null);
            manager = restore(manager);
            assertTrue(manager.getAllInstances().isEmpty());
            var claimed = manager.createInstanceForLectern("test", BlockPos.ZERO, "minecraft:overworld");
            assertEquals(reservation.getInstanceId(), claimed.getInstanceId());
            assertEquals(reservation.getNodeSpawnPos("B"), claimed.getNodeSpawnPos("B"));
            assertTrue(claimed.getEnteredNodes().isEmpty());
            manager = restore(manager);
            var first = manager.getInstance(claimed.getInstanceId());
            var second = manager.createInstanceForLectern("test", BlockPos.ZERO.above(), "minecraft:overworld");
            assertNotEquals(first.getInstanceId(), second.getInstanceId());
            assertNotEquals(first.getNodeSpawnPos("B"), second.getNodeSpawnPos("B"));
        } finally {
            DungeonRegistry.INSTANCE.load(Map.of(), Map.of(), Map.of());
        }
    }

    @Test
    void splitsWholeRegionWithoutReusingLegacyCoordinates() {
        var stage = stage("1-1");
        DungeonRegistry.INSTANCE.load(Map.of(), Map.of("1-1", stage), Map.of());
        try {
            var old = new DungeonInstance(UUID.randomUUID(), "1-1", 6);
            var oldTag = old.save();
            oldTag.putBoolean("Pooled", true);
            oldTag.putLong("Epoch", 30);
            var parked = new ListTag();
            parked.add(sample(old.getNodeSpawnPos("A")));
            parked.add(sample(old.getNodeSpawnPos("B")));
            oldTag.put("Parked", parked);
            var data = new CompoundTag();
            var records = new ListTag();
            records.add(oldTag);
            data.put("Instances", records);
            var manager = DungeonInstanceManager.load(data, null);
            var migrated = manager.getInstance(old.getInstanceId());
            assertEquals(1, migrated.arenas.get("A").parked.size());
            assertEquals(1, migrated.arenas.get("B").parked.size());
            assertTrue(manager.acquire(migrated, "A"));
            assertFalse(migrated.leased("B"));
            assertTrue(migrated.arenas.get("A").epoch > 30);
            assertNull(manager.at(old.getNodeSpawnPos("A")));
        } finally {
            DungeonRegistry.INSTANCE.load(Map.of(), Map.of(), Map.of());
        }
    }

    private static CompoundTag sample(BlockPos center) {
        var entity = new CompoundTag();
        entity.putUUID("UUID", UUID.randomUUID());
        var pos = new ListTag();
        for (double value : new double[]{center.getX() + 0.125, 67.25, center.getZ() - 10.75})
            pos.add(net.minecraft.nbt.DoubleTag.valueOf(value));
        entity.put("Pos", pos);
        entity.putDouble("HomeX", center.getX() + 7.5);
        entity.putDouble("HomeZ", center.getZ() - 5.125);
        entity.putDouble("LevelRunDirX", -0.25);
        var extra = new CompoundTag();
        extra.putLong("piranport_dungeon_approach", center.asLong());
        extra.putInt("PracticeZ", center.getZ() - 144);
        entity.put("NeoForgeData", extra);
        var items = new CompoundTag();
        items.putInt("Remaining", 8);
        items.putDouble("HomeX", 200);
        items.putDouble("HomeZ", -400);
        entity.put("Inventory", items);
        return entity;
    }

    @Test
    void localPositionsRoundTripAcrossBothAxesWithoutMutatingOriginal() {
        var arena = new NodeArena("test", DungeonNodeBoundary.tile(new BlockPos(-800, 64, 3000)));
        var original = sample(NodeArena.center(arena.tile));
        var local = arena.local(original);
        assertEquals(256.125, local.getList("Pos", 6).getDouble(0));
        assertEquals(245.25, local.getList("Pos", 6).getDouble(2));
        assertEquals(original, arena.world(local));
        arena.tile = DungeonNodeBoundary.tile(new BlockPos(9500, 64, -5000));
        var expected = sample(NodeArena.center(arena.tile));
        expected.putUUID("UUID", original.getUUID("UUID"));
        assertEquals(expected, arena.world(local));
        assertEquals(local, arena.local(expected));
    }

    private static DungeonInstanceManager restore(DungeonInstanceManager manager) {
        return DungeonInstanceManager.load(manager.save(new CompoundTag(), null), null);
    }

    private static StageData stage(String stageId) {
        NodeData a = node("A");
        NodeData b = node("B");
        return new StageData(stageId, "chapter", stageId, Map.of("A", a, "B", b), List.of(),
                "B", List.of(), List.of(), List.of(), Set.of(), SceneData.DAY,
                Set.of(), StageData.VictoryObjectives.EMPTY);
    }

    private static NodeData node(String id) {
        return TestNodes.plain(id, NodeData.NodeType.RESOURCE, null, List.of(), List.of(), null,
                0, 0, null, TerrainType.T1_OCEAN, Set.of(), SceneData.DAY);
    }
}
