package com.piranport.dungeon.instance;

import static com.piranport.config.ModEquipmentConfig.FOLLOWERS_ENABLED;

import com.piranport.config.ModEquipmentConfig;
import com.piranport.dungeon.event.BranchDoors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Runtime state of a single dungeon instance.
 *
 * <p>整合版 §3.1 联机大厅与队长机制已作废（副本/10）：删除 flagshipUuid 字段，
 * 不再有"队长/权限"概念——副本内所有玩家平等。</p>
 */
public class DungeonInstance {
    public enum State {
        CREATING, ACTIVE, SUSPENDED, COMPLETED, CLEANUP
    }

    private final UUID instanceId;
    private final String stageId;
    // 探索箱的库存归钥匙，物理箱只是访问标记。空清单也表示已经结算。
    private CompoundTag exploration;
    private net.minecraft.world.SimpleContainer chest;

    public net.minecraft.world.SimpleContainer explorationContainer(ServerLevel level) {
        if (chest != null) return chest;
        var pos = com.piranport.dungeon.event.ExplorationChest.location(this);
        chest = new net.minecraft.world.SimpleContainer(27) {
            @Override public boolean stillValid(net.minecraft.world.entity.player.Player p) {
                return chest == this && leased("D") && p.level() == level && p.isAlive() && !p.isSpectator() && playerUuids.contains(p.getUUID())
                        && p.canInteractWithBlock(pos, 0);
            }
        };
        var loot = net.minecraft.core.NonNullList.withSize(27, net.minecraft.world.item.ItemStack.EMPTY);
        net.minecraft.world.ContainerHelper.loadAllItems(exploration, loot, level.registryAccess());
        for (int i=0; i<loot.size(); i++) chest.setItem(i,loot.get(i));
        chest.addListener(container -> {
            if (container != chest || !leased("D")) return;
            for (int i=0;i<loot.size();i++) loot.set(i,container.getItem(i));
            exploration = net.minecraft.world.ContainerHelper.saveAllItems(new CompoundTag(), loot, level.registryAccess());
            DungeonInstanceManager.get(level).setDirty();
        });
        return chest;
    }

    public CompoundTag exploration() { return exploration; }
    public void exploration(CompoundTag state) { exploration = state; }

    private boolean legacyLayout;
    public boolean legacyLayout() { return legacyLayout; }

    private final int instanceIndex;
    private boolean pooled;
    final Map<String, NodeArena> arenas = new java.util.TreeMap<>();

    public boolean leased() { return !pooled || arenas.values().stream().anyMatch(a -> a.leased); }
    public boolean leased(String node) {
        return !pooled || node != null && arenas.containsKey(node) && arenas.get(node).leased;
    }
    public boolean readyForPlay(String node) {
        return leased(node) && (!pooled || arenas.get(node).parked.isEmpty());
    }
    public boolean pooled() { return pooled; }
    void reserveLayout() { pooled = true; }

    void move(String node, long tile, long epoch) {
        NodeArena arena = arenas.get(node);
        BlockPos delta = NodeArena.center(tile).subtract(NodeArena.center(arena.tile));
        for (var chart : List.of(chartSpawns, chartPortals)) {
            var points = chart.get(node);
            if (points == null) continue;
            Set<BlockPos> shifted = new HashSet<>();
            for (var point : points) shifted.add(point.offset(delta));
            chart.put(node, shifted);
        }
        if ("D".equals(node)) chest = null;
        occupied.remove(node);
        arena.tile = tile;
        arena.epoch = epoch;
        arena.leased = true;
        arena.idleSeconds = 0;
        arena.terrain.resetEntry();
    }

    public net.minecraft.world.phys.AABB nodeBox(ServerLevel level, String node) {
        var center = getNodeSpawnPos(node);
        return new net.minecraft.world.phys.AABB(center.getX()-256, level.getMinBuildHeight(), center.getZ()-256,
                center.getX()+256, level.getMaxBuildHeight(), center.getZ()+256);
    }

    private State state;
    private String currentNode;
    private final Set<String> clearedNodes = new java.util.LinkedHashSet<>();
    // Freeze the ordered clear history before each boss first spawns, including an empty history.
    private final Map<String, List<String>> bossHistory = new HashMap<>();

    public boolean freezeBossHistory(String node) {
        return bossHistory.putIfAbsent(node, List.copyOf(clearedNodes)) == null;
    }

