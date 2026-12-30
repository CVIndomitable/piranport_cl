package com.piranport.dungeon.instance;

import com.piranport.PiranPort;
import com.piranport.dungeon.block.LecternBuildScheduler;
import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.event.DungeonEventHandler;
import com.piranport.dungeon.saved.DungeonObjectiveData;
import com.piranport.dungeon.saved.DungeonRaftRewards;
import com.piranport.dungeon.saved.DungeonSettlementData;
import com.piranport.dungeon.script.DungeonScriptManager;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** 操作在服务端主线程执行。列表只用于预览，确认时重新检查实例和访问时间。 */
@EventBusSubscriber(modid = PiranPort.MOD_ID)
public final class InstanceMaintenance {
    private InstanceMaintenance() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var root = Commands.literal("piranport_instances").requires(source -> source.hasPermission(2));
        for (int days : new int[]{7, 30, 90}) {
            root.then(Commands.literal(Integer.toString(days)).executes(ctx -> {
                var source = ctx.getSource();
                var manager = DungeonInstanceManager.get(source.getServer().overworld());
                long now = System.currentTimeMillis();
                int count = 0;
                for (var instance : manager.getAllInstances()) {
                    if (idleDays(instance, now) < days) continue;
                    UUID id = instance.getInstanceId();
                    String command = "/piranport_instances " + days + " confirm " + id + " " + instance.lastVisit();
                    var line = Component.translatable("admin.piranportr.preview", instance.getStageId(), id.toString(),
                            idleDays(instance, now), DungeonRaftRewards.get(source.getServer().overworld()).unclaimed(id))
                            .withStyle(style -> style.withClickEvent(new net.minecraft.network.chat.ClickEvent(
                                    net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, command)));
                    source.sendSuccess(() -> line, false);
                    count++;
                }
                source.sendSuccess(() -> Component.translatable("admin.piranportr.warning"), false);
                return count;
            }).then(Commands.literal("confirm").then(Commands.argument("id", UuidArgument.uuid())
                    .then(Commands.argument("visit", com.mojang.brigadier.arguments.LongArgumentType.longArg(1))
                            .executes(ctx -> {
                                var source = ctx.getSource();
                                UUID id = UuidArgument.getUuid(ctx, "id");
                                boolean ok = purge(source, id, days,
                                        com.mojang.brigadier.arguments.LongArgumentType.getLong(ctx, "visit"));
                                var message = Component.translatable("admin.piranportr." + (ok ? "removed" : "changed"), id.toString());
                                if (ok) source.sendSuccess(() -> message, false);
                                else source.sendFailure(message);
                                return ok ? 1 : 0;
                            })))));
        }
        event.getDispatcher().register(root);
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
                && !occupied && !queued;
    }

    public static boolean available(net.minecraft.commands.CommandSourceStack source, DungeonInstance instance, int days, long expectedVisit) {
        if (!source.hasPermission(2) || instance == null || instance.awaitingLayout() || instance.pooled() && instance.leased()) return false;
        var server = source.getServer();
        var level = DungeonEventHandler.getDungeonLevel(server);
        if (level == null || !eligible(instance, System.currentTimeMillis(), days, expectedVisit,
                level.players().stream().anyMatch(p -> DungeonInstanceManager.isInsideInstance(
                        instance, level.dimension(), p.blockPosition())),
                TerrainEntryQueue.get(server).waitingFor(instance.getInstanceId()))) return false;
        var stage = DungeonRegistry.INSTANCE.stageFor(instance);
        return stage == null || LecternBuildScheduler.isBuilt(server, instance, stage);
    }

    public static boolean purge(net.minecraft.commands.CommandSourceStack source, UUID id, int days, long expectedVisit) {
        var manager = DungeonInstanceManager.get(source.getServer().overworld());
        var instance = manager.getInstance(id);
        if (!available(source, instance, days, expectedVisit)) return false;
        var level = DungeonEventHandler.getDungeonLevel(source.getServer());
        var rewards = DungeonRaftRewards.get(level);
        long unclaimed = rewards.unclaimed(id);
        // 先撤销竹筏记录，避免移除实体时触发自动补生。保留玩家首通和已领取物品。
        rewards.purge(id);
        DungeonNodeSnapshotService.clearInstance(level, id);
        DungeonObjectiveData.get(level).removeInstanceData(id);
        DungeonSettlementData.get(level).removeInstanceData(id);
        DungeonScriptManager.get(source.getServer()).remove(id);
        if (instance.leased()) NodeBattleField.cleanupRegion(level, instance);
        manager.cleanupInstance(id);
        PiranPort.LOGGER.info("Admin {} ({}) removed dungeon {} stage={} idleFilter={}d lastVisit={} unclaimed={}",
                source.getTextName(), source.getEntity() == null ? "console" : source.getEntity().getUUID(), id, instance.getStageId(), days, expectedVisit, unclaimed);
        return true;
    }
}
