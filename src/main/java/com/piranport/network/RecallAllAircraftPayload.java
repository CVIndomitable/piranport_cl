package com.piranport.network;

import com.piranport.PiranPort;
import com.piranport.aviation.AircraftIndex;
import com.piranport.aviation.FireControlManager;
import com.piranport.aviation.ReconManager;
import com.piranport.entity.AircraftEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Set;
import java.util.UUID;

/**
 * C2S: empty-hand right-click → recall all airborne aircraft.
 */
public record RecallAllAircraftPayload() implements CustomPacketPayload {
    public static final Type<RecallAllAircraftPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "recall_all_aircraft"));

    public static final StreamCodec<ByteBuf, RecallAllAircraftPayload> STREAM_CODEC =
            StreamCodec.unit(new RecallAllAircraftPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Per-player cooldown: minimum 20 ticks between recall attempts. */
    private static final java.util.Map<UUID, Long> lastRecallTick = new java.util.concurrent.ConcurrentHashMap<>();

    /** 玩家退出时清理 rate-limit 记录，防止长生命周期服务器内存泄漏。
     *  由 GameEvents.onPlayerLogout 调用。 */
    public static void onPlayerDisconnect(UUID playerUUID) {
        lastRecallTick.remove(playerUUID);
    }

    public static void handle(RecallAllAircraftPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp)) return;
            if (sp.level().isClientSide()) return;

            // Only transformed players may recall their aircraft.
            if (!com.piranport.combat.TransformationManager.isPlayerTransformed(sp)) return;

            // 频率限制：两次召回间隔至少 20 tick
            long now = sp.level().getGameTime();
            Long last = lastRecallTick.get(sp.getUUID());
            if (last != null && now - last < 20) return;
            lastRecallTick.put(sp.getUUID(), now);

            UUID ownerUUID = sp.getUUID();
            Set<AircraftEntity> aircraft = AircraftIndex.snapshot(ownerUUID);
            int recalled = 0;
            for (AircraftEntity a : aircraft) {
                if (!a.isAlive()) continue;
                a.startReturning("recall_all_key");
                recalled++;
            }

            if (recalled > 0) {
                ReconManager.endRecon(ownerUUID);
                FireControlManager.clearTargets(ownerUUID);
                // 同步清空结果，避免客户端火控 HUD 继续显示已取消的目标。
                FireControlSyncPayload.syncTo(sp);
                sp.displayClientMessage(
                        Component.translatable("message.piranportr.aircraft_recalled", recalled), true);
            }
        });
    }
}
