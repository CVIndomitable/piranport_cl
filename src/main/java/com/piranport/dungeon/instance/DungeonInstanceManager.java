package com.piranport.dungeon.instance;

import com.piranport.PiranPort;
import com.piranport.dungeon.DungeonConstants;
import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.event.DungeonEventHandler;
import com.piranport.dungeon.key.DungeonKeyItem;
import com.piranport.dungeon.key.DungeonProgress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;

/**
 * Manages all active dungeon instances. Persisted as world SavedData.
 *
 * <p>整合版 §3.1 联机大厅与队长机制已作废（副本/10）：
 * <ul>
 *   <li>删除基于旗舰的反向索引，改为遍历 playerUuids 集合判断玩家是否在副本中</li>
 *   <li>完成实例保留存档和钥匙关联，已封存的固定布局可再次租用。</li>
 * </ul>
 * </p>
 */
public class DungeonInstanceManager extends SavedData {
    private static final String DATA_NAME = "piranport_instances";

    private final Map<UUID, DungeonInstance> instances = new HashMap<>();
    // 保留 65 版已经分配但尚未插入钥匙的区域，认领后即从迁移表移除。
    private final Map<String, DungeonInstance> legacyReservations = new HashMap<>();
    // 区域索引只记录当前租户。旧版保留区不参与分配。
    private final Map<Integer, String> slots = new java.util.TreeMap<>();
    private long generation;
    private final Map<Long, DungeonInstance> regions = new HashMap<>();
    private final Set<DungeonInstance> active = new HashSet<>();
    private List<DungeonInstance> activeSnapshot;

    private static long region(int x, int z) {
        return net.minecraft.world.level.ChunkPos.asLong(Math.floorDiv(x, DungeonConstants.REGION_SIZE),
                Math.floorDiv(z, DungeonConstants.REGION_SIZE));
    }

    private void index(DungeonInstance instance) {
        instances.put(instance.getInstanceId(), instance);
        if (instance.pooled() && instance.getInstanceIndex() >= 0) {
            String old = slots.putIfAbsent(instance.getInstanceIndex(), instance.getStageId());
            if (old != null && !old.equals(instance.getStageId())) throw new IllegalStateException("场地布局冲突");
            generation = Math.max(generation, instance.epoch());
        }
        if (instance.getInstanceIndex() >= 0) nextIndex = Math.max(nextIndex, instance.getInstanceIndex() + 1);
        if (instance.leased() && regions.putIfAbsent(region(instance.getRegionOriginX(), instance.getRegionOriginZ()), instance) != null)
            throw new IllegalStateException("同一场地出现两个活跃实例");
        if (instance.leased() && instance.getState() == DungeonInstance.State.ACTIVE) active.add(instance);
        activeSnapshot = null;
    }

    public List<DungeonInstance> activeInstances() {
        if (activeSnapshot == null) activeSnapshot = List.copyOf(active);
        return activeSnapshot;
    }

    private void transition(DungeonInstance instance, DungeonInstance.State state) {
        instance.setState(state);
        if (state == DungeonInstance.State.ACTIVE) active.add(instance);
        else active.remove(instance);
        activeSnapshot = null;
        setDirty();
    }

    private int nextIndex = 0;

    public DungeonInstanceManager() {}

    // ===== Instance Lifecycle =====

    /**
     * Creates a new dungeon instance for the given stage.
     */
    public DungeonInstance createInstance(String stageId,
                                          BlockPos lecternPos, String lecternDimension) {
        StageData stage = DungeonRegistry.INSTANCE.getStage(stageId);
        if (stage == null) {
            PiranPort.LOGGER.warn("Cannot create instance: unknown stage {}", stageId);
            return null;
        }

        DungeonInstance instance = claimForKey(stageId, lecternPos, lecternDimension);
        if (!acquire(instance)) return null;
        transition(instance, DungeonInstance.State.ACTIVE);
        return instance;
    }

    /**
     * 副本/17 §3.1：钥匙插入书台瞬间创建实例。参与者在实际传送进本后登记。
     */
    public DungeonInstance createInstanceForLectern(String stageId, BlockPos lecternPos, String lecternDimension) {
        StageData stage = DungeonRegistry.INSTANCE.getStage(stageId);
        if (stage == null) {
            PiranPort.LOGGER.warn("Cannot create instance: unknown stage {}", stageId);
            return null;
        }
        return claimForKey(stageId, lecternPos, lecternDimension);
    }

    private DungeonInstance allocateRegion(String stageId) {
        boolean managed = stageId.matches("[1-7]-[1-5]|(?:delusion|hell)_[1-4]|ulan|goldencatcat");
        DungeonInstance instance = new DungeonInstance(UUID.randomUUID(), stageId, managed ? -1 : nextIndex++);
        if (managed) instance.reserveLayout();
        instance.setState(DungeonInstance.State.SUSPENDED);
        setDirty();
        if (!managed) TerrainGenerationProgress.onInstanceCreated(instance.getInstanceId(), stageId, instance.getInstanceIndex());
        return instance;
    }

