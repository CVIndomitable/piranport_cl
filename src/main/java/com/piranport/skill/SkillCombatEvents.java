package com.piranport.skill;

import com.piranport.aviation.FireControlManager;
import com.piranport.combat.FriendlyFireHelper;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.entity.AerialBombEntity;
import com.piranport.entity.AircraftEntity;
import com.piranport.entity.TorpedoEntity;
import com.piranport.npc.follower.DungeonFollowerManager;
import com.piranport.npc.shipgirl.ShipGirlEntity;
import com.piranport.skin.SkinManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = "piranport")
public final class SkillCombatEvents {
    private static final ResourceLocation ARMOR = ResourceLocation.fromNamespaceAndPath("piranport", "skill_unwavering");
    private static final String COOLDOWN_PREFIX = "PiranPortSkillCooldown_";

    private SkillCombatEvents() {}

    @SubscribeEvent
    public static void onAnvil(AnvilUpdateEvent event) {
        if (!event.getRight().isEmpty() && SkillEnchantments.hasSkill(event.getRight())
                && (!event.getRight().is(net.minecraft.world.item.Items.ENCHANTED_BOOK)
                || !SkillEnchantments.isCarrier(event.getLeft()) || SkillEnchantments.hasSkill(event.getLeft())
                || net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentsForCrafting(event.getRight())
                        .keySet().stream().filter(holder -> holder.is(SkillEnchantments.SKILLS)).count() != 1)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) return;
        event.setAmount(outgoingDamage(target, event.getSource(), event.getAmount()));
    }

    public static float outgoingDamage(Entity target, DamageSource source, float damage) {
        Entity direct = source.getDirectEntity();
        Entity attacker = source.getEntity();
        AircraftEntity aircraft = direct instanceof AircraftEntity craft ? craft
                : attacker instanceof AircraftEntity craft ? craft : null;
        if (aircraft != null) attacker = aircraft.getSkillCarrier();
        if (SkillEnchantments.has(attacker, "four_guardians")) damage *= 1.15F;
        if (direct instanceof TorpedoEntity torpedo && !torpedo.isAerialTorpedo()
                && SkillEnchantments.has(attacker, "sub_ambush") && unaware(target, attacker)) {
            damage *= 1.15F;
        }
        if ((aircraft != null && aircraft.isStrikeAircraft() && source.is(net.minecraft.world.damagesource.DamageTypes.THROWN)
                || direct instanceof AerialBombEntity
                || direct instanceof TorpedoEntity torpedo && torpedo.isAerialTorpedo())
                && SkillEnchantments.has(attacker, "long_range_raid")) {
            damage *= 1.5F;
        }
        return damage;
    }

