package com.piranport.client;

import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import static com.piranport.client.HarborLifeScenes.Deck;
import static com.piranport.client.HarborLifeScenes.block;
import static com.piranport.client.PonderActions.Layout.*;
import static com.piranport.client.PonderActions.recipe;
import static com.piranport.client.PonderActions.stack;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;

final class HarborAddonScenes {
    private HarborAddonScenes() {}
    private static final String COFFEE = "piranport_coffee:";
    private static final String TREES = "piranport_resources:";

    static void add(PortScenes.SceneList scenes) {
        if (BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse(COFFEE + "coffee_crop"))) {
            scenes.add(PortChapter.COFFEE, "deck5", HarborAddonScenes::beanFarming,
                    "piranport_coffee:raw_coffee_beans", "piranport_coffee:roasted_coffee_beans");
            scenes.add(PortChapter.COFFEE, "deck5", HarborAddonScenes::roastLevels,
                    "piranport_coffee:raw_coffee_beans", "piranport_coffee:roasted_coffee_beans", "piranport_coffee:dark_roasted_coffee_beans",
                    "piranport_coffee:grinder");
            scenes.add(PortChapter.COFFEE, "deck5", HarborAddonScenes::coffeeCapsules,
                    "piranport_coffee:coffee_capsule", "piranport_coffee:capsule_machine", "piranport_coffee:coffee_grounds",
                    "piranport_coffee:dark_grounds", "piranport_coffee:espresso");
            scenes.add(PortChapter.COFFEE, "deck5", HarborAddonScenes::coffeeStyles,
                    "piranport_coffee:automatic_italian", "piranport_coffee:semi_automatic_italian", "piranport_coffee:moka",
                    "piranport_coffee:siphon", "piranport_coffee:automatic_american", "piranport_coffee:gooseneck_kettle",
                    "piranport_coffee:crane_kettle", "piranport_coffee:americano", "piranport_coffee:espresso",
                    "piranport_coffee:pour_over");
            scenes.add(PortChapter.COFFEE, "deck5", HarborAddonScenes::espressoMix,
                    "piranport_coffee:espresso", "piranport_coffee:double_espresso", "piranport_coffee:americano");
            scenes.add(PortChapter.COFFEE, "deck5", HarborAddonScenes::milkTeaMix,
                    "piranport_coffee:black_tea", "piranport_coffee:concentrated_black_tea", "piranport_coffee:brown_sugar",
                    "piranport_coffee:condensed_milk", "piranport_coffee:perseus_milk_tea", "piranport_coffee:automatic_italian");
            scenes.add(PortChapter.COFFEE, "deck5", HarborAddonScenes::coffeeReservoir,
                    "piranport_coffee:semi_automatic_italian", "piranport_coffee:automatic_italian", "piranport_coffee:automatic_american");
        }
        if (BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse(TREES + "chorus_tree_sapling"))) {
            scenes.add(PortChapter.RESOURCES, "deck5", HarborAddonScenes::resourceCanopy,
                    "piranport_resources:chorus_tree_sapling", "piranport_resources:chorus_tree_log", "piranport_resources:chorus_tree_leaves",
                    "piranport_resources:slime_tree_sapling", "piranport_resources:slime_tree_log", "piranport_resources:slime_tree_leaves",
                    "piranport_resources:lava_slime_tree_sapling", "piranport_resources:lava_slime_tree_log", "piranport_resources:lava_slime_tree_leaves");
            scenes.add(PortChapter.RESOURCES, "deck5", HarborAddonScenes::resourceHarvest,
                    "piranport_resources:chorus_tree_leaves", "piranport_resources:chorus_tree_sapling", "piranport_resources:slime_tree_leaves",
                    "piranport_resources:slime_tree_sapling", "piranport_resources:lava_slime_tree_leaves", "piranport_resources:lava_slime_tree_sapling");
            scenes.add(PortChapter.RESOURCES, "deck5", HarborAddonScenes::resourceSeasons,
                    "piranport_resources:chorus_tree_leaves", "piranport_resources:chorus_tree_leaf_pile", "piranport_resources:slime_tree_leaves",
                    "piranport_resources:slime_tree_leaf_pile", "piranport_resources:lava_slime_tree_leaves", "piranport_resources:lava_slime_tree_leaf_pile");
        }
    }

    private static void beanFarming(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("bean_farming", "Your first coffee crop");
        Deck deck = Deck.open(scene, util);
        deck.place(3, 1, block("minecraft:composter"));
        trade(scene, "raw_coffee_beans", 2);
        deck.explain(3, 1, "An adult farmer sells two raw beans for one emerald.");
        deck.place(2, 1, block("minecraft:farmland").setValue(MOISTURE, 7));
        deck.use(1, COFFEE + "raw_coffee_beans");
        deck.grow(COFFEE + "coffee_crop", AGE_7);
        deck.explain(2, 2, "Plant a raw bean on farmland and let the crop ripen.");
        deck.breakBlock(2, 2);
        deck.result(1, COFFEE + "raw_coffee_beans");
        deck.use(1, COFFEE + "raw_coffee_beans");
        deck.change(2, 2, block(COFFEE + "coffee_crop"));
        deck.explain(2, 1, "Replant a raw bean and roast the rest.");
        scene.markAsFinished();
    }

    private static void roastLevels(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("roast_levels", "When to stop roasting");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("minecraft:furnace").setValue(LIT, true));
        recipe(scene, SINGLE, "piranport_coffee:roasted_coffee_beans", 1, "piranport_coffee:raw_coffee_beans");
        deck.explain(2, 1, "Roast once for beans ready to grind.");
        recipe(scene, SINGLE, "piranport_coffee:dark_roasted_coffee_beans", 1, "piranport_coffee:roasted_coffee_beans");
        deck.explain(2, 1, "Roast again for dark beans to grind into dark grounds.");
        recipe(scene, SINGLE, "minecraft:charcoal", 1, "piranport_coffee:dark_roasted_coffee_beans");
        deck.result(1, "minecraft:charcoal");
        deck.explain(2, 1, "A third pass turns the beans into charcoal.");
        scene.markAsFinished();
    }

    private static void coffeeCapsules(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("coffee_capsules", "Brewing with capsules");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("minecraft:crafting_table"));
        recipe(scene, CRAFT, "piranport_coffee:coffee_capsule", 1, "minecraft:paper", "piranport_coffee:coffee_grounds");
        deck.explain(2, 1, "Wrap regular or dark grounds in paper.");
        deck.change(2, 1, block("piranport_coffee:capsule_machine"));
        waterBottle(scene);
        deck.explain(2, 1, "A water bottle provides both water and a bottle.");
        brew(deck, "coffee_capsule", "espresso");
        scene.idle(55);
        deck.use(1, null);
        deck.result(1, COFFEE + "espresso");
        deck.explain(2, 1, "Insert a capsule instead of loose grounds. Collect the espresso with an empty hand.");
        scene.markAsFinished();
    }

    private static void coffeeStyles(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("coffee_styles", "One grind, three brews");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block(COFFEE + "automatic_italian"));
        waterBottle(scene);
        scene.idle(30);
        brew(deck, "coffee_grounds", "espresso");
        deck.explain(2, 1, "Supply water and a bottle. Italian machines make espresso.");
        deck.change(2, 1, block(COFFEE + "moka"));
        waterBottle(scene);
        scene.idle(30);
        brew(deck, "coffee_grounds", "americano");
        deck.explain(2, 1, "A moka pot or siphon makes an Americano.");
        deck.change(2, 1, block(COFFEE + "gooseneck_kettle"));
        waterBottle(scene);
        scene.idle(30);
        brew(deck, "coffee_grounds", "pour_over");
        deck.explain(2, 1, "Either kettle makes pour-over coffee.");
        scene.markAsFinished();
    }

    private static void espressoMix(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("espresso_mix", "Combining and splitting espresso");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("minecraft:crafting_table"));
        recipe(scene, CRAFT, stack(COFFEE + "double_espresso"), stack("minecraft:glass_bottle"),
                COFFEE + "espresso", COFFEE + "espresso");
        deck.explain(2, 1, "Combine two espressos into a double shot and recover one empty bottle.");
        recipe(scene, CRAFT, "piranport_coffee:espresso", 2, "piranport_coffee:double_espresso", "minecraft:glass_bottle");
        deck.explain(2, 1, "Add an empty bottle to split a double shot into two espressos.");
        recipe(scene, CRAFT, "piranport_coffee:americano", 2, "piranport_coffee:double_espresso", "minecraft:potion");
        deck.explain(2, 1, "Use a water bottle instead for two Americanos.");
        recipe(scene, CRAFT, stack(COFFEE + "americano"), stack("minecraft:glass_bottle"),
                COFFEE + "espresso", "minecraft:potion");
        deck.explain(2, 1, "One espresso and water give one Americano and an empty bottle.");
        scene.markAsFinished();
    }

    private static void milkTeaMix(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("milk_tea_mix", "Making Perseus milk tea");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("minecraft:composter"));
        trade(scene, "black_tea", 4);
        deck.explain(2, 1, "A level-two or higher farmer sells four black teas for one emerald.");
        deck.change(2, 1, block("piranport_coffee:automatic_italian"));
        waterBottle(scene);
        scene.idle(30);
        brew(deck, "black_tea", "concentrated_black_tea");
        deck.explain(2, 1, "Brew black tea with a water bottle in an Italian machine for concentrated black tea.");
        deck.change(2, 1, block("minecraft:furnace").setValue(LIT, true));
        recipe(scene, SINGLE, "piranport_coffee:brown_sugar", 1, "minecraft:sugar");
        deck.explain(2, 1, "Smelt sugar into brown sugar.");
        deck.change(2, 1, block("minecraft:crafting_table"));
        recipe(scene, CRAFT, "piranport_coffee:perseus_milk_tea", 1, "piranport_coffee:concentrated_black_tea", "piranport_coffee:condensed_milk", "piranport_coffee:brown_sugar");
        deck.explain(2, 1, "Craft concentrated black tea with condensed milk and brown sugar.");
        scene.markAsFinished();
    }

    private static void coffeeReservoir(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("coffee_reservoir", "Supplying water from a pool");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("piranport_coffee:automatic_american"));
        deck.place(1, 1, block("minecraft:water"));
        deck.explain(1, 1, "The automatic American and both Italian machines can draw from a pool. One source is not enough.");
        for (int z : new int[]{1, 3}) {
            var pos = new BlockPos(1, 1, z);
            scene.world().setBlock(pos, block("minecraft:water"), false);
            scene.world().showSection(util.select().position(pos), Direction.DOWN);
            scene.idle(16);
        }
        deck.explain(1, 1, "Give the source touching the machine two horizontal source neighbors.");
        deck.use(1, "minecraft:glass_bottle");
        scene.idle(50);
        brew(deck, "coffee_grounds", "americano");
        deck.explain(2, 1, "When the tank runs dry, the machine draws from the pool. Add a bottle and ingredients.");
        scene.markAsFinished();
    }

    private static void resourceCanopy(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("resource_canopy", "Growing a resource tree");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block("minecraft:dirt"));
        deck.use(1, TREES + "slime_tree_sapling");
        deck.place(2, 2, block(TREES + "slime_tree_sapling"));
        deck.explain(2, 2, "Plant a slime tree sapling on dirt. Leave room for the canopy.");
        deck.use(2, "minecraft:bone_meal");
        deck.change(2, 2, block(TREES + "slime_tree_log"));
        deck.place(2, 3, block(TREES + "slime_tree_log"));
        for (int x = 1; x <= 3; x++) deck.place(x, 4, block(TREES + "slime_tree_leaves"));
        deck.explain(2, 3, "Bone meal can speed up growth. Look for resources in the leaves.");
        deck.breakBlock(1, 4);
        deck.result(3, "minecraft:slime_ball");
        deck.explain(2, 3, "Slime tree leaves can drop slimeballs. Save saplings to grow another tree.");
        scene.markAsFinished();
    }

    private static void resourceHarvest(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("resource_harvest", "Three leaves, three possible drops");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block(TREES + "chorus_tree_log"));
        deck.place(2, 2, block(TREES + "chorus_tree_leaves"));
        possibleDrop(scene, "chorus_tree_leaves", "minecraft:chorus_fruit");
        deck.explain(2, 2, "Chorus tree leaves can drop chorus fruit.");
        deck.change(2, 1, block(TREES + "slime_tree_log"));
        deck.change(2, 2, block(TREES + "slime_tree_leaves"));
        possibleDrop(scene, "slime_tree_leaves", "minecraft:slime_ball");
        deck.explain(2, 2, "Slime tree leaves can drop a slimeball.");
        deck.change(2, 1, block(TREES + "lava_slime_tree_log"));
        deck.change(2, 2, block(TREES + "lava_slime_tree_leaves"));
        possibleDrop(scene, "lava_slime_tree_leaves", "minecraft:magma_cream");
        deck.explain(2, 2, "Lava slime tree leaves can drop magma cream.");
        scene.markAsFinished();
    }

    private static void resourceSeasons(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("resource_seasons", "Four seasons in the canopy");
        Deck deck = Deck.open(scene, util);
        deck.place(2, 1, block(TREES + "chorus_tree_log"));
        for (int x = 1; x <= 3; x++) deck.place(x, 2, seasonal("spring"));
        deck.explain(2, 2, "With seasonal colors enabled, natural leaves change over time.");
        for (String season : new String[]{"summer", "autumn", "winter"}) {
            for (int x = 1; x <= 3; x++) deck.change(x, 2, seasonal(season));
            scene.idle(8);
        }
        deck.explain(2, 2, "Watch summer, autumn and winter pass. Player-placed persistent leaves keep their color.");
        deck.breakBlock(1, 2);
        deck.place(1, 1, block(TREES + "chorus_tree_leaf_pile"));
        deck.explain(1, 1, "Decaying leaves can leave a pile on the ground below.");
        scene.markAsFinished();
    }

    private static void waterBottle(SceneBuilder scene) {
        scene.overlay().showControls(new Vec3(2.5, 2.1, 2.5), net.createmod.catnip.math.Pointing.DOWN, 28)
                .rightClick().withItem(stack("minecraft:potion"));
    }

    private static void brew(Deck deck, String ingredient, String drink) {
        deck.use(1, COFFEE + ingredient);
        recipe(deck.scene(), SINGLE, COFFEE + drink, 1, COFFEE + ingredient);
    }

    private static void trade(SceneBuilder scene, String product, int count) {
        var emerald = stack("minecraft:emerald");
        var goods = stack(COFFEE + product).copyWithCount(count);
        PonderActions.show(scene, 105, (g, tick) -> {
            PonderActions.slot(g, 18, 24, tick >= 30 ? emerald : ItemStack.EMPTY, 0);
            PonderActions.arrow(g, 56, 32, tick - 30);
            PonderActions.slot(g, 99, 24, tick >= 50 ? goods : ItemStack.EMPTY, 0);
            if (tick < 30) PonderActions.drag(g, emerald, 7, 41, 18, 24, tick / 29f);
        });
    }

    private static void possibleDrop(SceneBuilder scene, String leaves, String result) {
        scene.idle(36);
        scene.world().destroyBlock(new BlockPos(2, 2, 2));
        scene.world().createItemEntity(new Vec3(2.5, 2.6, 2.5), new Vec3(.09, .1, 0), stack(result));
        recipe(scene, SINGLE, result, 1, TREES + leaves);
    }

    // 只通过注册表和方块状态读取附属属性，主体单独运行时不加载附属类。
    private static BlockState seasonal(String season) {
        var state = block(TREES + "chorus_tree_leaves");
        for (var property : state.getProperties()) {
            if (property.getName().equals("season")) return withSeason(state, property, season);
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState withSeason(BlockState state,
            net.minecraft.world.level.block.state.properties.Property<T> property, String season) {
        return property.getValue(season).map(value -> state.setValue(property, value)).orElse(state);
    }
}
