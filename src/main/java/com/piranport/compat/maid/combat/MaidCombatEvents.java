package com.piranport.compat.maid.combat;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTickEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.piranport.compat.maid.task.TaskInjector;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import com.piranport.registry.ModItems;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

public final class MaidCombatEvents {
    private MaidCombatEvents() {}

    @SubscribeEvent
    public static void onMaidTick(MaidTickEvent event) {
        EntityMaid maid = event.getMaid();
        if (maid.level().isClientSide) return;
        if (maid.tickCount % 20 != 0) return;
        if (!TaskInjector.isInjected()) TaskInjector.tryInject();
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide) return;
        if (event.getEntity() instanceof EntityMaid maid) {
            MaidCombatStats.remove(maid.getUUID());
        }
    }

    @SubscribeEvent
    public static void onMaidDeath(LivingDeathEvent event) {
        if (event.isCanceled() || event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof EntityMaid maid)) return;
        if (!(maid.getOwner() instanceof net.minecraft.server.level.ServerPlayer owner)) return;

        Inventory inv = owner.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (!inv.getItem(i).is(ModItems.ELITE_DAMAGE_CONTROL.get())) continue;
            inv.getItem(i).shrink(1);
            event.setCanceled(true);
            maid.setHealth(1.0f);
            maid.clearFire();
            maid.removeEffect(MobEffects.POISON);
            maid.removeEffect(MobEffects.WITHER);
            maid.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 600, 1));
            maid.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0));
            maid.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 1));
            maid.level().broadcastEntityEvent(maid, (byte) 35);
            return;
        }
    }

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent.Pre event) {
        EntityMaid attacker = resolveMaidAttacker(event.getSource());
        if (attacker != null) {
            MaidCombatStats.recordDamage(attacker, event.getNewDamage());
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        EntityMaid attacker = resolveMaidAttacker(event.getSource());
        if (attacker != null) {
            MaidCombatStats.recordKill(attacker);
        }
    }

    private static EntityMaid resolveMaidAttacker(DamageSource source) {
        if (source == null) return null;
        if (source.getEntity() instanceof EntityMaid m) return m;
        Entity direct = source.getDirectEntity();
        if (direct instanceof Projectile p && p.getOwner() instanceof EntityMaid m) return m;
        return null;
    }
}
