package com.piranport.item;

import com.piranport.block.PlaceableFoodBlock;
import com.piranport.block.entity.PlaceableFoodBlockEntity;
import com.piranport.component.PlaceableInfo;
import com.piranport.registry.ModBlocks;
import com.piranport.registry.ModDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.entity.player.Player;

public class ModFoodItem extends Item {
    public ModFoodItem(Properties props) {
        super(props);
    }

    public static PlaceableFoodBlock resolvePlacedBlock(ResourceLocation foodId, PlaceableInfo info) {
        // 专属食物方块优先，其余菜品按容器类型摆放。
        if (BuiltInRegistries.BLOCK.get(foodId) instanceof PlaceableFoodBlock dedicated) {
            return dedicated;
        }
        return switch (info.containerType()) {
            case "bowl" -> ModBlocks.BOWL_FOOD.get();
            case "cake" -> ModBlocks.CAKE_FOOD.get();
            default -> ModBlocks.PLATE_FOOD.get();
        };
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        Level level = ctx.getLevel();
        if (player != null && player.isShiftKeyDown() && ctx.getClickedFace() == Direction.UP) {
            ItemStack held = ctx.getItemInHand();
            PlaceableInfo info = held.get(ModDataComponents.PLACEABLE_INFO.get());
            if (info != null) {
                BlockPos target = ctx.getClickedPos().above();
                if (level.getBlockState(target).canBeReplaced()) {
                    if (!level.isClientSide) {
                        ResourceLocation id = BuiltInRegistries.ITEM.getKey(held.getItem());
                        PlaceableFoodBlock block = resolvePlacedBlock(id, info);
                        level.setBlockAndUpdate(target, block.defaultBlockState());
                        BlockEntity be = level.getBlockEntity(target);
                        if (be instanceof PlaceableFoodBlockEntity foodBE) {
                            // 依据：策划决策/食物/09-食物方块饱食度加成.md
                            // 物品 PlaceableInfo.bonusMultiplier 可覆盖默认 1.5x
                            foodBE.initialize(id, info.servings(), info.bonusMultiplier());
                            foodBE.applyPlaceableInfo(info);
                            foodBE.setChanged();
                            level.sendBlockUpdated(target, block.defaultBlockState(), block.defaultBlockState(), 3);
                        }
                        if (!player.isCreative()) {
                            held.shrink(1);
                        }
                    }
                    return InteractionResult.sidedSuccess(level.isClientSide);
                }
            }
        }
        return InteractionResult.PASS;
    }
}
