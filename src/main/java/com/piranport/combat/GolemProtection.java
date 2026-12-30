package com.piranport.combat;

import com.piranport.entity.AircraftEntity;
import com.piranport.npc.shipgirl.ShipGirlEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

@EventBusSubscriber(modid = "piranportr")
public final class GolemProtection {
    private static final String PREFIX = "PiranPortAttackedPlayer_";

    private GolemProtection() {}

    static boolean protectedFrom(CompoundTag history, UUID player) {
        return player != null && !history.getBoolean(PREFIX + player);
    }

    static void record(CompoundTag history, UUID player) {
        history.putBoolean(PREFIX + player, true);
    }

    public static boolean blocks(Entity target, Entity attacker) {
        if (!(target instanceof IronGolem golem) || target.level().isClientSide()) return false;
        if (attacker instanceof AircraftEntity aircraft) {
            attacker = aircraft.getSkillCarrier();
            if (attacker == null && aircraft.getOwnerUUID() != null) {
                return protectedFrom(golem.getPersistentData(), aircraft.getOwnerUUID());
            }
        }
        UUID player = attacker instanceof Player owner ? owner.getUUID()
                : attacker instanceof ShipGirlEntity girl ? girl.getFollowerOwner()
                : attacker instanceof OwnableEntity pet ? pet.getOwnerUUID() : null;
        return protectedFrom(golem.getPersistentData(), player);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(AttackEntityEvent event) {
        if (blocks(event.getTarget(), event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDamage(LivingIncomingDamageEvent event) {
        Entity attacker = event.getSource().getEntity();
        if (blocks(event.getEntity(), attacker)) event.setCanceled(true);
        if (attacker instanceof IronGolem golem && event.getEntity() instanceof Player player
                && !player.level().isClientSide() && event.getAmount() > 0) {
            record(golem.getPersistentData(), player.getUUID());
        }
    }
}
