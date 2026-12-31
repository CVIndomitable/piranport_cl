package com.piranport.dungeon.instance;

import com.piranport.PiranPort;
import com.piranport.config.ModCommonConfig;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.dungeon.DungeonConstants;
import com.piranport.dungeon.data.DungeonNodeOverrides;
import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.EnemySetData;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.TerrainType;
import com.piranport.dungeon.escort.EscortRoute;
import com.piranport.dungeon.escort.EscortRuntime;
import com.piranport.dungeon.escort.EscortWaveGeometry;
import com.piranport.npc.ai.FleetGroup;
import com.piranport.npc.ai.FleetGroupManager;
import com.piranport.npc.ai.FleetGroup.FormationType;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.npc.deepocean.DeepOceanBossEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Generates a flat ocean battlefield for a dungeon node and spawns enemies.
 */
public final class NodeBattleField {
    private NodeBattleField() {}

    static int[][] wavePositions(NodeData node, int wave) {
        if (node.defense()) return switch (wave) {
            case 1 -> new int[][]{{0,-120},{-36,-156},{40,-160}};
            case 2 -> new int[][]{{104,-4},{88,44},{112,-44}};
            default -> new int[][]{{-32,108},{0,140},{24,96}};
        };
        if (node.escort() != null) return switch (wave) {
            case 1 -> new int[][]{{-108,-108},{-148,-140},{-60,-144}};
            case 2 -> new int[][]{{-32,108},{0,140},{24,96}};
            default -> new int[][]{{208,-20},{220,28},{200,-68}};
        };
        return new int[][]{{72,-12},{128,20},{112,-44}};
    }

    public static String waveSet(NodeData node, int wave) {
        return wave > 1 && node.enemies() != null && node.enemies().startsWith("main_")
                ? node.enemies() + "_w" + wave : node.enemies();
    }

    /**
     * Generates the battlefield terrain at the node's position
     * within the instance region, based on the node's terrain type.
     *
     * <p>技术指南 05：从平坦海洋基底升级为六种地形变体。</p>
     */
    public static void generateTerrain(ServerLevel dungeonLevel, DungeonInstance instance,
                                        NodeData node) {
        // 生成由持久化管线分帧处理；调用方应轮询 isTerrainReady 后再传送/刷怪。
        TerrainGenerationPipeline.tick(dungeonLevel, instance, node);
    }

    /** 每 tick 推进一个节点的地形写入，供副本入口或服务器 tick 调度。 */
    public static boolean tickTerrain(ServerLevel dungeonLevel, DungeonInstance instance, NodeData node) {
        return TerrainGenerationPipeline.tick(dungeonLevel, instance, node);
    }

    /** 地形已完成基底、特征、POI 和硬边界时才允许刷怪或传送。 */
    public static boolean isTerrainReady(ServerLevel dungeonLevel, DungeonInstance instance, NodeData node) {
        return TerrainGenerationPipeline.isReady(dungeonLevel, instance, node);
    }

    /** 供入口 UI/调度器显示剩余地形队列工作量。 */
    public static long queuedTerrainChunks(ServerLevel dungeonLevel, DungeonInstance instance, NodeData node) {
        return TerrainGenerationPipeline.queuedChunks(dungeonLevel, instance, node);
    }

    // ===== 技术指南 05：六种地形特征生成器 =====

    /** T2 岛礁群：散布小岛礁（直径 5-15 格），密度参数化。 */
    private static void generateIslandReefs(ServerLevel level, int startX, int startZ, int flags) {
        var rng = level.getRandom();
        int count = 3 + rng.nextInt(3); // 每 100×100 区域 3-5 座
        int areaSize = DungeonConstants.NODE_AREA_SIZE;
        for (int i = 0; i < count; i++) {
            int cx = startX + rng.nextInt(areaSize);
            int cz = startZ + rng.nextInt(areaSize);
            int radius = 3 + rng.nextInt(4); // 3-6 格半径
            placeCircleIsland(level, cx, cz, radius, 1 + rng.nextInt(3), flags);
        }
    }

    /** T3 残骸带：沉船结构横贯战场。 */
    private static void generateWreckageBand(ServerLevel level, int startX, int startZ, int flags) {
        var rng = level.getRandom();
        int areaSize = DungeonConstants.NODE_AREA_SIZE;
        // 1-2 条残骸带
        int bands = 1 + rng.nextInt(2);
        for (int b = 0; b < bands; b++) {
            int bandZ = startZ + areaSize / 4 + b * areaSize / 3;
            int bandX = startX + areaSize / 4 + rng.nextInt(areaSize / 2);
            int length = 15 + rng.nextInt(20); // 带宽 15-35
            for (int i = 0; i < length; i++) {
                int wx = bandX + i - length / 2;
                int wz = bandZ + rng.nextInt(5) - 2;
                // 沉船结构：木板上铺木板+箱子
                level.setBlock(new BlockPos(wx, DungeonConstants.SEA_LEVEL - 1, wz),
                        Blocks.DARK_OAK_PLANKS.defaultBlockState(), flags);
                level.setBlock(new BlockPos(wx, DungeonConstants.SEA_LEVEL, wz),
                        Blocks.OAK_PLANKS.defaultBlockState(), flags);
                if (rng.nextFloat() < 0.2f) {
                    level.setBlock(new BlockPos(wx, DungeonConstants.SEA_LEVEL, wz),
                            Blocks.CHEST.defaultBlockState(), flags);
                }
            }
        }
    }

