package com.piranport.combat;

import com.piranport.network.CannonImpactEffectPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

/** 服务端广播远距炮弹命中特效。 */
public final class CannonImpactEffectBroadcaster {
    private CannonImpactEffectBroadcaster() {}

    public static void send(Level level, double x, double y, double z,
            float power, CannonImpactEffectPayload.Kind kind) {
        if (!(level instanceof ServerLevel serverLevel)) return;

        var players = serverLevel.getServer().getPlayerList();
        int chunks = players.getSimulationDistance();
        // 远处弹着水柱仍在视距内时也应可见，特别是服务端模拟距离较小的场景。
        if (kind == CannonImpactEffectPayload.Kind.WATER) chunks = Math.max(chunks, players.getViewDistance());
        double radius = chunks * 16.0;
        PacketDistributor.sendToPlayersNear(
                serverLevel,
                null,
                x, y, z,
                radius,
                new CannonImpactEffectPayload(x, y, z, power, kind));
    }
}
