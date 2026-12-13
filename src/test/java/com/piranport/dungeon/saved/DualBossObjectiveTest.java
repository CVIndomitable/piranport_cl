package com.piranport.dungeon.saved;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DualBossObjectiveTest {
    @Test
    void bothFlagshipsMustFallEvenAcrossReload() {
        UUID instance = UUID.randomUUID();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        var enemies = new ListTag();
        for (UUID id : new UUID[]{first, second}) {
            var enemy = new CompoundTag();
            enemy.putUUID("Id", id);
            enemy.putBoolean("Flagship", true);
            enemies.add(enemy);
        }
        var record = new CompoundTag();
        record.putUUID("Instance", instance);
        record.putString("Node", "D");
        record.putBoolean("Registered", true);
        record.put("Enemies", enemies);
        var records = new ListTag();
        records.add(record);
        var root = new CompoundTag();
        root.put("Objectives", records);
        var data = DungeonObjectiveData.load(root, null);
        data.died(instance, "D", first);
        assertFalse(data.defeated(instance, "D", false));
        var restored = DungeonObjectiveData.load(data.save(new CompoundTag(), null), null);
        restored.died(instance, "D", first);
        assertFalse(restored.defeated(instance, "D", false));
        restored.died(instance, "D", second);
        assertTrue(restored.defeated(instance, "D", false));
    }
}
