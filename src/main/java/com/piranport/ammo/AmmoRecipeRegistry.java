package com.piranport.ammo;

import com.piranport.registry.ModItems;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class AmmoRecipeRegistry {
    // H11: ALL_RECIPES 改为 synchronizedList，确保多线程下 register/查询安全
    private static final List<AmmoRecipe> ALL_RECIPES = Collections.synchronizedList(new ArrayList<>());
    private static volatile boolean initialized = false;

    private static synchronized void ensureInitialized() {
        if (initialized) return;
        // H1: 注册成功后才置 initialized=true；任何 register 抛错时重置为 false 让下一次重试，
        // 避免「注册部分成功后永久跳过剩余 register」导致配方永久缺失。
        try {
            registerShells();
            registerTorpedoes();
            registerAerialAmmo();
            registerDepthCharges();
            registerMissiles();
            initialized = true;
        } catch (RuntimeException e) {
            // 清空已注册的部分（synchronizedList 内部已同步），下次调用会重试
            ALL_RECIPES.clear();
            throw e;
        }
    }

    // ===== Query methods =====

    public static List<AmmoRecipe> getRecipesForCategory(AmmoCategory cat) {
        ensureInitialized();
        return ALL_RECIPES.stream().filter(r -> r.category() == cat).toList();
    }

    public static List<String> getTypesForCategory(AmmoCategory cat) {
        ensureInitialized();
        return ALL_RECIPES.stream()
                .filter(r -> r.category() == cat)
                .map(AmmoRecipe::typeName)
                .distinct()
                .collect(Collectors.toList());
    }

    public static List<String> getCalibersForType(AmmoCategory cat, String typeName) {
        ensureInitialized();
        return ALL_RECIPES.stream()
                .filter(r -> r.category() == cat && r.typeName().equals(typeName))
                .map(AmmoRecipe::caliberName)
                .distinct()
                .collect(Collectors.toList());
    }

    public static AmmoRecipe findRecipe(AmmoCategory cat, String typeName, String caliberName) {
        ensureInitialized();
        return ALL_RECIPES.stream()
                .filter(r -> r.category() == cat
                        && r.typeName().equals(typeName)
                        && r.caliberName().equals(caliberName))
                .findFirst().orElse(null);
    }

    public static AmmoRecipe findById(String id) {
        ensureInitialized();
        return ALL_RECIPES.stream().filter(r -> r.id().equals(id)).findFirst().orElse(null);
    }

    /** 菜单用固定注册顺序同步配方，存档仍按配方 ID 读写。 */
    public static int indexOf(AmmoRecipe recipe) {
        ensureInitialized();
        return ALL_RECIPES.indexOf(recipe);
    }

    public static AmmoRecipe getByIndex(int index) {
        ensureInitialized();
        return index >= 0 && index < ALL_RECIPES.size() ? ALL_RECIPES.get(index) : null;
    }

    public static boolean isAmmoBlueprint(net.minecraft.world.item.ItemStack stack) {
        ensureInitialized();
        return stack.is(ModItems.CREATIVE_BLUEPRINT.get()) || ALL_RECIPES.stream().anyMatch(
                recipe -> recipe.requiredBlueprint() != null && stack.is(recipe.requiredBlueprint().get()));
    }

    // ===== Helpers =====

    /**
     * 材料值系统（策划决策/武器/弹药-材料值合成方案.md）：
     * 每种材料有固定的材料值点数，配方的总材料值 = Σ(数量 × 材料值)。
     */
    private static final java.util.Map<Item, Integer> MATERIAL_VALUES = new java.util.HashMap<>();

    static {
        // 通用材料值表
        registerMaterialValue(Items.COPPER_INGOT, 1);
        registerMaterialValue(Items.GUNPOWDER, 1);
        registerMaterialValue(Items.GOLD_NUGGET, 2);
        registerMaterialValue(Items.REDSTONE, 1);
        registerMaterialValue(Items.COMPARATOR, 5);
        registerMaterialValue(Items.GLOWSTONE_DUST, 3);
        registerMaterialValue(Items.CHARCOAL, 1);
        registerMaterialValue(Items.IRON_INGOT, 1);
        // Mod 物品
        registerMaterialValue(ModItems.FUEL.get(), 3);
        registerMaterialValue(Items.REDSTONE_TORCH, 2);
        registerMaterialValue(Items.TRIPWIRE_HOOK, 4);
        registerMaterialValue(Items.STRING, 1);
    }

    private static void registerMaterialValue(Item item, int value) {
        MATERIAL_VALUES.put(item, value);
    }

    private static int getMaterialValue(Item item) {
        return MATERIAL_VALUES.getOrDefault(item, 1);
    }

    private static AmmoRecipe.MaterialRequirement mat(Supplier<Item> item, int count) {
        int value = getMaterialValue(item.get());
        return new AmmoRecipe.MaterialRequirement(item, count, value);
    }

    private static void add(String id, AmmoCategory cat, String type, String caliber,
                            Supplier<Item> result, int output, int timeTicks,
                            AmmoRecipe.MaterialRequirement... mats) {
        add(id, cat, type, caliber, result, output, timeTicks, null, mats);
    }

    /** 带蓝图校验的配方：VT 与三种三式弹各要自己的蓝图（数值/09、武器/08）。 */
    private static void add(String id, AmmoCategory cat, String type, String caliber,
                            Supplier<Item> result, int output, int timeTicks,
                            @org.jetbrains.annotations.Nullable Supplier<Item> blueprint,
                            AmmoRecipe.MaterialRequirement... mats) {
        int totalValue = AmmoRecipe.calcTotalValue(List.of(mats));
        ALL_RECIPES.add(new AmmoRecipe(id, cat, type, caliber, result, output,
                List.of(mats), timeTicks, totalValue, blueprint));
    }

    // ===== Shells =====

    private static void registerShells() {
        // 依据：策划决策/武器/弹药-材料值合成方案.md（2026-09-07 定稿：炮弹弹壳原料铁→铜）
        Supplier<Item> copper = () -> Items.COPPER_INGOT;
        Supplier<Item> gp   = () -> Items.GUNPOWDER;
        Supplier<Item> gold = () -> Items.GOLD_NUGGET;
        Supplier<Item> rs   = () -> Items.REDSTONE;
        Supplier<Item> comp = () -> Items.COMPARATOR;
        Supplier<Item> glow = () -> Items.GLOWSTONE_DUST;
        Supplier<Item> coal = () -> Items.CHARCOAL;

        // HE
        add("shell_he_s", AmmoCategory.SHELL, "HE弹", "小口径",
                () -> ModItems.SMALL_HE_SHELL.get(), 8, 40,
                mat(copper, 2), mat(gp, 1));
        add("shell_he_m", AmmoCategory.SHELL, "HE弹", "中口径",
                () -> ModItems.MEDIUM_HE_SHELL.get(), 8, 60,
                mat(copper, 3), mat(gp, 2));
        add("shell_he_l", AmmoCategory.SHELL, "HE弹", "大口径",
                () -> ModItems.LARGE_HE_SHELL.get(), 4, 80,
                mat(copper, 5), mat(gp, 3));

        // AP
        add("shell_ap_s", AmmoCategory.SHELL, "AP弹", "小口径",
                () -> ModItems.SMALL_AP_SHELL.get(), 8, 40,
                mat(copper, 2), mat(gp, 1), mat(gold, 2));
        add("shell_ap_m", AmmoCategory.SHELL, "AP弹", "中口径",
                () -> ModItems.MEDIUM_AP_SHELL.get(), 8, 60,
                mat(copper, 3), mat(gp, 2), mat(gold, 3));
        add("shell_ap_l", AmmoCategory.SHELL, "AP弹", "大口径",
                () -> ModItems.LARGE_AP_SHELL.get(), 4, 80,
                mat(copper, 5), mat(gp, 3), mat(gold, 5));

        // 特种 AP（依据：弹药-AP弹穿甲设计.md）
        // 91 式：大口径 14-21in；忽略 20% 护甲
        add("shell_ap_91", AmmoCategory.SHELL, "AP弹", "九一式",
                () -> ModItems.TYPE_91_AP_SHELL.get(), 2, 100,
                mat(copper, 7), mat(gp, 4), mat(gold, 8));
        // 一式：大口径 16-21in；忽略 50% 护甲
        add("shell_ap_t1", AmmoCategory.SHELL, "AP弹", "一式",
                () -> ModItems.TYPE_1_AP_SHELL.get(), 2, 100,
                mat(copper, 8), mat(gp, 4), mat(gold, 10));
        // 超重弹：中口径 7-16in；常规 AP 护甲忽略
        add("shell_ap_super", AmmoCategory.SHELL, "AP弹", "超重弹",
                () -> ModItems.SUPER_HEAVY_AP_SHELL.get(), 4, 80,
                mat(copper, 6), mat(gp, 3), mat(gold, 12));

        // VT (small only)
        add("shell_vt_s", AmmoCategory.SHELL, "VT弹", "小口径",
                () -> ModItems.SMALL_VT_SHELL.get(), 4, 60,
                () -> ModItems.SMALL_VT_SHELL_BLUEPRINT.get(),
                mat(copper, 2), mat(gp, 1), mat(rs, 2), mat(comp, 1));

        // Type 3
        add("shell_t3_s", AmmoCategory.SHELL, "三式弹", "小口径",
                () -> ModItems.SMALL_TYPE3_SHELL.get(), 8, 40,
                () -> ModItems.SMALL_TYPE3_SHELL_BLUEPRINT.get(),
                mat(copper, 2), mat(gp, 2), mat(rs, 1));
        add("shell_t3_m", AmmoCategory.SHELL, "三式弹", "中口径",
                () -> ModItems.MEDIUM_TYPE3_SHELL.get(), 8, 60,
                () -> ModItems.MEDIUM_TYPE3_SHELL_BLUEPRINT.get(),
                mat(copper, 3), mat(gp, 3), mat(rs, 1));
        add("shell_t3_l", AmmoCategory.SHELL, "三式弹", "大口径",
                () -> ModItems.LARGE_TYPE3_SHELL.get(), 4, 80,
                () -> ModItems.LARGE_TYPE3_SHELL_BLUEPRINT.get(),
                mat(copper, 5), mat(gp, 4), mat(rs, 2));

        // MK23 核炮弹（副本/08、数值/09）：只有大口径主炮能装填，不查蓝图。
        // 威力 ×10 由 AmmoDefinitionService 的 explosion_multiplier 承担，命中时不再乘系数。
        Supplier<Item> cargo = () -> ModItems.CONFIDENTIAL_CARGO.get();
        Supplier<Item> scrap = () -> Items.NETHERITE_SCRAP;
        add("shell_mk23", AmmoCategory.SHELL, "核炮弹", "大口径",
                () -> ModItems.MK23_NUCLEAR_SHELL.get(), 1, 200,
                mat(cargo, 1), mat(copper, 4), mat(gp, 4), mat(scrap, 1));
    }

    // ===== Torpedoes =====

    private static void registerTorpedoes() {
        Supplier<Item> iron = () -> Items.IRON_INGOT;
        Supplier<Item> gp   = () -> Items.GUNPOWDER;
        Supplier<Item> fuel = () -> ModItems.FUEL.get();
        Supplier<Item> rs   = () -> Items.REDSTONE;
        Supplier<Item> comp = () -> Items.COMPARATOR;
        Supplier<Item> torch = () -> Items.REDSTONE_TORCH;
        Supplier<Item> hook = () -> Items.TRIPWIRE_HOOK;
        Supplier<Item> str  = () -> Items.STRING;

        // === Generic ===
        // Standard
        add("torp_std_533", AmmoCategory.TORPEDO, "标准", "533mm",
                () -> ModItems.TORPEDO_533MM.get(), 4, 60,
                mat(iron, 4), mat(gp, 2), mat(fuel, 1));
        add("torp_std_610", AmmoCategory.TORPEDO, "标准", "610mm",
                () -> ModItems.TORPEDO_610MM.get(), 2, 80,
                mat(iron, 6), mat(gp, 3), mat(fuel, 2));
        // Magnetic
        add("torp_mag_533", AmmoCategory.TORPEDO, "磁性", "533mm",
                () -> ModItems.MAGNETIC_TORPEDO_533MM.get(), 4, 60,
                mat(iron, 4), mat(gp, 2), mat(fuel, 1), mat(rs, 3));
        // Wire-guided
        add("torp_wire_533", AmmoCategory.TORPEDO, "线导", "533mm",
                () -> ModItems.WIRE_GUIDED_TORPEDO_533MM.get(), 4, 60,
                mat(iron, 4), mat(gp, 2), mat(fuel, 1), mat(hook, 1), mat(str, 2));
        // Acoustic
        add("torp_aco_533", AmmoCategory.TORPEDO, "声导", "533mm",
                () -> ModItems.ACOUSTIC_TORPEDO_533MM.get(), 4, 60,
                mat(iron, 4), mat(gp, 2), mat(fuel, 1), mat(comp, 1), mat(torch, 1));

        // === Named 533mm standard ===
        add("torp_std_g7a", AmmoCategory.TORPEDO, "标准", "533mm G7a",
                () -> ModItems.TORPEDO_533MM_G7A.get(), 4, 60,
                mat(iron, 5), mat(gp, 2), mat(fuel, 1));
        add("torp_std_mk17", AmmoCategory.TORPEDO, "标准", "533mm MK17",
                () -> ModItems.TORPEDO_533MM_MK17.get(), 2, 80,
                mat(iron, 6), mat(gp, 3), mat(fuel, 2));
        add("torp_std_mk14", AmmoCategory.TORPEDO, "标准", "533mm MK14",
                () -> ModItems.TORPEDO_533MM_MK14.get(), 4, 60,
                mat(iron, 5), mat(gp, 2), mat(fuel, 1));
        add("torp_std_mk16", AmmoCategory.TORPEDO, "标准", "533mm MK16",
                () -> ModItems.TORPEDO_533MM_MK16.get(), 2, 80,
                mat(iron, 6), mat(gp, 3), mat(fuel, 2));
        add("torp_std_t95", AmmoCategory.TORPEDO, "标准", "530mm 九五式",
                () -> ModItems.TORPEDO_530MM_TYPE95.get(), 4, 60,
                mat(iron, 5), mat(gp, 3), mat(fuel, 1));

        // Named 610mm standard
        add("torp_std_t91", AmmoCategory.TORPEDO, "标准", "610mm 九一式",
                () -> ModItems.TORPEDO_610MM_TYPE91.get(), 2, 80,
                mat(iron, 7), mat(gp, 3), mat(fuel, 2));
        add("torp_std_t93m1", AmmoCategory.TORPEDO, "标准", "610mm 九三式一型",
                () -> ModItems.TORPEDO_610MM_TYPE93_MK1.get(), 2, 80,
                mat(iron, 8), mat(gp, 4), mat(fuel, 3));
        add("torp_std_t93m3", AmmoCategory.TORPEDO, "标准", "610mm 九三式三型",
                () -> ModItems.TORPEDO_610MM_TYPE93_MK3.get(), 1, 100,
                mat(iron, 9), mat(gp, 5), mat(fuel, 3));
        add("torp_std_t95m2", AmmoCategory.TORPEDO, "标准", "610mm 九五式二型",
                () -> ModItems.TORPEDO_610MM_TYPE95_MK2.get(), 2, 80,
                mat(iron, 8), mat(gp, 4), mat(fuel, 3));

        // 数值配置/05 鱼雷补缺（2026-09-07 项目所有者定稿）
        add("torp_std_t92", AmmoCategory.TORPEDO, "氧气", "610mm 九二式",
                () -> ModItems.TORPEDO_610MM_TYPE92.get(), 2, 80,
                mat(iron, 7), mat(gp, 3), mat(fuel, 2));
        add("torp_std_mk13", AmmoCategory.TORPEDO, "航空", "533mm MK13",
                () -> ModItems.TORPEDO_533MM_MK13.get(), 4, 60,
                mat(iron, 4), mat(gp, 2), mat(fuel, 1));
        add("torp_std_53_38", AmmoCategory.TORPEDO, "标准", "533mm 53-38",
                () -> ModItems.TORPEDO_533MM_53_38.get(), 4, 60,
                mat(iron, 5), mat(gp, 2), mat(fuel, 1));

        // Named 720mm
        add("torp_std_t0", AmmoCategory.TORPEDO, "标准", "720mm 零式",
                () -> ModItems.TORPEDO_720MM_TYPE0.get(), 1, 100,
                mat(iron, 10), mat(gp, 5), mat(fuel, 4));

        // Named magnetic
        add("torp_mag_g7a", AmmoCategory.TORPEDO, "磁性", "533mm G7a",
                () -> ModItems.MAGNETIC_TORPEDO_533MM_G7A.get(), 4, 60,
                mat(iron, 5), mat(gp, 2), mat(fuel, 1), mat(rs, 3));
        add("torp_mag_g7e", AmmoCategory.TORPEDO, "磁性", "533mm G7e",
                () -> ModItems.MAGNETIC_TORPEDO_533MM_G7E.get(), 4, 60,
                mat(iron, 5), mat(gp, 2), mat(fuel, 1), mat(rs, 3));

        // Named wire-guided
        add("torp_wire_g7e", AmmoCategory.TORPEDO, "线导", "533mm G7e",
                () -> ModItems.WIRE_GUIDED_TORPEDO_533MM_G7E.get(), 4, 60,
                mat(iron, 5), mat(gp, 2), mat(fuel, 1), mat(hook, 1), mat(str, 2));

        // Named acoustic
        add("torp_aco_g7e", AmmoCategory.TORPEDO, "声导", "533mm G7e",
                () -> ModItems.ACOUSTIC_TORPEDO_533MM_G7E.get(), 4, 60,
                mat(iron, 5), mat(gp, 2), mat(fuel, 1), mat(comp, 1), mat(torch, 1));
        add("torp_aco_mk27", AmmoCategory.TORPEDO, "声导", "533mm MK27",
                () -> ModItems.ACOUSTIC_TORPEDO_533MM_MK27.get(), 4, 60,
                mat(iron, 5), mat(gp, 2), mat(fuel, 1), mat(comp, 1), mat(torch, 1));
    }

    // ===== Aerial Ammo =====

    private static void registerAerialAmmo() {
        Supplier<Item> iron = () -> Items.IRON_INGOT;
        Supplier<Item> gp   = () -> Items.GUNPOWDER;
        Supplier<Item> fuel = () -> ModItems.FUEL.get();
        Supplier<Item> rs   = () -> Items.REDSTONE;

        add("aerial_bomb", AmmoCategory.AERIAL, "航弹", "标准",
                () -> ModItems.AERIAL_BOMB.get(), 8, 40,
                mat(iron, 2), mat(gp, 2), mat(rs, 1));
        add("aerial_torpedo", AmmoCategory.AERIAL, "航空鱼雷", "标准",
                () -> ModItems.AERIAL_TORPEDO.get(), 4, 60,
                mat(iron, 3), mat(gp, 2), mat(fuel, 1));
        // 核航弹（副本/08、数值/09）：不查蓝图，材料含 7-5 掉落的机密货物。
        add("aerial_nuclear", AmmoCategory.AERIAL, "核航弹", "标准",
                () -> ModItems.NUCLEAR_AERIAL_BOMB.get(), 1, 200,
                mat(() -> ModItems.CONFIDENTIAL_CARGO.get(), 1), mat(iron, 2), mat(gp, 4),
                mat(() -> Items.NETHERITE_SCRAP, 1));
    }

    // ===== Depth Charges =====

    private static void registerDepthCharges() {
        Supplier<Item> iron = () -> Items.IRON_INGOT;
        Supplier<Item> gp   = () -> Items.GUNPOWDER;
        Supplier<Item> rs   = () -> Items.REDSTONE;

        add("depth_charge", AmmoCategory.DEPTH_CHARGE, "深水炸弹", "标准",
                () -> ModItems.DEPTH_CHARGE.get(), 4, 40,
                mat(iron, 3), mat(gp, 2), mat(rs, 1));
    }

    // ===== Missiles =====

    private static void registerMissiles() {
        Supplier<Item> iron = () -> Items.IRON_INGOT;
        Supplier<Item> gp   = () -> Items.GUNPOWDER;
        Supplier<Item> fuel = () -> ModItems.FUEL.get();
        Supplier<Item> rs   = () -> Items.REDSTONE;
        Supplier<Item> comp = () -> Items.COMPARATOR;

        add("missile_sy1", AmmoCategory.MISSILE, "反舰导弹", "SY-1",
                () -> ModItems.SY1_MISSILE.get(), 2, 100,
                mat(iron, 4), mat(gp, 3), mat(fuel, 1), mat(rs, 2), mat(comp, 1));
        add("missile_harpoon", AmmoCategory.MISSILE, "反舰导弹", "鱼叉",
                () -> ModItems.HARPOON_MISSILE.get(), 2, 100,
                mat(iron, 4), mat(gp, 2), mat(fuel, 1), mat(rs, 2), mat(comp, 1));
        add("missile_terrier", AmmoCategory.MISSILE, "防空导弹", "小猎犬",
                () -> ModItems.TERRIER_MISSILE.get(), 2, 80,
                mat(iron, 3), mat(gp, 2), mat(rs, 2), mat(comp, 1));
        add("missile_sea_dart", AmmoCategory.MISSILE, "防空导弹", "箭型",
                () -> ModItems.SEA_DART_MISSILE.get(), 2, 80,
                mat(iron, 2), mat(gp, 1), mat(rs, 2), mat(comp, 1));
        add("missile_seacat", AmmoCategory.MISSILE, "防空导弹", "海猫",
                () -> ModItems.SEACAT_MISSILE.get(), 2, 80,
                mat(iron, 2), mat(gp, 1), mat(rs, 2), mat(comp, 1));
        add("missile_rocket", AmmoCategory.MISSILE, "火箭弹", "标准",
                () -> ModItems.ROCKET_AMMO.get(), 8, 60,
                mat(iron, 2), mat(gp, 2), mat(rs, 1));
    }
}
