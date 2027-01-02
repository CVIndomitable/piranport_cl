package com.piranport.entity;

import com.piranport.aviation.FireControlManager;
import com.piranport.aviation.ReconManager;
import com.piranport.aviation.combat.AircraftCombatService;
import com.piranport.aviation.combat.TargetResolution;
import com.piranport.combat.CombatTargeting;
import com.piranport.combat.DragonDeathProtection;
import com.piranport.combat.FireControlTargetState;
import com.piranport.component.AircraftAttackMode;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.dungeon.instance.DungeonFleetApproach;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.network.FireControlSyncPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.UUID;

/**
 * 飞机服务端飞行主循环。
 *
 * <p>玩家飞机与自主飞机共用同一套燃料、留空、脱困、距离、状态机与移动约束；
 * 差异只体现在三处：
 * <ul>
 *   <li>目标来源：玩家走火控锁定，自主飞机走自主索敌；</li>
 *   <li>返航终点：玩家飞回所属者并返还物品，自主飞机飞回母舰后销毁；</li>
 *   <li>侦察：只有玩家飞机有 RECON_ACTIVE 状态。</li>
 * </ul>
 */
final class AircraftFlight {
    private AircraftFlight() {}

    static void tickServer(AircraftEntity craft, @Nullable Player owner) {
        AircraftEntity.FlightState state = craft.getFlightState();
        if (state == AircraftEntity.FlightState.REMOVED) {
            craft.discard();
            return;
        }

        // 女仆放飞的自主机带有显式目标。龙返航后直接收机，不能落入深海机的最近玩家回退。
        if (craft.isAutonomous() && DragonDeathProtection.isDyingDragon(craft.autonomousTarget())) {
            craft.autonomousTarget = null;
            craft.startReturning("target_lost");
            return;
        }

        if (craft.isDeepOceanAircraft() && craft.autonomousTarget != null
                && !validSortieTarget(craft, craft.autonomousTarget)) {
            craft.autonomousTarget = null;
            if (state == AircraftEntity.FlightState.ATTACKING && !craft.definition().isGunFighter()) {
                craft.resumeCruising();
                return;
            }
        }

        if (owner != null && state != craft.lastKnownState) {
            craft.handleStateTransition(craft.lastKnownState, state, owner);
            craft.lastKnownState = state;
        }

        craft.airtimeTicks++;
        craft.stateTicks++;

        // 燃料消耗：仅在主动飞行阶段
        if (state == AircraftEntity.FlightState.CRUISING
                || state == AircraftEntity.FlightState.ATTACKING
                || state == AircraftEntity.FlightState.RECON_ACTIVE) {
            if (state != AircraftEntity.FlightState.RECON_ACTIVE && craft.getFuelCapacity() > 0 && craft.hasFuel()
                    && craft.airtimeTicks % Math.max(1, Math.round(ModEquipmentConfig.AIRCRAFT_FUEL_BURN_INTERVAL.get()
                    * (craft.hasShuttleBombing() ? 1.5F : 1.0F))) == 0) {
                craft.consumeFuel();
            }
            if (!craft.hasFuel()) {
                if (craft.isAutonomous()) {
                    // 自主机没油也先飞回母舰，到附近再销毁；不再在半路凭空消失。
                    craft.startReturning("fuel_empty");
                    return;
                }
                craft.markForcedReturn();
                craft.startReturning("fuel_empty");
                if (owner instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                    serverPlayer.displayClientMessage(Component.translatable(
                            "message.piranportr.aircraft_no_fuel", craft.getDisplayName()), true);
                }
                return;
            }
        }

        // 防御：最大留空时间
        if (craft.airtimeTicks >= ModEquipmentConfig.AIRCRAFT_MAX_AIRTIME.get()
                && !(craft.isDeepOceanAircraft() && state == AircraftEntity.FlightState.RETURNING)) {
            if (craft.isAutonomous()) {
                // 先飞回母舰，避免半路凭空消失；返航本身有 return_timeout 兜底，
                // 所以已在返航时不再按滞空上限立即销毁。
                if (state != AircraftEntity.FlightState.RETURNING) {
                    craft.startReturning("max_airtime");
                }
                return;
            }
            if (state == AircraftEntity.FlightState.RETURNING) {
                craft.recallAndRemove();
                return;
            }
            craft.markForcedReturn();
            craft.startReturning("max_airtime");
            return;
        }

        // 防御：脱困检测（侦察悬停时不判）
        if (state != AircraftEntity.FlightState.RECON_ACTIVE
                && craft.stateTicks % ModEquipmentConfig.AIRCRAFT_STUCK_CHECK_INTERVAL.get() == 0) {
            double moved = craft.position().distanceTo(craft.stuckCheckPos);
            if (moved < ModEquipmentConfig.AIRCRAFT_STUCK_THRESHOLD.get()) {
                craft.stuckTicks += ModEquipmentConfig.AIRCRAFT_STUCK_CHECK_INTERVAL.get();
                if (craft.stuckTicks >= ModEquipmentConfig.AIRCRAFT_STUCK_CHECK_INTERVAL.get() * 2) {
                    if (craft.isAutonomous()) {
                        craft.discard();
                        return;
                    }
                    craft.markForcedReturn();
                    craft.recallAndRemove();
                    return;
                }
            } else {
                craft.stuckTicks = 0;
            }
            craft.stuckCheckPos = craft.position();
        }

        if (!tickDistanceLimit(craft, owner, state)) {
            return;
        }

        if (craft.attackCooldown > 0) craft.attackCooldown--;

        switch (state) {
            case LAUNCHING -> tickLaunching(craft, owner);
            case CRUISING -> tickCruising(craft, owner);
            case ATTACKING -> tickAttacking(craft, owner);
            case RETURNING -> tickReturning(craft, owner);
            case RECON_ACTIVE -> {
                if (owner != null) AircraftAswRecon.tickReconActive(craft, owner);
            }
            case REMOVED -> {
                return;
            }
        }

        // 反潜声呐扫描：仅玩家所属的反潜机，在巡航/攻击时每 20 tick 一次
        if (owner != null && craft.hasSonar()
                && (state == AircraftEntity.FlightState.CRUISING
                || state == AircraftEntity.FlightState.ATTACKING)
                && craft.tickCount % 20 == 0) {
            AircraftAswRecon.tickAswSonar(craft, owner);
        }

        if (craft.isRemoved()) return;
        applyTurnRadiusConstraint(craft, state);
        if (state == AircraftEntity.FlightState.RECON_ACTIVE && owner instanceof net.minecraft.server.level.ServerPlayer player) {
            double factor = craft.reconLoading().limit(craft, craft.getDeltaMovement());
            craft.reconChunks.notifyOwner(player, factor, craft.tickCount);
            // 保留进入侦察前的扣油相位。只抵扣因加载损失的飞行时间，实际留空计时照常推进。
            int interval = Math.max(1, Math.round(ModEquipmentConfig.AIRCRAFT_FUEL_BURN_INTERVAL.get()
                    * (craft.hasShuttleBombing() ? 1.5F : 1.0F)));
            if (craft.reconFuelTicks < 0) craft.reconFuelTicks = (craft.airtimeTicks - 1) % interval;
            craft.reconFuelTicks = craft.reconFuelTicks % interval + factor;
            if (craft.reconFuelTicks >= interval) {
                craft.reconFuelTicks -= interval;
                craft.consumeFuel();
            }
        } else if (state == AircraftEntity.FlightState.RETURNING && craft.isReconAircraft() && owner != null) {
            craft.reconLoading().limit(craft, craft.getDeltaMovement());
        }

        Vec3 velocity = craft.getDeltaMovement();
        if (craft.isDeepOceanAircraft() && craft.level() instanceof ServerLevel server && DungeonNodeBoundary.applies(server)) {
            BlockPos next = BlockPos.containing(craft.position().add(velocity));
            if (DungeonNodeBoundary.tile(next) != DungeonNodeBoundary.tile(craft.blockPosition())) {
                craft.startReturning("node_boundary");
                return;
            }
            if (!DungeonFleetApproach.canAdvance(server, craft, next, velocity)) return;
        }
        double horizontalDistance = velocity.horizontalDistance();
        if (horizontalDistance > 0.001) {
            craft.setYRot((float) (Math.atan2(-velocity.x, velocity.z) * (180.0 / Math.PI)));
            craft.setXRot((float) (Math.atan2(-velocity.y, horizontalDistance) * (180.0 / Math.PI)));
        }
        craft.setPos(craft.getX() + velocity.x, craft.getY() + velocity.y, craft.getZ() + velocity.z);
    }

