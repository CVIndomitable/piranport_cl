package com.piranport.registry;

import com.piranport.PiranPort;
import com.piranport.item.AircraftItem;
import com.piranport.item.CreativeAmmoCacheItem;
import com.piranport.item.ArmorPlateItem;
import com.piranport.item.FloatingTargetItem;
import com.piranport.item.AutoCIWSItem;
import com.piranport.item.NavigationCompassItem;
import com.piranport.item.ShipCoreItem;
import com.piranport.item.SkinCoreItem;
import com.piranport.item.SonarItem;
import com.piranport.item.FireControlRadarItem;
import com.piranport.item.RadarItem;
import com.piranport.item.TooltipItem;
import com.piranport.item.EngineItem;
import com.piranport.item.ExperienceShellItem;
import com.piranport.item.TorpedoItem;
import com.piranport.item.TorpedoLauncherItem;
import com.piranport.item.TorpedoReloadItem;
import com.piranport.item.DepthChargeLauncherItem;
import com.piranport.item.MissileItem;
import com.piranport.item.MissileLauncherItem;
import com.piranport.item.FlareLauncherItem;
import com.piranport.item.KirinHeadbandItem;
import com.piranport.item.FireExtinguisherItem;
import com.piranport.item.RepairKitItem;
import com.piranport.item.FootballArmorItem;
import com.piranport.item.GungnirItem;
import com.piranport.item.HatsuyukiMainGunItem;
import com.piranport.item.CommandSwordItem;
import com.piranport.item.MysteriousWeaponItem;
import com.piranport.item.SmokeCandleItem;
import com.piranport.item.EugenShieldItem;
import com.piranport.item.ShoukakuScytheItem;
import com.piranport.item.TaihouUmbrellaItem;
import com.piranport.item.UnicornHarpItem;
import java.util.List;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModItems {
    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(PiranPort.MOD_ID);

    // ===== Block Items（已迁移到 MaterialItems；保留薄包装以兼容旧引用） =====
    public static final DeferredItem<BlockItem> BAUXITE_ORE = MaterialItems.BAUXITE_ORE;
    public static final DeferredItem<BlockItem> ALUMINUM_BLOCK = MaterialItems.ALUMINUM_BLOCK;

    // ===== Abyssal Blocks (v0.0.11)（已迁移到 MaterialItems） =====
    public static final DeferredItem<BlockItem> ABYSSAL_SPAWNER = MaterialItems.ABYSSAL_SPAWNER;

    // ===== 副本奖励（已迁移到 MaterialItems） =====
    public static final DeferredItem<BlockItem> CONFIDENTIAL_CARGO = MaterialItems.CONFIDENTIAL_CARGO;

    // ===== Tab Icon（已迁移到 MaterialItems） =====
    public static final DeferredItem<Item> TAB_ICON = MaterialItems.TAB_ICON;

    // ===== Materials（已迁移到 MaterialItems） =====
    public static final DeferredItem<Item> RAW_ALUMINUM = MaterialItems.RAW_ALUMINUM;
    public static final DeferredItem<Item> ALUMINUM_INGOT = MaterialItems.ALUMINUM_INGOT;

    // ===== Ship Cores (extracted to WeaponItems) =====
    public static final DeferredItem<ShipCoreItem> SMALL_SHIP_CORE = WeaponItems.SMALL_SHIP_CORE;
    public static final DeferredItem<ShipCoreItem> MEDIUM_SHIP_CORE = WeaponItems.MEDIUM_SHIP_CORE;
    public static final DeferredItem<ShipCoreItem> LARGE_SHIP_CORE = WeaponItems.LARGE_SHIP_CORE;
    public static final DeferredItem<ShipCoreItem> SUBMARINE_CORE = WeaponItems.SUBMARINE_CORE;

    // ===== HE Shells (extracted to AmmoItems) =====
    public static final DeferredItem<Item> SMALL_HE_SHELL = AmmoItems.SMALL_HE_SHELL;
    public static final DeferredItem<Item> MEDIUM_HE_SHELL = AmmoItems.MEDIUM_HE_SHELL;
    public static final DeferredItem<Item> LARGE_HE_SHELL = AmmoItems.LARGE_HE_SHELL;

    // ===== MK23 Nuclear Shell (extracted to AmmoItems) =====
    public static final DeferredItem<Item> MK23_NUCLEAR_SHELL = AmmoItems.MK23_NUCLEAR_SHELL;

    // ===== AP Shells (extracted to AmmoItems) =====
    public static final DeferredItem<Item> SMALL_AP_SHELL = AmmoItems.SMALL_AP_SHELL;
    public static final DeferredItem<Item> MEDIUM_AP_SHELL = AmmoItems.MEDIUM_AP_SHELL;
    public static final DeferredItem<Item> LARGE_AP_SHELL = AmmoItems.LARGE_AP_SHELL;

    // Phase 27: named AP shells (extracted to AmmoItems)
    public static final DeferredItem<Item> TYPE_91_AP_SHELL = AmmoItems.TYPE_91_AP_SHELL;
    public static final DeferredItem<Item> TYPE_1_AP_SHELL = AmmoItems.TYPE_1_AP_SHELL;
    public static final DeferredItem<Item> SUPER_HEAVY_AP_SHELL = AmmoItems.SUPER_HEAVY_AP_SHELL;

    // ===== VT Shells (proximity fuze, small caliber only) (extracted to AmmoItems) =====
    public static final DeferredItem<Item> SMALL_VT_SHELL = AmmoItems.SMALL_VT_SHELL;

    // ===== Type 3 (Sanshiki) Shells (extracted to AmmoItems) =====
    public static final DeferredItem<Item> SMALL_TYPE3_SHELL = AmmoItems.SMALL_TYPE3_SHELL;
    public static final DeferredItem<Item> MEDIUM_TYPE3_SHELL = AmmoItems.MEDIUM_TYPE3_SHELL;
    public static final DeferredItem<Item> LARGE_TYPE3_SHELL = AmmoItems.LARGE_TYPE3_SHELL;

    // ===== Guns (extracted to WeaponItems) =====
    public static final DeferredItem<Item> SINGLE_SMALL_GUN = WeaponItems.SINGLE_SMALL_GUN;
    public static final DeferredItem<Item> JAPANESE_127MM_TWIN_GUN = WeaponItems.JAPANESE_127MM_TWIN_GUN;
    public static final DeferredItem<Item> MEDIUM_GUN = WeaponItems.MEDIUM_GUN;
    /** 英国三联16英寸炮（策划决策/数值/07，16英寸三联·标准）；接替已删除的 large_gun 的引用位置。 */
    public static final DeferredItem<Item> BRITISH_TRIPLE_16INCH_GUN =
            WeaponItems.CATALOG_GUNS.get("british_triple_16inch_gun");
    public static final DeferredItem<Item> GERMAN_TWIN_380MM_GUN = WeaponItems.GERMAN_TWIN_380MM_GUN;
    /** 德国双联203毫米炮（07 表，双联·精锐）。 */
    public static final DeferredItem<Item> GERMAN_TWIN_203MM_GUN =
            WeaponItems.CATALOG_GUNS.get("german_twin_203mm_gun");
    /** 德国三联203毫米炮（07 表，三联·精锐）。 */
    public static final DeferredItem<Item> GERMAN_TRIPLE_203MM_GUN =
            WeaponItems.CATALOG_GUNS.get("german_triple_203mm_gun");
    /** 德国三联283毫米炮（07 表）。 */
    public static final DeferredItem<Item> GERMAN_TRIPLE_283MM_GUN =
            WeaponItems.CATALOG_GUNS.get("german_triple_283mm_gun");
    /** 意大利三联305毫米炮（07 表）。 */
    public static final DeferredItem<Item> ITALIAN_TRIPLE_305MM_GUN =
            WeaponItems.CATALOG_GUNS.get("italian_triple_305mm_gun");
    /** 美国三联12英寸炮（07 表）。 */
    public static final DeferredItem<Item> US_TRIPLE_12INCH_GUN =
            WeaponItems.CATALOG_GUNS.get("us_triple_12inch_gun");
    /** 意大利三联320毫米炮（07 表）。 */
    public static final DeferredItem<Item> ITALIAN_TRIPLE_320MM_GUN =
            WeaponItems.CATALOG_GUNS.get("italian_triple_320mm_gun");
    /** 博福斯双联120毫米炮（07 表）；物品模型按手持和舰装场景切换。 */
    public static final DeferredItem<Item> BOFORS_TWIN_120MM_GUN =
            WeaponItems.CATALOG_GUNS.get("bofors_twin_120mm_gun");
    /** 以下主炮的手持 3D 模型统一走 CatalogGunRenderer。 */
    public static final DeferredItem<Item> JAPANESE_TWIN_356MM_GUN =
            WeaponItems.CATALOG_GUNS.get("japanese_twin_356mm_gun");
    public static final DeferredItem<Item> US_TRIPLE_14INCH_GUN =
            WeaponItems.CATALOG_GUNS.get("us_triple_14inch_gun");
    public static final DeferredItem<Item> US_TRIPLE_14INCH_GUN_KAI =
            WeaponItems.CATALOG_GUNS.get("us_triple_14inch_gun_kai");
    public static final DeferredItem<Item> BRITISH_QUAD_14INCH_GUN =
            WeaponItems.CATALOG_GUNS.get("british_quad_14inch_gun");
    public static final DeferredItem<Item> BRITISH_QUAD_14INCH_GUN_284 =
            WeaponItems.CATALOG_GUNS.get("british_quad_14inch_gun_284");
    public static final DeferredItem<Item> BRITISH_TWIN_15INCH_GUN =
            WeaponItems.CATALOG_GUNS.get("british_twin_15inch_gun");
    public static final DeferredItem<Item> BRITISH_TWIN_15INCH_GUN_KAI =
            WeaponItems.CATALOG_GUNS.get("british_twin_15inch_gun_kai");
    public static final DeferredItem<Item> ITALIAN_TRIPLE_381MM_GUN =
            WeaponItems.CATALOG_GUNS.get("italian_triple_381mm_gun");
    public static final DeferredItem<Item> ITALIAN_TRIPLE_381MM_GUN_KAI =
            WeaponItems.CATALOG_GUNS.get("italian_triple_381mm_gun_kai");
    public static final DeferredItem<Item> US_TWIN_16INCH_GUN =
            WeaponItems.CATALOG_GUNS.get("us_twin_16inch_gun");
    public static final DeferredItem<Item> US_TWIN_16INCH_GUN_KAI =
            WeaponItems.CATALOG_GUNS.get("us_twin_16inch_gun_kai");
    public static final DeferredItem<Item> JAPANESE_TWIN_410MM_GUN =
            WeaponItems.CATALOG_GUNS.get("japanese_twin_410mm_gun");
    public static final DeferredItem<Item> GERMAN_TWIN_406MM_GUN =
            WeaponItems.CATALOG_GUNS.get("german_twin_406mm_gun");
    public static final DeferredItem<Item> BRITISH_TRIPLE_16INCH_GUN_KAI =
            WeaponItems.CATALOG_GUNS.get("british_triple_16inch_gun_kai");
    public static final DeferredItem<Item> US_TRIPLE_16INCH_GUN_MK6 =
            WeaponItems.CATALOG_GUNS.get("us_triple_16inch_gun_mk6");
    public static final DeferredItem<Item> US_TRIPLE_16INCH_GUN_MK7 =
            WeaponItems.CATALOG_GUNS.get("us_triple_16inch_gun_mk7");
    public static final DeferredItem<Item> GERMAN_SKC40_TRIPLE_420MM_GUN =
            WeaponItems.CATALOG_GUNS.get("german_skc40_triple_420mm_gun");
    public static final DeferredItem<Item> BRITISH_SINGLE_18INCH_GUN =
            WeaponItems.CATALOG_GUNS.get("british_single_18inch_gun");
    public static final DeferredItem<Item> BRITISH_TWIN_18INCH_GUN =
            WeaponItems.CATALOG_GUNS.get("british_twin_18inch_gun");
    public static final DeferredItem<Item> US_TWIN_18INCH_GUN =
            WeaponItems.CATALOG_GUNS.get("us_twin_18inch_gun");
    public static final DeferredItem<Item> JAPANESE_TRIPLE_460MM_GUN =
            WeaponItems.CATALOG_GUNS.get("japanese_triple_460mm_gun");
    public static final DeferredItem<Item> SOVIET_TRIPLE_460MM_GUN =
            WeaponItems.CATALOG_GUNS.get("soviet_triple_460mm_gun");
    public static final DeferredItem<Item> BRITISH_TWIN_20INCH_GUN =
            WeaponItems.CATALOG_GUNS.get("british_twin_20inch_gun");
    public static final DeferredItem<Item> US_TWIN_20INCH_GUN =
            WeaponItems.CATALOG_GUNS.get("us_twin_20inch_gun");
    public static final DeferredItem<Item> FRENCH_QUAD_380MM_GUN = WeaponItems.FRENCH_QUAD_380MM_GUN;
    public static final DeferredItem<Item> FOURTEEN_BARREL_GUN = WeaponItems.FOURTEEN_BARREL_GUN;

    // ===== Torpedo Ammo (legacy generic) (extracted to AmmoItems) =====
    public static final DeferredItem<TorpedoItem> TORPEDO_533MM = AmmoItems.TORPEDO_533MM;
    public static final DeferredItem<TorpedoItem> TORPEDO_610MM = AmmoItems.TORPEDO_610MM;
    public static final DeferredItem<TorpedoItem> MAGNETIC_TORPEDO_533MM = AmmoItems.MAGNETIC_TORPEDO_533MM;
    public static final DeferredItem<TorpedoItem> WIRE_GUIDED_TORPEDO_533MM = AmmoItems.WIRE_GUIDED_TORPEDO_533MM;
    public static final DeferredItem<TorpedoItem> ACOUSTIC_TORPEDO_533MM = AmmoItems.ACOUSTIC_TORPEDO_533MM;

    // ===== Torpedo Ammo (named variants) (extracted to AmmoItems) =====
    public static final DeferredItem<TorpedoItem> TORPEDO_533MM_G7A = AmmoItems.TORPEDO_533MM_G7A;
    public static final DeferredItem<TorpedoItem> MAGNETIC_TORPEDO_533MM_G7A = AmmoItems.MAGNETIC_TORPEDO_533MM_G7A;
    public static final DeferredItem<TorpedoItem> TORPEDO_533MM_MK17 = AmmoItems.TORPEDO_533MM_MK17;
    public static final DeferredItem<TorpedoItem> TORPEDO_610MM_TYPE91 = AmmoItems.TORPEDO_610MM_TYPE91;
    public static final DeferredItem<TorpedoItem> TORPEDO_610MM_TYPE93_MK1 = AmmoItems.TORPEDO_610MM_TYPE93_MK1;
    public static final DeferredItem<TorpedoItem> TORPEDO_610MM_TYPE93_MK3 = AmmoItems.TORPEDO_610MM_TYPE93_MK3;
    public static final DeferredItem<TorpedoItem> TORPEDO_720MM_TYPE0 = AmmoItems.TORPEDO_720MM_TYPE0;
    public static final DeferredItem<TorpedoItem> TORPEDO_533MM_MK14 = AmmoItems.TORPEDO_533MM_MK14;
    public static final DeferredItem<TorpedoItem> TORPEDO_533MM_MK16 = AmmoItems.TORPEDO_533MM_MK16;
    public static final DeferredItem<TorpedoItem> MAGNETIC_TORPEDO_533MM_G7E = AmmoItems.MAGNETIC_TORPEDO_533MM_G7E;
    public static final DeferredItem<TorpedoItem> ACOUSTIC_TORPEDO_533MM_G7E = AmmoItems.ACOUSTIC_TORPEDO_533MM_G7E;
    public static final DeferredItem<TorpedoItem> WIRE_GUIDED_TORPEDO_533MM_G7E = AmmoItems.WIRE_GUIDED_TORPEDO_533MM_G7E;
    public static final DeferredItem<TorpedoItem> ACOUSTIC_TORPEDO_533MM_MK27 = AmmoItems.ACOUSTIC_TORPEDO_533MM_MK27;
    public static final DeferredItem<TorpedoItem> TORPEDO_530MM_TYPE95 = AmmoItems.TORPEDO_530MM_TYPE95;
    public static final DeferredItem<TorpedoItem> TORPEDO_610MM_TYPE95_MK2 = AmmoItems.TORPEDO_610MM_TYPE95_MK2;

    // 数值配置/05 鱼雷补缺（2026-09-07 项目所有者定稿）(extracted to AmmoItems)
    public static final DeferredItem<TorpedoItem> TORPEDO_610MM_TYPE92 = AmmoItems.TORPEDO_610MM_TYPE92;
    public static final DeferredItem<TorpedoItem> TORPEDO_533MM_MK13 = AmmoItems.TORPEDO_533MM_MK13;
    public static final DeferredItem<TorpedoItem> TORPEDO_533MM_53_38 = AmmoItems.TORPEDO_533MM_53_38;

    // ===== Armor Plates（已迁移到 MaterialItems） =====
    public static final DeferredItem<ArmorPlateItem> SMALL_ARMOR_PLATE = MaterialItems.SMALL_ARMOR_PLATE;
    public static final DeferredItem<ArmorPlateItem> MEDIUM_ARMOR_PLATE = MaterialItems.MEDIUM_ARMOR_PLATE;
    public static final DeferredItem<ArmorPlateItem> LARGE_ARMOR_PLATE = MaterialItems.LARGE_ARMOR_PLATE;

    // ===== 自动近防炮（强化部件槽 — 策划决策/舰装/06-自动近防炮）(extracted to WeaponItems) =====
    public static final DeferredItem<AutoCIWSItem> US_TWIN_OERLIKON_20MM = WeaponItems.US_TWIN_OERLIKON_20MM;
    public static final DeferredItem<AutoCIWSItem> GERMAN_TWIN_37MM_AA = WeaponItems.GERMAN_TWIN_37MM_AA;
    public static final DeferredItem<AutoCIWSItem> GERMAN_QUAD_20MM_AA = WeaponItems.GERMAN_QUAD_20MM_AA;
    public static final DeferredItem<AutoCIWSItem> US_TWIN_BOFORS_40MM = WeaponItems.US_TWIN_BOFORS_40MM;
    public static final DeferredItem<AutoCIWSItem> QUAD_POM_POM_40MM = WeaponItems.QUAD_POM_POM_40MM;
    public static final DeferredItem<AutoCIWSItem> UP_MARK_I = WeaponItems.UP_MARK_I;
    public static final DeferredItem<AutoCIWSItem> FRENCH_QUAD_37MM_AA = WeaponItems.FRENCH_QUAD_37MM_AA;
    public static final DeferredItem<AutoCIWSItem> US_QUAD_BOFORS_40MM = WeaponItems.US_QUAD_BOFORS_40MM;
    public static final DeferredItem<AutoCIWSItem> OCTUPLE_POM_POM_40MM = WeaponItems.OCTUPLE_POM_POM_40MM;
    public static final DeferredItem<AutoCIWSItem> JAPANESE_28_TUBE_AA_ROCKET = WeaponItems.JAPANESE_28_TUBE_AA_ROCKET;
    public static final DeferredItem<AutoCIWSItem> SM24_ZIF_TWIN_57MM = WeaponItems.SM24_ZIF_TWIN_57MM;
    public static final DeferredItem<AutoCIWSItem> AK230 = WeaponItems.AK230;
    public static final DeferredItem<AutoCIWSItem> BRITISH_SEXTUPLE_BOFORS_40MM = WeaponItems.BRITISH_SEXTUPLE_BOFORS_40MM;
    public static final DeferredItem<AutoCIWSItem> SM20_ZIF_QUAD_45MM = WeaponItems.SM20_ZIF_QUAD_45MM;
    public static final DeferredItem<AutoCIWSItem> BOFORS_M1951_TWIN_57MM = WeaponItems.BOFORS_M1951_TWIN_57MM;
    public static final DeferredItem<AutoCIWSItem> ZIF75_QUAD_57MM = WeaponItems.ZIF75_QUAD_57MM;
    public static final DeferredItem<AutoCIWSItem> US_TWIN_3INCH_AA = WeaponItems.US_TWIN_3INCH_AA;

    // ===== Functional Block Items (Phase 12-14)（已迁移到 MaterialItems） =====
    public static final DeferredItem<BlockItem> RELOAD_FACILITY = MaterialItems.RELOAD_FACILITY;

    public static final DeferredItem<BlockItem> AMMO_WORKBENCH = MaterialItems.AMMO_WORKBENCH;
    public static final DeferredItem<BlockItem> WEAPON_WORKBENCH = MaterialItems.WEAPON_WORKBENCH;
    public static final DeferredItem<BlockItem> BLUEPRINT_CHEST = MaterialItems.BLUEPRINT_CHEST;

    // ===== Blueprints（已迁移到 MaterialItems） =====
    public static final DeferredItem<Item> CREATIVE_BLUEPRINT = MaterialItems.CREATIVE_BLUEPRINT;
    public static final DeferredItem<Item> SMALL_VT_SHELL_BLUEPRINT = MaterialItems.SMALL_VT_SHELL_BLUEPRINT;
    public static final DeferredItem<Item> SMALL_TYPE3_SHELL_BLUEPRINT = MaterialItems.SMALL_TYPE3_SHELL_BLUEPRINT;
    public static final DeferredItem<Item> MEDIUM_TYPE3_SHELL_BLUEPRINT = MaterialItems.MEDIUM_TYPE3_SHELL_BLUEPRINT;
    public static final DeferredItem<Item> LARGE_TYPE3_SHELL_BLUEPRINT = MaterialItems.LARGE_TYPE3_SHELL_BLUEPRINT;

    // ===== Aircraft — 实际定义见 AircraftItems =====

    // ===== Named Aircraft — 实际定义见 AircraftItems =====
    // --- 鱼雷机 ---
    public static final DeferredItem<AircraftItem> SWORDFISH_TORPEDO = AircraftItems.SWORDFISH_TORPEDO;
    public static final DeferredItem<AircraftItem> SWORDFISH_ASW = AircraftItems.SWORDFISH_ASW;
    public static final DeferredItem<AircraftItem> TBF_TORPEDO = AircraftItems.TBF_TORPEDO;
    public static final DeferredItem<AircraftItem> TBF_ASW = AircraftItems.TBF_ASW;
    public static final DeferredItem<AircraftItem> TENZAN_TORPEDO = AircraftItems.TENZAN_TORPEDO;
    public static final DeferredItem<AircraftItem> TYPE97_TORPEDO = AircraftItems.TYPE97_TORPEDO;
    public static final DeferredItem<AircraftItem> SKY_PIRATE_TORPEDO = AircraftItems.SKY_PIRATE_TORPEDO;
    // --- 俯冲轰炸机 ---
    public static final DeferredItem<AircraftItem> PETREL_BOMBER = AircraftItems.PETREL_BOMBER;
    public static final DeferredItem<AircraftItem> TYPE99_DIVE_BOMBER = AircraftItems.TYPE99_DIVE_BOMBER;
    public static final DeferredItem<AircraftItem> SBD_DAUNTLESS = AircraftItems.SBD_DAUNTLESS;
    public static final DeferredItem<AircraftItem> FIREFLY_AS_MK5 = AircraftItems.FIREFLY_AS_MK5;
    public static final DeferredItem<AircraftItem> SUISEI_BOMBER = AircraftItems.SUISEI_BOMBER;
    // --- 水平轰炸机 ---
    public static final DeferredItem<AircraftItem> SEIUN_KAI_BOMBER = AircraftItems.SEIUN_KAI_BOMBER;
    public static final DeferredItem<AircraftItem> B25_BOMBER = AircraftItems.B25_BOMBER;
    public static final DeferredItem<AircraftItem> XA2J_BOMBER = AircraftItems.XA2J_BOMBER;
    // --- 战斗机 ---
    public static final DeferredItem<AircraftItem> F6F_HELLCAT_ROCKET = AircraftItems.F6F_HELLCAT_ROCKET;
    public static final DeferredItem<AircraftItem> SEAFIRE = AircraftItems.SEAFIRE;
    public static final DeferredItem<AircraftItem> ZERO_MODEL52 = AircraftItems.ZERO_MODEL52;
    public static final DeferredItem<AircraftItem> F4F_WILDCAT = AircraftItems.F4F_WILDCAT;
    public static final DeferredItem<AircraftItem> F4U_CORSAIR_ICE = AircraftItems.F4U_CORSAIR_ICE;
    public static final DeferredItem<AircraftItem> F4U_CORSAIR = AircraftItems.F4U_CORSAIR;
    public static final DeferredItem<AircraftItem> F2H_BANSHEE = AircraftItems.F2H_BANSHEE;
    // --- 美术占位机型 ---
    public static final DeferredItem<AircraftItem> TYPE96_FIGHTER = AircraftItems.TYPE96_FIGHTER;
    public static final DeferredItem<AircraftItem> F2A_BUFFALO = AircraftItems.F2A_BUFFALO;
    public static final DeferredItem<AircraftItem> REPPU = AircraftItems.REPPU;
    public static final DeferredItem<AircraftItem> SEAFANG = AircraftItems.SEAFANG;
    public static final DeferredItem<AircraftItem> XF5U = AircraftItems.XF5U;
    public static final DeferredItem<AircraftItem> F4U7 = AircraftItems.F4U7;
    public static final DeferredItem<AircraftItem> JU87C = AircraftItems.JU87C;
    public static final DeferredItem<AircraftItem> BTD_DESTROYER = AircraftItems.BTD_DESTROYER;
    public static final DeferredItem<AircraftItem> WYVERN = AircraftItems.WYVERN;
    public static final DeferredItem<AircraftItem> SKYRAIDER = AircraftItems.SKYRAIDER;
    public static final DeferredItem<AircraftItem> BARRACUDA = AircraftItems.BARRACUDA;
    public static final DeferredItem<AircraftItem> RYUSEI = AircraftItems.RYUSEI;
    public static final DeferredItem<AircraftItem> TENGA = AircraftItems.TENGA;
    // --- 侦察机 ---
    public static final DeferredItem<AircraftItem> TYPE0_RECON = AircraftItems.TYPE0_RECON;
    public static final DeferredItem<AircraftItem> C1_RECON = AircraftItems.C1_RECON;
    public static final DeferredItem<AircraftItem> SAIUN_RECON = AircraftItems.SAIUN_RECON;

    // ===== 创造模式弹药库（调试工具，extracted to AmmoItems） =====
    public static final DeferredItem<CreativeAmmoCacheItem> CREATIVE_AMMO_CACHE = AmmoItems.CREATIVE_AMMO_CACHE;

    // ===== Aviation Ammo (Phase 18) (extracted to AmmoItems) =====
    public static final DeferredItem<Item> AERIAL_TORPEDO = AmmoItems.AERIAL_TORPEDO;
    // Unified aerial bomb (replaces small/medium distinction)
    public static final DeferredItem<Item> AERIAL_BOMB = AmmoItems.AERIAL_BOMB;
    // 核航弹（副本/08，仅三架水平轰炸机可挂）
    public static final DeferredItem<Item> NUCLEAR_AERIAL_BOMB = AmmoItems.NUCLEAR_AERIAL_BOMB;
    // 深水炸弹
    public static final DeferredItem<Item> DEPTH_CHARGE = AmmoItems.DEPTH_CHARGE;
    // Fighter ammo (子弹)

    // 弹丸渲染用隐藏物品（不加入创造模式标签页）
    public static final DeferredItem<Item> PROJECTILE_BULLET = AmmoItems.PROJECTILE_BULLET;

    // 炮弹 3D 渲染载体（隐藏物品）
    public static final DeferredItem<Item> SHELL_PROJECTILE_SMALL = AmmoItems.SHELL_PROJECTILE_SMALL;
    public static final DeferredItem<Item> SHELL_PROJECTILE_MEDIUM = AmmoItems.SHELL_PROJECTILE_MEDIUM;
    public static final DeferredItem<Item> SHELL_PROJECTILE_LARGE = AmmoItems.SHELL_PROJECTILE_LARGE;

    // 导弹 3D 渲染载体（隐藏物品）
    public static final DeferredItem<Item> MISSILE_PROJECTILE_ANTI_AIR = AmmoItems.MISSILE_PROJECTILE_ANTI_AIR;
    public static final DeferredItem<Item> MISSILE_PROJECTILE_ANTI_SHIP = AmmoItems.MISSILE_PROJECTILE_ANTI_SHIP;
    public static final DeferredItem<Item> MISSILE_PROJECTILE_ROCKET = AmmoItems.MISSILE_PROJECTILE_ROCKET;

    // ===== Phase 19: Floating Target（已迁移到 MaterialItems） =====
    public static final DeferredItem<FloatingTargetItem> FLOATING_TARGET = MaterialItems.FLOATING_TARGET;

    // ===== Sonar (extracted to AircraftItems) =====
    public static final DeferredItem<SonarItem> STANDARD_SONAR = AircraftItems.STANDARD_SONAR;
    public static final DeferredItem<SonarItem> IMPROVED_SONAR = AircraftItems.IMPROVED_SONAR;
    public static final DeferredItem<SonarItem> ADVANCED_SONAR = AircraftItems.ADVANCED_SONAR;

    // ===== Radar (extracted to AircraftItems) =====
    public static final DeferredItem<RadarItem> STANDARD_SURFACE_RADAR = AircraftItems.STANDARD_SURFACE_RADAR;
    public static final DeferredItem<RadarItem> STANDARD_AIR_RADAR = AircraftItems.STANDARD_AIR_RADAR;
    public static final DeferredItem<FireControlRadarItem> STANDARD_FIRE_CONTROL_RADAR =
            AircraftItems.STANDARD_FIRE_CONTROL_RADAR;
    public static final DeferredItem<RadarItem> IMPROVED_SURFACE_RADAR = AircraftItems.IMPROVED_SURFACE_RADAR;
    public static final DeferredItem<RadarItem> ADVANCED_SURFACE_RADAR = AircraftItems.ADVANCED_SURFACE_RADAR;
    public static final DeferredItem<RadarItem> IMPROVED_AA_RADAR = AircraftItems.IMPROVED_AA_RADAR;
    public static final DeferredItem<RadarItem> ADVANCED_AA_RADAR = AircraftItems.ADVANCED_AA_RADAR;
    public static final DeferredItem<FireControlRadarItem> IMPROVED_FIRE_CONTROL_RADAR =
            AircraftItems.IMPROVED_FIRE_CONTROL_RADAR;
    public static final DeferredItem<FireControlRadarItem> ADVANCED_FIRE_CONTROL_RADAR =
            AircraftItems.ADVANCED_FIRE_CONTROL_RADAR;

    // ===== Engines (extracted to AircraftItems) =====
    public static final DeferredItem<EngineItem> STANDARD_ENGINE = AircraftItems.STANDARD_ENGINE;
    public static final DeferredItem<EngineItem> IMPROVED_ENGINE = AircraftItems.IMPROVED_ENGINE;
    public static final DeferredItem<EngineItem> ADVANCED_ENGINE = AircraftItems.ADVANCED_ENGINE;
    public static final DeferredItem<EngineItem> HIGH_PRESSURE_BOILER = AircraftItems.HIGH_PRESSURE_BOILER;
    public static final DeferredItem<EngineItem> DIESEL_ENGINE = AircraftItems.DIESEL_ENGINE;

    // ===== Torpedo Reload Enhancement (extracted to SpecialtyItems) =====
    public static final DeferredItem<TorpedoReloadItem> TORPEDO_RELOAD = SpecialtyItems.TORPEDO_RELOAD;

    // ===== Torpedo Launchers (extracted to WeaponItems) =====
    public static final DeferredItem<TorpedoLauncherItem> QUAD_TORPEDO_LAUNCHER = WeaponItems.QUAD_TORPEDO_LAUNCHER;
    public static final DeferredItem<TorpedoLauncherItem> QUINTUPLE_TORPEDO_LAUNCHER = WeaponItems.QUINTUPLE_TORPEDO_LAUNCHER;
    // 数值/08 图鉴鱼雷发射器
    public static final DeferredItem<TorpedoLauncherItem> TRIPLE_533MM_TORPEDO = WeaponItems.TRIPLE_533MM_TORPEDO;
    public static final DeferredItem<TorpedoLauncherItem> QUAD_533MM_TORPEDO = WeaponItems.QUAD_533MM_TORPEDO;
    public static final DeferredItem<TorpedoLauncherItem> QUAD_533MM_TORPEDO_UR_HIGH_SPEED = WeaponItems.QUAD_533MM_TORPEDO_UR_HIGH_SPEED;
    public static final DeferredItem<TorpedoLauncherItem> QUINTUPLE_533MM_TORPEDO = WeaponItems.QUINTUPLE_533MM_TORPEDO;
    public static final DeferredItem<TorpedoLauncherItem> QUINTUPLE_533MM_TORPEDO_MK17 = WeaponItems.QUINTUPLE_533MM_TORPEDO_MK17;
    public static final DeferredItem<TorpedoLauncherItem> QUINTUPLE_21IN_TORPEDO_MK35 = WeaponItems.QUINTUPLE_21IN_TORPEDO_MK35;
    public static final DeferredItem<TorpedoLauncherItem> QUINTUPLE_TORPEDO_LAUNCHER_53_56 = WeaponItems.QUINTUPLE_TORPEDO_LAUNCHER_53_56;
    public static final DeferredItem<TorpedoLauncherItem> QUINTUPLE_TORPEDO_LAUNCHER_53_65 = WeaponItems.QUINTUPLE_TORPEDO_LAUNCHER_53_65;
    public static final DeferredItem<TorpedoLauncherItem> TRIPLE_61CM_TORPEDO = WeaponItems.TRIPLE_61CM_TORPEDO;
    public static final DeferredItem<TorpedoLauncherItem> QUAD_61CM_TORPEDO = WeaponItems.QUAD_61CM_TORPEDO;
    public static final DeferredItem<TorpedoLauncherItem> TORPEDO_LAUNCHER_61CM_TYPE9 = WeaponItems.TORPEDO_LAUNCHER_61CM_TYPE9;
    public static final DeferredItem<TorpedoLauncherItem> QUINTUPLE_61CM_TORPEDO = WeaponItems.QUINTUPLE_61CM_TORPEDO;
    public static final DeferredItem<TorpedoLauncherItem> JAPANESE_SEXTUPLE_61CM_TORPEDO = WeaponItems.JAPANESE_SEXTUPLE_61CM_TORPEDO;
    public static final DeferredItem<TorpedoLauncherItem> SEXTUPLE_61CM_TORPEDO_LAUNCHER_93M3 = WeaponItems.SEXTUPLE_61CM_TORPEDO_LAUNCHER_93M3;
    public static final DeferredItem<TorpedoLauncherItem> SEPTUPLE_TORPEDO_LAUNCHER = WeaponItems.SEPTUPLE_TORPEDO_LAUNCHER;
    public static final DeferredItem<TorpedoLauncherItem> SEPTUPLE_TORPEDO_LAUNCHER_93M3 = WeaponItems.SEPTUPLE_TORPEDO_LAUNCHER_93M3;
    public static final DeferredItem<TorpedoLauncherItem> JAPANESE_TRIPLE_72CM_TORPEDO = WeaponItems.JAPANESE_TRIPLE_72CM_TORPEDO;
    public static final DeferredItem<TorpedoLauncherItem> QUAD_TYPE0_72CM_TORPEDO = WeaponItems.QUAD_TYPE0_72CM_TORPEDO;
    public static final DeferredItem<TorpedoLauncherItem> CLT_QUAD_TORPEDO_LAUNCHER_TYPE0 = WeaponItems.CLT_QUAD_TORPEDO_LAUNCHER_TYPE0;
    public static final java.util.List<DeferredItem<TorpedoLauncherItem>> CATALOG_TORPEDO_LAUNCHERS = WeaponItems.CATALOG_TORPEDO_LAUNCHERS;

    // ===== Depth Charge Launchers (extracted to WeaponItems) =====
    public static final DeferredItem<DepthChargeLauncherItem> DEPTH_CHARGE_LAUNCHER = WeaponItems.DEPTH_CHARGE_LAUNCHER;
    public static final DeferredItem<DepthChargeLauncherItem> DEPTH_CHARGE_LAUNCHER_IMPROVED = WeaponItems.DEPTH_CHARGE_LAUNCHER_IMPROVED;
    public static final DeferredItem<DepthChargeLauncherItem> DEPTH_CHARGE_LAUNCHER_ADVANCED = WeaponItems.DEPTH_CHARGE_LAUNCHER_ADVANCED;

    // ===== Missile / Rocket Ammo (extracted to AmmoItems) =====
    public static final DeferredItem<MissileItem> SY1_MISSILE = AmmoItems.SY1_MISSILE;
    public static final DeferredItem<MissileItem> HARPOON_MISSILE = AmmoItems.HARPOON_MISSILE;
    public static final DeferredItem<MissileItem> TERRIER_MISSILE = AmmoItems.TERRIER_MISSILE;
    public static final DeferredItem<MissileItem> SEA_DART_MISSILE = AmmoItems.SEA_DART_MISSILE;
    public static final DeferredItem<MissileItem> SEACAT_MISSILE = AmmoItems.SEACAT_MISSILE;
    public static final DeferredItem<MissileItem> ROCKET_AMMO = AmmoItems.ROCKET_AMMO;

    // ===== Missile Launchers (extracted to WeaponItems) =====
    public static final DeferredItem<MissileLauncherItem> SY1_LAUNCHER = WeaponItems.SY1_LAUNCHER;
    public static final DeferredItem<MissileLauncherItem> MK14_HARPOON_LAUNCHER = WeaponItems.MK14_HARPOON_LAUNCHER;
    public static final DeferredItem<MissileLauncherItem> TERRIER_LAUNCHER = WeaponItems.TERRIER_LAUNCHER;
    public static final DeferredItem<MissileLauncherItem> SHIP_ROCKET_LAUNCHER = WeaponItems.SHIP_ROCKET_LAUNCHER;
    public static final DeferredItem<MissileLauncherItem> SEA_DART_LAUNCHER = WeaponItems.SEA_DART_LAUNCHER;
    public static final DeferredItem<MissileLauncherItem> SEACAT_LAUNCHER = WeaponItems.SEACAT_LAUNCHER;

    // ===== Dungeon System (v0.0.8) (extracted to SpecialtyItems / DungeonKeyItems) =====
    /** 通用钥匙，仅用于活动关。主线关卡钥匙见 {@link DungeonKeyItems}。 */
    public static final DeferredItem<com.piranport.dungeon.key.DungeonKeyItem> DUNGEON_KEY = SpecialtyItems.DUNGEON_KEY;

    /**
     * 返回关卡对应的钥匙物品；非法关卡返回 null。
     *
     * <p>30 把关卡钥匙注册在 {@link DungeonKeyItems}；它的类初始化由模组构造器显式触发，
     * 这里不再放静态字段，避免 ModItems 与 DungeonKeyItems 互为静态初始化入口。</p>
     */
    public static net.minecraft.world.item.Item stageDungeonKey(String stageId) {
        return DungeonKeyItems.stageKey(stageId);
    }

    // ===== Chapter Gating: Deploy Medal (通关纪念章) =====
    public static final DeferredItem<com.piranport.item.DeployMedalItem> DEPLOY_MEDAL_CH1 = SpecialtyItems.DEPLOY_MEDAL_CH1;
    public static final DeferredItem<com.piranport.item.DeployMedalItem> DEPLOY_MEDAL_CH2 = SpecialtyItems.DEPLOY_MEDAL_CH2;
    public static final DeferredItem<com.piranport.item.DeployMedalItem> DEPLOY_MEDAL_CH3 = SpecialtyItems.DEPLOY_MEDAL_CH3;
    public static final DeferredItem<com.piranport.item.DeployMedalItem> DEPLOY_MEDAL_CH4 = SpecialtyItems.DEPLOY_MEDAL_CH4;
    public static final DeferredItem<com.piranport.item.DeployMedalItem> DEPLOY_MEDAL_CH5 = SpecialtyItems.DEPLOY_MEDAL_CH5;
    public static final DeferredItem<com.piranport.item.DeployMedalItem> DEPLOY_MEDAL_CH6 = SpecialtyItems.DEPLOY_MEDAL_CH6;
    public static final DeferredItem<com.piranport.item.DeployMedalItem> DEPLOY_MEDAL_CH7 = SpecialtyItems.DEPLOY_MEDAL_CH7;

    public static final DeferredItem<com.piranport.dungeon.item.TownScrollItem> TOWN_SCROLL = SpecialtyItems.TOWN_SCROLL;
    public static final DeferredItem<BlockItem> DUNGEON_LECTERN = SpecialtyItems.DUNGEON_LECTERN;
    public static final DeferredItem<NavigationCompassItem> NAVIGATION_COMPASS = SpecialtyItems.NAVIGATION_COMPASS;

    // ===== Skin Cores (extracted to SpecialtyItems) =====
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_4 = SpecialtyItems.SKIN_CORE_4;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_5 = SpecialtyItems.SKIN_CORE_5;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_6 = SpecialtyItems.SKIN_CORE_6;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_7 = SpecialtyItems.SKIN_CORE_7;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_8 = SpecialtyItems.SKIN_CORE_8;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_9 = SpecialtyItems.SKIN_CORE_9;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_10 = SpecialtyItems.SKIN_CORE_10;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_11 = SpecialtyItems.SKIN_CORE_11;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_12 = SpecialtyItems.SKIN_CORE_12;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_13 = SpecialtyItems.SKIN_CORE_13;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_14 = SpecialtyItems.SKIN_CORE_14;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_15 = SpecialtyItems.SKIN_CORE_15;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_16 = SpecialtyItems.SKIN_CORE_16;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_17 = SpecialtyItems.SKIN_CORE_17;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_18 = SpecialtyItems.SKIN_CORE_18;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_19 = SpecialtyItems.SKIN_CORE_19;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_20 = SpecialtyItems.SKIN_CORE_20;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_21 = SpecialtyItems.SKIN_CORE_21;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_22 = SpecialtyItems.SKIN_CORE_22;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_23 = SpecialtyItems.SKIN_CORE_23;
    public static final DeferredItem<SkinCoreItem> SKIN_CORE_24 = SpecialtyItems.SKIN_CORE_24;

    // ===== Fuel (extracted to SpecialtyItems) =====
    public static final DeferredItem<Item> FUEL = SpecialtyItems.FUEL;

    // ===== Tools (extracted to SpecialtyItems) =====
    public static final DeferredItem<UnicornHarpItem> UNICORN_HARP = SpecialtyItems.UNICORN_HARP;

    // ===== 道具 (extracted to SpecialtyItems) =====
    public static final DeferredItem<Item> ELITE_DAMAGE_CONTROL = SpecialtyItems.ELITE_DAMAGE_CONTROL;
    public static final DeferredItem<FireExtinguisherItem> FIRE_EXTINGUISHER = SpecialtyItems.FIRE_EXTINGUISHER;

    // ===== Quick Repair (extracted to SpecialtyItems) =====
    public static final DeferredItem<com.piranport.item.QuickRepairItem> QUICK_REPAIR = SpecialtyItems.QUICK_REPAIR;

    // ===== Debug Terminal (extracted to SpecialtyItems) =====
    public static final DeferredItem<com.piranport.item.DebugTerminalItem> DEBUG_TERMINAL = SpecialtyItems.DEBUG_TERMINAL;

    // ===== Smoke Candle (extracted to SpecialtyItems) =====
    public static final DeferredItem<SmokeCandleItem> SMOKE_CANDLE = SpecialtyItems.SMOKE_CANDLE;

    // ===== Flare Launcher (extracted to SpecialtyItems) =====
    public static final DeferredItem<FlareLauncherItem> FLARE_LAUNCHER = SpecialtyItems.FLARE_LAUNCHER;

    // ===== Repair Kit (extracted to SpecialtyItems) =====
    public static final DeferredItem<RepairKitItem> REPAIR_KIT = SpecialtyItems.REPAIR_KIT;

    // ===== Kirin Headband (extracted to SpecialtyItems) =====
    public static final DeferredItem<KirinHeadbandItem> KIRIN_HEADBAND = SpecialtyItems.KIRIN_HEADBAND;

    // ===== Mysterious Weapon (extracted to SpecialtyItems) =====
    public static final DeferredItem<MysteriousWeaponItem> MYSTERIOUS_WEAPON = SpecialtyItems.MYSTERIOUS_WEAPON;

    // ===== Richelieu's Command Sword (extracted to SpecialtyItems) =====
    public static final DeferredItem<CommandSwordItem> RICHELIEU_COMMAND_SWORD = SpecialtyItems.RICHELIEU_COMMAND_SWORD;

    // ===== Ship Girl Core (extracted to SpecialtyItems) =====
    public static final DeferredItem<com.piranport.item.ShipGirlCoreItem> SHIPGIRL_CORE = SpecialtyItems.SHIPGIRL_CORE;
    public static final DeferredItem<Item> OATH_RING = SpecialtyItems.OATH_RING;

    // ===== Taihou's Umbrella (Shield) (extracted to SpecialtyItems) =====
    public static final DeferredItem<TaihouUmbrellaItem> TAIHOU_UMBRELLA = SpecialtyItems.TAIHOU_UMBRELLA;

    // ===== Eugen's Ship Shield (extracted to SpecialtyItems) =====
    public static final DeferredItem<EugenShieldItem> EUGEN_SHIELD = SpecialtyItems.EUGEN_SHIELD;

    // ===== Shoukaku's Scythe (extracted to SpecialtyItems) =====
    public static final DeferredItem<ShoukakuScytheItem> SHOUKAKU_SCYTHE = SpecialtyItems.SHOUKAKU_SCYTHE;

    // ===== Props Tab Icon (extracted to SpecialtyItems) =====
    public static final DeferredItem<Item> HENTAI_TROPHY = SpecialtyItems.HENTAI_TROPHY;

    // ===== Football Superstar Set (足球巨星套装) (extracted to SpecialtyItems) =====
    public static final DeferredItem<FootballArmorItem> SPIDER_GLOVES = SpecialtyItems.SPIDER_GLOVES;
    public static final DeferredItem<FootballArmorItem> BLUE_JERSEY = SpecialtyItems.BLUE_JERSEY;
    public static final DeferredItem<FootballArmorItem> RED_BLACK_SOCKS = SpecialtyItems.RED_BLACK_SOCKS;
    public static final DeferredItem<FootballArmorItem> MIRACLE_BOOTS = SpecialtyItems.MIRACLE_BOOTS;

    // ===== Hatsuyuki's Main Gun (初雪的主炮) (extracted to SpecialtyItems) =====
    public static final DeferredItem<HatsuyukiMainGunItem> HATSUYUKI_MAIN_GUN = SpecialtyItems.HATSUYUKI_MAIN_GUN;

    // ===== Gungnir (冈格尼尔) (extracted to SpecialtyItems) =====
    public static final DeferredItem<GungnirItem> GUNGNIR = SpecialtyItems.GUNGNIR;

    // ===== v0.0.11 Ruins — Reward Items (extracted to SpecialtyItems) =====
    public static final DeferredItem<TooltipItem> FLAG_J = SpecialtyItems.FLAG_J;
    public static final DeferredItem<TooltipItem> FLAG_E = SpecialtyItems.FLAG_E;
    public static final DeferredItem<TooltipItem> FLAG_U = SpecialtyItems.FLAG_U;
    public static final DeferredItem<TooltipItem> FLAG_G = SpecialtyItems.FLAG_G;
    public static final DeferredItem<TooltipItem> FLAG_F = SpecialtyItems.FLAG_F;
    public static final DeferredItem<TooltipItem> FLAG_I = SpecialtyItems.FLAG_I;
    public static final DeferredItem<TooltipItem> FLAG_C = SpecialtyItems.FLAG_C;
    public static final DeferredItem<ExperienceShellItem> EXP_SHELL = SpecialtyItems.EXP_SHELL;

    // ===== Deep Ocean Spawn Eggs (深海生成蛋) (extracted to SpecialtyItems) =====
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_NU_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_NU_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_BISMARCK_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_BISMARCK_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_SAVOY_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_SAVOY_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_PACHINA_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_PACHINA_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_SUPPLY_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_SUPPLY_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_DESTROYER_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_DESTROYER_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_AIR_DEFENSE_DESTROYER_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_AIR_DEFENSE_DESTROYER_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_HIGH_AIR_DEFENSE_DESTROYER_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_HIGH_AIR_DEFENSE_DESTROYER_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_LIGHT_CRUISER_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_LIGHT_CRUISER_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_HEAVY_CRUISER_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_HEAVY_CRUISER_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_BATTLE_CRUISER_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_BATTLE_CRUISER_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_BATTLESHIP_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_BATTLESHIP_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_LIGHT_CARRIER_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_LIGHT_CARRIER_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_CARRIER_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_CARRIER_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_SUBMARINE_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_SUBMARINE_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> ESCORT_TRANSPORT_SPAWN_EGG = SpecialtyItems.ESCORT_TRANSPORT_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_ARMORED_CARRIER_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_ARMORED_CARRIER_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_TORPEDO_CRUISER_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_TORPEDO_CRUISER_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_TAIHOU_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_TAIHOU_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_SHINANO_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_SHINANO_SPAWN_EGG;
    public static final DeferredItem<SpawnEggItem> DEEP_OCEAN_ZUIKAKU_SPAWN_EGG = SpecialtyItems.DEEP_OCEAN_ZUIKAKU_SPAWN_EGG;
}