    /** T4 岛链湾：岛屿链围出弯曲航道。 */
    private static void generateIslandChain(ServerLevel level, int startX, int startZ, int flags) {
        var rng = level.getRandom();
        int areaSize = DungeonConstants.NODE_AREA_SIZE;
        // 两条岛链围出中间航道
        for (int chain = 0; chain < 2; chain++) {
            int chainX = startX + areaSize / 4 + chain * areaSize / 2;
            int chainZ = startZ + areaSize / 4;
            int chainLen = areaSize / 2;
            for (int i = 0; i < chainLen; i++) {
                int iz = chainZ + i;
                int ix = chainX + (int) (Math.sin(i * 0.3) * 5);
                int radius = 3 + rng.nextInt(3);
                placeCircleIsland(level, ix, iz, radius, 1 + rng.nextInt(2), flags);
            }
        }
    }

    /** T5 要塞环礁：中心环形礁盘 + 要塞结构。 */
    private static void generateFortressReef(ServerLevel level, BlockPos center,
                                              int startX, int startZ, int flags) {
        var rng = level.getRandom();
        int areaSize = DungeonConstants.NODE_AREA_SIZE;
        int midX = startX + areaSize / 2;
        int midZ = startZ + areaSize / 2;
        // 环形礁盘
        for (int angle = 0; angle < 360; angle += 10) {
            double rad = Math.toRadians(angle);
            int rx = midX + (int) (Math.cos(rad) * 20);
            int rz = midZ + (int) (Math.sin(rad) * 20);
            placeCircleIsland(level, rx, rz, 2 + rng.nextInt(2), 1, flags);
        }
        // 中心要塞平台
        int fortSize = 8;
        for (int dx = -fortSize; dx <= fortSize; dx++) {
            for (int dz = -fortSize; dz <= fortSize; dz++) {
                if (dx * dx + dz * dz <= fortSize * fortSize) {
                    BlockPos pos = new BlockPos(midX + dx, DungeonConstants.SEA_LEVEL - 1, midZ + dz);
                    level.setBlock(pos, Blocks.STONE_BRICKS.defaultBlockState(), flags);
                }
            }
        }
        // 要塞中央方块
        level.setBlock(new BlockPos(midX, DungeonConstants.SEA_LEVEL, midZ),
                Blocks.OBSIDIAN.defaultBlockState(), flags);
    }

