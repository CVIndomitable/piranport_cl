package com.piranport.client;

import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.piranport.skin.ClientSkinData;
import com.piranport.dungeon.block.DungeonLecternBlock;
import com.piranport.dungeon.block.LecternPattern;
import static com.piranport.client.HarborLifeScenes.Deck;
import static com.piranport.client.HarborLifeScenes.block;
import static com.piranport.client.PonderActions.Layout.*;
import static com.piranport.client.PonderActions.recipe;
import static com.piranport.client.PonderActions.stack;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;

final class HarborWorkshopScenes {
    private HarborWorkshopScenes() {}

    static void add(PortScenes.SceneList scenes, String[] entrances) {
        String[] skinItems = java.util.stream.Stream.concat(
                java.util.stream.Stream.of("j", "e", "u", "g", "f", "i", "c")
                        .flatMap(n -> java.util.stream.Stream.of("piranport:flag_" + n, "piranport:skin_pack_" + n)),
                java.util.stream.IntStream.rangeClosed(1, ClientSkinData.MAX_SKIN_ID)
                        .mapToObj(i -> "piranport:skin_core_" + i)).toArray(String[]::new);
        scenes.add(PortChapter.SUPPLY, "deck5", HarborWorkshopScenes::harborAluminum,
                "piranport:bauxite_ore", "piranport:raw_aluminum", "piranport:aluminum_ingot",
                "piranport:aluminum_block");
        scenes.add(PortChapter.DUNGEON, "deck5", HarborWorkshopScenes::firstStageKey,
                entrances);
        scenes.add(PortChapter.DUNGEON, "deck5", HarborWorkshopScenes::navigationRoute,
                "piranport:navigation_compass", "piranport:aluminum_ingot");
        scenes.add(PortChapter.DUNGEON, "deck5", HarborWorkshopScenes::townScrollReturn,
                "piranport:town_scroll", "piranport:dungeon_lectern");
        scenes.add(PortChapter.CORE, "deck5", HarborWorkshopScenes::skinPackChoice,
                skinItems);
        scenes.add(PortChapter.SUPPLY, "deck5", HarborWorkshopScenes::blueprintCopies,
                "piranport:blueprint_chest", "piranport:improved_engine_blueprint", "piranport:advanced_engine_blueprint");
        scenes.add(PortChapter.LIFE, "deck5", HarborWorkshopScenes::fieldCrops,
                "piranport_daily:tomato_seeds", "piranport_daily:tomato", "piranport_daily:soybean_seeds",
                "piranport_daily:soybean", "piranport_daily:chili_seeds", "piranport_daily:pepper_seeds",
                "piranport_daily:ginger", "piranport_daily:onion_seeds", "piranport_daily:lettuce_seeds",
                "piranport_daily:garlic_seeds", "piranport_daily:pineapple_seed", "piranport_daily:lablab_bean_seeds",
                "piranport_daily:ormosia_seeds", "piranport_daily:celery_seeds", "piranport_daily:rye_seeds");
        scenes.add(PortChapter.LIFE, "deck5", HarborWorkshopScenes::stoveCooking,
                "piranport_daily:stove", "piranport_daily:rice", "piranport_daily:cooked_rice");
    }

