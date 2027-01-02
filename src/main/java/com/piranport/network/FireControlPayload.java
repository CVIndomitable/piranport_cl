package com.piranport.network;

import com.piranport.PiranPort;
import com.piranport.aviation.FireControlManager;
import com.piranport.aviation.ReconManager;
import com.piranport.combat.CombatTargeting;
import com.piranport.combat.FireControlTargetState;
import com.piranport.config.ModEquipmentConfig;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import com.piranport.entity.AircraftEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

public record FireControlPayload(FireAction action, UUID targetUUID) implements CustomPacketPayload {

    public enum FireAction {
        LOCK, ADD, CANCEL;

        boolean allowsFriendlyTarget(boolean sneaking, boolean inRecon) {
            return this == LOCK && sneaking && !inRecon;
        }

        static final StreamCodec<ByteBuf, FireAction> STREAM_CODEC =
                ByteBufCodecs.VAR_INT.map(i -> {
                    var vals = values();
                    return i >= 0 && i < vals.length ? vals[i] : CANCEL;
                }, Enum::ordinal);
    }

    /** Sentinel UUID used when action is CANCEL. */
    private static final UUID EMPTY_UUID = new UUID(0L, 0L);

    public static final Type<FireControlPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "fire_control"));

    public static final StreamCodec<ByteBuf, FireControlPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                FireAction.STREAM_CODEC.encode(buf, p.action());
                buf.writeLong(p.targetUUID().getMostSignificantBits());
                buf.writeLong(p.targetUUID().getLeastSignificantBits());
            },
            buf -> {
                FireAction action = FireAction.STREAM_CODEC.decode(buf);
                UUID uuid = new UUID(buf.readLong(), buf.readLong());
                return new FireControlPayload(action, uuid);
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    /** Factory for CANCEL action (no target needed). */
    public static FireControlPayload cancel() {
        return new FireControlPayload(FireAction.CANCEL, EMPTY_UUID);
    }

    // ===== Server-side handler =====

    public static void handle(FireControlPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            UUID playerUUID = player.getUUID();

            if (payload.action() == FireAction.CANCEL) {
                FireControlManager.clearTargets(playerUUID);
            } else {
                Entity entity = player.serverLevel().getEntity(payload.targetUUID());
                // Cross-dimension protection
                if (entity != null && entity.level() != player.level()) return;
                // 客户端只能提交其射线实际命中的实体 UUID；服务端仍重新验证实体存在、维度、
                // 配置距离和无遮挡视线，因此模拟距离不需要再作为第二道人为锁定上限。
                double lockRange = ModEquipmentConfig.FIRE_CONTROL_RANGE.get();
                // 允许锁 LivingEntity（怪/玩家/动物）和 AircraftEntity（敌方飞机）；
                // AircraftEntity 不继承 LivingEntity，需单独放行，否则火控无法对空
                boolean validTarget = FireControlTargetState.trackable(entity) && entity != player
                        && !(entity instanceof net.minecraft.world.Container)
                        && (entity instanceof LivingEntity || entity instanceof AircraftEntity);
                if (validTarget && player.distanceTo(entity) <= lockRange) {
                    // 侦察左键也发 LOCK，下降键不能让它绕过友方保护。
                    if (!payload.action().allowsFriendlyTarget(player.isShiftKeyDown(), ReconManager.isInRecon(playerUUID))
                            && !CombatTargeting.canAppendFireControlTarget(player, entity)) return;
                    // 视线检查：防止客户端伪造透视锁定
                    Vec3 eyePos = player.getEyePosition();
                    // 统一瞄点：取目标眼睛位置做视线检查，与实弹瞄准口径一致（见 CombatTargeting#aimPoint）。
                    Vec3 targetPos = CombatTargeting.aimPoint(entity);
                    ClipContext clipContext = new ClipContext(
                            eyePos, targetPos,
                            ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE,
                            player
                    );
                    HitResult hitResult = player.level().clip(clipContext);
                    if (hitResult.getType() != HitResult.Type.MISS) {
                        // 被方块遮挡，拒绝锁定
                        return;
                    }

                    if (payload.action() == FireAction.LOCK) {
                        FireControlManager.lock(playerUUID, entity.getUUID());
                    } else {
                        FireControlManager.addTarget(playerUUID, entity.getUUID());
                    }
                }
            }

            FireControlSyncPayload.syncTo(player);
        });
    }
}
