package com.piranport.compat.maid.combat;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTickEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.piranport.combat.TransformationManager;
import com.piranport.compat.maid.task.TaskInjector;
import com.piranport.config.ModCommonConfig;
import com.piranport.handler.WaterBuoyancy;
import com.piranport.item.ShipCoreItem;
import com.piranport.network.MaidCombatStatsPayload;
import com.piranport.registry.ModAttachmentTypes;
import com.piranport.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class MaidCombatEvents {
    private static final int AMMO_CHECK_INTERVAL = 5;
    private static final Map<UUID, Long> LAST_SYNCED_REVISION = new ConcurrentHashMap<>();

    private MaidCombatEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onStartAttacking(LivingChangeTargetEvent event) {
        // 在第一发箭或法术出手前改选，让后续监听器仍能检查最终目标。中途换锁已有攻击记忆。
        if (event.getTargetType() != LivingChangeTargetEvent.LivingTargetType.BEHAVIOR_TARGET
                || !(event.getEntity() instanceof EntityMaid maid) || maid.level().isClientSide
                || event.getNewAboutToBeSetTarget() == null) return;
        if (maid.getTarget() == null) {
            FireControlHelper.preferredCombatTarget(maid).ifPresent(event::setNewAboutToBeSetTarget);
        }
        // 原任务的自主索敌也可能选中正在返航的龙；不能在清掉攻击记忆之后又立即重锁。
        if (com.piranport.combat.DragonDeathProtection.isDyingDragon(event.getNewAboutToBeSetTarget())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onMaidTick(MaidTickEvent event) {
        EntityMaid maid = event.getMaid();
        if (maid.level().isClientSide) return;
        tickRiggingBuoyancy(maid);
        tickWeaponIcon(maid);
        FireControlHelper.retargetInCombat(maid);
        if (maid.tickCount % 20 != 0) return;
        if (!TaskInjector.isInjected()) TaskInjector.tryInject();
        syncStatsIfChanged(maid);
    }

    private static void tickWeaponIcon(EntityMaid maid) {
        var key = ModAttachmentTypes.MAID_EMPTY_WEAPON.get();
        Item emptyWeapon = maid.getExistingDataOrNull(key);
        if (emptyWeapon == null) return;

        // 只复查实际取弹失败的女仆，补给后即使没有目标也能恢复图标。
        var weapon = maid.getMainHandItem();
        if (!weapon.is(emptyWeapon)) {
            maid.removeData(key);
        } else if (maid.tickCount % AMMO_CHECK_INTERVAL == 0) {
            var handler = MaidWeaponFirer.findHandler(weapon);
            if (handler == null || handler.hasAmmo(maid, weapon)) maid.removeData(key);
        }
    }

    private static void tickRiggingBuoyancy(EntityMaid maid) {
        if (!maid.isAlive() || maid.isPassenger()
                || !(maid.getItemInHand(TransformationManager.CORE_HAND).getItem() instanceof ShipCoreItem)) return;

        // MaidTickEvent 在实体移动前触发，直接取脚下当前水位，避免沿用上一刻或上岸前的高度。
        BlockPos feet = maid.blockPosition();
        FluidState fluid = maid.level().getFluidState(feet);
        if (!fluid.is(FluidTags.WATER)) return;
        double depth = feet.getY() + fluid.getHeight(maid.level(), feet) - maid.getY();
        if (depth <= 0) return;

        Vec3 velocity = maid.getDeltaMovement();
        double rise = WaterBuoyancy.surfaceSpeed(velocity.y, ModCommonConfig.WATER_SURFACE_BUOYANCY.get(), depth);
        maid.setDeltaMovement(velocity.x, rise, velocity.z);
        maid.resetFallDistance();
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof EntityMaid maid && event.getEntity() instanceof ServerPlayer player) {
            MaidCombatStats.Stats stats = MaidCombatStats.get(maid);
            PacketDistributor.sendToPlayer(player, new MaidCombatStatsPayload(
                    maid.getUUID(), stats.kills, stats.totalDamage, stats.shotsFired));
        }
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide) return;
        if (event.getEntity() instanceof EntityMaid maid) {
            MaidCombatStats.remove(maid.getUUID());
            LAST_SYNCED_REVISION.remove(maid.getUUID());
        }
    }

    @SubscribeEvent
    public static void onMaidDeath(LivingDeathEvent event) {
        if (event.isCanceled() || event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof EntityMaid maid)) return;
        if (!AmmoConsumer.forMaid(maid).consumePhysical(ModItems.ELITE_DAMAGE_CONTROL.get())) return;
        event.setCanceled(true);
        maid.setHealth(1.0f);
        maid.clearFire();
        maid.removeEffect(MobEffects.POISON);
        maid.removeEffect(MobEffects.WITHER);
        maid.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 600, 1));
        maid.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0));
        maid.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 1));
        maid.level().broadcastEntityEvent(maid, (byte) 35);
    }

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide()) return;
        EntityMaid attacker = resolveMaidAttacker(event.getSource());
        if (attacker != null) {
            MaidCombatStats.recordDamage(attacker, event.getNewDamage());
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        EntityMaid attacker = resolveMaidAttacker(event.getSource());
        if (attacker != null) {
            MaidCombatStats.recordKill(attacker);
            syncStats(attacker);
        }
    }

    private static void syncStatsIfChanged(EntityMaid maid) {
        MaidCombatStats.Stats stats = MaidCombatStats.get(maid);
        if (LAST_SYNCED_REVISION.getOrDefault(maid.getUUID(), -1L) != stats.revision) {
            syncStats(maid);
        }
    }

    public static void syncStats(EntityMaid maid) {
        MaidCombatStats.Stats stats = MaidCombatStats.get(maid);
        LAST_SYNCED_REVISION.put(maid.getUUID(), stats.revision);
        MaidCombatStatsPayload payload = new MaidCombatStatsPayload(
                maid.getUUID(), stats.kills, stats.totalDamage, stats.shotsFired);
        if (maid.getOwner() instanceof ServerPlayer owner) {
            PacketDistributor.sendToPlayer(owner, payload);
        }
        PacketDistributor.sendToPlayersTrackingEntity(maid, payload);
    }

    private static EntityMaid resolveMaidAttacker(DamageSource source) {
        if (source == null) return null;
        if (source.getEntity() instanceof EntityMaid m) return m;
        Entity direct = source.getDirectEntity();
        if (direct instanceof Projectile p && p.getOwner() instanceof EntityMaid m) return m;
        return null;
    }
}
