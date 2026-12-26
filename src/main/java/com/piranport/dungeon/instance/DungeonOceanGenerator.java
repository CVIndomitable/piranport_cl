package com.piranport.dungeon.instance;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.piranport.dungeon.DungeonConstants;
import com.piranport.dungeon.data.StageData;
import net.minecraft.tags.FluidTags;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.StructureManager;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 海洋基底和固定节点屏障随区块生成。 */
public final class DungeonOceanGenerator extends FlatLevelSource {
    public static final MapCodec<DungeonOceanGenerator> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            FlatLevelGeneratorSettings.CODEC.fieldOf("settings").forGetter(DungeonOceanGenerator::settings)
    ).apply(instance, instance.stable(DungeonOceanGenerator::new)));
    // 仅记录结构在海平面的占用，供护航在未加载的海域查询航线。
    private final Map<Long, BitSet> surfaceObstacles = new ConcurrentHashMap<>();
    private final Map<Long, SeaLayout> layouts = new ConcurrentHashMap<>();

    private record Placement(BlockPos pos, BlockState state) {}
    private final Map<Long, List<Placement>> plans = new ConcurrentHashMap<>();
    private final Set<Long> publishedTiles = new HashSet<>();
    private final Set<UUID> registeredInstances = new HashSet<>();

    public DungeonOceanGenerator(FlatLevelGeneratorSettings settings) {
        super(settings);
    }

    @Override
    protected MapCodec<DungeonOceanGenerator> codec() {
        return CODEC;
    }

    static int seaFloor(int x, int z) {
        for (int y = DungeonConstants.SEA_LEVEL; y >= DungeonConstants.SEA_LEVEL - TerrainGenerationPipeline.MAX_DEPTH; y--) {
            if (DungeonOceanTemplate.INSTANCE.blockAt(x, y, z).is(Blocks.STONE)) return y;
        }
        return DungeonConstants.SEA_LEVEL - TerrainGenerationPipeline.MAX_DEPTH;
    }

    /** 服务器线程发布不可变计划，生成线程只读取自己的区块。 */
    private final Map<Long, net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> abyssalChunks = new ConcurrentHashMap<>();

    private long lastStartPlanTick = Long.MIN_VALUE;

    synchronized boolean hasPlans(UUID id) {
        return registeredInstances.contains(id);
    }

    // 同刻插入多把钥匙也只为一个新实例构建完整计划。已发布的实例继续并行取块，
    // 重启恢复和紧急进本直接走 registerPlans，不消耗书台的名额。
    synchronized boolean registerStartPlans(DungeonInstance instance, StageData stage,
            net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> abyssal, long tick) {
        if (registeredInstances.contains(instance.getInstanceId())) return true;
        if (lastStartPlanTick == tick) return false;
        registerPlans(instance, stage, abyssal);
        lastStartPlanTick = tick;
        return true;
    }

    void registerPlans(DungeonInstance instance, StageData stage) {
        registerPlans(instance, stage, null);
    }

    public synchronized void registerPlans(DungeonInstance instance, StageData stage,
            net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> abyssal) {
        if (registeredInstances.contains(instance.getInstanceId())) return;
        Map<Long, List<Placement>> pending = new HashMap<>();
        for (var node : stage.nodes().values()) {
            if (!instance.leased(node.nodeId())) continue;
            if (instance.pooled() && !publishedTiles.add(DungeonNodeBoundary.tile(instance.getNodeSpawnPos(node.nodeId())))) continue;
            if (abyssal != null && ("chapter_6".equals(stage.chapter()) || "chapter_7".equals(stage.chapter()))) {
                BlockPos center = instance.getNodeSpawnPos(node.nodeId());
                int half = DungeonConstants.NODE_AREA_SIZE / 2;
                for (int x = -half; x < half; x += 16) for (int z = -half; z < half; z += 16) {
                    abyssalChunks.put(ChunkPos.asLong((center.getX() + x) >> 4, (center.getZ() + z) >> 4), abyssal);
                }
            }
            if (!instance.legacyLayout() && node.terrainType() != null
                    && node.type() != com.piranport.dungeon.data.NodeData.NodeType.COST
                    && node.type() != com.piranport.dungeon.data.NodeData.NodeType.RESOURCE) {
                layouts.put(DungeonNodeBoundary.tile(instance.getNodeSpawnPos(node.nodeId())), SeaLayout.of(node.terrainType()));
            }
            TerrainGenerationPipeline.planNode(instance, stage, node, (pos, state) -> {
                long key = ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
                pending.computeIfAbsent(key, ignored -> new ArrayList<>()).add(new Placement(pos.immutable(), state));
            });
        }
        pending.forEach((key, placements) -> {
            plans.put(key, List.copyOf(placements));
            BitSet blocked = new BitSet(256);
            for (Placement placement : placements) {
                BlockPos pos = placement.pos();
                if (pos.getY() == DungeonConstants.SEA_LEVEL) {
                    blocked.set((pos.getZ() & 15) * 16 + (pos.getX() & 15),
                            !placement.state().getFluidState().is(FluidTags.WATER));
                }
            }
            if (!blocked.isEmpty()) surfaceObstacles.put(key, blocked);
        });
        if (!instance.pooled()) registeredInstances.add(instance.getInstanceId());
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState randomState,
                                                        StructureManager structures, ChunkAccess chunk) {
        DungeonOceanTemplate.INSTANCE.copyInto(chunk);
        SeaLayout layout = layouts.get(DungeonNodeBoundary.tile(chunk.getPos().x, chunk.getPos().z));
        if (layout != null) layout.generate(chunk);
        var biome = abyssalChunks.get(chunk.getPos().toLong());
        if (biome != null) chunk.fillBiomesFromNoise((x, y, z, sampler) -> biome, randomState.sampler());
        int topY = chunk.getMaxBuildHeight() - 1;
        for (Placement placement : plans.getOrDefault(chunk.getPos().toLong(), List.of())) {
            BlockPos worldPos = placement.pos();
            // 屏障在旧流程中最后写入，节点装饰不得覆盖它。
            if (worldPos.getY() == topY || isWall(worldPos.getX(), worldPos.getZ())) continue;
            BlockState previous = chunk.setBlockState(worldPos, placement.state(), false);
            if (previous != null && previous.hasBlockEntity()) chunk.removeBlockEntity(worldPos);
            if (placement.state().hasBlockEntity()) {
                CompoundTag tag = new CompoundTag();
                tag.putInt("x", worldPos.getX());
                tag.putInt("y", worldPos.getY());
                tag.putInt("z", worldPos.getZ());
                tag.putString("id", "DUMMY");
                chunk.setBlockEntityNbt(tag);
            }
        }
        Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG));
        return CompletableFuture.completedFuture(chunk);
    }

    /** 护航查询未加载的区块时，用模板和本实例已登记的结构判断海面。 */
    public boolean isPlannedWater(int x, int z) {
        if (!DungeonOceanTemplate.INSTANCE.blockAt(x, DungeonConstants.SEA_LEVEL, z).getFluidState().is(FluidTags.WATER)) return false;
        SeaLayout layout = layouts.get(DungeonNodeBoundary.tile(x >> 4, z >> 4));
        if (layout != null && layout.blocked(x, z)) return false;
        BitSet blocked = surfaceObstacles.get(ChunkPos.asLong(x >> 4, z >> 4));
        return blocked == null || !blocked.get((z & 15) * 16 + (x & 15));
    }

    public static boolean isWall(int x, int z) {
        int size = DungeonConstants.NODE_AREA_SIZE;
        int localX = Math.floorMod(x, size);
        int localZ = Math.floorMod(z, size);
        return localX == 0 || localX == size - 1 || localZ == 0 || localZ == size - 1;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        if (type.isOpaque().test(Blocks.BARRIER.defaultBlockState())) return level.getMaxBuildHeight();
        if (isWall(x, z)) return level.getMaxBuildHeight() - 1;
        return (type.isOpaque().test(Blocks.WATER.defaultBlockState()) ? DungeonConstants.SEA_LEVEL : seaFloor(x, z)) + 1;
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        BlockState[] states = new BlockState[level.getHeight()];
        for (int i = 0; i < states.length; i++) {
            states[i] = DungeonOceanTemplate.INSTANCE.blockAt(x, level.getMinBuildHeight() + i, z);
        }
        return new NoiseColumn(level.getMinBuildHeight(), states);
    }

    @Override
    public int getSeaLevel() {
        return DungeonConstants.SEA_LEVEL;
    }

    @Override
    public int getMinY() {
        return -64;
    }
}
