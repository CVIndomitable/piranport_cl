package com.piranport.dungeon.network;

import com.piranport.PiranPort;
import com.piranport.npc.follower.FollowerFormation.Member;
import com.piranport.npc.follower.StageFormationInfo;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 书台和个人记录点向玩家发送各自可管理的舰娘，以及关卡的公开编成要求。 */
public record OpenContinueScreenPayload(BlockPos lecternPos, boolean checkpoint, java.util.List<Member> members,
                                        StageFormationInfo info)
        implements CustomPacketPayload {

    public static final Type<OpenContinueScreenPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "open_continue_screen"));

    private static final StreamCodec<RegistryFriendlyByteBuf, Member> MEMBER_CODEC = StreamCodec.of(
            (buf, member) -> {
                UUIDUtil.STREAM_CODEC.encode(buf, member.id());
                buf.writeUtf(member.character(), 32);
                buf.writeVarInt(member.level());
                buf.writeVarInt(member.affection());
                buf.writeVarInt(member.health());
                buf.writeUtf(member.status(), 24);
                buf.writeVarInt(member.roles());
            },
            buf -> new Member(UUIDUtil.STREAM_CODEC.decode(buf), buf.readUtf(32), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt(), buf.readUtf(24), buf.readVarInt()));

    private static final StreamCodec<RegistryFriendlyByteBuf, StageFormationInfo> INFO_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StageFormationInfo::flags,
            ByteBufCodecs.stringUtf8(64).apply(ByteBufCodecs.list()), StageFormationInfo::escorts,
            ByteBufCodecs.stringUtf8(64).apply(ByteBufCodecs.list()), StageFormationInfo::shipTypes,
            (flags, escorts, ships) -> StageFormationInfo.fromFlags(flags, escorts, ships));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenContinueScreenPayload> STREAM_CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, OpenContinueScreenPayload::lecternPos,
                    ByteBufCodecs.BOOL, OpenContinueScreenPayload::checkpoint,
                    MEMBER_CODEC.apply(ByteBufCodecs.list()), OpenContinueScreenPayload::members,
                    INFO_CODEC, OpenContinueScreenPayload::info,
                    OpenContinueScreenPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(OpenContinueScreenPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.piranport.platform.ClientHooks.openDungeonContinueScreen(payload));
    }
}
