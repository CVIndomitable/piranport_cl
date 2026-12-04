package com.piranport.mixin.dungeon;

import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.dungeon.instance.DungeonDistanceScope;
import net.minecraft.server.level.ChunkTracker;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkTracker.class)
abstract class ChunkTrackerMixin {
    @Inject(method = "computeLevelFromNeighbor", at = @At("HEAD"), cancellable = true)
    private void piranport$stopDistanceAtNodeEdge(long from, long to, int level, CallbackInfoReturnable<Integer> cir) {
        // 只限制玩家距离及模拟。生成图仍须看到原版生成边缘区块所需的依赖。
        if (from != ChunkPos.INVALID_CHUNK_POS && this instanceof DungeonDistanceScope scope
                && scope.piranport$isNodeLimited() && DungeonNodeBoundary.tile(from) != DungeonNodeBoundary.tile(to)) {
            cir.setReturnValue(Integer.MAX_VALUE);
        }
    }
}
