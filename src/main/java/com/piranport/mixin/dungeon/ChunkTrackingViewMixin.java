package com.piranport.mixin.dungeon;

import com.piranport.dungeon.instance.NodeChunkTrackingView;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

@Mixin(ChunkTrackingView.class)
interface ChunkTrackingViewMixin {
    @Inject(method = "difference", at = @At("HEAD"), cancellable = true)
    private static void piranport$diffNodeViews(ChunkTrackingView oldView, ChunkTrackingView newView,
                                                Consumer<ChunkPos> add, Consumer<ChunkPos> drop, CallbackInfo ci) {
        if (!(oldView instanceof NodeChunkTrackingView) && !(newView instanceof NodeChunkTrackingView)) return;
        oldView.forEach(pos -> {
            if (!newView.contains(pos)) drop.accept(pos);
        });
        newView.forEach(pos -> {
            if (!oldView.contains(pos)) add.accept(pos);
        });
        ci.cancel();
    }
}
