package com.piranport.dungeon.saved;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DungeonSettlementDataTest {
    @Test
    void restartClearsOnlyTheSelectedInstancesSettlementAndStatistics() {
        UUID restarting = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        DungeonSettlementData data = new DungeonSettlementData();
        data.tick(restarting, "A");
        data.recordKill(restarting, "A", UUID.randomUUID());
        assertTrue(data.claimSettlement(restarting, "A"));
        assertTrue(data.claimSettlement(restarting, "B"));
        assertTrue(data.claimSettlement(other, "A"));

        data.resetInstance(restarting);
        DungeonSettlementData loaded = DungeonSettlementData.load(data.save(new CompoundTag(), null), null);

        assertEquals(0, loaded.kills(restarting, "A"));
        assertEquals(0, loaded.elapsedMillis(restarting, "A"));
        assertTrue(loaded.claimSettlement(restarting, "A"));
        assertTrue(loaded.claimSettlement(restarting, "B"));
        assertFalse(loaded.claimSettlement(other, "A"));
    }
}
