package com.piranport.mixin.dungeon;

import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.dungeon.instance.DungeonDistanceScope;
import com.piranport.dungeon.instance.NodeChunkTrackingView;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
    @Shadow @Final ServerLevel level;
    @Shadow public abstract DistanceManager getDistanceManager();
    @Shadow abstract int getPlayerViewDistance(ServerPlayer player);
    @Invoker("applyChunkTrackingView")
    abstract void piranport$applyView(ServerPlayer player, ChunkTrackingView view);

    @Inject(method = "<init>", at = @At("TAIL"))
    private void piranport$limitDistances(CallbackInfo ci) {
        if (DungeonNodeBoundary.applies(level)) {
            ((DungeonDistanceScope) getDistanceManager()).piranport$limitToNode();
        }
    }

    @Inject(method = "updateChunkTracking", at = @At("HEAD"), cancellable = true)
    private void piranport$trackCurrentNode(ServerPlayer player, CallbackInfo ci) {
        if (!DungeonNodeBoundary.applies(level)) return;
        ci.cancel();
        var center = player.chunkPosition();
        var previous = player.getChunkTrackingView();
        var next = new NodeChunkTrackingView(new ChunkTrackingView.Positioned(center, getPlayerViewDistance(player)),
                DungeonNodeBoundary.playerTile(player));
        if (next.equals(previous)) return;
        if (!(previous instanceof NodeChunkTrackingView old) || !old.vanilla().center().equals(center)) {
            player.connection.send(new ClientboundSetChunkCacheCenterPacket(center.x, center.z));
        }
        piranport$applyView(player, next);
    }
}
