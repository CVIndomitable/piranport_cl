package com.piranport.registry;

import com.piranport.PiranPort;
import com.piranport.block.BlueprintChestBlock;
import com.piranport.block.FlareLightBlock;
import com.piranport.block.ReloadFacilityBlock;
import com.piranport.block.SmokeScreenBlock;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(PiranPort.MOD_ID);

    public static final DeferredBlock<Block> DUNGEON_NODE_WALL = BLOCKS.registerSimpleBlock("dungeon_node_wall",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(-1.0F, 3600000.0F)
                    .noLootTable().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));

    public static final DeferredBlock<Block> DUNGEON_SUPPLY_COUNTER = BLOCKS.registerSimpleBlock("dungeon_supply_counter",
            counterProperties(MapColor.COLOR_GREEN, SoundType.WOOD));
    public static final DeferredBlock<Block> DUNGEON_TOLL_COUNTER = BLOCKS.registerSimpleBlock("dungeon_toll_counter",
            counterProperties(MapColor.COLOR_YELLOW, SoundType.METAL));

    private static BlockBehaviour.Properties counterProperties(MapColor color, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(color).sound(sound).strength(-1.0F, 3600000.0F)
                .noLootTable().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK);
    }

    public static final DeferredBlock<Block> BAUXITE_ORE = BLOCKS.register("bauxite_ore",
            () -> new DropExperienceBlock(UniformInt.of(1, 3),
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.STONE)
                            .strength(3.0f, 3.0f)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.STONE)));

    public static final DeferredBlock<Block> ALUMINUM_BLOCK = BLOCKS.registerSimpleBlock("aluminum_block",
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(5.0f, 6.0f)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.METAL));

    public static final DeferredBlock<Block> FLEET_STATION = BLOCKS.registerSimpleBlock("fleet_station",
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f, 6).sound(SoundType.METAL));

    // ===== Reload Facility =====
    public static final DeferredBlock<ReloadFacilityBlock> RELOAD_FACILITY =
            BLOCKS.register("reload_facility", () -> new ReloadFacilityBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(3.5f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)
                            .noOcclusion()));

    // ===== Ammo Workbench =====
    public static final DeferredBlock<com.piranport.block.AmmoWorkbenchBlock> AMMO_WORKBENCH =
            BLOCKS.register("ammo_workbench", () -> new com.piranport.block.AmmoWorkbenchBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(3.5f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)
                            .noOcclusion()));

    // ===== Weapon Workbench =====
    public static final DeferredBlock<com.piranport.block.WeaponWorkbenchBlock> WEAPON_WORKBENCH =
            BLOCKS.register("weapon_workbench", () -> new com.piranport.block.WeaponWorkbenchBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(3.5f, 6.0f)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)
                            .noOcclusion()));

    public static final DeferredBlock<BlueprintChestBlock> BLUEPRINT_CHEST =
            BLOCKS.register("blueprint_chest", () -> new BlueprintChestBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.WOOD)
                            .strength(2.5f, 4.0f)
                            .sound(SoundType.WOOD)
                            .noOcclusion()));

    // ===== Smoke Screen =====
    public static final DeferredBlock<SmokeScreenBlock> SMOKE_SCREEN =
            BLOCKS.register("smoke_screen", () -> new SmokeScreenBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_GRAY)
                            .strength(-1.0f, 3600000.0f)
                            .sound(SoundType.WOOL)
                            .noOcclusion()
                            .noCollission()
                            .noLootTable()
                            .isViewBlocking((s, g, p) -> true)
                            .isSuffocating((s, g, p) -> false)
                            .isRedstoneConductor((s, g, p) -> false)));

    // ===== Flare Light =====
    public static final DeferredBlock<FlareLightBlock> FLARE_LIGHT =
            BLOCKS.register("flare_light", () -> new FlareLightBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.NONE)
                            .noOcclusion()
                            .noLootTable()
                            .replaceable()
                            .lightLevel(state -> 14)
                            .sound(SoundType.WOOL)
                            .instabreak()));

    // ===== Abyssal Spawner (v0.0.11) =====
    public static final DeferredBlock<com.piranport.block.AbyssalSpawnerBlock> ABYSSAL_SPAWNER =
            BLOCKS.register("abyssal_spawner",
                    () -> new com.piranport.block.AbyssalSpawnerBlock(
                            BlockBehaviour.Properties.of()
                                    .mapColor(MapColor.DEEPSLATE)
                                    .strength(-1.0f, 3600000.0f)
                                    .noLootTable()
                                    .noOcclusion()));

    // ===== 副本奖励与制造材料 =====
    public static final DeferredBlock<com.piranport.block.ConfidentialCargoBlock> CONFIDENTIAL_CARGO =
            BLOCKS.register("confidential_cargo",
                    () -> new com.piranport.block.ConfidentialCargoBlock());

    public static final DeferredBlock<com.piranport.block.ModelDebugBlock> MODEL_DEBUG =
            BLOCKS.register("model_debug",
                    () -> new com.piranport.block.ModelDebugBlock());

    // ===== Dungeon System (v0.0.8) =====
    public static final DeferredBlock<com.piranport.dungeon.block.DungeonLecternBlock> DUNGEON_LECTERN =
            BLOCKS.register("dungeon_lectern",
                    () -> new com.piranport.dungeon.block.DungeonLecternBlock(
                            BlockBehaviour.Properties.of()
                                    .mapColor(MapColor.DEEPSLATE)
                                    .strength(5.0f, 1200.0f)
                                    .sound(SoundType.DEEPSLATE)
                                    .noOcclusion()));

    // ===== Dungeon Portal System =====
    public static final DeferredBlock<com.piranport.dungeon.block.DungeonPortalBlock> DUNGEON_PORTAL =
            BLOCKS.register("dungeon_portal",
                    () -> new com.piranport.dungeon.block.DungeonPortalBlock(
                            BlockBehaviour.Properties.of()
                                    .mapColor(MapColor.DEEPSLATE)
                                    .strength(5.0f, 1200.0f)
                                    .sound(SoundType.DEEPSLATE)
                                    .noOcclusion()));

    /** 副本记录点隐形触发方块；仅由副本生成器放置，不提供生存物品。 */
    public static final DeferredBlock<com.piranport.dungeon.block.DungeonCheckpointBlock> DUNGEON_CHECKPOINT =
            BLOCKS.register("dungeon_checkpoint",
                    () -> new com.piranport.dungeon.block.DungeonCheckpointBlock(
                            BlockBehaviour.Properties.of().noOcclusion().noCollission().strength(-1.0f, 3600000.0f)));
}
