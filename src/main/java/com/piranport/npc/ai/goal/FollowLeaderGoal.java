package com.piranport.npc.ai.goal;

import com.piranport.npc.ai.FleetGroup;
import com.piranport.npc.ai.FleetGroupManager;
import com.piranport.npc.ai.FleetHull;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.npc.deepocean.DeepOceanSubmarineEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * 编队走位 Goal。
 * <p>
 * 领舰（队列索引 0）：负责接敌与战位巡航。
 * 后续舰船：按领舰航向与前置预测追随队形点，到位后继承领舰速度。
 * 潜艇：不参与队形排列，此 Goal 跳过（潜艇保留独立 AI）。
 * <p>
 * 策划依据：深海/01 §3（编队队形四式、领舰递补、后续舰船跟随前船航线）。
 */
public class FollowLeaderGoal extends Goal {

    private final AbstractDeepOceanEntity mob;
    private final CombatSailingController sailing;

    public FollowLeaderGoal(AbstractDeepOceanEntity mob, double surfaceSpeed) {
        this.mob = mob;
        this.sailing = new CombatSailingController(mob, surfaceSpeed);
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return false;
        if (!mob.isAlive()) return false;
        if (mob.level().isClientSide()) return false;

        FleetGroup group = mob.getFleetGroup();
        if (group == null) return false;

        // 潜艇保持独立行动，不参与队形排列
        if (mob instanceof DeepOceanSubmarineEntity) return false;

        UUID leaderUuid = group.getLeaderUuid();
        if (leaderUuid == null) return false;

        if (leaderUuid.equals(mob.getUUID())) {
            // 领舰：环绕目标
            return true;
        } else {
            // 后续舰船：跟随领舰（领舰必须存活）
            Entity leader = ((ServerLevel) mob.level()).getEntity(leaderUuid);
            return leader != null && leader.isAlive();
        }
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        sailing.reset();
    }

    @Override
    public void stop() {
        sailing.brake();
        sailing.reset();
    }

    @Override
    public void tick() {
        FleetGroup group = mob.getFleetGroup();
        if (group == null) return;

        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return;

        UUID leaderUuid = group.getLeaderUuid();
        if (leaderUuid == null) return;

        if (leaderUuid.equals(mob.getUUID())) {
            sailing.sailInCombat(target);
        } else {
            ServerLevel sl = (ServerLevel) mob.level();
            Entity leader = sl.getEntity(leaderUuid);
            if (!(leader instanceof AbstractDeepOceanEntity leaderShip) || !leaderShip.isAlive()) return;
            tickAsFollower(leaderShip, group);
        }
    }

    /** 后续舰船：按队形偏移跟随领舰 */
    private void tickAsFollower(AbstractDeepOceanEntity leader, FleetGroup group) {
        // 槽位 0 是领舰（Boss 领队不在成员表里也占此位），护卫从槽位 1 起排
        List<UUID> order = group.formationOrder();
        int slot = order.indexOf(mob.getUUID());
        if (slot <= 0) return;

        ServerLevel sl = (ServerLevel) mob.level();
        List<FleetHull> hulls = new ArrayList<>(order.size());
        for (UUID uuid : order) {
            Entity e = sl.getEntity(uuid);
            hulls.add(e != null ? FleetHull.of(e.getType()) : FleetHull.DEFAULT);
        }

        Vec3 offset = group.getFormationOffset(slot, hulls, leader.position(), leader.getYRot());
        Vec3 dest = CombatSailingController.formationDestination(leader, offset);

        // 平滑移向队形位置
        Vec3 toDest = dest.subtract(mob.position());
        if (toDest.horizontalDistance() < 0.5) {
            sailing.matchLeader(leader);
            return;
        }
        sailing.sailToward(dest);
    }
}