    // ===== 状态实现 =====

    private static void tickLaunching(AircraftEntity craft, @Nullable Player owner) {
        double phase = craft.phaseSpeedCoefficient();
        Vec3 anchor = anchor(craft, owner);
        double targetY = anchor.y + ModEquipmentConfig.AIRCRAFT_CRUISE_ALTITUDE.get();
        double difference = targetY - craft.getY();
        double rise = Math.min(craft.panelSpeed() * phase, Math.abs(difference));
        double forwardSpeed = craft.panelSpeed() * phase;
        craft.setDeltaMovement(
                Math.cos(craft.orbitAngle) * forwardSpeed,
                difference > 0 ? rise : -rise,
                Math.sin(craft.orbitAngle) * forwardSpeed);
        if (craft.stateTicks >= ModEquipmentConfig.AIRCRAFT_LAUNCH_TICKS.get()
                || Math.abs(difference) < ModEquipmentConfig.AIRCRAFT_LAUNCH_COMPLETE_DY.get()) {
            craft.setState(owner != null && craft.isReconAircraft()
                    ? AircraftEntity.FlightState.RECON_ACTIVE
                    : AircraftEntity.FlightState.CRUISING);
        }
    }

    private static void tickCruising(AircraftEntity craft, @Nullable Player owner) {
        // hasFired 在投弹时置位，随存档保存。先回到当前编队的盘旋区，再允许接战。
        boolean regrouping = craft.hasFired && craft.definition().isAirPatrol(craft.remainingAmmo);
        if (!regrouping && (owner != null ? tryEngagePlayerTargets(craft, owner)
                : tryEngageAutonomousTargets(craft))) return;

        if (owner != null && craft.patrolCenter != null && craft.patrolUntil >= craft.level().getGameTime()) {
            orbit(craft, craft.patrolCenter, craft.patrolCenter.y, craft.patrolRadius);
            return;
        }
        // FOLLOW：围绕玩家的侦察机盘旋；没有侦察机则退回玩家/母舰
        if (owner != null && craft.attackMode == AircraftAttackMode.FOLLOW) {
            if (craft.tickCount - craft.reconCacheTick > 20
                    || craft.cachedReconAircraft != null && craft.cachedReconAircraft.isRemoved()) {
                craft.cachedReconAircraft = findOwnerReconAircraft(craft, owner);
                craft.reconCacheTick = craft.tickCount;
            }
            AircraftEntity reconAircraft = craft.cachedReconAircraft;
            if (reconAircraft != null) {
                orbit(craft, reconAircraft.position(), reconAircraft.getY());
                return;
            }
        }

        Vec3 anchor = anchor(craft, owner);
        orbit(craft, anchor, anchor.y + ModEquipmentConfig.AIRCRAFT_CRUISE_ALTITUDE.get());
    }

