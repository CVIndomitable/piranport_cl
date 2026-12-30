package com.piranport.dungeon.instance;

import com.piranport.PiranPort;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.dungeon.DungeonConstants;
import com.piranport.dungeon.data.CheckpointData;
import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.data.TerrainType;
import com.piranport.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import java.nio.charset.StandardCharsets;
import java.util.BitSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;


/** 登记节点结构，限量加载玩家落地与首波生成所需的区块。 */
public final class TerrainGenerationPipeline {
    public static final int MAX_DEPTH = 16;
    private static final int SEA = DungeonConstants.SEA_LEVEL;
    private static final int CHUNKS_PER_SIDE = DungeonConstants.NODE_AREA_SIZE / 16;
    public static final int PREVIEW_COLUMNS = 24;
    public static final int PREVIEW_ROWS = 12;

    private TerrainGenerationPipeline() {}

    /** 每 tick 的区块准备额度，沿用终端参数 {@code global.terrain.blocks_per_tick}。 */
    public static int blocksPerTick() {
        return ModEquipmentConfig.TERRAIN_BLOCKS_PER_TICK.get();
    }

    /**
     * 取（或创建）某实例 / 某节点的生成游标。
     *
     * <p>WHY 缓存键串：本方法每 tick 会被调用近十次（{@link #tick}、{@link #isReady}、
     * {@link #queuedChunks} 及进度播报），每次都要做字符串拼接 + {@link UUID#nameUUIDFromBytes}（MD5）。
     * 键串只由（实例 ID，节点 ID）决定、与存档内容无关，是纯函数，因此可以长期缓存，命中后零开销。</p>
     *
     * <p>WHY 只缓存键串、不缓存 {@link TerrainGenerationState} 句柄：SavedData 在维度卸载 / 重载后
     * 会换成新的对象，缓存句柄有「写进已作废对象、副本进度丢失」的串档风险。这里始终走
     * {@code getDataStorage().computeIfAbsent} 取当前有效句柄，只把可以安全复用的键串计算省掉。</p>
     */
    public static TerrainGenerationState state(ServerLevel level, DungeonInstance instance, NodeData node) {
        StateKey cacheKey = new StateKey(instance.getInstanceId(), node == null ? null : node.nodeId());
        String key = KEY_CACHE.get(cacheKey);
        if (key == null) {
            key = buildKey(instance, node);
            // 防御性上限：键串无状态、可无损重算，异常增长时直接清空即可，不会影响存档。
            if (KEY_CACHE.size() >= KEY_CACHE_LIMIT) KEY_CACHE.clear();
            KEY_CACHE.put(cacheKey, key);
        }
        return level.getDataStorage().computeIfAbsent(FACTORY, key);
    }

    private static String buildKey(DungeonInstance instance, NodeData node) {
        String key = "piranport_terrain_" + instance.getInstanceId().toString().replace('-', '_');
        if (node != null) {
            key += "_node_" + UUID.nameUUIDFromBytes(node.nodeId().getBytes(StandardCharsets.UTF_8))
                    .toString().replace('-', '_');
        }
        return key;
    }

    /** (实例 ID, 节点 ID) 缓存键；nodeId 为 null 表示共享基底。 */
    private record StateKey(UUID instanceId, String nodeId) {}

    /** SavedData 工厂无状态，提升为常量以免每次 state() 都新建一个对象。 */
    private static final SavedData.Factory<TerrainGenerationState> FACTORY =
            new SavedData.Factory<>(TerrainGenerationState::new, TerrainGenerationState::load, null);
    private static final int KEY_CACHE_LIMIT = 4096;
    private static final Map<StateKey, String> KEY_CACHE = new ConcurrentHashMap<>();

    public static boolean tick(ServerLevel level, DungeonInstance instance, NodeData node) {
        return prepareEntry(level, instance, node, false);
    }

