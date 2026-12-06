package com.piranport.block;

import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.function.Supplier;

public abstract class PortCropBlock extends CropBlock {
    private final Supplier<? extends ItemLike> seedSupplier;

    protected PortCropBlock(BlockBehaviour.Properties properties, Supplier<? extends ItemLike> seedSupplier) {
        super(properties);
        this.seedSupplier = seedSupplier;
    }

    @Override
    protected ItemLike getBaseSeedId() {
        return seedSupplier.get();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        // 父类固定添加八阶段 AGE。只在注册时替换这个属性，让其他模组在父类注入的属性一起进入实际状态表。
        super.createBlockStateDefinition(new StateDefinition.Builder<Block, BlockState>(this) {
            @Override
            public StateDefinition.Builder<Block, BlockState> add(Property<?>... properties) {
                for (Property<?> property : properties) {
                    builder.add(property == CropBlock.AGE ? getAgeProperty() : property);
                }
                return this;
            }
        });
    }
}
