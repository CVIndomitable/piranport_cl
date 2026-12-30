package com.piranport.network;

import com.piranport.combat.ActiveEquipment;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ActiveEquipmentPayload(boolean cycle) implements CustomPacketPayload {
    public static final Type<ActiveEquipmentPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("piranportr","active_equipment"));
    public static final StreamCodec<ByteBuf, ActiveEquipmentPayload> CODEC =
            ByteBufCodecs.BOOL.map(ActiveEquipmentPayload::new, ActiveEquipmentPayload::cycle);

    @Override public Type<ActiveEquipmentPayload> type() { return TYPE; }

    public static void handle(ActiveEquipmentPayload request, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) ActiveEquipment.dispatch(player, request.cycle());
        });
    }
}
