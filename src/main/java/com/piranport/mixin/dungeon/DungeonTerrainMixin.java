package com.piranport.mixin.dungeon;

import com.piranport.dungeon.instance.DungeonNodeBoundary;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 地形管线直接生成区块。运行时拒绝环境改图，并在原版产生掉落之前拦截破坏。 */
@Mixin(Level.class)
abstract class DungeonTerrainMixin {
    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("HEAD"), cancellable = true)
    private void piranport$protect(BlockPos pos, BlockState state, int flags, int depth, CallbackInfoReturnable<Boolean> result) {
        Level level = (Level) (Object) this;
        if (!level.isClientSide && DungeonNodeBoundary.applies(level)) result.setReturnValue(false);
    }

    @Inject(method = "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z",
            at = @At("HEAD"), cancellable = true)
    private void piranport$preventDrops(BlockPos pos, boolean drops, Entity source, int depth, CallbackInfoReturnable<Boolean> result) {
        Level level = (Level) (Object) this;
        if (!level.isClientSide && DungeonNodeBoundary.applies(level)) result.setReturnValue(false);
    }
}
