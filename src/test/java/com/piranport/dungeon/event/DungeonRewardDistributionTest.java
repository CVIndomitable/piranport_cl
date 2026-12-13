package com.piranport.dungeon.event;

import com.google.gson.JsonParser;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.saved.DungeonRaftRewards;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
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
    @BeforeAll
    static void bootstrap() {
        ModRegistryFixture.bootstrap();
    }

    @Test
    void nodeSharesFollowAllPastEntrantsAfterReload() {
        var manager = new DungeonInstanceManager();
        var instance = new DungeonInstance(UUID.randomUUID(), "1-1", 0);
        var pos = new BlockPos(instance.getRegionOriginX() + 512, 64, instance.getRegionOriginZ() + 512);
        UUID first = UUID.randomUUID();
        manager.recordEntry(instance, first, Level.OVERWORLD, pos);
        assertTrue(instance.getPlayerUuids().isEmpty());
        manager.recordEntry(instance, first, DungeonEventHandler.DUNGEON_DIMENSION, pos);
        var entries = List.of(new NodeData.RewardEntry("minecraft:diamond", 1));
        var random = RandomSource.create(5);
        var early = DungeonRewardRaft.rollMemberShares(instance, entries, 1, random);
        for (int i = 0; i < 4; i++) {
            manager.recordEntry(instance, UUID.randomUUID(), DungeonEventHandler.DUNGEON_DIMENSION, pos);
        }
        var restored = DungeonInstance.load(instance.save());
        var later = DungeonRewardRaft.rollMemberShares(restored, entries, 1, random);
        assertEquals(java.util.Set.of(first), early.keySet());
        assertEquals(5, later.size());
        assertTrue(later.get(first).get(0).is(Items.DIAMOND));
        manager.recordEntry(restored, first, DungeonEventHandler.DUNGEON_DIMENSION, pos);
        assertEquals(5, restored.getPlayerUuids().size());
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
    void memberSharesSurviveReloadAndCanEachOpenOnlyOnce() {
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        UUID instance = UUID.randomUUID();
        UUID raft = UUID.randomUUID();
        UUID first = UUID.randomUUID();
        UUID offline = UUID.randomUUID();
        DungeonRaftRewards data = new DungeonRaftRewards();
        data.add(instance, raft, Map.of(first, List.of(new ItemStack(Items.IRON_INGOT, 12)),
                offline, List.of(new ItemStack(Items.GUNPOWDER, 8))));
        assertTrue(data.shares(instance, raft).get(first).open());
        data.shares(instance, raft).get(first).removeItem(0, 4);

        var loaded = DungeonRaftRewards.load(data.save(new CompoundTag(), registries), registries);
        var shares = loaded.shares(instance, raft);
        assertFalse(shares.get(first).open());
        assertEquals(8, shares.get(first).getItem(0).getCount());
        assertTrue(shares.get(offline).open());
        assertFalse(shares.get(offline).open());
        assertTrue(shares.get(offline).getItem(0).is(Items.GUNPOWDER));
        loaded.reset(instance);
        assertFalse(loaded.contains(instance, raft));
    }

    @Test
    void pendingRaftSurvivesRestartWithoutRerollAndClearsOnSpawnOrReset() {
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var data = new DungeonRaftRewards();
        UUID instance = UUID.randomUUID(), raft = UUID.randomUUID(), player = UUID.randomUUID();
        var pos = new net.minecraft.core.BlockPos(-512, 64, 128);
        data.add(instance, raft, Map.of(player, List.of(new ItemStack(Items.DIAMOND, 3))));
        data.queueSpawn(instance, raft, pos);
        var loaded = DungeonRaftRewards.load(data.save(new CompoundTag(), registries), registries);
        assertEquals(List.of(new DungeonRaftRewards.Pending(instance, raft, pos)), loaded.pendingSpawns());
        loaded.spawned(raft);
        assertTrue(loaded.pendingSpawns().isEmpty());
        assertEquals(3, loaded.shares(instance, raft).get(player).getItem(0).getCount());
        data.reset(instance);
        assertTrue(data.pendingSpawns().isEmpty());
    }

    @Test
    void unexpectedRemovalPreservesPrivateSharesButResetNeverRespawnsRaft() {
        var data = new DungeonRaftRewards();
        UUID instance = UUID.randomUUID(), raft = UUID.randomUUID();
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        var pos = new net.minecraft.core.BlockPos(20, 64, 30);
        data.add(instance, raft, Map.of(first, List.of(), second, List.of(new ItemStack(Items.DIAMOND, 4))));
        assertTrue(data.shares(instance, raft).get(first).open());
        data.queueSpawn(instance, raft, pos);
        data.queueSpawn(instance, raft, pos);
        assertEquals(1, data.pendingSpawns().size());
        data.spawned(raft);
        assertFalse(data.shares(instance, raft).get(first).open());
        var untouched = data.shares(instance, raft).get(second);
        assertFalse(untouched.opened());
        assertEquals(4, untouched.getItem(0).getCount());
        data.reset(instance);
        data.queueSpawn(instance, raft, pos);
        assertTrue(data.pendingSpawns().isEmpty());
        assertFalse(data.contains(instance, raft));
    }

    @Test
    void rewardScalingFloorsAtBaseAndSplitsLargeCounts() {
        var rewards = List.of(new NodeData.RewardEntry("minecraft:iron_ingot", 33),
                new NodeData.RewardEntry("minecraft:diamond", 1, 0));
        var random = RandomSource.create(7);
        assertEquals(33, RewardDispatcher.rollShare(rewards, 0.5, random).getFirst().getCount());
        assertEquals(List.of(64, 18), RewardDispatcher.rollShare(rewards, 2.5, random).stream()
                .map(ItemStack::getCount).toList());
    }

    @Test
    void vanillaStructurePoolsCoverEveryBlueprintInTheirTierExceptTheExclusiveReload() throws Exception {
        for (var tier : Map.of("improved", Rarity.UNCOMMON, "advanced", Rarity.RARE).entrySet()) {
            var expected = new HashSet<String>();
            BuiltInRegistries.ITEM.entrySet().forEach(entry -> {
                var id = entry.getKey().location();
                if (id.getNamespace().equals("piranport") && id.getPath().endsWith("_blueprint")
                        && !id.getPath().equals("torpedo_reload_blueprint")
                        && !id.getPath().endsWith("_weapon_blueprint")
                        && !List.of("medium_artillery_blueprint", "large_artillery_blueprint").contains(id.getPath())
                        && entry.getValue().getDefaultInstance().getRarity() == tier.getValue()) {
                    expected.add(id.toString());
                }
            });
            var poolPath = Path.of("src/main/resources/data/piranport/loot_table/chests",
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