    private static void orbit(AircraftEntity craft, Vec3 center, double targetY) {
        orbit(craft, center, targetY, ModEquipmentConfig.AIRCRAFT_ORBIT_RADIUS.get());
    }

    private static void orbit(AircraftEntity craft, Vec3 center, double targetY, double radius) {
        if (craft.hasFired && craft.definition().isAirPatrol(craft.remainingAmmo)
                && insidePatrolArea(craft.position(), center, targetY, radius)) {
            craft.hasFired = false;
        }
        double phase = craft.phaseSpeedCoefficient();
        craft.orbitAngle += craft.panelSpeed()
                * ModEquipmentConfig.AIRCRAFT_ORBIT_ANGULAR_RATE.get() * phase;
        Vec3 target = new Vec3(
                center.x + Math.cos(craft.orbitAngle) * radius,
                targetY,
                center.z + Math.sin(craft.orbitAngle) * radius);
        Vec3 toTarget = target.subtract(craft.position());
        double distance = toTarget.length();
        craft.setDeltaMovement(distance > 0.1
                ? toTarget.normalize().scale(Math.min(craft.panelSpeed() * phase, distance))
                : Vec3.ZERO);
    }

    static boolean insidePatrolArea(Vec3 position, Vec3 center, double targetY, double radius) {
        return Math.abs(position.y - targetY) <= 3
                && Math.hypot(position.x - center.x, position.z - center.z) <= radius + 3;
    }

