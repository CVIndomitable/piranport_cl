package com.piranport.block;

import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import java.util.function.Supplier;

/** 4阶段作物方块 (age 0-3)。用于番茄、大豆、辣椒、洋葱。 */
public class FourStageCropBlock extends PortCropBlock {
    public static final IntegerProperty AGE = BlockStateProperties.AGE_3;

    public FourStageCropBlock(BlockBehaviour.Properties props, Supplier<? extends ItemLike> seedSupplier) {
        super(props, seedSupplier);
    }

    @Override
    public IntegerProperty getAgeProperty() {
        return AGE;
    }

    @Override
    public int getMaxAge() {
        return 3;
    }
}
