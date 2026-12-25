package com.piranport.registry;

import com.piranport.component.WeaponCategory;
import com.piranport.item.ArmorPlateItem;
import com.piranport.item.FloatingTargetItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 材料与设施物品注册中心。
 * 与 {@link ModItems} 共享同一个 {@link DeferredRegister.Items}，
 * 故两处声明的注册 ID 不会冲突；调用方可通过 ModItems.* 兼容访问。
 */
public final class MaterialItems {
    private MaterialItems() {}

    /** 复用 ModItems 的 DeferredRegister，避免双注册。 */
    private static final DeferredRegister.Items ITEMS = ModItems.ITEMS;

    // Registered independently of Create so saved stacks survive mod removal.
    public static final DeferredItem<Item> ALUMINUM_NUGGET = ITEMS.registerSimpleItem("aluminum_nugget");
    public static final DeferredItem<Item> ALUMINUM_SHEET = ITEMS.registerSimpleItem("aluminum_sheet");

    // ===== Block Items =====
    public static final DeferredItem<BlockItem> BAUXITE_ORE =
            ITEMS.registerSimpleBlockItem(ModBlocks.BAUXITE_ORE);
    public static final DeferredItem<BlockItem> ALUMINUM_BLOCK =
            ITEMS.registerSimpleBlockItem(ModBlocks.ALUMINUM_BLOCK);
    // ===== Abyssal Blocks (v0.0.11) =====
    public static final DeferredItem<BlockItem> ABYSSAL_SPAWNER =
            ITEMS.registerSimpleBlockItem(ModBlocks.ABYSSAL_SPAWNER);

    // ===== 副本奖励与制造材料 =====
    public static final DeferredItem<BlockItem> CONFIDENTIAL_CARGO =
            ITEMS.registerSimpleBlockItem(ModBlocks.CONFIDENTIAL_CARGO);
    // ===== Tab Icon (no components, no bar) =====
    public static final DeferredItem<Item> TAB_ICON =
            ITEMS.registerSimpleItem("tab_icon");

    // ===== Materials =====
    public static final DeferredItem<Item> RAW_ALUMINUM =
            ITEMS.registerSimpleItem("raw_aluminum");
    public static final DeferredItem<Item> ALUMINUM_INGOT =
            ITEMS.registerSimpleItem("aluminum_ingot");
    // ===== Armor Plates =====
    public static final DeferredItem<ArmorPlateItem> SMALL_ARMOR_PLATE =
            ITEMS.register("small_armor_plate",
                    () -> new ArmorPlateItem(new Item.Properties().stacksTo(1)
                            .component(ModDataComponents.WEAPON_CATEGORY.get(), WeaponCategory.ARMOR), 2, 10, 3));
    public static final DeferredItem<ArmorPlateItem> MEDIUM_ARMOR_PLATE =
            ITEMS.register("medium_armor_plate",
                    () -> new ArmorPlateItem(new Item.Properties().stacksTo(1)
                            .component(ModDataComponents.WEAPON_CATEGORY.get(), WeaponCategory.ARMOR), 4, 20, 6));
    public static final DeferredItem<ArmorPlateItem> LARGE_ARMOR_PLATE =
            ITEMS.register("large_armor_plate",
                    () -> new ArmorPlateItem(new Item.Properties().stacksTo(1)
                            .component(ModDataComponents.WEAPON_CATEGORY.get(), WeaponCategory.ARMOR), 6, 30, 9));

    // ===== Functional Block Items (Phase 12-14) =====
    public static final DeferredItem<BlockItem> FLEET_STATION = ITEMS.registerSimpleBlockItem(ModBlocks.FLEET_STATION);
    public static final DeferredItem<BlockItem> RELOAD_FACILITY =
            ITEMS.registerSimpleBlockItem(ModBlocks.RELOAD_FACILITY);
    public static final DeferredItem<BlockItem> AMMO_WORKBENCH =
            ITEMS.registerSimpleBlockItem(ModBlocks.AMMO_WORKBENCH);
    public static final DeferredItem<BlockItem> WEAPON_WORKBENCH =
            ITEMS.registerSimpleBlockItem(ModBlocks.WEAPON_WORKBENCH);
    public static final DeferredItem<BlockItem> BLUEPRINT_CHEST =
            ITEMS.registerSimpleBlockItem(ModBlocks.BLUEPRINT_CHEST);

    // ===== Blueprints =====
    public static final DeferredItem<Item> CREATIVE_BLUEPRINT =
            ITEMS.registerSimpleItem("creative_blueprint",
                    new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));
    // 特种弹药蓝图（数值/09、武器/08）：VT 先进蓝图，三种三式弹各自的改良蓝图。
    // 注册名 = 弹药注册名 + _blueprint；蓝图不消耗，创造蓝图可替代。
    public static final DeferredItem<Item> SMALL_VT_SHELL_BLUEPRINT =
            ITEMS.registerSimpleItem("small_vt_shell_blueprint",
                    new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
    public static final DeferredItem<Item> SMALL_TYPE3_SHELL_BLUEPRINT =
            ITEMS.registerSimpleItem("small_type3_shell_blueprint",
                    new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> MEDIUM_TYPE3_SHELL_BLUEPRINT =
            ITEMS.registerSimpleItem("medium_type3_shell_blueprint",
                    new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> LARGE_TYPE3_SHELL_BLUEPRINT =
            ITEMS.registerSimpleItem("large_type3_shell_blueprint",
                    new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));

    // ===== Phase 19: Floating Target =====
    public static final DeferredItem<FloatingTargetItem> FLOATING_TARGET =
            ITEMS.register("floating_target",
                    () -> new FloatingTargetItem(new Item.Properties().stacksTo(16)));
}
