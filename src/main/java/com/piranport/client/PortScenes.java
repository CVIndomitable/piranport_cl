package com.piranport.client;

import com.piranport.dungeon.block.DungeonLecternBlock;
import com.piranport.dungeon.block.LecternPattern;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.createmod.ponder.api.scene.PonderStoryBoard;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.Set;

final class PortScenes implements PonderPlugin {
    @Override public String getModId() { return "piranport"; }

    @FunctionalInterface
    interface SceneList {
        void accept(PortChapter chapter, String deck, PonderStoryBoard story, ResourceLocation item);

        default void add(PortChapter chapter, String deck, PonderStoryBoard story, String... items) {
            for (String item : items) {
                var id = ResourceLocation.parse(item);
                if (BuiltInRegistries.ITEM.containsKey(id)) {
                    accept(chapter, deck, story, id);
                }
            }
        }
    }

    @Override
    public void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
        // 索引与动画共用入口清单，多幕物品在每章只列一次，不显示空章节。
        var chapters = new EnumMap<PortChapter, Set<ResourceLocation>>(PortChapter.class);
        forEachScene((chapter, deck, story, item) ->
                chapters.computeIfAbsent(chapter, ignored -> new LinkedHashSet<>()).add(item));
        chapters.forEach((chapter, items) -> chapter.register(helper, items));
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        forEachScene((chapter, deck, story, item) ->
                helper.addStoryBoard(item, deck, TutorialCardOverlay.wrap(story), chapter.id));
    }

    private static void forEachScene(SceneList scenes) {
        scenes.add(PortChapter.ORDNANCE, "deck5", PortScenes::air_defense_automatic_defense, "piranport:us_twin_oerlikon_20mm", "piranport:seacat_launcher", "piranport:seacat_missile");
        scenes.add(PortChapter.GUNS, "deck5", PortScenes::ammo_wheel_open_wheel, "piranport:single_small_gun", "piranport:small_he_shell", "piranport:small_ap_shell", "piranport:small_vt_shell", "piranport:small_type3_shell");
        scenes.add(PortChapter.GUNS, "deck5", PortScenes::shell_effects, "piranport:single_small_gun", "piranport:small_he_shell", "piranport:small_ap_shell",
                "piranport:small_vt_shell", "piranport:small_type3_shell", "piranport:medium_type3_shell", "piranport:large_type3_shell");
        scenes.add(PortChapter.GUNS, "deck5", PortScenes::ammo_wheel_wheel_limits, "piranport:single_small_gun", "piranport:small_he_shell", "piranport:small_ap_shell", "piranport:small_vt_shell", "piranport:small_type3_shell");
        scenes.add(PortChapter.SUPPLY, "deck5", PortScenes::ammo_workbench_ammo_categories, "piranport:ammo_workbench");
        scenes.add(PortChapter.SUPPLY, "deck5", PortScenes::ammo_workbench_ammo_automation, "piranport:ammo_workbench");
        scenes.add(PortChapter.DEFENSE, "deck5", AswTutorialOverlay::story, "piranport:standard_sonar", "piranport:swordfish_asw", "piranport:depth_charge_launcher", "piranport:depth_charge");
        scenes.add(PortChapter.AIR, "deck5", PortScenes::aviation_servicing_sortie_supplies, "piranport:f4f_wildcat", "piranport:fuel", "piranport:aerial_bomb", "piranport:aerial_torpedo");
        scenes.add(PortChapter.AIR, "deck5", PortScenes::aviation_servicing_reload_bar, "piranport:f4f_wildcat", "piranport:fuel", "piranport:aerial_bomb", "piranport:aerial_torpedo");
        scenes.add(PortChapter.GUNS, "deck5", PortScenes::cannon_cycle_aim_fire_reload, "piranport:single_small_gun");
        scenes.add(PortChapter.DEFENSE, "deck5", PortScenes::damage_control_fire_extinguisher, "piranport:fire_extinguisher");
        scenes.add(PortChapter.DEFENSE, "deck5", PortScenes::damage_control_quick_repair, "piranport:quick_repair");
        scenes.add(PortChapter.DEFENSE, "deck5", PortScenes::damage_control_flare_launcher, "piranport:flare_launcher");
        scenes.add(PortChapter.DEFENSE, "deck5", PortScenes::damage_control_smoke_candle, "piranport:smoke_candle");
        scenes.add(PortChapter.DETECTION, "deck5", PortScenes::detection_equipment_detection, "piranport:standard_surface_radar", "piranport:standard_aa_radar", "piranport:standard_sonar");
        scenes.add(PortChapter.DETECTION, "deck5", PortScenes::detection_equipment_fire_control, "piranport:standard_fire_control_radar");
        HarborLifeScenes.add(scenes);
        HarborAddonScenes.add(scenes);
        String[] entrances = java.util.stream.Stream.concat(
                java.util.stream.Stream.of("piranport:dungeon_lectern"),
                com.piranport.registry.DungeonKeyItems.ALL_STAGES.stream()
                        .map(stage -> "piranport:dungeon_key_" + stage.replace('-', '_')))
                .toArray(String[]::new);
        scenes.add(PortChapter.DUNGEON, "lectern_center", PortScenes::dungeon_lectern_entry_abandoned_portal, entrances);
        scenes.add(PortChapter.DUNGEON, "lectern_center", PortScenes::dungeon_lectern_entry_lectern_details, entrances);
        scenes.add(PortChapter.DUNGEON, "lectern_left", PortScenes::dungeon_nodes_progression, entrances);
        HarborWorkshopScenes.add(scenes, entrances);
        String[] enhancements = {"piranport:small_armor_plate", "piranport:standard_engine",
                "piranport:standard_sonar", "piranport:torpedo_reload"};
        scenes.add(PortChapter.CORE, "deck5", CoreInventoryOverlay::install, enhancements);
        scenes.add(PortChapter.CORE, "deck5", CoreInventoryOverlay::remove, enhancements);
        scenes.add(PortChapter.GUNS, "deck5", PortScenes::fire_control_scope_basic, "piranport:single_small_gun");
        scenes.add(PortChapter.GUNS, "deck5", PortScenes::fire_control_scope_toggle, "piranport:single_small_gun");
        String[] cores = {"piranport:small_ship_core", "piranport:medium_ship_core",
                "piranport:large_ship_core", "piranport:submarine_ship_core"};
        scenes.add(PortChapter.CORE, "deck5", CoreInventoryOverlay::voyage, cores);
        scenes.add(PortChapter.CORE, "deck5", CoreInventoryOverlay::fuel, "piranport:fuel");
        scenes.add(PortChapter.CORE, "deck5", PortScenes::first_voyage_weight, "piranport:small_ship_core", "piranport:medium_ship_core", "piranport:large_ship_core", "piranport:submarine_ship_core");
        scenes.add(PortChapter.CORE, "deck5", RiggingAppearanceOverlay::story,
                "piranport:small_ship_core", "piranport:medium_ship_core",
                "piranport:large_ship_core", "piranport:submarine_ship_core");
        scenes.add(PortChapter.LIFE, "deck5", PortScenes::processing_stone_mill, "piranport:stone_mill", "piranport:cooking_pot", "piranport:cutting_board");
        scenes.add(PortChapter.LIFE, "deck5", PortScenes::processing_cooking_pot, "piranport:stove", "piranport:stone_mill", "piranport:cooking_pot", "piranport:cutting_board");
        scenes.add(PortChapter.LIFE, "deck5", PortScenes::processing_cutting_board, "piranport:stone_mill", "piranport:cooking_pot", "piranport:cutting_board");
        scenes.add(PortChapter.SUPPLY, "reload_layout", PortScenes::reload_facility_reload_layout, "piranport:reload_facility");
        scenes.add(PortChapter.SUPPLY, "deck5", PortScenes::reload_facility_reload_rules, "piranport:reload_facility");
        scenes.add(PortChapter.CORE, "deck5", PortScenes::shipgirl_orders_recruit_and_order, "piranport:ship_girl_contract", "piranport:richelieu_command_sword");
        scenes.add(PortChapter.CORE, "deck5", PortScenes::skin_core_apply_skin, "piranport:skin_core_4", "piranport:skin_core_18");
        scenes.add(PortChapter.CORE, "deck5", PortScenes::skin_core_skin_notes, "piranport:skin_core_4", "piranport:skin_core_18");
        scenes.add(PortChapter.DEFENSE, "deck5", PortScenes::smoke_candle_smoke_place, "piranport:smoke_candle");
        scenes.add(PortChapter.DEFENSE, "deck5", PortScenes::smoke_candle_smoke_effect, "piranport:smoke_candle");
        scenes.add(PortChapter.SUPPLY, "deck5", PortScenes::supply_chain_production_and_loading, "piranport:ammo_workbench", "piranport:weapon_workbench", "piranport:reload_facility");
        scenes.add(PortChapter.ORDNANCE, "deck5", TorpedoGuidanceOverlay::story, "piranport:torpedo_533mm", "piranport:magnetic_torpedo_533mm", "piranport:acoustic_torpedo_533mm", "piranport:wire_guided_torpedo_533mm");
        scenes.add(PortChapter.ORDNANCE, "deck5", PortScenes::torpedo_manual_reload_manual_load, "piranport:quad_torpedo_launcher", "piranport:torpedo_533mm", "piranport:torpedo_reload");
        scenes.add(PortChapter.ORDNANCE, "deck5", PortScenes::torpedo_manual_reload_reload_rules, "piranport:quad_torpedo_launcher", "piranport:torpedo_533mm", "piranport:torpedo_reload");
        scenes.add(PortChapter.AIR, "deck9", PortScenes::torpedo_run_torpedo_attack_profile, "piranport:swordfish_torpedo", "piranport:aerial_torpedo");
        scenes.add(PortChapter.SUPPLY, "deck5", PortScenes::villager_economy_trade_cycle, "piranport:hentai_trophy", "piranport:weapon_workbench", "piranport:ammo_workbench", "piranport:stone_mill");
        scenes.add(PortChapter.SUPPLY, "deck5", PortScenes::weapon_workbench_weapon_synthesis, "piranport:weapon_workbench");
        scenes.add(PortChapter.SUPPLY, "deck5", PortScenes::weapon_workbench_weapon_in_use, "piranport:weapon_workbench");
    }

    static ItemStack item(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
    }

    private static ItemStack readyAircraft(String id) {
        ItemStack stack = item("piranport:" + id);
        var definition = com.piranport.aviation.AircraftDefinitionService.resolve(stack);
        if (definition != null) {
            int capacity = com.piranport.aviation.AircraftStatsService.resolve(definition).fuelCapacity();
            var state = com.piranport.aviation.AircraftDefinitionService.stateOf(stack)
                    .withCurrentFuel(capacity)
                    .withPayload(true, false);
            stack.set(com.piranport.registry.ModDataComponents.AIRCRAFT_STATE.get(), state);
        }
        return stack;
    }

    private static void spawn(SceneBuilder scene, String id, Vec3 pos, float yaw) {
        scene.world().createEntity(level -> {
            var entity = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(id)).create(level);
            if (entity != null) entity.moveTo(pos.x, pos.y, pos.z, yaw, 0);
            return entity;
        });
    }

    private static void spawnEngagement(SceneBuilder scene, String enemyId, Vec3 playerPos, Vec3 enemyPos) {
        spawnShipGirl(scene, playerPos, 4);
        spawn(scene, enemyId, enemyPos, 270.0f);
    }

    private static void spawnShipGirl(SceneBuilder scene, Vec3 pos, int skinVariant) {
        scene.world().createEntity(level -> {
            var entity = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("piranport:ship_girl")).create(level);
            if (entity instanceof com.piranport.npc.shipgirl.ShipGirlEntity girl) {
                girl.moveTo(pos.x, pos.y, pos.z, 90.0f, 0);
                girl.setSkinVariant(skinVariant);
            }
            return entity;
        });
    }

    private static void air_defense_automatic_defense(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("air_defense_automatic_defense", "Automatic Air Defense");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().createItemEntity(new Vec3(1.5, 2.5, 2.5), Vec3.ZERO, item("piranport:small_ship_core"));
        scene.world().createItemEntity(new Vec3(2.5, 2.5, 2.5), Vec3.ZERO, item("piranport:us_twin_oerlikon_20mm"));
        scene.world().createItemEntity(new Vec3(3.5, 2.5, 2.5), Vec3.ZERO, item("piranport:seacat_launcher"));
        scene.overlay().showText(110).text("Install CIWS in a core enhancement slot. An anti-air missile launcher provides another layer; check its ammunition before sailing.").pointAt(new Vec3(2.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(120);
        spawnEngagement(scene, "piranport:deep_ocean_light_carrier", new Vec3(.7, 1.0, 2.5), new Vec3(4.4, 1.0, 2.5));
        scene.overlay().showText(110).text("Auto mode controls CIWS, anti-air missiles and automatic fighter launch. Toggle it with H by default and check its HUD indicator.").pointAt(new Vec3(4.4, 2.5, 2.5)).attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(110).text("Automatic defenses need a suitable target and usable equipment. CIWS pauses briefly after large guns fire or aircraft launch or land.").pointAt(new Vec3(2.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(120);
        scene.effects().indicateSuccess(new BlockPos(3, 1, 2));
        scene.overlay().showText(90).text("Automatic defense responds when a valid target enters range. The Deep Ocean light carrier is the threat and can launch its own aircraft.").pointAt(new Vec3(3.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(100);
        scene.markAsFinished();
    }

    private static void ammo_wheel_open_wheel(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("ammo_wheel_open_wheel", "Hold Tab to Open the Wheel");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        var wheel = new AmmoWheelOverlay();
        wheel.show(scene, AmmoWheelOverlay.Step.OPEN);
        scene.overlay().showText(80).text("While transformed, hold a cannon and press and hold Tab to summon the ammo wheel — it lists every shell in your inventory that fits this gun's caliber.").pointAt(new Vec3(2.5, 2.2, 2.5)).attachKeyFrame();
        scene.idle(90);
        wheel.show(scene, AmmoWheelOverlay.Step.BROWSE);
        scene.overlay().showText(90).text("Four damage shell types only: HE for splash, AP for armor, VT for proximity-fuzed air targets, Type-3 for AA barrage.").pointAt(new Vec3(2.5, 3.6, 2.5)).attachKeyFrame();
        scene.idle(100);
        wheel.show(scene, AmmoWheelOverlay.Step.CONFIRM);
        scene.overlay().showText(80).text("Point to a shell and release Tab to confirm. Reloading guns of the same type restart; shells already loaded are not replaced.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.addInstruction(s -> wheel.setVisible(false));
        scene.markAsFinished();
    }

    private static void shell_effects(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("shell_effects", "VT and Type 3: Sky Effects");
        scene.configureBasePlate(0, 0, 5);
        var effects = new ShellEffectsOverlay();
        scene.idle(6);
        effects.show(scene, ShellEffectsOverlay.Shot.VT);
        scene.idle(52);
        effects.show(scene, ShellEffectsOverlay.Shot.TYPE_3);
        scene.idle(52);
        effects.show(scene, ShellEffectsOverlay.Shot.BOTH);
        scene.idle(80);
        scene.markAsFinished();
    }

    private static void ammo_wheel_wheel_limits(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("ammo_wheel_wheel_limits", "Limitations");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().createItemEntity(new Vec3(2, 1, 2), Vec3.ZERO, item("piranport:single_small_gun"));
        scene.overlay().showText(80).text("The wheel only works while transformed, cannon in main hand, and not in recon view. Empty hand or a torpedo launcher gets no response from Tab.").pointAt(new Vec3(2.5, 2.2, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(80).text("Small guns take small shells, medium take medium, large take large. The wheel never offers a caliber your gun can't chamber.").pointAt(new Vec3(2.5, 2.8, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        scene.overlay().showText(80).text("Tab is the default binding — rebind it under Options → Controls if it collides with another key.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void ammo_workbench_ammo_categories(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("ammo_workbench_ammo_categories", "Ammo Synthesis: Five Categories");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().setBlocks(util.select().fromTo(2, 1, 2, 2, 1, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:ammo_workbench")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 1, 2, 2, 1, 2), Direction.DOWN);
        scene.overlay().showText(80).text("Right-click the Ammo Workbench to open the synthesis interface. All ammo is produced here.").pointAt(new Vec3(2.5, 2.2, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(80).text("Select an ammo category at the top. Use the five ingredient slots for up to five materials. Special ammunition requires its blueprint in the dedicated slot on the right. The blueprint is reusable.").pointAt(new Vec3(2.5, 3.2, 2.5)).attachKeyFrame();
        PonderActions.recipe(scene, PonderActions.Layout.CRAFT, item("piranport:small_he_shell").copyWithCount(8), ItemStack.EMPTY,
                item("minecraft:copper_ingot").copyWithCount(2), item("minecraft:gunpowder"));
        scene.idle(90);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        scene.overlay().showText(80).text("Once finished the ammo lands in the output slot. You can craft many at once; time scales with quantity.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void ammo_workbench_ammo_automation(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("ammo_workbench_ammo_automation", "Automation: Manual Input, Extractable Output");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().setBlocks(util.select().fromTo(2, 1, 2, 2, 1, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:ammo_workbench")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 1, 2, 2, 1, 2), Direction.DOWN);
        scene.world().setBlocks(util.select().fromTo(2, 2, 2, 2, 2, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("minecraft:hopper")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 2, 2, 2, 2, 2), Direction.DOWN);
        scene.overlay().showText(80).text("Place materials into the ingredient slots, select a recipe, then start crafting.").pointAt(new Vec3(2.5, 2.4, 2.5)).attachKeyFrame();
        PonderActions.recipe(scene, PonderActions.Layout.CRAFT, item("piranport:small_he_shell").copyWithCount(8), ItemStack.EMPTY,
                item("minecraft:copper_ingot").copyWithCount(2), item("minecraft:gunpowder"));
        scene.idle(90);
        scene.world().setBlocks(util.select().fromTo(2, 0, 2, 2, 0, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("minecraft:hopper")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 0, 2, 2, 0, 2), Direction.DOWN);
        scene.effects().indicateSuccess(new BlockPos(2, 0, 2));
        scene.overlay().showText(80).text("The output slot feeds a hopper below — pair it with chests or minecarts for an automated ammo supply.").pointAt(new Vec3(2.5, 0.8, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void aviation_servicing_sortie_supplies(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("aviation_servicing_sortie_supplies", "Stock Up Before Sortie");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().createItemEntity(new Vec3(2.5, 2.5, 2.5), Vec3.ZERO, item("piranport:f4f_wildcat"));
        scene.overlay().showText(80).text("An aircraft must be serviced before launch: full aviation fuel plus its ordnance mounted. The tooltip flags fuel/payload shortages in red.").pointAt(new Vec3(2.5, 2.6, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.world().createItemEntity(new Vec3(1.5, 3.5, 2.5), Vec3.ZERO, item("piranport:fuel"));
        scene.world().createItemEntity(new Vec3(3.5, 3.5, 2.5), Vec3.ZERO, item("piranport:aerial_bomb"));
        scene.overlay().showText(90).text("Keep aviation fuel and ordnance in your inventory — bombers take aerial bombs, torpedo planes take aerial torpedoes, fighters need no payload.").pointAt(new Vec3(2.5, 3.6, 2.5)).attachKeyFrame();
        scene.idle(100);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        scene.overlay().showText(80).text("In this version, transform, hold the aircraft and press the reload key (R by default) to start servicing. Insufficient supplies prevent it from starting.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void aviation_servicing_reload_bar(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("aviation_servicing_reload_bar", "How the Servicing Bar Resolves");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().createItemEntity(new Vec3(2, 1, 2), Vec3.ZERO, item("piranport:f4f_wildcat"));
        scene.overlay().showText(80).text("Required fuel and ordnance are consumed when servicing completes. Full fuel and the required payload are needed to launch.").pointAt(new Vec3(2.5, 2.2, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(80).text("Switching items or taking damage does not cancel servicing; it cannot complete if supplies are missing at settlement.").pointAt(new Vec3(2.5, 2.8, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        scene.overlay().showText(80).text("Once ready, hold the aircraft and right-click to launch. It returns when fuel runs out and needs refueling after recovery.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void cannon_cycle_aim_fire_reload(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("cannon_cycle_aim_fire_reload", "Select, Aim and Fire");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().createItemEntity(new Vec3(1.5, 2.5, 2.5), Vec3.ZERO, item("piranport:single_small_gun"));
        scene.world().createItemEntity(new Vec3(2.5, 2.5, 2.5), Vec3.ZERO, item("piranport:small_he_shell"));
        spawnEngagement(scene, "piranport:deep_ocean_destroyer", new Vec3(.8, 2.0, 2.5), new Vec3(4.5, 2.0, 2.5));
        scene.overlay().showText(100).text("While transformed, carry a cannon and compatible shells. Select the shell type in the ammo wheel; this example uses HE.").pointAt(new Vec3(2.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(100).text("Point at the target and use fire-control select (middle mouse by default). The prediction helps aim but does not guarantee a hit.").pointAt(new Vec3(4.5, 3.0, 2.5)).attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(new Vec3(1.5, 2.0, 2.5), Pointing.DOWN, 80).leftClick().withItem(item("piranport:single_small_gun"));
        scene.overlay().showText(100).text("Hold right-click for the scope and left-click to fire. Observe the impact and correct your aim.").pointAt(new Vec3(1.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        scene.effects().indicateSuccess(new BlockPos(4, 1, 2));
        scene.overlay().showText(110).text("Guns reload automatically when you have enough matching shells. Wait for the reload bar to finish before firing again.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(120);
        scene.markAsFinished();
    }

    private static void damage_control_fire_extinguisher(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("damage_control_fire_extinguisher", "Fire Extinguisher");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        spawnEngagement(scene, "piranport:deep_ocean_destroyer", new Vec3(.8, 2.0, 2.5), new Vec3(4.3, 2.0, 2.5));
        scene.world().createItemEntity(new Vec3(2.5, 2.5, 2.5), Vec3.ZERO, item("piranport:fire_extinguisher"));
        scene.overlay().showControls(new Vec3(1.5, 2.5, 2.5), Pointing.UP, 80)
                .rightClick().withItem(item("piranport:fire_extinguisher"));
        PonderActions.show(scene, 120, (g, tick) -> {
            for (int i = 0; i < 9; i++) {
                float phase = tick * .16f + i * 2.4f;
                int x = 22 + Math.round(10 * (float) Math.sin(phase));
                int y = 46 - (tick * 2 + i * 7) % 33;
                if (tick < 67) g.fill(x, y, x + 2, y + 3, i % 2 == 0 ? 0xffff9b38 : 0xffffd35a);
                if (tick >= 52) {
                    int mistY = 31 + i % 4 * 5;
                    g.fill(12 + (i * 11 + tick) % 40, mistY, 18 + (i * 11 + tick) % 40,
                            mistY + 2, 0x9de5f6ff);
                }
            }
            g.drawString(net.minecraft.client.Minecraft.getInstance().font,
                    tick < 52 ? "FIRE" : "CLEARED", 65, 26,
                    tick < 52 ? 0xffffb358 : 0xff8ff0c4, true);
        });
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        scene.overlay().showText(120).text("Right-click with the fire extinguisher to clear fire and harmful effects. Mining fatigue, weakness and slowness are retained.").pointAt(new Vec3(2.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(130);
        scene.markAsFinished();
    }

    private static void damage_control_quick_repair(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("damage_control_quick_repair", "Quick Repair");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        spawnEngagement(scene, "piranport:deep_ocean_destroyer", new Vec3(.8, 2.0, 2.5), new Vec3(4.3, 2.0, 2.5));
        scene.world().createItemEntity(new Vec3(2.5, 2.5, 2.5), Vec3.ZERO, item("piranport:quick_repair"));
        scene.overlay().showControls(new Vec3(1.5, 2.5, 2.5), Pointing.UP, 80)
                .rightClick().withItem(item("piranport:quick_repair"));
        PonderActions.show(scene, 120, (g, tick) -> {
            g.drawString(net.minecraft.client.Minecraft.getInstance().font, "HULL", 14, 15, 0xffe8f3fa, true);
            int health = 3 + Math.min(7, Math.max(0, (tick - 18) / 11));
            for (int i = 0; i < 10; i++) {
                int x = 15 + i * 10;
                int color = i < health ? 0xffef5770 : 0xff4b3440;
                g.fill(x, 32, x + 7, 39, color);
                g.fill(x + 1, 30, x + 6, 41, color);
            }
            g.fill(14, 47, 116, 50, 0xff263542);
            g.fill(14, 47, 14 + health * 10, 50, health >= 10 ? 0xff7be3aa : 0xffe3b758);
        });
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        scene.overlay().showText(120).text("Use quick repair to restore health when needed, then check your condition before re-engaging.").pointAt(new Vec3(2.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(130);
        scene.markAsFinished();
    }

    private static void damage_control_flare_launcher(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("damage_control_flare_launcher", "Flare Launcher");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        spawnEngagement(scene, "piranport:deep_ocean_destroyer", new Vec3(.8, 2.0, 2.5), new Vec3(4.3, 2.0, 2.5));
        scene.world().createItemEntity(new Vec3(2.5, 2.5, 2.5), Vec3.ZERO, item("piranport:flare_launcher"));
        scene.overlay().showControls(new Vec3(1.5, 2.5, 2.5), Pointing.UP, 80)
                .rightClick().withItem(item("piranport:flare_launcher"));
        PonderActions.show(scene, 120, (g, tick) -> {
            float rise = Math.min(1, tick / 30f);
            int x = 67 + Math.round(15 * rise);
            int y = 48 - Math.round(30 * rise);
            int radius = tick < 28 ? 2 : 5 + (int) (7 * (0.5 + 0.5 * Math.sin(tick * .13)));
            for (int dy = -radius; dy <= radius; dy++) {
                int half = (int) Math.sqrt(Math.max(0, radius * radius - dy * dy));
                g.fill(x - half, y + dy, x + half + 1, y + dy + 1, 0x20ffe875);
            }
            g.fill(x - 2, y - 3, x + 3, y + 4, 0xffffe881);
            g.fill(x - 1, y - 5, x + 2, y - 3, 0xfffffff0);
            g.drawString(net.minecraft.client.Minecraft.getInstance().font, "LIGHT", 14, 17, 0xffffe881, true);
        });
        scene.overlay().showText(120).text("Right-click with a flare launcher to illuminate a dark area. Flares are not cannon ammunition.").pointAt(new Vec3(2.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(130);
        scene.markAsFinished();
    }

    private static void damage_control_smoke_candle(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("damage_control_smoke_candle", "Smoke Candle");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        spawnEngagement(scene, "piranport:deep_ocean_destroyer", new Vec3(.8, 2.0, 2.5), new Vec3(4.3, 2.0, 2.5));
        scene.world().createItemEntity(new Vec3(2.5, 2.5, 2.5), Vec3.ZERO, item("piranport:smoke_candle"));
        scene.overlay().showText(120).text("When threatened, hold the smoke candle and right-click to create cover for withdrawal or repositioning.").pointAt(new Vec3(2.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(130);
        scene.markAsFinished();
    }

    private static void detection_equipment_detection(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("detection_equipment_detection", "Choosing Detection Equipment");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().createItemEntity(new Vec3(2.5, 2.5, 2.5), Vec3.ZERO, item("piranport:small_ship_core"));
        scene.world().createItemEntity(new Vec3(1.5, 2.5, 2.5), Vec3.ZERO, item("piranport:standard_surface_radar"));
        scene.overlay().showText(110).text("Install radar or sonar in a core enhancement slot. It detects passively while transformed, using a slot and adding weight.").pointAt(new Vec3(2.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(120);
        spawnEngagement(scene, "piranport:deep_ocean_destroyer", new Vec3(.8, 2.0, 2.5), new Vec3(4.3, 2.0, 2.5));
        scene.world().createItemEntity(new Vec3(1.5, 3.0, 1.5), Vec3.ZERO, item("piranport:standard_aa_radar"));
        scene.overlay().showText(110).text("Surface radar detects surface targets; air radar detects airborne targets. Detection range varies by model.").pointAt(new Vec3(3.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(120);
        scene.world().createItemEntity(new Vec3(2.5, 3.0, 1.5), Vec3.ZERO, item("piranport:standard_sonar"));
        spawn(scene, "piranport:deep_ocean_submarine", new Vec3(4.1, 2.0, 1.5), 270.0f);
        scene.effects().indicateSuccess(new BlockPos(3, 1, 2));
        scene.overlay().showText(110).text("Core sonar also marks nearby non-player creatures, including friendly and land creatures. Identify a contact before attacking.").pointAt(new Vec3(2.5, 2.5, 1.5)).attachKeyFrame();
        scene.idle(120);
        scene.markAsFinished();
    }

    private static void detection_equipment_fire_control(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("detection_equipment_fire_control", "Target Lock and Shell Tracking");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        spawnEngagement(scene, "piranport:deep_ocean_destroyer", new Vec3(.8, 2.0, 2.5), new Vec3(4.3, 2.0, 2.5));
        scene.world().createItemEntity(new Vec3(1.5, 2.5, 2.5), Vec3.ZERO, item("piranport:single_small_gun"));
        scene.overlay().showText(110).text("A detection highlight is not a fire-control lock. Aim at the target and use fire-control select (middle mouse by default) to lock it.").pointAt(new Vec3(3.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(120);
        scene.world().createItemEntity(new Vec3(2.5, 2.5, 1.5), Vec3.ZERO, item("piranport:standard_fire_control_radar"));
        scene.overlay().showText(110).text("Fire-control radar does not provide passive highlights. With a target locked, it gives fired shells limited tracking near the target.").pointAt(new Vec3(2.5, 2.5, 1.5)).attachKeyFrame();
        scene.idle(120);
        scene.effects().indicateSuccess(new BlockPos(3, 1, 2));
        scene.overlay().showText(100).text("Detect, lock, aim and fire. Fire-control radar does not guarantee a hit; the Deep Ocean destroyer is the demonstration target.").pointAt(new Vec3(3.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
    }

    private static void lectern(SceneBuilder scene, int x, LecternPattern pattern) {
        scene.world().modifyBlock(new BlockPos(x, 1, 2), state -> state
                .setValue(DungeonLecternBlock.HAS_KEY, pattern != LecternPattern.WHITE)
                .setValue(DungeonLecternBlock.PATTERN, pattern), false);
    }

    private static void dungeon_lectern_entry_abandoned_portal(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("dungeon_lectern_entry_abandoned_portal", "Lectern and Dungeon Key");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().showSection(util.select().fromTo(2, 1, 2, 2, 1, 2), Direction.DOWN);
        scene.overlay().showText(80).text("The Dungeon Lectern itself is the entrance. You can craft and place one; prepare a dungeon key.").pointAt(new Vec3(2.5, 2.2, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.overlay().showControls(new Vec3(2.5, 1.8, 2.5), Pointing.DOWN, 80).rightClick().withItem(item("piranport:dungeon_key_1_1"));
        lectern(scene, 2, LecternPattern.RED);
        scene.overlay().showText(80).text("Right-click the empty lectern with a dungeon key to insert it. The instance begins building; wait until the lectern turns green.").pointAt(new Vec3(2.5, 2.4, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        lectern(scene, 2, LecternPattern.GREEN);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        scene.overlay().showText(80).text("Use the green lectern to continue. Copy the key for a fresh instance.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void dungeon_lectern_entry_lectern_details(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("dungeon_lectern_entry_lectern_details", "Lectern Details: Glow and Key Withdrawal");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().showSection(util.select().fromTo(2, 1, 2, 2, 1, 2), Direction.DOWN);
        scene.overlay().showText(80).text("White means empty, red means building or invalid, and green means ready.").pointAt(new Vec3(2.5, 2.2, 2.5)).attachKeyFrame();
        scene.idle(30);
        lectern(scene, 2, LecternPattern.RED);
        scene.idle(30);
        lectern(scene, 2, LecternPattern.GREEN);
        scene.idle(30);
        scene.overlay().showControls(new Vec3(2.5, 1.8, 2.5), Pointing.DOWN, 80).rightClick();
        lectern(scene, 2, LecternPattern.GREEN);
        scene.overlay().showText(80).text("Right-click the lectern to open and enter the stage. Sneak and right-click to withdraw the key; the lectern takes priority while holding an item. The key stays locked while the instance is building.").pointAt(new Vec3(2.5, 1.8, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        lectern(scene, 2, LecternPattern.WHITE);
        scene.world().createItemEntity(new Vec3(2.5, 2.5, 2.5), Vec3.ZERO, item("piranport:dungeon_key_1_1"));
        scene.overlay().showText(80).text("Keys can be crafted or copied; a bound key retains its instance progress. See JEI for the recipes.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void dungeon_nodes_progression(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("dungeon_nodes_progression", "Entry, Branches and Checkpoints");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().showSection(util.select().fromTo(1, 1, 2, 1, 1, 2), Direction.DOWN);
        scene.world().createItemEntity(new Vec3(1.5, 2.5, 2.5), Vec3.ZERO, item("piranport:dungeon_key_1_1"));
        lectern(scene, 1, LecternPattern.GREEN);
        scene.overlay().showText(100).text("Use the green lectern to continue. Copy the key for a fresh instance.").pointAt(new Vec3(1.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        spawnEngagement(scene, "piranport:deep_ocean_destroyer", new Vec3(.8, 2.0, 2.5), new Vec3(4.3, 2.0, 2.5));
        scene.overlay().showText(100).text("Complete the current node's objective, then follow its exit to the next node. The Deep Ocean destroyer represents an enemy.").pointAt(new Vec3(3.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        scene.world().setBlocks(util.select().fromTo(3, 1, 3, 3, 1, 3), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("minecraft:beacon")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(3, 1, 3, 3, 1, 3), Direction.DOWN);
        scene.overlay().showText(110).text("At a branch, enter an available lit gate to choose a route. An unlocked checkpoint can be used to return later; the beacon represents it.").pointAt(new Vec3(3.5, 2.0, 3.5)).attachKeyFrame();
        scene.idle(120);
        scene.effects().indicateSuccess(new BlockPos(3, 1, 3));
        scene.overlay().showText(100).text("First to use the raft takes the loot. Quantities scale with party size, rounded down, regardless of stage difficulty. Join the final battle for first clear.").pointAt(new Vec3(3.5, 1.5, 3.5)).attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
    }

    private static void fire_control_scope_basic(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("fire_control_scope_basic", "Scope & Landing Indicator");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        spawnEngagement(scene, "piranport:deep_ocean_destroyer", new Vec3(.8, 2.0, 2.5), new Vec3(4.3, 2.0, 2.5));
        scene.world().createItemEntity(new Vec3(2, 1, 2), Vec3.ZERO, item("piranport:single_small_gun"));
        scene.overlay().showControls(new Vec3(1.5, 2.0, 2.5), Pointing.UP, 80).rightClick().withItem(item("piranport:single_small_gun"));
        scene.overlay().showText(80).text("Hold right-click with a cannon in hand to enter scope mode. The crosshair shows distance and elevation info.").pointAt(new Vec3(2.5, 2.2, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.overlay().showControls(new Vec3(1.5, 2.0, 2.5), Pointing.UP, 80).leftClick().withItem(item("piranport:single_small_gun"));
        scene.overlay().showText(80).text("While holding right-click to aim, left-click to fire; release right-click to leave the scope. The landing circle shrinks as the shell flies.").pointAt(new Vec3(2.5, 3.0, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.world().createItemEntity(new Vec3(2.5, 3.5, 2.5), Vec3.ZERO, item("piranport:small_he_shell"));
        scene.overlay().showText(80).text("Landing indicators work for both player cannons and deep-sea ship guns. Press G to toggle the circle on or off.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void fire_control_scope_toggle(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("fire_control_scope_toggle", "Keybinds & Configuration");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        spawnEngagement(scene, "piranport:deep_ocean_destroyer", new Vec3(.8, 2.0, 2.5), new Vec3(4.3, 2.0, 2.5));
        scene.world().createItemEntity(new Vec3(2, 1, 2), Vec3.ZERO, item("piranport:single_small_gun"));
        scene.overlay().showText(80).text("Press G to toggle the landing circle on or off. It is enabled by default; you can adjust the color and initial radius in settings.").pointAt(new Vec3(2.5, 2.2, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(80).text("H toggles auto-mode (auto-launch fighters and auto-fire missiles). Mouse middle-click (sneak=single/clear) manages fire-control target locks.").pointAt(new Vec3(2.5, 3.0, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void first_voyage_weight(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("first_voyage_weight", "Weapons and Weight");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().createItemEntity(new Vec3(1.5, 2.5, 2.5), Vec3.ZERO, item("piranport:single_small_gun"));
        scene.world().createItemEntity(new Vec3(3.5, 2.5, 2.5), Vec3.ZERO, item("piranport:f4f_wildcat"));
        scene.overlay().showText(100).text("Keep weapons and aircraft in the hotbar. Hotbar weapons and your airborne aircraft count toward weight; overload incurs penalties.").pointAt(new Vec3(2.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        scene.overlay().showText(90).text("Check fuel and weight before sailing with your weapons. Launching aircraft does not reduce total weight.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(100);
        scene.markAsFinished();
    }

    private static void processing_stone_mill(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("processing_stone_mill", "Stone Mill: Input, Processing and Output");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().setBlocks(util.select().fromTo(2, 1, 2, 2, 1, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:stone_mill")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 1, 2, 2, 1, 2), Direction.DOWN);
        PonderActions.recipe(scene, PonderActions.Layout.MILL, "flour", 1, "minecraft:wheat");
        scene.overlay().showText(80).text("Right-click the Stone Mill to open its inventory and insert recipe ingredients. Wheat can be ground into flour.").pointAt(new Vec3(2.5, 2.2, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.world().setBlocks(util.select().fromTo(2, 2, 2, 2, 2, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("minecraft:hopper")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 2, 2, 2, 2, 2), Direction.DOWN);
        scene.overlay().showText(80).text("Use hoppers above or beside the mill for automatic input. The mill does not collect loose items dropped onto it.").pointAt(new Vec3(2.5, 1.4, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.world().setBlocks(util.select().fromTo(2, 0, 2, 2, 0, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("minecraft:hopper")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 0, 2, 2, 0, 2), Direction.DOWN);
        scene.effects().indicateSuccess(new BlockPos(2, 0, 2));
        scene.overlay().showText(80).text("Automation tip: feed from the top or sides and collect products from the bottom with hoppers or other logistics devices.").pointAt(new Vec3(2.5, 0.8, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void processing_cooking_pot(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("processing_cooking_pot", "Cooking Pot: Heat and Cooking");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().setBlocks(util.select().fromTo(2, 1, 2, 2, 1, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("minecraft:campfire")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 1, 2, 2, 1, 2), Direction.DOWN);
        scene.world().setBlocks(util.select().fromTo(2, 2, 2, 2, 2, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:cooking_pot")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 2, 2, 2, 2, 2), Direction.DOWN);
        scene.overlay().showText(80).text("The Cooking Pot needs a valid heat source underneath, such as a stove or a lit campfire.").pointAt(new Vec3(2.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.world().createItemEntity(new Vec3(2.5, 3.5, 2.5), Vec3.ZERO, item("piranport:tofu"));
        PonderActions.recipe(scene, PonderActions.Layout.POT, "salted_egg_tofu", 1, "tofu", "salt");
        scene.overlay().showText(80).text("Add tofu and salt for one serving of salted egg tofu. Drop them in from above or use top or side hoppers.").pointAt(new Vec3(2.5, 3.2, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.world().setBlocks(util.select().fromTo(3, 2, 2, 3, 2, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("minecraft:barrel")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(3, 2, 2, 3, 2, 2), Direction.DOWN);
        scene.effects().indicateSuccess(new BlockPos(2, 2, 2));
        scene.world().createItemEntity(new Vec3(3.5, 3.5, 2.5), Vec3.ZERO, item("piranport:salted_egg_tofu"));
        scene.overlay().showText(80).text("When cooking is complete, products can be ejected into containers beside the pot.").pointAt(new Vec3(3.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void processing_cutting_board(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("processing_cutting_board", "Cutting Board: Placing Ingredients and Empty-Hand Cutting");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().setBlocks(util.select().fromTo(2, 1, 2, 2, 1, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:cutting_board")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 1, 2, 2, 1, 2), Direction.DOWN);
        scene.overlay().showText(80).text("Hold an ingredient with a cutting recipe and right-click the board to place one item. This example uses cooked porkchop.").pointAt(new Vec3(2.5, 1.6, 2.5)).attachKeyFrame();
        scene.overlay().showControls(new Vec3(2.5, 1.8, 2.5), Pointing.DOWN, 80).rightClick().withItem(item("minecraft:cooked_porkchop"));
        scene.idle(90);
        scene.overlay().showControls(new Vec3(2.5, 1.8, 2.5), Pointing.DOWN, 80).rightClick();
        var pork = item("minecraft:cooked_porkchop");
        var bacon = item("piranport:bacon").copyWithCount(4);
        PonderActions.show(scene, 170, (g, tick) -> {
            PonderActions.slot(g, 12, 24, tick < 80 ? pork : ItemStack.EMPTY, 0);
            for (int i = 0; i < 4; i++) {
                int x = 39 + 14 * i;
                g.fill(x, 28, x + 11, 36, tick >= 20 * (i + 1) ? 0xff239065 : 0xff777777);
            }
            PonderActions.slot(g, 104, 24, tick >= 80 ? bacon : ItemStack.EMPTY, 0);
        });
        scene.overlay().showText(80).text("Switch to an empty hand and right-click to cut. No knife or other tool is required. Cooked porkchop needs four cuts.").pointAt(new Vec3(2.5, 1.8, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        scene.world().createItemEntity(new Vec3(2.5, 1.75, 2.5), Vec3.ZERO, bacon);
        scene.overlay().showText(80).text("Four bacon items drop when finished. Sneak and right-click with an empty hand to retrieve unfinished ingredients. Check JEI for other recipes.").pointAt(new Vec3(2.5, 1.3, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void reload_facility_reload_layout(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("reload_facility_reload_layout", "Four Slots and Hopper Connections");
        scene.configureBasePlate(0, 0, 5);
        scene.scaleSceneView(0.8f);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(2, 1, 2, 2, 2, 2), Direction.DOWN);
        scene.idle(12);
        var panel = new ReloadLayoutOverlay();
        panel.show(scene, ReloadLayoutOverlay.Step.OVERVIEW);
        scene.overlay().showText(80).text("From left to right: one launcher slot, two ammo slots and one output slot.").pointAt(new Vec3(2.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.world().showSection(util.select().fromTo(2, 3, 2, 2, 3, 2), Direction.DOWN);
        panel.show(scene, ReloadLayoutOverlay.Step.TOP);
        scene.overlay().showText(80).text("The top hopper feeds the left slot. It accepts torpedo launchers and reload-capable anti-ship missile launchers.").pointAt(new Vec3(2.5, 3.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.world().showSection(util.select().fromTo(3, 2, 2, 3, 2, 2), Direction.WEST);
        scene.world().showSection(util.select().fromTo(1, 2, 2, 1, 2, 2), Direction.EAST);
        panel.show(scene, ReloadLayoutOverlay.Step.SIDES);
        scene.overlay().showText(80).text("Side hoppers feed the two middle slots. Matching ammo in both slots counts toward the same reload.").pointAt(new Vec3(3.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        panel.show(scene, ReloadLayoutOverlay.Step.BOTTOM);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        scene.overlay().showText(80).text("The bottom hopper collects the loaded launcher from the right slot. The default reload time is 6 seconds, adjustable in the debug terminal.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.addInstruction(s -> panel.setVisible(false));
        scene.markAsFinished();
    }

    private static void reload_facility_reload_rules(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("reload_facility_reload_rules", "Reload Rules and Comparator Output");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().setBlocks(util.select().fromTo(2, 1, 2, 2, 1, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:reload_facility")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 1, 2, 2, 1, 2), Direction.DOWN);
        scene.overlay().showText(80).text("A launcher must be empty or fully loaded — partially loaded launchers are rejected.").pointAt(new Vec3(2.5, 2.2, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.world().createItemEntity(new Vec3(3.5, 2.5, 2.5), Vec3.ZERO, item("piranport:torpedo_610mm"));
        scene.world().createItemEntity(new Vec3(3.5, 2.5, 1.5), Vec3.ZERO, item("piranport:torpedo_533mm"));
        scene.overlay().showText(80).text("Torpedoes must match the launcher's caliber — a 610mm launcher will not take 533mm fish.").pointAt(new Vec3(3.5, 2.6, 2.0)).attachKeyFrame();
        scene.idle(90);
        scene.world().setBlocks(util.select().fromTo(2, 1, 3, 2, 1, 3), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("minecraft:comparator")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 1, 3, 2, 1, 3), Direction.DOWN);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 3));
        scene.overlay().showText(80).text("Outputs a redstone comparator signal — 15 when the output slot has a launcher, 0 when empty. Use this to chain restocks.").pointAt(new Vec3(2.5, 1.8, 3.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void shipgirl_orders_recruit_and_order(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("shipgirl_orders_recruit_and_order", "Recruitment and Orders");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().createItemEntity(new Vec3(1.5, 2.5, 2.5), Vec3.ZERO, item("piranport:ship_girl_contract"));
        scene.overlay().showControls(new Vec3(2.5, 1.5, 2.5), Pointing.DOWN, 80).rightClick().withItem(item("piranport:ship_girl_contract"));
        scene.overlay().showText(100).text("Hold a ship-girl contract and right-click a block with enough free space to summon a ship girl.").pointAt(new Vec3(1.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        spawn(scene, "piranport:ship_girl", new Vec3(3.5, 2.0, 2.5), 90.0f);
        scene.overlay().showText(100).text("Interact with the ship girl to see status, dialogue and trades. Sneak-interact to toggle her combat AI.").pointAt(new Vec3(3.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        scene.world().createItemEntity(new Vec3(2.5, 2.5, 2.5), Vec3.ZERO, item("piranport:richelieu_command_sword"));
        scene.overlay().showText(110).text("Without sneaking, right-click her with Richelieu's command sword to cycle follow, hold position and patrol. Check chat for the current order.").pointAt(new Vec3(2.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(120);
        scene.effects().indicateSuccess(new BlockPos(3, 1, 2));
        scene.overlay().showText(100).text("On a follow order the ship girl moves toward the player who issued it; on hold she stays near her current position.").pointAt(new Vec3(3.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
    }

    private static void skin_core_apply_skin(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("skin_core_apply_skin", "Sneak-Click to Apply");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        spawnShipGirl(scene, new Vec3(3.5, 2.0, 2.5), 4);
        scene.world().createItemEntity(new Vec3(2, 1, 2), Vec3.ZERO, item("piranport:skin_core_4"));
        scene.overlay().showText(80).text("A Skin Core carries one transformation skin — Taihou, Unicorn and the others each have their own core, named right in the tooltip.").pointAt(new Vec3(2.5, 2.2, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.overlay().showControls(new Vec3(2.5, 2.0, 2.5), Pointing.UP, 80).rightClick().withItem(item("piranport:skin_core_4"));
        scene.overlay().showText(80).text("Hold a skin core and sneak-right-click to apply its appearance and consume the core. Plain right-click does not apply it.").pointAt(new Vec3(2.5, 2.6, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        scene.overlay().showText(80).text("With both hands empty, sneak-right-click to revert and recover the core. An active entity core is reverted first. Switching to a different skin also returns the old core.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void skin_core_skin_notes(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("skin_core_skin_notes", "Things to Know");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        spawnShipGirl(scene, new Vec3(.8, 2.0, 2.5), 4);
        spawnShipGirl(scene, new Vec3(4.2, 2.0, 2.5), 18);
        scene.world().createItemEntity(new Vec3(1.5, 3.0, 2.5), Vec3.ZERO, item("piranport:skin_core_4"));
        scene.world().createItemEntity(new Vec3(3.5, 3.0, 2.5), Vec3.ZERO, item("piranport:skin_core_18"));
        scene.overlay().showText(80).text("Skins are cosmetic only — speed, armor and slots all come from the ship core, never the skin.").pointAt(new Vec3(2.5, 3.2, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(80).text("The skin renders on the player model. Rigging hull and weapon layers render separately and do not change the player's hitbox.").pointAt(new Vec3(2.5, 2.4, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        scene.overlay().showText(80).text("Only one skin can be active at a time. The active skin is bound to your player data — it survives death and relogs.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void smoke_candle_smoke_place(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("smoke_candle_smoke_place", "Right-Click Use: 3x3x2 Smoke Zone");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.overlay().showControls(new Vec3(2.5, 2.5, 2.5), Pointing.UP, 80).rightClick().withItem(item("piranport:smoke_candle"));
        scene.overlay().showText(80).text("Right-click while holding a Smoke Candle to spawn a 3x3x2 smoke zone at head height. Costs 1 durability and a 1s cooldown.").pointAt(new Vec3(2.5, 3.0, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.world().setBlocks(util.select().fromTo(2, 2, 2, 2, 2, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:smoke_screen")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 2, 2, 2, 2, 2), Direction.DOWN);
        scene.world().setBlocks(util.select().fromTo(1, 2, 2, 1, 2, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:smoke_screen")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(1, 2, 2, 1, 2, 2), Direction.DOWN);
        scene.world().setBlocks(util.select().fromTo(3, 2, 2, 3, 2, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:smoke_screen")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(3, 2, 2, 3, 2, 2), Direction.DOWN);
        scene.world().setBlocks(util.select().fromTo(2, 2, 1, 2, 2, 1), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:smoke_screen")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 2, 1, 2, 2, 1), Direction.DOWN);
        scene.world().setBlocks(util.select().fromTo(2, 2, 3, 2, 2, 3), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:smoke_screen")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 2, 3, 2, 2, 3), Direction.DOWN);
        scene.world().setBlocks(util.select().fromTo(1, 2, 1, 1, 2, 1), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:smoke_screen")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(1, 2, 1, 1, 2, 1), Direction.DOWN);
        scene.world().setBlocks(util.select().fromTo(1, 2, 3, 1, 2, 3), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:smoke_screen")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(1, 2, 3, 1, 2, 3), Direction.DOWN);
        scene.world().setBlocks(util.select().fromTo(3, 2, 1, 3, 2, 1), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:smoke_screen")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(3, 2, 1, 3, 2, 1), Direction.DOWN);
        scene.world().setBlocks(util.select().fromTo(3, 2, 3, 3, 2, 3), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:smoke_screen")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(3, 2, 3, 3, 2, 3), Direction.DOWN);
        scene.world().setBlocks(util.select().fromTo(2, 3, 2, 2, 3, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:smoke_screen")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 3, 2, 2, 3, 2), Direction.DOWN);
        scene.effects().indicateSuccess(new BlockPos(2, 2, 2));
        scene.overlay().showText(80).text("Smoke only replaces air, short grass, ferns or existing smoke — it never breaks blocks or ignites fire.").pointAt(new Vec3(2.5, 3.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void smoke_candle_smoke_effect(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("smoke_candle_smoke_effect", "Invisibility, Fade and Auto-Removal");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        spawnEngagement(scene, "piranport:deep_ocean_destroyer", new Vec3(.8, 2.0, 2.5), new Vec3(4.3, 2.0, 2.5));
        scene.world().setBlocks(util.select().fromTo(1, 2, 1, 3, 3, 3), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:smoke_screen")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(1, 2, 1, 3, 3, 3), Direction.DOWN);
        scene.overlay().showText(80).text("Entities inside the smoke gain 2 seconds of Invisibility — players inside and outside cannot see each other. Great for emergency escapes.").pointAt(new Vec3(2.5, 2.8, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(80).text("Smoke auto-fades based on viewer distance — distant smoke is partially transparent so it never fully blanks your view.").pointAt(new Vec3(2.5, 2.3, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(80).text("Each cloud fades on its own after 120 seconds. It cannot be broken by hand (creative mode exempt).").pointAt(new Vec3(2.5, 1.8, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void supply_chain_production_and_loading(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("supply_chain_production_and_loading", "Production and Loading");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().setBlocks(util.select().fromTo(1, 1, 2, 1, 1, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:ammo_workbench")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(1, 1, 2, 1, 1, 2), Direction.DOWN);
        scene.world().createItemEntity(new Vec3(1.5, 2.5, 2.5), Vec3.ZERO, item("minecraft:iron_ingot"));
        scene.overlay().showText(100).text("Gather and process the required materials. Select a recipe manually at the ammo workbench to make compatible ammunition.").pointAt(new Vec3(1.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        scene.world().setBlocks(util.select().fromTo(2, 1, 2, 2, 1, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:weapon_workbench")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 1, 2, 2, 1, 2), Direction.DOWN);
        scene.world().createItemEntity(new Vec3(2.5, 2.5, 2.5), Vec3.ZERO, item("piranport:quad_torpedo_launcher"));
        scene.overlay().showText(100).text("Make the weapon at the weapon workbench. Consult JEI for materials, blueprints and individual recipes.").pointAt(new Vec3(2.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        scene.world().setBlocks(util.select().fromTo(3, 1, 2, 3, 1, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:reload_facility")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(3, 1, 2, 3, 1, 2), Direction.DOWN);
        scene.world().createItemEntity(new Vec3(3.5, 2.5, 2.5), Vec3.ZERO, item("piranport:torpedo_533mm"));
        scene.overlay().showText(110).text("Put a torpedo launcher and enough matching-caliber torpedoes into the reload facility. Wait for a full load and retrieve it; not every weapon uses this facility.").pointAt(new Vec3(3.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(120);
        scene.effects().indicateSuccess(new BlockPos(3, 1, 2));
        scene.overlay().showText(100).text("Take the loaded launcher on sortie. When ammunition runs out, return to the supply steps and repeat the production and loading cycle.").pointAt(new Vec3(3.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
    }

    private static void torpedo_choices_guidance_choices(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("torpedo_choices_guidance_choices", "Straight Running and Guidance");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().setBlocks(util.select().fromTo(0, 1, 0, 4, 1, 4), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("minecraft:water")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(0, 1, 0, 4, 1, 4), Direction.DOWN);
        spawnEngagement(scene, "piranport:deep_ocean_destroyer", new Vec3(.8, 2.0, 2.5), new Vec3(4.3, 2.0, 2.5));
        scene.world().createItemEntity(new Vec3(1.5, 2.5, 2.5), Vec3.ZERO, item("piranport:torpedo_533mm"));
        scene.overlay().showText(100).text("Standard torpedoes run straight. Against a moving target, lead it based on its heading and the torpedo's travel time.").pointAt(new Vec3(2.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        scene.world().createItemEntity(new Vec3(1.5, 3.0, 1.5), Vec3.ZERO, item("piranport:magnetic_torpedo_533mm"));
        scene.overlay().showText(100).text("Magnetic torpedoes can detonate near a target, but still need a well-aimed course and lead.").pointAt(new Vec3(3.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        scene.world().createItemEntity(new Vec3(2.5, 3.0, 1.5), Vec3.ZERO, item("piranport:acoustic_torpedo_533mm"));
        scene.overlay().showText(110).text("Acoustic torpedoes search for and turn toward targets, but detection and turning are limited. Sneaking targets are harder to detect.").pointAt(new Vec3(2.5, 3.0, 1.5)).attachKeyFrame();
        scene.idle(120);
        scene.world().createItemEntity(new Vec3(3.5, 3.0, 1.5), Vec3.ZERO, item("piranport:wire_guided_torpedo_533mm"));
        scene.overlay().showText(110).text("Guide a wire-guided torpedo from its own view; right-click exits guidance. Beyond the wire limit it disconnects and continues straight.").pointAt(new Vec3(3.5, 3.0, 1.5)).attachKeyFrame();
        scene.idle(120);
        scene.effects().indicateSuccess(new BlockPos(3, 1, 2));
        scene.overlay().showText(100).text("Choose a suitable type and load it into a matching-caliber launcher. The Deep Ocean destroyer is the attack target.").pointAt(new Vec3(3.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
    }

    private static void torpedo_manual_reload_manual_load(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("torpedo_manual_reload_manual_load", "Drag Torpedoes onto the Launcher");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().createItemEntity(new Vec3(2.5, 2.5, 2.5), Vec3.ZERO, item("piranport:quad_torpedo_launcher"));
        scene.overlay().showText(80).text("No Reload Facility? You can still load torpedoes — as long as your transformed ship core carries a Torpedo Reload enhancement.").pointAt(new Vec3(2.5, 2.6, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.world().createItemEntity(new Vec3(3.5, 3.5, 2.5), Vec3.ZERO, item("piranport:torpedo_533mm"));
        scene.overlay().showText(90).text("Pick up torpedoes in the inventory and right-click them onto an empty launcher: it loads every tube at once, and the caliber must match the launcher.").pointAt(new Vec3(3.5, 3.4, 2.5)).attachKeyFrame();
        scene.idle(100);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        scene.overlay().showText(80).text("A full launcher is ready to fire right away. Without the Torpedo Reload enhancement this gesture does nothing — pre-load at a Reload Facility instead.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void torpedo_manual_reload_reload_rules(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("torpedo_manual_reload_reload_rules", "Full-Swap and Partial-Load Rules");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().createItemEntity(new Vec3(2.5, 2.5, 2.5), Vec3.ZERO, item("piranport:quad_torpedo_launcher"));
        scene.overlay().showText(80).text("A half-spent launcher refuses top-ups — fire it dry or swap the whole load. There is no partial reload.").pointAt(new Vec3(2.5, 2.6, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.world().createItemEntity(new Vec3(3.5, 3.5, 2.5), Vec3.ZERO, item("piranport:torpedo_533mm_mk17"));
        scene.overlay().showText(90).text("Dragging a different torpedo type onto a full launcher swaps the whole salvo: the old fish go back to your bag, the new ones fill every tube. You still need enough for a complete load.").pointAt(new Vec3(3.5, 3.4, 2.5)).attachKeyFrame();
        scene.idle(100);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        scene.overlay().showText(80).text("Re-dragging the same type is refused (already full). Same rules as the Reload Facility — the facility just automates what you can do by hand.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void torpedo_run_torpedo_attack_profile(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("torpedo_run_torpedo_attack_profile", "Full Torpedo Run");
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.idle(20);
        scene.overlay().showText(80).text("A torpedo bomber attacks in three phases: high-altitude approach → low flat run over the water while computing the lead → drop at the release point. The torpedo runs straight after splashdown — no homing.").pointAt(new Vec3(4.5, 3.5, 4.5)).attachKeyFrame();
        scene.idle(90);
        scene.world().setBlocks(util.select().fromTo(0, 1, 0, 8, 1, 8), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("minecraft:water")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(0, 1, 0, 8, 1, 8), Direction.DOWN);
        scene.overlay().showText(60).text("The Deep Ocean destroyer is moving across the surface as the torpedo target.").pointAt(new Vec3(6.5, 2.5, 4.5)).attachKeyFrame();
        spawnEngagement(scene, "piranport:deep_ocean_destroyer", new Vec3(1.5, 2.0, 7.0), new Vec3(6.5, 2.0, 4.5));
        ItemStack swordfish = readyAircraft("swordfish_torpedo");
        ItemStack aerialTorpedo = item("piranport:aerial_torpedo");
        PonderActions.show(scene, 500, (g, tick) -> {
            float approach = Math.clamp(tick / 150f, 0, 1);
            float run = Math.clamp((tick - 150) / 190f, 0, 1);
            float drop = Math.clamp((tick - 340) / 62f, 0, 1);
            int planeX = tick < 150 ? 13 + Math.round(45 * approach) : 58 + Math.round(54 * run);
            int planeY = tick < 150 ? 8 : 13 + (int) Math.round(3 * Math.sin(tick * .08));
            if (tick >= 340) planeY += Math.round(27 * drop);
            for (int i = 1; i <= 7; i++) {
                int tx = planeX - i * 6;
                if (tx > 4) g.fill(tx, planeY + 8, tx + 3, planeY + 9, 0x9de7f4fc);
            }
            PonderActions.icon(g, planeX - 8, planeY - 8, swordfish);
            int leadX = 111 + Math.round(8 * (float) Math.sin(tick * .028));
            for (int i = 0; i < 4; i++) {
                int x = leadX - (tick / 3 + i * 7) % 26;
                g.fill(x, 34, x + 3, 37, 0xffffd16a);
            }
            if (tick >= 350) {
                int torpedoX = Math.round(Mth.lerp(drop, planeX, leadX - 10));
                int torpedoY = Math.round(Mth.lerp(drop, planeY + 10, 41));
                PonderActions.icon(g, torpedoX - 8, torpedoY - 8, aerialTorpedo);
                if (tick >= 402) {
                    int runX = Math.round(Mth.lerp(Math.clamp((tick - 402) / 68f, 0, 1), leadX - 10, 118));
                    g.fill(leadX - 13, 41, runX, 43, 0x70e8ffff);
                }
            }
            g.fill(leadX - 6, 29, leadX + 6, 30, 0xffffd16a);
            g.fill(leadX - 1, 24, leadX + 1, 35, 0xffffd16a);
        });
        scene.idle(60);
        scene.overlay().showText(60).text("Phase 1 — high approach. The bomber closes in on the target.").pointAt(new Vec3(2.5, 4.5, 4.5)).attachKeyFrame();
        scene.idle(60);
        scene.overlay().showText(70).text("Phase 2 — flat run just above the water (~3 blocks up). The plane holds a steady heading while the lead is re-solved every tick: aim point = target position + target velocity × torpedo travel time.").pointAt(new Vec3(4.5, 2.5, 4.5)).attachKeyFrame();
        scene.idle(70);
        scene.overlay().showText(70).text("Phase 3 — release. At ~10 blocks from the predicted point the torpedo drops. The aim isn't where the target is now, but where it will be when the torpedo arrives.").pointAt(new Vec3(5.5, 2.5, 4.5)).attachKeyFrame();
        scene.idle(70);
        scene.overlay().showText(70).text("After splashdown the torpedo runs straight on the heading fixed at release — no homing. It either hits the target or self-destructs at max range.").pointAt(new Vec3(6.5, 2.0, 4.5)).attachKeyFrame();
        scene.idle(70);
        scene.overlay().showText(60).text("On a stationary target the lead is zero — drop straight at its current position. The prediction only matters when the target is moving.").pointAt(new Vec3(4.5, 3.0, 4.5)).attachKeyFrame();
        scene.idle(60);
        scene.effects().indicateSuccess(new BlockPos(6, 2, 4));
        scene.markAsFinished();
    }

    private static void villager_economy_trade_cycle(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("villager_economy_trade_cycle", "Earning and Trading");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().createItemEntity(new Vec3(1.5, 2.5, 2.5), Vec3.ZERO, item("piranport:hentai_trophy"));
        spawn(scene, "minecraft:villager", new Vec3(3.5, 2.0, 2.5), 90.0f);
        scene.overlay().showText(110).text("From chapter two onward, some enemy waves may include a lost transport ship. Defeat it to obtain a trophy.").pointAt(new Vec3(1.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(120);
        scene.world().setBlocks(util.select().fromTo(1, 1, 1, 1, 1, 1), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:weapon_workbench")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 1, 1, 1), Direction.DOWN);
        scene.world().setBlocks(util.select().fromTo(2, 1, 1, 2, 1, 1), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:ammo_workbench")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 1, 1, 2, 1, 1), Direction.DOWN);
        scene.world().setBlocks(util.select().fromTo(3, 1, 1, 3, 1, 1), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:stone_mill")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(3, 1, 1, 3, 1, 1), Direction.DOWN);
        scene.overlay().showText(110).text("The weapon workbench, ammo workbench and stone mill are job sites for the port weaponsmith, quartermaster and farmer.").pointAt(new Vec3(2.5, 2.0, 1.5)).attachKeyFrame();
        scene.idle(120);
        scene.overlay().showControls(new Vec3(3.5, 2.0, 2.5), Pointing.DOWN, 80).rightClick();
        scene.overlay().showText(110).text("Trade with the appropriate villager and raise their profession level. Higher-level offers can exchange trophies for blueprints or certain equipment.").pointAt(new Vec3(3.5, 2.5, 2.5)).attachKeyFrame();
        scene.idle(120);
        scene.effects().indicateSuccess(new BlockPos(3, 1, 2));
        scene.overlay().showText(100).text("Trophies are a separate trade currency, not exchanged directly for emeralds. Check each villager's current offers and remaining uses.").pointAt(new Vec3(3.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
    }

    private static void weapon_workbench_weapon_synthesis(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("weapon_workbench_weapon_synthesis", "Weapon Synthesis: GUI Flow");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().setBlocks(util.select().fromTo(2, 1, 2, 2, 1, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:weapon_workbench")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 1, 2, 2, 1, 2), Direction.DOWN);
        scene.overlay().showText(80).text("Right-click the Weapon Workbench to open the synthesis GUI. This produces weapon items (cannons, launchers) — craft ammo at the Ammo Workbench instead.").pointAt(new Vec3(2.5, 2.2, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(80).text("Drop the right ingredients into the slots and click craft. Browse recipes in JEI.").pointAt(new Vec3(2.5, 3.2, 2.5)).attachKeyFrame();
        PonderActions.recipe(scene, PonderActions.Layout.CRAFT, item("piranport:single_small_gun"), ItemStack.EMPTY,
                item("minecraft:iron_ingot").copyWithCount(6), item("minecraft:copper_ingot").copyWithCount(2));
        scene.idle(90);
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        scene.overlay().showText(80).text("The finished weapon lands in the output slot. Same as the ammo workbench: hoppers do not feed ingredients.").pointAt(new Vec3(2.5, 1.5, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void weapon_workbench_weapon_in_use(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("weapon_workbench_weapon_in_use", "In-Use Lock and Break Refund");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(20);
        scene.world().setBlocks(util.select().fromTo(2, 1, 2, 2, 1, 2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("piranport:weapon_workbench")).defaultBlockState(), false);
        scene.world().showSection(util.select().fromTo(2, 1, 2, 2, 1, 2), Direction.DOWN);
        scene.overlay().showText(80).text("While a craft is running the bench is locked. Other players get a “workbench in use” message and cannot open it.").pointAt(new Vec3(2.5, 2.2, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.world().createItemEntity(new Vec3(2.5, 1.5, 2.5), Vec3.ZERO, item("minecraft:iron_ingot"));
        scene.world().createItemEntity(new Vec3(1.5, 1.5, 2.5), Vec3.ZERO, item("minecraft:iron_ingot"));
        scene.overlay().showText(80).text("Breaking the block cancels the active craft. All stored materials and any finished product drop to the world — nothing is lost.").pointAt(new Vec3(2.5, 0.8, 2.5)).attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }
}
