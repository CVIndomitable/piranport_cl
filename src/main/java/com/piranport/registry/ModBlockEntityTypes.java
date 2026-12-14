package com.piranport.registry;

import com.piranport.PiranPort;
import com.piranport.block.entity.AbyssalSpawnerBlockEntity;
import com.piranport.block.entity.AmmoWorkbenchBlockEntity;
import com.piranport.block.entity.BlueprintChestBlockEntity;
import com.piranport.block.entity.CookingPotBlockEntity;
import com.piranport.block.entity.CuttingBoardBlockEntity;
import com.piranport.block.entity.PlaceableFoodBlockEntity;
import com.piranport.block.entity.ReloadFacilityBlockEntity;
import com.piranport.block.entity.SmokeScreenBlockEntity;
import com.piranport.block.entity.StoneMillBlockEntity;
import com.piranport.block.entity.StoveBlockEntity;
import com.piranport.block.entity.WeaponWorkbenchBlockEntity;
import com.piranport.block.entity.YubariWaterBucketBlockEntity;
import com.piranport.dungeon.block.entity.DungeonPortalBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModBlockEntityTypes {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, PiranPort.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StoneMillBlockEntity>> STONE_MILL =
            BLOCK_ENTITY_TYPES.register("stone_mill", () ->
                    BlockEntityType.Builder.of(StoneMillBlockEntity::new, ModBlocks.STONE_MILL.get())
                            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CuttingBoardBlockEntity>> CUTTING_BOARD =
            BLOCK_ENTITY_TYPES.register("cutting_board", () ->
                    BlockEntityType.Builder.of(CuttingBoardBlockEntity::new, ModBlocks.CUTTING_BOARD.get())
                            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CookingPotBlockEntity>> COOKING_POT =
            BLOCK_ENTITY_TYPES.register("cooking_pot", () ->
                    BlockEntityType.Builder.of(CookingPotBlockEntity::new, ModBlocks.COOKING_POT.get())
                            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StoveBlockEntity>> STOVE =
            BLOCK_ENTITY_TYPES.register("stove", () ->
                    BlockEntityType.Builder.of(StoveBlockEntity::new, ModBlocks.STOVE.get())
                            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReloadFacilityBlockEntity>> RELOAD_FACILITY =
            BLOCK_ENTITY_TYPES.register("reload_facility", () ->
                    BlockEntityType.Builder.of(ReloadFacilityBlockEntity::new, ModBlocks.RELOAD_FACILITY.get())
                            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<YubariWaterBucketBlockEntity>> YUBARI_WATER_BUCKET =
            BLOCK_ENTITY_TYPES.register("yubari_water_bucket", () ->
                    BlockEntityType.Builder.of(YubariWaterBucketBlockEntity::new, ModBlocks.YUBARI_WATER_BUCKET.get())
                            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.piranport.block.entity.AmmoWorkbenchBlockEntity>> AMMO_WORKBENCH =
            BLOCK_ENTITY_TYPES.register("ammo_workbench", () ->
                    BlockEntityType.Builder.of(com.piranport.block.entity.AmmoWorkbenchBlockEntity::new,
                            ModBlocks.AMMO_WORKBENCH.get())
                            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.piranport.block.entity.WeaponWorkbenchBlockEntity>> WEAPON_WORKBENCH =
            BLOCK_ENTITY_TYPES.register("weapon_workbench", () ->
                    BlockEntityType.Builder.of(com.piranport.block.entity.WeaponWorkbenchBlockEntity::new,
                            ModBlocks.WEAPON_WORKBENCH.get())
                            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlueprintChestBlockEntity>> BLUEPRINT_CHEST =
            BLOCK_ENTITY_TYPES.register("blueprint_chest", () ->
                    BlockEntityType.Builder.of(BlueprintChestBlockEntity::new,
                            ModBlocks.BLUEPRINT_CHEST.get())
                            .build(null));

    // Abyssal Spawner (v0.0.11)
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.piranport.block.entity.AbyssalSpawnerBlockEntity>> ABYSSAL_SPAWNER =
            BLOCK_ENTITY_TYPES.register("abyssal_spawner", () ->
                    BlockEntityType.Builder.of(com.piranport.block.entity.AbyssalSpawnerBlockEntity::new,
                            ModBlocks.ABYSSAL_SPAWNER.get())
                            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.piranport.block.entity.ModelDebugBlockEntity>> MODEL_DEBUG =
            BLOCK_ENTITY_TYPES.register("model_debug", () ->
                    BlockEntityType.Builder.of(com.piranport.block.entity.ModelDebugBlockEntity::new,
                            ModBlocks.MODEL_DEBUG.get())
                            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PlaceableFoodBlockEntity>> PLACEABLE_FOOD =
            BLOCK_ENTITY_TYPES.register("placeable_food", () ->
                    BlockEntityType.Builder.of(PlaceableFoodBlockEntity::new,
                            ModBlocks.SCONE.get(),
                            ModBlocks.SALTED_EGG_TOFU.get(),
                            ModBlocks.PASTA.get(),
                            ModBlocks.COOKED_RICE.get(),
                            ModBlocks.DOUBLE_SHELL_AMERICAN_BURGER.get(),
                            ModBlocks.NEW_RYE_BREAD.get(),
                            ModBlocks.RYE_BREAD.get(),
                            ModBlocks.SOBA_NOODLE.get(),
                            ModBlocks.THURINGER_ROSTBRATWURST.get(),
                            ModBlocks.TRIPLE_SHELL_AMERICAN_BURGER.get(),
                            ModBlocks.TAPTAP_ICE_CREAM.get(),
                            ModBlocks.HE_WEI_DAO.get(),
                            ModBlocks.PLATED_ROYAL_NAVAL_SALTED_BEEF.get(),
                            ModBlocks.EGG_SANDWICH.get(),
                            ModBlocks.BACON_SANDWICH.get(),
                            ModBlocks.SALAMI_PIZZA_PIECES.get(),
                            ModBlocks.BOLOGNESE_LINGUINE_RECIPE.get(),
                            ModBlocks.PLATE_FOOD.get(),
                            ModBlocks.BOWL_FOOD.get(),
                            ModBlocks.CAKE_FOOD.get(),
                            ModBlocks.TOAST_BREAD.get(),
                            ModBlocks.TORPEDO_JUICE.get(),
                            ModBlocks.SURSTROMMING.get(),
                            ModBlocks.NAVAL_BAKED_BEANS.get(),
                            ModBlocks.MACARON.get(),
                            ModBlocks.MUSSOLINIS_OO.get(),
                            ModBlocks.SALAMI_PIZZA.get(),
                            ModBlocks.BOUILLABAISSE.get(),
                            ModBlocks.BORSCHT.get(),
                            ModBlocks.BLACK_FOREST_GATEAU.get(),
                            ModBlocks.WEISSWURST_MIT_DER_BAGEL.get(),
                            ModBlocks.THURINGER_ROSTBRATWURST_UND_BIER.get(),
                            ModBlocks.APPLE_PIE.get(),
                            ModBlocks.FRIED_FISH_AND_CHIPS.get(),
                            ModBlocks.NAVAL_CURRY.get(),
                            ModBlocks.MAPO_TOFU.get(),
                            ModBlocks.STARGAZY_PIE.get(),
                            ModBlocks.ROYAL_NAVAL_SALTED_BEEF.get(),
                            ModBlocks.YOKAN.get(),
                            ModBlocks.TEMPURA.get(),
                            ModBlocks.LATIAO.get(),
                            ModBlocks.ASSORTED_CHAR_SIU_FRIED_RICE.get(),
                            ModBlocks.DELUXE_BAOZI.get(),
                            ModBlocks.BEET_BLOSSOM.get(),
                            ModBlocks.SALTY_BEAN_CURD.get(),
                            ModBlocks.AMERICAN_BURGER.get(),
                            ModBlocks.BLACK_TEA_SANDWICH.get(),
                            ModBlocks.SCHWEINSHAXE.get(),
                            ModBlocks.CHICKEN_TATSUTA.get(),
                            ModBlocks.TANGYUAN.get(),
                            ModBlocks.EGGS_BENEDICT.get(),
                            ModBlocks.BLACK_TEA_SCONE.get(),
                            ModBlocks.FRIED_FISH_MISO_SOUP.get(),
                            ModBlocks.HOTDOG.get(),
                            ModBlocks.TARTE_TATIN.get(),
                            ModBlocks.TEMPURA_SOBA_NOODLE.get(),
                            ModBlocks.YORKSHIRE_PUDDING.get(),
                            ModBlocks.BARBECUE.get(),
                            ModBlocks.DONGPO_PORK.get(),
                            ModBlocks.VENICE_CUTTLEFISH_NOODLES.get(),
                            ModBlocks.PEA_SOUP_WITH_RYE_BREAD.get(),
                            ModBlocks.RUSSIAN_DUMPLING.get(),
                            ModBlocks.OKROSHKA.get())
                            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SmokeScreenBlockEntity>> SMOKE_SCREEN =
            BLOCK_ENTITY_TYPES.register("smoke_screen", () ->
                    BlockEntityType.Builder.of(
                            SmokeScreenBlockEntity::new,
                            ModBlocks.SMOKE_SCREEN.get()
                    ).build(null));

    // 副本讲台（整合版 §2.2：钥匙插在讲台上，BE 持有）
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.piranport.dungeon.block.DungeonLecternBlockEntity>> DUNGEON_LECTERN =
            BLOCK_ENTITY_TYPES.register("dungeon_lectern", () ->
                    BlockEntityType.Builder.of(
                            com.piranport.dungeon.block.DungeonLecternBlockEntity::new,
                            ModBlocks.DUNGEON_LECTERN.get()
                    ).build(null));

    // 副本传送门（多方块结构）
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DungeonPortalBlockEntity>> DUNGEON_PORTAL =
            BLOCK_ENTITY_TYPES.register("dungeon_portal", () ->
                    BlockEntityType.Builder.of(
                            DungeonPortalBlockEntity::new,
                            ModBlocks.DUNGEON_PORTAL.get()
                    ).build(null));
}
