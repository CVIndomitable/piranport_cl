package com.piranport.dungeon.instance;

import com.piranport.PiranPort;
import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.event.DungeonEventHandler;
import com.piranport.entity.AircraftEntity;
import com.piranport.entity.EscortTransportEntity;
import com.piranport.npc.ai.CarrierTargeting;
import com.piranport.npc.deepocean.AbstractDeepOceanEntity;
import com.piranport.npc.ai.ShipMovement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** 维持远端舰船所在区块的模拟，普通敌舰驶向中心，护航敌舰驶向拦截线。 */
@EventBusSubscriber(modid = PiranPort.MOD_ID)
public final class DungeonFleetApproach extends SavedData {
    private static final String TARGET = "piranport_dungeon_approach";
    private static final String DATA_NAME = "piranport_dungeon_approach";
    private static final TicketType<UUID> TICKET = TicketType.create("piranport_dungeon_approach", Comparator.<UUID>naturalOrder());
    private static final int TICKET_RADIUS = 2;
    private static final double SPEED = 0.14;
    private static final double ARRIVAL_RADIUS = 8.0;
    private final Map<UUID, Journey> journeys = new HashMap<>();
    private final Map<UUID, ChunkPos> tickets = new HashMap<>();
    private final Map<UUID, ChunkPos> pendingTickets = new HashMap<>();
    private final Map<UUID, Long> missingSince = new HashMap<>();

    private record Journey(UUID instance, String node, ChunkPos chunk) {}

