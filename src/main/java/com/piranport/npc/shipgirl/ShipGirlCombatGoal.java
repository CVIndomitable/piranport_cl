package com.piranport.npc.shipgirl;

import com.piranport.config.ModEquipmentConfig;
import com.piranport.entity.AircraftEntity;
import com.piranport.entity.DeepOceanProjectileEntity;
import com.piranport.entity.TorpedoEntity;
import com.piranport.entity.DepthChargeEntity;
import com.piranport.artillery.ArtilleryItem;
import com.piranport.item.AircraftItem;
import com.piranport.item.AutoCIWSItem;
import com.piranport.item.DepthChargeLauncherItem;
import com.piranport.item.TorpedoLauncherItem;
import com.piranport.item.TorpedoItem;
import com.piranport.combat.cannon.CannonAmmoRules;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.npc.deepocean.DeepOceanSubmarineEntity;
import net.minecraft.world.item.ItemStack;
import com.piranport.npc.ai.NpcCombatTuning;
import com.piranport.registry.ModEntityTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * 舰娘随从战斗 AI：炮击 + 雷击。
 * 参考 CannonAttackGoal（抛物线追踪弹）和 TorpedoAttackGoal（鱼雷齐射）。
 *
 * <p>炮弹/鱼雷手感数值统一走 {@link NpcCombatTuning}（终端可调），不再本地复制。
 */
public class ShipGirlCombatGoal extends Goal {
    private final ShipGirlEntity shipGirl;
    private int fireCooldown = 0;
    private int shotsFired = 0;
    private int nextTrackingShotAt;
    private final java.util.IdentityHashMap<ArtilleryItem, Long> cannonReadyAt = new java.util.IdentityHashMap<>();
    private final java.util.IdentityHashMap<TorpedoLauncherItem, Long> torpedoReadyAt = new java.util.IdentityHashMap<>();
    private int depthChargeCooldown;
    private int sortieCooldown;

    private static final int MIN_TRACKING_INTERVAL = 3;
    private static final int MAX_TRACKING_INTERVAL = 6;

    public ShipGirlCombatGoal(ShipGirlEntity shipGirl) {
        this.shipGirl = shipGirl;
        int span = Math.max(MAX_TRACKING_INTERVAL - MIN_TRACKING_INTERVAL + 1, 1);
        this.nextTrackingShotAt = MIN_TRACKING_INTERVAL + shipGirl.getRandom().nextInt(span);
        setFlags(EnumSet.noneOf(Flag.class));
    }

    @Override
    public boolean canUse() {
        if (!shipGirl.isCombatAiEnabled()) return false;
        if (shipGirl.isRaisedFollower() && shipGirl.isPatrolOrder()) return false;
        if (shipGirl.getFollowerInstance() != null || shipGirl.isRaisedFollower()) return true;
        // 对空优先：飞机不是 LivingEntity，无法进入原版 targetSelector/getTarget
        if (findHostileAircraft() != null) return true;
        LivingEntity target = shipGirl.getTarget();
        if (target == null || !target.isAlive() || com.piranport.combat.GolemProtection.blocks(target, shipGirl)) return false;
        double dist = shipGirl.distanceTo(target);
        return dist <= shipGirl.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void tick() {
        if (shipGirl.getFollowerInstance() != null || shipGirl.isRaisedFollower()) {
            tickFollowerCombat();
            return;
        }
        if (fireCooldown > 0) {
            fireCooldown--;
            return;
        }

        // 防空分支：敌方飞机独立于 LivingEntity 目标系统，复用现有舰炮（强制追踪）
        AircraftEntity airTarget = findHostileAircraft();
        if (airTarget != null) {
            fireCannon(airTarget, true, legacyDamage(), true);
            fireCooldown = ModEquipmentConfig.FOLLOW_COMBAT_FIRE_COOLDOWN.get();
            return;
        }

        LivingEntity target = shipGirl.getTarget();
        if (target == null || !target.isAlive() || com.piranport.combat.GolemProtection.blocks(target, shipGirl)) return;

        fireCannon(target, false, legacyDamage(), true);
        fireCooldown = ModEquipmentConfig.FOLLOW_COMBAT_FIRE_COOLDOWN.get();

        // 雷击冷却独立计算：每轮炮击有 1/N 概率放雷（N 走终端，默认 200）
        if (shipGirl.distanceTo(target) <= NpcCombatTuning.torpedoRange()
                && shipGirl.getRandom().nextInt(NpcCombatTuning.torpedoTriggerRollBound()) == 0) {
            fireTorpedoSalvo(target, NpcCombatTuning.torpedoesPerSalvo(), legacyDamage());
        }
    }

    /** 对空时会强制使用追踪弹道；对海仍按原有射速抽样。 */
    private AircraftEntity findHostileAircraft() {
        return shipGirl.findHostileAircraft(
                shipGirl.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE));
    }