    private static void tickAttacking(AircraftEntity craft, @Nullable Player owner) {
        if (owner != null) {
            AircraftCombatService.tickAttacking(craft, owner);
            return;
        }

        if (craft.remainingAmmo <= 0 && !craft.definition().isAirPatrol(craft.remainingAmmo)) {
            // 打完弹不再原地销毁：返航回母舰，和玩家收飞机一致。
            craft.startReturning("ammo_depleted");
            return;
        }
        // 机种分工：
        // - GUN 战斗机由 GunAttackStrategy 自己解析「玩家飞机 / 中立生物」；
        // - 火箭机、轰炸机、鱼雷机、俯冲轰炸机、反潜机一律把水面玩家本体作为对海目标。
        //   玩家飞机是 AircraftEntity（非 LivingEntity），不会被这里的 Player 扫描误选。
        if (!craft.getResolvedDefinition().isGunFighter() && !craft.definition().isAirPatrol(craft.remainingAmmo)) {
            // 女仆/其他外部载体创建的飞机已有明确目标时保持该目标；
            // 深海自主飞机没有绑定目标时才使用最近玩家规则。
            LivingEntity target = craft.autonomousTarget();
            if (target == null || !target.isAlive() || target.isRemoved()
                    || target.level() != craft.level()
                    || craft.definition().isFighterBomber()
                        && (TargetResolution.isAirborneTarget(target) || target.isUnderWater())) {
                target = nearestSurfacePlayer(craft);
                craft.autonomousTarget = target;
            }
            if (target == null) {
                craft.setState(AircraftEntity.FlightState.CRUISING);
                return;
            }
        }
        AircraftCombatService.tickAutonomousAttacking(craft);
    }

    private static void tickReturning(AircraftEntity craft, @Nullable Player owner) {
        if (owner == null) {
            tickAutonomousReturning(craft);
            return;
        }
        // 侦察机返航票据随飞机移动，避免区块卸载导致返航冻结
        AircraftAswRecon.tickReturnLoading(craft);
        // 返航超时兜底：直接回收并返还物品，不判定战损
        if (craft.stateTicks >= ModEquipmentConfig.AIRCRAFT_RETURN_TIMEOUT_TICKS.get()) {
            craft.recallAndRemove();
            return;
        }
        double phase = craft.phaseSpeedCoefficient();
        Vec3 toOwner = owner.getEyePosition().subtract(craft.position());
        double distance = toOwner.length();
        if (distance < ModEquipmentConfig.AIRCRAFT_RETURN_ARRIVAL_DISTANCE.get()) {
            AircraftResupply.recallAndRemove(craft, true);
            return;
        }
        craft.setDeltaMovement(toOwner.normalize().scale(Math.min(craft.panelSpeed() * phase, distance)));
    }

    /**
     * 自主机返航：飞回母舰（深海航母），到附近后销毁并释放甲板槽位。
     *
     * <p>母舰已经沉没/移除时退回放飞点；连放飞点都没有才直接销毁。
     * 返航超时沿用玩家机口径，避免母舰被卡住时飞机永远占着甲板槽位。</p>
     */
    private static void tickAutonomousReturning(AircraftEntity craft) {
        LivingEntity carrier = craft.isFollowerAircraft() ? craft.getFollowerCarrier() : craft.getAircraftOwnerEntity();
        Vec3 home = null;
        if (carrier != null && carrier.isAlive() && !carrier.isRemoved()) {
            home = carrier.getEyePosition();
        } else if (craft.homePosition.lengthSqr() > 1.0E-6) {
            home = craft.homePosition;
        }
        if (home == null) {
            craft.discard();
            return;
        }
        if (craft.stateTicks >= ModEquipmentConfig.AIRCRAFT_RETURN_TIMEOUT_TICKS.get()) {
            craft.discard();
            return;
        }
        Vec3 toHome = home.subtract(craft.position());
        double distance = toHome.length();
        if (distance < ModEquipmentConfig.AIRCRAFT_RETURN_ARRIVAL_DISTANCE.get()) {
            // 到达母舰附近即视为回收；onRemovedFromLevel 会通知母舰释放甲板槽位。
            if (carrier instanceof com.piranport.npc.shipgirl.ShipGirlEntity girl && craft.isFollowerAircraft()) {
                girl.finishGrowthFlight(craft.getUUID(), true);
            }
            craft.discard();
            return;
        }
        double phase = craft.phaseSpeedCoefficient();
        craft.setDeltaMovement(toHome.normalize().scale(Math.min(craft.panelSpeed() * phase, distance)));
    }

    // ===== 索敌 =====

