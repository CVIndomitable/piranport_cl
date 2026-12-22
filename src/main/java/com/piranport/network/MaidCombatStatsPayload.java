package com.piranport.network;

import com.piranport.PiranPort;
import com.piranport.platform.ClientHooks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

public record MaidCombatStatsPayload(UUID maidId, int kills, float damage, int shots)
        implements CustomPacketPayload {
    public static final Type<MaidCombatStatsPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "maid_combat_stats"));

    public static final StreamCodec<ByteBuf, MaidCombatStatsPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.maidId().getMostSignificantBits());
                buf.writeLong(payload.maidId().getLeastSignificantBits());
                ByteBufCodecs.VAR_INT.encode(buf, payload.kills());
                ByteBufCodecs.FLOAT.encode(buf, payload.damage());
                ByteBufCodecs.VAR_INT.encode(buf, payload.shots());
            },
            buf -> new MaidCombatStatsPayload(
                    new UUID(buf.readLong(), buf.readLong()),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.FLOAT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(MaidCombatStatsPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientHooks.updateMaidCombatStats(
                payload.maidId(), payload.kills(), payload.damage(), payload.shots()));
    }
}
