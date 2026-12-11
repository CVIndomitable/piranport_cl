package com.piranport.network;

import com.google.gson.Gson;
import com.piranport.PiranPort;
import com.piranport.artillery.config.ArtilleryCannonData;
import com.piranport.artillery.config.ArtilleryConfig;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;

/** 登录和重载时同步数据包火炮定义，客户端同步前由物品提供该型号的注册基准。 */
public record CannonDefinitionsPayload(Map<String, ArtilleryCannonData> definitions) implements CustomPacketPayload {
    private static final Gson GSON = new Gson();
    private static final StreamCodec<ByteBuf, ArtilleryCannonData> DATA = ByteBufCodecs.STRING_UTF8.map(
            json -> GSON.fromJson(json, ArtilleryCannonData.class), GSON::toJson);
    public static final Type<CannonDefinitionsPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "cannon_definitions"));
    public static final StreamCodec<ByteBuf, CannonDefinitionsPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, DATA, 4096),
            CannonDefinitionsPayload::definitions, CannonDefinitionsPayload::new);

    @Override
    public Type<CannonDefinitionsPayload> type() { return TYPE; }

    public static void handle(CannonDefinitionsPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ArtilleryConfig.replaceClientData(payload.definitions()));
    }
}
