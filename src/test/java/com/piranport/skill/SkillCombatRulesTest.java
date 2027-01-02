package com.piranport.skill;

import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SkillCombatRulesTest {
    private static final FearlessRam.Rule RAM = new FearlessRam.Rule(0.25, 0.3, 0.1);
    private static final AABB BODY = new AABB(-0.3, 0, -0.3, 0.3, 1.8, 0.3);

    private static Vec3 x(double distance) {
        return new Vec3(distance, 0, 0);
    }

    // 使用者从原点出发，传入目标初始偏移和双方本刻位移。实现接收的是刻末碰撞箱。
    private static boolean ram(Vec3 offset, Vec3 movement, Vec3 targetMovement) {
        return RAM.contacts(BODY.move(movement), movement, BODY.move(offset.add(targetMovement)), targetMovement);
    }

    @Test
    void playerSamplesMustBeConsecutiveAndInTheSameDimension() {
        var previous = new FearlessRam.Sample(Level.OVERWORLD, 10, x(1));
        assertEquals(x(0.25), previous.motion(Level.OVERWORLD, 11, x(1.25)));
        assertNull(previous.motion(Level.OVERWORLD, 12, x(30)));
        assertNull(previous.motion(Level.NETHER, 11, x(30)));
    }

    @Test
    void headOnAndPassiveRamsUseClosingSpeed() {
        assertTrue(ram(x(1.2), x(0.15), x(-0.20)));
        assertTrue(ram(x(1.15), Vec3.ZERO, x(-0.25)));
        assertTrue(ram(x(1.15), x(0.25), Vec3.ZERO));
        assertFalse(ram(x(1.1), x(0.24), Vec3.ZERO));
        assertTrue(ram(x(1.15), x(0.50), x(0.25)));
        assertFalse(ram(x(0.8), x(0.30), x(0.25)));
    }

    @Test
    void separatingTangentialAndVerticalMotionCannotRam() {
        assertFalse(ram(x(0.5), x(-0.3), Vec3.ZERO));
        assertFalse(ram(x(0.5), new Vec3(0, 0, 0.5), Vec3.ZERO));
        assertFalse(ram(new Vec3(0.5, -3, 0), new Vec3(0, -3, 0), Vec3.ZERO));
        assertFalse(ram(Vec3.ZERO, x(0.5), Vec3.ZERO));
    }

    @Test
    void crossingRequiresSimultaneousContactEvenWhenBothEndpointsMiss() {
        assertTrue(ram(x(4), x(8), Vec3.ZERO));
        assertTrue(ram(x(4), Vec3.ZERO, x(-8)));
        assertTrue(ram(x(4), x(4), x(-4)));
        assertTrue(ram(new Vec3(3, 0, -3), x(6), new Vec3(0, 0, 6)));
        assertFalse(ram(new Vec3(1, 0, -5), x(6), new Vec3(0, 0, 6)));
    }

    @Test
    void horizontalAndVerticalMarginsAreAppliedOnce() {
        assertTrue(ram(new Vec3(1.15, 1.9, 0), x(0.25), Vec3.ZERO));
        assertFalse(ram(x(1.151), x(0.25), Vec3.ZERO));
        assertFalse(ram(new Vec3(1, 1.901, 0), x(0.25), Vec3.ZERO));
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
