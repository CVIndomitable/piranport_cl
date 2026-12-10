package com.piranport.dungeon.instance;

import com.piranport.PiranPort;
import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.event.DungeonEventHandler;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;

/** 每个存档独立的空闲地形队列。区块进度由节点存档负责，队列可在重启后重建。 */
@EventBusSubscriber(modid = PiranPort.MOD_ID)
public final class IdleTerrainScheduler {
    record Job(StageData stage, NodeData node, boolean entrance) {}

    private Map<String, StageData> stages;
    private int viewDistance;
    private final Deque<Job> queue = new ArrayDeque<>();
    private boolean running;
    private long tickStart;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTickStart(ServerTickEvent.Pre event) {
        long now = System.nanoTime();
        DungeonInstanceManager.get(event.getServer().overworld()).idleTerrain.tickStart = now;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTickEnd(ServerTickEvent.Post event) {
        var server = event.getServer();
        ServerLevel dungeon = DungeonEventHandler.getDungeonLevel(server);
        if (dungeon == null) return;
        var manager = DungeonInstanceManager.get(server.overworld());
        var scheduler = manager.idleTerrain;
        // 原版采样在 Post 之前结束，把入场队列和其他模组已用的刻末时间也计入负载。
        scheduler.running = shouldRun(scheduler.running, System.nanoTime() - scheduler.tickStart);
        if (!scheduler.running) return;
        scheduler.advance(dungeon, manager);
        scheduler.running = shouldRun(true, System.nanoTime() - scheduler.tickStart);
    }

    static boolean shouldRun(boolean running, long nanos) {
        if (nanos < 25_000_000L) return true;
        if (nanos > 40_000_000L) return false;
        return running;
    }

    void invalidate() {
        stages = null;
    }

    private void advance(ServerLevel dungeon, DungeonInstanceManager manager) {
        Map<String, StageData> current = DungeonRegistry.INSTANCE.getAllStages();
        int distance = dungeon.getServer().getPlayerList().getViewDistance();
        if (stages != current || viewDistance != distance) {
            stages = current;
            viewDistance = distance;
            queue.clear();
            enqueue(queue, current);
        }
        Job job = queue.peekFirst();
        if (job == null) return;
        DungeonInstance instance = manager.prebuildFor(job.stage().stageId());
        if (TerrainGenerationPipeline.tickIdle(dungeon, instance, job.node(), job.entrance())) {
            queue.removeFirst();
            if (queue.isEmpty()) {
                PiranPort.LOGGER.info("[副本预生成] 全部 {} 个关卡的节点地形已就绪", current.size());
            } else if (job.entrance() && !queue.getFirst().entrance()) {
                PiranPort.LOGGER.info("[副本预生成] 全部 {} 个关卡的入口已就绪，开始补全节点", current.size());
            }
        }
    }

    static void enqueue(Deque<Job> queue, Map<String, StageData> stages) {
        List<StageData> ordered = stages.values().stream().sorted(Comparator.comparing(StageData::stageId)).toList();
        for (StageData stage : ordered) {
            queue.addLast(new Job(stage, stage.nodes().get(stage.startNode()), true));
        }
        for (StageData stage : ordered) {
            stage.nodes().values().stream().sorted(Comparator.comparing(NodeData::nodeId))
                    .forEach(node -> queue.addLast(new Job(stage, node, false)));
        }
    }
}
