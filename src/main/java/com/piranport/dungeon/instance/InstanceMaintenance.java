package com.piranport.dungeon.instance;

import com.piranport.PiranPort;
import com.piranport.dungeon.block.LecternBuildScheduler;
import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.event.DungeonEventHandler;
import com.piranport.dungeon.saved.DungeonObjectiveData;
import com.piranport.dungeon.saved.DungeonRaftRewards;
import com.piranport.dungeon.saved.DungeonSettlementData;
import com.piranport.dungeon.script.DungeonScriptManager;
import com.piranport.registry.SpecialtyItems;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** 操作在服务端主线程执行。列表只用于预览，确认时重新检查实例和访问时间。 */
public final class InstanceMaintenance {
    private InstanceMaintenance() {}

    public static boolean authorized(ServerPlayer player) {
        return player.hasPermissions(2) && player.isAlive() && !player.isSpectator()
                && player.isHolding(SpecialtyItems.ADMIN_TERMINAL.get());
    }

    public static long idleDays(DungeonInstance instance, long now) {
        return TimeUnit.MILLISECONDS.toDays(Math.max(0, now - instance.lastVisit()));
    }

    static boolean eligible(DungeonInstance instance, long now, int days, long expectedVisit,
                            boolean occupied, boolean queued) {
        return (days == 7 || days == 30 || days == 90)
                && (instance.getState() == DungeonInstance.State.SUSPENDED
                    || instance.getState() == DungeonInstance.State.COMPLETED)
                && instance.lastVisit() == expectedVisit && expectedVisit > 0 && idleDays(instance, now) >= days
                && !occupied && !queued && !instance.reconnectPending(now);
    }

    public static boolean available(ServerPlayer player, DungeonInstance instance, int days, long expectedVisit) {
        if (!authorized(player) || instance == null) return false;
        var server = player.server;
        var level = DungeonEventHandler.getDungeonLevel(server);
        if (level == null || !eligible(instance, System.currentTimeMillis(), days, expectedVisit,
                level.players().stream().anyMatch(p -> DungeonInstanceManager.isInsideInstance(
                        instance, level.dimension(), p.blockPosition())),
                TerrainEntryQueue.get(server).waitingFor(instance.getInstanceId()))) return false;
        var stage = DungeonRegistry.INSTANCE.getStage(instance.getStageId());
        return stage == null || LecternBuildScheduler.isBuilt(server, instance, stage);
    }

    public static boolean purge(ServerPlayer player, UUID id, int days, long expectedVisit) {
        var manager = DungeonInstanceManager.get(player.serverLevel());
        var instance = manager.getInstance(id);
        if (!available(player, instance, days, expectedVisit)) return false;
        var level = DungeonEventHandler.getDungeonLevel(player.server);
        var rewards = DungeonRaftRewards.get(level);
        long unclaimed = rewards.unclaimed(id);
        // 先撤销竹筏记录，避免移除实体时触发自动补生。保留玩家首通和已领取物品。
        rewards.purge(id);
        DungeonNodeSnapshotService.clearInstance(level, id);
        DungeonObjectiveData.get(level).resetInstance(id);
        DungeonSettlementData.get(level).resetInstance(id);
        DungeonScriptManager.get(player.server).remove(id);
        NodeBattleField.cleanupRegion(level, instance);
        manager.cleanupInstance(id);
        PiranPort.LOGGER.info("Admin {} ({}) removed dungeon {} stage={} idleFilter={}d lastVisit={} unclaimed={}",
                player.getGameProfile().getName(), player.getUUID(), id, instance.getStageId(), days, expectedVisit, unclaimed);
        return true;
    }
}