    public DungeonInstance at(BlockPos pos) { return regions.get(region(pos.getX(), pos.getZ())); }

    // 已存档的位置、航线和回访门属于同一固定布局。旧钥匙等待原位，不能套用另一份绝对坐标。
    public boolean acquire(DungeonInstance instance) {
        if (instance.getState() == DungeonInstance.State.CLEANUP || instances.get(instance.getInstanceId()) != instance) return false;
        if (instance.leased()) return true;
        int slot = instance.getInstanceIndex();
        if (slot < 0) {
            for (var entry : slots.entrySet()) {
                if (entry.getValue().equals(instance.getStageId()) && free(entry.getKey())) {
                    slot = entry.getKey();
                    break;
                }
            }
            if (slot < 0) slot = nextIndex++;
        } else if (!free(slot)) return false;
        instance.lease(slot, ++generation);
        TerrainGenerationProgress.onInstanceCreated(instance.getInstanceId(), instance.getStageId(), slot);
        index(instance);
        setDirty();
        return true;
    }

    private boolean free(int index) {
        long key = net.minecraft.world.level.ChunkPos.asLong(Math.floorMod(index, DungeonConstants.GRID_SIZE),
                Math.floorDiv(index, DungeonConstants.GRID_SIZE));
        return !regions.containsKey(key);
    }

    void release(DungeonInstance instance) {
        if (!instance.pooled() || !instance.leased() || instance.pinned || instance.getState() == DungeonInstance.State.ACTIVE) return;
        if (!regions.remove(region(instance.getRegionOriginX(), instance.getRegionOriginZ()), instance)) return;
        instance.release();
        setDirty();
    }

    java.util.List<DungeonInstance> tenants() {
        return regions.values().stream().filter(DungeonInstance::pooled).toList();
    }

    private DungeonInstance claimForKey(String stageId, BlockPos lecternPos, String lecternDimension) {
        DungeonInstance instance = legacyReservations.remove(stageId);
        if (instance == null) instance = allocateRegion(stageId);
        instance.setLecternPos(lecternPos);
        instance.setLecternDimension(lecternDimension);
        instance.visit(System.currentTimeMillis());
        index(instance);
        setDirty();
        return instance;
    }

    /**
     * Loads an existing instance by UUID (for key reconnection).
     */
    public DungeonInstance getInstance(UUID instanceId) {
        return instances.get(instanceId);
    }

    /** Number of participating players currently inside the instance region. */
    public int countPresentPlayers(DungeonInstance instance, MinecraftServer server) {
        if (instance == null || server == null) return 0;
        int count = 0;
        for (UUID uuid : instance.getPlayerUuids()) {
            if (isPlayerPresent(server, instance, uuid)) count++;
        }
        return count;
    }

    /** 当前位于该实例区域内的在线参与者（全实例通报 / Boss 铭牌 / 首通判定用）。 */
    public java.util.List<ServerPlayer> getPresentPlayers(DungeonInstance instance, MinecraftServer server) {
        if (instance == null || server == null) return java.util.List.of();
        return presentMembers(instance, server.getPlayerList()::getPlayer,
                player -> isInsideInstance(instance, player.level().dimension(), player.blockPosition()));
    }

    static <T> java.util.List<T> presentMembers(DungeonInstance instance,
            java.util.function.Function<UUID, T> online, java.util.function.Predicate<T> inside) {
        java.util.List<T> list = new java.util.ArrayList<>();
        for (UUID uuid : instance.getPlayerUuids()) {
            T player = online.apply(uuid);
            if (player != null && inside.test(player)) list.add(player);
        }
        return list;
    }

    /**
     * 返回当前管理器中所有实例（拷贝）。
     * 整合版 §3.2：用于 onCheckpointReached 按玩家反查所在 instance。
     */
    public java.util.Collection<DungeonInstance> getAllInstances() {
        return java.util.Collections.unmodifiableCollection(instances.values());
    }

    /**
     * Suspends an instance (all players left).
     */
    public void suspendInstance(UUID instanceId) {
        DungeonInstance inst = instances.get(instanceId);
        if (inst != null && inst.getState() == DungeonInstance.State.ACTIVE) {
            transition(inst, DungeonInstance.State.SUSPENDED);
        }
    }

    /**
     * Resumes a suspended instance.
     */
    public void resumeInstance(UUID instanceId) {
        DungeonInstance inst = instances.get(instanceId);
        if (inst != null && inst.getState() == DungeonInstance.State.SUSPENDED) {
            transition(inst, DungeonInstance.State.ACTIVE);
        }
    }