    private static boolean tryEngagePlayerTargets(AircraftEntity craft, Player owner) {
        boolean canAttack = craft.usesBulletAttack() || craft.requiresPayload();
        if (craft.isReconAircraft() || !canAttack) return false;

        // 战轰两阶段都周期性重扫，投弹后不再受上一轮海面火控及一次性索敌标记影响。
        if (craft.definition().isFighterBomber()) {
            if (craft.autoSeekCooldown > 0 && (craft.autoSeekDone
                    || FireControlManager.getTargets(owner.getUUID()).isEmpty())) {
                craft.autoSeekCooldown--;
                return false;
            }
            craft.autoSeekDone = true;
            boolean patrol = craft.definition().isAirPatrol(craft.remainingAmmo);
            boolean found = patrol ? TargetResolution.resolveFighterTarget(craft, owner) != null
                    : TargetResolution.resolveGroundTarget(craft, owner, target -> !target.isUnderWater()) != null;
            if (!found) {
                craft.autoSeekCooldown = ModEquipmentConfig.FIGHTER_RESCAN_INTERVAL.get();
                return false;
            }
            craft.autoSeekCooldown = 0;
            craft.setState(AircraftEntity.FlightState.ATTACKING);
            return true;
        }

        boolean hasLocks = !FireControlManager.getTargets(owner.getUUID()).isEmpty();
        if (hasLocks) {
            boolean canEngage;
            if (craft.hasSonar()) {
                canEngage = hasAliveAswLockedTarget(craft, owner);
            } else if (craft.usesBulletAttack()) {
                // 战斗机/火箭机：空中锁定优先；火箭机在没有空中锁定时可接地面锁定
                canEngage = hasAliveAirLockedTarget(craft, owner)
                        || (craft.getResolvedDefinition().attackProfile()
                                == com.piranport.aviation.AircraftDefinition.AttackProfile.ROCKET
                            && hasAliveGroundLockedTarget(craft, owner));
            } else if (craft.isPayloadAttacker()) {
                canEngage = hasAliveGroundLockedTarget(craft, owner);
            } else {
                canEngage = false;
            }
            if (canEngage) {
                craft.hasEverHadFireControl = true;
                craft.setState(AircraftEntity.FlightState.ATTACKING);
                return true;
            }
            // 锁定目标全部死亡：清理后如果列表变空，允许回到一次性自动索敌。
            // 飞机可能早于服务端 tick 末清走失效目标，列表变化时由本次清理负责同步。
            if (craft.level() instanceof ServerLevel serverLevel && FireControlManager.removeDeadTargets(
                    owner.getUUID(), uuid -> FireControlTargetState.lost(serverLevel.getEntity(uuid)))) {
                FireControlSyncPayload.syncIfServerPlayer(owner);
            }
            hasLocks = !FireControlManager.getTargets(owner.getUUID()).isEmpty();
        }
        if (hasLocks) return false;

        // 无火控锁定：轰炸机等只自动搜索一次；纯战斗机周期性重扫，
        // 否则起飞后才出现的幻翼/女仆野生妖精永远不会被已经在空中的战斗机接战。
        boolean fighter = craft.getResolvedDefinition().isGunFighter();
        if (craft.hasEverHadFireControl) return false;
        if (!fighter && craft.autoSeekDone) return false;
        if (craft.autoSeekCooldown > 0) {
            craft.autoSeekCooldown--;
            return false;
        }
        craft.autoSeekDone = true;
        ServerLevel serverLevel = craft.level() instanceof ServerLevel level ? level : null;
        if (serverLevel == null) return false;
        double seekRange = fighter
                ? ModEquipmentConfig.AIRCRAFT_AUTONOMOUS_SEEK_RANGE.get()
                : ModEquipmentConfig.AIRCRAFT_AUTO_SEEK_RANGE.get();
        AABB box = craft.getBoundingBox().inflate(seekRange);
        boolean hasNearbyTarget;
        if (craft.hasSonar()) {
            hasNearbyTarget = !serverLevel.getEntitiesOfClass(LivingEntity.class, box,
                    entity -> entity.isAlive() && entity != owner
                            && AircraftAswRecon.isHostileAswTarget(owner, entity)).isEmpty();
        } else if (craft.usesBulletAttack()) {
            // 战斗机自动起飞/进入攻击态必须与实际目标解析保持同一口径：
            // 原版 Phantom/Vex 和其他模组 FlyingMob 不能漏在“只有 Monster/飞机”的旧入口外。
            hasNearbyTarget = !serverLevel.getEntitiesOfClass(Entity.class, box,
                    entity -> entity.isAlive() && entity != craft
                            && TargetResolution.isAirborneTarget(entity)
                            && !entity.isAlliedTo(owner)
                            && (CombatTargeting.isHostileTarget(owner, entity)
                                || entity instanceof net.minecraft.world.entity.FlyingMob)).isEmpty();
        } else {
            hasNearbyTarget = !serverLevel.getEntitiesOfClass(LivingEntity.class, box,
                    entity -> entity.isAlive() && entity != owner
                            && entity instanceof Monster
                            && !TargetResolution.isAirborneTarget(entity)).isEmpty();
        }
        if (hasNearbyTarget) {
            craft.autoSeekCooldown = 0;
            craft.setState(AircraftEntity.FlightState.ATTACKING);
            return true;
        }
        if (fighter) craft.autoSeekCooldown = ModEquipmentConfig.FIGHTER_RESCAN_INTERVAL.get();
        return false;
    }

