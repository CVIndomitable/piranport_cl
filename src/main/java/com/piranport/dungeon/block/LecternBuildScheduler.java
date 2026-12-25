package com.piranport.dungeon.block;

import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.event.DungeonEventHandler;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.instance.TerrainGenerationPipeline;
import com.piranport.dungeon.instance.TerrainWorkBudget;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.UUID;

/**
 * 插钥匙后的异步建造（策划决策/副本/17 §3.1、§3.2）。
 *
 * <p>建造挂在实例上，不挂在书台方块上：每个服务端 tick 为所有「起点节点尚未建好」的实例推进
 * 起点地形，书台被破坏、钥匙被撤走都不影响。预算与 {@code TerrainEntryQueue} 共用
 * {@code TerrainWorkBudget}。服务器有余量时起点可提高当帧上限。
 */
public final class LecternBuildScheduler {
    private LecternBuildScheduler() {}

    /** 「建造完成」= 起点节点已进入过（老实例）或起点地形已就绪。 */
    public static boolean isBuilt(MinecraftServer server, DungeonInstance instance, StageData stage) {
        if (instance == null || stage == null) return false;
        if (instance.pooled() || instance.hasEnteredNode(stage.startNode())) return true;
        ServerLevel dungeon = DungeonEventHandler.getDungeonLevel(server);
        NodeData start = stage.nodes().get(stage.startNode());
        if (dungeon == null || start == null) return false;
        return TerrainGenerationPipeline.isReady(dungeon, instance, start);
    }

    /** 起点地形建造进度，按 5% 取整（粗略即可，减少书台同步次数）。 */
    public static int buildPercent(MinecraftServer server, DungeonInstance instance, StageData stage) {
        ServerLevel dungeon = DungeonEventHandler.getDungeonLevel(server);
        NodeData start = stage.nodes().get(stage.startNode());
        if (dungeon == null || start == null) return 0;
        return (int) Math.floor(TerrainGenerationPipeline.buildFraction(dungeon, instance, start) * 20) * 5;
    }

    public static int queueAhead(MinecraftServer server, UUID id) {
        ServerLevel dungeon = DungeonEventHandler.getDungeonLevel(server);
        return dungeon == null ? 0 : TerrainWorkBudget.get(dungeon).queueAhead(id);
    }

    /** ServerTickEvent.Post 调用。 */
    public static void tick(MinecraftServer server) {
        ServerLevel dungeon = DungeonEventHandler.getDungeonLevel(server);
        if (dungeon == null) return;
        DungeonInstanceManager manager = DungeonInstanceManager.get(server.overworld());
        var candidates = new ArrayList<UUID>();
        for (DungeonInstance instance : manager.getAllInstances()) {
            if (instance.pooled() || instance.getState() == DungeonInstance.State.COMPLETED
                    || instance.getState() == DungeonInstance.State.CLEANUP) continue;
            StageData stage = DungeonRegistry.INSTANCE.stageFor(instance);
            if (stage == null || instance.hasEnteredNode(stage.startNode())) continue;
            NodeData start = stage.nodes().get(stage.startNode());
            if (start != null && !TerrainGenerationPipeline.isReady(dungeon, instance, start)) {
                candidates.add(instance.getInstanceId());
            }
        }
        // 同刻插入及重启后按实例分配顺序入队，换书台仍沿用原实例。
        candidates.sort(Comparator.comparingInt(id -> manager.getInstance(id).getInstanceIndex()));
        var budget = TerrainWorkBudget.get(dungeon);
        for (UUID id : budget.admitStarts(candidates, TerrainWorkBudget.concurrency(dungeon), dungeon.getGameTime())) {
            DungeonInstance instance = manager.getInstance(id);
            StageData stage = DungeonRegistry.INSTANCE.stageFor(instance);
            TerrainGenerationPipeline.tickStart(dungeon, instance, stage.nodes().get(stage.startNode()));
        }
    }
}
