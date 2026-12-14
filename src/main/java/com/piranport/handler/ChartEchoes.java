package com.piranport.handler;

import net.minecraft.world.entity.Entity;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Server thread only. Values never retain the player, aircraft or level. */
public final class ChartEchoes {
    private ChartEchoes() {}
    private static final Map<Entity, Scan> LAST = new WeakHashMap<>();

    record Scan(long time, int period, List<Integer> ids) {
        List<Integer> at(long now) {
            return now >= time && now - time <= period ? ids : List.of();
        }
    }

    public static void update(Entity source, int period, List<Integer> ids) {
        if (ids.isEmpty()) LAST.remove(source);
        else LAST.put(source, new Scan(source.level().getGameTime(), period, List.copyOf(ids)));
    }

    static void clear(Entity source) { LAST.remove(source); }

    static List<Integer> read(Entity source) {
        Scan scan = LAST.get(source);
        return scan == null ? List.of() : scan.at(source.level().getGameTime());
    }
}
