package com.piranport.network;

import com.piranport.PiranPort;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 手册在客户端打开，专服的模组列表不能代表玩家的安装情况。 */
public record GuidebookNoticePayload() implements CustomPacketPayload {
    public static final Type<GuidebookNoticePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "guidebook_notice"));
    public static final StreamCodec<ByteBuf, GuidebookNoticePayload> CODEC =
            StreamCodec.unit(new GuidebookNoticePayload());

    @Override public Type<GuidebookNoticePayload> type() { return TYPE; }

    public static void handle(GuidebookNoticePayload notice, IPayloadContext context) {
        if (!ModList.get().isLoaded("patchouli")) {
            context.player().displayClientMessage(Component.translatable("message.piranport.patchouli_recommended")
                    .withStyle(ChatFormatting.GOLD), false);
        }
    }
}
