package com.piranport.registry;

import com.piranport.PiranPort;
import com.piranport.skill.SkillEnchantments;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

public class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, PiranPort.MOD_ID);

    // ===== 核心 — 舰装核心 =====
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> CORE_TAB =
            CREATIVE_TABS.register("core_tab", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.piranportr.core"))
                    // 链式排序：皮兰港标签页从 core_tab 起首尾相接，整串挂在原版最后一个
                    // 原版普通标签的最后一个是 SPAWN_EGGS；从这里接入，避免被原版标签夹在中间。
                    // 其余标签页各自 withTabsBefore 接到本模组的上一个标签，见下。
                    .withTabsBefore(CreativeModeTabs.SPAWN_EGGS)
                    .icon(() -> ModItems.MEDIUM_SHIP_CORE.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.SMALL_SHIP_CORE.get());
                        output.accept(ModItems.MEDIUM_SHIP_CORE.get());
                        output.accept(ModItems.LARGE_SHIP_CORE.get());
                        output.accept(ModItems.SUBMARINE_CORE.get());
                        // Fuel
                        output.accept(ModItems.FUEL.get());
                    }).build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> SKILL_BOOKS_TAB =
            CREATIVE_TABS.register("skill_books_tab", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.piranportr.skill_books"))
                    .withTabsBefore(ResourceKey.create(Registries.CREATIVE_MODE_TAB, PiranPort.modId("core_tab")))
                    .icon(Items.ENCHANTED_BOOK::getDefaultInstance)
                    .displayItems((parameters, output) -> parameters.holders()
                            .lookupOrThrow(Registries.ENCHANTMENT).get(SkillEnchantments.SKILLS)
                            .ifPresent(skills -> skills.forEach(skill -> output.accept(
                                    EnchantedBookItem.createForEnchantment(new EnchantmentInstance(skill, 1))))))
                    .build());

    // ===== 武器 — 火炮 / 鱼雷发射器 / 导弹发射器 =====
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> WEAPONS_TAB =
            CREATIVE_TABS.register("weapons_tab", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.piranportr.weapons"))
                    .withTabsBefore(ResourceKey.create(Registries.CREATIVE_MODE_TAB, PiranPort.modId("skill_books_tab")))
                    .icon(() -> ModItems.MEDIUM_GUN.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        // Guns（medium_gun 仍未并入 07 表，单独放）
                        output.accept(ModItems.MEDIUM_GUN.get());
                        // 策划决策/数值/07 火炮注册表 62 门（含日本12厘米单装炮、日本12.7厘米连装炮、
                        // 德国双联380毫米炮），按表顺序
                        for (net.minecraft.world.item.Item gun : WeaponItems.allCatalogGuns()) output.accept(gun);
                        output.accept(ModItems.FRENCH_QUAD_380MM_GUN.get());
                        output.accept(ModItems.FOURTEEN_BARREL_GUN.get());

                        // Torpedo Launchers
                        output.accept(ModItems.QUAD_TORPEDO_LAUNCHER.get());
                        output.accept(ModItems.QUINTUPLE_TORPEDO_LAUNCHER.get());
                        ModItems.CATALOG_TORPEDO_LAUNCHERS.forEach(l -> output.accept(l.get()));

                        // Depth Charge Launchers
                        output.accept(ModItems.DEPTH_CHARGE_LAUNCHER.get());
                        output.accept(ModItems.DEPTH_CHARGE_LAUNCHER_IMPROVED.get());
                        output.accept(ModItems.DEPTH_CHARGE_LAUNCHER_ADVANCED.get());

                        // Missile Launchers
                        output.accept(ModItems.SY1_LAUNCHER.get());
                        output.accept(ModItems.MK14_HARPOON_LAUNCHER.get());
                        output.accept(ModItems.TERRIER_LAUNCHER.get());
                        output.accept(ModItems.SHIP_ROCKET_LAUNCHER.get());
                        output.accept(ModItems.SEA_DART_LAUNCHER.get());
                        output.accept(ModItems.SEACAT_LAUNCHER.get());
                    }).build());

    // ===== 航空 — 飞机 =====
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> AVIATION_TAB =
            CREATIVE_TABS.register("aviation_tab", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.piranportr.aviation"))
                    .withTabsBefore(ResourceKey.create(Registries.CREATIVE_MODE_TAB, PiranPort.modId("weapons_tab")))  // 链式排序：紧接 weapons_tab
                    .icon(() -> ModItems.SEAFIRE.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        // Generic
                        // Torpedo bombers
                        output.accept(ModItems.SWORDFISH_TORPEDO.get());
                        output.accept(ModItems.SWORDFISH_ASW.get());
                        output.accept(ModItems.TBF_TORPEDO.get());
                        output.accept(AircraftItems.TBD_DEVASTATOR.get());
                        output.accept(ModItems.TBF_ASW.get());
                        output.accept(ModItems.TENZAN_TORPEDO.get());
                        output.accept(ModItems.TYPE97_TORPEDO.get());
                        output.accept(ModItems.SKY_PIRATE_TORPEDO.get());
                        output.accept(ModItems.BARRACUDA.get());
                        output.accept(ModItems.RYUSEI.get());
                        output.accept(ModItems.TENGA.get());
                        // Dive bombers
                        output.accept(ModItems.PETREL_BOMBER.get());
                        output.accept(ModItems.TYPE99_DIVE_BOMBER.get());
                        output.accept(ModItems.SBD_DAUNTLESS.get());
                        output.accept(ModItems.FIREFLY_AS_MK5.get());
                        output.accept(ModItems.SUISEI_BOMBER.get());
                        output.accept(ModItems.JU87C.get());
                        output.accept(ModItems.BTD_DESTROYER.get());
                        output.accept(ModItems.WYVERN.get());
                        output.accept(ModItems.SKYRAIDER.get());
                        // Level bombers
                        output.accept(ModItems.SEIUN_KAI_BOMBER.get());
                        output.accept(ModItems.B25_BOMBER.get());
                        output.accept(ModItems.XA2J_BOMBER.get());
                        // Fighters
                        output.accept(ModItems.F6F_HELLCAT_ROCKET.get());
                        output.accept(ModItems.F4U7.get());
                        output.accept(ModItems.SEAFIRE.get());
                        output.accept(ModItems.ZERO_MODEL52.get());
                        output.accept(ModItems.F4F_WILDCAT.get());
                        output.accept(ModItems.F4U_CORSAIR_ICE.get());
                        output.accept(ModItems.F4U_CORSAIR.get());
                        output.accept(ModItems.F2H_BANSHEE.get());
                        output.accept(ModItems.TYPE96_FIGHTER.get());
                        output.accept(ModItems.F2A_BUFFALO.get());
                        output.accept(ModItems.REPPU.get());
                        output.accept(ModItems.SEAFANG.get());
                        output.accept(ModItems.XF5U.get());
                        // Recon
                        output.accept(ModItems.TYPE0_RECON.get());
                        output.accept(ModItems.C1_RECON.get());
                        output.accept(ModItems.SAIUN_RECON.get());

                        // 深海编队
                        output.accept(AircraftItems.DEEP_SEA_FIGHTER_1.get());
                        output.accept(AircraftItems.DEEP_SEA_FIGHTER_2.get());
                        output.accept(AircraftItems.DEEP_SEA_BOMBER_1.get());
                        output.accept(AircraftItems.DEEP_SEA_BOMBER_2.get());
                        output.accept(AircraftItems.DEEP_SEA_TORPEDO_BOMBER_1.get());
                        output.accept(AircraftItems.DEEP_SEA_TORPEDO_BOMBER_2.get());
                    }).build());

    // ===== 强化 — 装甲 / 声纳 / 动力 / 皮肤 =====
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> ENHANCEMENT_TAB =
            CREATIVE_TABS.register("enhancement_tab", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.piranportr.enhancement"))
                    .withTabsBefore(ResourceKey.create(Registries.CREATIVE_MODE_TAB, PiranPort.modId("aviation_tab")))  // 链式排序：紧接 aviation_tab
                    .icon(() -> ModItems.MEDIUM_ARMOR_PLATE.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        // Armor Plates
                        output.accept(ModItems.SMALL_ARMOR_PLATE.get());
                        output.accept(ModItems.MEDIUM_ARMOR_PLATE.get());
                        output.accept(ModItems.LARGE_ARMOR_PLATE.get());
                        // 自动近防炮 17 座 — 策划决策/舰装/06-自动近防炮
                        output.accept(ModItems.US_TWIN_OERLIKON_20MM.get());
                        output.accept(ModItems.GERMAN_TWIN_37MM_AA.get());
                        output.accept(ModItems.GERMAN_QUAD_20MM_AA.get());
                        output.accept(ModItems.US_TWIN_BOFORS_40MM.get());
                        output.accept(ModItems.QUAD_POM_POM_40MM.get());
                        output.accept(ModItems.UP_MARK_I.get());
                        output.accept(ModItems.FRENCH_QUAD_37MM_AA.get());
                        output.accept(ModItems.US_QUAD_BOFORS_40MM.get());
                        output.accept(ModItems.OCTUPLE_POM_POM_40MM.get());
                        output.accept(ModItems.JAPANESE_28_TUBE_AA_ROCKET.get());
                        output.accept(ModItems.SM24_ZIF_TWIN_57MM.get());
                        output.accept(ModItems.AK230.get());
                        output.accept(ModItems.BRITISH_SEXTUPLE_BOFORS_40MM.get());
                        output.accept(ModItems.SM20_ZIF_QUAD_45MM.get());
                        output.accept(ModItems.BOFORS_M1951_TWIN_57MM.get());
                        output.accept(ModItems.ZIF75_QUAD_57MM.get());
                        output.accept(ModItems.US_TWIN_3INCH_AA.get());
                        // 三档声纳；6-1、7-1 奖励池投放对应专属蓝图。
                        output.accept(ModItems.STANDARD_SONAR.get());
                        output.accept(ModItems.IMPROVED_SONAR.get());
                        output.accept(ModItems.ADVANCED_SONAR.get());
                        // Radar — 对海 / 对空 / 声纳三种索敌目标各一台
                        output.accept(ModItems.STANDARD_SURFACE_RADAR.get());
                        output.accept(ModItems.IMPROVED_SURFACE_RADAR.get());
                        output.accept(ModItems.ADVANCED_SURFACE_RADAR.get());
                        output.accept(ModItems.STANDARD_AIR_RADAR.get());
                        output.accept(ModItems.IMPROVED_AA_RADAR.get());
                        output.accept(ModItems.ADVANCED_AA_RADAR.get());
                        // 火控雷达 — 给炮弹做追踪（策划决策/火控/05），与上面两台索敌雷达不同类
                        output.accept(ModItems.STANDARD_FIRE_CONTROL_RADAR.get());
                        output.accept(ModItems.IMPROVED_FIRE_CONTROL_RADAR.get());
                        output.accept(ModItems.ADVANCED_FIRE_CONTROL_RADAR.get());
                        // Engines
                        output.accept(ModItems.STANDARD_ENGINE.get());
                        output.accept(ModItems.IMPROVED_ENGINE.get());
                        output.accept(ModItems.ADVANCED_ENGINE.get());
                        output.accept(ModItems.HIGH_PRESSURE_BOILER.get());
                        output.accept(ModItems.DIESEL_ENGINE.get());
                        // Torpedo Reload
                        output.accept(ModItems.TORPEDO_RELOAD.get());
                        // Skin Cores
                        output.accept(SpecialtyItems.SKIN_PACK_C.get());
                        output.accept(SpecialtyItems.SKIN_PACK_E.get());
                        output.accept(SpecialtyItems.SKIN_PACK_F.get());
                        output.accept(SpecialtyItems.SKIN_PACK_G.get());
                        output.accept(SpecialtyItems.SKIN_PACK_I.get());
                        output.accept(SpecialtyItems.SKIN_PACK_J.get());
                        output.accept(SpecialtyItems.SKIN_PACK_U.get());
                        output.accept(ModItems.SKIN_CORE_4.get());
                        output.accept(ModItems.SKIN_CORE_5.get());
                        output.accept(ModItems.SKIN_CORE_6.get());
                        output.accept(ModItems.SKIN_CORE_7.get());
                        output.accept(ModItems.SKIN_CORE_8.get());
                        output.accept(ModItems.SKIN_CORE_9.get());
                        output.accept(ModItems.SKIN_CORE_10.get());
                        output.accept(ModItems.SKIN_CORE_11.get());
                        output.accept(ModItems.SKIN_CORE_12.get());
                        output.accept(ModItems.SKIN_CORE_13.get());
                        output.accept(ModItems.SKIN_CORE_14.get());
                        output.accept(ModItems.SKIN_CORE_15.get());
                        output.accept(ModItems.SKIN_CORE_16.get());
                        output.accept(ModItems.SKIN_CORE_17.get());
                        output.accept(ModItems.SKIN_CORE_18.get());
                        output.accept(ModItems.SKIN_CORE_19.get());
                        output.accept(ModItems.SKIN_CORE_20.get());
                        output.accept(ModItems.SKIN_CORE_21.get());
                        output.accept(ModItems.SKIN_CORE_22.get());
                        output.accept(ModItems.SKIN_CORE_23.get());
                        output.accept(ModItems.SKIN_CORE_24.get());
                    }).build());

    // ===== 弹药 — 炮弹 / 鱼雷弹药 / 航空弹药 =====
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> AMMO_TAB =
            CREATIVE_TABS.register("ammo_tab", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.piranportr.ammo"))
                    .withTabsBefore(ResourceKey.create(Registries.CREATIVE_MODE_TAB, PiranPort.modId("enhancement_tab")))  // 链式排序：紧接 enhancement_tab
                    .icon(() -> ModItems.MEDIUM_HE_SHELL.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        // HE Shells
                        output.accept(ModItems.SMALL_HE_SHELL.get());
                        output.accept(ModItems.MEDIUM_HE_SHELL.get());
                        output.accept(ModItems.LARGE_HE_SHELL.get());
                        // MK23 核炮弹 — 副本/08 决策（仅大口径主炮可用）
                        output.accept(ModItems.MK23_NUCLEAR_SHELL.get());
                        // AP Shells
                        output.accept(ModItems.SMALL_AP_SHELL.get());
                        output.accept(ModItems.MEDIUM_AP_SHELL.get());
                        output.accept(ModItems.LARGE_AP_SHELL.get());
                        // 特种 AP（91 式 / 一式 / 超重弹）—— 依据弹药-AP弹穿甲设计
                        output.accept(ModItems.TYPE_91_AP_SHELL.get());
                        output.accept(ModItems.TYPE_1_AP_SHELL.get());
                        output.accept(ModItems.SUPER_HEAVY_AP_SHELL.get());
                        // VT Shell
                        output.accept(ModItems.SMALL_VT_SHELL.get());
                        // Type 3 Shells
                        output.accept(ModItems.SMALL_TYPE3_SHELL.get());
                        output.accept(ModItems.MEDIUM_TYPE3_SHELL.get());
                        output.accept(ModItems.LARGE_TYPE3_SHELL.get());
                        // Torpedo Ammo (legacy)
                        output.accept(ModItems.TORPEDO_533MM.get());
                        output.accept(ModItems.TORPEDO_610MM.get());
                        output.accept(ModItems.MAGNETIC_TORPEDO_533MM.get());
                        output.accept(ModItems.WIRE_GUIDED_TORPEDO_533MM.get());
                        output.accept(ModItems.ACOUSTIC_TORPEDO_533MM.get());
                        // Torpedo Ammo (named)
                        output.accept(ModItems.TORPEDO_533MM_G7A.get());
                        output.accept(ModItems.MAGNETIC_TORPEDO_533MM_G7A.get());
                        output.accept(ModItems.TORPEDO_533MM_MK17.get());
                        output.accept(ModItems.TORPEDO_533MM_MK14.get());
                        output.accept(ModItems.TORPEDO_533MM_MK16.get());
                        output.accept(ModItems.MAGNETIC_TORPEDO_533MM_G7E.get());
                        output.accept(ModItems.ACOUSTIC_TORPEDO_533MM_G7E.get());
                        output.accept(ModItems.WIRE_GUIDED_TORPEDO_533MM_G7E.get());
                        output.accept(ModItems.ACOUSTIC_TORPEDO_533MM_MK27.get());
                        output.accept(ModItems.TORPEDO_530MM_TYPE95.get());
                        output.accept(ModItems.TORPEDO_610MM_TYPE91.get());
                        output.accept(ModItems.TORPEDO_610MM_TYPE92.get());
                        output.accept(ModItems.TORPEDO_610MM_TYPE93_MK1.get());
                        output.accept(ModItems.TORPEDO_610MM_TYPE93_MK3.get());
                        output.accept(ModItems.TORPEDO_610MM_TYPE95_MK2.get());
                        output.accept(ModItems.TORPEDO_720MM_TYPE0.get());
                        output.accept(ModItems.TORPEDO_533MM_MK13.get());
                        output.accept(ModItems.TORPEDO_533MM_53_38.get());
                        // Aviation Ammo
                        output.accept(ModItems.AERIAL_BOMB.get());
                        output.accept(ModItems.NUCLEAR_AERIAL_BOMB.get());
                        output.accept(ModItems.AERIAL_TORPEDO.get());
                        output.accept(ModItems.DEPTH_CHARGE.get());
                        // Missile / Rocket Ammo
                        output.accept(ModItems.SY1_MISSILE.get());
                        output.accept(ModItems.HARPOON_MISSILE.get());
                        output.accept(ModItems.TERRIER_MISSILE.get());
                        output.accept(ModItems.SEA_DART_MISSILE.get());
                        output.accept(ModItems.SEACAT_MISSILE.get());
                        output.accept(ModItems.ROCKET_AMMO.get());
                        // 调试工具：创造模式弹药库
                        output.accept(ModItems.CREATIVE_AMMO_CACHE.get());
                    }).build());

    // ===== 道具 — 工具 / 副本道具 =====
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> PROPS_TAB =
            CREATIVE_TABS.register("props_tab", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.piranportr.props"))
                    .withTabsBefore(ResourceKey.create(Registries.CREATIVE_MODE_TAB, PiranPort.modId("ammo_tab")))  // 链式排序：紧接 ammo_tab
                    .icon(() -> ModItems.HENTAI_TROPHY.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.HENTAI_TROPHY.get());
                        output.accept(ModItems.UNICORN_HARP.get());
                        // 主线关卡钥匙在独立的「副本钥匙」标签页；这里只放章末奖章。
                        output.accept(ModItems.DEPLOY_MEDAL_CH1.get());
                        output.accept(ModItems.DEPLOY_MEDAL_CH2.get());
                        output.accept(ModItems.DEPLOY_MEDAL_CH3.get());
                        output.accept(ModItems.DEPLOY_MEDAL_CH4.get());
                        output.accept(ModItems.DEPLOY_MEDAL_CH5.get());
                        output.accept(ModItems.DEPLOY_MEDAL_CH6.get());
                        output.accept(ModItems.DEPLOY_MEDAL_CH7.get());
                        output.accept(ModItems.TOWN_SCROLL.get());
                        output.accept(ModItems.NAVIGATION_COMPASS.get());
                        output.accept(ModItems.ELITE_DAMAGE_CONTROL.get());
                        output.accept(ModItems.FIRE_EXTINGUISHER.get());
                        output.accept(ModItems.QUICK_REPAIR.get());
                        output.accept(ModItems.SMOKE_CANDLE.get());
                        output.accept(ModItems.FLARE_LAUNCHER.get());
                        output.accept(ModItems.KIRIN_HEADBAND.get());
                        output.accept(ModItems.REPAIR_KIT.get());
                        output.accept(ModItems.MYSTERIOUS_WEAPON.get());
                        output.accept(ModItems.RICHELIEU_COMMAND_SWORD.get());
                        output.accept(ModItems.SHIPGIRL_CORE.get());
                        output.accept(ModItems.OATH_RING.get());
                        output.accept(ModItems.TAIHOU_UMBRELLA.get());
                        output.accept(ModItems.EUGEN_SHIELD.get());
                        output.accept(ModItems.SHOUKAKU_SCYTHE.get());
                        // Football Superstar Set
                        output.accept(ModItems.SPIDER_GLOVES.get());
                        output.accept(ModItems.BLUE_JERSEY.get());
                        output.accept(ModItems.RED_BLACK_SOCKS.get());
                        output.accept(ModItems.MIRACLE_BOOTS.get());
                        // Hatsuyuki's Main Gun
                        output.accept(ModItems.HATSUYUKI_MAIN_GUN.get());
                        // Gungnir
                        output.accept(ModItems.GUNGNIR.get());
                    }).build());

    // ===== 副本钥匙 — 通用活动钥匙 + 30 把主线关卡钥匙 =====
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> DUNGEON_KEYS_TAB =
            CREATIVE_TABS.register("dungeon_keys_tab", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.piranportr.dungeon_keys"))
                    .withTabsBefore(ResourceKey.create(Registries.CREATIVE_MODE_TAB, PiranPort.modId("props_tab")))  // 链式排序：紧接 props_tab
                    .icon(() -> DungeonKeyItems.stageKey("1-1").getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        // 通用钥匙只服务活动关；主线按章、按关列出，顺序与 DungeonKeyItems 一致。
                        output.accept(ModItems.DUNGEON_KEY.get());
                        for (List<String> stages : DungeonKeyItems.MAINLINE_STAGES.values()) {
                            for (String stageId : stages) {
                                net.minecraft.world.item.Item key = DungeonKeyItems.stageKey(stageId);
                                if (key != null) output.accept(key);
                            }
                        }
                    }).build());

    // ===== 设施 — 装填设施 / 合成台 / 蓝图 =====
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> FACILITY_TAB =
            CREATIVE_TABS.register("facility_tab", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.piranportr.facility"))
                    .withTabsBefore(ResourceKey.create(Registries.CREATIVE_MODE_TAB, PiranPort.modId("dungeon_keys_tab")))  // 链式排序：紧接 dungeon_keys_tab
                    .icon(() -> ModItems.WEAPON_WORKBENCH.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.BAUXITE_ORE.get());
                        output.accept(ModItems.RAW_ALUMINUM.get());
                        output.accept(ModItems.ALUMINUM_INGOT.get());
                        output.accept(MaterialItems.ALUMINUM_NUGGET.get());
                        output.accept(MaterialItems.ALUMINUM_SHEET.get());
                        output.accept(ModItems.ALUMINUM_BLOCK.get());
                        output.accept(ModItems.RELOAD_FACILITY.get());
                        output.accept(MaterialItems.FLEET_STATION.get());
                        output.accept(ModItems.AMMO_WORKBENCH.get());
                        output.accept(ModItems.WEAPON_WORKBENCH.get());
                        output.accept(ModItems.BLUEPRINT_CHEST.get());
                        output.accept(ModItems.DUNGEON_LECTERN.get());
                        output.accept(ModItems.FLOATING_TARGET.get());
                        // 装备专属蓝图（数值/09）：创造栏按注册顺序列出，生存只从副本/结构箱获得。
                        WeaponItems.EQUIPMENT_BLUEPRINTS.values().forEach(b -> output.accept(b.get()));
                        output.accept(ModItems.SMALL_VT_SHELL_BLUEPRINT.get());
                        output.accept(ModItems.SMALL_TYPE3_SHELL_BLUEPRINT.get());
                        output.accept(ModItems.MEDIUM_TYPE3_SHELL_BLUEPRINT.get());
                        output.accept(ModItems.LARGE_TYPE3_SHELL_BLUEPRINT.get());
                        output.accept(ModItems.CREATIVE_BLUEPRINT.get());
                        output.accept(ModItems.DEBUG_TERMINAL.get());

                        // 图标与飞行中的弹体模型，供创造模式查看
                        output.accept(ModItems.TAB_ICON.get());
                        output.accept(ModItems.PROJECTILE_BULLET.get());
                        output.accept(ModItems.SHELL_PROJECTILE_SMALL.get());
                        output.accept(ModItems.SHELL_PROJECTILE_MEDIUM.get());
                        output.accept(ModItems.SHELL_PROJECTILE_LARGE.get());
                        output.accept(ModItems.MISSILE_PROJECTILE_ANTI_AIR.get());
                        output.accept(ModItems.MISSILE_PROJECTILE_ANTI_SHIP.get());
                        output.accept(ModItems.MISSILE_PROJECTILE_ROCKET.get());
                    }).build());

    // ===== 遗迹 — 深渊方块/国旗/档案 =====
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> RUINS_TAB =
            CREATIVE_TABS.register("ruins_tab", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.piranportr.ruins"))
                    .withTabsBefore(ResourceKey.create(Registries.CREATIVE_MODE_TAB, PiranPort.modId("facility_tab")))  // 链式排序：紧接 facility_tab
                    .icon(() -> ModItems.EXP_SHELL.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        // Blocks
                        output.accept(ModItems.ABYSSAL_SPAWNER.get());
                        output.accept(ModItems.CONFIDENTIAL_CARGO.get());
                        // Story and progression reward items
                        output.accept(ModItems.EXP_SHELL.get());
                        // National Flags
                        output.accept(ModItems.FLAG_J.get());
                        output.accept(ModItems.FLAG_E.get());
                        output.accept(ModItems.FLAG_U.get());
                        output.accept(ModItems.FLAG_G.get());
                        output.accept(ModItems.FLAG_F.get());
                        output.accept(ModItems.FLAG_I.get());
                        output.accept(ModItems.FLAG_C.get());
                    }).build());

    // ===== 刷怪蛋 — 所有刷怪蛋 =====
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> SPAWN_EGGS_TAB =
            CREATIVE_TABS.register("spawn_eggs_tab", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.piranportr.spawn_eggs"))
                    .withTabsBefore(ResourceKey.create(Registries.CREATIVE_MODE_TAB, PiranPort.modId("ruins_tab")))  // 链式排序：紧接 ruins_tab
                    .icon(() -> ModItems.DEEP_OCEAN_NU_SPAWN_EGG.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        // Deep Ocean Spawn Eggs
                        output.accept(ModItems.DEEP_OCEAN_NU_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_BISMARCK_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_SAVOY_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_PACHINA_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_SUPPLY_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_DESTROYER_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_AIR_DEFENSE_DESTROYER_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_HIGH_AIR_DEFENSE_DESTROYER_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_LIGHT_CRUISER_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_HEAVY_CRUISER_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_BATTLE_CRUISER_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_BATTLESHIP_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_LIGHT_CARRIER_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_CARRIER_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_SUBMARINE_SPAWN_EGG.get());
                        output.accept(ModItems.ESCORT_TRANSPORT_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_ARMORED_CARRIER_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_TORPEDO_CRUISER_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_TAIHOU_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_SHINANO_SPAWN_EGG.get());
                        output.accept(ModItems.DEEP_OCEAN_ZUIKAKU_SPAWN_EGG.get());
                    }).build());
}
