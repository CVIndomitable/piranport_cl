package com.piranport.dungeon.instance;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;

/** 保留跨刻的轮转顺序，重复提交只刷新当前实例的需求。 */
final class TerrainRequestQueue<K, V> {
    private static final class Batch<V> {
        final LinkedHashSet<V> pending = new LinkedHashSet<>();
        int idleTicks;
    }

    private final LinkedHashMap<K, Batch<V>> batches = new LinkedHashMap<>();

    void add(K owner, V value) {
        Batch<V> batch = batches.computeIfAbsent(owner, ignored -> new Batch<>());

        if (batch.idleTicks > 0) batch.pending.clear();
        batch.idleTicks = 0;
        batch.pending.add(value);
    }

    boolean isEmpty() { return batches.isEmpty(); }

    V poll() {
        var first = batches.pollFirstEntry();
        Batch<V> batch = first.getValue();
        V value = batch.pending.removeFirst();
        if (!batch.pending.isEmpty()) batches.putLast(first.getKey(), batch);
        return value;
    }

    void removeUnrefreshed() {
        batches.values().removeIf(batch -> batch.idleTicks != 0);
    }

    void finishTick(int ttl) {
        batches.values().removeIf(batch -> ++batch.idleTicks >= ttl);
    }
}
