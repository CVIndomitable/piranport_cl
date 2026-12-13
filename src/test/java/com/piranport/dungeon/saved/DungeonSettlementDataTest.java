package com.piranport.dungeon.saved;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DungeonSettlementDataTest {
    @Test
    void purgeClearsOnlyTheSelectedInstancesSettlementAndStatistics() {
        UUID removed = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        DungeonSettlementData data = new DungeonSettlementData();
        data.tick(removed, "A");
        data.recordKill(removed, "A", UUID.randomUUID());
        assertTrue(data.claimSettlement(removed, "A"));
        assertTrue(data.claimSettlement(removed, "B"));
        assertTrue(data.claimSettlement(other, "A"));

        data.removeInstanceData(removed);
        DungeonSettlementData loaded = DungeonSettlementData.load(data.save(new CompoundTag(), null), null);

        assertEquals(0, loaded.kills(removed, "A"));
        assertEquals(0, loaded.elapsedMillis(removed, "A"));
        assertTrue(loaded.claimSettlement(removed, "A"));
        assertTrue(loaded.claimSettlement(removed, "B"));
        assertFalse(loaded.claimSettlement(other, "A"));
    }
}
