package com.piranport.dungeon.instance;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/** 预算归属于副本维度；所有实例和所有入口共享同一个服务器 tick 上限。 */
public final class TerrainWorkBudget extends SavedData {
    // 所有书台和后台预建共享窗口。无人再推进的节点让票自然到期，防止区块常驻。
    static final int WINDOW = 32;
    static final int CHUNK_COST = 1024;
    private static final int LOAD_SAMPLE_TICKS = 10;
    private static final int TICKET_TICKS = 100;
    // 空闲预建只在共享窗口的前八个位置投新票，给玩家保留余量。
    static final int IDLE_WINDOW = 8;
    private static final TicketType<ChunkPos> PREPARE = TicketType.create("piranport_terrain_prepare",
            Comparator.comparingLong(ChunkPos::toLong), TICKET_TICKS);
    private final Map<ChunkPos, Long> tickets = new HashMap<>();
    private long tick = Long.MIN_VALUE;
    private int spent;

    public static TerrainWorkBudget get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(TerrainWorkBudget::new,
                (tag, registries) -> new TerrainWorkBudget(), null), "piranport_terrain_budget");
    }

    /** Post 事件中，原版已将当前 tick 的耗时写入环形数组。 */
    static int startLimit(int base, long[] tickTimes, int tickCount, long targetNanos) {
        if (tickCount < LOAD_SAMPLE_TICKS || base >= WINDOW * CHUNK_COST) return base;
        long peak = 0;
        // 用短窗口的峰值保留对尖峰的反应，避免平均值掩盖刚发生的卡顿。
        for (int offset = 0; offset < LOAD_SAMPLE_TICKS; offset++) {
            peak = Math.max(peak, tickTimes[(tickCount - offset) % tickTimes.length]);
        }
        if (peak > targetNanos * 7 / 10) return base;
        int boosted = peak <= targetNanos / 2 ? base * 2 : base + base / 2;
        return Math.min(boosted, WINDOW * CHUNK_COST);
    }

    public int reserve(long currentTick, int limit) {
        if (tick != currentTick) {
            tick = currentTick;
            tickets.values().removeIf(last -> currentTick - last > TICKET_TICKS);
            spent = 0;
        }
        // 各入口共享已经花掉的额度；后台仍按基础上限扣减。
        int reserved = Math.max(0, limit - spent);
        spent += reserved;
        return reserved;
    }

    boolean hasRequest(ChunkPos pos) {
        return tickets.containsKey(pos);
    }

    boolean request(ServerChunkCache chunks, ChunkPos pos, int window) {
        Long last = tickets.get(pos);
        if (last == null && tickets.size() >= window) return false;
        if (last == null || tick - last >= TICKET_TICKS / 2) {
            // 距离 0 只要求 FULL，无需让区块及其邻区进入实体 ticking。
            chunks.addRegionTicket(PREPARE, pos, 0, pos);
            tickets.put(pos, tick);
        }
        return true;
    }

    void complete(ServerChunkCache chunks, ChunkPos pos) {
        if (tickets.remove(pos) != null) chunks.removeRegionTicket(PREPARE, pos, 0, pos);
    }

    public void release(int unused) {
        spent -= unused;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return tag; // 仅运行时预算，生成游标在 TerrainGenerationState 中单独持久化。
    }
}
