package com.piranport.compat.maid.combat;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@OnlyIn(Dist.CLIENT)
public final class ClientMaidCombatStats {
    private static final Map<UUID, MaidCombatStats.Stats> STATS = new ConcurrentHashMap<>();

    private ClientMaidCombatStats() {}

    public static void update(UUID maidId, int kills, float damage, int shots) {
        STATS.put(maidId, new MaidCombatStats.Stats(kills, damage, shots));
    }

    public static MaidCombatStats.Stats get(UUID maidId) {
        MaidCombatStats.Stats stats = STATS.get(maidId);
        return stats != null ? new MaidCombatStats.Stats(stats.kills, stats.totalDamage, stats.shotsFired)
                : new MaidCombatStats.Stats();
    }

    public static void clear() {
        STATS.clear();
    }
}