    public static boolean tickStart(ServerLevel level, DungeonInstance instance, NodeData node) {
        return prepareEntry(level, instance, node, true);
    }

    private static boolean prepareEntry(ServerLevel level, DungeonInstance instance, NodeData node, boolean start) {
        if (!instance.leased(node.nodeId())) return false;
        TerrainGenerationState state = nodeState(level, instance, node);
        if (state.phase() == TerrainGenerationState.Phase.READY) return true;
        if (!ensurePlans(level, instance, start)) return false;
        BitSet pending = entryChunks(instance, node);
        state.removePreparedChunks(pending);
        TerrainGenerationProgress.report(level, instance, node, state, pending.cardinality());
        var chunks = level.getChunkSource();
        TerrainWorkBudget budget = TerrainWorkBudget.get(level);
        int minX = minChunk(state.startX());
        int minZ = minChunk(state.startZ());
        int checked = 0;
        for (int index = pending.nextSetBit(0); index >= 0 && checked < TerrainWorkBudget.WINDOW;
             index = pending.nextSetBit(index + 1), checked++) {
            ChunkPos pos = new ChunkPos(minX + index % CHUNKS_PER_SIDE, minZ + index / CHUNKS_PER_SIDE);
            if (chunks.getChunkNow(pos.x, pos.z) != null && (!instance.pooled() || level.areEntitiesLoaded(pos.toLong()))) {
                if (instance.pooled()) budget.handoff(chunks, pos);
                else budget.complete(chunks, pos);
                state.prepareStartChunk(index);
                pending.clear(index);
            } else {
                budget.enqueue(level, instance.getInstanceId(), pos, start);
            }
        }
        if (pending.isEmpty()) {
            state.markReady();
            TerrainGenerationProgress.report(level, instance, node, state, 0);
        }
        return pending.isEmpty();
    }

    private static BitSet entryChunks(DungeonInstance instance, NodeData node) {
        String id = node.nodeId();
        BlockPos center = instance.getNodeSpawnPos(id);
        BlockPos enemies = instance.getEnemySpawnPos(id);
        BitSet result = spawnChunks(center, instance.getPlayerSpawnPos(id), enemies);
        if (!instance.legacyLayout()) {
            for (int wave=1; wave<=Math.min(3,node.waves()); wave++) {
                for (var point : NodeBattleField.wavePositions(node,wave)) includeArea(result,center,
                        center.offset(point[0],0,point[1]),4);
            }
        }
        if ("goldencatcat_activity".equals(node.script())) {
            for (int i=0; i<6; i++) includeArea(result, center,
                    com.piranport.dungeon.script.GoldencatcatScript.target(enemies,i), 4);
        }
        if (node.escort() != null) {
            NodeBattleField.forEachInitialEscortSpawnArea(instance, node,
                    (pos, radius) -> includeArea(result, center, pos, radius));
        }
        return result;
    }

    static BitSet spawnChunks(BlockPos center, BlockPos player, BlockPos enemies) {
        BitSet required = new BitSet(CHUNKS_PER_SIDE * CHUNKS_PER_SIDE);
        includeArea(required, center, center, 8);
        includeArea(required, center, player, 8);
        includeArea(required, center, enemies, NodeBattleField.NORMAL_FLEET_RADIUS);
        return required;
    }

    private static void includeArea(BitSet result, BlockPos center, BlockPos origin, int radius) {
        int minX = minChunk(center.getX());
        int minZ = minChunk(center.getZ());
        int fromX = Math.max(0, ((origin.getX() - radius) >> 4) - minX);
        int toX = Math.min(CHUNKS_PER_SIDE - 1, ((origin.getX() + radius) >> 4) - minX);
        int fromZ = Math.max(0, ((origin.getZ() - radius) >> 4) - minZ);
        int toZ = Math.min(CHUNKS_PER_SIDE - 1, ((origin.getZ() + radius) >> 4) - minZ);
        if (fromX > toX) return;
        for (int z = fromZ; z <= toZ; z++) {
            result.set(z * CHUNKS_PER_SIDE + fromX, z * CHUNKS_PER_SIDE + toX + 1);
        }
    }

