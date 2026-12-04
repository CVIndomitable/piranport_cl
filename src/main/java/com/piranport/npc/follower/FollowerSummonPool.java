package com.piranport.npc.follower;

import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.network.FollowerOfferPayload;
import com.piranport.npc.shipgirl.ShipGirlEntity;
import com.piranport.registry.ModEntityTypes;
import com.piranport.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class FollowerSummonPool {
    private enum Hull {
        DD(16, 8, 10, "us_twin_5inch_gun", "triple_533mm_torpedo", "depth_charge_launcher_improved", "standard_sonar"),
        CL(24, 12, 12, "us_triple_6inch_gun", "depth_charge_launcher", "us_quad_bofors_40mm", "us_twin_oerlikon_20mm"),
        CA(24, 12, 12, "us_triple_8inch_gun", "us_triple_8inch_gun", "us_twin_bofors_40mm"),
        BB(32, 16, 10, "british_twin_15inch_gun", "british_twin_15inch_gun", "medium_armor_plate"),
        CV(32, 16, 10, "f4f_wildcat", "sbd_dauntless", "tbd_devastator"),
        SS(10, 4, 10, "quad_533mm_torpedo", "quad_533mm_torpedo");

        final int health;
        final int armor;
        final int fuel;
        final List<String> equipment;

        Hull(int health, int armor, int fuel, String... equipment) {
            this.health = health;
            this.armor = armor;
            this.fuel = fuel;
            this.equipment = List.of(equipment);
        }

        Map<Item, Integer> cost() {
            Item fuelItem = ModItems.FUEL.get();
            return switch (this) {
                case BB -> Map.of(fuelItem, fuel, Items.IRON_INGOT, 10);
                case CV -> Map.of(fuelItem, fuel, ModItems.ALUMINUM_INGOT.get(), 10);
                default -> Map.of(fuelItem, fuel);
            };
        }
    }

    private record Candidate(int skin, Hull hull) {}
    private static final List<Candidate> POOL = List.of(
            new Candidate(4, Hull.CV), new Candidate(5, Hull.DD), new Candidate(6, Hull.DD),
            new Candidate(8, Hull.DD), new Candidate(10, Hull.CA), new Candidate(12, Hull.CL),
            new Candidate(13, Hull.DD), new Candidate(14, Hull.CL), new Candidate(17, Hull.SS),
            new Candidate(18, Hull.CV), new Candidate(19, Hull.DD), new Candidate(20, Hull.CV),
            new Candidate(21, Hull.DD), new Candidate(22, Hull.DD), new Candidate(23, Hull.BB));
    private static final Map<String, List<Candidate>> TUTORIAL = Map.of(
            "1-1", List.of(new Candidate(12, Hull.CL)), "1-2", List.of(new Candidate(5, Hull.DD)),
            "1-3", List.of(new Candidate(12, Hull.CL), new Candidate(5, Hull.DD)),
            "1-4", List.of(new Candidate(12, Hull.CL)));
    private static final Map<UUID, Offer> OFFERS = new HashMap<>();
    private static final int OFFER_TICKS = 20 * 120;

    private record Offer(UUID id, UUID instance, StageData stage, BlockPos spawn, GlobalPos anchor,
                         List<Candidate> candidates, long expires) {}

    private FollowerSummonPool() {}

    public static void open(ServerPlayer player, DungeonInstance instance, StageData stage,
                            BlockPos spawn, GlobalPos anchor) {
        close(player);
        if (anchor == null || instance.getState() == DungeonInstance.State.COMPLETED) return;
        if (remaining(player, instance.getInstanceId()) <= 0) return;
        List<Candidate> tutorial = TUTORIAL.get(stage.stageId());
        if (tutorial != null) {
            for (Candidate candidate : tutorial) {
                if (remaining(player, instance.getInstanceId()) == 0) break;
                summon(player, instance.getInstanceId(), stage, anchor, candidate);
            }
            return;
        }
        send(player, instance.getInstanceId(), stage, spawn, anchor);
    }

    private static int remaining(ServerPlayer player, UUID instance) {
        return DungeonFollowerManager.PRIVATE_SLOTS
                - DungeonFollowerManager.getFollowers(player.serverLevel(), instance, player.getUUID()).size();
    }

    private static void send(ServerPlayer player, UUID instance, StageData stage, BlockPos spawn, GlobalPos anchor) {
        var candidates = draw(player, stage);
        Offer offer = new Offer(UUID.randomUUID(), instance, stage, spawn, anchor, candidates,
                player.serverLevel().getGameTime() + OFFER_TICKS);
        show(player, offer);
    }

    private static void show(ServerPlayer player, Offer offer) {
        OFFERS.put(player.getUUID(), offer);
        var options = offer.candidates().stream().map(candidate -> {
            var costs = candidate.hull().cost().entrySet().stream()
                    .map(entry -> new ItemStack(entry.getKey(), entry.getValue())).toList();
            return new FollowerOfferPayload.Option(candidate.skin(), candidate.hull().name(), costs);
        }).toList();
        PacketDistributor.sendToPlayer(player, new FollowerOfferPayload(
                offer.id(), remaining(player, offer.instance()), options));
    }

    private static List<Candidate> draw(ServerPlayer player, StageData stage) {
        boolean antiAir = false;
        boolean asw = false;
        for (var node : stage.nodes().values()) {
            for (var branch : node.branches()) {
                antiAir |= "防空".equals(branch.role()) || "aa".equals(branch.role());
                asw |= "反潜".equals(branch.role()) || "asw".equals(branch.role());
            }
            var set = node.enemies() == null ? null : DungeonRegistry.INSTANCE.getEnemySet(node.enemies());
            if (set == null) continue;
            var enemies = new ArrayList<>(set.spawnList());
            if (set.flagship() != null) enemies.add(set.flagship());
            for (var enemy : enemies) {
                antiAir |= enemy.entity().contains("carrier");
                asw |= enemy.entity().contains("submarine");
            }
        }
        var available = new ArrayList<>(POOL);
        var choices = new ArrayList<Candidate>(5);
        if (asw) addChoice(player, available, choices, Hull.DD);
        if (antiAir) addChoice(player, available, choices, Hull.CL);
        while (choices.size() < 5) addChoice(player, available, choices, null);
        for (int i = choices.size() - 1; i > 0; i--) {
            java.util.Collections.swap(choices, i, player.getRandom().nextInt(i + 1));
        }
        return List.copyOf(choices);
    }

    private static void addChoice(ServerPlayer player, List<Candidate> available, List<Candidate> choices, Hull hull) {
        var eligible = available.stream().filter(candidate -> hull == null || candidate.hull() == hull).toList();
        Candidate selected = eligible.get(player.getRandom().nextInt(eligible.size()));
        available.remove(selected);
        choices.add(selected);
    }

    public static void choose(ServerPlayer player, UUID id, int selection) {
        Offer offer = OFFERS.get(player.getUUID());
        if (offer == null || !offer.id().equals(id)) return;
        close(player);
        if (selection < 0 || selection >= offer.candidates().size() || !player.isAlive() || player.isSpectator()
                || player.serverLevel().getGameTime() > offer.expires()
                || player.distanceToSqr(Vec3.atBottomCenterOf(offer.spawn())) > 64) return;
        var instance = DungeonInstanceManager.get(player.serverLevel()).getInstanceForPlayer(player);
        if (instance == null || !instance.getInstanceId().equals(offer.instance())
                || instance.getState() == DungeonInstance.State.COMPLETED || remaining(player, offer.instance()) <= 0) return;
        Candidate candidate = offer.candidates().get(selection);
        Map<Item, Integer> cost = candidate.hull().cost();
        for (var entry : cost.entrySet()) {
            if (player.getInventory().countItem(entry.getKey()) < entry.getValue()) {
                player.displayClientMessage(Component.translatable("dungeon.piranport.followers.unaffordable"), true);
                show(player, offer);
                return;
            }
        }
        if (summon(player, offer.instance(), offer.stage(), offer.anchor(), candidate)) {
            cost.forEach((item, count) -> player.getInventory().clearOrCountMatchingItems(
                    stack -> stack.is(item), count, player.getInventory()));
        }
        if (remaining(player, offer.instance()) > 0) send(player, offer.instance(), offer.stage(), offer.spawn(), offer.anchor());
    }

    private static boolean summon(ServerPlayer player, UUID instance, StageData stage,
                                  GlobalPos anchor, Candidate candidate) {
        var level = player.serverLevel();
        ShipGirlEntity girl = ModEntityTypes.SHIP_GIRL.get().create(level);
        if (girl == null) return false;
        var landing = DungeonFollowerManager.safePosition(level, girl,
                player.position().add(player.getRandom().nextBoolean() ? 2 : -2, 0, 1), false);
        if (landing == null) return false;
        int[] equipment = candidate.hull().equipment.stream()
                .map(name -> BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("piranport", name)))
                .mapToInt(BuiltInRegistries.ITEM::getId).toArray();
        girl.setSkinVariant(candidate.skin());
        girl.configureTemporary(player.getUUID(), stage.difficultyScale(), equipment);
        girl.attachToDungeon(instance, anchor, level.getGameTime());
        girl.getAttribute(Attributes.MAX_HEALTH).setBaseValue(candidate.hull().health);
        girl.getAttribute(Attributes.ARMOR).setBaseValue(candidate.hull().armor);
        girl.setHealth(girl.getMaxHealth());
        girl.moveTo(landing.x, landing.y, landing.z, player.getYRot(), 0);
        return level.addFreshEntity(girl);
    }

    public static void close(ServerPlayer player) {
        OFFERS.remove(player.getUUID());
    }

    public static void clear() {
        OFFERS.clear();
    }
}
