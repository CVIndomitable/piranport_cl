package com.piranport.npc.ai.goal;

import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/**
 * Heading-based approach, station-keeping cruise, and course correction for ungrouped deep-ocean ships.
 * Triggers attack goals when the target is in firing range.
 */
public class OrbitTargetGoal extends Goal {

    private final AbstractDeepOceanEntity mob;
    private final CombatSailingController sailing;

    public OrbitTargetGoal(AbstractDeepOceanEntity mob, double surfaceSpeed) {
        this.mob = mob;
        this.sailing = new CombatSailingController(mob, surfaceSpeed);
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        sailing.reset();
    }

    @Override
    public void stop() {
        sailing.brake();
        sailing.reset();
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return;
        sailing.sailInCombat(target);
    }
}
