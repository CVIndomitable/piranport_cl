package com.piranport.skill;

import static com.piranport.config.ModEquipmentConfig.FOLLOWERS_ENABLED;

import com.piranport.aviation.FireControlManager;
import com.piranport.combat.FriendlyFireHelper;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.entity.AerialBombEntity;
import com.piranport.entity.AircraftEntity;
import com.piranport.entity.TorpedoEntity;
import com.piranport.npc.follower.DungeonFollowerManager;
import com.piranport.npc.shipgirl.ShipGirlEntity;
import com.piranport.skin.SkinManager;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "piranportr")
public final class SkillCombatEvents {
    private static final TagKey<EntityType<?>> RAID_TARGETS = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath("piranportr", "long_range_raid_targets"));
    private static final ResourceLocation ARMOR = ResourceLocation.fromNamespaceAndPath("piranportr", "skill_unwavering");
    private static final String COOLDOWN_PREFIX = SkillCooldowns.PREFIX;
    private static final java.util.Set<DamageSource> REDIRECTING = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    // 同一伤害源可能被多次使用。按单次伤害容器记录倍率，未进入 Pre 的命中也能被回收。
    private static final Map<DamageContainer, Float> ATTACK_BONUSES = new WeakHashMap<>();
    private static final Map<ServerPlayer, RamSample> LAST_POSITION = new WeakHashMap<>();

    public static void resetRam(ServerPlayer player) {
        LAST_POSITION.remove(player);
    }

    record RamSample(long tick, double x, double z) {
        boolean fastEnough(RamSample previous) {
            return previous != null && tick == previous.tick + 1
                    && Math.hypot(x - previous.x, z - previous.z) >= 0.25;
        }
    }

    private static boolean movingFastEnough(LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player)) {
            return Math.hypot(entity.getX() - entity.xo, entity.getZ() - entity.zo) >= 0.25;
        }
        // 玩家移动包在实体 tick 外处理，原版 xo 此时已经重置。
        var sample = new RamSample(player.level().getGameTime(), player.getX(), player.getZ());
        return sample.fastEnough(LAST_POSITION.put(player, sample));
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkillCooldowns.transfer(event.getOriginal().getPersistentData(), player.getPersistentData(), player.level().getGameTime());
        }
    }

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
        if (target.level().isClientSide() || REDIRECTING.contains(event.getSource())) return;
        float multiplier = outgoingDamage(target, event.getSource(), 1F);
        if (multiplier != 1F) {
            ATTACK_BONUSES.put(event.getContainer(), multiplier);
            event.setAmount(event.getAmount() * multiplier);
        }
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
        boolean guaranteed = (aircraft != null && aircraft.isStrikeAircraft() && source.is(net.minecraft.world.damagesource.DamageTypes.THROWN)
                || direct instanceof AerialBombEntity
                || direct instanceof TorpedoEntity torpedo && torpedo.isAerialTorpedo())
                && SkillEnchantments.has(attacker, "long_range_raid");
        // 玩家武器暴击尚未定稿。随从皇家荣耀在 growthDamage 中只结算一次。
        if (guaranteed) com.piranport.combat.HitNotifier.critical(source, target);
        return guaranteed ? damage * 1.5F : damage;
    }

    static boolean detected(boolean locked, boolean recentAttacker, boolean visible, double distanceSq, double range) {
        return locked || recentAttacker || visible && distanceSq <= range * range;
    }

    private static boolean unaware(Entity target, Entity attacker) {
        if (!(attacker instanceof LivingEntity living)) return false;
        if (target instanceof Mob mob) {
            double range = mob.getAttributeValue(Attributes.FOLLOW_RANGE);
            return !detected(mob.getTarget() == attacker, mob.getLastHurtByMob() == attacker,
                    mob.getSensing().hasLineOfSight(attacker), mob.distanceToSqr(attacker), range);
        }
        if (target instanceof Player player) {
            return !FireControlManager.isLocked(player.getUUID(), attacker.getUUID())
                    && player.getLastHurtByMob() != attacker
                    && !com.piranport.handler.PlayerTickHandler.detects(player, living);
        }
        return true;
    }

    static float transferredDamage(float original, float skillMultiplier) {
        return original * skillMultiplier * 0.5F;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel level) || event.getNewDamage() <= 0) return;
        Float multiplier = ATTACK_BONUSES.remove(event.getContainer());
        LivingEntity protector = target instanceof OwnableEntity pet ? pet.getOwner() : null;
        if (protector == null) protector = GolemBuilder.resolve(level, target);
        if (target instanceof ShipGirlEntity girl && girl.getFollowerOwner() != null
                && level.getEntity(girl.getFollowerOwner()) instanceof LivingEntity owner) protector = owner;
        if (!REDIRECTING.contains(event.getSource()) && protector != null && protector != target && DungeonNodeBoundary.sameNode(protector, target)
                && ready(protector, "bonds") && !protector.isInvulnerableTo(event.getSource())) {
            REDIRECTING.add(event.getSource());
            try {
                if (protector.hurt(event.getSource(), transferredDamage(event.getOriginalDamage(), multiplier == null ? 1F : multiplier))) {
                    startCooldown(protector, "bonds", 2400);
                    event.setNewDamage(0);
                    return;
                }
            } finally {
                REDIRECTING.remove(event.getSource());
            }
        }
        if (event.getNewDamage() >= target.getHealth() + target.getAbsorptionAmount() && ready(target, "lucky_e")) {
            event.setNewDamage(0);
            startCooldown(target, "lucky_e", 2400);
        }
    }

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide()
                || !(entity instanceof ServerPlayer || entity instanceof ShipGirlEntity)) return;
        updateArmor(entity);
        if (entity.isPassenger() || !ready(entity, "fearless_ram") || entity.getArmorValue() <= 0) {
            if (entity instanceof ServerPlayer player) resetRam(player);
            return;
        }
        if (!movingFastEnough(entity)) return;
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

    public static float royalBonus(int skin) {
        return switch (skin) {
            case 18, 22, 23 -> 0.20F;
            default -> 0.10F;
        };
    }

    static boolean inFormationRange(double distanceSquared) {
        return distanceSquared <= 64 * 64;
    }

    public static boolean formationHas(LivingEntity entity, String skill) {
        if (SkillEnchantments.has(entity, skill)) return true;
        if (!FOLLOWERS_ENABLED.get()) return false;
        ServerPlayer owner;
        if (entity instanceof ServerPlayer player) {
            owner = player;
        } else if (entity instanceof ShipGirlEntity girl && girl.level() instanceof ServerLevel level
                && girl.getFollowerOwner() != null && level.getEntity(girl.getFollowerOwner()) instanceof ServerPlayer player) {
            owner = player;
        } else {
            return false;
        }
        if (!owner.isAlive() || owner.isSpectator() || !DungeonNodeBoundary.sameNode(owner, entity)) return false;
        boolean dungeon = DungeonNodeBoundary.applies(owner.level());
        if (entity instanceof ShipGirlEntity girl && (DungeonFollowerManager.isHeavilyDamaged(girl)
                || !dungeon && (!girl.isFollowingOrder() || !inFormationRange(girl.distanceToSqr(owner))))) return false;
        var instance = dungeon ? com.piranport.dungeon.instance.DungeonInstanceManager.get(owner.serverLevel()).getInstanceForPlayer(owner) : null;
        if (dungeon && (instance == null || entity instanceof ShipGirlEntity girl
                && !instance.getInstanceId().equals(girl.getFollowerInstance()))) return false;
        if (SkillEnchantments.has(owner, skill)) return true;
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("piranportr", "skill_" + skill);
        for (ShipGirlEntity girl : FORMATIONS.computeIfAbsent(owner.serverLevel(), SkillCombatEvents::indexFollowers)
                .getOrDefault(owner.getUUID(), Map.of()).getOrDefault(id, List.of())) {
            // 索引只筛候选，收回、大破、换节点和离队必须立即停止共享。
            if (!girl.isAlive() || girl.level() != owner.level() || !owner.getUUID().equals(girl.getFollowerOwner())
                    || DungeonFollowerManager.isHeavilyDamaged(girl) || !DungeonNodeBoundary.sameNode(entity, girl)) continue;
            if (instance != null ? instance.getInstanceId().equals(girl.getFollowerInstance())
                    : girl.isRaisedFollower() && girl.getFollowerInstance() == null && girl.isFollowingOrder()
                    && inFormationRange(girl.distanceToSqr(owner))) return true;
        }
        return false;
    }

    // 每个维度每刻最多遍历一次，按主人、技能分组。无技能的随从不进入查询列表。
    private static final Map<ServerLevel, Map<UUID, Map<ResourceLocation, List<ShipGirlEntity>>>> FORMATIONS = new HashMap<>();

    private static Map<UUID, Map<ResourceLocation, List<ShipGirlEntity>>> indexFollowers(ServerLevel level) {
        Map<UUID, Map<ResourceLocation, List<ShipGirlEntity>>> index = new HashMap<>();
        for (var girl : level.getEntities(com.piranport.registry.ModEntityTypes.SHIP_GIRL.get(),
                candidate -> candidate.isAlive() && candidate.getFollowerOwner() != null)) {
            var active = SkillEnchantments.activeSkill(girl);
            if (active != null) index.computeIfAbsent(girl.getFollowerOwner(), ignored -> new HashMap<>())
                    .computeIfAbsent(active, ignored -> new java.util.ArrayList<>()).add(girl);
        }
        return index;
    }

    @SubscribeEvent
    public static void clearFormationIndex(ServerTickEvent.Pre event) {
        FORMATIONS.clear();
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) {
        FORMATIONS.clear();
        LAST_POSITION.clear();
        ATTACK_BONUSES.clear();
        REDIRECTING.clear();
    }

    private static void updateArmor(LivingEntity entity) {
        var armor = entity.getAttribute(Attributes.ARMOR);
        var toughness = entity.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if (armor == null || toughness == null) return;
        int skin = entity instanceof Player player ? SkinManager.getActiveSkin(player)
                : ((ShipGirlEntity) entity).identitySkin();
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
        if (!(target.level() instanceof ServerLevel level) || !target.getType().is(RAID_TARGETS)) return false;
        return level.players().stream().anyMatch(player -> DungeonNodeBoundary.sameNode(player, target)
                && SkillEnchantments.has(player, "long_range_raid")
                && FireControlManager.isPrimaryTarget(player.getUUID(), target.getUUID()));
    }
}