    private static boolean unaware(Entity target, Entity attacker) {
        if (target instanceof Mob mob && (mob.getTarget() == attacker || mob.getLastHurtByMob() == attacker
                || mob.getSensing().hasLineOfSight(attacker))) return false;
        return !(target instanceof Player player) || !FireControlManager.isLocked(player.getUUID(), attacker.getUUID());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel level) || event.getNewDamage() <= 0) return;
        LivingEntity protector = target instanceof OwnableEntity pet ? pet.getOwner() : null;
        if (target instanceof ShipGirlEntity girl && girl.getFollowerOwner() != null
                && level.getEntity(girl.getFollowerOwner()) instanceof LivingEntity owner) protector = owner;
        if (protector != null && protector != target && DungeonNodeBoundary.sameNode(protector, target)
                && ready(protector, "bonds") && !protector.isInvulnerableTo(event.getSource())) {
            startCooldown(protector, "bonds", 2400);
            if (protector.hurt(event.getSource(), event.getOriginalDamage() * 0.5F)) {
                event.setNewDamage(0);
                return;
            }
            protector.getPersistentData().remove(COOLDOWN_PREFIX + "bonds");
        }
        if (event.getNewDamage() >= target.getHealth() + target.getAbsorptionAmount() && ready(target, "lucky_e")) {
            event.setNewDamage(0);
            target.setHealth(Math.max(1, target.getHealth()));
            startCooldown(target, "lucky_e", 2400);
        }
    }

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide()
                || !(entity instanceof ServerPlayer || entity instanceof ShipGirlEntity)) return;
        updateArmor(entity);
        if (!ready(entity, "fearless_ram") || entity.isPassenger() || entity.getArmorValue() <= 0
                || Math.hypot(entity.getX() - entity.xo, entity.getZ() - entity.zo) < 0.25) return;
        boolean hit = false;
        for (LivingEntity target : entity.level().getEntitiesOfClass(LivingEntity.class,
                entity.getBoundingBox().inflate(0.06), other -> other != entity && other.isAlive()
                        && DungeonNodeBoundary.sameNode(entity, other) && !FriendlyFireHelper.shouldBlockHit(other, entity)
                        && !entity.isAlliedTo(other) && !sharesOwner(entity, other))) {
            DamageSource source = entity instanceof Player player ? entity.damageSources().playerAttack(player)
                    : entity.damageSources().mobAttack(entity);
            hit |= target.hurt(source, entity.getArmorValue());
        }
        if (hit) startCooldown(entity, "fearless_ram", 200);
    }

    private static boolean sharesOwner(LivingEntity attacker, LivingEntity target) {
        if (!(target instanceof ShipGirlEntity follower) || follower.getFollowerOwner() == null
                || !(attacker.level() instanceof ServerLevel level)) return false;
        Entity owner = level.getEntity(follower.getFollowerOwner());
        return owner == attacker || owner != null && attacker.isAlliedTo(owner);
    }

    private static boolean ready(LivingEntity entity, String skill) {
        return SkillEnchantments.has(entity, skill)
                && entity.getPersistentData().getLong(COOLDOWN_PREFIX + skill) <= entity.level().getGameTime();
    }

    private static void startCooldown(LivingEntity entity, String skill, int ticks) {
        entity.getPersistentData().putLong(COOLDOWN_PREFIX + skill, entity.level().getGameTime() + ticks);
    }

    public static boolean formationHas(LivingEntity entity, String skill) {
        if (SkillEnchantments.has(entity, skill)) return true;
        ServerPlayer owner;
        if (entity instanceof ServerPlayer player) {
            owner = player;
        } else if (entity instanceof ShipGirlEntity girl && girl.level() instanceof ServerLevel level
                && girl.getFollowerOwner() != null && level.getEntity(girl.getFollowerOwner()) instanceof ServerPlayer player) {
            owner = player;
        } else {
            return false;
        }
        if (!DungeonNodeBoundary.sameNode(owner, entity)) return false;
        if (SkillEnchantments.has(owner, skill)) return true;
        var instance = com.piranport.dungeon.instance.DungeonInstanceManager.get(owner.serverLevel()).getInstanceForPlayer(owner);
        var followers = instance == null ? DungeonFollowerManager.ownedOutsideDungeon(owner)
                : DungeonFollowerManager.getFollowers(owner.serverLevel(), instance.getInstanceId(), owner.getUUID());
        return followers.stream().anyMatch(girl -> DungeonNodeBoundary.sameNode(entity, girl)
                && SkillEnchantments.has(girl, skill));
    }

    private static void updateArmor(LivingEntity entity) {
        var armor = entity.getAttribute(Attributes.ARMOR);
        var toughness = entity.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if (armor == null || toughness == null) return;
        int skin = entity instanceof Player player ? SkinManager.getActiveSkin(player)
                : ((ShipGirlEntity) entity).getSkinVariant();
        int bonus = !formationHas(entity, "unwavering") ? 0 : switch (skin) {
            case 1, 5, 6, 14 -> 3;
            default -> 1;
        };
        double armorBonus = 5.0 * bonus;
        AttributeModifier modifier = armor.getModifier(ARMOR);
        if (modifier != null && modifier.amount() == armorBonus
                || bonus == 0 && !armor.hasModifier(ARMOR)) return;
        armor.removeModifier(ARMOR);
        toughness.removeModifier(ARMOR);
        if (bonus > 0) {
            armor.addTransientModifier(new AttributeModifier(ARMOR, armorBonus, AttributeModifier.Operation.ADD_VALUE));
            toughness.addTransientModifier(new AttributeModifier(ARMOR, 3.0 * bonus, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    public static boolean suppressesAntiAircraft(Mob target) {
        if (!(target.level() instanceof ServerLevel level)) return false;
        return level.players().stream().anyMatch(player -> DungeonNodeBoundary.sameNode(player, target)
                && SkillEnchantments.has(player, "long_range_raid")
                && FireControlManager.isLocked(player.getUUID(), target.getUUID()));
    }
}
