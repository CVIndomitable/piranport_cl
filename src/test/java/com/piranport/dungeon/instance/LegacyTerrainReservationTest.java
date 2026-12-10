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
