package com.piranport.skill;

import com.piranport.aviation.FireControlManager;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RaidTargetTest {
    @Test
    void onlyFirstLockIsSuppressedUntilRemoved() {
        UUID owner = UUID.randomUUID(), first = UUID.randomUUID(), second = UUID.randomUUID();
        try {
            FireControlManager.addTarget(owner, first);
            FireControlManager.addTarget(owner, second);
            assertTrue(FireControlManager.isPrimaryTarget(owner, first));
            assertFalse(FireControlManager.isPrimaryTarget(owner, second));
            FireControlManager.removeDeadTargets(owner, first::equals);
            assertTrue(FireControlManager.isPrimaryTarget(owner, second));
        } finally {
            FireControlManager.clearTargets(owner);
        }
        assertFalse(FireControlManager.isPrimaryTarget(owner, second));
    }
}
