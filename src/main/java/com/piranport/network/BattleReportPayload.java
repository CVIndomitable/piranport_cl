package com.piranport.network;

import com.piranport.PiranPort;
import com.piranport.platform.ClientHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 仅发给攻击者。携带可本地化的目标名，远距、转火和目标已移除时均不需要客户端查实体。 */
public record BattleReportPayload(int targetId, Component name, Weapon weapon, int hits, float damage, int flags)
        implements CustomPacketPayload {
    public enum Weapon { SHELL, OVERPEN, TORPEDO, BOMB, MISSILE, DEPTH_CHARGE, GUN, RAILGUN, SPEAR, CIWS, ROCKET }

    public static final int FIRE = 1;
    public static final int CRITICAL = 2;
    public static final int SUNK = 4;
    public static final int DOWNED = 8;
    // 旧版普通击杀标志只用于接收兼容，旧包没有目标飞行状态，按击沉显示。
    private static final int LEGACY_KILLED = 16;
    public static final int FINISH = SUNK | DOWNED;

    public BattleReportPayload {
        // 保留旧包的枚举序号，在合并战果前统一为导弹命中。
        if (weapon == Weapon.ROCKET) weapon = Weapon.MISSILE;
        if ((flags & LEGACY_KILLED) != 0) {
            flags &= ~LEGACY_KILLED;
            if ((flags & DOWNED) == 0) flags |= SUNK;
        }
        if (hits < 1 || !Float.isFinite(damage) || damage < 0) throw new IllegalArgumentException("无效战果");
    }

    public BattleReportPayload merge(BattleReportPayload next) {
        if (targetId != next.targetId || weapon != next.weapon) throw new IllegalArgumentException("战果不匹配");
        return new BattleReportPayload(targetId, next.name, weapon, hits + next.hits, damage + next.damage, flags | next.flags);
    }

    public static final Type<BattleReportPayload> TYPE = new Type<>(PiranPort.modId("battle_report"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BattleReportPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.targetId);
                ComponentSerialization.STREAM_CODEC.encode(buf, p.name);
                buf.writeEnum(p.weapon);
                buf.writeVarInt(p.hits);
                buf.writeFloat(p.damage);
                buf.writeByte(p.flags);
            },
            buf -> new BattleReportPayload(buf.readVarInt(), ComponentSerialization.STREAM_CODEC.decode(buf),
                    buf.readEnum(Weapon.class), buf.readVarInt(), buf.readFloat(), buf.readUnsignedByte()));

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(BattleReportPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientHooks.showBattleReport(payload));
    }
}
