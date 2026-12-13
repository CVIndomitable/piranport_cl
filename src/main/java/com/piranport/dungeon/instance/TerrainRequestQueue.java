package com.piranport.dungeon.instance;

import java.util.LinkedHashMap;

/** 实例之间轮转，同一实例内按区块去重。书台每刻更新，传送门可能每十刻才更新一次。 */
final class TerrainRequestQueue<K, V> {
    private final LinkedHashMap<K, LinkedHashMap<V, Integer>> batches = new LinkedHashMap<>();

    void add(K owner, V value) {
        // 同一实例的不同节点可能同时过门和返场，只刷新本区块的有效期。
        batches.computeIfAbsent(owner, ignored -> new LinkedHashMap<>()).put(value, 0);
    }

    boolean isEmpty() { return batches.isEmpty(); }

    V poll() {
        var first = batches.pollFirstEntry();
        var batch = first.getValue();
        V value = batch.pollFirstEntry().getKey();
        if (!batch.isEmpty()) batches.putLast(first.getKey(), batch);
        return value;
    }

    /** 在派发前剔除过期需求，保留仍在排队的实例顺序。 */
    void expire(int ttl) {
        batches.values().removeIf(batch -> {
            batch.values().removeIf(age -> age >= ttl);
            batch.replaceAll((pos, age) -> age + 1);
            return batch.isEmpty();
        });
    }
}