    private static DungeonFleetApproach get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(
                DungeonFleetApproach::new, DungeonFleetApproach::load, null), DATA_NAME);
    }

    /** 必须在实体加入世界前写入，使首次生成与读档走同一个挂载路径。 */
    public static void prepare(Mob mob, BlockPos center) {
        mob.getPersistentData().putLong(TARGET, center.asLong());
    }

    /** 目标节点没有玩家时冻结，不以其他节点的玩家代替。 */
    static boolean shouldRun(DungeonInstance instance, String node, boolean playerInNode) {
        return instance != null && instance.getState() == DungeonInstance.State.ACTIVE
                && instance.hasEnteredNode(node) && !instance.getClearedNodes().contains(node) && playerInNode;
    }

    static Vec3 approachVelocity(Vec3 position, BlockPos center) {
        Vec3 delta = new Vec3(center.getX() + 0.5 - position.x, 0, center.getZ() + 0.5 - position.z);
        if (delta.horizontalDistanceSqr() <= ARRIVAL_RADIUS * ARRIVAL_RADIUS) return Vec3.ZERO;
        return delta.normalize().scale(SPEED);
    }

    public static void prepareScripted(ServerLevel level, UUID instanceId, String nodeId, Entity entity) {
        if (!(entity instanceof Mob mob)) return;
        DungeonInstance instance = DungeonInstanceManager.get(level).getInstance(instanceId);
        if (instance == null) return;
        prepare(mob, instance.getNodeSpawnPos(nodeId));
    }

    public static boolean spawnScripted(ServerLevel level, UUID instanceId, String nodeId, Entity entity) {
        prepareScripted(level, instanceId, nodeId, entity);
        if (!level.addFreshEntity(entity)) return false;
        DungeonInstance instance = DungeonInstanceManager.get(level).getInstance(instanceId);
        if (instance != null && entity instanceof Mob) track(level, instance, nodeId, entity);
        return true;
    }

    public static void track(ServerLevel level, DungeonInstance instance, String node, Entity entity) {
        DungeonFleetApproach data = get(level.getServer());
        ChunkPos pos = entity.chunkPosition();
        data.journeys.put(entity.getUUID(), new Journey(instance.getInstanceId(), node, pos));
        data.setDirty();
        data.moveTicket(level, entity.getUUID(), pos);
    }

    /** 登记与持票不同：暂停时释放票，但保留能随节点恢复的飞行记录。 */
    public static boolean isTracked(ServerLevel level, UUID id) {
        return DungeonNodeBoundary.applies(level) && get(level.getServer()).journeys.containsKey(id);
    }

    private static boolean keepsCombatTicket(Entity entity) {
        return entity instanceof AbstractDeepOceanEntity ship && CarrierTargeting.isCarrier(ship)
                || entity instanceof AircraftEntity aircraft && aircraft.isDeepOceanAircraft();
    }

    static ChunkPos flightDestination(ChunkPos current, BlockPos next, Vec3 position, Vec3 velocity) {
        ChunkPos destination = new ChunkPos(next);
        if (current.equals(destination)) {
            destination = new ChunkPos(BlockPos.containing(position.add(velocity.scale(8))));
        }
        return DungeonNodeBoundary.tile(destination.toLong()) == DungeonNodeBoundary.tile(current.toLong())
                ? destination : current;
    }

    /** 只预取即将进入的一个区块，模拟未就绪时不让飞机飞出当前票的覆盖。 */
    public static boolean canAdvance(ServerLevel level, AircraftEntity aircraft, BlockPos next, Vec3 velocity) {
        UUID id = aircraft.getUUID();
        DungeonFleetApproach data = get(level.getServer());
        if (!data.journeys.containsKey(id)) return true;
        var current = aircraft.chunkPosition();
        if (current.equals(data.tickets.get(id))) {
            var destination = flightDestination(current, next, aircraft.position(), velocity);
            if (current.equals(destination)) {
                ChunkPos abandoned = data.pendingTickets.remove(id);
                if (abandoned != null) data.removeTicket(level, id, abandoned);
            } else if (!destination.equals(data.pendingTickets.get(id))) {
                data.requestTicket(level, id, destination);
            }
        }
        return ChunkPos.asLong(next) == current.toLong() || level.isPositionEntityTicking(next);
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || !level.dimension().equals(DungeonEventHandler.DUNGEON_DIMENSION)) return;
        if (event.getEntity() instanceof AircraftEntity aircraft && aircraft.isDeepOceanAircraft()) {
            // 航母与飞机可按任意顺序从快照恢复；不能靠此时母舰是否已生成来判断归属。
            var instance = DungeonInstanceManager.get(level).at(aircraft.blockPosition());
            String node = instance == null ? null : instance.nodeAt(aircraft.blockPosition());
            if (node != null && !instance.getClearedNodes().contains(node)) track(level, instance, node, aircraft);
            return;
        }
        if (!(event.getEntity() instanceof Mob mob)) return;
        boolean prepared = mob.getPersistentData().contains(TARGET);
        if (!prepared && !mob.getTags().contains("piranport_dungeon")) return;
        var instance = DungeonInstanceManager.get(level).at(mob.blockPosition());
        String node = instance == null ? null : instance.nodeAt(mob.blockPosition());
        // 在加入世界时识别，旧快照里尚未设置行进目标的拦截舰也能接上。
        boolean escort = false;
        if (node != null && !instance.legacyLayout() && mob.getTags().contains("dungeon_node_" + node)
                && mob.getTags().contains("dungeon_instance_" + instance.getInstanceId())) {
            var stage = DungeonRegistry.INSTANCE.stageFor(instance);
            var data = stage == null ? null : stage.nodes().get(node);
            escort = data != null && data.escort() != null;
        }
        if (node != null && !prepared && keepsCombatTicket(mob) && !instance.getClearedNodes().contains(node)
                && mob.getTags().contains("dungeon_instance_" + instance.getInstanceId())
                && mob.getTags().contains("dungeon_node_" + node)) {
            track(level, instance, node, mob);
        }
        if (escort && mob instanceof EscortTransportEntity) {
            // 运输船只需要区块票，航行仍由 EscortSailGoal 控制。
            track(level, instance, node, mob);
            return;
        }
        if (escort && mob instanceof AbstractDeepOceanEntity && !prepared) {
            prepare(mob, intercept(instance.getNodeSpawnPos(node), instance.getNodeWave(node)));
        } else if (!prepared) return;
        mob.goalSelector.addGoal(0, new ApproachGoal(mob, escort));
        if (node != null && (instance.pooled() || escort)) track(level, instance, node, mob);
    }

    static BlockPos intercept(BlockPos center, int wave) {
        // 下一次停船线或终点。失去仇恨后继续向航线靠拢。
        return center.offset(switch (wave) {
            case 1 -> 8;
            case 2 -> 104;
            default -> 184;
        }, 0, 0);
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        Entity entity = event.getEntity();
        if ((entity instanceof Mob || entity instanceof AircraftEntity craft && craft.isDeepOceanAircraft())
                && event.getLevel() instanceof ServerLevel level && DungeonNodeBoundary.applies(level)
                && entity.getRemovalReason() != null && entity.getRemovalReason().shouldDestroy()) {
            get(level.getServer()).remove(level, entity.getUUID());
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity().level() instanceof ServerLevel level)
                || !level.dimension().equals(DungeonEventHandler.DUNGEON_DIMENSION)) return;
        get(level.getServer()).remove(level, event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        ServerLevel level = DungeonEventHandler.getDungeonLevel(event.getServer());
        if (level != null) get(event.getServer()).tick(level);
    }

    private void tick(ServerLevel level) {
        DungeonInstanceManager manager = DungeonInstanceManager.get(level);
        Iterator<Map.Entry<UUID, Journey>> it = journeys.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Journey> entry = it.next();
            UUID id = entry.getKey();
            Journey journey = entry.getValue();
            DungeonInstance instance = manager.getInstance(journey.instance());
            if (instance == null || instance.getClearedNodes().contains(journey.node())
                    || !instance.hasEnteredNode(journey.node())) {
                releaseTicket(level, id);
                it.remove();
                setDirty();
                continue;
            }
            if (!instance.readyForPlay(journey.node())) {
                releaseTicket(level, id);
                continue;
            }
            BlockPos center = instance.getNodeSpawnPos(journey.node());
            long tile = DungeonNodeBoundary.tile(center);
            // 换场后由新实体加入事件重登，旧位置不能为下一位租户维持加载。
            if (DungeonNodeBoundary.tile(journey.chunk().toLong()) != tile) {
                releaseTicket(level, id);
                it.remove();
                setDirty();
                continue;
            }
            boolean occupied = instance.pooled() ? instance.running(journey.node())
                    : manager.getPresentPlayers(instance, level.getServer()).stream()
                    .anyMatch(player -> player.isAlive() && !player.isSpectator()
                            && DungeonNodeBoundary.tile(player.blockPosition()) == tile);
            if (!shouldRun(instance, journey.node(), occupied)) {
                releaseTicket(level, id);
                continue;
            }
            if (!tickets.containsKey(id)) {
                if (!pendingTickets.containsKey(id)) requestTicket(level, id, journey.chunk());
                promoteTicket(level, id);
            }
            Entity entity = level.getEntity(id);
            if (entity == null) {
                // 只有区块和实体都已加载的空记录才可回收，不能把慢磁盘误判为击落。
                if (!level.areEntitiesLoaded(journey.chunk().toLong())
                        || !level.isPositionEntityTicking(journey.chunk().getWorldPosition())) {
                    missingSince.remove(id);
                    continue;
                }
                long now = level.getGameTime();
                if (now - missingSince.computeIfAbsent(id, ignored -> now) < 100) continue;
            } else {
                missingSince.remove(id);
            }
            if (entity == null || !entity.isAlive() || DungeonNodeBoundary.tile(entity.blockPosition()) != tile
                    || (!(entity instanceof EscortTransportEntity) && !keepsCombatTicket(entity)
                    && !entity.getPersistentData().contains(TARGET))) {
                releaseTicket(level, id);
                it.remove();
                setDirty();
                continue;
            }
            ChunkPos current = entity.chunkPosition();
            if (!current.equals(journey.chunk())) {
                entry.setValue(new Journey(journey.instance(), journey.node(), current));
                setDirty();
            }
            // 航空预取票只在实际进入该区块后才接替原票，避免飞机在边界两侧都停摆。
            if (!current.equals(tickets.get(id))) {
                if (!current.equals(pendingTickets.get(id))) requestTicket(level, id, current);
                promoteTicket(level, id);
            }
        }
    }

    private void moveTicket(ServerLevel level, UUID id, ChunkPos next) {
        if (!next.equals(tickets.get(id))) requestTicket(level, id, next);
    }

    private void requestTicket(ServerLevel level, UUID id, ChunkPos next) {
        ChunkPos previousPending = pendingTickets.put(id, next);
        if (previousPending != null) removeTicket(level, id, previousPending);
        level.getChunkSource().addRegionTicket(TICKET, next, TICKET_RADIUS, id, true);
    }

    private void promoteTicket(ServerLevel level, UUID id) {
        ChunkPos pending = pendingTickets.get(id);
        if (pending == null || !level.areEntitiesLoaded(pending.toLong())
                || !level.isPositionEntityTicking(pending.getWorldPosition())) return;
        pendingTickets.remove(id);
        ChunkPos old = tickets.put(id, pending);
        if (old != null) removeTicket(level, id, old);
    }

    private void releaseTicket(ServerLevel level, UUID id) {
        missingSince.remove(id);
        ChunkPos old = tickets.remove(id);
        if (old != null) removeTicket(level, id, old);
        ChunkPos pending = pendingTickets.remove(id);
        if (pending != null) removeTicket(level, id, pending);
    }

    private void removeTicket(ServerLevel level, UUID id, ChunkPos chunk) {
        level.getChunkSource().removeRegionTicket(TICKET, chunk, TICKET_RADIUS, id, true);
    }

    private void remove(ServerLevel level, UUID id) {
        if (journeys.remove(id) != null) setDirty();
        releaseTicket(level, id);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        journeys.forEach((id, journey) -> {
            CompoundTag item = new CompoundTag();
            item.putUUID("Entity", id);
            item.putUUID("Instance", journey.instance());
            item.putString("Node", journey.node());
            item.putLong("Chunk", journey.chunk().toLong());
            list.add(item);
        });
        tag.put("Journeys", list);
        return tag;
    }

    static DungeonFleetApproach load(CompoundTag tag, HolderLookup.Provider registries) {
        DungeonFleetApproach data = new DungeonFleetApproach();
        ListTag list = tag.getList("Journeys", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag item = list.getCompound(i);
            data.journeys.put(item.getUUID("Entity"), new Journey(item.getUUID("Instance"),
                    item.getString("Node"), new ChunkPos(item.getLong("Chunk"))));
        }
        return data;
    }

    private static final class ApproachGoal extends Goal {
        private final Mob mob;

        private final boolean escort;

        private ApproachGoal(Mob mob, boolean escort) {
            this.escort = escort;
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return mob.isAlive() && mob.getTarget() == null && mob.getPersistentData().contains(TARGET);
        }

        @Override
        public boolean canContinueToUse() { return canUse(); }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void start() {
            mob.getNavigation().stop();
        }

        @Override
        public void stop() {
            if (!escort && mob.getTarget() != null) mob.getPersistentData().remove(TARGET);
        }

        @Override
        public void tick() {
            BlockPos center = BlockPos.of(mob.getPersistentData().getLong(TARGET));
            Vec3 velocity = approachVelocity(mob.position(), center);
            ShipMovement.setHorizontalVelocity(mob, velocity);
            if (!escort && velocity.equals(Vec3.ZERO)) mob.getPersistentData().remove(TARGET);
        }
    }
}