    private static void harborAluminum(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("harbor_aluminum", "From bauxite to aluminum");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("piranport:bauxite_ore"));
        deck.breakBlock(2, 1);
        deck.result(1, "piranport:raw_aluminum");
        deck.explain(2, 1, "Mine bauxite and pick up the raw aluminum.");
        deck.change(2, 1, block("minecraft:blast_furnace").setValue(LIT, true));
        recipe(scene, SINGLE, "aluminum_ingot", 1, "raw_aluminum");
        deck.explain(2, 1, "Smelt raw aluminum in a blast furnace or furnace.");
        deck.change(2, 1, block("minecraft:crafting_table"));
        recipe(scene, CRAFT, "aluminum_block", 1, java.util.Collections.nCopies(9, "aluminum_ingot").toArray(String[]::new));
        deck.result(1, "piranport:aluminum_block");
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
        deck.result(1, "piranport:dungeon_key_1_1");
        deck.explain(2, 1, "To copy a main story key, replace the top left ingot with the original. Take the copy and keep the original.");
        deck.change(2, 1, block("piranport:dungeon_lectern").setValue(HORIZONTAL_FACING, Direction.SOUTH));
        deck.use(1, "piranport:dungeon_key_1_1");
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
        deck.use(1, "piranport:town_scroll");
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
        deck.use(1, "piranport:skin_pack_j");
        skinChoices(scene);
        deck.explain(2, 1, "Put the pack into a stonecutter and select a skin.");
        deck.result(1, "piranport:skin_core_4");
        deck.use(1, "piranport:skin_core_4");
        deck.explain(2, 1, "Take one core per pack. Sneak and right-click with the core to wear the skin.");
        scene.markAsFinished();
    }

    private static void blueprintCopies(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("blueprint_copies", "Filing and copying blueprints");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("piranport:blueprint_chest"));
        deck.use(1, null);
        copyPanel(scene, 0);
        deck.explain(2, 1, "Open the chest. The top row holds nine different originals, one per type.");
        copyPanel(scene, 1);
        deck.explain(2, 1, "Place paper in the separate slot below.");
        copyPanel(scene, 2);
        scene.idle(48);
        deck.result(1, "piranport:improved_engine_blueprint");
        deck.explain(2, 1, "Switch to copies. Taking a copy spends one sheet of paper and leaves the original in the chest.");
        scene.markAsFinished();
    }

    private static void fieldCrops(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("field_crops", "Sowing and replanting field crops");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("minecraft:dirt"));
        deck.use(1, "minecraft:iron_hoe");
        deck.change(2, 1, block("minecraft:farmland").setValue(MOISTURE, 7));
        deck.place(1, 1, block("minecraft:water"));
        deck.explain(2, 1, "Till soil near water. Unlike rice, tomatoes grow on farmland.");
        deck.use(1, "piranport_daily:tomato_seeds");
        deck.grow("piranport_daily:tomato_crop", AGE_3);
        deck.explain(2, 2, "Plant tomato seeds on farmland and let the fruit ripen.");
        deck.breakBlock(2, 2);
        deck.result(1, "piranport_daily:tomato");
        deck.use(1, "piranport_daily:tomato_seeds");
        deck.change(2, 2, block("piranport_daily:tomato_crop"));
        deck.explain(2, 1, "Harvest ripe tomatoes, then plant saved seeds in the same spot.");
        scene.markAsFinished();
    }

    private static void stoveCooking(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("stove_cooking", "Cooking directly on a stove");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("piranport_daily:stove"));
        deck.use(1, "piranport_daily:rice");
        deck.change(2, 1, block("piranport_daily:stove").setValue(LIT, true));
        stoveSlots(scene, 0);
        deck.explain(2, 1, "Right-click to add one smeltable food at a time. Eight slots can cook in parallel.");
        deck.use(1, "minecraft:potato");
        stoveSlots(scene, 1);
        scene.idle(44);
        deck.use(1, null);
        deck.explain(2, 1, "Empty-hand right-click to take back the last unfinished item.");
        stoveSlots(scene, 2);
        scene.idle(42);
        deck.change(2, 1, block("piranport_daily:stove"));
        scene.world().createItemEntity(new Vec3(2.5, 2.05, 2.5), new Vec3(.03, .18, 0), stack("piranport_daily:cooked_rice"));
        deck.explain(2, 1, "Cooked food pops out of the top. Pick it up.");
        scene.markAsFinished();
    }

    private static void keyGrid(SceneBuilder scene, String corner) {
        String a = "aluminum_ingot";
        recipe(scene, CRAFT, "dungeon_key_1_1", 1, corner, a, a, a, "minecraft:copper_ingot", a, a, a, a);
    }

    private static BlockState readyLectern() {
        return block("piranport:dungeon_lectern").setValue(HORIZONTAL_FACING, Direction.SOUTH)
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
                var key = i == 0 ? "gui.piranport.town_scroll.confirm" : "gui.piranport.town_scroll.cancel";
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

    private static void copyPanel(SceneBuilder scene, int step) {
        var original = stack("improved_engine_blueprint");
        var paper = stack("minecraft:paper");
        PonderActions.show(scene, 110, (g, tick) -> {
            var key = step == 2 ? "gui.piranport.blueprint_chest.tab_copy" : "gui.piranport.blueprint_chest.tab_view";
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

    private static void stoveSlots(SceneBuilder scene, int step) {
        var rice = stack("piranport_daily:rice");
        var potato = stack("minecraft:potato");
        var cooked = stack("piranport_daily:cooked_rice");
        PonderActions.show(scene, 103, (g, tick) -> {
            for (int i = 0; i < 8; i++) {
                var content = ItemStack.EMPTY;
                if (i == 0 && (step != 0 || tick >= 24)) content = step == 2 && tick >= 42 ? cooked : rice;
                if (i == 1 && step == 1 && tick >= 22 && tick < 44) content = potato;
                PonderActions.slot(g, 27 + i % 4 * 21, 11 + i / 4 * 22, content, 0);
            }
            if (step == 0 && tick < 24) PonderActions.drag(g, rice, 6, 35, 27, 11, tick / 23f);
            if (step == 1 && tick < 22) PonderActions.drag(g, potato, 6, 35, 48, 11, tick / 21f);
            if (step == 1 && tick >= 44 && tick < 72) PonderActions.drag(g, potato, 48, 11, 6, 35, (tick - 44) / 27f);
        });
    }
}
