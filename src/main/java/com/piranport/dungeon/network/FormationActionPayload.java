package com.piranport.dungeon.network;

import com.piranport.dungeon.event.DungeonFormationController;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.UUID;

public record FormationActionPayload(BlockPos pos, String action, String node, List<UUID> followers)
        implements CustomPacketPayload {
    public static final Type<FormationActionPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("piranportr", "formation_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FormationActionPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, FormationActionPayload::pos,
            ByteBufCodecs.stringUtf8(24), FormationActionPayload::action,
            ByteBufCodecs.stringUtf8(64), FormationActionPayload::node,
            UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list(5)), FormationActionPayload::followers,
            FormationActionPayload::new);

    @Override public Type<FormationActionPayload> type() { return TYPE; }

    public static void handle(FormationActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) DungeonFormationController.handle(player, payload);
        });
    }
}
