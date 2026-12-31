package com.piranport.dungeon.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.piranport.dungeon.event.BranchDoors;
import com.piranport.dungeon.event.BranchEvaluator;
import com.piranport.dungeon.event.DungeonEntryRules;
import com.piranport.dungeon.event.NodeCaption;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonScaling;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DungeonDataLoaderTest {
    private final DungeonDataLoader loader = new DungeonDataLoader();

    @AfterEach
    void clearRegistry() {
        DungeonRegistry.INSTANCE.load(Map.of(), Map.of(), Map.of());
    }

    private void loadBundledData() throws Exception {
        Path root = Path.of("src/main/resources/data/piranportr/dungeon");
        Map<ResourceLocation, JsonElement> resources = new HashMap<>();
        try (var paths = Files.walk(root)) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".json")).toList()) {
                String id = root.relativize(path).toString().replace(".json", "");
                resources.put(ResourceLocation.fromNamespaceAndPath("piranportr", id),
                        JsonParser.parseString(Files.readString(path)));
            }
        }
        loader.apply(resources, null, null);
    }

    @Test
    void stageSevenFourClosesOnlyTheApproachToDWhenCIsCleared() throws Exception {
        loadBundledData();
        var stage = DungeonRegistry.INSTANCE.getStage("7-4");
        var fork = stage.nodes().get("B");
        var solo = new BranchEvaluator.Context(null, 0, java.util.Set.of(), item -> false, () -> 1);
        var before = BranchDoors.compute(fork, solo, id -> false, null);
        var after = BranchDoors.compute(fork, solo, "C"::equals, null);
        assertTrue(before.stream().anyMatch(d -> d.target().equals("D") && d.state() == BranchDoors.State.LIT));
        assertTrue(after.stream().anyMatch(d -> d.target().equals("D") && d.state() == BranchDoors.State.DARK));
        assertTrue(stage.getReachableFrom("D").contains("E"));
        assertTrue(stage.getReachableFrom("C").contains("E"));
    }

    @Test
    void soloNeedsNoFollowersOnEitherLayoutAndNoPaymentOnCurrentMaps() throws Exception {
        loadBundledData();
        var solo = new BranchEvaluator.Context(null, 0, java.util.Set.of(), item -> false, () -> 1);
        var stages = DungeonRegistry.INSTANCE.syncedStages();
        assertFalse(stages.isEmpty());
        stages.forEach((id, stage) -> {
            var queue = new java.util.ArrayDeque<String>();
            var visited = new java.util.HashSet<String>();
            queue.add(stage.startNode());
            while (!queue.isEmpty()) {
                String key = queue.removeFirst();
                var node = stage.nodes().get(key);
                // 旧版 1-1 等关卡原本就有必经收费房，只核对关闭随从不会断路。
                if (!visited.add(key) || !id.startsWith("legacy/") && node.type() == NodeData.NodeType.COST) continue;
                var next = stage.getReachableFrom(key);
                if (next.isEmpty()) return;
                if (node.hasBranches()) {
                    for (var door : BranchDoors.compute(node, solo, ignored -> false, null)) {
                        if (door.state() == BranchDoors.State.LIT && next.contains(door.target())) queue.add(door.target());
                    }
                } else queue.addAll(next);
            }
            fail(id + " 无随从、无装备时没有可用出口，已检查 " + visited);
        });
    }

    @Test
    void firstEscortHasTwoDestroyerWavesAndContinuesToC() throws Exception {
        loadBundledData();
        StageData stage = DungeonRegistry.INSTANCE.getStage("1-2");
        NodeData node = stage.nodes().get("A");
        assertTrue(node.completesByArrival());
        assertArrayEquals(new int[]{184, 0, 0}, node.escort().targetOffset());
        assertEquals("hud.piranportr.dungeon.objective.escort", NodeCaption.objectiveKey(stage, node));
        assertEquals(2, node.waves());
        for (int wave = 1; wave <= 2; wave++) {
            String set = com.piranport.dungeon.instance.NodeBattleField.waveSet(node, wave);
            assertEquals(java.util.List.of(new EnemySetData.SpawnEntry("piranportr:deep_ocean_destroyer", 1, false)),
                    DungeonRegistry.INSTANCE.getEnemySet(set).spawnList());
        }
        assertEquals(java.util.Set.of("B", "R"), stage.getReachableFrom("A"));
        for (String branch : stage.getReachableFrom("A")) {
            assertEquals(java.util.Set.of("C"), stage.getReachableFrom(branch));
        }
        assertTrue(stage.getReachableFrom("C").isEmpty());
    }

    @Test
    void escortOffersTwoIndependentPathsToTheCheckpoint() throws Exception {
        loadBundledData();
        StageData stage = DungeonRegistry.INSTANCE.getStage("6-2");
        assertEquals(3, stage.nodes().get("A").waves());
        assertEquals(NodeData.NodeType.DETOUR, stage.nodes().get("C").type());
        for (String route : java.util.List.of("C", "B")) {
            DungeonInstance instance = new DungeonInstance(UUID.randomUUID(), "6-2", 0);
            instance.setState(DungeonInstance.State.ACTIVE);
            assertTrue(instance.beginNode("A"));
            assertTrue(instance.clearNode("A"));
            assertTrue(DungeonEntryRules.canEnter(instance, stage, route));
            assertTrue(instance.beginNode(route));
            assertFalse(DungeonEntryRules.canEnter(instance, stage, "D"));
            assertTrue(instance.clearNode(route));
            assertFalse(instance.clearNode(route));
            assertTrue(DungeonEntryRules.canEnter(instance, stage, "D"));
        }
    }

    @Test
    void patrolLowersEnemyDifficultyWithoutReducingTutorialSupport() throws Exception {
        loadBundledData();
        StageData patrol = DungeonRegistry.INSTANCE.getStage("1-1");
        // 关卡兜底与战斗节点均为 0.7，不能叠乘，也不能缩减教学补给。
        assertEquals(0.70f, patrol.difficultyScale());
        assertEquals(java.util.List.of(new NodeData.RewardEntry("minecraft:iron_ingot", 8),
                new NodeData.RewardEntry("minecraft:coal", 4)), patrol.nodes().get("B").rewards());
        for (String id : java.util.List.of("A", "D", "E")) {
            NodeData node = patrol.nodes().get(id);
            assertEquals(0.70, node.difficultyScale(), 1e-6, id);
            assertEquals(0.70, DungeonScaling.effectiveDifficulty(node.difficultyScale(), patrol.difficultyScale()), 1e-6, id);
            assertEquals(1, node.waves());
            assertTrue(node.requiresAllEnemies(patrol));
        }
        assertEquals("B", patrol.nodes().get("A").branchDefault());
        assertTrue(patrol.getReachableFrom("C").contains("E"));
        assertFalse(patrol.getReachableFrom("C").contains("D"));
    }

    @Test
    void bundledDungeonDataFormsAValidCompleteSnapshot() throws Exception {
        loadBundledData();
        assertTrue(DungeonRegistry.INSTANCE.hasStage("1-1"));
        assertFalse(DungeonRegistry.INSTANCE.getSortedChapters().isEmpty());
        int branching = 0;
        for (int chapter = 1; chapter <= 7; chapter++) {
            for (int index = 1; index <= (chapter == 5 || chapter == 7 ? 5 : 4); index++) {
                StageData stage = DungeonRegistry.INSTANCE.getStage(chapter + "-" + index);
                assertNotNull(stage);
                if (stage.nodes().values().stream().anyMatch(NodeData::hasBranches)) branching++;
                for (NodeData node : stage.nodes().values()) {
                    if (node.enemies() != null) for (int wave = 1; wave <= node.waves(); wave++) {
                        String set = com.piranport.dungeon.instance.NodeBattleField.waveSet(node, wave);
                        assertNotNull(DungeonRegistry.INSTANCE.getEnemySet(set), set);
                    }
                    if (node.type() == NodeData.NodeType.BATTLE && node.escort() == null)
                        assertTrue(node.requiresAllEnemies(stage));
                }
            }
        }
        assertEquals(30, branching);
        StageData finale = DungeonRegistry.INSTANCE.getStage("7-3");
        assertEquals(java.util.List.of("D"), java.util.List.copyOf(finale.bossNodes()));
        NodeData battle = finale.nodes().get("D");
        assertEquals(NodeData.NodeType.BOSS, battle.type());
        assertTrue(battle.script() == null || battle.script().isEmpty());
        EnemySetData pair = DungeonRegistry.INSTANCE.getEnemySet(battle.enemies());
        assertEquals(new EnemySetData.SpawnEntry("piranportr:deep_ocean_bismarck", 1), pair.flagship());
        assertEquals(java.util.List.of(new EnemySetData.SpawnEntry("piranportr:deep_ocean_savoy", 1, true)), pair.spawnList());
        assertTrue(DungeonNodeOverrides.aggregateSpawnCounts(pair).isEmpty());
        StageData crossroads = DungeonRegistry.INSTANCE.getStage("4-1");
        assertEquals(16, crossroads.nodes().get("A").flagRadius(crossroads));
        assertEquals(0, crossroads.nodes().get("B").flagRadius(crossroads));
        assertEquals(0, crossroads.nodes().get("C").flagRadius(crossroads));
        assertTrue(crossroads.nodes().get("C").requiresAllEnemies(crossroads));
        assertEquals(java.util.Set.of("B", "C"), crossroads.getReachableFrom(crossroads.startNode()));
    }

    @Test
    void invalidReferencePreservesPreviousSnapshotAndIndexes() {
        loader.apply(validResources(), null, null);
        StageData original = DungeonRegistry.INSTANCE.getStage("test");
        assertTrue(original.getReachableFrom("A").contains("B"));
        Map<ResourceLocation, JsonElement> invalid = validResources();
        invalid.get(id("stages/test")).getAsJsonObject().addProperty("start_node", "missing");

        assertThrows(IllegalArgumentException.class, () -> loader.apply(invalid, null, null));

        assertSame(original, DungeonRegistry.INSTANCE.getStage("test"));
        assertTrue(original.getReachableFrom("A").contains("B"));
    }

    @Test
    void malformedNestedRewardRejectsEntireReload() {
        loader.apply(validResources(), null, null);
        StageData original = DungeonRegistry.INSTANCE.getStage("test");
        Map<ResourceLocation, JsonElement> invalid = validResources();
        invalid.get(id("stages/test")).getAsJsonObject().add("first_clear_rewards",
                JsonParser.parseString("[{\"item\":\"minecraft:diamond\"}]"));

        assertThrows(IllegalArgumentException.class, () -> loader.apply(invalid, null, null));
        assertSame(original, DungeonRegistry.INSTANCE.getStage("test"));
    }

    @Test
    void duplicateLogicalIdsAreRejectedInsteadOfDependingOnIterationOrder() {
        Map<ResourceLocation, JsonElement> invalid = validResources();
        invalid.put(id("stages/duplicate"), invalid.get(id("stages/test")).deepCopy());
        assertThrows(IllegalArgumentException.class, () -> loader.apply(invalid, null, null));
        assertFalse(DungeonRegistry.INSTANCE.hasStage("test"));
    }

    @Test
    void successfulReloadReplacesTopologyCache() {
        loader.apply(validResources(), null, null);
        DungeonRegistry.INSTANCE.getStage("test").getReachableFrom("A");
        Map<ResourceLocation, JsonElement> changed = validResources();
        changed.get(id("stages/test")).getAsJsonObject().add("edges", JsonParser.parseString("[]"));

        loader.apply(changed, null, null);

        assertTrue(DungeonRegistry.INSTANCE.getStage("test").getReachableFrom("A").isEmpty());
    }

    /**
     * 副本/20 §4.6 回归：terrain_type 写在关卡顶层，必须下发到该关每个节点。
     * 曾经的 bug 是加载器只读节点级字段，25 个关卡的顶层声明被静默丢弃，
     * 所有节点回退 T1_OCEAN——玩家打完七章只看得到同一种地形。
     */
    @Test
    void stageLevelTerrainTypePropagatesToEveryNode() {
        loader.apply(terrainResources("T5", ""), null, null);
        StageData stage = DungeonRegistry.INSTANCE.getStage("test");
        for (NodeData node : stage.nodes().values()) {
            assertEquals(TerrainType.T5_FORTRESS_REEF, node.terrainType(),
                    "节点 " + node.nodeId() + " 应继承关卡级地形");
        }
    }

    @Test
    void nodeLevelTerrainTypeOverridesStageLevel() {
        loader.apply(terrainResources("T3", ",\"terrain_type\":\"T2\""), null, null);
        StageData stage = DungeonRegistry.INSTANCE.getStage("test");
        assertEquals(TerrainType.T2_ISLAND_REEFS, stage.nodes().get("A").terrainType(),
                "节点级 terrain_type 应覆盖关卡级");
        assertEquals(TerrainType.T3_WRECKAGE, stage.nodes().get("B").terrainType(),
                "未写节点级 terrain_type 的节点仍继承关卡级");
    }

    /** 地形写错一个字不该静默变成大海：无法识别必须拒绝整批加载。 */
    @Test
    void unrecognizedStageTerrainTypeRejectsReload() {
        assertThrows(IllegalArgumentException.class,
                () -> loader.apply(terrainResources("T7", ""), null, null));
        assertFalse(DungeonRegistry.INSTANCE.hasStage("test"));
    }

    private static Map<ResourceLocation, JsonElement> terrainResources(String stageTerrain, String nodeExtra) {
        Map<ResourceLocation, JsonElement> resources = new HashMap<>();
        resources.put(id("chapters/test"), JsonParser.parseString("""
                {"chapter_id":"test","display_name":"test","stages":["test"]}
                """));
        resources.put(id("stages/test"), JsonParser.parseString("""
                {"stage_id":"test","chapter":"test","display_name":"test","start_node":"A",
                 "terrain_type":"%s",
                 "nodes":{"A":{"type":"resource"%s},"B":{"type":"resource"}},
                 "edges":[{"from":"A","to":"B"}],"boss_nodes":[]}
                """.formatted(stageTerrain, nodeExtra)));
        return resources;
    }

    /** 护航是节点级字段：只有声明 escort 的节点带运输船，其余节点为 null。 */
    @Test
    void escortParsesOnlyOnDeclaringNode() {
        loader.apply(escortResources("[0, 0, -40]"), null, null);
        StageData stage = DungeonRegistry.INSTANCE.getStage("test");
        NodeData.EscortSpec escort = stage.nodes().get("A").escort();
        assertEquals("piranportr:deep_ocean_transport", escort.entityId());
        assertArrayEquals(new int[]{0, 0, -40}, escort.targetOffset());
        assertNull(stage.nodes().get("B").escort());
    }

    @Test
    void escortTargetOffsetMustBeThreeComponents() {
        assertThrows(IllegalArgumentException.class,
                () -> loader.apply(escortResources("[0, -40]"), null, null));
        assertFalse(DungeonRegistry.INSTANCE.hasStage("test"));
    }

    /** 迂回：type 为 detour 的节点带 detour 对象，玩家抵达目标点即过关，不需要运输船。 */
    @Test
    void detourParsesOnDetourNode() {
        loader.apply(singleNodeResources("{\"type\":\"detour\","
                + "\"detour\":{\"target_offset\":[0,0,60]}}"), null, null);
        NodeData node = DungeonRegistry.INSTANCE.getStage("test").nodes().get("A");
        assertEquals(NodeData.NodeType.DETOUR, node.type());
        assertArrayEquals(new int[]{0, 0, 60}, node.detour().targetOffset());
        assertNull(node.escort());
        assertTrue(node.completesByArrival());
    }

    @Test
    void detourTypeRequiresDetourObject() {
        assertThrows(IllegalArgumentException.class,
                () -> loader.apply(singleNodeResources("{\"type\":\"detour\"}"), null, null));
        assertFalse(DungeonRegistry.INSTANCE.hasStage("test"));
    }

    @Test
    void detourObjectRequiresDetourType() {
        assertThrows(IllegalArgumentException.class,
                () -> loader.apply(singleNodeResources("{\"type\":\"battle\","
                        + "\"detour\":{\"target_offset\":[0,0,60]}}"), null, null));
        assertFalse(DungeonRegistry.INSTANCE.hasStage("test"));
    }

    @Test
    void escortAndDetourCannotCoexistOnOneNode() {
        assertThrows(IllegalArgumentException.class,
                () -> loader.apply(singleNodeResources("{\"type\":\"detour\","
                        + "\"escort\":{\"entity\":\"piranportr:deep_ocean_transport\",\"target_offset\":[0,0,60]},"
                        + "\"detour\":{\"target_offset\":[0,0,60]}}"), null, null));
        assertFalse(DungeonRegistry.INSTANCE.hasStage("test"));
    }

    private static Map<ResourceLocation, JsonElement> singleNodeResources(String nodeJson) {
        Map<ResourceLocation, JsonElement> resources = new HashMap<>();
        resources.put(id("chapters/test"), JsonParser.parseString("""
                {"chapter_id":"test","display_name":"test","stages":["test"]}
                """));
        resources.put(id("stages/test"), JsonParser.parseString("""
                {"stage_id":"test","chapter":"test","display_name":"test","start_node":"A",
                 "nodes":{"A":%s,"B":{"type":"resource"}},
                 "edges":[{"from":"A","to":"B"}],"boss_nodes":[]}
                """.formatted(nodeJson)));
        return resources;
    }

    private static Map<ResourceLocation, JsonElement> escortResources(String targetOffset) {
        Map<ResourceLocation, JsonElement> resources = new HashMap<>();
        resources.put(id("chapters/test"), JsonParser.parseString("""
                {"chapter_id":"test","display_name":"test","stages":["test"]}
                """));
        resources.put(id("stages/test"), JsonParser.parseString("""
                {"stage_id":"test","chapter":"test","display_name":"test","start_node":"A",
                 "nodes":{"A":{"type":"battle","escort":{"entity":"piranportr:deep_ocean_transport",
                                "target_offset":%s}},"B":{"type":"resource"}},
                 "edges":[{"from":"A","to":"B"}],"boss_nodes":[]}
                """.formatted(targetOffset)));
        return resources;
    }

    private static Map<ResourceLocation, JsonElement> validResources() {
        Map<ResourceLocation, JsonElement> resources = new HashMap<>();
        resources.put(id("chapters/test"), JsonParser.parseString("""
                {"chapter_id":"test","display_name":"test","stages":["test"]}
                """));
        resources.put(id("stages/test"), JsonParser.parseString("""
                {"stage_id":"test","chapter":"test","display_name":"test","start_node":"A",
                 "nodes":{"A":{"type":"resource"},"B":{"type":"resource"}},
                 "edges":[{"from":"A","to":"B"}],"boss_nodes":[]}
                """));
        return resources;
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("piranportr", path);
    }
}
