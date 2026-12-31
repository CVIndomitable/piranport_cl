package com.piranport.dungeon.event;

import static com.piranport.config.ModEquipmentConfig.FOLLOWERS_ENABLED;

import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.key.DungeonKeyItem;
import com.piranport.registry.DungeonKeyItems;
import com.piranport.registry.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.util.RandomSource;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 副本/21 主线奖励：每次通关发本关对应的材料、蓝图与下一关钥匙，章末额外发奖章。
 * <p>节点自身的 {@code rewards} 由 {@link DungeonSettlementService} 另行发放，不走这里。
 * 活动 {@code goldencatcat}、彩蛋 {@code ulan} 与《副本/18》的妄想舰队/地狱群岛
 * 是特例，不套主线表。</p>
 */
public final class MainlineRewardService {
    private MainlineRewardService() {}

    // 校验和发奖按同一张表选择口粮。缺少港湾生活时暂沿用测试版的原版面包数量。
    static Map<String, Integer> goldenCatRewards(boolean hasToast) {
        var rewards = new java.util.LinkedHashMap<String, Integer>();
        rewards.put("piranportr:exp_shell", 16);
        rewards.put("piranportr:quick_repair", 2);
        rewards.put(hasToast ? "piranportr_daily:toast_bread" : "minecraft:bread", 16);
        return rewards;
    }

