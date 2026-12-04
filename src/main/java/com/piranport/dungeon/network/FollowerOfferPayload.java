package com.piranport.dungeon.network;

import com.piranport.PiranPort;
import com.piranport.platform.ClientHooks;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.UUID;

public record FollowerOfferPayload(UUID offerId, int slots, List<Option> options) implements CustomPacketPayload {
    public record Option(int skin, String hull, List<ItemStack> costs) {
        static final StreamCodec<RegistryFriendlyByteBuf, Option> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Option::skin,
                ByteBufCodecs.stringUtf8(8), Option::hull,
                ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list(2)), Option::costs,
                Option::new);
    }

    public static final Type<FollowerOfferPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "follower_offer"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FollowerOfferPayload> STREAM_CODEC =
            StreamCodec.composite(UUIDUtil.STREAM_CODEC, FollowerOfferPayload::offerId,
                    ByteBufCodecs.VAR_INT, FollowerOfferPayload::slots,
                    Option.CODEC.apply(ByteBufCodecs.list(5)), FollowerOfferPayload::options,
                    FollowerOfferPayload::new);

    @Override
    public Type<FollowerOfferPayload> type() { return TYPE; }

    public static void handle(FollowerOfferPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientHooks.openFollowerOffer(payload));
    }
}
