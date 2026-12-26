package com.piranport.dungeon.instance;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.BitSet;

/**
 * 共享海面或单个节点的生成游标；节点特征不会复用其他节点的完成标记。
 */
public final class TerrainGenerationState extends SavedData {
    public enum Phase { BASE, FEATURES, POI, BOUNDARY, READY }

    private Phase phase = Phase.BASE;
    private long cursor;
    private int startX;
    private int startZ;
    private long seed;
    private int terrainOrdinal;
    private boolean initialized;
    private boolean nodeSpecific;
    private boolean nodeBasePlanned;
    private int startViewDistance;
    private final BitSet preparedStartChunks = new BitSet();

    public TerrainGenerationState() {}

    void resetEntry() {
        initialized = false;
        phase = Phase.BASE;
        cursor = 0;
        preparedStartChunks.clear();
    }

    public Phase phase() { return phase; }
    public long cursor() { return cursor; }
    public int startX() { return startX; }
    public int startZ() { return startZ; }
    public long seed() { return seed; }
    public int terrainOrdinal() { return terrainOrdinal; }
    public boolean initialized() { return initialized; }
    public boolean nodeSpecific() { return nodeSpecific; }

    public void initialize(int startX, int startZ, long seed, int terrainOrdinal) {
        if (initialized) return;
        this.startX = startX;
        this.startZ = startZ;
        this.seed = seed;
        this.terrainOrdinal = terrainOrdinal;
        this.initialized = true;
        setDirty();
    }

    public void initializeNode(int centerX, int centerZ, long seed, int terrainOrdinal,
                               boolean sharedBaseComplete, boolean entered) {
        if (!initialized) {
            initialize(centerX, centerZ, seed, terrainOrdinal);
            nodeSpecific = true;
            phase = sharedBaseComplete || entered ? Phase.FEATURES : Phase.BASE;
        } else if (nodeSpecific && !nodeBasePlanned && !sharedBaseComplete && !entered
                && phase == Phase.FEATURES && cursor == 0) {
            // 旧生成器在共享海床完成前就创建节点游标，但不会开始节点特征。
            // 只迁移这个尚未使用的状态，避免重铺已进入或已修改的节点。
            phase = Phase.BASE;
        }
        if (!nodeBasePlanned) {
            nodeBasePlanned = true;
            setDirty();
        }
    }

    int startViewDistance() { return startViewDistance; }

    void setStartViewDistance(int distance) {
        startViewDistance = distance;
        setDirty();
    }

    boolean startChunkPrepared(int index) { return preparedStartChunks.get(index); }

    void prepareStartChunk(int index) {
        preparedStartChunks.set(index);
        setDirty();
    }

    void removePreparedChunks(BitSet required) {
        if (phase != Phase.BASE) {
            required.clear();
        } else {
            required.clear(0, (int) Math.min(cursor, required.length()));
            required.andNot(preparedStartChunks);
        }
    }

    long remainingChunks(int total) {
        if (phase != Phase.BASE || cursor >= total) return 0;
        return total - cursor - preparedStartChunks.get((int) cursor, total).cardinality();
    }

    public void advance(long amount) {
        cursor += amount;
        setDirty();
    }

    public void nextPhase() {
        cursor = 0;
        if (phase == Phase.BASE) preparedStartChunks.clear();
        phase = switch (phase) {
            case BASE -> Phase.FEATURES;
            case FEATURES -> Phase.POI;
            case POI -> Phase.BOUNDARY;
            case BOUNDARY -> Phase.READY;
            case READY -> Phase.READY;
        };
        setDirty();
    }

    public void markReady() {
        phase = Phase.READY;
        cursor = 0;
        preparedStartChunks.clear();
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putString("Phase", phase.name());
        tag.putLong("Cursor", cursor);
        tag.putInt("StartX", startX);
        tag.putInt("StartZ", startZ);
        tag.putLong("Seed", seed);
        tag.putInt("Terrain", terrainOrdinal);
        tag.putBoolean("Initialized", initialized);
        tag.putInt("Version", 4);
        tag.putBoolean("NodeSpecific", nodeSpecific);
        tag.putBoolean("NodeBasePlanned", nodeBasePlanned);
        if (startViewDistance > 0) tag.putInt("StartViewDistance", startViewDistance);
        if (!preparedStartChunks.isEmpty()) tag.putLongArray("PreparedStartChunks", preparedStartChunks.toLongArray());
        return tag;
    }

    public static TerrainGenerationState load(CompoundTag tag, HolderLookup.Provider registries) {
        TerrainGenerationState state = new TerrainGenerationState();
        try {
            state.phase = Phase.valueOf(tag.getString("Phase"));
        } catch (IllegalArgumentException ignored) {
            state.phase = Phase.BASE;
        }
        state.cursor = Math.max(0, tag.getLong("Cursor"));
        state.startX = tag.getInt("StartX");
        state.startZ = tag.getInt("StartZ");
        state.seed = tag.getLong("Seed");
        state.terrainOrdinal = Math.max(0, Math.min(5, tag.getInt("Terrain")));
        state.initialized = tag.getBoolean("Initialized");
        state.nodeSpecific = tag.getBoolean("NodeSpecific");
        state.nodeBasePlanned = tag.getBoolean("NodeBasePlanned");
        state.startViewDistance = tag.getInt("StartViewDistance");
        state.preparedStartChunks.or(BitSet.valueOf(tag.getLongArray("PreparedStartChunks")));
        // 旧版本把首节点特征写入共享游标。保留海面进度，独立节点游标负责补齐各节点。
        if (tag.getInt("Version") < 2 && (state.phase == Phase.FEATURES || state.phase == Phase.POI)) {
            state.phase = Phase.BOUNDARY;
            state.cursor = 0;
            state.setDirty();
        }
        // 屏障环改为写到建筑高度上限并加盖（260929）。V2 存档写下的是矮环且没有顶盖，
        // 若沿用 READY/BOUNDARY 游标就永远不会补写，玩家照样能从上方越出——退回重扫一遍。
        // 屏障写入幂等，重扫只是多花队列额度。
        if (tag.getInt("Version") < 3 && (state.phase == Phase.BOUNDARY || state.phase == Phase.READY)) {
            state.phase = Phase.BOUNDARY;
            state.cursor = 0;
            state.setDirty();
        }
        return state;
    }
}
