package com.piranport.mixin.dungeon;

import com.piranport.dungeon.instance.DungeonNodeBoundary;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection")
abstract class NodeRenderSectionMixin {
    @Inject(method = "doesChunkExistAt", at = @At("HEAD"), cancellable = true)
    private void piranport$ignoreMissingAdjacentNodeChunk(BlockPos neighbor,
                                                          CallbackInfoReturnable<Boolean> cir) {
        Level level = Minecraft.getInstance().level;
        if (level != null && DungeonNodeBoundary.applies(level)
                && DungeonNodeBoundary.tile(getOrigin()) != DungeonNodeBoundary.tile(neighbor)) {
            cir.setReturnValue(true);
        }
    }

    @org.spongepowered.asm.mixin.Shadow
    public abstract BlockPos getOrigin();
}
