package com.piranport.client;

import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import com.piranport.skin.ClientSkinData;
import com.piranport.dungeon.block.DungeonLecternBlock;
import com.piranport.dungeon.block.LecternPattern;
import static com.piranport.client.Deck.block;
import static com.piranport.client.PonderActions.Layout.*;
import static com.piranport.client.PonderActions.recipe;
import static com.piranport.client.PonderActions.stack;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;

final class HarborWorkshopScenes {
    private HarborWorkshopScenes() {}

    static void add(PortScenes.SceneList scenes, String[] entrances) {
        String[] skinItems = java.util.stream.Stream.concat(
                java.util.stream.Stream.of("j", "e", "u", "g", "f", "i", "c")
                        .flatMap(n -> java.util.stream.Stream.of("piranportr:flag_" + n, "piranportr:skin_pack_" + n)),
                java.util.stream.IntStream.rangeClosed(1, ClientSkinData.MAX_SKIN_ID)
                        .mapToObj(i -> "piranportr:skin_core_" + i)).toArray(String[]::new);
        scenes.add(PortChapter.SUPPLY, "deck5", HarborWorkshopScenes::fleetSupply, "piranportr:fleet_station");
        scenes.add(PortChapter.SUPPLY, "deck5", HarborWorkshopScenes::fleetOutfitting, "piranportr:fleet_station");
        scenes.add(PortChapter.SUPPLY, "deck5", HarborWorkshopScenes::harborAluminum,
                "piranportr:bauxite_ore", "piranportr:raw_aluminum", "piranportr:aluminum_ingot",
                "piranportr:aluminum_block");
        scenes.add(PortChapter.DUNGEON, "deck5", HarborWorkshopScenes::firstStageKey,
                entrances);
        scenes.add(PortChapter.DUNGEON, "deck5", HarborWorkshopScenes::navigationRoute,
                "piranportr:navigation_compass", "piranportr:aluminum_ingot");
        scenes.add(PortChapter.DUNGEON, "deck5", HarborWorkshopScenes::townScrollReturn,
                "piranportr:town_scroll", "piranportr:dungeon_lectern");
        scenes.add(PortChapter.CORE, "deck5", HarborWorkshopScenes::skinPackChoice,
                skinItems);
        scenes.add(PortChapter.SUPPLY, "deck5",
                (scene, util) -> blueprintCopies(scene, util, "piranportr:improved_engine_blueprint"),
                "piranportr:blueprint_chest");
        // 蓝图按注册名与成品一一对应。仅收集主体蓝图，不在注册思索时初始化工作台配方。
        for (var id : BuiltInRegistries.ITEM.keySet()) {
            if (!id.getNamespace().equals("piranportr") || !id.getPath().endsWith("_blueprint")) continue;
            String blueprint = id.toString();
            scenes.add(PortChapter.SUPPLY, "deck5",
                    (scene, util) -> blueprintUse(scene, util, id), blueprint);
            scenes.add(PortChapter.SUPPLY, "deck5",
                    (scene, util) -> blueprintCopies(scene, util, blueprint), blueprint);
        }
    }

