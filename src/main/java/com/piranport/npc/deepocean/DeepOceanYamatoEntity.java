package com.piranport.npc.deepocean;

import com.piranport.entity.CannonProjectileEntity;
import com.piranport.entity.DeepOceanProjectileEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class DeepOceanYamatoEntity extends DeepOceanBattleshipEntity {
    private static final EntityDataAccessor<Integer> SHIELDS = SynchedEntityData.defineId(
            DeepOceanYamatoEntity.class, EntityDataSerializers.INT);
    public static final double SHIELD_RADIUS = 2.25;
    public static final float SHIELD_BOTTOM = 0.55F;
    public static final float SHIELD_TOP = 2.65F;
    public static final float SHIELD_HALF_WIDTH = 0.85F;

    public DeepOceanYamatoEntity(EntityType<? extends DeepOceanYamatoEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return DeepOceanBattleshipEntity.createAttributes().add(Attributes.MAX_HEALTH, 233.0);
    }

    @Override
    protected boolean hasAdvancedAI() {
        return true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SHIELDS, 0);
    }

    public int shieldMask() {
        return entityData.get(SHIELDS);
    }

    public static double shieldAngle(long gameTime, float partialTick, int slot) {
        return ((gameTime % 120) + partialTick) * Math.PI / 60 + slot * Math.PI * 2 / 3;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        float before = getHealth();
        boolean hit = super.hurt(source, amount);
        if (!level().isClientSide() && hit && getHealth() > 0 && getHealth() < before) {
            int current = shieldMask();
            int free = Integer.lowestOneBit(~current & 7);
            if (free != 0) entityData.set(SHIELDS, current | free);
        }
        return hit;
    }

    public static boolean isCannonRound(Projectile shell) {
        return shell instanceof CannonProjectileEntity || shell instanceof DeepOceanProjectileEntity;
    }

    /** 沿本 tick 的弹道检测朝内穿过的盾面，护盾不会拦截自发弹或高低空绕射。 */
    public double shieldIntersection(Projectile shell, Vec3 from, Vec3 to, int slot) {
        if ((shieldMask() & (1 << slot)) == 0 || !isAlive() || shell.getOwner() == this) return Double.POSITIVE_INFINITY;
        double angle = shieldAngle(level().getGameTime(), 0, slot);
        Vec3 normal = new Vec3(Math.cos(angle), 0, Math.sin(angle));
        Vec3 center = position().add(normal.scale(SHIELD_RADIUS));
        Vec3 delta = to.subtract(from);
        double approach = delta.dot(normal);
        if (approach >= -1.0E-7) return Double.POSITIVE_INFINITY;
        double t = center.subtract(from).dot(normal) / approach;
        if (t < 0 || t > 1) return Double.POSITIVE_INFINITY;
        Vec3 hit = from.add(delta.scale(t));
        double height = hit.y - getY();
        double sea = level().getSeaLevel();
        if (height < SHIELD_BOTTOM || height > SHIELD_TOP || hit.y <= sea + 0.25
                || delta.y < -delta.horizontalDistance()) return Double.POSITIVE_INFINITY;
        double lateral = hit.subtract(center).dot(new Vec3(-normal.z, 0, normal.x));
        return Math.abs(lateral) <= SHIELD_HALF_WIDTH ? t : Double.POSITIVE_INFINITY;
    }

    public void consumeShield(int slot) {
        entityData.set(SHIELDS, shieldMask() & ~(1 << slot));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("YamatoShields", shieldMask());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(SHIELDS, tag.getInt("YamatoShields") & 7);
    }
}
