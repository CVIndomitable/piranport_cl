package com.piranport.handler;

import com.piranport.PiranPort;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.config.TerminalConfigValue;
import com.piranport.dungeon.event.MainlineRewardService;
import com.piranport.registry.ModItems;
import com.piranport.registry.ModVillagerProfessions;
import com.piranport.registry.WeaponItems;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * 皮兰港村民交易表（依据：策划决策/经济/02-皮兰港村民职业与交易.md）。
 *
 * <p>负责武器匠和后勤员，农夫与食物交易由港湾生活提供。
 * 战利品（{@code hentai_trophy}）是独立货币：只出现在支付侧，不与绿宝石互换。
 * 战利品交易补货次数 {@link #TROPHY_USES} 低于绿宝石交易，防止刷运输舰买空后期内容。
 *
 * <p>商品池按注册表过滤：文档里「注册前不出现」的机体（梭鱼、Ju87C）与尚未注册的
 * 命名鱼雷不会静默替换成别的物品，只会从池中缺席。
 */
@EventBusSubscriber(modid = PiranPort.MOD_ID)
public class VillagerTradeHandler {

    /** 生存模式仅由专家武器匠出售。Shift 来源与 JEI 共用这份名单和基础价。 */
    public static final List<String> SPECIAL_WEAPONS = List.of(
            "hatsuyuki_main_gun", "taihou_umbrella", "mysterious_weapon",
            "richelieu_command_sword", "shoukaku_scythe", "eugen_shield",
            "gungnir", "unicorn_harp", "kirin_headband");
    public static final int SPECIAL_WEAPON_PRICE = 12;

    /** 等级经验（村民侧），按原版各级经验量级取。 */
    private static final int[] XP = {0, 2, 10, 20, 15, 30};
    /** 绿宝石交易补货前最大次数（终端可调，global.villager_trade.emerald_uses，默认 12）。 */
    static final TerminalConfigValue<Integer> EMERALD_USES = ModEquipmentConfig.VILLAGER_EMERALD_USES;
    /** 回收（卖给村民换绿宝石）交易补货前最大次数（终端可调，默认 16）。 */
    static final TerminalConfigValue<Integer> RECYCLE_USES = ModEquipmentConfig.VILLAGER_RECYCLE_USES;
    /** 战利品交易补货前最大次数，设计上应低于绿宝石交易（终端可调，默认 3）。 */
    static final TerminalConfigValue<Integer> TROPHY_USES = ModEquipmentConfig.VILLAGER_TROPHY_USES;

    @SubscribeEvent
    public static void onVillagerTrades(VillagerTradesEvent event) {
        VillagerProfession type = event.getType();
        Int2ObjectMap<List<VillagerTrades.ItemListing>> trades = event.getTrades();
        if (type == ModVillagerProfessions.PORT_WEAPONSMITH.get()) {
            addWeaponsmith(trades);
        } else if (type == ModVillagerProfessions.PORT_QUARTERMASTER.get()) {
            addQuartermaster(trades);
        }
    }

    /** Villagers persist their selected offers, so restocking alone cannot apply the new prices. */
    @SubscribeEvent
    public static void updateSavedOffers(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Villager villager) || villager.level().isClientSide()
                || villager.isTrading()) return;
        var profession = villager.getVillagerData().getProfession();
        boolean weaponsmith = profession == ModVillagerProfessions.PORT_WEAPONSMITH.get();
        if (!weaponsmith && profession != ModVillagerProfessions.PORT_QUARTERMASTER.get()) return;
        String versionKey = "piranportTradeCatalog";
        if (villager.getPersistentData().getString(versionKey).equals(profession.name())) return;

        Int2ObjectMap<List<VillagerTrades.ItemListing>> catalog = new Int2ObjectOpenHashMap<>();
        for (int level = 1; level <= 5; level++) catalog.put(level, new ArrayList<>());
        if (weaponsmith) addWeaponsmith(catalog);
        else addQuartermaster(catalog);

        var offers = villager.getOffers();
        offers.replaceAll(old -> {
            for (int level = 1; level <= villager.getVillagerData().getLevel(); level++) {
                for (var listing : catalog.get(level)) {
                    if (listing instanceof CatalogTrade trade && trade.matches(old)) {
                        return trade.update(old);
                    }
                }
            }
            String id = BuiltInRegistries.ITEM.getKey(old.getResult().getItem()).getPath();
            if (weaponsmith && old.getXp() == XP[3] && old.getBaseCostA().is(ModItems.HENTAI_TROPHY.get())
                    && id.endsWith("_blueprint") && !catalog.get(3).isEmpty()) {
                // This slot held an old blueprint which no longer belongs to the mainline catalog.
                return ((CatalogTrade) catalog.get(3).getFirst()).updateWithRandomResult(old, villager.getRandom());
            }
            return old;
        });
        villager.getPersistentData().putString(versionKey, profession.name());
    }

    // ===== 一、皮兰港武器匠 =====
    private static void addWeaponsmith(Int2ObjectMap<List<VillagerTrades.ItemListing>> t) {
        // 新手：初期/标准武器。日本双联 127 的注册名在代码里是 japanese_127mm_twin_gun。
        addTrade(t.get(1), sellItem("minecraft:emerald", 8, "german_single_127mm_gun", 1, EMERALD_USES, 1));
        addTrade(t.get(1), sellItem("minecraft:emerald", 12, "japanese_127mm_twin_gun", 1, EMERALD_USES, 1));
        addTrade(t.get(1), sellItem("minecraft:emerald", 20, "torpedo_533mm", 8, EMERALD_USES, 1));

        // 学徒：标准飞机随机 1 架；回收铝锭与燃料。梭鱼、Ju87C 未注册，池里自动缺席。
        addTrade(t.get(2), sellRandomItem("minecraft:emerald", 20,
                pool("seafire", "zero_model52", "sbd_dauntless", "firefly_as_mk5", "barracuda", "ju87c"),
                1, EMERALD_USES, 2));
        addTrade(t.get(2), sellItem("minecraft:emerald", 16, "petrel_bomber", 1, EMERALD_USES, 2));
        addTrade(t.get(2), sellItem("minecraft:emerald", 16, "swordfish_torpedo", 1, EMERALD_USES, 2));
        addTrade(t.get(2), sellItem("piranportr:aluminum_ingot", 8, "minecraft:emerald", 1, RECYCLE_USES, 2));
        // 文档写作 fuel_bucket；当前只有燃料物品 fuel，按同一物品处理。
        addTrade(t.get(2), sellItem("piranportr:fuel", 4, "minecraft:emerald", 1, RECYCLE_USES, 2));

        // 老手：改良蓝图（火炮/鱼雷管/飞机/三式弹）与六件导弹发射器的先进蓝图。
        addTrade(t.get(3), sellRandomItem("piranportr:hentai_trophy", 4, improvedWeaponBlueprints(),
                1, TROPHY_USES, 3));
        addTrade(t.get(3), sellRandomItem("piranportr:hentai_trophy", 24,
                pool("ship_rocket_launcher_blueprint", "seacat_launcher_blueprint",
                        "sea_dart_launcher_blueprint", "terrier_launcher_blueprint",
                        "mk14_harpoon_launcher_blueprint", "sy1_launcher_blueprint"),
                1, TROPHY_USES, 3));

        // 每件单独作为候选，避免在成交时随机替换玩家选中的商品。
        for (String id : SPECIAL_WEAPONS) {
            addTrade(t.get(4), sellItem("piranportr:hentai_trophy", SPECIAL_WEAPON_PRICE, id, 1, TROPHY_USES, 4));
        }

        // 大师：无法合成的火炮 / 发射器 / 飞机，每次随机 1 件（与 Boss 掉落并行）。
        addTrade(t.get(5), sellRandomItem("piranportr:hentai_trophy", 32,
                pool("japanese_triple_460mm_gun", "soviet_triple_460mm_gun"),
                1, TROPHY_USES, 5));
        addTrade(t.get(5), sellRandomItem("piranportr:hentai_trophy", 48,
                pool("us_twin_20inch_gun", "british_twin_20inch_gun"),
                1, TROPHY_USES, 5));
        addTrade(t.get(5), sellRandomItem("piranportr:hentai_trophy", 48,
                pool("japanese_triple_72cm_torpedo", "quad_type0_72cm_torpedo",
                        "clt_quad_torpedo_launcher_type0", "sextuple_61cm_torpedo_launcher_93m3",
                        "septuple_torpedo_launcher", "septuple_torpedo_launcher_93m3",
                        "f2h_banshee", "xa2j_bomber", "sky_pirate_torpedo"),
                1, TROPHY_USES, 5));
    }

    // ===== 三、皮兰港后勤员 =====
    private static void addQuartermaster(Int2ObjectMap<List<VillagerTrades.ItemListing>> t) {
        // 新手：原料回收 + 基础消耗弹药。
        addTrade(t.get(1), sellItem("minecraft:gunpowder", 12, "minecraft:emerald", 1, RECYCLE_USES, 1));
        addTrade(t.get(1), sellItem("minecraft:copper_ingot", 8, "minecraft:emerald", 1, RECYCLE_USES, 1));
        addTrade(t.get(1), sellItem("minecraft:emerald", 6, "small_he_shell", 8, EMERALD_USES, 1));
        addTrade(t.get(1), sellItem("minecraft:emerald", 8, "small_ap_shell", 8, EMERALD_USES, 1));
        addTrade(t.get(1), sellItem("minecraft:emerald", 10, "medium_he_shell", 8, EMERALD_USES, 1));
        addTrade(t.get(1), sellItem("minecraft:emerald", 12, "medium_ap_shell", 8, EMERALD_USES, 1));

        // 学徒：航空弹药与深弹。
        addTrade(t.get(2), sellItem("minecraft:emerald", 16, "aerial_torpedo", 8, EMERALD_USES, 2));
        addTrade(t.get(2), sellItem("minecraft:emerald", 8, "aerial_bomb", 8, EMERALD_USES, 2));
        addTrade(t.get(2), sellItem("minecraft:emerald", 12, "depth_charge", 8, EMERALD_USES, 2));

        // 命名鱼雷、磁性/声导、610 标准与舰载火箭弹：绿宝石交易。
        addTrade(t.get(2), sellItem("minecraft:emerald", 20, "torpedo_533mm", 8, EMERALD_USES, 2));
        addTrade(t.get(2), sellRandomItem("minecraft:emerald", 80,
                pool("torpedo_533mm_g7a", "torpedo_533mm_mk14", "torpedo_530mm_type95",
                        "torpedo_533mm_53_38"), 8, EMERALD_USES, 2));
        addTrade(t.get(2), sellRandomItem("minecraft:emerald", 72,
                pool("magnetic_torpedo_533mm_g7a", "magnetic_torpedo_533mm_g7e"),
                8, EMERALD_USES, 2));
        addTrade(t.get(2), sellRandomItem("minecraft:emerald", 88,
                pool("acoustic_torpedo_533mm_g7e", "acoustic_torpedo_533mm_mk27"),
                8, EMERALD_USES, 2));
        addTrade(t.get(2), sellItem("minecraft:emerald", 96, "torpedo_610mm", 8, EMERALD_USES, 2));
        addTrade(t.get(2), sellItem("minecraft:emerald", 16, "rocket_ammo", 8, EMERALD_USES, 2));

        // 老手：VT 与三式弹蓝图，只卖蓝图不卖成品。
        addTrade(t.get(3), sellItem("piranportr:hentai_trophy", 4, "small_vt_shell_blueprint",
                1, TROPHY_USES, 3));
        addTrade(t.get(3), sellRandomItem("piranportr:hentai_trophy", 4,
                pool("small_type3_shell_blueprint", "medium_type3_shell_blueprint",
                        "large_type3_shell_blueprint"),
                1, TROPHY_USES, 3));

        // 专家：精英损管、九三式三型、零式。
        addTrade(t.get(4), sellItem("piranportr:hentai_trophy", 18, "elite_damage_control",
                1, TROPHY_USES, 4));
        addTrade(t.get(4), sellItem("piranportr:hentai_trophy", 8, "torpedo_610mm_type93_mk3",
                8, TROPHY_USES, 4));
        addTrade(t.get(4), sellItem("piranportr:hentai_trophy", 8, "torpedo_720mm_type0",
                8, TROPHY_USES, 4));

        // 大师：一式穿甲弹与超重弹。不出售 MK23、核航弹、机密货物和防空导弹成品。
        addTrade(t.get(5), sellItem("piranportr:hentai_trophy", 12, "type_1_ap_shell",
                8, TROPHY_USES, 5));
        addTrade(t.get(5), sellItem("piranportr:hentai_trophy", 12, "super_heavy_ap_shell",
                16, TROPHY_USES, 5));
    }

    // ===== 物品池 =====

    /** 按注册名取物品；缺失时返回 AIR，池构建阶段会被过滤掉。 */
    private static Item item(String id) {
        // 不带命名空间的一律按本模组解析；直接 tryParse 会把裸名当成 minecraft:。
        ResourceLocation key = id.contains(":")
                ? ResourceLocation.tryParse(id)
                : ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, id);
        return key == null ? Items.AIR : BuiltInRegistries.ITEM.get(key);
    }

    private static boolean exists(String id) {
        return item(id) != Items.AIR;
    }

    /** 过滤未注册物品后的候选池；空池不会生成交易。 */
    private static List<Supplier<? extends ItemLike>> pool(String... ids) {
        List<Supplier<? extends ItemLike>> out = new ArrayList<>();
        for (String id : ids) {
            if (exists(id)) out.add(() -> item(id));
        }
        return out;
    }

    /**
     * 武器匠老手档的改良蓝图池：火炮、鱼雷管、飞机，外加三式弹蓝图。
     * 声纳、雷达、引擎、深弹投射器和近防炮的蓝图不进武器匠的交易池。
     */
    private static List<Supplier<? extends ItemLike>> improvedWeaponBlueprints() {
        Set<String> ciws = WeaponItems.CIWS_ITEMS.stream()
                .map(holder -> holder.getId().getPath())
                .collect(Collectors.toSet());
        List<Supplier<? extends ItemLike>> out = new ArrayList<>();
        for (var entry : WeaponItems.EQUIPMENT_BLUEPRINTS.entrySet()) {
            String id = entry.getKey();
            if (!MainlineRewardService.hasMainlineBlueprint(id)
                    || id.contains("radar") || id.endsWith("_sonar") || id.contains("engine")
                    || id.contains("depth_charge") || ciws.contains(id)) {
                continue;
            }
            Item blueprint = entry.getValue().get();
            if (new ItemStack(blueprint).getRarity() != Rarity.UNCOMMON) continue;
            out.add(entry.getValue());
        }
        out.addAll(pool("small_type3_shell_blueprint", "medium_type3_shell_blueprint",
                "large_type3_shell_blueprint"));
        return out;
    }

    /** 商品缺失/池为空时构造结果为 null，直接跳过，不能把 null 塞进交易列表。 */
    private static void addTrade(List<VillagerTrades.ItemListing> list,
                                 VillagerTrades.ItemListing listing) {
        if (listing != null) list.add(listing);
    }

    // ===== 交易构造 =====

    /** 单输入交易：支付 costCount 个 cost，获得 resultCount 个 result。 */
    static VillagerTrades.ItemListing sell(Supplier<? extends ItemLike> cost, int costCount,
                                           Supplier<? extends ItemLike> result, int resultCount,
                                           TerminalConfigValue<Integer> maxUses, int level) {
        return sellRandom(cost, costCount, List.of(result), resultCount, maxUses, level);
    }

    /** 按注册名构造单输入交易；商品缺失时返回 null，调用方直接跳过。 */
    private static VillagerTrades.ItemListing sellItem(String costId, int costCount,
                                                       String resultId, int resultCount,
                                                       TerminalConfigValue<Integer> maxUses, int level) {
        if (!exists(costId) || !exists(resultId)) return null;
        return sell(() -> item(costId), costCount, () -> item(resultId), resultCount, maxUses, level);
    }

    /**
     * 随机池交易：每次补货从池中随机取一件。池为空时返回 null。
     * 战利品/绿宝石只按文档数量支付，不因抽到哪件商品而变化。
     */
    static VillagerTrades.ItemListing sellRandom(Supplier<? extends ItemLike> cost, int costCount,
                                                 List<Supplier<? extends ItemLike>> results, int resultCount,
                                                 TerminalConfigValue<Integer> maxUses, int level) {
        if (results.isEmpty()) return null;
        float priceMultiplier = (float) (double) ModEquipmentConfig.VILLAGER_PRICE_MULTIPLIER.get();
        return new CatalogTrade(cost, costCount, results, resultCount, maxUses.get(), XP[level], priceMultiplier);
    }

    private record CatalogTrade(Supplier<? extends ItemLike> currency, int price,
                                List<Supplier<? extends ItemLike>> results, int batch,
                                int maxUses, int xp, float priceMultiplier) implements VillagerTrades.ItemListing {
        @Override
        public MerchantOffer getOffer(Entity trader, RandomSource random) {
            ItemLike result = results.get(random.nextInt(results.size())).get();
            return offer(currency.get(), price, new ItemStack(result, batch), maxUses, xp, priceMultiplier);
        }

        boolean matches(MerchantOffer old) {
            Item result = old.getResult().getItem();
            return results.stream().anyMatch(candidate -> candidate.get().asItem() == result)
                    && (old.getBaseCostA().is(currency.get().asItem()) || old.getBaseCostA().is(result));
        }

        MerchantOffer update(MerchantOffer old) {
            return withStock(old, new ItemStack(old.getResult().getItem(), batch));
        }

        MerchantOffer updateWithRandomResult(MerchantOffer old, RandomSource random) {
            return withStock(old, new ItemStack(results.get(random.nextInt(results.size())).get(), batch));
        }

        private MerchantOffer withStock(MerchantOffer old, ItemStack result) {
            if (old.getBaseCostA().is(currency.get().asItem())
                    && old.getBaseCostA().getCount() + old.getCostB().getCount() == price
                    && ItemStack.matches(old.getResult(), result)) return old;
            MerchantOffer configured = offer(currency.get(), price, result, maxUses, xp, priceMultiplier);
            int uses = old.isOutOfStock() ? maxUses : Math.min(old.getUses(), maxUses);
            return new MerchantOffer(configured.getItemCostA(), configured.getItemCostB(),
                    result, uses, maxUses, xp, priceMultiplier, old.getDemand());
        }
    }

    private static MerchantOffer offer(ItemLike currency, int count, ItemStack result,
                                       int uses, int xp, float priceMultiplier) {
        int limit = new ItemStack(currency).getMaxStackSize();
        int first = Math.min(count, limit);
        Optional<ItemCost> second = count > limit
                ? Optional.of(new ItemCost(currency, count - limit)) : Optional.empty();
        return new MerchantOffer(new ItemCost(currency, first), second, result, uses, xp, priceMultiplier);
    }

    private static VillagerTrades.ItemListing sellRandomItem(String costId, int costCount,
                                                             List<Supplier<? extends ItemLike>> results,
                                                             int resultCount,
                                                             TerminalConfigValue<Integer> maxUses, int level) {
        if (!exists(costId)) return null;
        return sellRandom(() -> item(costId), costCount, results, resultCount, maxUses, level);
    }
}