    private static void fleetSupply(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("fleet_supply", "Fleet Supply Station: repair and resupply");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("minecraft:crafting_table"));
        String iron = "minecraft:iron_ingot";
        recipe(scene, CRAFT, "fleet_station", 1, iron, iron, iron,
                "minecraft:bucket", "minecraft:chest", "minecraft:bucket", iron, "minecraft:redstone", iron);
        deck.explain(2, 1, "Craft the station with five iron ingots, two empty buckets, a chest and redstone dust.");
        deck.change(2, 1, block("piranportr:fleet_station"));
        deck.use(1, null);
        deck.explain(2, 1, "Right-click the station in the Overworld. In Fleet, select your followers within 32 blocks of the station.");
        fleetPanel(scene, "fleet", "shipgirl_core", "shipgirl_core");
        deck.explain(2, 1, "You can also select cores in your inventory or in storage if both deposits and withdrawals are allowed.");
        fleetPanel(scene, "service", "minecraft:iron_ingot", "aluminum_ingot", "fuel");
        deck.explain(2, 1, "Preview Repair + fuel. Each ingot restores up to 10 HP, iron first, then aluminum. Each barrel adds 10 fuel.");
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        deck.explain(2, 1, "Check the costs and click Confirm. If supplies run short or conditions change, preview the whole batch again.");
        fleetPanel(scene, "ammo", "small_he_shell");
        deck.explain(2, 1, "Click ammo in your inventory, then Load ammo. Each shipgirl needs a free slot for up to 16 rounds.");
        deck.explain(2, 1, "Check the total rounds and click Confirm. The station remembers your ammo choice.");
        scene.markAsFinished();
    }

    private static void fleetOutfitting(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("fleet_outfitting", "Fleet Supply Station: gear and cargo");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("piranportr:fleet_station"));
        deck.use(1, null);
        fleetPanel(scene, "gear", "single_small_gun");
        deck.explain(2, 1, "Select just one shipgirl. Switch to Gear and click the equipment you want from storage.");
        fleetPanel(scene, "swap", "single_small_gun");
        deck.explain(2, 1, "Return to Fleet and click Fit gear. If that slot type is full, the first item goes back to storage.");
        deck.explain(2, 1, "Make sure storage allows deposits and withdrawals and has room for returned gear. Click Confirm.");
        deck.place(3, 1, block("minecraft:chest").setValue(HORIZONTAL_FACING, Direction.SOUTH));
        deck.explain(3, 1, "To unload, place an accessible chest directly beside the station at the same height.");
        fleetPanel(scene, "unload", "minecraft:cobblestone", "minecraft:chest");
        deck.explain(2, 1, "Select shipgirls, click Unload, then Confirm. Only ordinary unmodified stackable vanilla goods move. Gear stays equipped.");
        scene.markAsFinished();
    }

    private static void fleetPanel(SceneBuilder scene, String action, String... items) {
        ItemStack[] icons = java.util.Arrays.stream(items).map(PonderActions::stack).toArray(ItemStack[]::new);
        var label = Component.translatable("warehouse.piranportr." + action);
        PonderActions.show(scene, 100, (g, tick) -> {
            int left = 66 - (icons.length - 1) * 12 - 8;
            for (int i = 0; i < icons.length; i++) {
                PonderActions.slot(g, left + i * 24, 9, icons[i], tick >= 15 + i * 10 ? 0xffffce52 : 0);
            }
            g.fill(16, 34, 116, 54, tick >= 60 ? 0xff367663 : 0xff20343e);
            g.drawCenteredString(Minecraft.getInstance().font, label, 66, 40, 0xffffffff);
            PonderActions.drag(g, ItemStack.EMPTY, left - 4, 5, 72, 30, (tick - 25) / 35f);
        });
    }

    private static void harborAluminum(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("harbor_aluminum", "From bauxite to aluminum");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("piranportr:bauxite_ore"));
        deck.breakBlock(2, 1);
        deck.result(1, "piranportr:raw_aluminum");
        deck.explain(2, 1, "Mine bauxite and pick up the raw aluminum.");
        deck.change(2, 1, block("minecraft:blast_furnace").setValue(LIT, true));
        recipe(scene, SINGLE, "aluminum_ingot", 1, "raw_aluminum");
        deck.explain(2, 1, "Smelt raw aluminum in a blast furnace or furnace.");
        deck.change(2, 1, block("minecraft:crafting_table"));
        recipe(scene, CRAFT, "aluminum_block", 1, java.util.Collections.nCopies(9, "aluminum_ingot").toArray(String[]::new));
        deck.result(1, "piranportr:aluminum_block");
        deck.explain(2, 1, "Pack nine ingots into a block. Craft it back into nine ingots when needed.");
        scene.markAsFinished();
    }

    private static void firstStageKey(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("first_stage_key", "Your first key and a fresh run");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("minecraft:crafting_table"));
        keyGrid(scene, "minecraft:copper_ingot");
        deck.explain(2, 1, "For the 1-1 key, place copper at the top left and center. Fill the other seven slots with aluminum.");
        keyGrid(scene, "dungeon_key_1_1");
        deck.result(1, "piranportr:dungeon_key_1_1");
        deck.explain(2, 1, "To copy a main story key, replace the top left ingot with the original. Take the copy and keep the original.");
        deck.change(2, 1, block("piranportr:dungeon_lectern").setValue(HORIZONTAL_FACING, Direction.SOUTH));
        deck.use(1, "piranportr:dungeon_key_1_1");
        deck.change(2, 1, readyLectern());
        deck.explain(2, 1, "The original keeps its progress. The copy starts a new run of the same stage.");
        scene.markAsFinished();
    }

    private static void navigationRoute(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("navigation_route", "Following the navigation compass");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("minecraft:crafting_table"));
        String a = "aluminum_ingot";
        recipe(scene, CRAFT, "navigation_compass", 1, a, a, a, a, "minecraft:compass", a, a, a, a);
        deck.explain(2, 1, "Surround a compass with eight aluminum ingots.");
        deck.change(2, 1, block("minecraft:water"));
        deck.place(3, 1, block("minecraft:prismarine"));
        route(scene, false);
        deck.explain(3, 1, "In the Overworld, the default mode points to an abyssal base. With no target the needle spins.");
        deck.change(3, 1, block("minecraft:sea_lantern"));
        route(scene, true);
        deck.explain(3, 1, "In a dungeon the default mode points to the end of the current unfinished node.");
        scene.markAsFinished();
    }

    private static void townScrollReturn(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("town_scroll_return", "Cancel or return to the lectern?");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("minecraft:crafting_table"));
        recipe(scene, CRAFT, "town_scroll", 3, "minecraft:paper", "minecraft:paper", "minecraft:paper", "minecraft:amethyst_shard");
        deck.explain(2, 1, "Craft three scrolls from three sheets of paper and one amethyst shard.");
        deck.change(2, 1, block("minecraft:water"));
        deck.use(1, "piranportr:town_scroll");
        confirmReturn(scene, false);
        deck.explain(2, 1, "Use a scroll in the dungeon. Cancel to stay and keep the scroll.");
        confirmReturn(scene, true);
        scene.idle(42);
        deck.change(2, 1, readyLectern());
        scene.effects().indicateSuccess(new BlockPos(2, 1, 2));
        deck.explain(2, 1, "Confirm to return to the lectern. A successful return costs one scroll.");
        scene.markAsFinished();
    }

    private static void skinPackChoice(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("skin_pack_choice", "Choosing a skin from a pack");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("minecraft:crafting_table"));
        recipe(scene, CRAFT, "skin_pack_j", 1, "flag_j", "minecraft:paper");
        deck.explain(2, 1, "Combine a national flag with paper to make its skin pack. Here we use Flag J.");
        deck.change(2, 1, block("minecraft:stonecutter"));
        deck.use(1, "piranportr:skin_pack_j");
        skinChoices(scene);
        deck.explain(2, 1, "Put the pack into a stonecutter and select a skin.");
        deck.result(1, "piranportr:skin_core_4");
        deck.use(1, "piranportr:skin_core_4");
        deck.explain(2, 1, "Take one core per pack. Sneak and right-click with the core to wear the skin.");
        scene.markAsFinished();
    }

    private static void blueprintUse(SceneBuilder scene, SceneBuildingUtil util, ResourceLocation id) {
        boolean creative = id.getPath().equals("creative_blueprint");
        boolean ammo = id.getPath().endsWith("_shell_blueprint");
        String bench = ammo ? "piranportr:ammo_workbench" : "piranportr:weapon_workbench";
        if (creative) scene.title("blueprint_creative", "Creative blueprint");
        else if (ammo) scene.title("blueprint_ammo", "Ammunition blueprints");
        else scene.title("blueprint_equipment", "Equipment blueprints");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block(bench));
        deck.use(1, id.toString());
        if (creative) {
            deck.explain(2, 1, "This testing blueprint substitutes for any required equipment blueprint in the weapon workbench.");
            deck.change(2, 1, block("piranportr:ammo_workbench"));
            deck.use(1, id.toString());
            deck.explain(2, 1, "It also fits the ammo workbench. You still need the recipe materials.");
        } else {
            String output = id.toString().substring(0, id.toString().length() - "_blueprint".length());
            var plan = stack(id.toString());
            var product = stack(output);
            PonderActions.show(scene, 220, (g, tick) -> {
                PonderActions.slot(g, 14, 23, tick < 35 ? ItemStack.EMPTY : plan, 0xff79efb0);
                if (tick < 35) PonderActions.drag(g, plan, 52, 41, 14, 23, tick / 34f);
                PonderActions.arrow(g, 55, 31, Math.clamp(tick - 90, 0, 20));
                PonderActions.slot(g, 100, 23, tick < 110 ? ItemStack.EMPTY : product, 0);
            });
            deck.explain(2, 1, ammo
                    ? "Select the matching shell and caliber at the ammo workbench. Put the blueprint in the dedicated slot on the right."
                    : "Select the matching equipment at the weapon workbench. Put its blueprint in the blueprint slot.");
            deck.result(1, output);
            deck.explain(2, 1, ammo
                    ? "Supply the recipe materials. Crafting consumes materials and leaves the blueprint ready for the next batch."
                    : "Supply the listed materials and meet any stage requirement. The blueprint stays in its slot after crafting.");
        }
        scene.markAsFinished();
    }

    private static void blueprintCopies(SceneBuilder scene, SceneBuildingUtil util, String blueprint) {
        scene.title("blueprint_copies", "Filing and copying blueprints");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("piranportr:blueprint_chest"));
        deck.use(1, null);
        copyPanel(scene, blueprint, 0);
        deck.explain(2, 1, "Open the chest. The top row holds nine different originals, one per type.");
        copyPanel(scene, blueprint, 1);
        deck.explain(2, 1, "Place paper in the separate slot below.");
        copyPanel(scene, blueprint, 2);
        scene.idle(48);
        deck.result(1, blueprint);
        deck.explain(2, 1, "Switch to copies. Taking a copy spends one sheet of paper and leaves the original in the chest.");
        scene.markAsFinished();
    }

    private static void keyGrid(SceneBuilder scene, String corner) {
        String a = "aluminum_ingot";
        recipe(scene, CRAFT, "dungeon_key_1_1", 1, corner, a, a, a, "minecraft:copper_ingot", a, a, a, a);
    }

    private static BlockState readyLectern() {
        return block("piranportr:dungeon_lectern").setValue(HORIZONTAL_FACING, Direction.SOUTH)
                .setValue(DungeonLecternBlock.HAS_KEY, true).setValue(DungeonLecternBlock.PATTERN, LecternPattern.GREEN);
    }

    private static void route(SceneBuilder scene, boolean inDungeon) {
        var target = stack(inDungeon ? "minecraft:sea_lantern" : "minecraft:prismarine");
        PonderActions.show(scene, 108, (g, tick) -> {
            g.fill(5, 5, 127, 59, 0xffd7c89d);
            int y = inDungeon ? 40 : 9;
            PonderActions.icon(g, 102, y, target);
            int x = 24 + Math.clamp(tick - 37, 0, 60);
            int cy = 32 + (y + 8 - 32) * (x - 24) / 86;
            for (int i = 24; i < 103; i += 6) {
                int py = 32 + (y + 8 - 32) * (i - 24) / 86;
                g.fill(i, py, i + 3, py + 2, i < x ? 0xff2b8666 : 0xff876b4a);
            }
            double angle = Math.atan2(y + 8 - cy, 110 - x);
            if (!inDungeon && tick < 36) angle += (tick - 36) * Math.PI / 9;
            for (int i = -10; i <= 10; i++) {
                int px = x + (int) Math.round(i * Math.cos(angle));
                int py = cy + (int) Math.round(i * Math.sin(angle));
                g.fill(px - 1, py - 1, px + 2, py + 2, i > 0 ? 0xffcc2727 : 0xff313d49);
            }
        });
    }

    private static void confirmReturn(SceneBuilder scene, boolean accept) {
        var scroll = stack("town_scroll");
        PonderActions.show(scene, 100, (g, tick) -> {
            if (!accept || tick < 42) PonderActions.icon(g, 58, 7, scroll);
            for (int i = 0; i < 2; i++) {
                int x = 9 + 60 * i;
                boolean selected = accept == (i == 0) && tick >= 30;
                g.fill(x, 32, x + 54, 52, selected ? 0xffffffff : 0xff303030);
                g.fill(x + 1, 33, x + 53, 51, selected ? 0xff367663 : 0xff686868);
                var key = i == 0 ? "gui.piranportr.town_scroll.confirm" : "gui.piranportr.town_scroll.cancel";
                g.drawCenteredString(Minecraft.getInstance().font, Component.translatable(key), x + 27, 38, 0xffffffff);
            }
            if (tick < 45) PonderActions.drag(g, ItemStack.EMPTY, 55, 8, accept ? 31 : 91, 34, tick / 32f);
        });
    }

    private static void skinChoices(SceneBuilder scene) {
        var pack = stack("skin_pack_j");
        ItemStack[] choices = {stack("skin_core_4"), stack("skin_core_8"), stack("skin_core_9"),
                stack("skin_core_11"), stack("skin_core_13")};
        PonderActions.show(scene, 105, (g, tick) -> {
            PonderActions.slot(g, 7, 24, pack, 0);
            int selected = Math.max(0, 2 - tick / 20);
            for (int i = 0; i < choices.length; i++) {
                PonderActions.slot(g, 33 + i % 3 * 20, 13 + i / 3 * 20, choices[i], i == selected ? 0xffffce52 : 0);
            }
            PonderActions.slot(g, 108, 24, choices[selected], 0xff79efb0);
            PonderActions.drag(g, ItemStack.EMPTY, 73, 13, 33, 13, tick / 45f);
        });
    }

    private static void copyPanel(SceneBuilder scene, String blueprint, int step) {
        var original = stack(blueprint);
        var paper = stack("minecraft:paper");
        PonderActions.show(scene, 110, (g, tick) -> {
            var key = step == 2 ? "gui.piranportr.blueprint_chest.tab_copy" : "gui.piranportr.blueprint_chest.tab_view";
            g.drawCenteredString(Minecraft.getInstance().font, Component.translatable(key), 66, 5, 0xffffffff);
            g.pose().pushPose();
            g.pose().scale(.75f, .75f, 1);
            for (int i = 0; i < 9; i++) {
                boolean shown = i == 0 && (step > 0 || tick >= 35) && (step != 2 || tick < 45);
                PonderActions.slot(g, 8 + i * 18, 24, shown ? original : ItemStack.EMPTY, shown ? 0xff79efb0 : 0);
            }
            if (step < 2) PonderActions.slot(g, 80, 56, step == 1 && tick >= 35 ? paper : ItemStack.EMPTY, 0);
            if (step == 0 && tick < 35) PonderActions.drag(g, original, 48, 54, 8, 24, tick / 34f);
            if (step == 1 && tick < 35) PonderActions.drag(g, paper, 12, 54, 80, 56, tick / 34f);
            if (step == 2 && tick >= 45) PonderActions.drag(g, original, 8, 24, 80, 56, (tick - 45) / 25f);
            g.pose().popPose();
        });
    }
}