    private static Map<String, Integer> goldenCatRewards() {
        return goldenCatRewards(BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse("piranportr_daily:toast_bread")));
    }

    /** 材料区间含两端，按《副本/21》材料包表。 */
    private record Amount(String item, int min, int max) {}

    private static final Map<String, List<Amount>> BOSS_DROPS = Map.of(
            "4-4", List.of(fixed("japanese_triple_460mm_gun")),
            "6-3", List.of(fixed("soviet_triple_460mm_gun"), fixed("british_twin_20inch_gun"),
                    fixed("sextuple_61cm_torpedo_launcher_93m3")),
            "7-1", List.of(fixed("septuple_torpedo_launcher"), fixed("torpedo_reload_blueprint")),
            "7-3", List.of(fixed("f2h_banshee"), fixed("xa2j_bomber"), fixed("sky_pirate_torpedo")),
            "7-5", List.of(fixed("us_twin_20inch_gun"), fixed("japanese_triple_72cm_torpedo"),
                    fixed("quad_type0_72cm_torpedo"), fixed("clt_quad_torpedo_launcher_type0"),
                    fixed("septuple_torpedo_launcher_93m3"), new Amount("confidential_cargo", 4, 7)));

    private static Amount fixed(String item) {
        return new Amount(item, 1, 1);
    }

    private static final Map<Integer, List<Amount>> MATERIAL_POOLS = Map.of(
            1, List.of(new Amount("minecraft:iron_ingot", 12, 20),
                    new Amount("minecraft:coal", 8, 16),
                    new Amount("minecraft:copper_ingot", 4, 8)),
            2, List.of(new Amount("minecraft:iron_ingot", 16, 28),
                    new Amount("minecraft:copper_ingot", 8, 12),
                    new Amount("minecraft:gunpowder", 8, 16),
                    new Amount("piranportr:aluminum_ingot", 4, 8)),
            3, List.of(new Amount("minecraft:iron_ingot", 24, 36),
                    new Amount("piranportr:aluminum_ingot", 8, 16),
                    new Amount("minecraft:gunpowder", 12, 20),
                    new Amount("minecraft:redstone", 8, 16)),
            4, List.of(new Amount("minecraft:iron_ingot", 32, 48),
                    new Amount("piranportr:aluminum_ingot", 12, 20),
                    new Amount("minecraft:gold_ingot", 4, 8),
                    new Amount("piranportr:fuel", 4, 8)),
            5, List.of(new Amount("minecraft:iron_ingot", 40, 56),
                    new Amount("minecraft:diamond", 1, 3),
                    new Amount("minecraft:gold_ingot", 6, 12),
                    new Amount("piranportr:fuel", 6, 12)),
            6, List.of(new Amount("minecraft:iron_ingot", 48, 64),
                    new Amount("minecraft:diamond", 2, 4),
                    new Amount("minecraft:ghast_tear", 1, 2),
                    new Amount("minecraft:shulker_shell", 1, 2),
                    new Amount("piranportr:fuel", 8, 16)),
            7, List.of(new Amount("minecraft:iron_ingot", 48, 64),
                    new Amount("minecraft:netherite_scrap", 1, 2),
                    new Amount("minecraft:echo_shard", 1, 3),
                    new Amount("minecraft:ghast_tear", 1, 3),
                    new Amount("minecraft:shulker_shell", 1, 2),
                    new Amount("piranportr:fuel", 8, 16))
    );

    /**
     * 《副本/18》活动关每次通关发燃料桶。航空燃料已按《舰装/02》并入燃料桶，
     * 所以「燃料桶 ×8 + 航空燃料 ×4」在这里直接记成 ×12。
     */
    private static final Map<String, Integer> EVENT_FUEL_REWARDS = Map.of(
            "delusion_1", 8, "delusion_2", 12, "delusion_3", 16, "delusion_4", 20,
            "hell_1", 8, "hell_2", 12, "hell_3", 16, "hell_4", 20);

    /** 通关后直接塞进背包的下一关钥匙；第 4 关没有后继，两场也不交叉。 */
    private static final Map<String, String> EVENT_NEXT_KEYS = Map.of(
            "delusion_1", "delusion_2", "delusion_2", "delusion_3", "delusion_3", "delusion_4",
            "hell_1", "hell_2", "hell_2", "hell_3", "hell_3", "hell_4");

    /** 关卡额外补给，既不算进材料包，也不替代蓝图与勋章。 */
    private static final Map<String, Amount> STAGE_EXTRAS = Map.of(
            "1-1", new Amount("piranportr:medium_he_shell", 8, 8),
            "1-3", new Amount("minecraft:gunpowder", 8, 8),
            "1-4", new Amount("minecraft:copper_ingot", 8, 8),
            "2-1", new Amount("minecraft:gunpowder", 12, 12),
            "2-2", new Amount("piranportr:aluminum_ingot", 8, 8),
            "2-3", new Amount("piranportr:aluminum_ingot", 8, 8),
            "2-4", new Amount("piranportr:fuel", 4, 4)
    );

    enum Category {
        GUN, TORPEDO_533, TORPEDO_610, CIWS, AIRCRAFT, ENGINE, RADAR, SONAR, ASW, AMMO, MISSILE
    }

    private static final List<String> MISSILE_LAUNCHERS = List.of(
            "ship_rocket_launcher", "seacat_launcher", "sea_dart_launcher",
            "terrier_launcher", "mk14_harpoon_launcher", "sy1_launcher");
    private static final Map<Category, List<String>> MISSILE_POOL = Map.of(Category.MISSILE, MISSILE_LAUNCHERS);
    private static final List<String> CHAPTER_FIVE = List.of("5-1", "5-2", "5-3", "5-4");
    private static final List<String> ADVANCED_SOURCES =
            List.of("5-1", "5-2", "5-3", "5-4", "6-1", "6-2", "6-3", "6-4", "7-1", "7-2");

    private static final Map<String, Map<Category, List<String>>> BLUEPRINT_POOLS = Map.ofEntries(
            Map.entry("3-1", Map.of(
                    Category.GUN, List.of("oto_twin_76mm_rapid_gun", "type79_twin_100mm_gun"),
                    Category.AMMO, List.of("small_type3_shell", "medium_type3_shell", "large_type3_shell"))),
            Map.entry("3-2", Map.of(
                    Category.GUN, List.of("bofors_twin_120mm_gun", "us_twin_5inch_dp_gun"))),
            Map.entry("3-3", Map.of(
                    Category.GUN, List.of("us_triple_6inch_gun", "mk16_triple_6inch_gun_flashless"))),
            Map.entry("3-4", Map.of(
                    Category.GUN, List.of("german_twin_203mm_gun", "soviet_triple_180mm_gun"))),
            Map.entry("4-1", Map.of(
                    Category.GUN, List.of("us_triple_8inch_gun", "german_triple_283mm_gun"),
                    Category.TORPEDO_533, List.of("quintuple_533mm_torpedo", "quintuple_533mm_torpedo_mk17",
                            "quintuple_21in_torpedo_mk35"),
                    Category.CIWS, List.of("french_quad_37mm_aa", "us_quad_bofors_40mm"))),
            Map.entry("4-2", Map.of(
                    Category.GUN, List.of("us_triple_12inch_gun", "italian_triple_320mm_gun"),
                    Category.TORPEDO_533, List.of("quintuple_torpedo_launcher_53_56", "quintuple_torpedo_launcher_53_65"),
                    Category.AIRCRAFT, List.of("btd_destroyer"),
                    Category.ENGINE, List.of("improved_engine", "advanced_engine"),
                    Category.RADAR, List.of("improved_surface_radar", "improved_aa_radar"),
                    Category.CIWS, List.of("octuple_pom_pom_40mm"))),
            Map.entry("4-3", Map.of(
                    Category.GUN, List.of("british_quad_14inch_gun", "british_twin_15inch_gun_kai",
                            "italian_triple_381mm_gun"),
                    Category.TORPEDO_610, List.of("quad_61cm_torpedo", "torpedo_launcher_61cm_type9"),
                    Category.CIWS, List.of("japanese_28_tube_aa_rocket"))),
            Map.entry("4-4", Map.of(
                    Category.GUN, List.of("us_twin_16inch_gun_kai", "us_triple_16inch_gun_mk6",
                            "british_triple_16inch_gun_kai", "british_single_18inch_gun",
                            "us_twin_18inch_gun"),
                    Category.CIWS, List.of("sm24_zif_twin_57mm"))),
            Map.entry("5-1", Map.of(
                    Category.GUN, List.of("british_twin_3inch_rapid_gun", "type79b_twin_100mm_gun",
                            "twin_5inch_l54_dp_gun"),
                    Category.TORPEDO_610, List.of("quintuple_61cm_torpedo"),
                    Category.ASW, List.of("depth_charge_launcher_advanced"),
                    Category.AMMO, List.of("small_vt_shell"),
                    Category.RADAR, List.of("advanced_surface_radar", "advanced_aa_radar"),
                    Category.AIRCRAFT, List.of("f4u_corsair", "saiun_recon"))),
            Map.entry("5-2", Map.of(
                    Category.GUN, List.of("improved_triple_6inch_gun", "triple_152mm_dp_gun_46",
                            "swedish_triple_152mm_gun"),
                    Category.RADAR, List.of("improved_fire_control_radar"),
                    Category.AIRCRAFT, List.of("f6f_hellcat_rocket", "suisei_bomber"))),
            Map.entry("5-3", Map.of(
                    Category.GUN, List.of("soviet_improved_triple_180mm_gun", "italian_twin_203mm_gun",
                            "german_triple_203mm_gun"),
                    Category.AIRCRAFT, List.of("tenzan_torpedo", "tbf_torpedo"))),
            Map.entry("5-4", Map.of(
                    Category.GUN, List.of("us_triple_14inch_gun_kai", "british_quad_14inch_gun_284"),
                    Category.AIRCRAFT, List.of("tbf_asw"))),
            Map.entry("6-1", Map.of(
                    Category.GUN, List.of("italian_triple_381mm_gun_kai", "german_twin_406mm_gun",
                            "us_triple_16inch_gun_mk7", "german_skc40_triple_420mm_gun",
                            "french_quad_380mm_gun"),
                    Category.RADAR, List.of("advanced_fire_control_radar"),
                    Category.SONAR, List.of("improved_sonar"),
                    Category.CIWS, List.of("ak230", "british_sextuple_bofors_40mm"))),
            Map.entry("6-2", Map.of(
                    Category.MISSILE, List.of("ship_rocket_launcher", "seacat_launcher", "sea_dart_launcher"),
                    Category.CIWS, List.of("sm20_zif_quad_45mm", "bofors_m1951_twin_57mm"))),
            Map.entry("6-3", Map.of(
                    Category.TORPEDO_610, List.of("japanese_sextuple_61cm_torpedo"),
                    Category.CIWS, List.of("zif75_quad_57mm"))),
            Map.entry("6-4", Map.of(
                    Category.AIRCRAFT, List.of("seiun_kai_bomber", "b25_bomber", "reppu", "seafang", "xf5u"),
                    Category.CIWS, List.of("us_twin_3inch_aa"))),
            Map.entry("7-1", Map.of(
                    Category.MISSILE, List.of("terrier_launcher", "mk14_harpoon_launcher"),
                    Category.AIRCRAFT, List.of("wyvern", "f4u7", "skyraider"),
                    Category.SONAR, List.of("advanced_sonar"))),
            Map.entry("7-2", Map.of(
                    Category.MISSILE, List.of("sy1_launcher"),
                    Category.AIRCRAFT, List.of("tenga", "ryusei"))),
            Map.entry("7-4", MISSILE_POOL),
            Map.entry("7-5", MISSILE_POOL)
    );

    private static final Map<String, List<String>> AIRCRAFT_DROPS = Map.of(
            "3-1", List.of("f4u_corsair", "saiun_recon"),
            "3-2", List.of("f6f_hellcat_rocket", "suisei_bomber"),
            "3-3", List.of("tenzan_torpedo", "tbf_torpedo"),
            "3-4", List.of("tbf_asw")
    );

    /** 思索只提示一个可获得该物品的关卡，不改变结算或抽取权重。 */
    public static String exampleRewardStage(String path) {
        var fixed = BOSS_DROPS.entrySet().stream()
                .filter(entry -> entry.getValue().stream().anyMatch(drop -> drop.item().equals(path)))
                .map(Map.Entry::getKey).sorted().findFirst();
        if (fixed.isPresent()) return fixed.get();
        if (!path.endsWith("_blueprint")) return "";
        String base = path.substring(0, path.length() - "_blueprint".length());
        return BLUEPRINT_POOLS.entrySet().stream()
                .filter(entry -> entry.getValue().values().stream().anyMatch(pool -> pool.contains(base)))
                .map(Map.Entry::getKey).sorted().findFirst().orElse("");
    }

    /** 商品目录按内容来源判断，与购买者个人进度无关。 */
    public static boolean hasMainlineBlueprint(String equipmentId) {
        return BLUEPRINT_POOLS.values().stream()
                .flatMap(categories -> categories.values().stream())
                .anyMatch(pool -> pool.contains(equipmentId));
    }

    public static void validateRewardItems(List<String> errors) {
        var ids = new java.util.TreeSet<String>();
        MATERIAL_POOLS.values().forEach(pool -> pool.forEach(a -> ids.add(a.item())));
        STAGE_EXTRAS.values().forEach(a -> ids.add(a.item()));
        BOSS_DROPS.values().forEach(pool -> pool.forEach(a -> ids.add(a.item())));
        AIRCRAFT_DROPS.values().forEach(ids::addAll);
        BLUEPRINT_POOLS.values().forEach(categories -> categories.values().forEach(
                pool -> pool.forEach(base -> ids.add(base + "_blueprint"))));
        ids.addAll(goldenCatRewards().keySet());
        ids.addAll(List.of("fuel", "elite_damage_control"));
        for (String id : ids) {
            ResourceLocation key = parse(id);
            if (key == null || !BuiltInRegistries.ITEM.containsKey(key) || BuiltInRegistries.ITEM.get(key) == Items.AIR) {
                errors.add("主线奖励物品未注册: " + id);
            }
        }
    }

    static Map<Category, List<Item>> blueprintChoices(String stageId) {
        List<String> sources = switch (stageId) {
            case "5-5" -> CHAPTER_FIVE;
            case "7-3" -> ADVANCED_SOURCES;
            default -> List.of(stageId);
        };
        Map<Category, List<Item>> choices = new EnumMap<>(Category.class);
        for (Category category : Category.values()) {
            List<Item> pool = sources.stream()
                    .flatMap(stage -> BLUEPRINT_POOLS.getOrDefault(stage, Map.of())
                            .getOrDefault(category, List.of()).stream())
                    .distinct()
                    .map(base -> BuiltInRegistries.ITEM.get(parse(base + "_blueprint")))
                    .filter(item -> item != Items.AIR)
                    .filter(item -> !"7-3".equals(stageId) || item.getDefaultInstance().getRarity() == Rarity.RARE)
                    .toList();
            if (!pool.isEmpty()) choices.put(category, pool);
        }
        return choices;
    }

    /**
     * 仅对首次成功拾取本实例奖励竹筏的玩家执行一次。
     */
    static void rollForRecipient(ServerPlayer player, StageData stage, double scale, List<ItemStack> result) {
        String stageId = stage.stageId();
        if ("goldencatcat".equals(stageId)) {
            goldenCatRewards().forEach((id, count) -> give(player, scale, id, count, result));
            return;
        }
        if ("ulan".equals(stageId)) {
            give(player, scale, "piranportr:fuel", 4, result);
            return;
        }

        int chapter = chapterNumber(stage.chapter());
        give(player, scale, "piranportr:quick_repair", quickRepairCount(stageId, chapter, player.getRandom()), result);

        // 《副本/18》妄想舰队和地狱群岛另发燃料桶及下一关钥匙。
        Integer eventFuel = EVENT_FUEL_REWARDS.get(stageId);
        if (eventFuel != null) {
            give(player, scale, "piranportr:fuel", eventFuel, result);
            String nextStage = EVENT_NEXT_KEYS.get(stageId);
            if (nextStage != null) {
                ItemStack key = new ItemStack(ModItems.DUNGEON_KEY.get());
                DungeonKeyItem.setStageId(key, nextStage);
                giveScaled(player, scale, key, result);
            }
            return;
        }

        if (chapter < 1 || chapter > 7) return;

        if (chapter >= 3 && player.getRandom().nextFloat() < 0.10F) {
            ItemStack skill = com.piranport.skill.SkillEnchantments.rollBook(player.registryAccess(), player.getRandom());
            if (!skill.isEmpty()) giveScaled(player, scale, skill, result);
        }

        addFollowerCores(stageId, player.getUUID(), player.getRandom(), scale, result);

        // 材料包：从本章池独立抽 2 次，允许重复。
        List<Amount> pool = MATERIAL_POOLS.get(chapter);
        if (pool != null && !pool.isEmpty()) {
            for (int i = 0; i < 2; i++) {
                Amount a = pool.get(player.getRandom().nextInt(pool.size()));
                give(player, scale, a.item(), roll(player.getRandom(), a), result);
            }
        }

        // 下一关钥匙和章末奖章分别发放，最后一关只发奖章。
        String nextStage = DungeonKeyItems.nextStage(stageId);
        if (nextStage != null) {
            giveScaled(player, scale, new ItemStack(DungeonKeyItems.stageKey(nextStage)), result);
        }
        if (DungeonKeyItems.isFinalStage(stageId)) {
            giveMedal(player, chapter, scale, result);
        }

        Amount extra = STAGE_EXTRAS.get(stageId);
        if (extra != null) give(player, scale, extra.item(), roll(player.getRandom(), extra), result);

        // 4-3 及以后，每次通关独立 40% 给精英损害管制小队 ×1。
        if (chapter > 4 || (chapter == 4 && stageNumber(stageId) >= 3)) {
            if (player.getRandom().nextFloat() < 0.40f) {
                give(player, scale, "piranportr:elite_damage_control", 1, result);
            }
        }

        List<String> aircraft = AIRCRAFT_DROPS.get(stageId);
        if (aircraft != null && player.getRandom().nextFloat() < 0.15f) {
            give(player, scale, aircraft.get(player.getRandom().nextInt(aircraft.size())), 1, result);
        }
        giveBossDrops(player, stageId, scale, result);

        // 1-4 独立发放空白 ulan 钥匙。
        if ("1-4".equals(stageId)) {
            ItemStack key = new ItemStack(ModItems.DUNGEON_KEY.get());
            DungeonKeyItem.setStageId(key, "ulan");
            giveScaled(player, scale, key, result);
        }
    }

    /** 《副本/21、18》先确定整队基础量，固定补给关不参与概率抽取。 */
    static int quickRepairCount(String stageId, int chapter, RandomSource random) {
        if (EVENT_FUEL_REWARDS.containsKey(stageId)) {
            return stageId.startsWith("hell_") ? 3 : 2;
        }
        if (!DungeonKeyItems.ALL_STAGES.contains(stageId)) return 0;
        return switch (stageId) {
            case "1-3", "2-3", "3-3" -> 1;
            case "4-3", "5-4", "6-2" -> 2;
            case "7-4" -> 3;
            default -> {
                int percent = switch (chapter) {
                    case 1 -> 15;
                    case 2, 3 -> 25;
                    case 4, 5 -> 35;
                    case 6, 7 -> 50;
                    default -> 0;
                };
                yield random.nextInt(100) < percent ? 1 : 0;
            }
        };
    }

    private static int chapterNumber(String chapter) {
        if (chapter == null || !chapter.matches("chapter_[1-7]")) return -1;
        return Integer.parseInt(chapter.substring(8));
    }

    private static int stageNumber(String stageId) {
        int dash = stageId == null ? -1 : stageId.indexOf('-');
        if (dash < 0) return 0;
        try {
            return Integer.parseInt(stageId.substring(dash + 1));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static int roll(RandomSource random, Amount a) {
        return a.min() + (a.max() > a.min() ? random.nextInt(a.max() - a.min() + 1) : 0);
    }

    private static void giveMedal(ServerPlayer player, int chapter, double scale, List<ItemStack> result) {
        ItemStack medal = switch (chapter) {
            case 1 -> new ItemStack(ModItems.DEPLOY_MEDAL_CH1.get());
            case 2 -> new ItemStack(ModItems.DEPLOY_MEDAL_CH2.get());
            case 3 -> new ItemStack(ModItems.DEPLOY_MEDAL_CH3.get());
            case 4 -> new ItemStack(ModItems.DEPLOY_MEDAL_CH4.get());
            case 5 -> new ItemStack(ModItems.DEPLOY_MEDAL_CH5.get());
            case 6 -> new ItemStack(ModItems.DEPLOY_MEDAL_CH6.get());
            case 7 -> new ItemStack(ModItems.DEPLOY_MEDAL_CH7.get());
            default -> ItemStack.EMPTY;
        };
        if (!medal.isEmpty()) giveScaled(player, scale, medal, result);
    }

    private static void giveBossDrops(ServerPlayer player, String stageId, double scale, List<ItemStack> result) {
        for (Amount drop : BOSS_DROPS.getOrDefault(stageId, List.of())) {
            give(player, scale, drop.item(), roll(player.getRandom(), drop), result);
        }
    }

    private static void give(ServerPlayer player, double scale, String id, int count, List<ItemStack> result) {
        if (count <= 0) return;
        ResourceLocation rl = parse(id);
        if (rl == null) return;
        Item item = BuiltInRegistries.ITEM.get(rl);
        if (item == Items.AIR) {
            com.piranport.PiranPort.LOGGER.warn("主线奖励物品未注册，跳过: {}", id);
            return;
        }
        int remaining = RewardDispatcher.quantity(count, scale);
        int limit = item.getDefaultInstance().getMaxStackSize();
        while (remaining > 0) {
            int batch = Math.min(remaining, limit);
            giveStack(player, new ItemStack(item, batch), result);
            remaining -= batch;
        }
    }

    private static void giveScaled(ServerPlayer player, double scale, ItemStack stack, List<ItemStack> result) {
        int count = RewardDispatcher.quantity(stack.getCount(), scale);
        while (count > 0) {
            int batch = Math.min(count, stack.getMaxStackSize());
            giveStack(player, stack.copyWithCount(batch), result);
            count -= batch;
        }
    }

    static void addFollowerCores(String stageId, java.util.UUID owner, RandomSource random,
                                 double scale, List<ItemStack> result) {
        if (!FOLLOWERS_ENABLED.get()) return;
        var character = com.piranport.npc.shipgirl.ShipGirlRoster.roll(random);
        // 每枚核心必须有独立身份，复制物品组件会使两个随从共享同一个 UUID。
        for (int i = 0; i < RewardDispatcher.quantity(1, scale); i++) {
            result.add(com.piranport.item.ShipGirlCoreItem.create(character, owner));
            if ("7-5".equals(stageId)) {
                result.add(com.piranport.item.ShipGirlCoreItem.create(
                        com.piranport.npc.shipgirl.ShipGirlRoster.PACHINA, owner));
            }
        }
    }

    private static void giveStack(ServerPlayer player, ItemStack stack, List<ItemStack> result) {
        if (stack.isEmpty()) return;
        result.add(stack.copy());
    }

    private static ResourceLocation parse(String id) {
        if (id == null || id.isEmpty()) return null;
        return ResourceLocation.tryParse(id.indexOf(':') >= 0 ? id : "piranportr:" + id);
    }
}
