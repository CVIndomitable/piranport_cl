package com.piranport.skill;

import com.piranport.skill.SkillCombatEvents.RamSample;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SkillCombatRulesTest {
    @Test
    void ramRequiresConsecutiveHorizontalSamples() {
        var start = new RamSample(1, 0, 0);
        assertFalse(start.fastEnough(null));
        assertFalse(new RamSample(2, 0, 0.24).fastEnough(start));
        assertTrue(new RamSample(2, 0, -0.25).fastEnough(start));
        assertTrue(new RamSample(2, 0.2, 0.2).fastEnough(start));
        assertFalse(new RamSample(3, 10, 0).fastEnough(start));
    }

    @Test
    void transferPreservesAttackExactlyOnce() {
        assertEquals(50F, SkillCombatEvents.transferredDamage(100, 1));
        assertEquals(57.5F, SkillCombatEvents.transferredDamage(100, 1.15F));
        assertEquals(75F, SkillCombatEvents.transferredDamage(100, 1.5F));
    }

    @Test
    void sightNeedsDetectionRangeButLockOrAggroSuffices() {
        assertFalse(SkillCombatEvents.detected(false, false, true, 257, 16));
        assertTrue(SkillCombatEvents.detected(false, false, true, 256, 16));
        assertFalse(SkillCombatEvents.detected(false, false, false, 10, 16));
        assertTrue(SkillCombatEvents.detected(true, false, false, 300, 16));
        assertTrue(SkillCombatEvents.detected(false, true, false, 300, 16));
    }
}