    private static boolean tryEngageAutonomousTargets(AircraftEntity craft) {
        if (!craft.usesBulletAttack() && !craft.requiresPayload()) return false;
        ServerLevel serverLevel = craft.level() instanceof ServerLevel level ? level : null;
        if (serverLevel == null) return false;

        if (craft.definition().isAirPatrol(craft.remainingAmmo)) {
            if (TargetResolution.resolveAutonomousFighterTarget(craft) == null) return false;
            craft.setState(AircraftEntity.FlightState.ATTACKING);
            return true;
        }

        // 兼容女仆等外部载体：创建时绑定的目标优先于深海自主机的默认索敌。
        // 否则女仆放出的飞机会把“传入目标”丢掉，改去寻找最近玩家或空中中立生物。
        LivingEntity explicitTarget = craft.autonomousTarget();
        if (explicitTarget != null && explicitTarget.level() == craft.level()
                && explicitTarget.isAlive() && !explicitTarget.isRemoved()) {
            craft.setState(AircraftEntity.FlightState.ATTACKING);
            return true;
        }

        boolean hasTarget;
        if (craft.getResolvedDefinition().isGunFighter()) {
            // 只有 GUN 战斗机争夺制空：64 格内的玩家飞机与中立生物
            hasTarget = TargetResolution.resolveAutonomousFighterTarget(craft) != null;
        } else {
            // 其余机种只对海：扫描水面玩家本体，不把玩家飞机当目标
            hasTarget = nearestSurfacePlayer(craft) != null;
        }
        if (hasTarget) {
            craft.setState(AircraftEntity.FlightState.ATTACKING);
            return true;
        }
        return false;
    }

    private static boolean validSortieTarget(AircraftEntity craft, LivingEntity target) {
        if (!target.isAlive() || target.isRemoved() || !DungeonNodeBoundary.sameNode(craft, target)) return false;
        if (!(target instanceof Player player)) return true;
        if (player.isSpectator() || player.isCreative() || player.isUnderWater() && !craft.hasSonar()) return false;
        if (!DungeonNodeBoundary.applies(craft.level())) return true;
        if (!(player instanceof net.minecraft.server.level.ServerPlayer participant)) return false;
        var manager = DungeonInstanceManager.get(participant.serverLevel());
        var instance = manager.getInstanceForPlayer(participant);
        return instance != null && instance == manager.at(craft.blockPosition());
    }

    /**
     * 自主对海机种的目标：最近的玩家本体（水面舰船），不包含玩家所属飞机。
     *
     * <p>除反潜机外，水下玩家不再作为目标：俯冲/水平/鱼雷/火箭机都从水面上方攻击，
     * 玩家潜到水下后继续锁定只会让飞机对着水面投弹。反潜机（有声呐）仍要打水下目标。</p>
     */
    @Nullable
    private static LivingEntity nearestSurfacePlayer(AircraftEntity craft) {
        ServerLevel serverLevel = craft.level() instanceof ServerLevel level ? level : null;
        if (serverLevel == null) return null;
        AABB box = craft.getBoundingBox().inflate(ModEquipmentConfig.AIRCRAFT_AUTONOMOUS_SEEK_RANGE.get());
        boolean underwaterAllowed = craft.getResolvedDefinition().hasSonar();
        if (craft.isFollowerAircraft()) {
            return serverLevel.getEntitiesOfClass(AbstractDeepOceanEntity.class, box,
                            enemy -> enemy.isAlive()
                                    && com.piranport.dungeon.instance.DungeonNodeBoundary.sameNode(craft, enemy)
                                    && (underwaterAllowed || !enemy.isUnderWater()))
                    .stream().min(Comparator.comparingDouble(craft::distanceTo)).orElse(null);
        }
        return serverLevel.getEntitiesOfClass(Player.class, box,
                        player -> player.isAlive() && !player.isSpectator()
                                && (!craft.isDeepOceanAircraft() || validSortieTarget(craft, player))
                                && (!craft.definition().isFighterBomber() || !TargetResolution.isAirborneTarget(player))
                                && (underwaterAllowed || !player.isUnderWater()))
                .stream()
                .min(Comparator.comparingDouble(craft::distanceTo))
                .orElse(null);
    }