    /**
     * Marks an instance as completed.
     */
    public boolean completeInstance(UUID instanceId) {
        DungeonInstance inst = instances.get(instanceId);
        if (inst != null && inst.getState() != DungeonInstance.State.COMPLETED
                && inst.getState() != DungeonInstance.State.CLEANUP) {
            transition(inst, DungeonInstance.State.COMPLETED);
            com.piranport.dungeon.BossAntiStuckScheduler.unregister(inst);
            inst.setEndTimeMillis(System.currentTimeMillis());
            return true;
        }
        return false;
    }

    public void touch(DungeonInstance instance) {
        instance.visit(System.currentTimeMillis());
        setDirty();
    }

    /** 清理实例；已生成过的区域不能分配给新的实例。 */
    void cleanupInstance(UUID instanceId) {
        DungeonInstance inst = instances.remove(instanceId);
        if (inst != null) {
            com.piranport.dungeon.BossAntiStuckScheduler.unregister(inst);
            regions.remove(region(inst.getRegionOriginX(), inst.getRegionOriginZ()), inst);
            transition(inst, DungeonInstance.State.CLEANUP);
            PiranPort.LOGGER.info("Cleaned up dungeon instance {}", instanceId);
        }
    }

    /**
     * 整合版 §3.4：副本永远不会重置进度，也不会自动删除；复制钥匙创建独立的新实例。
     * 暂停只释放已完成封存和回读的租用区域，不删除进度。
     */
    public void sweepLeaks() {
    }

    /** 战斗只登记已进入，通关由传送门结算登记。 */
    public boolean beginBattleNode(UUID instanceId, String nodeId, ItemStack keyStack) {
        DungeonInstance instance = instances.get(instanceId);
        if (instance == null || !instanceId.equals(DungeonKeyItem.getInstanceId(keyStack))) return false;
        StageData stage = DungeonRegistry.INSTANCE.stageFor(instance);
        if (stage == null || !stage.nodes().containsKey(nodeId) || !instance.beginNode(nodeId)) return false;
        if (instance.getStartTimeMillis() == 0) instance.setStartTimeMillis(System.currentTimeMillis());
        syncKey(instance, keyStack);
        setDirty();
        return true;
    }

    /** 资源与费用节点当场结算；重复调用不会再次扣费或发奖。 */
    public boolean advanceNode(UUID instanceId, String nodeId, ItemStack keyStack) {
        if (!beginBattleNode(instanceId, nodeId, keyStack)) return false;
        return markNodeCleared(instanceId, nodeId, keyStack);
    }

    public boolean markNodeCleared(UUID instanceId, String nodeId, ItemStack keyStack) {
        DungeonInstance instance = instances.get(instanceId);
        if (instance == null || !instance.clearNode(nodeId)) return false;
        syncKey(instance, keyStack);
        setDirty();
        return true;
    }

    /** 实例存档是运行状态源；钥匙只同步该实例的元进度，取出再插入也能恢复。 */
    public void syncKey(DungeonInstance instance, ItemStack keyStack) {
        if (keyStack.isEmpty() || !instance.getInstanceId().equals(DungeonKeyItem.getInstanceId(keyStack))) return;
        DungeonKeyItem.setProgress(keyStack, new DungeonProgress(
                instance.getCurrentNode() == null ? "" : instance.getCurrentNode(),
                java.util.Set.copyOf(instance.getClearedNodes()),
                java.util.Set.copyOf(instance.getEnteredNodes()),
                instance.getElapsedMillis(),
                instance.getStartTimeMillis() > 0, instance.getBranchChoices()));
    }

