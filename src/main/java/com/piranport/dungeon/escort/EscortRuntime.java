package com.piranport.dungeon.escort;

import com.piranport.PiranPort;
import com.piranport.dungeon.DungeonConstants;
import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.event.DungeonBossBroadcast;
import com.piranport.dungeon.event.DungeonNodeRouter;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonOceanGenerator;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.instance.NodeBattleField;
import com.piranport.dungeon.instance.TerrainGenerationPipeline;
import com.piranport.dungeon.saved.DungeonObjectiveData;
import com.piranport.entity.EscortTransportEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 《副本/12》护航节点的副本侧运行时：刷运输船、为运输船规划航线、判定抵达、失败时重置本节点。
 *
 * <p>运输船只靠实体标签找回，不在实例存档里存 UUID：区块卸载或重启后仍能按标签接上。
 * 旧档缺航线时由 {@link #tickWaves} 按目标点重新规划。</p>
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = "piranportr")
public final class EscortRuntime {
    private static final String WAITING = "piranport_waiting";
    private static final String DEFENSE = "piranport_buoy";

    @net.neoforged.bus.api.SubscribeEvent
    public static void launch(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()
                || !(event.getTarget() instanceof EscortTransportEntity ship) || !ship.getTags().contains(WAITING)
                || ship.getTags().contains(DEFENSE) || !player.canInteractWithEntity(ship, 0)) return;
        var instance = DungeonInstanceManager.get(player.serverLevel()).getInstanceForPlayer(player);
        if (instance == null || instance.getState() != DungeonInstance.State.ACTIVE
                || !ship.getTags().contains(instanceTag(instance))) return;
        var stage = DungeonRegistry.INSTANCE.stageFor(instance);
        if (stage == null) return;
        for (var node : stage.nodes().values()) {
            if (node.escort() == null || !ship.getTags().contains(nodeTag(node.nodeId()))
                    || instance.getClearedNodes().contains(node.nodeId())) continue;
            if (!ship.removeTag(WAITING)) return;
            ship.setCustomName(null);
            ship.setCustomNameVisible(false);
            ship.setInvulnerable(false);
            ship.setNoGravity(false);
            ship.setEscortTarget(targetPoint(instance, node));
            NodeBattleField.spawnEnemies(player.serverLevel(), instance, node);
            hint(player.serverLevel(), instance, node, "wave1", 1, instance.getNodeWaveTotal(node.nodeId()));
            return;
        }
    }

    public static void defend(ServerLevel level, DungeonInstance instance, NodeData node) {
        BlockPos center = instance.getNodeSpawnPos(node.nodeId());
        if (!(findTransport(level, instance, node.nodeId()) instanceof EscortTransportEntity buoy)) return;
        buoy.setDeltaMovement(Vec3.ZERO);
        buoy.setPos(Vec3.atBottomCenterOf(center));
        if (buoy.getTags().contains(WAITING)) {
            if (level.players().stream().noneMatch(p -> p.isAlive() && !p.isSpectator()
                    && instance.getPlayerUuids().contains(p.getUUID()) && p.distanceToSqr(buoy) <= 256)) return;
            buoy.removeTag(WAITING);
            buoy.setInvulnerable(false);
            buoy.setEscortTarget(buoy.position());
            NodeBattleField.spawnEnemies(level, instance, node);
            return;
        }
        if (!DungeonObjectiveData.get(level).defeated(instance.getInstanceId(), node.nodeId(), true)) return;
        var state = buoy.getPersistentData();
        if (instance.getNodeWave(node.nodeId()) < instance.getNodeWaveTotal(node.nodeId())) {
            int wait = state.getInt("WaveWait") + 1;
            state.putInt("WaveWait", wait);
            if (wait < 240) return;
            state.remove("WaveWait");
            NodeBattleField.trySpawnNextWave(level, instance, node);
        } else {
            com.piranport.dungeon.block.PortalStructureHelper.buildPortalStructure(level, center,
                    instance.getInstanceId(), node.nodeId());
        }
    }


    public static final String TRANSPORT_TAG = "piranport_escort_transport";

    /** 寻路单元边长（格）。运输船约 2 格宽，单元取 4 格才能在航线上留出余量。 */
    private static final int CELL_SIZE = 4;
    private static final int NODE_HALF = DungeonConstants.NODE_AREA_SIZE / 2;
    private static final int CELLS = DungeonConstants.NODE_AREA_SIZE / CELL_SIZE;

    private EscortRuntime() {}

    /** 玩家首次进入护航节点时刷新运输船于节点中心，并登记 Boss 条。 */
    public static void spawnTransport(ServerLevel level, DungeonInstance instance, NodeData node) {
        NodeData.EscortSpec spec = node.escort();
        if (spec == null && !node.defense()) return;
        Entity transport = NodeBattleField.createEntity(level, spec == null ? "piranportr:deep_ocean_transport" : spec.entityId());
        if (transport == null) return;

        BlockPos center = instance.legacyLayout() ? instance.getEnemySpawnPos(node.nodeId())
                : instance.getNodeSpawnPos(node.nodeId()).offset(-136, 0, 0);
        if (node.defense()) {
            center = instance.getNodeSpawnPos(node.nodeId());
            transport.addTag(DEFENSE);
            transport.setNoGravity(true);
            transport.setCustomName(net.minecraft.network.chat.Component.translatable("dungeon.piranportr.buoy"));
            transport.setCustomNameVisible(true);
        }
        transport.setPos(center.getX() + 0.5, DungeonConstants.SPAWN_Y, center.getZ() + 0.5);
        transport.addTag(instanceTag(instance));
        transport.addTag(nodeTag(node.nodeId()));
        transport.addTag(TRANSPORT_TAG);
        transport.addTag("piranport_dungeon");
        if (!instance.legacyLayout()) {
            transport.setNoGravity(true);
            transport.addTag(WAITING);
            transport.setInvulnerable(true);
        } else if (transport instanceof EscortTransportEntity ship) {
            ship.setEscortTarget(targetPoint(instance, node));
        }
        level.addFreshEntity(transport);
        DungeonBossBroadcast.trackEscort(instance, transport, node.nodeId());
    }

    /** 当前护航节点的运输船已抵达目标点（碰撞箱边缘到达目标点中心）。 */
    public static boolean hasArrived(ServerLevel level, DungeonInstance instance, NodeData node) {
        return findTransport(level, instance, node.nodeId()) instanceof EscortTransportEntity ship
                && ship.hasArrived();
    }

    private static void hint(ServerLevel level, DungeonInstance instance, NodeData node, String key, Object... args) {
        var message = Component.translatable("hud.piranportr.dungeon.escort." + key, args);
        for (ServerPlayer player : DungeonInstanceManager.get(level).getPresentPlayers(instance, level.getServer())) {
            if (player.level() == level && node.nodeId().equals(instance.nodeAt(player.blockPosition()))) {
                player.displayClientMessage(message, true);
            }
        }
    }

    static boolean atWaveLine(int spawned, int total, double progress, boolean waiting) {
        return spawned < total && (waiting || progress >= (spawned == 1 ? 0.45 : 0.75));
    }

    /** 固定航线按起点累计里程触发，已停船时即使受到击退也不丢失触发状态。 */
    public static void tickWaves(ServerLevel level, DungeonInstance instance, NodeData node) {
        if (node.escort() == null || !(findTransport(level, instance, node.nodeId()) instanceof EscortTransportEntity ship)) return;
        boolean remind = level.getGameTime() % 40 == 0;
        if (ship.getTags().contains(WAITING)) {
            if (!ship.hasCustomName()) {
                ship.setCustomName(Component.translatable("hud.piranportr.dungeon.escort.launch"));
                ship.setCustomNameVisible(true);
            }
            if (remind) hint(level, instance, node, "ready");
            return;
        }

        // 新地图 S 到 G 是预留的直水道，避免网格寻路把临近水格误作终点。
        boolean fixedRoute = !instance.legacyLayout() && node.enemies() != null && node.enemies().startsWith("main_");
        if (!fixedRoute) refreshRoute(level, instance, node, ship);
        else if (ship.getEscortRoute() != null) ship.setEscortRoute(null);
        if (ship.hasArrived()) return;
        EscortRoute route = ship.getEscortRoute();
        if (!fixedRoute && route == null) return;
        double progress = !fixedRoute ? route.progress(ship.getX(), ship.getZ())
                : (ship.getX() - instance.getNodeSpawnPos(node.nodeId()).getX() + 135.5) / 320;
        int spawned = instance.getNodeWave(node.nodeId());
        int total = instance.getNodeWaveTotal(node.nodeId());
        boolean waiting = ship.getTags().contains("piranport_wait_clear");
        if (!atWaveLine(spawned, total, progress, waiting)) {
            if (remind && fixedRoute) {
                boolean warning = spawned < total && progress >= (spawned == 1 ? 0.45 : 0.75) - 24.0 / 320;
                String key = warning ? "incoming" + (spawned + 1) : spawned == total ? "finish" : "wave" + spawned;
                hint(level, instance, node, key, spawned, total);
            }
            return;
        }
        if (!DungeonObjectiveData.get(level).defeated(instance.getInstanceId(), node.nodeId(), true)) {
            if (!waiting || remind) hint(level, instance, node, "clear", spawned, total);
            ship.addTag("piranport_wait_clear");
            ship.setDeltaMovement(Vec3.ZERO);
            return;
        }
        ship.removeTag("piranport_wait_clear");

        instance.setNodeWave(node.nodeId(), spawned + 1);
        DungeonInstanceManager.get(level).setDirty();
        NodeBattleField.spawnEnemies(level, instance, node, route, progress);
        hint(level, instance, node, "wave" + (spawned + 1), spawned + 1, total);
    }

    /**
     * 航线过期（100 tick 或卡住）或尚无航线时重新规划。地形未就绪时不规划，船先按直线驶向目标。
     */
    private static void refreshRoute(ServerLevel level, DungeonInstance instance, NodeData node,
                                     EscortTransportEntity ship) {
        EscortRoute current = ship.getEscortRoute();
        if (current != null && !current.advanceClock(ship.getX(), ship.getZ())) return;
        if (!TerrainGenerationPipeline.isReady(level, instance, node)) return;

        EscortRoute next = planRoute(level, instance, node, ship.position(), targetPoint(instance, node));
        if (next.unreachable() && (current == null || !current.unreachable())) {
            PiranPort.LOGGER.warn("Escort node {}: no water route to target, transport falls back to a straight line",
                    node.nodeId());
        }
        ship.setEscortRoute(next);
    }

    /**
     * 以节点出生中心为原点、{@link #CELL_SIZE} 格为单元，把节点区域按“整单元都是海水”判可通行，
     * 再交给 {@link EscortPathPlanner} 寻路。航线从船当前位置出发，路径点之后接上目标点。
     */
    private static EscortRoute planRoute(ServerLevel level, DungeonInstance instance, NodeData node,
                                         Vec3 from, Vec3 target) {
        BlockPos center = instance.getNodeSpawnPos(node.nodeId());
        int minX = center.getX() - NODE_HALF;
        int minZ = center.getZ() - NODE_HALF;
        boolean[][] passable = new boolean[CELLS][CELLS];
        for (int i = 0; i < CELLS; i++) {
            for (int j = 0; j < CELLS; j++) {
                passable[i][j] = isWaterCell(level, minX + i * CELL_SIZE, minZ + j * CELL_SIZE);
            }
        }

        EscortPathPlanner.Cell start = cellOf(from.x, from.z, minX, minZ);
        EscortPathPlanner.Cell goal = cellOf(target.x, target.z, minX, minZ);
        List<EscortPathPlanner.Cell> cells = EscortPathPlanner.plan(passable, start, goal);
        if (cells.isEmpty()) return EscortRoute.unreachable(from, target);

        List<Vec3> points = new ArrayList<>(cells.size() + 1);
        points.add(from);
        for (EscortPathPlanner.Cell cell : cells) {
            points.add(new Vec3(minX + cell.x() * CELL_SIZE + CELL_SIZE / 2.0, target.y,
                    minZ + cell.z() * CELL_SIZE + CELL_SIZE / 2.0));
        }
        // 目标单元可通行时终点用精确目标点，保证抵达判定与原目标一致；否则终点是就近的海面单元中心
        if (cells.get(cells.size() - 1).equals(goal)) {
            points.set(points.size() - 1, target);
        }
        return EscortRoute.planned(points);
    }

    private static boolean isWaterCell(ServerLevel level, int x0, int z0) {
        // 单元按 4 格对齐，整格落在同一区块。读已加载的实际方块，远处按预制海面和节点结构寻路。
        var chunk = level.getChunkSource().getChunkNow(x0 >> 4, z0 >> 4);
        var generator = level.getChunkSource().getGenerator();
        var pos = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < CELL_SIZE; dx++) {
            for (int dz = 0; dz < CELL_SIZE; dz++) {
                int x = x0 + dx, z = z0 + dz;
                boolean water = chunk != null ? chunk.getFluidState(pos.set(x, DungeonConstants.SEA_LEVEL, z)).is(FluidTags.WATER)
                        : generator instanceof DungeonOceanGenerator ocean && ocean.isPlannedWater(x, z);
                if (!water) {
                    return false;
                }
            }
        }
        return true;
    }

    private static EscortPathPlanner.Cell cellOf(double x, double z, int minX, int minZ) {
        int i = clampCell((int) Math.floor((x - minX) / CELL_SIZE));
        int j = clampCell((int) Math.floor((z - minZ) / CELL_SIZE));
        return new EscortPathPlanner.Cell(i, j);
    }

    private static int clampCell(int index) {
        return Math.max(0, Math.min(CELLS - 1, index));
    }

    /** 节点过关后撤下运输船（它已到达目标或本节点不再需要）。 */
    public static void releaseTransport(ServerLevel level, DungeonInstance instance, String nodeId) {
        Entity transport = findTransport(level, instance, nodeId);
        if (transport != null) transport.discard();
    }

    /**
     * 运输船被击毁：撤掉本节点的敌人与运输船，重新刷新敌人与运输船，并把本实例玩家送回上一节点。
     * 只重置本节点；不发奖励、不推进钥匙进度。
     */
    public static void onTransportLost(ServerLevel level, DungeonInstance instance, String nodeId) {
        StageData stage = DungeonRegistry.INSTANCE.stageFor(instance);
        NodeData node = stage == null ? null : stage.nodes().get(nodeId);
        if (node == null || node.escort() == null && !node.defense()) return;

        // 护航失败是《副本/12》唯一允许重置节点敌人的情况：旧快照随旧敌人一起作废，
        // 否则下次重返会把失败前那批敌人补刷回来。
        com.piranport.dungeon.instance.DungeonNodeSnapshotService.clearNode(
                level, instance.getInstanceId(), nodeId);
        discardNodeEntities(level, instance, nodeId);
        DungeonObjectiveData.get(level).reset(instance.getInstanceId(), nodeId);
        instance.setNodeWave(nodeId, 1);
        DungeonInstanceManager.get(level).setDirty();

        if (instance.legacyLayout()) NodeBattleField.spawnEnemies(level, instance, node);
        spawnTransport(level, instance, node);
        returnPlayersToEntry(level, instance, stage, nodeId);
    }

    private static void discardNodeEntities(ServerLevel level, DungeonInstance instance, String nodeId) {
        String instanceTag = instanceTag(instance);
        String nodeTag = nodeTag(nodeId);
        level.getEntitiesOfClass(Entity.class, instance.nodeBox(level, nodeId),
                e -> e.getTags().contains(instanceTag) && e.getTags().contains(nodeTag))
                .forEach(Entity::discard);
    }

    // 失败回退没有门实体重复触发。按玩家保存待执行请求，离开来源节点后立即失效。
    private record ReturnRequest(DungeonInstance instance, String source, String target) {}
    private static final java.util.Map<java.util.UUID, ReturnRequest> returns = new java.util.HashMap<>();

    @net.neoforged.bus.api.SubscribeEvent
    public static void returnAfterFailure(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        for (var id : List.copyOf(returns.keySet())) {
            var request = returns.get(id);
            var player = event.getServer().getPlayerList().getPlayer(id);
            var instance = request.instance();
            if (player == null || !player.isAlive() || player.isSpectator()
                    || DungeonInstanceManager.get(player.serverLevel()).getInstanceForPlayer(player) != instance
                    || !request.source().equals(instance.nodeAt(player.blockPosition()))) {
                returns.remove(id);
                continue;
            }
            if (com.piranport.dungeon.instance.ArenaSnapshots.prepare(player.serverLevel(), instance, request.target())) {
                returns.remove(id);
                DungeonNodeRouter.teleportToNode(player, instance, request.target(),
                        instance.getPlayerSpawnPos(request.target()), player.getYRot());
            }
        }
    }

    @net.neoforged.bus.api.SubscribeEvent
    public static void stop(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        returns.clear();
    }

    private static void returnPlayersToEntry(ServerLevel level, DungeonInstance instance,
                                             StageData stage, String nodeId) {
        for (ServerPlayer player : DungeonInstanceManager.get(level).getPresentPlayers(instance, level.getServer())) {
            if (com.piranport.dungeon.instance.DungeonNodeBoundary.tile(player.blockPosition())
                    != com.piranport.dungeon.instance.DungeonNodeBoundary.tile(instance.getNodeSpawnPos(nodeId))) continue;
            String path = player.getPersistentData().getString("PiranStationFrom");
            String prefix = instance.getInstanceId() + "/" + nodeId + "/";
            String previous = path.startsWith(prefix) ? path.substring(prefix.length()) : "";
            if (!instance.hasOpenExit(previous) || !stage.getReachableFrom(previous).contains(nodeId)) {
                com.piranport.dungeon.event.DungeonEventHandler.teleportToLectern(player, instance);
            } else {
                returns.put(player.getUUID(), new ReturnRequest(instance, nodeId, previous));
            }
        }
    }

    private static Entity findTransport(ServerLevel level, DungeonInstance instance, String nodeId) {
        String instanceTag = instanceTag(instance);
        String nodeTag = nodeTag(nodeId);
        return level.getEntitiesOfClass(Entity.class, instance.nodeBox(level, nodeId),
                        e -> e.isAlive() && e.getTags().contains(TRANSPORT_TAG)
                                && e.getTags().contains(instanceTag) && e.getTags().contains(nodeTag))
                .stream().findFirst().orElse(null);
    }

    public static Vec3 targetPoint(DungeonInstance instance, NodeData node) {
        BlockPos center = instance.getNodeSpawnPos(node.nodeId());
        int[] offset = node.escort().targetOffset();
        return Vec3.atCenterOf(center.offset(offset[0], offset[1], offset[2]));
    }

    private static String instanceTag(DungeonInstance instance) {
        return "dungeon_instance_" + instance.getInstanceId();
    }

    private static String nodeTag(String nodeId) {
        return "dungeon_node_" + nodeId;
    }
}