    private static int minChunk(int center) {
        return (center - DungeonConstants.NODE_AREA_SIZE / 2) >> 4;
    }

    /** 在请求任何节点区块前发布整个实例的计划，避免邻接区块提前生成时缺少地形。 */
    public static void registerPlans(ServerLevel level, DungeonInstance instance) {
        if (instance.leased()) ensurePlans(level, instance, false);
    }

    private static boolean ensurePlans(ServerLevel level, DungeonInstance instance, boolean start) {
        if (!(level.getChunkSource().getGenerator() instanceof DungeonOceanGenerator generator)) return true;
        if (!instance.pooled() && generator.hasPlans(instance.getInstanceId())) return true;
        StageData stage = DungeonRegistry.INSTANCE.stageFor(instance);
        if (stage == null) return false;
        var biome = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                .getHolderOrThrow(com.piranport.worldgen.AbyssalOceanBiomeModifier.KEY);
        if (start) return generator.registerStartPlans(instance, stage, biome, level.getServer().getTickCount());
        generator.registerPlans(instance, stage, biome);
        return true;
    }

    public static boolean isReady(ServerLevel level, DungeonInstance instance, NodeData node) {
        // 65 版允许先进入起点再补全整图，升级时这些节点已满足新的入场条件。
        return !instance.pooled() && instance.hasEnteredNode(node.nodeId())
                || nodeState(level, instance, node).phase() == TerrainGenerationState.Phase.READY;
    }

    private static TerrainGenerationState nodeState(ServerLevel level, DungeonInstance instance, NodeData node) {
        if (instance.pooled()) {
            var arena = instance.arenas.get(node.nodeId());
            if (arena == null || !arena.leased) return new TerrainGenerationState();
            var center = NodeArena.center(arena.tile);
            arena.terrain.initializeNode(center.getX(), center.getZ(), 0, 0, false, false);
            return arena.terrain;
        }
        TerrainGenerationState shared = state(level, instance, null);
        TerrainGenerationState local = state(level, instance, node);
        BlockPos center = instance.getNodeSpawnPos(node.nodeId());
        long seed = instance.getInstanceId().getMostSignificantBits() ^ instance.getInstanceId().getLeastSignificantBits();
        TerrainType terrain = node.terrainType() == null ? TerrainType.T1_OCEAN : node.terrainType();
        // 旧共享游标离开 BASE 即代表整图海床已铺完，即使当时仍在建边界。
        boolean sharedBaseComplete = shared.initialized() && shared.phase() != TerrainGenerationState.Phase.BASE;
        local.initializeNode(center.getX(), center.getZ(), seed ^ node.nodeId().hashCode() * 31L,
                terrain.ordinal(), sharedBaseComplete, instance.hasEnteredNode(node.nodeId()));
        return local;
    }

    /** 65 版的连续游标和入口位图同样可以抵扣已经准备过的区块。 */
    public static long queuedChunks(ServerLevel level, DungeonInstance instance, NodeData node) {
        TerrainGenerationState state = nodeState(level, instance, node);
        if (state.phase() == TerrainGenerationState.Phase.READY) return 0;
        BitSet pending = entryChunks(instance, node);
        state.removePreparedChunks(pending);
        return pending.cardinality();
    }

    public static double buildFraction(ServerLevel level, DungeonInstance instance, NodeData node) {
        TerrainGenerationState state = nodeState(level, instance, node);
        if (state.phase() == TerrainGenerationState.Phase.READY) return 1;
        BitSet pending = entryChunks(instance, node);
        int total = pending.cardinality();
        state.removePreparedChunks(pending);
        return pending.isEmpty() ? 1 : 1.0 - (double) pending.cardinality() / total;
    }

