package com.piranport.npc.ai.goal;

import com.piranport.aviation.CarrierLaunchSchedule;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.dungeon.instance.DungeonFleetApproach;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.network.AircraftLaunchPosePayload;
import com.piranport.npc.ai.CarrierTargeting;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.npc.deepocean.DeepOceanLightCarrierEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.EnumSet;

/** 专职航母的放飞与走位并行；航战旗舰保留旧的辅助放飞节奏。 */
public class AircraftLaunchGoal extends Goal {
    private final AbstractDeepOceanEntity mob;
    private final boolean carrier;
    private int legacyCooldown;

    public AircraftLaunchGoal(AbstractDeepOceanEntity mob) {
        this.mob = mob;
        carrier = CarrierTargeting.isCarrier(mob);
        if (!carrier) legacyCooldown = ModEquipmentConfig.NPC_CARRIER_INITIAL_DELAY_TICKS.get();
        setFlags(EnumSet.noneOf(Flag.class));
    }

    @Override
    public boolean canUse() {
        if (!mob.isAlive() || !mob.canLaunchAircraft()) return false;
        // 航母常驻，不以目标切换来重启 Goal，否则半频的选择器会漏掉刚获得目标的那一刻。
        if (carrier) return true;
        LivingEntity target = mob.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return carrier;
    }

    @Override
    public void tick() {
        if (!(mob.level() instanceof ServerLevel level) || !mob.isAlive()) return;
        if (!carrier) {
            if (legacyCooldown > 0) {
                legacyCooldown--;
                return;
            }
            if (canUse()) {
                sendLaunchPose(level);
                mob.spawnAircraft();
                legacyCooldown = mob.getAircraftLaunchInterval();
            }
            return;
        }

        if (!CarrierTargeting.canEngage(mob, mob.getTarget())) return;
        var schedule = new CarrierLaunchSchedule(mob.getPersistentData());
        if (!schedule.ready(true, ModEquipmentConfig.NPC_DEDICATED_CARRIER_INITIAL_DELAY_TICKS.get())) return;
        boolean tutorial = isTutorial(level);
        int attempts = schedule.openWindow(tutorial, mob.getAircraftLaunchInterval(), mob.getMaxAircraft(),
                id -> level.getEntity(id) != null || DungeonFleetApproach.isTracked(level, id));
        int launched = 0;
        while (launched < attempts && mob.trySpawnAircraft()) launched++;
        if (launched > 0) sendLaunchPose(level);
        else if (attempts > 0) schedule.launchFailed(tutorial);
    }

    private boolean isTutorial(ServerLevel level) {
        if (!(mob instanceof DeepOceanLightCarrierEntity) || !DungeonNodeBoundary.applies(level)) return false;
        var instance = DungeonInstanceManager.get(level).at(mob.blockPosition());
        if (instance == null || instance.legacyLayout() || !"2-1".equals(instance.getStageId())) return false;
        String node = instance.nodeAt(mob.blockPosition());
        return node != null && mob.getTags().contains("dungeon_instance_" + instance.getInstanceId())
                && mob.getTags().contains("dungeon_node_" + node);
    }

    private void sendLaunchPose(ServerLevel serverLevel) {
        double radius = serverLevel.getServer().getPlayerList().getSimulationDistance() * 16.0;
        PacketDistributor.sendToPlayersNear(
                serverLevel,
                null,
                mob.getX(), mob.getY(), mob.getZ(),
                Math.max(48.0, radius),
                new AircraftLaunchPosePayload(mob.getId(), 0, 22));
    }
}
