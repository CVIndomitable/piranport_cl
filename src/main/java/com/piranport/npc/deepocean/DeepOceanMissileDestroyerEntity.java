package com.piranport.npc.deepocean;

import com.piranport.entity.MissileEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** 导驱沿用驱逐的自卫炮，不装鱼雷。 */
public final class DeepOceanMissileDestroyerEntity extends DeepOceanDestroyerEntity {
    public DeepOceanMissileDestroyerEntity(EntityType<? extends DeepOceanMissileDestroyerEntity> type, Level level) {
        super(type, level);
    }

    @Override public boolean canUseTorpedoes() { return false; }

    @Override public void tick() {
        super.tick();
        var target = getTarget();
        if (level().isClientSide || !isAlive() || target == null || !target.isAlive()
                || level().getGameTime() < getPersistentData().getLong("NextLaunch") || !hasLineOfSight(target)
                || distanceToSqr(target) > 128 * 128) return;
        boolean high = getType() == com.piranport.registry.ModEntityTypes.DEEP_OCEAN_HIGH_MISSILE_DESTROYER.get();
        var missile = new MissileEntity(level(), MissileEntity.MissileType.ANTI_SHIP, high ? 30 : 25, 0, 0, "");
        missile.setOwner(this);
        missile.setPos(getEyePosition());
        missile.setTrackedTarget(target);
        missile.setDeltaMovement(target.getEyePosition().subtract(getEyePosition()).normalize().scale(0.4));
        if (level().addFreshEntity(missile)) getPersistentData().putLong("NextLaunch", level().getGameTime() + 800);
    }
}