    public static String progressBar(double fraction) {
        int filled = (int) Math.floor(Math.max(0, Math.min(1, fraction)) * 10);
        return "[" + "|".repeat(filled) + ".".repeat(10 - filled) + "]";
    }

    static void planNode(DungeonInstance instance, StageData stage, NodeData node,
                         BiConsumer<BlockPos, BlockState> add) {
        BlockPos spawn = instance.getNodeSpawnPos(node.nodeId());
        long seed = instance.getInstanceId().getMostSignificantBits() ^ instance.getInstanceId().getLeastSignificantBits();
        TerrainGenerationState state = new TerrainGenerationState();
        TerrainType terrain = node.terrainType() == null ? TerrainType.T1_OCEAN : node.terrainType();
        state.initialize(spawn.getX(), spawn.getZ(), seed ^ node.nodeId().hashCode() * 31L, terrain.ordinal());
        if (instance.legacyLayout()) for (long index = 0; index < featureCount(terrain); index++) {
            placeFeature(add, state, terrain, index);
        }
        var checkpoints = stage.checkpoints().stream().filter(c -> node.nodeId().equals(c.nodeId())).toList();
        long total = 75L + 28L * checkpoints.size();
        if (instance.legacyLayout()) for (long index = 0; index < total; index++) {
            if (index < 75) {
                int cell = (int) (index / 3), layer = (int) (index % 3);
                int dx = cell % 5 - 2;
                int dz = cell / 5 - 2;
                add.accept(spawn.offset(dx, layer - 1, dz),
                        (layer == 0 ? Blocks.OAK_PLANKS : Blocks.AIR).defaultBlockState());
            } else {
                int checkpointIndex = (int) ((index - 75) / 28);
                int localIndex = (int) ((index - 75) % 28);
                CheckpointData checkpoint = checkpoints.get(checkpointIndex);
                if (checkpoint != null) {
                    Block block = BuiltInRegistries.BLOCK.getOptional(
                            ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "dungeon_checkpoint"))
                            .orElse(Blocks.LODESTONE);
                    BlockPos pos = new BlockPos(spawn.getX() + checkpoint.posX(), checkpoint.posY(),
                            spawn.getZ() + checkpoint.posZ());
                    if (localIndex == 27) {
                        add.accept(pos, block.defaultBlockState());
                    } else {
                        int cell = localIndex / 3, layer = localIndex % 3;
                        add.accept(pos.offset(cell % 3 - 1, layer - 1, cell / 3 - 1),
                                (layer == 0 ? Blocks.SMOOTH_STONE : Blocks.AIR).defaultBlockState());
                    }
                }
            }
        }
        var crate = com.piranport.dungeon.event.ExplorationChest.location(instance);
        if (crate != null && node.nodeId().equals("D")) add.accept(crate, Blocks.BARREL.defaultBlockState());
        // 新图只在西侧铺设浮台，中心保持为通航水面。
        if (!instance.legacyLayout()) {
            BlockPos p = instance.getPlayerSpawnPos(node.nodeId());
            for (int x=-8; x<=8; x++) for (int z=-8; z<=8; z++) {
                Block deck = Math.max(Math.abs(x), Math.abs(z)) == 8 ? Blocks.STRIPPED_DARK_OAK_WOOD : Blocks.OAK_PLANKS;
                add.accept(p.offset(x,-1,z), deck.defaultBlockState());
                if (Math.abs(x)==8 && Math.abs(z)==8) for (int y=-3; y<=-2; y++)
                    add.accept(p.offset(x,y,z), Blocks.DARK_OAK_LOG.defaultBlockState());
            }
        }
        BlockPos playerSpawn = instance.getPlayerSpawnPos(node.nodeId());
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos floor = new BlockPos(playerSpawn.getX() + dx, SEA, playerSpawn.getZ() + dz);
                add.accept(floor, Blocks.OAK_PLANKS.defaultBlockState());
                add.accept(floor.above(), Blocks.AIR.defaultBlockState());
            }
        }
        add.accept(playerSpawn.above(), Blocks.AIR.defaultBlockState());
        if (node.type() == NodeData.NodeType.RESOURCE || node.type() == NodeData.NodeType.COST) {
            boolean fee = node.type() == NodeData.NodeType.COST;
            // 站房是独立实景节点：封闭玻璃墙与采光顶阻止游出，同时保留海景和柜台操作空间。
            for (int x = -40; x <= 40; x++) for (int z = -24; z <= 24; z++) {
                boolean boundary = Math.abs(x) == 40 || Math.abs(z) == 24;
                add.accept(playerSpawn.offset(x, -1, z), (z <= 8 ? Blocks.OAK_PLANKS : Blocks.SPRUCE_PLANKS).defaultBlockState());
                if (boundary) {
                    for (int y = 0; y <= 15; y++) {
                        boolean post = x % 8 == 0 || z % 8 == 0;
                        add.accept(playerSpawn.offset(x, y, z), post ? Blocks.DARK_OAK_LOG.defaultBlockState()
                                : Blocks.GLASS_PANE.defaultBlockState());
                    }
                    add.accept(playerSpawn.offset(x, 16, z), Blocks.GLASS.defaultBlockState());
                }
            }
            for (int x = -39; x <= 39; x++) for (int z = -23; z <= 23; z++)
                add.accept(playerSpawn.offset(x, 16, z), Blocks.GLASS.defaultBlockState());
            // 绿色补给横楣或黄黑收费横楣，直接使用可读的整段色带，避免依赖黑屏提示。
            Block fascia = fee ? Blocks.YELLOW_CONCRETE : Blocks.GREEN_CONCRETE;
            for (int x = -39; x <= 39; x++) {
                add.accept(playerSpawn.offset(x, 14, -24), fascia.defaultBlockState());
                if (fee && x % 2 == 0) add.accept(playerSpawn.offset(x, 14, -24), Blocks.BLACK_CONCRETE.defaultBlockState());
            }
            // 柜台操作位固定在出生点南侧，前方留出多人并排交互空间。
            BlockState counter = (fee ? ModBlocks.DUNGEON_TOLL_COUNTER : ModBlocks.DUNGEON_SUPPLY_COUNTER)
                    .get().defaultBlockState();
            for (int x = -4; x <= 4; x++) {
                add.accept(playerSpawn.offset(x, 0, 9), counter);
                add.accept(playerSpawn.offset(x, 5, 9), fascia.defaultBlockState());
                add.accept(playerSpawn.offset(x, 6, 9), fascia.defaultBlockState());
            }
            for (int x = -8; x <= 8; x++) for (int z = 10; z <= 20; z++)
                add.accept(playerSpawn.offset(x, -1, z), Blocks.SPRUCE_PLANKS.defaultBlockState());
        }
    }

    /** Sample the visible terrain of a destination without loading its chunks. */
    public static String surfacePreview(DungeonInstance instance, StageData stage, NodeData node) {
        char[] cells = new char[PREVIEW_COLUMNS * PREVIEW_ROWS];
        java.util.Arrays.fill(cells, '0');
        BlockPos center = instance.getNodeSpawnPos(node.nodeId());
        int half = DungeonConstants.NODE_AREA_SIZE / 2;
        planNode(instance, stage, node, (pos, state) -> {
            if (state.isAir() || pos.getY() < SEA - 1) return;
            int x = pos.getX() - center.getX() + half;
            int z = pos.getZ() - center.getZ() + half;
            if (x < 0 || z < 0 || x >= half * 2 || z >= half * 2) return;
            int column = x * PREVIEW_COLUMNS / (half * 2);
            int row = z * PREVIEW_ROWS / (half * 2);
            int index = row * PREVIEW_COLUMNS + column;
            char color = pos.getY() < SEA ? '1' : state.is(Blocks.SAND) ? '3'
                    : state.is(Blocks.OAK_PLANKS) || state.is(Blocks.SMOOTH_STONE) ? '4' : '2';
            cells[index] = (char) Math.max(cells[index], color);
        });
        return new String(cells);
    }

    private static long featureCount(TerrainType terrain) {
        return switch (terrain) {
            case T1_OCEAN -> 0;
            case T2_ISLAND_REEFS -> 3L * 169;
            case T3_WRECKAGE -> 2L * 256;
            case T4_ISLAND_CHAIN -> 2L * 64 * 64;
            case T5_FORTRESS_REEF -> 36L * 49 + 289;
            case T6_PORT_RUINS -> 5L * 64 + 25 * 2 + 49;
        };
    }

    private static void placeFeature(BiConsumer<BlockPos, BlockState> add, TerrainGenerationState state, TerrainType terrain, long index) {
        int cx = state.startX();
        int cz = state.startZ();
        Block block = Blocks.STONE;
        int x = cx, z = cz, y = SEA - 1;
        switch (terrain) {
            case T2_ISLAND_REEFS -> {
                int island = (int) (index / 169), local = (int) (index % 169);
                int radius = 3 + (int) Math.floorMod(state.seed() + island, 4);
                int ox = (int) Math.floorMod(state.seed() / 7 + island * 37L, DungeonConstants.NODE_AREA_SIZE - 24) - DungeonConstants.NODE_AREA_SIZE / 2 + 12;
                int oz = (int) Math.floorMod(state.seed() / 11 + island * 53L, DungeonConstants.NODE_AREA_SIZE - 24) - DungeonConstants.NODE_AREA_SIZE / 2 + 12;
                int dx = local % 13 - 6, dz0 = local / 13 - 6;
                if (dx * dx + dz0 * dz0 > radius * radius) return;
                x += ox + dx; z += oz + dz0; y = SEA;
                block = (local % 5 == 0) ? Blocks.SAND : Blocks.STONE;
            }
            case T3_WRECKAGE -> {
                int band = (int) (index / 256), local = (int) (index % 256);
                int areaSize = DungeonConstants.NODE_AREA_SIZE;
                x += local % areaSize - areaSize / 2;
                z += band * (areaSize / 3) - areaSize / 6 + local / areaSize;
                y = SEA - 1;
                block = local % 7 == 0 ? Blocks.CHEST : Blocks.OAK_PLANKS;
            }
            case T4_ISLAND_CHAIN -> {
                int chain = (int) (index / 4096), local = (int) (index % 4096);
                int i = local / 64, across = local % 64;
                x += (chain == 0 ? -32 : 32) + (int) (Math.sin(i * .3) * 5) + across % 7 - 3;
                z += i - 32; y = SEA; block = across % 9 == 0 ? Blocks.SAND : Blocks.STONE;
            }
            case T5_FORTRESS_REEF -> {
                if (index < 36L * 49) {
                    int ring = (int) (index / 49), local = (int) (index % 49);
                    double angle = ring * Math.PI / 18;
                    x += (int) (Math.cos(angle) * 34) + local % 7 - 3;
                    z += (int) (Math.sin(angle) * 34) + local / 7 - 3;
                } else {
                    int local = (int) (index - 36L * 49);
                    x += local % 17 - 8; z += local / 17 - 8;
                }
                y = SEA - 1; block = index % 11 == 0 ? Blocks.STONE_BRICKS : Blocks.STONE;
            }
            case T6_PORT_RUINS -> {
                int local = (int) index;
                x += local < 320 ? local % 5 - 2 : local % 14 - 7;
                z += local < 320 ? local / 5 - 32 : local / 14 + 16;
                y = SEA - 1; block = local % 13 == 0 ? Blocks.OAK_LOG : Blocks.OAK_PLANKS;
            }
            default -> { return; }
        }
        add.accept(new BlockPos(x, y, z), block.defaultBlockState());
    }

}
