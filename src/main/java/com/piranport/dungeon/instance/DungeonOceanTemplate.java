package com.piranport.dungeon.instance;

import com.piranport.dungeon.DungeonConstants;
import com.piranport.registry.ModBlocks;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.zip.GZIPInputStream;

/** 一个节点的完整方块快照。PPO1 按区块 Z、X、区段 Y 索引，相同的 16³ 区段只存一份。 */
final class DungeonOceanTemplate {
    private static final String RESOURCE = "/data/piranportr/dungeon_templates/ocean.bin.gz";
    private static final int SIDE = DungeonConstants.NODE_AREA_SIZE / 16;
    private static final int MIN_SECTION = -4;
    private static final int SECTIONS = 24;
    private static final int WORDS = 4096 / 16;
    static final DungeonOceanTemplate INSTANCE = load();

    private final char[] layout;
    private final long[][] sections;
    // 文件用固定的 4 位局部编号，模组方块的运行时注册顺序可随整合包改变。
    private final List<BlockState> palette = List.of(Blocks.AIR.defaultBlockState(), Blocks.STONE.defaultBlockState(),
            Blocks.WATER.defaultBlockState(), ModBlocks.DUNGEON_NODE_WALL.get().defaultBlockState(), Blocks.BARRIER.defaultBlockState());

    private DungeonOceanTemplate(char[] layout, long[][] sections) {
        this.layout = layout;
        this.sections = sections;
    }

    private static DungeonOceanTemplate load() {
        try (InputStream resource = DungeonOceanTemplate.class.getResourceAsStream(RESOURCE)) {
            if (resource == null) throw new IOException("找不到海域模板 " + RESOURCE);
            try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(resource)))) {
                if (in.readInt() != 0x50504f31 || in.readUnsignedShort() != SIDE
                        || in.readShort() != MIN_SECTION || in.readUnsignedShort() != SECTIONS) {
                    throw new IOException("海域模板格式或维度不匹配");
                }
                int count = in.readUnsignedShort();
                char[] layout = new char[SIDE * SIDE * SECTIONS];
                for (int i = 0; i < layout.length; i++) {
                    layout[i] = in.readChar();
                    if (layout[i] >= count) throw new IOException("海域模板区段索引越界");
                }
                long[][] sections = new long[count][WORDS];
                for (long[] section : sections) {
                    for (int i = 0; i < WORDS; i++) section[i] = in.readLong();
                }
                if (in.read() != -1) throw new IOException("海域模板有多余数据");
                return new DungeonOceanTemplate(layout, sections);
            }
        } catch (IOException e) {
            throw new IllegalStateException("无法读取副本海域", e);
        }
    }

    private int firstSection(int chunkX, int chunkZ) {
        return (Math.floorMod(chunkZ, SIDE) * SIDE + Math.floorMod(chunkX, SIDE)) * SECTIONS;
    }

    void copyInto(ChunkAccess chunk) {
        LevelChunkSection[] target = chunk.getSections();
        if (chunk.getMinSection() != MIN_SECTION || target.length != SECTIONS) {
            throw new IllegalStateException("副本维度的建筑高度与内置海域不符");
        }
        int first = firstSection(chunk.getPos().x, chunk.getPos().z);
        var strategy = PalettedContainer.Strategy.SECTION_STATES;
        for (int i = 0; i < target.length; i++) {
            int id = layout[first + i];
            if (id == 0) continue; // 空气区段沿用原版已创建的容器。
            // 方块数组归当前区块独占；结构写入、玩家放块与调色板扩容都不能反写模板。
            var states = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, strategy,
                    strategy.getConfiguration(Block.BLOCK_STATE_REGISTRY, 4),
                    new SimpleBitStorage(4, 4096, sections[id].clone()), palette);
            target[i] = new LevelChunkSection(states, target[i].getBiomes());
        }
    }

    BlockState blockAt(int x, int y, int z) {
        int section = (y >> 4) - MIN_SECTION;
        if (section < 0 || section >= SECTIONS) return Blocks.AIR.defaultBlockState();
        long[] words = sections[layout[firstSection(x >> 4, z >> 4) + section]];
        long row = words[(y & 15) * 16 + (z & 15)];
        return palette.get((int) (row >>> ((x & 15) * 4)) & 15);
    }
}
