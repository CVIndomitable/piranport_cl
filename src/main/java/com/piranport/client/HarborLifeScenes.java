package com.piranport.client;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import static com.piranport.client.PortScenes.item;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_3;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LEVEL;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

final class HarborLifeScenes {
    private HarborLifeScenes() {}

    static void add(PortScenes.SceneList scenes) {
        scenes.add(PortChapter.LIFE, "deck5", HarborLifeScenes::saltEvaporation,
                "piranport_daily:salt",
                "piranport_daily:salt_chip",
                "piranport_daily:salt_block",
                "piranport_daily:yubari_water_bucket");
        scenes.add(PortChapter.LIFE, "deck5", HarborLifeScenes::paddy,
                "piranport_daily:rice_seeds",
                "piranport_daily:rice",
                "piranport_daily:cooked_rice");
        scenes.add(PortChapter.LIFE, "deck5", HarborLifeScenes::teaHarvest,
                "piranport_daily:tea_leaves");
        scenes.add(PortChapter.LIFE, "deck5", HarborLifeScenes::waterSupply,
                "piranport_daily:yubari_water_bucket");
        scenes.add(PortChapter.LIFE, "deck5", HarborLifeScenes::serveBeef,
                "piranport_daily:royal_naval_salted_beef",
                "piranport_daily:plated_royal_naval_salted_beef");
        if (BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse("piranport_daily:grinder"))) {
            scenes.add(PortChapter.COFFEE, "deck5", HarborLifeScenes::grinding,
                    "piranport_daily:grinder",
                    "piranport_daily:roasted_coffee_beans",
                    "piranport_daily:dark_roasted_coffee_beans",
                    "piranport_daily:coffee_grounds",
                    "piranport_daily:dark_grounds");
        }
        if (BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse("piranport_daily:moka"))) {
            scenes.add(PortChapter.COFFEE, "deck5", HarborLifeScenes::brewCoffee,
                    "piranport_daily:moka",
                    "piranport_daily:siphon",
                    "piranport_daily:crane_kettle",
                    "piranport_daily:gooseneck_kettle",
                    "piranport_daily:automatic_american",
                    "piranport_daily:automatic_italian",
                    "piranport_daily:semi_automatic_italian",
                    "piranport_daily:capsule_machine",
                    "piranport_daily:coffee_capsule",
                    "piranport_daily:coffee_grounds",
                    "piranport_daily:dark_grounds",
                    "piranport_daily:tea_leaves");
        }
        if (BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse("piranport_daily:siphon"))) {
            scenes.add(PortChapter.COFFEE, "deck5", HarborLifeScenes::milkKettle,
                    "piranport_daily:siphon",
                    "piranport_daily:moka",
                    "piranport_daily:crane_kettle",
                    "piranport_daily:gooseneck_kettle",
                    "piranport_daily:condensed_milk");
        }
        if (BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse("piranport_daily:chorus_tree_leaf_pile"))) {
            scenes.add(PortChapter.RESOURCES, "deck5", HarborLifeScenes::leafLayers,
                    "piranport_daily:chorus_tree_leaf_pile",
                    "piranport_daily:slime_tree_leaf_pile",
                    "piranport_daily:lava_slime_tree_leaf_pile",
                    "piranport_daily:chorus_tree_leaves",
                    "piranport_daily:slime_tree_leaves",
                    "piranport_daily:lava_slime_tree_leaves");
        }
    }

    record Deck(SceneBuilder scene, SceneBuildingUtil util) {
        static Deck open(SceneBuilder scene, SceneBuildingUtil util) {
            scene.configureBasePlate(0, 0, 5);
            scene.showBasePlate();
            scene.idle(15);
            return new Deck(scene, util);
        }

        void breakBlock(int x, int y) {
            scene.world().destroyBlock(new BlockPos(x, y, 2));
            scene.idle(10);
        }

        void grow(String id, net.minecraft.world.level.block.state.properties.IntegerProperty age) {
            var crop = block(id);
            place(2, 2, crop);
            for (int value : age.getPossibleValues()) {
                if (value > 0) change(2, 2, crop.setValue(age, value));
            }
        }

        void place(int x, int y, BlockState state) {
            var cell = util.select().fromTo(x, y, 2, x, y, 2);
            scene.world().setBlocks(cell, state, false);
            scene.world().showSection(cell, Direction.DOWN);
            scene.idle(12);
        }

        void change(int x, int y, BlockState state) {
            scene.world().setBlocks(util.select().fromTo(x, y, 2, x, y, 2), state, false);
            scene.idle(12);
        }

        void use(int y, String id) {
            var click = scene.overlay().showControls(new Vec3(2.5, y + 1.1, 2.5), Pointing.DOWN, 50).rightClick();
            if (id != null) click.withItem(item(id));
        }

        void result(int y, String id) {
            scene.world().createItemEntity(new Vec3(3.5, y + 1, 2.5), Vec3.ZERO, item(id));
            scene.effects().indicateSuccess(new BlockPos(2, y, 2));
        }

        void explain(int x, int y, String text) {
            scene.overlay().showText(100).text(text).pointAt(new Vec3(x + .5, y + .5, 2.5)).attachKeyFrame();
            scene.idle(110);
        }
    }

    static BlockState block(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState();
    }

    private static void saltEvaporation(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("salt_evaporation", "Making salt over a furnace");
        Deck deck = Deck.open(scene, util);
        deck.place(1, 1, block("minecraft:furnace").setValue(LIT, true));
        deck.place(3, 1, block("minecraft:furnace").setValue(LIT, true));
        deck.explain(1, 1, "Keep the furnaces smelting. Salt forms on top while the items inside cook.");
        deck.place(1, 2, block("minecraft:water"));
        deck.place(3, 2, block("minecraft:water").setValue(LEVEL, 1));
        deck.explain(1, 2, "Place a source over the left furnace and let water flow over the right. Keep both wet and lit for 10 seconds.");
        deck.change(1, 2, block("piranport_daily:salt_block"));
        deck.change(3, 2, block("piranport_daily:salt_chip"));
        deck.explain(3, 2, "The source turns into a salt block. Flowing water leaves a thin salt chip.");
        scene.markAsFinished();
    }

    private static void paddy(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("paddy", "Planting rice in shallow water");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("minecraft:dirt"));
        deck.place(2, 2, block("minecraft:water"));
        deck.explain(2, 1, "Leave the dirt untilled and place a water source directly on top.");
        deck.use(2, "piranport_daily:rice_seeds");
        deck.change(2, 2, block("piranport_daily:rice_crop"));
        deck.explain(2, 2, "Right-click the submerged dirt with rice seeds. Nearby water or a passing stream will not work.");
        deck.change(2, 2, block("piranport_daily:rice_crop").setValue(AGE_3, 2));
        deck.change(2, 2, block("piranport_daily:rice_crop").setValue(AGE_3, 3));
        deck.explain(2, 2, "Keep the paddy flooded until the grain ripens. Save seeds for the next planting.");
        scene.markAsFinished();
    }

    private static void teaHarvest(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("tea_harvest", "Picking tea without uprooting it");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("minecraft:dirt"));
        deck.use(1, "piranport_daily:tea_leaves");
        deck.place(2, 2, block("piranport_daily:tea_bush"));
        deck.explain(2, 1, "Right-click dirt with tea leaves to plant a tea bush.");
        deck.change(2, 2, block("piranport_daily:tea_bush").setValue(AGE_3, 3));
        deck.use(2, null);
        deck.explain(2, 2, "Right-click the fully grown bush with an empty hand. If nothing drops, let it grow longer.");
        deck.change(2, 2, block("piranport_daily:tea_bush").setValue(AGE_3, 1));
        deck.result(2, "piranport_daily:tea_leaves");
        deck.explain(2, 2, "Each harvest yields 2 or 3 leaves. Leave the shorter bush in place to grow back.");
        scene.markAsFinished();
    }

    private static void waterSupply(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("water_supply", "Drawing water from Yubari’s bucket");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("piranport_daily:yubari_water_bucket"));
        deck.use(1, "minecraft:bucket");
        deck.result(1, "minecraft:water_bucket");
        deck.explain(2, 1, "Place Yubari’s bucket and right-click it with an empty bucket to collect water.");
        deck.use(1, "minecraft:glass_bottle");
        deck.explain(2, 1, "Right-click with a glass bottle for bottled water. Fluid pipes that can extract water also work.");
        scene.markAsFinished();
    }

    private static void serveBeef(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("serve_beef", "Sharing Royal Naval Salted Beef");
        Deck deck = Deck.open(scene, util);
        deck.use(1, "piranport_daily:royal_naval_salted_beef");
        deck.place(2, 1, block("piranport_daily:royal_naval_salted_beef"));
        deck.explain(2, 1, "Sneak and right-click the top of a block with Royal Naval Salted Beef. Leave space above it.");
        deck.use(1, "minecraft:bowl");
        deck.result(1, "piranport_daily:plated_royal_naval_salted_beef");
        deck.explain(2, 1, "Right-click with a bowl to pack a portion. An offhand bowl also works if your main hand is empty.");
        scene.markAsFinished();
    }

    private static void grinding(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("grinding", "Grinding roasted beans");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("piranport_daily:grinder"));
        deck.use(1, "piranport_daily:roasted_coffee_beans");
        deck.explain(2, 1, "Right-click the grinder with a roasted bean. Roast raw beans first and grind one at a time.");
        deck.result(1, "piranport_daily:coffee_grounds");
        deck.explain(2, 1, "Collect the grounds above the grinder after about 5 seconds. Dark roasted beans yield dark grounds.");
        scene.markAsFinished();
    }

    private static void brewCoffee(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("brew_coffee", "Bottles, water and brewing");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("piranport_daily:moka"));
        deck.use(1, "minecraft:water_bucket");
        deck.explain(2, 1, "Right-click a moka pot with a water bucket for four portions of water. Each drink also needs a glass bottle.");
        deck.use(1, "minecraft:glass_bottle");
        deck.explain(2, 1, "Insert a glass bottle after filling from a bucket. A water bottle supplies both one portion of water and the bottle.");
        deck.use(1, "piranport_daily:coffee_grounds");
        deck.explain(2, 1, "Add grounds or tea leaves with a right-click. Capsule machines take coffee capsules exclusively.");
        deck.use(1, null);
        deck.result(1, "piranport_daily:americano");
        deck.explain(2, 1, "Right-click empty-handed after 5 seconds to collect the drink or check supplies. Sneak with an empty hand to retrieve inputs and cancel brewing.");
        scene.markAsFinished();
    }

    private static void milkKettle(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("milk_kettle", "Making condensed milk");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("piranport_daily:siphon"));
        deck.use(1, "minecraft:milk_bucket");
        deck.explain(2, 1, "Clear both outputs and add a milk bucket to a siphon. Moka pots and both pour-over kettles also work.");
        deck.use(1, "minecraft:sugar");
        deck.explain(2, 1, "Add two sugar. This recipe needs neither water nor a glass bottle.");
        deck.use(1, null);
        deck.result(1, "piranport_daily:condensed_milk");
        deck.explain(2, 1, "Right-click empty-handed to collect two portions of condensed milk and your empty bucket.");
        scene.markAsFinished();
    }

    private static void leafLayers(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("leaf_layers", "Layering seasonal leaf piles");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("minecraft:dirt"));
        var pile = block("piranport_daily:chorus_tree_leaf_pile");
        deck.place(2, 2, pile);
        deck.explain(2, 1, "Place leaves on solid ground. Removing the support breaks the pile.");
        deck.use(2, "piranport_daily:chorus_tree_leaf_pile");
        if (pile.getBlock().getStateDefinition().getProperty("layers") instanceof IntegerProperty layers) {
            deck.change(2, 2, pile.setValue(layers, 2));
            deck.change(2, 2, pile.setValue(layers, 3));
        }
        deck.explain(2, 2, "Right-click with matching leaves to build up to three layers. Piles change appearance with the seasons.");
        scene.markAsFinished();
    }
}
