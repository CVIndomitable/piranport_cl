package com.piranport.npc.ai.goal;

import com.piranport.combat.AirTarget;
import com.piranport.combat.CombatTargeting;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.entity.DeepOceanProjectileEntity;
import com.piranport.entity.EscortTransportEntity;
import com.piranport.npc.ai.CarrierTargeting;
import com.piranport.npc.ai.DeepOceanGunnery;
import com.piranport.npc.ai.NpcCombatTuning.SecondaryBattery;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.npc.deepocean.DeepOceanBattleshipEntity;
import com.piranport.npc.deepocean.DeepOceanBossEntity;
import com.piranport.npc.shipgirl.ShipGirlEntity;
import com.piranport.registry.ModEntityTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** 《深海/01》§六：不占用主目标或走位，近防与战列外圈共用一次装填。 */
public final class SecondaryBatteryGoal extends Goal {
    private static final String COOLDOWN = "piranport_secondary_cooldown";
    private static final int IDLE_SCAN_TICKS = 5;
    private final AbstractDeepOceanEntity ship;
    private final SecondaryBattery battery;
    private final TargetingConditions hostile = TargetingConditions.forCombat();
    private final CarrierTargeting.Contacts localContacts = new CarrierTargeting.Contacts();
    private int nextScanTick;

    private SecondaryBatteryGoal(AbstractDeepOceanEntity ship, SecondaryBattery battery) {
        this.ship = ship;
        this.battery = battery;
    }

    @Nullable
    public static SecondaryBatteryGoal forShip(AbstractDeepOceanEntity ship) {
        if (CarrierTargeting.isCarrier(ship)) return new SecondaryBatteryGoal(ship, SecondaryBattery.CARRIER);
        var type = ship.getType();
        if (ship instanceof DeepOceanBattleshipEntity) {
            return new SecondaryBatteryGoal(ship, type == ModEntityTypes.DEEP_OCEAN_BATTLESHIP.get()
                    ? SecondaryBattery.BATTLESHIP : SecondaryBattery.HIGH_BATTLESHIP);
        }
        // 这三艘与要塞共用实体类，不能按 Boss 身份或能否放飞机判定。
        if (ship instanceof DeepOceanBossEntity && (type == ModEntityTypes.DEEP_OCEAN_BISMARCK.get()
                || type == ModEntityTypes.DEEP_OCEAN_TIRPITZ.get() || type == ModEntityTypes.DEEP_OCEAN_MUSASHI.get())) {
            return new SecondaryBatteryGoal(ship, SecondaryBattery.HIGH_BATTLESHIP);
        }
        return null;
    }

    @Override public boolean canUse() { return ship.isAlive(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void tick() {
        if (!(ship.level() instanceof ServerLevel level) || !ship.isAlive()) return;
        // 用随舰保存的剩余 tick 而非世界时间；副本暂停和区块卸载不会跳过装填。
        var data = ship.getPersistentData();
        int remaining = data.getInt(COOLDOWN);
        if (remaining > 0) data.putInt(COOLDOWN, --remaining);
        boolean dungeon = DungeonNodeBoundary.applies(level);
        // 装填末段可并行目视，持续接敌时两炮仍恰好间隔 80 tick。
        if (remaining >= (dungeon ? CarrierTargeting.Contacts.DISCOVERY_TICKS : 1)
                || ship.tickCount < nextScanTick) return;
        if (dungeon) localContacts.forgetExpired(ship.tickCount);
        nextScanTick = ship.tickCount + IDLE_SCAN_TICKS;
        if (battery.damage() <= 0) return;
        double closeRange = battery.closeRange();
        LivingEntity target = selectTarget(level, closeRange);
        if (target == null || remaining > 0) return;
        if (fire(level, target, inRange(ship.distanceToSqr(target), closeRange))) {
            data.putInt(COOLDOWN, battery.cooldown());
            nextScanTick = ship.tickCount + 1;
        } else {
            // 弹道无解或实体生成被取消时不消耗装填，也不逐刻创建空弹。
            nextScanTick = ship.tickCount + IDLE_SCAN_TICKS;
        }
    }

    @Nullable
    private LivingEntity selectTarget(ServerLevel level, double closeRange) {
        hostile.range(ship.getAttributeValue(Attributes.FOLLOW_RANGE));
        // 只在近圈做局部搜索。外圈保留战列原主目标，绝不调用 setTarget 或向编队报警。
        LivingEntity main = ship.getTarget();
        LivingEntity best = main != null && inRange(ship.distanceToSqr(main), battery.range())
                && acquired(level, main) ? main : null;
        if (closeRange <= 0) return best;
        for (var candidate : level.getEntitiesOfClass(LivingEntity.class, ship.getBoundingBox().inflate(closeRange),
                e -> e != main && (e instanceof Player || e instanceof ShipGirlEntity girl && girl.getFollowerOwner() != null))) {
            // 先逐人累计目视，再按距离比较。两人交错航行不会相互重置发现进度。
            double distance = ship.distanceToSqr(candidate);
            if (!inRange(distance, closeRange) || !acquired(level, candidate)) continue;
            if (best == null || distance < ship.distanceToSqr(best)) best = candidate;
        }
        return best;
    }

    static boolean inRange(double distanceSqr, double range) {
        return range > 0 && distanceSqr <= range * range;
    }

    private boolean acquired(ServerLevel level, LivingEntity target) {
        if (target instanceof AbstractDeepOceanEntity || !target.isAlive() || target.isUnderWater()
                || !DungeonNodeBoundary.sameNode(ship, target) || AirTarget.matches(target)
                || target instanceof Player player && (player.isCreative() || player.isSpectator())
                || target instanceof EscortTransportEntity transport && transport.getEscortTarget() == null
                || !hostile.test(ship, target)) return false;
        if (!DungeonNodeBoundary.applies(level)) return true;
        // 从有目视候选起每刻观察。航母对玩家复用本舰确认，不从进入 8 格再等一秒。
        nextScanTick = ship.tickCount + 1;
        if (target instanceof Player && ship.carrierContacts() != null) return CarrierTargeting.canEngage(ship, target);
        var instance = DungeonInstanceManager.get(level).at(ship.blockPosition());
        if (instance == null || instance.getState() != DungeonInstance.State.ACTIVE) return false;
        String node = instance.nodeAt(ship.blockPosition());
        if (node == null || !instance.running(node) || instance.getClearedNodes().contains(node)) return false;
        if (target instanceof Player && !instance.getPlayerUuids().contains(target.getUUID())) return false;
        if (target instanceof ShipGirlEntity girl && !instance.getInstanceId().equals(girl.getFollowerInstance())) return false;
        return localContacts.observe(target.getUUID(), ship.tickCount);
    }

    private boolean fire(ServerLevel level, LivingEntity target, boolean close) {
        float speed = battery.speed(close);
        var shell = new DeepOceanProjectileEntity(level, ship, battery.damage(), 0,
                DeepOceanProjectileEntity.BallisticType.PARABOLIC);
        // 只补偿弹道下坠，按实际出生点和本发初速瞄当前眼位，不借主炮的预瞄或追踪。
        var shot = DeepOceanGunnery.predict(shell.position(), CombatTargeting.aimPoint(target), Vec3.ZERO, speed);
        if (shot == null) return false;
        if (target instanceof EscortTransportEntity) shell.setEscortTarget(target.getUUID());
        Vec3 aim = shot.direction();
        shell.shoot(aim.x, aim.y, aim.z, speed, battery.inaccuracy(close));
        return level.addFreshEntity(shell);
    }
}
