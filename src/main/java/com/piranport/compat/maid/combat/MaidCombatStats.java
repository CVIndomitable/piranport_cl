package com.piranport.compat.maid.combat;

import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class MaidCombatStats {
    private static final Map<UUID, Stats> STATS_MAP = new ConcurrentHashMap<>();

    private MaidCombatStats() {}

    public static final class Stats {
        public int kills;
        public float totalDamage;
        public int shotsFired;
        public long revision;

        public Stats() {}

        public Stats(int kills, float totalDamage, int shotsFired) {
            this.kills = kills;
            this.totalDamage = totalDamage;
            this.shotsFired = shotsFired;
        }

        public void reset() {
            kills = 0;
            totalDamage = 0f;
            shotsFired = 0;
            revision++;
        }
    }

    public static Stats get(LivingEntity maid) {
        return STATS_MAP.computeIfAbsent(maid.getUUID(), k -> new Stats());
    }

    public static void recordKill(LivingEntity maid) {
        Stats stats = get(maid);
        stats.kills++;
        stats.revision++;
    }

    public static void recordDamage(LivingEntity maid, float damage) {
        Stats stats = get(maid);
        stats.totalDamage += damage;
        stats.revision++;
    }

    public static void recordShot(LivingEntity maid) {
        Stats stats = get(maid);
        stats.shotsFired++;
        stats.revision++;
    }

    public static void reset(LivingEntity maid) {
        Stats stats = STATS_MAP.get(maid.getUUID());
        if (stats != null) stats.reset();
    }

    public static void remove(UUID uuid) {
        STATS_MAP.remove(uuid);
    }
}