    /** T6 港口遗迹：岸式结构（复用原版方块模拟码头）。 */
    private static void generatePortRuins(ServerLevel level, BlockPos center,
                                            int startX, int startZ, int flags) {
        var rng = level.getRandom();
        int areaSize = DungeonConstants.NODE_AREA_SIZE;
        // 码头平台（一侧延伸）
        int pierX = startX + areaSize / 2;
        int pierZ = startZ + 2;
        for (int i = 0; i < 15; i++) {
            for (int dx = -2; dx <= 2; dx++) {
                BlockPos pos = new BlockPos(pierX + dx, DungeonConstants.SEA_LEVEL - 1, pierZ + i);
                level.setBlock(pos, Blocks.OAK_PLANKS.defaultBlockState(), flags);
            }
            // 两侧柱子
            if (i % 4 == 0) {
                for (int dx : new int[]{-3, 3}) {
                    BlockPos pillar = new BlockPos(pierX + dx, DungeonConstants.SEA_LEVEL - 1, pierZ + i);
                    level.setBlock(pillar, Blocks.OAK_LOG.defaultBlockState(), flags);
                }
            }
        }
        // 仓库结构
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                BlockPos pos = new BlockPos(pierX + dx, DungeonConstants.SEA_LEVEL, pierZ + 16 + dz);
                if (Math.abs(dx) == 3 || Math.abs(dz) == 3) {
                    level.setBlock(pos, Blocks.STONE_BRICKS.defaultBlockState(), flags);
                } else {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), flags);
                }
            }
        }
    }

    /** 辅助：放置圆形岛礁（水面以上 1 格沙土 + 周围石头）。 */
    private static void placeCircleIsland(ServerLevel level, int cx, int cz, int radius,
                                          int heightAbove, int flags) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz <= radius * radius) {
                    BlockPos base = new BlockPos(cx + dx, DungeonConstants.SEA_LEVEL - 1, cz + dz);
                    level.setBlock(base, Blocks.STONE.defaultBlockState(), flags);
                    // 水面以上沙土
                    for (int h = 0; h < heightAbove; h++) {
                        BlockPos above = base.above(h);
                        level.setBlock(above, Blocks.SAND.defaultBlockState(), flags);
                    }
                }
            }
        }
    }

    /** 辅助：出生点平台。 */
    private static void placeSpawnPlatform(ServerLevel level, BlockPos spawn, int flags) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos platPos = spawn.offset(dx, -1, dz);
                level.setBlock(platPos, Blocks.OAK_PLANKS.defaultBlockState(), flags);
                BlockPos abovePos = spawn.offset(dx, 0, dz);
                level.setBlock(abovePos, Blocks.AIR.defaultBlockState(), flags);
            }
        }
    }

    // ===== 敌人生成 =====

    /** 生成节点敌人。只有依赖清场的节点才需要空场兜底出口。 */
    public static List<Entity> spawnEnemies(ServerLevel dungeonLevel, DungeonInstance instance,
                                             NodeData node) {
        return spawnEnemies(dungeonLevel, instance, node, null, 0.0);
    }

    /**
     * 护航节点的波次由运输船航线驱动：{@code escortRoute} 为运输船当前航线（无航线时传 null，锚点退回起点到目标的直线），
     * {@code escortProgress} 为运输船在航线上的弧长占比（0~1），决定本波刷在航线前方与侧翼的位置。非护航节点忽略这两个参数。
     */
    public static List<Entity> spawnEnemies(ServerLevel dungeonLevel, DungeonInstance instance,
                                             NodeData node, @Nullable EscortRoute escortRoute, double escortProgress) {
        List<Entity> spawned = new ArrayList<>();
        if (node.enemies() == null) {
            TerrainGenerationProgress.onEnemiesSpawned(instance, node, 0, null);
            recoverEmptyBattle(dungeonLevel, instance, node);
            return spawned;
        }

        // 调试终端按节点覆盖舰种数量；没有覆盖时返回原敌人组。
        EnemySetData enemySet = DungeonNodeOverrides.effective(instance.getStageId(), node.nodeId(),
                DungeonRegistry.INSTANCE.getEnemySet(waveSet(node, instance.getNodeWave(node.nodeId()))));
        if (enemySet == null) {
            PiranPort.LOGGER.warn("Enemy set not found: {}", node.enemies());
            TerrainGenerationProgress.onEnemiesSpawned(instance, node, 0, node.enemies());
            recoverEmptyBattle(dungeonLevel, instance, node);
            return spawned;
        }

        // 编队生成：收集实体 -> 排序（大前小后） -> 分配队形 -> 生成
        List<SpawnEntry> allEntries = new ArrayList<>();
        for (EnemySetData.SpawnEntry entry : enemySet.spawnList()) {
            allEntries.add(new SpawnEntry(entry.entity(), entry.count(),
                    node.type() == NodeData.NodeType.BOSS && entry.additionalFlagship()));
        }
        if (enemySet.flagship() != null) {
            allEntries.add(new SpawnEntry(enemySet.flagship().entity(), enemySet.flagship().count(), true));
        }

        // 《经济/01》迷路的运输舰：第二章起每波 10%，替换该波排序后的最后一位（非旗舰）。
        // 优先替换水面编队末位；没有水面舰时替换潜艇编队末位。
        var stage = DungeonRegistry.INSTANCE.stageFor(instance);
        boolean lostTransport = stage != null
                && DungeonScaling.lostTransportEligible(stage.chapter())
                && "loose_transport".equals(enemySet.formation())
                && new java.util.Random(instance.getInstanceId().getLeastSignificantBits()
                    ^ instance.getInstanceId().getMostSignificantBits() ^ enemySet.enemySetId().hashCode())
                    .nextDouble() < ModEquipmentConfig.DUNGEON_LOST_TRANSPORT_CHANCE.get();

        boolean firstBoss = node.type() == NodeData.NodeType.BOSS && instance.freezeBossHistory(node.nodeId());
        if (firstBoss) DungeonInstanceManager.get(dungeonLevel).setDirty();
        if (node.enemies().startsWith("main_")) {
            // 主线按名单顺序分散出场。各舰独立建组，不跟随首舰或跨组共享仇恨。
            if (enemySet.flagship() != null) allEntries.addFirst(allEntries.removeLast());
            int wave = instance.getNodeWave(node.nodeId());
            int[][] points = wavePositions(node, wave);
            int count = allEntries.stream().mapToInt(SpawnEntry::count).sum();
            int slot = 0;
            for (var entry : allEntries) for (int i = 0; i < entry.count(); i++) {
                int[] point = points[slot % points.length];
                BlockPos center = instance.getNodeSpawnPos(node.nodeId()).offset(point[0], 0, point[1]);
                spawned.addAll(spawnFleet(dungeonLevel, instance, node, center, 0,
                        List.of(new SpawnEntry(entry.entityId(), 1, entry.isFlagship())), FormationType.SINGLE_LINE,
                        true, lostTransport && slot == count - 1, slot));
                slot++;
            }
            if (!spawned.isEmpty()) instance.recordEnemySpawn(node.nodeId(), instance.getEnemySpawnPos(node.nodeId()));
        } else if (node.escort() != null) {
            spawned.addAll(spawnEscortWaveGroups(dungeonLevel, instance, node, enemySet, allEntries,
                    escortRoute, escortProgress, lostTransport));
        } else {
            spawned.addAll(spawnGroups(dungeonLevel, instance, node, enemySet, allEntries,
                    instance.getEnemySpawnPos(node.nodeId()), NORMAL_FLEET_RADIUS, lostTransport));
        }

        if (spawned.isEmpty()) {
            PiranPort.LOGGER.warn("Node '{}' produced 0 entities", node.nodeId());
            recoverEmptyBattle(dungeonLevel, instance, node);
        }

        if (firstBoss && stage != null && !spawned.isEmpty()) {
            DungeonSupport.launch(dungeonLevel, instance, stage, node, spawned);
        }
        // 决策/副本/07：BOSS 节点注册防卡 tick 调度器
        if (node.type() == NodeData.NodeType.BOSS && enemySet.flagship() != null) {
            com.piranport.dungeon.BossAntiStuckScheduler.register(instance, node, spawned);
            com.piranport.dungeon.event.DungeonBossBroadcast.trackBoss(instance, node, spawned,
                    enemySet.flagship().entity());
        }

        com.piranport.dungeon.saved.DungeonObjectiveData.get(dungeonLevel)
                .register(instance.getInstanceId(), node.nodeId(), spawned);
        TerrainGenerationProgress.onEnemiesSpawned(instance, node, spawned.size(),
                enemySet.enemySetId());
        return spawned;
    }

    /**
     * 《副本/00》多人波次：本波判定已全灭且快照总波数未打完时，刷出下一波（同一敌人列表）并返回 true；
     * 已是最后一波返回 false，由调用方走正常清场。
     */
    public static boolean trySpawnNextWave(ServerLevel dungeonLevel, DungeonInstance instance, NodeData node) {
        int wave = instance.getNodeWave(node.nodeId());
        int total = instance.getNodeWaveTotal(node.nodeId());
        if (wave >= total) return false;
        instance.setNodeWave(node.nodeId(), wave + 1);
        DungeonInstanceManager.get(dungeonLevel).setDirty();
        List<Entity> spawned = spawnEnemies(dungeonLevel, instance, node);
        // 空场兜底由 spawnEnemies 处理，到达类节点继续等目标，不能再走清场结算。
        PiranPort.LOGGER.debug("Node {} wave {}/{} spawned {} entities", node.nodeId(), wave + 1, total, spawned.size());
        return true;
    }

    /** 普通编队集中出生于对角，随后先向节点中心航行。 */
    static final int NORMAL_FLEET_RADIUS = 6;

    static Vec3 fleetPosition(BlockPos center, int radius, double angle) {
        return new Vec3(center.getX() + Math.cos(angle) * radius, DungeonConstants.SPAWN_Y,
                center.getZ() + Math.sin(angle) * radius);
    }

    /** 护航路径和侧翼维持原有范围及边界余量。 */
    private static final int FLEET_SPAWN_RADIUS = DungeonConstants.NODE_AREA_SIZE * 30 / 128;

    /**
     * 护航波次：旗舰全部放在路径前方；其余非旗舰按一半/一半分到路径与侧翼，
     * 单数的那一个随波次奇偶交替落在两侧，使两侧长期平衡。
     */
    private static List<Entity> spawnEscortWaveGroups(ServerLevel dungeonLevel, DungeonInstance instance,
                                                       NodeData node, EnemySetData enemySet,
                                                       List<SpawnEntry> allEntries,
                                                       @Nullable EscortRoute escortRoute, double progress,
                                                       boolean lostTransport) {
        int wave = instance.getNodeWave(node.nodeId());
        List<SpawnEntry> pathEntries = new ArrayList<>();
        List<SpawnEntry> flankEntries = new ArrayList<>();
        for (SpawnEntry e : allEntries) {
            if (e.isFlagship) {
                pathEntries.add(e);
                continue;
            }
            int onPath = e.count / 2 + ((e.count & 1) == 1 && (wave & 1) == 1 ? 1 : 0);
            int onFlank = e.count - onPath;
            if (onPath > 0) pathEntries.add(new SpawnEntry(e.entityId, onPath, false));
            if (onFlank > 0) flankEntries.add(new SpawnEntry(e.entityId, onFlank, false));
        }

        double sideSign = dungeonLevel.getRandom().nextBoolean() ? 1.0 : -1.0;
        EscortSpawnCenters centers = escortSpawnCenters(instance, node, escortRoute, progress, sideSign);

        // 迷路运输舰只替换非空那一侧的末位，避免两侧各替换一次导致概率翻倍
        boolean onPath = !pathEntries.isEmpty();
        List<Entity> spawned = new ArrayList<>(spawnGroups(dungeonLevel, instance, node, enemySet,
                pathEntries, centers.path(), FLEET_SPAWN_RADIUS, lostTransport && onPath));
        spawned.addAll(spawnGroups(dungeonLevel, instance, node, enemySet,
                flankEntries, centers.flank(), FLEET_SPAWN_RADIUS, lostTransport && !onPath));
        return spawned;
    }

    private record EscortSpawnCenters(BlockPos path, BlockPos flank) {}

    private static EscortSpawnCenters escortSpawnCenters(DungeonInstance instance, NodeData node,
                                                          @Nullable EscortRoute route, double progress, double sideSign) {
        BlockPos start = instance.getEnemySpawnPos(node.nodeId());
        if (route == null) {
            route = EscortRoute.straight(new Vec3(start.getX() + 0.5, start.getY(), start.getZ() + 0.5),
                    EscortRuntime.targetPoint(instance, node));
        }
        var anchors = EscortWaveGeometry.anchors(route, progress, ModCommonConfig.ESCORT_WAVE_AHEAD_DISTANCE.get(),
                ModCommonConfig.ESCORT_WAVE_FLANK_OFFSET.get(), sideSign);
        BlockPos center = instance.getNodeSpawnPos(node.nodeId());
        return new EscortSpawnCenters(clampAnchor(center, anchors.pathX(), anchors.pathZ()),
                clampAnchor(center, anchors.flankX(), anchors.flankZ()));
    }

    /** 左右侧翼随机选择，放行前准备两边首波都可能用到的出生区块。 */
    static void forEachInitialEscortSpawnArea(DungeonInstance instance, NodeData node,
                                               java.util.function.ObjIntConsumer<BlockPos> visit) {
        var left = escortSpawnCenters(instance, node, null, 0, -1);
        var right = escortSpawnCenters(instance, node, null, 0, 1);
        visit.accept(left.path(), FLEET_SPAWN_RADIUS);
        visit.accept(left.flank(), FLEET_SPAWN_RADIUS);
        visit.accept(right.flank(), FLEET_SPAWN_RADIUS);
    }

    /** 将刷怪锚点约束在本节点内，给整个编队和边界墙留出余量。 */
    private static BlockPos clampAnchor(BlockPos center, double x, double z) {
        int margin = DungeonConstants.NODE_AREA_SIZE / 2 - FLEET_SPAWN_RADIUS;
        int minX = center.getX() - margin + 1;
        int maxX = center.getX() + margin - 2;
        int minZ = center.getZ() - margin + 1;
        int maxZ = center.getZ() + margin - 2;
        int cx = Math.max(minX, Math.min(maxX, (int) Math.round(x)));
        int cz = Math.max(minZ, Math.min(maxZ, (int) Math.round(z)));
        return new BlockPos(cx, DungeonConstants.SPAWN_Y, cz);
    }

    /** 区分潜艇与水面舰，各自成队生成；潜艇不参与水面舰队形。 */
    private static List<Entity> spawnGroups(ServerLevel dungeonLevel, DungeonInstance instance, NodeData node,
                                            EnemySetData enemySet, List<SpawnEntry> entries,
                                            BlockPos center, int spawnRadius, boolean lostTransport) {
        List<Entity> out = new ArrayList<>();
        List<SpawnEntry> surfaceEntries = new ArrayList<>();
        List<SpawnEntry> subEntries = new ArrayList<>();
        for (SpawnEntry e : entries) {
            if (e.entityId.contains("submarine")) {
                subEntries.add(e);
            } else {
                surfaceEntries.add(e);
            }
        }

        FormationType formation = parseFormation(enemySet.formation());
        if (!surfaceEntries.isEmpty()) {
            out.addAll(spawnFleet(dungeonLevel, instance, node, center, spawnRadius,
                    surfaceEntries, formation, true, lostTransport, 0));
        }
        if (!subEntries.isEmpty()) {
            out.addAll(spawnFleet(dungeonLevel, instance, node, center, spawnRadius,
                    subEntries, FormationType.SINGLE_LINE, false, lostTransport && surfaceEntries.isEmpty(), 0));
        }
        if (!out.isEmpty()) instance.recordEnemySpawn(node.nodeId(), center);
        return out;
    }

    /** 按策划规则排序后生成编队 */
    private static List<Entity> spawnFleet(ServerLevel dungeonLevel, DungeonInstance instance, NodeData node,
                                            BlockPos center, int spawnRadius,
                                            List<SpawnEntry> entries, FormationType formation, boolean sortBySize,
                                            boolean replaceLastWithLostTransport, int startIndex) {
        List<Entity> fleet = new ArrayList<>();

        // 展开为个体列表
        List<EntitySpec> specs = new ArrayList<>();
        for (SpawnEntry e : entries) {
            for (int i = 0; i < e.count(); i++) {
                specs.add(new EntitySpec(e.entityId, e.isFlagship, false));
            }
        }

        // 排序：大船在前、同舰种高级在前
        if (sortBySize && specs.size() > 1) {
            specs.sort(Comparator.comparingInt(EntitySpec::weight).reversed());
        }

        if (specs.isEmpty()) return fleet;

        // 迷路的运输舰：替换最后一位；旗舰（Boss / 清场判定对象）不替换。
        if (replaceLastWithLostTransport && !specs.get(specs.size() - 1).isFlagship()) {
            specs.set(specs.size() - 1, new EntitySpec(LOST_TRANSPORT_ENTITY, false, true));
        }

        // 创建 FleetGroup
        UUID groupId = UUID.randomUUID();
        FleetGroupManager mgr = FleetGroupManager.get(dungeonLevel);
        FleetGroup group = mgr.createGroup(groupId);
        group.setFormation(formation);

        // 逐个生成
        double angleStep = (2.0 * Math.PI) / specs.size();
        double baseAngle = dungeonLevel.getRandom().nextDouble() * Math.PI * 2;
        boolean bossLeads = false;
        int suppression = node.type() == NodeData.NodeType.BOSS && sortBySize
                ? DungeonSupport.suppression(instance, node) : 0;
        int escortIndex = Math.max(0, startIndex - 1);

        for (int i = 0; i < specs.size(); i++) {
            EntitySpec spec = specs.get(i);
            boolean weakened = spec.isFlagship ? suppression >= 3 : ++escortIndex <= Math.min(2, suppression);
            String id = spec.entityId;
            boolean halve = weakened && spec.isFlagship;
            if (weakened && !spec.isFlagship && id.startsWith("piranportr:deep_ocean_high_")) {
                String basic = id.replace("deep_ocean_high_", "deep_ocean_");
                if (BuiltInRegistries.ENTITY_TYPE.containsKey(ResourceLocation.parse(basic))) id = basic;
                else halve = true;
            }
            Entity entity = createEntity(dungeonLevel, id);
            if (entity == null) continue;

            applyDungeonDifficulty(entity, instance, node);
            if (spec.lostTransport()) {
                entity.addTag(LOST_TRANSPORT_TAG);
                entity.setCustomName(net.minecraft.network.chat.Component.translatable("entity.piranportr.lost_transport"));
                entity.setCustomNameVisible(true);
            }

            // 初始位置：在编队队形中均匀分布（后续由 FollowLeaderGoal 微调）
            double angle = baseAngle + angleStep * i;
            Vec3 position = fleetPosition(center, spawnRadius, angle);
            double ex = position.x;
            double ez = position.z;
            entity.setPos(ex, DungeonConstants.SPAWN_Y, ez);

            if (spec.isFlagship) {
                entity.addTag("dungeon_flagship");
                if (node.type() == NodeData.NodeType.BOSS) {
                    DungeonNodeOverrides.applyBossStats(entity, instance.getStageId(), node.nodeId());
                }
            }

            if (halve && entity instanceof net.minecraft.world.entity.LivingEntity living) {
                var max = living.getAttribute(Attributes.MAX_HEALTH);
                if (max != null) {
                    max.setBaseValue(Math.max(1, max.getBaseValue() * 0.5));
                    living.setHealth(living.getMaxHealth());
                }
            }
            if (entity instanceof AbstractDeepOceanEntity abyssal) {
                // Dungeon ships must not be cleaned up by the vanilla mob
                // distance/peaceful despawn rules while the node is active.
                abyssal.addTag("piranport_dungeon");
                abyssal.setFleetGroupId(groupId);
            }

            if (entity instanceof net.minecraft.world.entity.Mob mob) {
                net.neoforged.neoforge.event.EventHooks.finalizeMobSpawn(mob, dungeonLevel,
                        dungeonLevel.getCurrentDifficultyAt(blockPos(ex, ez)),
                        net.minecraft.world.entity.MobSpawnType.STRUCTURE, null);
                mob.setPersistenceRequired();
            }

            entity.addTag("dungeon_instance_" + instance.getInstanceId());
            entity.addTag("dungeon_node_" + node.nodeId());
            // 护航拦截点和区块票由 DungeonFleetApproach.onJoin 统一处理，兼容旧快照。
            if (node.escort() == null && entity instanceof net.minecraft.world.entity.Mob mob) {
                DungeonFleetApproach.prepare(mob, instance.getNodeSpawnPos(node.nodeId()));
            }
            if (dungeonLevel.addFreshEntity(entity)) {
                fleet.add(entity);
                if (node.escort() == null && entity instanceof net.minecraft.world.entity.Mob) {
                    DungeonFleetApproach.track(dungeonLevel, instance, node.nodeId(), entity);
                }
                if (entity instanceof AbstractDeepOceanEntity abyssal) {
                    if (abyssal instanceof DeepOceanBossEntity && !bossLeads) {
                        bossLeads = true;
                        group.setLeaderUuid(abyssal.getUUID());
                    } else {
                        mgr.addMember(groupId, abyssal.getUUID());
                    }
                }
            } else {
                PiranPort.LOGGER.warn("副本 {} 节点 {} 无法生成敌人 {} 于 {}", instance.getInstanceId(),
                        node.nodeId(), spec.entityId(), entity.blockPosition());
            }
        }

        return fleet;
    }

    /** 《经济/01》迷路的运输舰：复用补给舰战斗数据，靠该标签识别并改掉落。 */
    public static final String LOST_TRANSPORT_TAG = "piranport_lost_transport";
    private static final String LOST_TRANSPORT_ENTITY = "piranportr:deep_ocean_supply";

    /**
     * 《副本/00》缩放：difficulty_scale（节点级优先、关卡级兜底）同时作用于血量与伤害；
     * 人数倍率只作用于血量。装甲（ARMOR 属性）不缩放。
     * 伤害不改 ATTACK_DAMAGE：舰炮/鱼雷伤害走射弹参数，改由 {@link
     * com.piranport.dungeon.event.DungeonDamageScaleHandler} 在受击时按来源乘倍率。
     */
    private static void applyDungeonDifficulty(Entity entity, DungeonInstance instance, NodeData node) {
        if (!(entity instanceof net.minecraft.world.entity.LivingEntity living)) return;
        var stage = DungeonRegistry.INSTANCE.stageFor(instance);
        double scale = DungeonScaling.effectiveDifficulty(node.difficultyScale(),
                stage == null ? 1.0 : stage.difficultyScale());
        double playerScale = DungeonScaling.healthScale(instance.getNodePlayerCount(node.nodeId()));

        AttributeInstance health = living.getAttribute(Attributes.MAX_HEALTH);
        double hpScale = entity instanceof AbstractDeepOceanEntity abyssal && abyssal.keepsFixedHealth()
                ? 1.0 : scale;
        if (health != null) {
            health.setBaseValue(Math.max(1.0, health.getBaseValue() * hpScale * playerScale));
            living.setHealth(living.getMaxHealth());
        }
        com.piranport.dungeon.event.DungeonDamageScaleHandler.setDamageScale(entity, scale);
    }

    private static BlockPos blockPos(double x, double z) {
        return new BlockPos((int) Math.round(x), DungeonConstants.SPAWN_Y, (int) Math.round(z));
    }

    private static FormationType parseFormation(String formationStr) {
        if (formationStr == null || formationStr.isEmpty()) return FormationType.SINGLE_LINE;
        return switch (formationStr.toLowerCase()) {
            case "double_line", "复纵阵", "double" -> FormationType.DOUBLE_LINE;
            case "wheel", "轮型阵" -> FormationType.WHEEL;
            case "single_horizontal", "单横阵", "horizontal" -> FormationType.SINGLE_HORIZONTAL;
            default -> FormationType.SINGLE_LINE;
        };
    }

    private static void recoverEmptyBattle(ServerLevel dungeonLevel, DungeonInstance instance, NodeData node) {
        // 迂回允许完全不配敌人。护航也只看运输船是否到达，空场不能代替目标完成。
        if (node.completesByArrival()) return;
        BlockPos spawn = instance.getNodeSpawnPos(node.nodeId());
        com.piranport.dungeon.block.PortalStructureHelper.buildPortalStructure(
                dungeonLevel, spawn.below(), instance.getInstanceId(), node.nodeId());
    }

    /**
     * Returns null when the entity type is not registered. Callers must treat null
     * as "skip" rather than substituting an untagged fallback entity, since that
     * would never trigger node completion handlers.
     */
    public static Entity createEntity(ServerLevel level, String entityId) {
        ResourceLocation rl = ResourceLocation.tryParse(entityId);
        if (rl == null) {
            PiranPort.LOGGER.warn("Invalid entity ID: {}", entityId);
            return null;
        }
        Optional<EntityType<?>> type = BuiltInRegistries.ENTITY_TYPE.getOptional(rl);
        if (type.isEmpty()) {
            PiranPort.LOGGER.warn("Entity type not found: {}, skipping (no fallback)", entityId);
            return null;
        }
        return type.get().create(level);
    }

    /**
     * 舰种权重：数值越大越靠前（大船在前；同舰种内高级在前）。
     *
     * <p>高级档必须略高于同级低级档，否则会落到 default 10 而沉到潜艇后面。
     * 特殊 Boss（信浓/大凤/瑞鹤）按 Boss 领队处理，给高于同级航母的权重；
     * 运输舰由护航运行时单独生成，这里的权重只用于编队兜底。</p>
     */
    private static int entityWeight(String entityId) {
        return switch (entityId) {
            case "piranportr:deep_ocean_flagship" -> 100;
            // 特殊 Boss 航母：Boss 应领队
            case "piranportr:deep_ocean_shinano" -> 98;
            case "piranportr:deep_ocean_taihou" -> 97;
            case "piranportr:deep_ocean_zuikaku" -> 96;
            case "piranportr:deep_ocean_high_battleship" -> 94;
            case "piranportr:deep_ocean_battleship" -> 92;
            case "piranportr:deep_ocean_armored_carrier" -> 88;
            case "piranportr:deep_ocean_high_carrier" -> 87;
            case "piranportr:deep_ocean_carrier" -> 86;
            case "piranportr:deep_ocean_high_battle_cruiser" -> 84;
            case "piranportr:deep_ocean_battle_cruiser" -> 83;
            case "piranportr:deep_ocean_high_light_carrier" -> 76;
            case "piranportr:deep_ocean_light_carrier" -> 74;
            case "piranportr:deep_ocean_high_heavy_cruiser" -> 68;
            case "piranportr:deep_ocean_heavy_cruiser" -> 66;
            case "piranportr:deep_ocean_high_air_defense_destroyer" -> 57;
            case "piranportr:deep_ocean_guided_destroyer",
                 "piranportr:deep_ocean_air_destroyer",
                 "piranportr:deep_ocean_air_defense_destroyer" -> 55;
            case "piranportr:deep_ocean_high_torpedo_cruiser",
                 "piranportr:deep_ocean_high_light_cruiser" -> 52;
            case "piranportr:deep_ocean_torpedo_cruiser",
                 "piranportr:deep_ocean_light_cruiser" -> 50;
            case "piranportr:deep_ocean_high_destroyer" -> 42;
            case "piranportr:deep_ocean_destroyer" -> 40;
            case "piranportr:deep_ocean_supply" -> 30;
            case "piranportr:deep_ocean_high_submarine" -> 22;
            case "piranportr:deep_ocean_submarine" -> 20;
            default -> 10;
        };
    }

    private record SpawnEntry(String entityId, int count, boolean isFlagship) {}
    private record EntitySpec(String entityId, boolean isFlagship, boolean lostTransport) {
        int weight() { return entityWeight(entityId); }
    }

    /**
     * Clears all blocks and entities in an instance's region.
     */
    public static void cleanupRegion(ServerLevel dungeonLevel, DungeonInstance instance) {
        int originX = instance.getRegionOriginX();
        int originZ = instance.getRegionOriginZ();
        int size = DungeonConstants.REGION_SIZE;

        net.minecraft.world.phys.AABB regionBox = new net.minecraft.world.phys.AABB(
                originX, -64, originZ, originX + size, 320, originZ + size);

        // P1修复: 清理所有副本专属实体类型，防止实体泄漏
        dungeonLevel.getEntitiesOfClass(
                com.piranport.dungeon.entity.DungeonPortalEntity.class, regionBox,
                portal -> instance.getInstanceId().equals(portal.getInstanceId()))
                .forEach(net.minecraft.world.entity.Entity::discard);
        dungeonLevel.getEntitiesOfClass(
                com.piranport.dungeon.entity.LootShipEntity.class, regionBox)
                .forEach(net.minecraft.world.entity.Entity::discard);

        // 清理带副本标签的脚本生成实体
        String instanceTag = "dungeon_instance_" + instance.getInstanceId();
        java.util.List<net.minecraft.world.entity.Entity> tagged = new java.util.ArrayList<>();
        dungeonLevel.getEntities().get(regionBox, entity -> {
            if (!(entity instanceof ServerPlayer) && entity.getTags().contains(instanceTag)) {
                tagged.add(entity);
            }
        });
        tagged.forEach(entity -> clearForRestart(dungeonLevel, entity));

        // 其他实体也随副本重置，养成随从带着装备和状态撤回书台。
        java.util.List<net.minecraft.world.entity.Entity> remaining = new java.util.ArrayList<>();
        dungeonLevel.getEntities().get(regionBox, entity -> {
            if (!(entity instanceof net.minecraft.server.level.ServerPlayer)) {
                remaining.add(entity);
            }
        });
        remaining.forEach(entity -> clearForRestart(dungeonLevel, entity));
    }

    private static void clearForRestart(ServerLevel level, net.minecraft.world.entity.Entity entity) {
        if (entity instanceof com.piranport.npc.shipgirl.ShipGirlEntity girl && girl.isRaisedFollower()) {
            com.piranport.npc.follower.DungeonFollowerManager.retreatToAnchor(girl, level);
        } else {
            entity.discard();
        }
    }
}
