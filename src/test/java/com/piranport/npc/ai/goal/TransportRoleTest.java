package com.piranport.npc.ai.goal;

import com.piranport.entity.EscortTransportEntity;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.npc.deepocean.DeepOceanSupplyEntity;
import net.minecraft.world.entity.monster.Enemy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransportRoleTest {
    @Test
    void onlySupplyShipsBelongToDeepOceanAmongTransportRoles() {
        assertFalse(AbstractDeepOceanEntity.class.isAssignableFrom(EscortTransportEntity.class));
        assertFalse(Enemy.class.isAssignableFrom(EscortTransportEntity.class));
        assertTrue(AbstractDeepOceanEntity.class.isAssignableFrom(DeepOceanSupplyEntity.class));
    }
}