    // ===== SavedData =====

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("NextIndex", nextIndex);
        ListTag list = new ListTag();
        for (DungeonInstance inst : instances.values()) {
            list.add(inst.save());
        }
        tag.put("Instances", list);
        ListTag reservations = new ListTag();
        for (DungeonInstance inst : legacyReservations.values()) {
            reservations.add(inst.save());
        }
        if (!reservations.isEmpty()) tag.put("ReservedRegions", reservations);
        return tag;
    }

    public static DungeonInstanceManager load(CompoundTag tag, HolderLookup.Provider registries) {
        DungeonInstanceManager mgr = new DungeonInstanceManager();
        mgr.nextIndex = tag.getInt("NextIndex");
        ListTag list = tag.getList("Instances", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            DungeonInstance inst = DungeonInstance.load(list.getCompound(i));
            if (list.getCompound(i).getLong("LastVisit") <= 0) mgr.setDirty();
            mgr.index(inst);
        }
        ListTag reservations = tag.getList("ReservedRegions", Tag.TAG_COMPOUND);
        for (int i = 0; i < reservations.size(); i++) {
            DungeonInstance inst = DungeonInstance.load(reservations.getCompound(i));
            if (!mgr.instances.containsKey(inst.getInstanceId())) mgr.legacyReservations.put(inst.getStageId(), inst);
        }
        return mgr;
    }

    public static DungeonInstanceManager get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(DungeonInstanceManager::new,
                        DungeonInstanceManager::load, null),
                DATA_NAME);
    }

    /**
     * 统一校准暂停/恢复：只有实例区域内仍有在线参与者才运行。
     * 脚本调度前也会调用，覆盖外部传送、同维度跨实例移动及服务器重启后的恢复。
     */
    public void refreshPlayerPresence(MinecraftServer server) {
        refreshOnline(server, null);
    }

    /** 登出事件触发时玩家可能仍在 PlayerList，必须明确排除正在离开的玩家。 */
    public void handlePlayerDisconnect(ServerPlayer player) {
        DungeonInstance instance = getInstanceForPlayer(player);
        if (instance != null) {
            touch(instance);
        }
        refreshOnline(player.server, player.getUUID());
    }

    /** 按实际位置找当前实例，历史参与记录不能把玩家归入另一个区域的副本。 */
    public DungeonInstance getInstanceForPlayer(ServerPlayer player) {
        return memberAt(player.getUUID(), player.level().dimension(), player.blockPosition());
    }

    DungeonInstance memberAt(UUID id, ResourceKey<Level> dimension, BlockPos pos) {
        if (!DungeonEventHandler.DUNGEON_DIMENSION.equals(dimension)) return null;
        DungeonInstance instance = regions.get(region(pos.getX(), pos.getZ()));
        return instance != null && instance.getState() != DungeonInstance.State.CLEANUP
                && instance.getPlayerUuids().contains(id) ? instance : null;
    }

    private void refreshOnline(MinecraftServer server, UUID departing) {
        Set<DungeonInstance> present = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSpectator() || player.getUUID().equals(departing)) continue;
            DungeonInstance instance = getInstanceForPlayer(player);
            if (instance != null) present.add(instance);
        }
        reconcile(present);
        var level = DungeonEventHandler.getDungeonLevel(server);
        if (level != null) for (var instance : present) if (instance.pooled()) instance.updateOccupation(level);
    }

    void reconcile(Set<DungeonInstance> present) {
        for (DungeonInstance instance : activeInstances()) {
            if (!present.contains(instance)) suspendInstance(instance.getInstanceId());
        }
        for (DungeonInstance instance : present) resumeInstance(instance.getInstanceId());
    }

    private static boolean isPlayerPresent(MinecraftServer server, DungeonInstance instance, UUID uuid) {
        ServerPlayer player = server.getPlayerList().getPlayer(uuid);
        return player != null && !player.isSpectator()
                && isInsideInstance(instance, player.level().dimension(), player.blockPosition());
    }

    /** 落入目标实例后登记成员，排队和取消入场不登记。 */
    public void recordEntry(DungeonInstance instance, UUID player, ResourceKey<Level> dimension, BlockPos pos) {
        if (isInsideInstance(instance, dimension, pos)) {
            instance.visit(System.currentTimeMillis());
            instance.addPlayer(player);
            setDirty();
        }
    }

    /** 使用分配区域而非可玩区，边缘缓冲带中的玩家仍属于原实例。 */
    static boolean isInsideInstance(DungeonInstance instance, ResourceKey<Level> dimension, BlockPos pos) {
        return instance.leased() && DungeonEventHandler.DUNGEON_DIMENSION.equals(dimension)
                && Math.floorDiv(pos.getX(), DungeonConstants.REGION_SIZE)
                == Math.floorDiv(instance.getRegionOriginX(), DungeonConstants.REGION_SIZE)
                && Math.floorDiv(pos.getZ(), DungeonConstants.REGION_SIZE)
                == Math.floorDiv(instance.getRegionOriginZ(), DungeonConstants.REGION_SIZE);
    }

    /** 以在线位置查询为依赖边界，便于验证多人退出而无需构造完整 MinecraftServer。 */
    void refreshPlayerPresence(UUID departingPlayer, BiPredicate<DungeonInstance, UUID> isPresent) {
        Set<DungeonInstance> present = new HashSet<>();
        for (DungeonInstance instance : instances.values()) {
            if (instance.getState() != DungeonInstance.State.ACTIVE
                    && instance.getState() != DungeonInstance.State.SUSPENDED) continue;

            boolean anyPresent = instance.getPlayerUuids().stream()
                    .anyMatch(uuid -> !uuid.equals(departingPlayer) && isPresent.test(instance, uuid));
            if (anyPresent) present.add(instance);
        }
        reconcile(present);
    }
}
