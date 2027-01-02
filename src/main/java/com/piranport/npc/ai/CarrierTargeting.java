package com.piranport.npc.ai;

import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.npc.deepocean.DeepOceanArmoredCarrierEntity;
import com.piranport.npc.deepocean.DeepOceanCarrierEntity;
import com.piranport.npc.deepocean.DeepOceanLightCarrierEntity;
import com.piranport.npc.deepocean.DeepOceanShinanoEntity;
import com.piranport.npc.deepocean.DeepOceanTaihouEntity;
import com.piranport.npc.deepocean.DeepOceanZuikakuEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 只有专职航母用远距目视。航空战列旗舰的主炮、其他炮舰和玩家火控不走这里。 */
public final class CarrierTargeting {
    private CarrierTargeting() {}

    private static final TicketType<UUID> SIGHT = TicketType.create("piranport_carrier_sight", UUID::compareTo, 40);

    public static boolean isCarrier(AbstractDeepOceanEntity ship) {
        return ship instanceof DeepOceanLightCarrierEntity || ship instanceof DeepOceanCarrierEntity
                || ship instanceof DeepOceanArmoredCarrierEntity || ship instanceof DeepOceanTaihouEntity
                || ship instanceof DeepOceanShinanoEntity || ship instanceof DeepOceanZuikakuEntity;
    }

    /** 按舰、按对象记录目击。副炮可独立记录近敌，不向母舰的远距索敌写入目标。 */
    public static final class Contacts {
        public static final int DISCOVERY_TICKS = 20;
        private static final int SEARCH_TICKS = 120;
        private final Map<UUID, Contact> sightings = new HashMap<>();

        private record Contact(int lastSeen, int duration) {}

        public void forgetExpired(int tick) {
            sightings.values().removeIf(s -> tick - s.lastSeen() > SEARCH_TICKS);
        }

        /** 已由调用者确认当前可见；同一刻多次查询不加速发现。 */
        public boolean observe(UUID id, int tick) {
            seen(id, tick);
            return confirmed(id, tick);
        }

        public void update(AbstractDeepOceanEntity ship, ServerLevel level) {
            int tick = ship.tickCount;
            forgetExpired(tick);
            for (ServerPlayer player : level.players()) {
                if (visible(ship, player)) seen(player.getUUID(), tick);
            }
        }

        void seen(UUID id, int tick) {
            Contact old = sightings.get(id);
            if (old != null && old.lastSeen() == tick) return;
            int duration = 1;
            if (old != null && old.duration() >= DISCOVERY_TICKS && tick - old.lastSeen() <= SEARCH_TICKS) {
                duration = DISCOVERY_TICKS;
            } else if (old != null && tick == old.lastSeen() + 1) {
                duration = old.duration() + 1;
            }
            sightings.put(id, new Contact(tick, duration));
        }

        boolean confirmed(UUID id, int tick) {
            Contact sighting = sightings.get(id);
            return sighting != null && sighting.lastSeen() == tick && sighting.duration() >= DISCOVERY_TICKS;
        }
    }

    /** 受击或编队直接写入的目标也不能隔岛放飞；旧护航任务的运输船仍走单独目标选择。 */
    public static boolean canEngage(AbstractDeepOceanEntity ship, LivingEntity target) {
        if (target instanceof Player player && ship.carrierContacts() != null) {
            return player.isAlive() && DungeonNodeBoundary.sameNode(ship, player)
                    && ship.carrierContacts().confirmed(player.getUUID(), ship.tickCount);
        }
        return visible(ship, target);
    }

    private static boolean visible(AbstractDeepOceanEntity ship, LivingEntity target) {
        if (!(ship.level() instanceof ServerLevel level) || !ship.isAlive() || target == null || !target.isAlive()
                || !DungeonNodeBoundary.sameNode(ship, target)) return false;
        double range = ship.getAttributeValue(Attributes.FOLLOW_RANGE);
        if (!inRange(ship.distanceToSqr(target), range)) return false;
        if (target instanceof Player player && (player.isCreative() || player.isSpectator() || player.isUnderWater()
                || !TargetingConditions.forCombat().range(range).ignoreLineOfSight().test(ship, player))) return false;

        boolean dungeon = DungeonNodeBoundary.applies(level);
        if (dungeon) {
            var manager = DungeonInstanceManager.get(level);
            var instance = manager.at(ship.blockPosition());
            if (instance == null || instance.getState() != DungeonInstance.State.ACTIVE) return false;
            String node = instance.nodeAt(ship.blockPosition());
            if (node == null || !instance.running(node) || instance.getClearedNodes().contains(node)
                    || target instanceof ServerPlayer player && manager.getInstanceForPlayer(player) != instance) return false;
        }

        // 原版 hasLineOfSight 在 128 格直接返回 false。只替换这一步，仍用眼到眼的实体碰撞射线。
        Vec3 from = ship.getEyePosition(), to = target.getEyePosition();
        if (!sightChunksReady(level, ship, from, to, dungeon)) return false;
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ship))
                .getType() == HitResult.Type.MISS;
    }

    static boolean inRange(double distanceSqr, double range) {
        return range > 0 && distanceSqr <= range * range;
    }

    // 两端都在模拟范围内也可能隔着未加载的海面。按区块网格遍历同一条线，不同步读盘，
    // 不把未知地形当空气；仅副本在本节点内申请短期地形票，不给整条视线加实体模拟。
    private static boolean sightChunksReady(ServerLevel level, AbstractDeepOceanEntity ship, Vec3 from, Vec3 to,
                                             boolean dungeon) {
        var chunks = level.getChunkSource();
        long tile = DungeonNodeBoundary.tile(ship.blockPosition());
        boolean[] ready = {true};
        return BlockGetter.traverseBlocks(from.scale(1.0 / 16), to.scale(1.0 / 16), ship, (observer, pos) -> {
            int x = pos.getX(), z = pos.getZ();
            if (dungeon && DungeonNodeBoundary.tile(x, z) != tile) return false;
            boolean loaded = chunks.getChunkNow(x, z) != null;
            if (dungeon && (!loaded || observer.tickCount % 20 == 0)) {
                chunks.addRegionTicket(SIGHT, new ChunkPos(x, z), 0, observer.getUUID());
            }
            if (!loaded) ready[0] = false;
            return null;
        }, observer -> ready[0]);
    }
}
