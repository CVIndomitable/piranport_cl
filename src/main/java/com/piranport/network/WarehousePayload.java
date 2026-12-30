package com.piranport.network;

import com.piranport.menu.WarehouseMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record WarehousePayload(int menu, String query) implements CustomPacketPayload {
    public static final Type<WarehousePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("piranportr", "warehouse"));
    public static final StreamCodec<ByteBuf, WarehousePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, WarehousePayload::menu, ByteBufCodecs.stringUtf8(48), WarehousePayload::query,
            WarehousePayload::new);
    @Override public Type<WarehousePayload> type() { return TYPE; }

    public static void handle(WarehousePayload request, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || player.isSpectator() || !player.isAlive()) return;
            if (request.menu == -1 && player.containerMenu == player.inventoryMenu && player.containerMenu.getCarried().isEmpty()) {
                WarehouseMenu.open(player, null);
            } else if (player.containerMenu instanceof WarehouseMenu current && current.containerId == request.menu
                    && current.stillValid(player)) current.search(request.query);
        });
    }
}
