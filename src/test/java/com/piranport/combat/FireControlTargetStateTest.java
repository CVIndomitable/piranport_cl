package com.piranport.combat;

import com.piranport.aviation.ClientFireControlData;
import com.piranport.aviation.FireControlManager;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 火控目标存活判定：死亡下沉中的实体仍在世界里，不能被继续当作目标。
 */
class FireControlTargetStateTest {

    @Test
    void healthyEntityIsTrackable() {
        assertTrue(FireControlTargetState.trackable(true, false, true, false));
    }

    @Test
    void missingOrRemovedEntityIsLost() {
        assertFalse(FireControlTargetState.trackable(false, false, true, false));
        assertFalse(FireControlTargetState.trackable(true, true, true, false));
        assertTrue(FireControlTargetState.lost(null));
    }

    @Test
    void deathFlightDropsJustTheDragonEvenWhileAlive() {
        UUID player = UUID.randomUUID();
        UUID dragon = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        try {
            FireControlManager.lock(player, dragon);
            FireControlManager.addTarget(player, other);
            ClientFireControlData.setTargets(FireControlManager.getTargets(player));
            // 进入 DYING 前后实体都未移除且仍有血，只有阶段不同。
            assertTrue(FireControlTargetState.trackable(true, false, true, false, false));
            Predicate<UUID> lost = id -> !FireControlTargetState.trackable(true, false, true, false, id.equals(dragon));
            assertTrue(FireControlManager.removeDeadTargets(player, lost));
            assertTrue(ClientFireControlData.removeWhere(lost));
            assertEquals(List.of(other), FireControlManager.getTargets(player));
            assertEquals(List.of(other), ClientFireControlData.getTargets());
            assertTrue(FireControlManager.isPrimaryTarget(player, other));
        } finally {
            ClientFireControlData.clear();
            FireControlManager.clearTargets(player);
        }
    }

    @Test
    void deadOrDyingEntityIsLostEvenIfAliveFlagLags() {
        // 直接调用 die() / 脚本置死的路径里，「死亡」标志与血量归零不一定同时到；
        // 只要任一条件表明已死，就必须停止显示与追踪。
        assertFalse(FireControlTargetState.trackable(true, false, true, true));
        assertFalse(FireControlTargetState.trackable(true, false, false, false));
    }
}
