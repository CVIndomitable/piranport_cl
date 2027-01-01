package com.piranport.entity;

import com.piranport.combat.ShellWaterEntry;
import com.piranport.combat.HitNotifier;
import com.piranport.combat.FriendlyFireHelper;
import com.piranport.registry.ModEntityTypes;
import com.piranport.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Railgun projectile (电磁炮弹) — high-speed, no gravity, 7 fixed damage (bypasses armor).
 */
public class RailgunProjectileEntity extends ThrowableItemProjectile {

    private final ShellWaterEntry waterEntry = new ShellWaterEntry();
    private float damage = 7f;
    private static final int MAX_LIFETIME = 200; // 10 seconds

    public RailgunProjectileEntity(EntityType<? extends RailgunProjectileEntity> type, Level level) {
        super(type, level);
    }

    public RailgunProjectileEntity(Level level, LivingEntity shooter) {
        super(ModEntityTypes.RAILGUN_PROJECTILE.get(), shooter, level);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.PROJECTILE_BULLET.get();
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0; // no gravity
    }

    @Override
    public void tick() {
        Vec3 start = position();
        super.tick();
        waterEntry.check(this, start, position(), 0, getDeltaMovement().length());
        if (!level().isClientSide() && tickCount > MAX_LIFETIME) {
            discard();
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (FriendlyFireHelper.shouldBlockHit(target, getOwner())) return false;
        return super.canHitEntity(target);
    }

    @Override
    protected void onHit(HitResult result) {
        waterEntry.check(this, position(), result.getLocation(), 0, getDeltaMovement().length());
        super.onHit(result);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (!level().isClientSide()) {
            Entity target = result.getEntity();
            // indirectMagic bypasses armor → fixed damage
            target.hurt(damageSources().indirectMagic(this, getOwner()), damage);
            HitNotifier.contact(this, target);
            discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!level().isClientSide()) {
            discard();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("RailgunDamage", damage);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("RailgunDamage")) {
            float loadedDamage = tag.getFloat("RailgunDamage");
            // 校验伤害范围，防止利用漏洞
            damage = Math.max(1.0f, Math.min(50.0f, loadedDamage));
        }
    }
}
