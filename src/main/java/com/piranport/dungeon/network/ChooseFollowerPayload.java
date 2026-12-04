package com.piranport.dungeon.network;

import com.piranport.PiranPort;
import com.piranport.npc.follower.FollowerSummonPool;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

public record ChooseFollowerPayload(UUID offerId, int selection) implements CustomPacketPayload {
    public static final Type<ChooseFollowerPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "choose_follower"));
    public static final StreamCodec<ByteBuf, ChooseFollowerPayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, ChooseFollowerPayload::offerId,
            ByteBufCodecs.VAR_INT, ChooseFollowerPayload::selection, ChooseFollowerPayload::new);

    @Override
    public Type<ChooseFollowerPayload> type() { return TYPE; }

    public static void handle(ChooseFollowerPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                FollowerSummonPool.choose(player, payload.offerId(), payload.selection());
            }
        });
    }
}
