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

import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class IdleTerrainSchedulerTest {
    @Test
    void startsBelow25AndStopsAbove40() {
        for (boolean running : List.of(false, true)) {
            assertTrue(IdleTerrainScheduler.shouldRun(running, 24_999_999L));
            for (long nanos : List.of(25_000_000L, 33_000_000L, 40_000_000L)) {
                assertEquals(running, IdleTerrainScheduler.shouldRun(running, nanos));
            }
            assertFalse(IdleTerrainScheduler.shouldRun(running, 40_000_001L));
        }
    }

    @Test
    void allEntrancesPrecedeEveryFullNodeIncludingStartNodes() {
        var main = stage("1-1");
        var event = stage("event");
        var jobs = new ArrayDeque<IdleTerrainScheduler.Job>();
        IdleTerrainScheduler.enqueue(jobs, Map.of(event.stageId(), event, main.stageId(), main));
        var entries = jobs.stream().map(job -> job.stage().stageId() + "/" + job.node().nodeId()
                + "/" + job.entrance()).toList();
        assertEquals(List.of("1-1/B/true", "event/B/true", "1-1/A/false", "1-1/B/false",
                "event/A/false", "event/B/false"), entries);
    }

    @Test
    void reservationAndClaimSurviveRestartsAndTheNextKeyGetsItsOwnRegion() {
        var stage = stage("test");
        DungeonRegistry.INSTANCE.load(Map.of(), Map.of("test", stage), Map.of());
        try {
            var manager = new DungeonInstanceManager();
            var reservation = manager.prebuildFor("test");
            assertNull(manager.getInstance(reservation.getInstanceId()));
            manager = restore(manager);
            assertTrue(manager.getAllInstances().isEmpty());
            var claimed = manager.createInstanceForLectern("test", BlockPos.ZERO, "minecraft:overworld");
            assertEquals(reservation.getInstanceId(), claimed.getInstanceId());
            assertEquals(reservation.getNodeSpawnPos("B"), claimed.getNodeSpawnPos("B"));
            assertTrue(claimed.getEnteredNodes().isEmpty());
            manager = restore(manager);
            var first = manager.getInstance(claimed.getInstanceId());
            assertSame(first, manager.prebuildFor("test"));
            var second = manager.createInstanceForLectern("test", BlockPos.ZERO.above(), "minecraft:overworld");
            assertNotEquals(first.getInstanceId(), second.getInstanceId());
            assertNotEquals(first.getNodeSpawnPos("B"), second.getNodeSpawnPos("B"));
            assertSame(first, manager.prebuildFor("test"));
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
