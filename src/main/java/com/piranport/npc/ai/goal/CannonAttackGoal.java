package com.piranport.npc.ai.goal;

import com.piranport.entity.DeepOceanProjectileEntity;
import com.piranport.npc.ai.DeepOceanGunnery;
import com.piranport.npc.ai.NpcCombatTuning;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Fires cannon shells at the target with parabolic arc.
 * Every N shots fires a tracking round.
 *
 * <p>炮弹初速/散布统一走 {@link NpcCombatTuning}（终端可调）。
 */
public class CannonAttackGoal extends Goal {

    private final AbstractDeepOceanEntity mob;
    private final boolean secondary;
    private int fireCooldown = 0;
    private int followUpTicks;
    private int shotsFired = 0;
    private int nextTrackingShotAt;

    public CannonAttackGoal(AbstractDeepOceanEntity mob) {
        this(mob, false);
    }

    public CannonAttackGoal(AbstractDeepOceanEntity mob, boolean secondary) {
        this.mob = mob;
        this.secondary = secondary;
        int span = Math.max(mob.getTrackingIntervalMax() - mob.getTrackingIntervalMin() + 1, 1);
        this.nextTrackingShotAt = mob.getTrackingIntervalMin() + mob.getRandom().nextInt(span);
        setFlags(EnumSet.noneOf(Flag.class));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return false;
        double dist = mob.distanceTo(target);
        return dist <= (secondary ? 24 : mob.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE));
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        followUpTicks = 0;
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || !canUse()) return;
        boolean followUp = followUpTicks > 0 && --followUpTicks == 0;
        if (fireCooldown > 0) fireCooldown--;
        if (!followUp && fireCooldown > 0) return;
        Vec3 aim = target.getEyePosition().subtract(mob.getEyePosition());
        double y = DeepOceanGunnery.elevation(aim.horizontalDistance(), aim.y + 0.1);
        if (!Double.isFinite(y)) return;
        fireAtTarget(target, new Vec3(aim.x, y, aim.z));
        if (followUp) return;
        fireCooldown = secondary ? 80 : mob.getFireInterval();
        if (mob instanceof com.piranport.npc.deepocean.DeepOceanDestroyerEntity
                || mob instanceof com.piranport.npc.deepocean.DeepOceanAirDefenseDestroyerEntity) {
            followUpTicks = 12;
        }
    }

    private void fireAtTarget(LivingEntity target, Vec3 aim) {
        if (mob.level().isClientSide()) return;

        shotsFired++;
        boolean tracking = !secondary && shotsFired >= nextTrackingShotAt;
        if (tracking) {
            int span = Math.max(mob.getTrackingIntervalMax() - mob.getTrackingIntervalMin() + 1, 1);
            shotsFired = 0;
            nextTrackingShotAt = mob.getTrackingIntervalMin() + mob.getRandom().nextInt(span);
        }

        DeepOceanProjectileEntity.BallisticType ballistic = tracking
                ? DeepOceanProjectileEntity.BallisticType.PARABOLIC_TRACKING
                : DeepOceanProjectileEntity.BallisticType.PARABOLIC;
        DeepOceanProjectileEntity shell = new DeepOceanProjectileEntity(
                mob.level(), mob, secondary ? secondaryDamage() : mob.getShellDamage(),
                secondary ? 0 : mob.getExplosionPower(), ballistic);
        if (!secondary && mob instanceof com.piranport.npc.deepocean.DeepOceanBattleshipEntity) {
            shell.setArmorIgnore(0.4f);
        }
        if (target instanceof com.piranport.entity.EscortTransportEntity transport
                && transport.getEscortTarget() != null) {
            shell.setEscortTarget(transport.getUUID());
        }

        if (tracking) {
            shell.setTrackingTarget(target);
        }

        shell.shoot(aim.x, aim.y, aim.z,
                NpcCombatTuning.shellSpeed(), NpcCombatTuning.shellInaccuracy());

        mob.level().addFreshEntity(shell);
    }

    private float secondaryDamage() {
        return mob.getType() == com.piranport.registry.ModEntityTypes.DEEP_OCEAN_BATTLESHIP.get() ? 3 : 4;
    }
}
