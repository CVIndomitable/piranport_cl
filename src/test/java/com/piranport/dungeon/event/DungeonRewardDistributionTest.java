package com.piranport.dungeon.event;

import com.google.gson.JsonParser;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.saved.DungeonRaftRewards;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import com.piranport.registry.ModDataComponents;
import com.piranport.terminal.TerminalParameters;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class DungeonRewardDistributionTest {
    @Test void counterDeliversScaledSuppliesOnlyOnceAndKeepsOtherRewardsOnRaft() {
        var id = UUID.randomUUID();
        var raft = UUID.randomUUID();
        var ledger = new com.piranport.dungeon.saved.DungeonSettlementData();
        var data = new DungeonRaftRewards();
        var inventory = new java.util.ArrayList<ItemStack>();
        var items = RewardDispatcher.rollShare(List.of(new NodeData.RewardEntry("minecraft:iron_ingot", 8)),
                1.5, RandomSource.create(42));
        assertTrue(ledger.claimSettlement(id, "R"));
        RewardDispatcher.distribute(NodeData.NodeType.RESOURCE, items, inventory::add, loot -> data.collect(id, loot));
        assertFalse(ledger.claimSettlement(id, "R"));
        assertEquals(12, inventory.getFirst().getCount());
        inventory.getFirst().shrink(12);
        assertEquals("dungeon.piranportr.resource_collected", RewardDispatcher.supplyMessage(items, true));
        assertEquals("dungeon.piranportr.resource_teammate", RewardDispatcher.supplyMessage(items, false));
        assertEquals(0, data.unclaimed(id));
        var other = new ItemStack(Items.COAL, 4);
        RewardDispatcher.distribute(NodeData.NodeType.BATTLE, List.of(other), inventory::add, loot -> data.collect(id, loot));
        assertEquals(1, inventory.size());
        assertTrue(data.finish(id, raft, BlockPos.ZERO, 1));
        var contents = data.claim(id, raft).orElseThrow();
        assertEquals(1, contents.size());
        assertTrue(ItemStack.matches(other, contents.getFirst()));
    }

    @Test void missedTotemReportsEmptyToOperatorAndTeamWithoutRaftDeposit() {
        var items = RewardDispatcher.rollShare(List.of(new NodeData.RewardEntry("minecraft:totem_of_undying", 1, 0.15f)),
                1, RandomSource.create(42));
        RewardDispatcher.distribute(NodeData.NodeType.RESOURCE, items, stack -> fail(), loot -> fail());
        assertEquals("dungeon.piranportr.resource_empty", RewardDispatcher.supplyMessage(items, true));
        assertEquals("dungeon.piranportr.resource_empty", RewardDispatcher.supplyMessage(items, false));
    }


    @Test void followerSwitchControlsBothCoreAwardsWithoutTouchingOtherLoot() {
        var owner = UUID.randomUUID();
        var random = RandomSource.create(123);
        var loot = new java.util.ArrayList<ItemStack>();
        var material = new ItemStack(Items.IRON_INGOT, 3);
        loot.add(material);
        try {
            TerminalParameters.apply(Map.of(), 0);
            MainlineRewardService.addFollowerCores("1-1", owner, random, 1, loot);
            MainlineRewardService.addFollowerCores("7-5", owner, random, 2, loot);
            assertEquals(List.of(material), loot);
            TerminalParameters.apply(Map.of("global.followers.enabled", "true"), 1);
            MainlineRewardService.addFollowerCores("1-1", owner, random, 1, loot);
            assertEquals(2, loot.size());
            MainlineRewardService.addFollowerCores("7-5", owner, random, 2, loot);
            assertEquals(6, loot.size());
            var ids = new HashSet<UUID>();
            for (int i = 1; i < loot.size(); i++) {
                var state = loot.get(i).get(ModDataComponents.SHIPGIRL_STATE.get()).copyTag();
                assertEquals(owner, state.getUUID("Owner"));
                assertTrue(ids.add(state.getUUID("Identity")));
                if (i == 3 || i == 5) assertEquals(com.piranport.npc.shipgirl.ShipGirlRoster.PACHINA.id(), state.getString("Character"));
            }
            TerminalParameters.apply(Map.of("global.followers.enabled", "false"), 2);
            MainlineRewardService.addFollowerCores("7-5", owner, random, 1, loot);
            assertEquals(6, loot.size());
        } finally {
            TerminalParameters.clearServer();
        }
    }

    @Test void acquisitionHintsDistinguishEquipmentFromBlueprints() {
        assertEquals("4-4", MainlineRewardService.exampleRewardStage("japanese_triple_460mm_gun"));
        assertEquals("7-3", MainlineRewardService.exampleRewardStage("f2h_banshee"));
        assertEquals("7-1", MainlineRewardService.exampleRewardStage("torpedo_reload_blueprint"));
        assertEquals("4-2", MainlineRewardService.exampleRewardStage("improved_engine_blueprint"));
        assertEquals("", MainlineRewardService.exampleRewardStage("improved_engine"));
        assertEquals("", MainlineRewardService.exampleRewardStage("f4u_corsair_ice"));
    }

    @Test void goldenCatIncludesQuickRepairsWithEitherRation() {
        assertEquals(Map.of("piranportr:quick_repair", 2, "piranportr:exp_shell", 16, "minecraft:bread", 16),
                MainlineRewardService.goldenCatRewards(false));
        assertEquals(Map.of("piranportr:quick_repair", 2, "piranportr:exp_shell", 16, "piranportr_daily:toast_bread", 16),
                MainlineRewardService.goldenCatRewards(true));
    }

    @Test void quickRepairsRollOnlyOutsideGuaranteedStages() {
        var fixed = Map.of("1-3", 1, "2-3", 1, "3-3", 1, "4-3", 2, "5-4", 2, "6-2", 2, "7-4", 3);
        var chances = List.of(15, 25, 25, 35, 35, 50, 50);
        var expected = RandomSource.create(42);
        var actual = RandomSource.create(42);
        com.piranport.registry.DungeonKeyItems.MAINLINE_STAGES.forEach((chapter, stages) -> {
            for (String stage : stages) {
                for (int i = 0; i < 100; i++) {
                    int count = fixed.containsKey(stage) ? fixed.get(stage)
                            : (expected.nextInt(100) < chances.get(chapter - 1) ? 1 : 0);
                    assertEquals(count, MainlineRewardService.quickRepairCount(stage, chapter, actual), stage);
                }
            }
        });
        for (int i = 1; i <= 4; i++) {
            assertEquals(2, MainlineRewardService.quickRepairCount("delusion_" + i, -1, actual));
            assertEquals(3, MainlineRewardService.quickRepairCount("hell_" + i, -1, actual));
        }
        assertEquals(0, MainlineRewardService.quickRepairCount("ulan", -1, actual));
        assertEquals(expected.nextInt(), actual.nextInt());
    }

    @Test void rewardUsesFrozenPlayerScale() {
        var data = new com.piranport.dungeon.saved.DungeonRaftRewards();
        UUID id = UUID.randomUUID();
        assertTrue(data.finish(id, UUID.randomUUID(), BlockPos.ZERO, 2.5));
        var loaded = com.piranport.dungeon.saved.DungeonRaftRewards.load(data.save(new net.minecraft.nbt.CompoundTag(), null), null);
        assertEquals(2.5, loaded.rewardScale(id));
        for (int n = 1; n <= 5; n++) {
            assertEquals(new int[]{0, 3, 4, 6, 7, 7}[n], RewardDispatcher.quantity(3,
                    com.piranport.dungeon.instance.DungeonScaling.healthScale(n)));
        }
    }
    @BeforeAll
    static void bootstrap() {
        ModRegistryFixture.bootstrap();
    }

    @Test
    void firstClearRequiresFinalBattlePresence() {
        assertFalse(DungeonSettlementService.participated(false, 4, 4));
        assertFalse(DungeonSettlementService.participated(true, 4, 5));
        assertTrue(DungeonSettlementService.participated(true, 4, 4));
    }

    @Test
    void everyMainlineRewardIsRegistered() {
        var errors = new java.util.ArrayList<String>();
        MainlineRewardService.validateRewardItems(errors);
        assertTrue(errors.isEmpty(), errors.toString());
    }

    @Test
    void oldKeyProgressAndPersonalBranchChoicesRoundTrip() {
        var codec = com.piranport.dungeon.key.DungeonProgress.CODEC;
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        var old = codec.parse(ops, JsonParser.parseString("{\"current_node\":\"A\"}")).getOrThrow();
        assertTrue(old.branchChoices().isEmpty());
        var progress = new com.piranport.dungeon.key.DungeonProgress("A", java.util.Set.of("A"),
                java.util.Set.of("A"), 1200L, true,
                Map.of(UUID.randomUUID(), Map.of("A", "B"), UUID.randomUUID(), Map.of("A", "C")));
        assertEquals(progress, codec.parse(ops, codec.encodeStart(ops, progress).getOrThrow()).getOrThrow());
        var buffer = io.netty.buffer.Unpooled.buffer();
        try {
            var stream = com.piranport.dungeon.key.DungeonProgress.STREAM_CODEC;
            stream.encode(buffer, progress);
            assertEquals(progress, stream.decode(buffer));
        } finally {
            buffer.release();
        }
    }

    @Test
    void interruptedDeliveryKeepsOnlyOutstandingItemsForOriginalRecipient() {
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var data = new DungeonRaftRewards();
        UUID id = UUID.randomUUID(), raft = UUID.randomUUID(), owner = UUID.randomUUID();
        data.collect(id, List.of(new ItemStack(Items.DIAMOND, 3)));
        assertTrue(data.finish(id, raft, BlockPos.ZERO, 1));
        assertTrue(data.start(id, raft, owner, "1-1", List.of(new ItemStack(Items.IRON_INGOT)), 2));
        assertFalse(data.start(id, raft, UUID.randomUUID(), "1-1", List.of(), 2));
        data.resume(owner, stack -> stack.is(Items.DIAMOND), stage -> { throw new AssertionError(); });
        var loaded = DungeonRaftRewards.load(data.save(new CompoundTag(), registries), registries);
        var results = new java.util.ArrayList<String>();
        for (UUID player : List.of(UUID.randomUUID(), owner, owner)) {
            loaded.resume(player, stack -> {
                assertEquals(owner, player);
                assertTrue(stack.is(Items.IRON_INGOT));
                return results.add("iron");
            }, results::add);
        }
        assertEquals(List.of("iron", "1-1", "1-1"), results);
    }

    @Test
    void sharedRaftPersistsUntilOneClaimAndCannotRespawnAfterPickup() {
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var data = new DungeonRaftRewards();
        UUID id = UUID.randomUUID(), raft = UUID.randomUUID();
        data.collect(id, List.of(new ItemStack(Items.DIAMOND, 3)));
        assertTrue(data.pendingSpawns().isEmpty());
        data = DungeonRaftRewards.load(data.save(new CompoundTag(), registries), registries);
        data.collect(id, List.of(new ItemStack(Items.IRON_INGOT, 4)));
        assertTrue(data.finish(id, raft, BlockPos.ZERO, 2.5));
        assertFalse(data.finish(id, UUID.randomUUID(), BlockPos.ZERO, 2.5));
        data.spawned(id);
        data.retry(id, raft);
        assertEquals(1, data.pendingSpawns().size());
        data = DungeonRaftRewards.load(data.save(new CompoundTag(), registries), registries);
        assertTrue(data.claim(id, UUID.randomUUID()).isEmpty());
        var items = data.claim(id, raft).orElseThrow();
        assertEquals(2, items.size());
        assertEquals(3, items.getFirst().getCount());
        assertEquals(4, items.getLast().getCount());
        data.retry(id, raft);
        assertTrue(data.pendingSpawns().isEmpty());
        assertTrue(data.claim(id, raft).isEmpty());
        var restored = DungeonRaftRewards.load(data.save(new CompoundTag(), registries), registries);
        assertFalse(restored.finish(id, UUID.randomUUID(), BlockPos.ZERO, 2.5));
    }

    @Test
    void copyHasIndependentRaftAndNoNodeLootStillAllowsFinalClaim() {
        var data = new DungeonRaftRewards();
        UUID id = UUID.randomUUID(), copy = UUID.randomUUID(), raft = UUID.randomUUID();
        data.finish(id, UUID.randomUUID(), BlockPos.ZERO, 2.5);
        data.finish(copy, raft, BlockPos.ZERO, 2.5);
        data.purge(id);
        assertEquals(1, data.unclaimed(copy));
        assertTrue(data.claim(copy, raft).orElseThrow().isEmpty());
        assertTrue(data.claim(copy, raft).isEmpty());
    }

    @Test
    void rewardScalingFloorsAtBaseAndSplitsLargeCounts() {
        var rewards = List.of(new NodeData.RewardEntry("minecraft:iron_ingot", 33),
                new NodeData.RewardEntry("minecraft:diamond", 1, 0));
        var random = RandomSource.create(7);
        assertEquals(33, RewardDispatcher.rollShare(rewards, 1.0, random).getFirst().getCount());
        assertEquals(List.of(64, 18), RewardDispatcher.rollShare(rewards, 2.5, random).stream()
                .map(ItemStack::getCount).toList());
    }

    @Test
    void vanillaStructurePoolsCoverEveryBlueprintInTheirTierExceptTheExclusiveReload() throws Exception {
        for (var tier : Map.of("improved", Rarity.UNCOMMON, "advanced", Rarity.RARE).entrySet()) {
            var expected = new HashSet<String>();
            BuiltInRegistries.ITEM.entrySet().forEach(entry -> {
                var id = entry.getKey().location();
                if (id.getNamespace().equals("piranportr") && id.getPath().endsWith("_blueprint")
                        && !id.getPath().equals("torpedo_reload_blueprint")
                        && !id.getPath().endsWith("_weapon_blueprint")
                        && !List.of("medium_artillery_blueprint", "large_artillery_blueprint").contains(id.getPath())
                        && entry.getValue().getDefaultInstance().getRarity() == tier.getValue()) {
                    expected.add(id.toString());
                }
            });
            var poolPath = Path.of("src/main/resources/data/piranportr/loot_table/chests",
                    "blueprint_" + tier.getKey() + ".json");
            var pools = JsonParser.parseString(Files.readString(poolPath)).getAsJsonObject().getAsJsonArray("pools");
            assertEquals(1, pools.size());
            var pool = pools.get(0).getAsJsonObject();
            assertEquals(1, pool.get("rolls").getAsInt());
            var actual = new HashSet<String>();
            for (var element : pool.getAsJsonArray("entries")) {
                var item = element.getAsJsonObject();
                assertEquals(1, item.get("weight").getAsInt());
                assertTrue(actual.add(item.get("name").getAsString()));
            }
            assertEquals(expected, actual);
        }
    }

    @Test
    void chapterSummariesKeepCategoriesAndRespectBlueprintTiers() {
        assertTrue(MainlineRewardService.blueprintChoices("2-1").isEmpty());
        var chapterFive = MainlineRewardService.blueprintChoices("5-5");
        assertEquals(7, chapterFive.get(MainlineRewardService.Category.AIRCRAFT).size());
        assertEquals(6, chapterFive.size());
        List<Item> advanced = MainlineRewardService.blueprintChoices("7-3").values().stream()
                .flatMap(List::stream).toList();
        assertEquals(advanced.size(), advanced.stream().distinct().count());
        assertTrue(advanced.stream().allMatch(blueprint -> blueprint.getDefaultInstance().getRarity() == Rarity.RARE));
        assertTrue(advanced.stream().noneMatch(blueprint -> BuiltInRegistries.ITEM.getKey(blueprint)
                .getPath().equals("torpedo_reload_blueprint")));
    }
}