    public List<String> bossHistory(String node) { return bossHistory.getOrDefault(node, List.of()); }
    /** 已生成节点独立于已通关节点，重返战斗不会重新生成敌人或提前解锁路线。 */
    private final Set<String> enteredNodes = new HashSet<>();
    // Portal entities may be unloaded while a player consults the chart from the far side.
    private final Map<String, Set<BlockPos>> chartSpawns = new HashMap<>();

    public void recordEnemySpawn(String node, BlockPos pos) {
        chartSpawns.computeIfAbsent(node, ignored -> new HashSet<>()).add(pos.immutable());
    }

    public Set<BlockPos> chartSpawns(String node) {
        return java.util.Collections.unmodifiableSet(chartSpawns.getOrDefault(node, Set.of()));
    }

    private final Map<String, Set<BlockPos>> chartPortals = new HashMap<>();

    public void recordPortal(String node, BlockPos pos) {
        chartPortals.computeIfAbsent(node, ignored -> new HashSet<>()).add(pos.immutable());
    }

    public Set<BlockPos> chartPortals(String node) {
        return java.util.Collections.unmodifiableSet(chartPortals.getOrDefault(node, Set.of()));
    }

    /** Player-count snapshot captured when each node is first activated. */
    private final Map<String, Integer> nodePlayerCounts = new HashMap<>();
    private final Set<UUID> playerUuids = new HashSet<>(); // all players who participated
    /** 整合版 §3.2：按玩家个人计算的"最新记录点 id"。每个玩家仅保留最新 checkpoint id。 */
    private final Map<UUID, String> playerCheckpoints = new HashMap<>();
    private final Map<UUID, Set<String>> reachedCheckpoints = new HashMap<>();
    private final Map<String, Integer> nodeWaveTotals = new HashMap<>();
    private final Map<String, Integer> nodeWaves = new HashMap<>();
    private final Map<UUID, Map<String, String>> branchChoices = new HashMap<>();
    private final Map<UUID, Map<String, BranchDoors.Snapshot>> branchDoors = new HashMap<>();
    /** 《副本/18》活动关形态（目前只有 ulan：supply / aviation）。首次进本锁定，存档保留。 */
    private String activityVariant;
    private BlockPos lecternPos; // the lectern block that opened this instance
    private String lecternDimension; // dimension key of the lectern
    private long lastVisit = System.currentTimeMillis();
    public long lastVisit() { return lastVisit; }
    void visit(long now) { lastVisit = now; }

    private long startTimeMillis;
    private long endTimeMillis;
    /**
     * 关卡总用时（服务器 tick 累计，tick × 50ms）。
     *
     * <p>刻意不用墙钟：只有实例处于 {@link State#ACTIVE}（有参与者实际待在副本区域内）
     * 时每 tick 加一，所以游戏暂停、玩家回讲台整理背包、退出副本都不计时。
     * 这与 {@link com.piranport.dungeon.saved.DungeonSettlementData} 的节点计时、
     * 以及 {@link com.piranport.dungeon.script.DungeonScriptManager} 的脚本计时器同一口径。
     * startTimeMillis 只作为"这一关什么时候开的"元信息保留，不再参与任何用时计算。</p>
     */
    private long elapsedTicks;

    public DungeonInstance(UUID instanceId, String stageId, int instanceIndex) {
        this.instanceId = instanceId;
        this.stageId = stageId;
        this.instanceIndex = instanceIndex;
        this.state = State.CREATING;
    }

    // ===== Getters =====

    public UUID getInstanceId() { return instanceId; }
    public String getStageId() { return stageId; }
    public int getInstanceIndex() { return instanceIndex; }
    public State getState() { return state; }
    public String getCurrentNode() { return currentNode; }
    public String nodeAt(BlockPos pos) {
        long tile = DungeonNodeBoundary.tile(pos);
        if (pooled) {
            for (var entry : arenas.entrySet()) {
                if (entry.getValue().leased && entry.getValue().tile == tile) return entry.getKey();
            }
            return null;
        }
        for (String id : enteredNodes) {
            if (DungeonNodeBoundary.tile(getNodeSpawnPos(id)) == tile) return id;
        }
        return null;
    }

    private final Set<String> occupied = new HashSet<>();
    public boolean running(String node) { return !pooled || readyForPlay(node) && occupied.contains(node); }