    @Nullable
    private static AircraftEntity findOwnerReconAircraft(AircraftEntity craft, Player owner) {
        if (!(craft.level() instanceof ServerLevel serverLevel)) return null;
        UUID reconEntityId = ReconManager.getReconEntity(owner.getUUID());
        if (reconEntityId == null) return null;
        return serverLevel.getEntity(reconEntityId) instanceof AircraftEntity aircraft
                && aircraft.getFlightState() == AircraftEntity.FlightState.RECON_ACTIVE
                ? aircraft : null;
    }

    /** 敌方飞机和原版/模组 FlyingMob 都属于战斗机空中锁定目标。 */
    private static boolean hasAliveAirLockedTarget(AircraftEntity craft, Player owner) {
        if (!(craft.level() instanceof ServerLevel serverLevel)) return false;
        for (UUID uuid : FireControlManager.getTargets(owner.getUUID())) {
            var entity = serverLevel.getEntity(uuid);
            if (FireControlTargetState.trackable(entity) && TargetResolution.isAirborneTarget(entity)) return true;
        }
        return false;
    }

    private static boolean hasAliveGroundLockedTarget(AircraftEntity craft, Player owner) {
        if (!(craft.level() instanceof ServerLevel serverLevel)) return false;
        for (UUID uuid : FireControlManager.getTargets(owner.getUUID())) {
            var entity = serverLevel.getEntity(uuid);
            if (entity instanceof LivingEntity living && FireControlTargetState.trackable(living)
                    && !TargetResolution.isAirborneTarget(living) && !living.isUnderWater()) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasAliveAswLockedTarget(AircraftEntity craft, Player owner) {
        if (!(craft.level() instanceof ServerLevel serverLevel)) return false;
        for (UUID uuid : FireControlManager.getTargets(owner.getUUID())) {
            var entity = serverLevel.getEntity(uuid);
            if (entity instanceof LivingEntity living && FireControlTargetState.trackable(living)
                    && AircraftAswRecon.isAswTarget(living)) {
                return true;
            }
        }
        return false;
    }

    // ===== 距离 / 移动约束 =====

    private static boolean tickDistanceLimit(AircraftEntity craft, @Nullable Player owner,
                                             AircraftEntity.FlightState state) {
        if (owner == null) {
            double limit = getDistanceLimit(craft, ModEquipmentConfig.AIRCRAFT_MIN_DISTANCE_FROM_OWNER.get()) * 2;
            if (craft.isDeepOceanAircraft() && craft.carrierLaunchRange() > 0) {
                // 小模拟距离下旧上限可能只有 96 格，首波尚未抵达 192 格目标就会消失。
                // 使用起飞时的天气修正值，不因母舰移动、沉没或天气切换缩短已出击机的航程。
                double maneuver = Math.max(ModEquipmentConfig.TORPEDO_BOMBER_RUN_DISTANCE.get(),
                        Math.max(ModEquipmentConfig.TORPEDO_BOMBER_MAX_LEAD.get(), ModEquipmentConfig.DIVE_BOMBER_MAX_LEAD.get()));
                limit = sortieLimit(limit, craft.carrierLaunchRange(), maneuver);
                if (state != AircraftEntity.FlightState.RETURNING && craft.position().distanceTo(craft.homePosition) > limit) {
                    craft.startReturning("distance_limit");
                    return false;
                }
                return true;
            }
            if (craft.position().distanceTo(anchor(craft, null)) > limit) {
                craft.discard();
                return false;
            }
            return true;
        }

        double maxDistance = (state == AircraftEntity.FlightState.RECON_ACTIVE
                || craft.attackMode == AircraftAttackMode.FOLLOW)
                ? getDistanceLimit(craft, ModEquipmentConfig.AIRCRAFT_MIN_RECON_DISTANCE.get())
                : getDistanceLimit(craft, ModEquipmentConfig.AIRCRAFT_MIN_DISTANCE_FROM_OWNER.get());
        if (craft.distanceTo(owner) <= maxDistance) return true;

        if (state == AircraftEntity.FlightState.RECON_ACTIVE) {
            craft.markForcedReturn();
            craft.startReturning("recon_max_distance");
            return false;
        }
        Vec3 near = owner.position().add(
                (craft.level().random.nextDouble() - 0.5) * 4, 3,
                (craft.level().random.nextDouble() - 0.5) * 4);
        craft.setPos(near.x, near.y, near.z);
        craft.stuckTicks = 0;
        craft.stuckCheckPos = craft.position();
        craft.markForcedReturn();
        craft.startReturning("distance_limit");
        return false;
    }

    static double sortieLimit(double simulationLimit, double launchRange, double maneuver) {
        return Math.max(simulationLimit, launchRange + maneuver);
    }

    private static double getDistanceLimit(AircraftEntity craft, double minimum) {
        int simulationDistance = 10;
        if (craft.level() instanceof ServerLevel serverLevel && serverLevel.getServer() != null) {
            simulationDistance = serverLevel.getServer().getPlayerList().getSimulationDistance();
        }
        return Math.max(minimum, (simulationDistance - 1) * 16.0);
    }

    private static void applyTurnRadiusConstraint(AircraftEntity craft,
                                                  AircraftEntity.FlightState state) {
        Vec3 rawVelocity = craft.getDeltaMovement();

        // 禁止悬停：除起飞阶段外保持最低水平速度
        if (state != AircraftEntity.FlightState.LAUNCHING && craft.lastHorizontalDir != null) {
            double rawHorizontalSpeed = rawVelocity.horizontalDistance();
            double minSpeed = craft.panelSpeed()
                    * ModEquipmentConfig.AIRCRAFT_MIN_SPEED_MULTIPLIER.get()
                    * craft.phaseSpeedCoefficient();
            if (rawHorizontalSpeed < minSpeed) {
                rawVelocity = new Vec3(craft.lastHorizontalDir.x * minSpeed, rawVelocity.y,
                        craft.lastHorizontalDir.z * minSpeed);
                craft.setDeltaMovement(rawVelocity);
            }
        }

        Vec3 constrained = constrainTurnRadius(craft, craft.getDeltaMovement());
        craft.setDeltaMovement(constrained);

        double horizontalDistance = constrained.horizontalDistance();
        if (horizontalDistance > 0.001) {
            craft.lastHorizontalDir = new Vec3(
                    constrained.x / horizontalDistance, 0,
                    constrained.z / horizontalDistance);
        }
    }

    private static Vec3 constrainTurnRadius(AircraftEntity craft, Vec3 desiredVelocity) {
        double desiredHorizontalSpeed = desiredVelocity.horizontalDistance();
        if (desiredHorizontalSpeed < 0.001 || craft.lastHorizontalDir == null) {
            return desiredVelocity;
        }

        double maxAngle = desiredHorizontalSpeed / ModEquipmentConfig.AIRCRAFT_TURN_RADIUS.get();
        double inverseSpeed = 1.0 / desiredHorizontalSpeed;
        double desiredX = desiredVelocity.x * inverseSpeed;
        double desiredZ = desiredVelocity.z * inverseSpeed;

        double dot = craft.lastHorizontalDir.x * desiredX + craft.lastHorizontalDir.z * desiredZ;
        dot = Math.max(-1.0, Math.min(1.0, dot));
        double angleDifference = Math.acos(dot);
        if (angleDifference <= maxAngle) return desiredVelocity;

        double cross = craft.lastHorizontalDir.x * desiredZ - craft.lastHorizontalDir.z * desiredX;
        double currentYaw = Math.atan2(-craft.lastHorizontalDir.x, craft.lastHorizontalDir.z);
        currentYaw += cross >= 0 ? maxAngle : -maxAngle;
        return new Vec3(-Math.sin(currentYaw) * desiredHorizontalSpeed,
                desiredVelocity.y,
                Math.cos(currentYaw) * desiredHorizontalSpeed);
    }

    private static Vec3 anchor(AircraftEntity craft, @Nullable Player owner) {
        if (owner != null) return owner.position();
        if (craft.definition().isFighterBomber() && craft.isFollowerAircraft()) {
            LivingEntity carrier = craft.getFollowerCarrier();
            if (carrier != null) return carrier.position();
        }
        return craft.homePosition;
    }
}
