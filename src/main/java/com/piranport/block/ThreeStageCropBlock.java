package com.piranport.block;

import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import java.util.function.Supplier;

/** 3阶段作物方块 (age 0-2)。用于生菜、大蒜。 */
public class ThreeStageCropBlock extends PortCropBlock {
    public static final IntegerProperty AGE = IntegerProperty.create("age", 0, 2);

    public ThreeStageCropBlock(BlockBehaviour.Properties props, Supplier<? extends ItemLike> seedSupplier) {
        super(props, seedSupplier);
    }

    @Override
    public IntegerProperty getAgeProperty() {
        return AGE;
    }

    @Override
    public int getMaxAge() {
        return 2;
    }
}
