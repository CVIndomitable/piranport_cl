package com.piranport.dungeon.event;

import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.dungeon.network.PortalTransitPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = "piranportr")
public final class DungeonStation {
    private record ReturnTransit(UUID instanceId, String nodeId, String from, long startedAt) {}
    private static final Map<UUID, ReturnTransit> RETURN_TRANSITS = new HashMap<>();
    private static final int RETURN_TRANSIT_TICKS = 20;

    private static NodeData station(ServerPlayer player, DungeonInstance instance) {
        if (instance == null || instance.legacyLayout() || instance.getState() != DungeonInstance.State.ACTIVE) return null;
        var stage = DungeonRegistry.INSTANCE.stageFor(instance);
        if (stage == null) return null;
        for (var node : stage.nodes().values()) {
            if (!instance.leased(node.nodeId())) continue;
            if (node.type() != NodeData.NodeType.COST && node.type() != NodeData.NodeType.RESOURCE) continue;
            if (instance.getClearedNodes().contains(node.nodeId()) || !instance.hasEnteredNode(node.nodeId())) continue;
            if (DungeonNodeBoundary.tile(player.blockPosition()) == DungeonNodeBoundary.tile(instance.getNodeSpawnPos(node.nodeId()))) return node;
        }
        return null;
    }

    @SubscribeEvent
    public static void use(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !DungeonNodeBoundary.applies(player.level())) return;
        var instance = DungeonInstanceManager.get(player.serverLevel()).getInstanceForPlayer(player);
        var node = station(player, instance);
        if (node == null) return;
        BlockPos counter = instance.getPlayerSpawnPos(node.nodeId()).offset(0, 0, 9);
        BlockPos hit = event.getPos();
        if (hit.getZ() != counter.getZ() || hit.getY() != counter.getY() || Math.abs(hit.getX() - counter.getX()) > 4
                || !player.canInteractWithBlock(hit, 0)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) DungeonNodeRouter.serve(player, instance, node);
    }

    @SubscribeEvent
    public static void returnGate(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 5 != 0
                || !DungeonNodeBoundary.applies(player.level()) || !player.isAlive() || player.isSpectator()) return;
        var pending = RETURN_TRANSITS.get(player.getUUID());
        var instance = DungeonInstanceManager.get(player.serverLevel()).getInstanceForPlayer(player);
        var node = station(player, instance);
        if (node == null || node.type() != NodeData.NodeType.COST) {
            cancelReturn(player, pending);
            return;
        }
        BlockPos gate = instance.getPlayerSpawnPos(node.nodeId()).offset(-20, 0, 0);
        player.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                gate.getX() + 0.5, gate.getY() + 1, gate.getZ() + 0.5, 12, 1, 1, 1, 0);
        if (!player.blockPosition().closerThan(gate, 4)) {
            cancelReturn(player, pending);
            return;
        }
        String path = player.getPersistentData().getString("PiranStationFrom");
        String prefix = instance.getInstanceId() + "/" + node.nodeId() + "/";
        String from = path.startsWith(prefix) ? path.substring(prefix.length()) : "";
        var stage = DungeonRegistry.INSTANCE.stageFor(instance);
        if (stage == null || !instance.getClearedNodes().contains(from)
                || !stage.getReachableFrom(from).contains(node.nodeId())) {
            cancelReturn(player, pending);
            if (player.tickCount % 40 == 0) player.displayClientMessage(
                    Component.translatable("dungeon.piranportr.station.return_unavailable"), true);
            return;
        }

        long now = player.server.getTickCount();
        if (pending == null || !pending.instanceId().equals(instance.getInstanceId())
                || !pending.nodeId().equals(node.nodeId()) || !pending.from().equals(from)) {
            RETURN_TRANSITS.put(player.getUUID(), new ReturnTransit(instance.getInstanceId(), node.nodeId(), from, now));
            PortalTransitPayload.sendStart(player);
            return;
        }
        if (now - pending.startedAt() < RETURN_TRANSIT_TICKS) return;

        RETURN_TRANSITS.remove(player.getUUID());
        PortalTransitPayload.sendStop(player);
        // 传送前再次确认实例、来路和门权限，防止计时期间队友支付或节点状态变化造成越权。
        var current = DungeonInstanceManager.get(player.serverLevel()).getInstanceForPlayer(player);
        if (current != instance || !instance.getClearedNodes().contains(from)
                || !stage.getReachableFrom(from).contains(node.nodeId())) return;
        DungeonNodeRouter.teleportToNode(player, instance, from, instance.getPlayerSpawnPos(from), player.getYRot());
    }

    private static void cancelReturn(ServerPlayer player, ReturnTransit pending) {
        if (pending != null) {
            RETURN_TRANSITS.remove(player.getUUID());
            PortalTransitPayload.sendStop(player);
        }
    }
}