    private float legacyDamage() {
        return (float) shipGirl.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
    }

    private void tickFollowerCombat() {
        if (!(shipGirl.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        if (sortieCooldown > 0) sortieCooldown--;
        if (depthChargeCooldown > 0) depthChargeCooldown--;
        for (AutoCIWSItem gun : shipGirl.isAntiAirSilenced() ? java.util.List.<AutoCIWSItem>of()
                : shipGirl.equipment(AutoCIWSItem.class).toList()) {
            var config = gun.getConfig();
            if (shipGirl.tickCount % Math.max(1, config.interval().get()) != 0) continue;
            AircraftEntity aircraft = shipGirl.findHostileAircraft(config.range().get());
            if (aircraft != null) aircraft.hurt(shipGirl.damageSources().mobAttack(shipGirl),
                    (float) (config.damage().get() * config.barrels().get() * config.accuracy().get())
                            * shipGirl.getFollowerDamageScale());
        }
        if (!shipGirl.canFireGrowthWeapons()) return;
        if (shipGirl.tickCount % 10 != 0) return;
        double range = shipGirl.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
        if (com.piranport.skill.SkillEnchantments.has(shipGirl, "cold_war_vanguard")) {
            var radars = shipGirl.equipment(com.piranport.item.RadarItem.class).toList();
            double surfaceRadarRange = radars.isEmpty() ? 16 : radars.stream()
                    .filter(radar -> radar.getTarget() == com.piranport.item.RadarItem.RadarTarget.SURFACE)
                    .mapToInt(radar -> radar.getRange() + 16).max().orElse(0);
            range = Math.max(range, surfaceRadarRange);
        }
        double scanRange = range;
        var enemyList = level.getEntitiesOfClass(AbstractDeepOceanEntity.class,
                shipGirl.getBoundingBox().inflate(range),
                enemy -> enemy.isAlive()
                        && com.piranport.dungeon.instance.DungeonNodeBoundary.sameNode(shipGirl, enemy)
                        && shipGirl.distanceToSqr(enemy) <= scanRange * scanRange);
        var distance = java.util.Comparator.<AbstractDeepOceanEntity>comparingDouble(shipGirl::distanceToSqr);
        var asw = shipGirl.equipment(com.piranport.item.SonarItem.class).findAny().isEmpty() ? null
                : shipGirl.equipment(DepthChargeLauncherItem.class).findFirst().orElse(null);
        var submarine = asw == null ? null : enemyList.stream()
                .filter(enemy -> enemy instanceof DeepOceanSubmarineEntity && enemy.isUnderWater())
                .min(distance).orElse(null);
        var surface = enemyList.stream().filter(enemy -> !enemy.isUnderWater()).min(distance).orElse(null);

        if (submarine != null) {
            if (shipGirl.isFollowingOrder()) shipGirl.steerFollowerTo(submarine.position(), 1.1);
            if (depthChargeCooldown == 0 && shipGirl.distanceToSqr(submarine) <= 16 * 16
                    && shipGirl.consumeGrowthAmmo(stack -> stack.is(com.piranport.registry.ModItems.DEPTH_CHARGE.get()), asw.getChargeCount())) {
                var configDamage = com.piranport.config.ModProjectilesConfig.DEPTH_CHARGE_DAMAGE.get();
                var power = com.piranport.config.ModProjectilesConfig.DEPTH_CHARGE_EXPLOSION_POWER.get();
                for (int i = 0; i < asw.getChargeCount(); i++) {
                    var charge = new DepthChargeEntity(level, shipGirl, configDamage.floatValue()
                            * shipGirl.getFollowerDamageScale(), power.floatValue());
                    Vec3 aim = submarine.position().subtract(shipGirl.position());
                    charge.shoot(aim.x, 1, aim.z, 0.9f, 3);
                    level.addFreshEntity(charge);
                }
                depthChargeCooldown = asw.getCooldownTicks();
            }
        }

        Entity cannonTarget = shipGirl.isSmallEscort() ? shipGirl.findHostileAircraft(Math.min(range, 32)) : null;
        if (cannonTarget == null && submarine == null) cannonTarget = surface;
        if (shipGirl.isRaisedFollower()) {
            fireGrowthWeapons(level, cannonTarget, submarine == null ? surface : null);
            if (sortieCooldown == 0 && (surface != null || shipGirl.findHostileAircraft(range) != null)
                    && shipGirl.launchGrowthAircraft(level, surface)) sortieCooldown = 400;
            return;
        }
        var cannons = shipGirl.equipment(ArtilleryItem.class).toList();
        long now = level.getGameTime();
        if (!cannons.isEmpty()) {
            Entity target = cannonTarget;
            if (target != null) {
                for (ArtilleryItem gun : cannons) {
                    if (cannonReadyAt.getOrDefault(gun, 0L) > now) continue;
                    ItemStack weapon = new ItemStack(gun);
                    int barrels = gun.getBarrelCount();
                    if (!shipGirl.consumeGrowthAmmo(ammo -> com.piranport.combat.cannon.CannonAmmoRules.matchesCaliber(
                            ammo, weapon, level), barrels)) continue;
                    for (int i = 0; i < barrels; i++) {
                        fireCannon(target, target instanceof AircraftEntity, gun.getDamage()
                                * shipGirl.getFollowerDamageScale(), false);
                    }
                    if (CannonAmmoRules.familyForWeapon(weapon, level) == CannonAmmoRules.CaliberFamily.LARGE) {
                        shipGirl.silenceAntiAir();
                    }
                    cannonReadyAt.put(gun, now + (long) Math.ceil(gun.getReloadTicksExact() * shipGirl.growthReload()));
                }
            }
        }
        if (surface != null && submarine == null
                && shipGirl.distanceToSqr(surface) <= NpcCombatTuning.torpedoRange() * NpcCombatTuning.torpedoRange()) {
            var launchers = shipGirl.equipment(TorpedoLauncherItem.class).toList();
            for (var launcher : launchers) {
                if (torpedoReadyAt.getOrDefault(launcher, 0L) > now) continue;
                if (!shipGirl.consumeGrowthAmmo(stack -> stack.getItem() instanceof com.piranport.item.TorpedoItem torpedo
                        && torpedo.getCaliber() == launcher.getCaliber(), launcher.getTubeCount())) continue;
                fireTorpedoSalvo(surface, launcher.getTubeCount(), 8 * shipGirl.getFollowerDamageScale());
                double reload = shipGirl.growthReload();
                if (com.piranport.skill.SkillCombatEvents.formationHas(shipGirl, "torpedo_squadron")) reload *= 0.85;
                int ticks = com.piranport.combat.ReloadHelper.TORPEDO_RELOAD_TICKS;
                torpedoReadyAt.put(launcher, now + (long) Math.ceil(ticks * reload));
            }
        }
        if (sortieCooldown == 0 && (surface != null || shipGirl.findHostileAircraft(range) != null)) {
            for (var plane : shipGirl.equipment(AircraftItem.class).toList()) {
                var stack = new ItemStack(plane);
                var definition = com.piranport.aviation.AircraftDefinitionService.resolve(stack);
                if (definition == null || definition.isRecon()) continue;
                var payload = definition.payloadItem() == null ? null
                        : net.minecraft.core.registries.BuiltInRegistries.ITEM.get(definition.payloadItem());
                if (!shipGirl.consumeSortieSupplies(payload)) continue;
                if (level.addFreshEntity(AircraftEntity.createFollowerAircraft(shipGirl, stack, surface))) {
                    sortieCooldown = 400;
                }
            }
        }
    }

    private void fireGrowthWeapons(net.minecraft.server.level.ServerLevel level, Entity cannonTarget, LivingEntity surface) {
        double reload = shipGirl.growthReload();
        for (ItemStack weapon : shipGirl.growthWeapons().toList()) {
            if (weapon.getItem() instanceof ArtilleryItem gun && cannonTarget != null) {
                var data = gun.getEffectiveData(level);
                var ammo = shipGirl.loadGrowthWeapon(weapon, data.barrels(), (int) Math.ceil(data.reloadTime() * reload),
                        stack -> CannonAmmoRules.matchesCaliber(stack, weapon, level));
                if (ammo.isEmpty()) continue;
                for (int i = 0; i < data.barrels(); i++) {
                    fireCannon(cannonTarget, cannonTarget instanceof AircraftEntity, data.damage(), false);
                }
                if (ammo.is(com.piranport.item.ShipCoreItem.LARGE_SHELLS)) shipGirl.silenceAntiAir();
            } else if (weapon.getItem() instanceof TorpedoLauncherItem launcher && surface != null
                    && shipGirl.isInWater() && surface.isInWater()
                    && shipGirl.distanceToSqr(surface) <= NpcCombatTuning.torpedoRange() * NpcCombatTuning.torpedoRange()) {
                double multiplier = com.piranport.skill.SkillCombatEvents.formationHas(shipGirl, "torpedo_squadron") ? 0.85 : 1;
                int ticks = (int) Math.ceil(com.piranport.combat.ReloadHelper.STANDARD_TORPEDO_RELOAD_TICKS * reload * multiplier);
                var ammo = shipGirl.loadGrowthWeapon(weapon, launcher.getTubeCount(), ticks,
                        stack -> stack.getItem() instanceof TorpedoItem torpedo && torpedo.getCaliber() == launcher.getCaliber()
                                && !torpedo.isWireGuided());
                if (ammo.getItem() instanceof TorpedoItem torpedo) {
                    fireTorpedoSalvo(surface, launcher.getTubeCount(), torpedo.getDamage(), torpedo);
                }
            }
        }
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    private void fireCannon(Entity target, boolean forceTracking, float damage, boolean legacy) {
        if (shipGirl.level().isClientSide()) return;

        shotsFired++;
        boolean tracking = forceTracking || (shotsFired >= nextTrackingShotAt);
        if (tracking) {
            int span = Math.max(MAX_TRACKING_INTERVAL - MIN_TRACKING_INTERVAL + 1, 1);
            shotsFired = 0;
            nextTrackingShotAt = MIN_TRACKING_INTERVAL + shipGirl.getRandom().nextInt(span);
        }

        DeepOceanProjectileEntity.BallisticType ballistic = tracking
                ? DeepOceanProjectileEntity.BallisticType.PARABOLIC_TRACKING
                : DeepOceanProjectileEntity.BallisticType.PARABOLIC;

        // 爆炸威力与深海炮弹共用同一终端参数，避免两处各写一份 1.5f 后改一处漏一处。
        float explosionPower = legacy ? ModEquipmentConfig.DEEP_OCEAN_PROJECTILE_EXPLOSION_POWER.get().floatValue() : 0;
        DeepOceanProjectileEntity shell = new DeepOceanProjectileEntity(
                shipGirl.level(), shipGirl, shipGirl.growthDamage(damage), explosionPower, ballistic);

        if (tracking) {
            shell.setTrackingTarget(target);
        }

        Vec3 aim = target.getEyePosition().subtract(shipGirl.getEyePosition());
        double hDist = aim.horizontalDistance();
        double arcY = hDist * ModEquipmentConfig.FOLLOW_COMBAT_SHELL_ARC_FACTOR.get();
        shell.shoot(aim.x, aim.y + arcY, aim.z,
                NpcCombatTuning.shellSpeed(), NpcCombatTuning.shellInaccuracy() * shipGirl.growthSpread());

        shipGirl.level().addFreshEntity(shell);
    }

    private void fireTorpedoSalvo(LivingEntity target, int count, float damage) {
        fireTorpedoSalvo(target, count, damage, null);
    }

    private void fireTorpedoSalvo(LivingEntity target, int count, float damage, TorpedoItem ammo) {
        if (shipGirl.level().isClientSide()) return;

        ShipGirlRoster character = ShipGirlRoster.bySkin(shipGirl.getSkinVariant());
        boolean submarineLaunch = character != null
                && character.hull() == ShipGirlRoster.Hull.SUBMARINE;
        Vec3 aim = target.position().subtract(shipGirl.position()).normalize();
        double baseAngle = Math.atan2(aim.z, aim.x);
        float speed = NpcCombatTuning.torpedoSalvoSpeed();

        for (int i = 0; i < count; i++) {
            double offset = (i - (count - 1) / 2.0) * Math.toRadians(NpcCombatTuning.spreadAngle());
            double angle = baseAngle + offset;

            TorpedoEntity torpedo = ammo == null ? new TorpedoEntity(ModEntityTypes.TORPEDO_ENTITY.get(), shipGirl.level())
                    : new TorpedoEntity(shipGirl.level(), shipGirl, ammo.getCaliber());
            if (ammo != null) {
                torpedo.setSpeed(ammo.getSpeed());
                torpedo.setLifetime(ammo.getLifetimeTicks());
                torpedo.setMagnetic(ammo.isMagnetic());
                torpedo.setAcoustic(ammo.isAcoustic());
                torpedo.setOxygen(ammo.isOxygen());
            }
            torpedo.setPos(shipGirl.getX(), shipGirl.getY() + 0.2, shipGirl.getZ());
            torpedo.setOwner(shipGirl);
            if (submarineLaunch) torpedo.setSurfaceSeeking(true);
            // 舰娘鱼雷刻意走玩家侧 ATTACK_DAMAGE 属性（跟随舰娘配装加成）；深海鱼雷则用按舰种 JSON 配置的 getTorpedoDamage()，两边口径不同是有意的
            torpedo.setDamage(shipGirl.growthDamage(damage));

            double dx = Math.cos(angle);
            double dz = Math.sin(angle);
            double actualSpeed = ammo == null ? speed : torpedo.getTorpedoSpeed();
            torpedo.setDeltaMovement(dx * actualSpeed, 0, dz * actualSpeed);

            shipGirl.level().addFreshEntity(torpedo);
        }
    }
}
