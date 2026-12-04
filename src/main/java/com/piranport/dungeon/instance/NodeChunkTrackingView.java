package com.piranport.dungeon.instance;

import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;

import java.util.function.Consumer;

public record NodeChunkTrackingView(ChunkTrackingView.Positioned vanilla, long tile) implements ChunkTrackingView {
    @Override
    public boolean contains(int x, int z, boolean includeOuterChunksAdjacentToViewBorder) {
        return DungeonNodeBoundary.tile(x, z) == tile && vanilla.contains(x, z, includeOuterChunksAdjacentToViewBorder);
    }

    @Override
    public void forEach(Consumer<ChunkPos> action) {
        vanilla.forEach(pos -> {
            if (DungeonNodeBoundary.tile(pos.x, pos.z) == tile) action.accept(pos);
        });
    }
}