    void updateOccupation(ServerLevel level) {
        occupied.clear();
        for (var player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || !playerUuids.contains(player.getUUID())) continue;
            String id = nodeAt(player.blockPosition());
            if (id != null) occupied.add(id);
        }
        if (occupied.isEmpty() || !FOLLOWERS_ENABLED.get()) return;
        for (var girl : level.getEntities(com.piranport.registry.ModEntityTypes.SHIP_GIRL.get(),
                g -> g.isAlive() && instanceId.equals(g.getFollowerInstance()) && g.getFollowerOwner() != null
                        && level.getServer().getPlayerList().getPlayer(g.getFollowerOwner()) == null)) {
            String id = nodeAt(girl.blockPosition());
            if (id != null && !clearedNodes.contains(id)) occupied.add(id);
        }
    }
    // 单人补给房先开放出口，柜台登记才记入通关和奖励。后加入的队友沿用已开的门。
    private final Set<String> openSupplyExits = new HashSet<>();

    public boolean hasOpenExit(String node) {
        return clearedNodes.contains(node) || openSupplyExits.contains(node);
    }

    public void recordSupplyExit(String node) {
        openSupplyExits.add(node);
    }

    public Set<String> getClearedNodes() { return java.util.Collections.unmodifiableSet(clearedNodes); }
    public Set<String> getEnteredNodes() { return java.util.Collections.unmodifiableSet(enteredNodes); }
    public boolean hasEnteredNode(String node) { return enteredNodes.contains(node); }
    public int getNodePlayerCount(String node) { return Math.max(1, nodePlayerCounts.getOrDefault(node, 1)); }
    /** 节点人数快照按「缩放钳制」封顶（不是进本门槛）；getNodePlayerCount 只保证下限 1。 */
    public void setNodePlayerCount(String node, int count) {
        if (node != null && !node.isBlank()) {
            int scalingCap = ModEquipmentConfig.DUNGEON_SCALING_PLAYER_CAP.get();
            nodePlayerCounts.putIfAbsent(node, Math.max(1, Math.min(scalingCap, count)));
        }
    }

    // ===== 《副本/00》波次（节点激活瞬间快照总波数） =====
    public int getNodeWaveTotal(String node) { return Math.max(1, nodeWaveTotals.getOrDefault(node, 1)); }
    public void setNodeWaveTotal(String node, int total) {
        if (node != null && !node.isBlank()) nodeWaveTotals.putIfAbsent(node, Math.max(1, total));
    }
    /** 当前正在打的波次（1 起）。 */
    public int getNodeWave(String node) { return Math.max(1, nodeWaves.getOrDefault(node, 1)); }
    public void setNodeWave(String node, int wave) {
        if (node != null && !node.isBlank()) nodeWaves.put(node, Math.max(1, wave));
    }

    // ===== 《副本/22》分歧带路：每个玩家在每个分歧点的快照选择 =====
    public String getBranchChoice(UUID player, String fromNode) {
        Map<String, String> m = branchChoices.get(player);
        return m == null ? null : m.get(fromNode);
    }
    public void setBranchChoice(UUID player, String fromNode, String toNode) {
        if (player == null || fromNode == null || toNode == null) return;
        branchChoices.computeIfAbsent(player, k -> new HashMap<>()).put(fromNode, toNode);
    }
    Map<UUID, Map<String, String>> getBranchChoices() { return branchChoices; }
    /** 玩家抵达分歧门群时定格的亮灭快照；不持久化，重启后下次抵达按当前选择重算。 */
    public List<BranchDoors.Door> getBranchDoors(UUID player, String fromNode) {
        BranchDoors.Snapshot snapshot = getBranchSnapshot(player, fromNode);
        return snapshot == null ? null : snapshot.doors();
    }
    public BranchDoors.Snapshot getBranchSnapshot(UUID player, String fromNode) {
        var groups = branchDoors.get(player);
        return groups == null ? null : groups.get(fromNode);
    }
    public void setBranchSnapshot(UUID player, String fromNode, BranchDoors.Snapshot snapshot) {
        branchDoors.computeIfAbsent(player, k -> new HashMap<>()).put(fromNode, snapshot);
    }

    /** 未通关重进后，由玩家下次走近门群时按当时编成重新判定。返回是否有持久化选择需要同步。 */
    public boolean resetPlayerBranchesForReentry(UUID player) {
        if (state != State.ACTIVE && state != State.SUSPENDED) return false;
        branchDoors.remove(player);
        return branchChoices.remove(player) != null;
    }

    public boolean beginNode(String node) {
        if (state == State.COMPLETED || state == State.CLEANUP || !enteredNodes.add(node)) return false;
        currentNode = node;
        return true;
    }

    public boolean clearNode(String node) {
        return state != State.COMPLETED && state != State.CLEANUP
                && enteredNodes.contains(node) && clearedNodes.add(node);
    }
    public Set<UUID> getPlayerUuids() { return java.util.Collections.unmodifiableSet(playerUuids); }
    /** 整合版 §3.2：返回玩家个人最新记录点 id（null 表示尚未踩过任何 checkpoint）。 */
    public String getLatestCheckpointFor(UUID playerUuid) { return playerCheckpoints.get(playerUuid); }
    public boolean hasReachedCheckpoint(UUID player, String checkpoint) {
        return reachedCheckpoints.getOrDefault(player, Set.of()).contains(checkpoint);
    }
    /** 整合版 §3.2：标记玩家踩到了某 checkpoint。 */
    public void markCheckpointReached(UUID playerUuid, String checkpointId) {
        if (playerUuid == null || checkpointId == null) return;
        playerCheckpoints.put(playerUuid, checkpointId);
        reachedCheckpoints.computeIfAbsent(playerUuid, ignored -> new HashSet<>()).add(checkpointId);
    }
    public String getActivityVariant() { return activityVariant; }
    public void setActivityVariant(String variant) { this.activityVariant = variant; }

    public BlockPos getLecternPos() { return lecternPos; }
    public String getLecternDimension() { return lecternDimension; }
    public long getStartTimeMillis() { return startTimeMillis; }
    public long getEndTimeMillis() { return endTimeMillis; }
    public long getElapsedTicks() { return elapsedTicks; }
    /** 关卡总用时（毫秒），HUD / 结算页 / 钥匙进度统一取这个值。 */
    public long getElapsedMillis() { return elapsedTicks * 50L; }

    /**
     * Returns the X offset of this instance's region in the dungeon dimension.
     * Instances are laid out on a 2D grid (副本/01 §2.1) instead of a single
     * X-axis line so the shared dimension's footprint stays compact.
     */
    public int getRegionOriginX() {
        int gridX = Math.floorMod(instanceIndex, com.piranport.dungeon.DungeonConstants.GRID_SIZE);
        return gridX * com.piranport.dungeon.DungeonConstants.REGION_SIZE;
    }

    /**
     * Returns the Z offset of this instance's region in the dungeon dimension.
     * Previously hardcoded to 0; now varies along Z based on the 2D instance grid
     * (副本/01 §2.1).
     */
    public int getRegionOriginZ() {
        int gridZ = Math.floorDiv(instanceIndex, com.piranport.dungeon.DungeonConstants.GRID_SIZE);
        return gridZ * com.piranport.dungeon.DungeonConstants.REGION_SIZE;
    }

    /** Inclusive min corner of this instance's playable 2048x2048 area (副本/01 §2.1: 居中). */
    public int getUsableMinX() {
        return getRegionOriginX() + com.piranport.dungeon.DungeonConstants.MAP_BORDER_PADDING;
    }

    /** Inclusive max X corner of the playable area. */
    public int getUsableMaxX() {
        return getUsableMinX() + com.piranport.dungeon.DungeonConstants.MAP_USABLE_SIZE - 1;
    }

    /** Inclusive min Z corner of the playable area. */
    public int getUsableMinZ() {
        return getRegionOriginZ() + com.piranport.dungeon.DungeonConstants.MAP_BORDER_PADDING;
    }

    /** Inclusive max Z corner of the playable area. */
    public int getUsableMaxZ() {
        return getUsableMinZ() + com.piranport.dungeon.DungeonConstants.MAP_USABLE_SIZE - 1;
    }

    /**
     * Returns true if the given block position is inside this instance's playable area.
     * Used by the boundary-protection tick to push players back when they cross into the
     * padding buffer surrounding the 2048x2048 usable region (副本/01 §2.1).
     */
    public boolean isInsideUsableArea(BlockPos pos) {
        if (pooled) return nodeAt(pos) != null;
        return pos.getX() >= getUsableMinX() && pos.getX() <= getUsableMaxX()
                && pos.getZ() >= getUsableMinZ() && pos.getZ() <= getUsableMaxZ();
    }

    /**
     * Clamp the given position to the nearest point inside the playable area. If the
     * position is already inside it is returned unchanged. Used by boundary protection.
     */
    public BlockPos clampToUsableArea(BlockPos pos) {
        int x = Math.max(getUsableMinX(), Math.min(getUsableMaxX(), pos.getX()));
        int z = Math.max(getUsableMinZ(), Math.min(getUsableMaxZ(), pos.getZ()));
        return new BlockPos(x, pos.getY(), z);
    }

    /**
     * Returns the center position for the current node's 512x512 battlefield.
     * Uses the stage's deterministic lexicographic node index when available so
     * nodeIds like "boss1"/"boss2" don't collide. Falls back to first-letter
     * mapping for legacy single-letter ids when the stage hasn't loaded yet.
     *
     * <p>Nodes are laid out on a 4x4 grid (MAX_NODES_PER_USABLE_SIDE=4) within the centered
     * 2048x2048 usable area; each node occupies a 512x512 battlefield tile. Single-instance
     * capacity = 16 nodes, well above the 4-5 nodes used by stage 1-1..7-3 (副本/14).</p>
     */
    public BlockPos getNodeSpawnPos(String nodeId) {
        if (pooled && nodeId != null && arenas.containsKey(nodeId)) return NodeArena.center(arenas.get(nodeId).tile);
        int nodeIndex = 0;
        com.piranport.dungeon.data.StageData stage =
                com.piranport.dungeon.data.DungeonRegistry.INSTANCE.stageFor(this);
        if (stage != null && nodeId != null) {
            nodeIndex = stage.nodeIndexOf(nodeId);
        } else if (nodeId != null && !nodeId.isEmpty()) {
            char ch = nodeId.charAt(0);
            if (ch >= 'A' && ch <= 'Z') {
                nodeIndex = ch - 'A';
            } else if (ch >= 'a' && ch <= 'z') {
                nodeIndex = ch - 'a';
            } else {
                nodeIndex = Math.floorMod(nodeId.hashCode(),
                        com.piranport.dungeon.DungeonConstants.MAX_NODES_PER_STAGE);
            }
        }
        // 4×4 节点网格（2048×2048 可玩区内，每节点 512×512）
        int gridX = Math.floorMod(nodeIndex, com.piranport.dungeon.DungeonConstants.MAX_NODES_PER_USABLE_SIDE);
        int gridZ = Math.floorDiv(nodeIndex, com.piranport.dungeon.DungeonConstants.MAX_NODES_PER_USABLE_SIDE);
        int nodeX = getUsableMinX() + gridX * com.piranport.dungeon.DungeonConstants.NODE_AREA_SIZE
                + com.piranport.dungeon.DungeonConstants.NODE_AREA_SIZE / 2;
        int nodeZ = getUsableMinZ() + gridZ * com.piranport.dungeon.DungeonConstants.NODE_AREA_SIZE
                + com.piranport.dungeon.DungeonConstants.NODE_AREA_SIZE / 2;
        return new BlockPos(nodeX, com.piranport.dungeon.DungeonConstants.SPAWN_Y, nodeZ);
    }

    /** 玩家出生点位于西侧浮台，旧档沿用西北角。 */
    public BlockPos getPlayerSpawnPos(String nodeId) {
        BlockPos center = getNodeSpawnPos(nodeId);
        int offset = com.piranport.dungeon.DungeonConstants.NODE_AREA_SIZE / 2
                - com.piranport.dungeon.DungeonConstants.NODE_SPAWN_EDGE_MARGIN;
        return legacyLayout ? center.offset(-offset, 0, -offset) : center.offset(-160, 0, 0);
    }

    /** 深海出生点位于首个敌方锚点，旧档沿用东南角。 */
    public BlockPos getEnemySpawnPos(String nodeId) {
        BlockPos center = getNodeSpawnPos(nodeId);
        int offset = com.piranport.dungeon.DungeonConstants.NODE_AREA_SIZE / 2
                - com.piranport.dungeon.DungeonConstants.NODE_SPAWN_EDGE_MARGIN;
        return legacyLayout ? center.offset(offset, 0, offset) : center.offset(72, 0, -12);
    }

    // ===== Setters =====

    public void setState(State state) { this.state = state; }
    public void setCurrentNode(String node) { this.currentNode = node; }
    public void addClearedNode(String node) { clearedNodes.add(node); }
    public void addPlayer(UUID uuid) { playerUuids.add(uuid); }

    public void setLecternPos(BlockPos pos) { this.lecternPos = pos; }
    public void setLecternDimension(String dim) { this.lecternDimension = dim; }
    public void setStartTimeMillis(long t) { this.startTimeMillis = t; }
    public void setEndTimeMillis(long t) { this.endTimeMillis = t; }
    /** 推进一次关卡总用时；调用方负责只在 ACTIVE 时调用。 */
    public void tickElapsed() { elapsedTicks++; }
    public void setElapsedTicks(long t) { this.elapsedTicks = Math.max(0L, t); }

    // ===== NBT Serialization =====

    public CompoundTag save() {
        if (pendingMigration != null) return pendingMigration.copy();
        CompoundTag tag = new CompoundTag();
        tag.putUUID("InstanceId", instanceId);
        tag.putString("StageId", stageId);
        tag.putInt("InstanceIndex", instanceIndex);
        if (exploration != null) tag.put("Exploration", exploration.copy());
        if (pooled) {
            tag.putBoolean("Pooled", true);
            ListTag nodes = new ListTag();
            arenas.forEach((node, arena) -> nodes.add(arena.save(node)));
            tag.put("NodeArenas", nodes);
        }
        tag.putInt("LayoutVersion", legacyLayout ? 0 : 1);
        tag.putString("State", state.name());
        if (currentNode != null) tag.putString("CurrentNode", currentNode);

        ListTag clearedList = new ListTag();
        for (String s : clearedNodes) {
            CompoundTag ct = new CompoundTag();
            ct.putString("Node", s);
            clearedList.add(ct);
        }
        tag.put("ClearedNodes", clearedList);
        CompoundTag histories = new CompoundTag();
        bossHistory.forEach((boss, nodes) -> {
            ListTag order = new ListTag();
            nodes.forEach(node -> order.add(net.minecraft.nbt.StringTag.valueOf(node)));
            histories.put(boss, order);
        });
        tag.put("BossHistory", histories);

        ListTag enteredList = new ListTag();
        for (String node : enteredNodes) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Node", node);
            if (openSupplyExits.contains(node)) entry.putBoolean("SupplyExitOpen", true);
            entry.putLongArray("ChartSpawns", chartSpawns(node).stream().mapToLong(BlockPos::asLong).toArray());
            entry.putLongArray("ChartPortals", chartPortals(node).stream().mapToLong(BlockPos::asLong).toArray());
            enteredList.add(entry);
        }
        tag.put("EnteredNodes", enteredList);

        ListTag nodeCounts = new ListTag();
        for (Map.Entry<String, Integer> entry : nodePlayerCounts.entrySet()) {
            CompoundTag item = new CompoundTag();
            item.putString("Node", entry.getKey());
            item.putInt("Players", entry.getValue());
            nodeCounts.add(item);
        }
        tag.put("NodePlayerCounts", nodeCounts);

        ListTag playerList = new ListTag();
        for (UUID u : playerUuids) {
            playerList.add(NbtUtils.createUUID(u));
        }
        tag.put("Players", playerList);

        // 整合版 §3.2：持久化每个玩家的最新 checkpoint id
        if (!playerCheckpoints.isEmpty()) {
            ListTag checkpointsList = new ListTag();
            for (Map.Entry<UUID, String> e : playerCheckpoints.entrySet()) {
                CompoundTag cpTag = new CompoundTag();
                cpTag.putUUID("Player", e.getKey());
                cpTag.putString("Checkpoint", e.getValue());
                ListTag reached = new ListTag();
                for (String id : reachedCheckpoints.getOrDefault(e.getKey(), Set.of())) {
                    reached.add(net.minecraft.nbt.StringTag.valueOf(id));
                }
                cpTag.put("Reached", reached);
                checkpointsList.add(cpTag);
            }
            tag.put("PlayerCheckpoints", checkpointsList);
        }

        ListTag waveList = new ListTag();
        for (Map.Entry<String, Integer> entry : nodeWaveTotals.entrySet()) {
            CompoundTag item = new CompoundTag();
            item.putString("Node", entry.getKey());
            item.putInt("Total", entry.getValue());
            item.putInt("Wave", getNodeWave(entry.getKey()));
            waveList.add(item);
        }
        tag.put("NodeWaves", waveList);

        ListTag branchList = new ListTag();
        for (Map.Entry<UUID, Map<String, String>> e : branchChoices.entrySet()) {
            for (Map.Entry<String, String> c : e.getValue().entrySet()) {
                CompoundTag item = new CompoundTag();
                item.putUUID("Player", e.getKey());
                item.putString("From", c.getKey());
                item.putString("To", c.getValue());
                branchList.add(item);
            }
        }
        tag.put("BranchChoices", branchList);

        // 整合版 §3.1：FlagshipUuid 字段不再写出（已删除玩家旗舰权限概念）
        if (lecternPos != null) {
            tag.put("LecternPos", NbtUtils.writeBlockPos(lecternPos));
        }
        if (lecternDimension != null) {
            tag.putString("LecternDimension", lecternDimension);
        }
        if (activityVariant != null) {
            tag.putString("ActivityVariant", activityVariant);
        }
        tag.putLong("LastVisit", lastVisit);
        tag.putLong("StartTime", startTimeMillis);
        tag.putLong("EndTime", endTimeMillis);
        tag.putLong("ElapsedTicks", elapsedTicks);
        return tag;
    }

    // 旧整关池的原区域永久保留。仍在租用的旧场地可能有仅存在于原版区块的实体，不能凭空清单释放。
    private CompoundTag pendingMigration;
    boolean awaitingLayout() { return pendingMigration != null; }
    private void migrateRegion(CompoundTag tag) {
        if (instanceIndex < 0) return;
        var stage = com.piranport.dungeon.data.DungeonRegistry.INSTANCE.stageFor(this);
        if (stage == null) {
            pendingMigration = tag.copy();
            return;
        }
        for (var node : stage.nodes().values()) {
            long tile = DungeonNodeBoundary.tile(getNodeSpawnPos(node.nodeId()));
            var arena = new NodeArena(NodeArena.layout(stage, node), tile);
            arena.leased = tag.getBoolean("Leased");
            arena.pinned = tag.getBoolean("Pinned") || arena.leased;
            arena.epoch = tag.getLong("Epoch");
            arenas.put(node.nodeId(), arena);
        }
        for (String key : List.of("Parked", "Unloaded")) {
            for (var raw : tag.getList(key, Tag.TAG_COMPOUND)) {
                CompoundTag state = (CompoundTag) raw;
                long tile = DungeonNodeBoundary.tile(DungeonNodeSnapshotService.readPos(state));
                var arena = arenas.values().stream().filter(a -> a.tile == tile).findFirst().orElseThrow();
                var target = key.equals("Parked") ? arena.parked : arena.unloaded;
                if (target.put(state.getUUID("UUID"), arena.local(state)) != null)
                    throw new IllegalArgumentException("旧战场实体重复");
            }
        }
    }

    public static DungeonInstance load(CompoundTag tag) {
        UUID id = tag.getUUID("InstanceId");
        String stageId = tag.getString("StageId");
        int index = tag.getInt("InstanceIndex");
        DungeonInstance inst = new DungeonInstance(id, stageId, index);
        if (tag.contains("Exploration")) inst.exploration = tag.getCompound("Exploration").copy();
        inst.legacyLayout = tag.getInt("LayoutVersion") == 0;
        if (tag.getBoolean("Pooled") && !inst.legacyLayout) {
            inst.pooled = true;
            if (!tag.contains("NodeArenas")) inst.migrateRegion(tag);
            for (var raw : tag.getList("NodeArenas", Tag.TAG_COMPOUND)) {
                var entry = (CompoundTag) raw;
                if (inst.arenas.put(entry.getString("Node"), NodeArena.load(entry)) != null)
                    throw new IllegalArgumentException("节点租用记录重复");
            }
        }

        try {
            inst.state = State.valueOf(tag.getString("State"));
        } catch (IllegalArgumentException e) {
            inst.state = State.SUSPENDED;
        }

        if (tag.contains("CurrentNode")) {
            inst.currentNode = tag.getString("CurrentNode");
        }

        ListTag clearedList = tag.getList("ClearedNodes", Tag.TAG_COMPOUND);
        for (int i = 0; i < clearedList.size(); i++) {
            inst.clearedNodes.add(clearedList.getCompound(i).getString("Node"));
        }
        // 旧存档没有单独记录生成状态；保留已有进度，避免重新刷怪或覆盖宝箱。
        CompoundTag histories = tag.getCompound("BossHistory");
        for (String boss : histories.getAllKeys()) {
            inst.bossHistory.put(boss, histories.getList(boss, Tag.TAG_STRING).stream().map(Tag::getAsString).toList());
        }
        inst.enteredNodes.addAll(inst.clearedNodes);
        if (inst.currentNode != null) inst.enteredNodes.add(inst.currentNode);
        ListTag enteredList = tag.getList("EnteredNodes", Tag.TAG_COMPOUND);
        for (int i = 0; i < enteredList.size(); i++) {
            CompoundTag entry = enteredList.getCompound(i);
            String node = entry.getString("Node");
            inst.enteredNodes.add(node);
            if (entry.getBoolean("SupplyExitOpen")) inst.recordSupplyExit(node);
            for (long pos : entry.getLongArray("ChartSpawns")) inst.recordEnemySpawn(node, BlockPos.of(pos));
            for (long pos : entry.getLongArray("ChartPortals")) inst.recordPortal(node, BlockPos.of(pos));
        }
        ListTag nodeCounts = tag.getList("NodePlayerCounts", Tag.TAG_COMPOUND);
        for (int i = 0; i < nodeCounts.size(); i++) {
            CompoundTag item = nodeCounts.getCompound(i);
            inst.setNodePlayerCount(item.getString("Node"), item.getInt("Players"));
        }

        ListTag playerList = tag.getList("Players", Tag.TAG_INT_ARRAY);
        for (int i = 0; i < playerList.size(); i++) {
            inst.playerUuids.add(NbtUtils.loadUUID(playerList.get(i)));
        }

        // 整合版 §3.2：读玩家 checkpoint 进度
        if (tag.contains("PlayerCheckpoints", Tag.TAG_LIST)) {
            ListTag cpList = tag.getList("PlayerCheckpoints", Tag.TAG_COMPOUND);
            for (int i = 0; i < cpList.size(); i++) {
                CompoundTag cpTag = cpList.getCompound(i);
                UUID playerUuid = cpTag.getUUID("Player");
                String cpId = cpTag.getString("Checkpoint");
                inst.markCheckpointReached(playerUuid, cpId);
                ListTag reached = cpTag.getList("Reached", Tag.TAG_STRING);
                for (int j = 0; j < reached.size(); j++) {
                    inst.reachedCheckpoints.get(playerUuid).add(reached.getString(j));
                }
            }
        }

        ListTag waveList = tag.getList("NodeWaves", Tag.TAG_COMPOUND);
        for (int i = 0; i < waveList.size(); i++) {
            CompoundTag item = waveList.getCompound(i);
            inst.setNodeWaveTotal(item.getString("Node"), item.getInt("Total"));
            inst.setNodeWave(item.getString("Node"), item.getInt("Wave"));
        }
        ListTag branchList = tag.getList("BranchChoices", Tag.TAG_COMPOUND);
        for (int i = 0; i < branchList.size(); i++) {
            CompoundTag item = branchList.getCompound(i);
            inst.setBranchChoice(item.getUUID("Player"), item.getString("From"), item.getString("To"));
        }
        // 整合版 §3.1：旧存档的 FlagshipUuid 字段读时忽略（不再需要），保证向前兼容
        if (tag.contains("LecternPos")) {
            NbtUtils.readBlockPos(tag, "LecternPos").ifPresent(inst::setLecternPos);
        }
        if (tag.contains("LecternDimension")) {
            inst.lecternDimension = tag.getString("LecternDimension");
        }
        if (tag.contains("ActivityVariant")) {
            inst.activityVariant = tag.getString("ActivityVariant");
        }
        if (tag.getLong("LastVisit") > 0) inst.lastVisit = tag.getLong("LastVisit");
        inst.startTimeMillis = tag.getLong("StartTime");
        inst.endTimeMillis = tag.getLong("EndTime");
        // 旧存档没有 ElapsedTicks（当年用墙钟算用时），按 0 起算由后续 tick 重新累计，
        // 不做 startTimeMillis 反推：反推会把暂停/挂机时间算进去，正是本次要修的问题。
        inst.setElapsedTicks(tag.getLong("ElapsedTicks"));
        return inst;
    }
}
