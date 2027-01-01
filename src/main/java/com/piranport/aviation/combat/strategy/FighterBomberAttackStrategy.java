package com.piranport.aviation.combat.strategy;

import com.piranport.aviation.AircraftDefinition.AttackProfile;
import com.piranport.aviation.combat.AircraftAttackContext;
import com.piranport.aviation.combat.AttackStrategy;
import com.piranport.aviation.combat.AttackStrategyRegistry;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/** 挂弹时只俯冲，投弹当刻保留拉起速度并回编队。后续接战只使用机枪。 */
public final class FighterBomberAttackStrategy implements AttackStrategy {
    @Override public String id() { return AttackProfile.FIGHTER_BOMBER.id(); }

    @Override
    public void execute(AircraftAttackContext context, @Nullable Player owner) {
        tick(context, owner, false);
    }

    @Override
    public void executeAutonomous(AircraftAttackContext context) {
        tick(context, null, true);
    }

    private void tick(AircraftAttackContext context, @Nullable Player owner, boolean autonomous) {
        boolean patrol = context.definition().isAirPatrol(context.remainingAmmo());
        AttackStrategy phase = AttackStrategyRegistry.forProfile(patrol ? AttackProfile.GUN : AttackProfile.DIVE_BOMB);
        if (autonomous) phase.executeAutonomous(context);
        else phase.execute(context, owner);
        if (!patrol && context.remainingAmmo() == 0) {
            context.diveBombState().reset();
            context.resumeCruising();
        }
    }
}
