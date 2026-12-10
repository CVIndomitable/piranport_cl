package com.piranport.dungeon.instance;

import com.piranport.PiranPort;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.dungeon.DungeonConstants;
import com.piranport.dungeon.data.CheckpointData;
import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.data.TerrainType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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


/**
 * 副本战场的可恢复分帧生成器。
 *
 * <p>每 tick 的基础额度由 {@link #blocksPerTick()} 提供，起点可按服务器负载提高额度。
 * 海洋、屏障、固定节点特征和 POI 都由区块生成器写入。</p>
 */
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

    /** 开始或继续生成；返回 true 仅表示本节点全部方块已准备好。 */
    public static boolean tick(ServerLevel level, DungeonInstance instance, NodeData node) {
        return tick(level, instance, node, TerrainWorkBudget.WINDOW);
    }

    /** 记下插钥匙时的视距，书台移走和重启后仍可按同一范围准备。 */
    public static void setStartViewDistance(ServerLevel level, DungeonInstance instance, NodeData node, ServerPlayer player) {
        nodeState(level, instance, node).setStartViewDistance(playerViewDistance(level, player));
    }

    private static int serverViewDistance(ServerLevel level) {
        return Math.clamp(level.getServer().getPlayerList().getViewDistance(), 2, 32);
    }

    private static int playerViewDistance(ServerLevel level, ServerPlayer player) {
        return Math.clamp(player.requestedViewDistance(), 2, serverViewDistance(level));
    }

    private static int startViewDistance(ServerLevel level, TerrainGenerationState state) {
        int serverDistance = serverViewDistance(level);
        int configured = state.startViewDistance();
        return configured > 0 ? Math.clamp(configured, 2, serverDistance) : serverDistance;
    }

    public static boolean isStartReady(ServerLevel level, DungeonInstance instance, NodeData node) {
        TerrainGenerationState state = nodeState(level, instance, node);
        return startRemaining(instance, node, state, startViewDistance(level, state)).isEmpty();
    }

    public static double startBuildFraction(ServerLevel level, DungeonInstance instance, NodeData node) {
        TerrainGenerationState state = nodeState(level, instance, node);
        if (state.phase() != TerrainGenerationState.Phase.BASE) return 1;
        BitSet required = startChunks(instance, node, startViewDistance(level, state));
        int total = required.cardinality();
        state.removePreparedChunks(required);
        return (double) (total - required.cardinality()) / total;
    }

    /** 后续节点仍按完整战场就绪判断；起点按这次进场玩家的有效视距判断。 */
    public static boolean isEntryReady(ServerLevel level, DungeonInstance instance, StageData stage, NodeData node,
                                       ServerPlayer player) {
        if (!node.nodeId().equals(stage.startNode())) return isReady(level, instance, node);
        return startRemaining(instance, node, nodeState(level, instance, node), playerViewDistance(level, player)).isEmpty();
    }

    public static boolean tickEntry(ServerLevel level, DungeonInstance instance, StageData stage, NodeData node,
                                    ServerPlayer player) {
        if (!node.nodeId().equals(stage.startNode())) return tick(level, instance, node);
        return prepareStart(level, instance, node, playerViewDistance(level, player), blocksPerTick(), TerrainWorkBudget.WINDOW);
    }

    /** 由书台调度器在 Post 事件内推进起点，有空余时间时才提高共享上限。 */
    public static boolean tickStart(ServerLevel level, DungeonInstance instance, NodeData node, boolean hasTime) {
        int limit = blocksPerTick();
        if (hasTime) {
            var server = level.getServer();
            limit = TerrainWorkBudget.startLimit(limit, server.getTickTimesNanos(), server.getTickCount(),
                    server.tickRateManager().nanosecondsPerTick());
        }
        return prepareStart(level, instance, node, startViewDistance(level, nodeState(level, instance, node)), limit, TerrainWorkBudget.WINDOW);
    }

    private static boolean prepareStart(ServerLevel level, DungeonInstance instance, NodeData node, int distance,
                                        int limit, int window) {
        TerrainGenerationState state = nodeState(level, instance, node);
        BitSet pending = startRemaining(instance, node, state, distance);
        if (pending.isEmpty()) return true;

        registerPlans(level, instance);
        var chunks = level.getChunkSource();
        TerrainWorkBudget budget = TerrainWorkBudget.get(level);
        int granted = budget.reserve(level.getGameTime(), limit);
        int used = 0;
        int minX = minChunk(state.startX());
        int minZ = minChunk(state.startZ());
        int checked = 0;
        for (int index = pending.nextSetBit(0); index >= 0 && checked < TerrainWorkBudget.WINDOW;
             index = pending.nextSetBit(index + 1), checked++) {
            ChunkPos pos = new ChunkPos(minX + index % CHUNKS_PER_SIDE, minZ + index / CHUNKS_PER_SIDE);
            if (chunks.getChunkNow(pos.x, pos.z) != null) {
                budget.complete(chunks, pos);
                state.prepareStartChunk(index);
                pending.clear(index);
            } else if (budget.hasRequest(pos)) {
                budget.request(chunks, pos, window);
            } else if (used < granted && budget.request(chunks, pos, window)) {
                used += Math.min(TerrainWorkBudget.CHUNK_COST, granted - used);
            }
        }
        budget.release(granted - used);
        if (pending.isEmpty()) {
            PiranPort.LOGGER.info("[副本生成] 实例 {} 关卡 {} 节点 {} | 起点进场范围就绪（视距 {} 区块）",
                    instance.getInstanceId(), instance.getStageId(), node.nodeId(), distance);
        }
        return pending.isEmpty();
    }

    private static BitSet startRemaining(DungeonInstance instance, NodeData node, TerrainGenerationState state, int distance) {
        if (state.phase() != TerrainGenerationState.Phase.BASE) return new BitSet();
        BitSet required = startChunks(instance, node, distance);
        state.removePreparedChunks(required);
        return required;
    }

    private static BitSet startChunks(DungeonInstance instance, NodeData node, int distance) {
        String id = node.nodeId();
        BlockPos center = instance.getNodeSpawnPos(id);
        BlockPos player = instance.getPlayerSpawnPos(id);
        BlockPos enemies = instance.getEnemySpawnPos(id);
        BitSet result = initialViewChunks(center, player, enemies, distance);
        // 出口和活动实体可能在低视距之外，进场时会直接访问这些区块。
        includeArea(result, center, center, 8);
        if ("goldencatcat_activity".equals(node.script())) {
            includeArea(result, center, enemies, 41);
        }
        if (node.escort() != null) {
            NodeBattleField.forEachInitialEscortSpawnArea(instance, node,
                    (pos, radius) -> includeArea(result, center, pos, radius));
        }
        return result;
    }

    static BitSet initialViewChunks(BlockPos center, BlockPos player, BlockPos enemies, int distance) {
        BitSet result = new BitSet(CHUNKS_PER_SIDE * CHUNKS_PER_SIDE);
        int minX = minChunk(center.getX());
        int minZ = minChunk(center.getZ());
        long tile = DungeonNodeBoundary.tile(center);
        for (BlockPos origin : new BlockPos[]{player, enemies}) {
            var view = new NodeChunkTrackingView(new ChunkTrackingView.Positioned(new ChunkPos(origin), distance), tile);
            view.forEach(pos -> result.set((pos.z - minZ) * CHUNKS_PER_SIDE + pos.x - minX));
        }
        return result;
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

    /** 低优先级服务器刻末调用，先准备入口，再补齐该实例的完整节点地形。 */
    static boolean tickIdle(ServerLevel level, DungeonInstance instance, NodeData node, boolean entrance) {
        if (entrance) {
            return prepareStart(level, instance, node, serverViewDistance(level), blocksPerTick(), TerrainWorkBudget.IDLE_WINDOW);
        }
        return tick(level, instance, node, TerrainWorkBudget.IDLE_WINDOW);
    }

    private static boolean tick(ServerLevel level, DungeonInstance instance, NodeData node, int window) {
        registerPlans(level, instance);
        boolean report = window == TerrainWorkBudget.WINDOW;
        if (report) TerrainGenerationProgress.report(level, instance, node);
        TerrainWorkBudget budget = TerrainWorkBudget.get(level);
        int granted = budget.reserve(level.getGameTime(), blocksPerTick());
        int used = advance(level, instance, node, granted, window);
        budget.release(granted - used);
        if (report) TerrainGenerationProgress.report(level, instance, node);
        return isReady(level, instance, node);
    }

    /** 在请求任何节点区块前发布整个实例的计划，避免邻接区块提前生成时缺少地形。 */
    public static void registerPlans(ServerLevel level, DungeonInstance instance) {
        StageData stage = DungeonRegistry.INSTANCE.getStage(instance.getStageId());
        if (stage != null && level.getChunkSource().getGenerator() instanceof DungeonOceanGenerator generator) {
            generator.registerPlans(instance, stage);
        }
    }

    /** 调度器提供额度；节点区块全部准备完成后才放行。 */
    public static int advance(ServerLevel level, DungeonInstance instance, NodeData node, int budget) {
        return advance(level, instance, node, budget, TerrainWorkBudget.WINDOW);
    }

    private static int advance(ServerLevel level, DungeonInstance instance, NodeData node, int budget, int window) {
        if (budget <= 0) return 0;
        TerrainGenerationState local = nodeState(level, instance, node);
        int remaining = budget;
        while (remaining > 0) {
            if (local.phase() == TerrainGenerationState.Phase.READY) break;
            int used = switch (local.phase()) {
                case BASE -> processBase(level, local, remaining, window);
                case FEATURES, POI -> { local.nextPhase(); yield 0; }
                case BOUNDARY -> { local.markReady(); yield 0; }
                case READY -> 0;
            };
            remaining -= used;
            // 在途请求交给原版区块调度器，下一个 tick 再看；本次不能原地重试。
            if (local.phase() == TerrainGenerationState.Phase.BASE) break;
        }
        return budget - remaining;
    }

    public static boolean isReady(ServerLevel level, DungeonInstance instance, NodeData node) {
        return nodeState(level, instance, node).phase() == TerrainGenerationState.Phase.READY;
    }

    private static TerrainGenerationState nodeState(ServerLevel level, DungeonInstance instance, NodeData node) {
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

    /** 返回节点尚需准备的区块数。 */
    public static long queuedChunks(ServerLevel level, DungeonInstance instance, NodeData node) {
        TerrainGenerationState local = nodeState(level, instance, node);
        return local.remainingChunks((int) nodeChunkCount());
    }

    /** 节点区块准备比例（0~1）。 */
    public static double buildFraction(ServerLevel level, DungeonInstance instance, NodeData node) {
        long total = nodeChunkCount();
        if (total <= 0) return 1.0;
        double remaining = queuedChunks(level, instance, node);
        return Math.max(0.0, Math.min(1.0, 1.0 - remaining / total));
    }

    public static String progressBar(double fraction) {
        int filled = (int) Math.floor(Math.max(0, Math.min(1, fraction)) * 10);
        return "[" + "|".repeat(filled) + ".".repeat(10 - filled) + "]";
    }

    static long nodeChunkCount() {
        return (long) CHUNKS_PER_SIDE * CHUNKS_PER_SIDE;
    }

    private static int processBase(ServerLevel level, TerrainGenerationState state, int budget, int window) {
        long total = nodeChunkCount();
        int used = 0;
        long cursor = state.cursor();
        int minChunkX = minChunk(state.startX());
        int minChunkZ = minChunk(state.startZ());
        var chunks = level.getChunkSource();
        TerrainWorkBudget requests = TerrainWorkBudget.get(level);
        int end = (int) Math.min(total, cursor + TerrainWorkBudget.WINDOW);
        for (int index = (int) cursor; index < end; index++) {
            if (state.startChunkPrepared(index)) {
                if (index == cursor) cursor++;
                continue;
            }
            ChunkPos pos = new ChunkPos(minChunkX + index % CHUNKS_PER_SIDE, minChunkZ + index / CHUNKS_PER_SIDE);
            boolean pending = requests.hasRequest(pos);
            if (!pending && used >= budget) break;
            if (chunks.getChunkNow(pos.x, pos.z) == null) {
                if (!requests.request(chunks, pos, window)) break;
            } else if (index == cursor) {
                // 只保存连续完成的前缀；停服后从第一个未确认的区块重新投票。
                requests.complete(chunks, pos);
                cursor++;
            } else if (!pending) {
                continue;
            }
            if (!pending) used += Math.min(TerrainWorkBudget.CHUNK_COST, budget - used);
        }
        if (cursor > state.cursor()) state.advance(cursor - state.cursor());
        if (state.cursor() >= total) state.nextPhase();
        return used;
    }

    static void planNode(DungeonInstance instance, StageData stage, NodeData node,
                         BiConsumer<BlockPos, BlockState> add) {
        BlockPos spawn = instance.getNodeSpawnPos(node.nodeId());
        long seed = instance.getInstanceId().getMostSignificantBits() ^ instance.getInstanceId().getLeastSignificantBits();
        TerrainGenerationState state = new TerrainGenerationState();
        TerrainType terrain = node.terrainType() == null ? TerrainType.T1_OCEAN : node.terrainType();
        state.initialize(spawn.getX(), spawn.getZ(), seed ^ node.nodeId().hashCode() * 31L, terrain.ordinal());
        for (long index = 0; index < featureCount(terrain); index++) {
            placeFeature(add, state, terrain, index);
        }
        var checkpoints = stage.checkpoints().stream().filter(c -> node.nodeId().equals(c.nodeId())).toList();
        long total = 75L + 28L * checkpoints.size();
        for (long index = 0; index < total; index++) {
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
        // 玩家落点位于节点角落，不能复用中心的标记平台。
        BlockPos playerSpawn = instance.getPlayerSpawnPos(node.nodeId());
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos floor = new BlockPos(playerSpawn.getX() + dx, SEA, playerSpawn.getZ() + dz);
                add.accept(floor, Blocks.OAK_PLANKS.defaultBlockState());
                add.accept(floor.above(), Blocks.AIR.defaultBlockState());
            }
        }
        add.accept(playerSpawn.above(), Blocks.AIR.defaultBlockState());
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

    static int depthAt(long seed, int x, int z) {
        int cellX = Math.floorDiv(x, 32), cellZ = Math.floorDiv(z, 32);
        double tx = Math.floorMod(x, 32) / 32.0, tz = Math.floorMod(z, 32) / 32.0;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        double north = noiseDepth(seed, cellX, cellZ) * (1 - tx) + noiseDepth(seed, cellX + 1, cellZ) * tx;
        double south = noiseDepth(seed, cellX, cellZ + 1) * (1 - tx) + noiseDepth(seed, cellX + 1, cellZ + 1) * tx;
        return (int) Math.round(north * (1 - tz) + south * tz);
    }

    private static int noiseDepth(long seed, int x, int z) {
        long n = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL);
        n ^= n >>> 33;
        n *= 0xff51afd7ed558ccdL;
        n ^= n >>> 33;
        return 6 + (int) Math.floorMod(n, 7); // 6-12 格，足够潜艇航行和反潜玩法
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
