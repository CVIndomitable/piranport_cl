package com.piranport.dungeon.instance;

import com.piranport.dungeon.DungeonConstants;
import com.piranport.dungeon.event.DungeonEventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/** 节点格与世界原点及区块边缘对齐，负坐标同样按 512 格划分。 */
public final class DungeonNodeBoundary {
    private static final int CHUNKS_PER_SIDE = DungeonConstants.NODE_AREA_SIZE / 16;
    private static final String PLAYER_TILE = "piranportDungeonNodeTile";

    private DungeonNodeBoundary() {}

    public static boolean applies(Level level) {
        return level.dimension().equals(DungeonEventHandler.DUNGEON_DIMENSION);
    }

    public static long tile(int chunkX, int chunkZ) {
        return ChunkPos.asLong(Math.floorDiv(chunkX, CHUNKS_PER_SIDE), Math.floorDiv(chunkZ, CHUNKS_PER_SIDE));
    }

    public static long tile(BlockPos pos) {
        return tile(pos.getX() >> 4, pos.getZ() >> 4);
    }

    public static long tile(long chunkPos) {
        return tile(ChunkPos.getX(chunkPos), ChunkPos.getZ(chunkPos));
    }

    public static boolean sameNode(Entity first, Entity second) {
        return first.level() == second.level()
                && (!applies(first.level()) || tile(first.blockPosition()) == tile(second.blockPosition()));
    }

    public static void assignPlayerTile(Entity player, BlockPos destination) {
        player.getPersistentData().putLong(PLAYER_TILE, tile(destination));
    }

    public static long playerTile(Entity player) {
        var data = player.getPersistentData();
        return data.contains(PLAYER_TILE) ? data.getLong(PLAYER_TILE) : tile(player.blockPosition());
    }

    public static void clearPlayerTile(Entity player) {
        player.getPersistentData().remove(PLAYER_TILE);
    }

    public static BlockPos clampInside(BlockPos pos, long tile) {
        int minX = ChunkPos.getX(tile) * DungeonConstants.NODE_AREA_SIZE;
        int minZ = ChunkPos.getZ(tile) * DungeonConstants.NODE_AREA_SIZE;
        int x = Math.clamp(pos.getX(), minX + 1, minX + DungeonConstants.NODE_AREA_SIZE - 2);
        int z = Math.clamp(pos.getZ(), minZ + 1, minZ + DungeonConstants.NODE_AREA_SIZE - 2);
        return new BlockPos(x, pos.getY(), z);
    }
}
