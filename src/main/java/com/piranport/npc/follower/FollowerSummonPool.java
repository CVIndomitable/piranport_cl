package com.piranport.npc.follower;

import static com.piranport.config.ModEquipmentConfig.FOLLOWERS_ENABLED;

import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.network.FollowerOfferPayload;
import com.piranport.npc.shipgirl.ShipGirlEntity;
import com.piranport.registry.ModEntityTypes;
import com.piranport.registry.ModItems;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

    private record Offer(UUID id, List<Candidate> candidates, int slots, List<Integer> selected,
                         long expires, java.util.function.Consumer<List<Integer>> confirm) {}

    private FollowerSummonPool() {}

    /** 有确定编成时直接续接入场，空名单也算已确认。仅随机征召需要等待玩家选择。 */
    static Optional<List<Integer>> automaticRecruits(String stage, int slots, boolean skipTutorial) {
        if (!FOLLOWERS_ENABLED.get() || slots <= 0) return Optional.of(List.of());
        List<Candidate> tutorial = TUTORIAL.get(stage);
        if (skipTutorial || tutorial == null) return Optional.empty();
        return Optional.of(tutorial.stream().limit(slots).map(candidate -> -candidate.skin()).toList());
    }

    public static void plan(ServerPlayer player, StageData stage, int slots, boolean skipTutorial,
                            java.util.function.Consumer<List<Integer>> confirm) {
        close(player);
        var automatic = automaticRecruits(stage.stageId(), slots, skipTutorial);
        if (automatic.isPresent()) {
            confirm.accept(automatic.get());
            return;
        }
        show(player, new Offer(UUID.randomUUID(), draw(player, stage), slots, List.of(),
                player.serverLevel().getGameTime() + OFFER_TICKS, confirm));
    }

    private static int remaining(ServerPlayer player, UUID instance) {
        return DungeonFollowerManager.PRIVATE_SLOTS
                - DungeonFollowerManager.getFollowers(player.serverLevel(), instance, player.getUUID()).size();
    }

    private static void show(ServerPlayer player, Offer offer) {
        OFFERS.put(player.getUUID(), offer);
        var options = offer.candidates().stream().map(candidate -> {
            var costs = candidate.hull().cost().entrySet().stream()
                    .map(entry -> new ItemStack(entry.getKey(), entry.getValue())).toList();
            return new FollowerOfferPayload.Option(candidate.skin(), candidate.hull().name(), costs);
        }).toList();
        PacketDistributor.sendToPlayer(player, new FollowerOfferPayload(
                offer.id(), offer.slots() - offer.selected().size(), options));
    }

    private static List<Candidate> draw(ServerPlayer player, StageData stage) {
        var info = StageFormationInfo.from(stage);
        var available = new ArrayList<>(POOL);
        var choices = new ArrayList<Candidate>(5);
        if (info.asw()) addChoice(player, available, choices, Hull.DD);
        if (info.aa()) addChoice(player, available, choices, Hull.CL);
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
        if (!FOLLOWERS_ENABLED.get() || !player.isAlive() || player.isSpectator()
                || player.serverLevel().getGameTime() > offer.expires()) return;
        if (selection == -1) {
            offer.confirm().accept(offer.selected());
            return;
        }
        if (selection < 0 || selection >= offer.candidates().size() || offer.selected().size() >= offer.slots()) return;
        var selected = new ArrayList<>(offer.selected());
        selected.add(offer.candidates().get(selection).skin());
        if (!canAfford(player, selected)) {
            player.displayClientMessage(Component.translatable("dungeon.piranportr.followers.unaffordable"), true);
            selected.removeLast();
        }
        show(player, new Offer(UUID.randomUUID(), offer.candidates(), offer.slots(),
                List.copyOf(selected), offer.expires(), offer.confirm()));
    }

    public static boolean canAfford(ServerPlayer player, List<Integer> recruits) {
        var costs = new HashMap<Item, Integer>();
        for (int skin : recruits) {
            if (skin <= 0) continue;
            candidate(skin).hull().cost().forEach((item, count) -> costs.merge(item, count, Integer::sum));
        }
        return costs.entrySet().stream().allMatch(entry ->
                player.getInventory().countItem(entry.getKey()) >= entry.getValue());
    }

    private static Candidate candidate(int skin) {
        return POOL.stream().filter(candidate -> candidate.skin() == Math.abs(skin)).findFirst().orElseThrow();
    }

    public static void deploy(ServerPlayer player, DungeonInstance instance, StageData stage, GlobalPos anchor,
                              List<Integer> recruits) {
        if (!FOLLOWERS_ENABLED.get() || recruits.isEmpty() || anchor == null
                || instance.getState() == DungeonInstance.State.COMPLETED || !canAfford(player, recruits)) return;
        int slots = remaining(player, instance.getInstanceId());
        for (int skin : recruits) {
            if (slots <= 0) break;
            Candidate candidate = candidate(skin);
            if (!summon(player, instance.getInstanceId(), stage, anchor, candidate)) continue;
            slots--;
            if (skin > 0) candidate.hull().cost().forEach((item, count) -> player.getInventory().clearOrCountMatchingItems(
                    stack -> stack.is(item), count, player.getInventory()));
        }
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
                .map(name -> BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("piranportr", name)))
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
