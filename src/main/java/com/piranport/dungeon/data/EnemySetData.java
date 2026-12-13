package com.piranport.dungeon.data;

import java.util.List;

/**
 * Parsed enemy set configuration from JSON.
 */
public record EnemySetData(
        String enemySetId,
        List<SpawnEntry> spawnList,
        SpawnEntry flagship,
        String formation
) {
    public record SpawnEntry(String entity, int count, boolean additionalFlagship) {
        public SpawnEntry(String entity, int count) { this(entity, count, false); }
    }

    public boolean hasFormation() {
        return formation != null && !formation.isEmpty();
    }
}
