package com.piranport.dungeon.instance;

import com.piranport.dungeon.DungeonConstants;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.StageData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.world.level.ChunkPos;

import java.util.*;

/** 一个节点的租约和封存清单。场地号就是 512 格网格的坐标，旧号只用于定位旧锚点。 */
final class NodeArena {
    final String layout;
    long tile, epoch;
    boolean leased, pinned;
    int idleSeconds;
    final Map<UUID, CompoundTag> parked = new LinkedHashMap<>();
    final Map<UUID, CompoundTag> unloaded = new LinkedHashMap<>();
    final TerrainGenerationState terrain = new TerrainGenerationState();

    NodeArena(String layout, long tile) {
        this.layout = layout;
        this.tile = tile;
    }

    // 只按静态地形、站房、群系和固定箱位置分池。关卡、怪物和奖励均不参与复用判定。
    static String layout(StageData stage, NodeData node) {
        String room = switch (node.type()) {
            case COST -> "F";
            case RESOURCE -> "R";
            default -> "sea";
        };
        boolean abyss = "chapter_6".equals(stage.chapter()) || "chapter_7".equals(stage.chapter());
        String crate = "D".equals(node.nodeId()) && Set.of("6-2", "6-4").contains(stage.stageId())
                ? stage.stageId() : "-";
        return "v1/" + node.terrainType() + "/" + room + "/" + abyss + "/" + crate;
    }

    static BlockPos center(long tile) {
        int size = DungeonConstants.NODE_AREA_SIZE;
        return new BlockPos(ChunkPos.getX(tile) * size + size / 2, DungeonConstants.SPAWN_Y,
                ChunkPos.getZ(tile) * size + size / 2);
    }

    CompoundTag save(String node) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Node", node);
        tag.putString("Layout", layout);
        tag.putLong("Tile", tile);
        tag.putLong("Epoch", epoch);
        tag.putBoolean("Leased", leased);
        tag.putBoolean("Pinned", pinned);
        tag.put("Parked", list(parked));
        tag.put("Unloaded", list(unloaded));
        return tag;
    }

    private static ListTag list(Map<UUID, CompoundTag> states) {
        ListTag result = new ListTag();
        states.values().forEach(state -> result.add(state.copy()));
        return result;
    }

    static NodeArena load(CompoundTag tag) {
        var arena = new NodeArena(tag.getString("Layout"), tag.getLong("Tile"));
        arena.epoch = tag.getLong("Epoch");
        arena.leased = tag.getBoolean("Leased");
        arena.pinned = tag.getBoolean("Pinned");
        read(tag, "Parked", arena.parked);
        read(tag, "Unloaded", arena.unloaded);
        if (!Collections.disjoint(arena.parked.keySet(), arena.unloaded.keySet()))
            throw new IllegalArgumentException("节点实体同时处于封存和卸载状态");
        return arena;
    }

    static void read(CompoundTag tag, String key, Map<UUID, CompoundTag> states) {
        for (var raw : tag.getList(key, Tag.TAG_COMPOUND)) {
            var state = (CompoundTag) raw;
            if (states.put(state.getUUID("UUID"), state.copy()) != null)
                throw new IllegalArgumentException("节点实体重复");
        }
    }

    /** 只平移已知的世界位置，不递归改物品组件、方向向量、速度或玩家外部回程锚。 */
    static CompoundTag translate(CompoundTag source, int dx, int dz) {
        CompoundTag tag = source.copy();
        ListTag pos = tag.getList("Pos", Tag.TAG_DOUBLE);
        if (pos.size() != 3 || !Double.isFinite(pos.getDouble(1)) || !Double.isFinite(pos.getDouble(0)) || !Double.isFinite(pos.getDouble(2)))
            throw new IllegalArgumentException("节点实体位置无效");
        pos.set(0, DoubleTag.valueOf(pos.getDouble(0) + dx));
        pos.set(2, DoubleTag.valueOf(pos.getDouble(2) + dz));
        for (String prefix : List.of("Escort", "Home", "Launch", "Target", "DiveTarget", "TorpedoRunStart",
                "TorpedoAim", "LevelDropPoint")) {
            if (tag.contains(prefix + "X", Tag.TAG_DOUBLE) && tag.contains(prefix + "Z", Tag.TAG_DOUBLE)) {
                tag.putDouble(prefix + "X", tag.getDouble(prefix + "X") + dx);
                tag.putDouble(prefix + "Z", tag.getDouble(prefix + "Z") + dz);
            }
        }
        for (String key : List.of("NeoForgeData", "ForgeData")) {
            CompoundTag extra = tag.getCompound(key);
            String target = "piranport_dungeon_approach";
            if (extra.contains(target)) extra.putLong(target, BlockPos.of(extra.getLong(target)).offset(dx, 0, dz).asLong());
            if (extra.contains("PracticeZ")) extra.putInt("PracticeZ", extra.getInt("PracticeZ") + dz);
        }
        return tag;
    }

    CompoundTag local(CompoundTag state) {
        BlockPos origin = center(tile).offset(-256, 0, -256);
        return translate(state, -origin.getX(), -origin.getZ());
    }

    CompoundTag world(CompoundTag state) {
        var pos = DungeonNodeSnapshotService.readPos(state);
        if (pos == null || DungeonNodeBoundary.tile(pos) != 0L) throw new IllegalArgumentException("实体超出节点边界");
        BlockPos origin = center(tile).offset(-256, 0, -256);
        return translate(state, origin.getX(), origin.getZ());
    }
}
