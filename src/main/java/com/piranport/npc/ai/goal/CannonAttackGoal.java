package com.piranport.npc.ai.goal;

import com.piranport.combat.CombatTargeting;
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
    private final DeepOceanGunnery.TargetTrack track = new DeepOceanGunnery.TargetTrack();
    private int fireCooldown = 0;
    private int followUpTicks;
    private int shotsFired = 0;
    private int nextTrackingShotAt;

    public CannonAttackGoal(AbstractDeepOceanEntity mob) {
        this.mob = mob;
        int span = Math.max(mob.getTrackingIntervalMax() - mob.getTrackingIntervalMin() + 1, 1);
        this.nextTrackingShotAt = mob.getTrackingIntervalMin() + mob.getRandom().nextInt(span);
        setFlags(EnumSet.noneOf(Flag.class));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return false;
        double dist = mob.distanceTo(target);
        return dist <= mob.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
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
        track.clear();
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || !canUse()) return;
        // 装填期间也要观测；连射第二发按最新航迹重算，不沿用第一发的瞄点。
        boolean ready = track.observe(mob, target);
        boolean followUp = followUpTicks > 0 && --followUpTicks == 0;
        if (fireCooldown > 0) fireCooldown--;
        if (!ready || (!followUp && fireCooldown > 0)) return;

        // 原版投射物构造器把弹丸生成在射手眼位下方 0.1 格。
        Vec3 origin = mob.getEyePosition().add(0, -0.1, 0);
        float speed = NpcCombatTuning.shellSpeed();
        var shot = DeepOceanGunnery.predict(origin, CombatTargeting.aimPoint(target), track.velocity(), speed);
        if (shot == null) return;
        fireAtTarget(target, shot.direction(), speed);
        if (followUp) return;
        fireCooldown = mob.getFireInterval();
        if (mob instanceof com.piranport.npc.deepocean.DeepOceanDestroyerEntity
                || mob instanceof com.piranport.npc.deepocean.DeepOceanAirDefenseDestroyerEntity) {
            followUpTicks = 12;
        }
    }

    private void fireAtTarget(LivingEntity target, Vec3 aim, float speed) {
        if (mob.level().isClientSide()) return;

        shotsFired++;
        boolean tracking = shotsFired >= nextTrackingShotAt;
        if (tracking) {
            int span = Math.max(mob.getTrackingIntervalMax() - mob.getTrackingIntervalMin() + 1, 1);
            shotsFired = 0;
            nextTrackingShotAt = mob.getTrackingIntervalMin() + mob.getRandom().nextInt(span);
        }

        DeepOceanProjectileEntity.BallisticType ballistic = tracking
                ? DeepOceanProjectileEntity.BallisticType.PARABOLIC_TRACKING
                : DeepOceanProjectileEntity.BallisticType.PARABOLIC;
        DeepOceanProjectileEntity shell = new DeepOceanProjectileEntity(
                mob.level(), mob, mob.getShellDamage(), mob.getExplosionPower(), ballistic);
        if (mob instanceof com.piranport.npc.deepocean.DeepOceanBattleshipEntity) {
            shell.setArmorIgnore(0.4f);
        }
        if (target instanceof com.piranport.entity.EscortTransportEntity transport
                && transport.getEscortTarget() != null) {
            shell.setEscortTarget(transport.getUUID());
        }

        if (tracking) {
            shell.setTrackingTarget(target);
        }

        shell.shoot(aim.x, aim.y, aim.z, speed, NpcCombatTuning.shellInaccuracy());

        mob.level().addFreshEntity(shell);
    }
}
