package com.piranport.dungeon.instance;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 预算归属于副本维度；所有实例和所有入口共享同一个服务器 tick 上限。 */
public final class TerrainWorkBudget extends SavedData {
    // 所有书台和后台预建共享窗口。无人再推进的节点让票自然到期，防止区块常驻。
    static final int WINDOW = 32;
    static final int CHUNK_COST = 1024;
    private static final int LOAD_SAMPLE_TICKS = 10;
    private static final int TICKET_TICKS = 100;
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

    /**
     * 把区块请求数量单独限流。区块生成本身可以在线程池中准备，但完成后的区块发送和
     * 调色板打包仍会回到服务端主线程。一次塞入过多区块会把同一 tick 的尾部工作堆在一起，
     * 所以这里按最近的主线程峰值给请求数量设上限。
     */
    static int requestsPerTick(long[] tickTimes, int tickCount, long targetNanos) {
        if (tickCount < LOAD_SAMPLE_TICKS) return 1;
        long peak = 0;
        for (int offset = 0; offset < LOAD_SAMPLE_TICKS; offset++) {
            peak = Math.max(peak, tickTimes[(tickCount - offset) % tickTimes.length]);
        }
        if (peak > targetNanos * 7 / 10) return 1;
        if (peak > targetNanos / 2) return 2;
        return 4;
    }

    private void beginTick(long currentTick) {
        if (tick != currentTick) {
            tick = currentTick;
            spent = 0;
        }
    }

    public int reserve(long currentTick, int limit) {
        beginTick(currentTick);
        // 各入口共享已经花掉的额度；后台仍按基础上限扣减。
        int reserved = Math.max(0, limit - spent);
        spent += reserved;
        return reserved;
    }

    // 每刻先收集各入口缺少的区块，再统一申请区块票。同一实例的多个玩家共享轮次。
    private final TerrainRequestQueue<UUID, ChunkPos> urgent = new TerrainRequestQueue<>();
    private final TerrainRequestQueue<UUID, ChunkPos> starts = new TerrainRequestQueue<>();
    private final Map<UUID, Integer> ahead = new HashMap<>();
    private int urgentStreak;
    private int lastDispatch = Integer.MIN_VALUE;

    public int queueAhead(UUID instance) {
        return ahead.getOrDefault(instance, 0);
    }

    // 等候者存在时，单次连续占用最多 100 刻，防止慢区块阻塞队尾。
    private final LinkedHashMap<UUID, Long> waiting = new LinkedHashMap<>();

    public List<UUID> admitStarts(List<UUID> candidates, int concurrent, long now) {
        if (candidates.isEmpty()) {
            waiting.clear();
            ahead.clear();
            return List.of();
        }
        var eligible = new HashSet<>(candidates);
        waiting.keySet().retainAll(eligible);
        for (UUID id : candidates) waiting.putIfAbsent(id, now);
        if (waiting.size() > concurrent) {
            for (UUID id : new ArrayList<>(waiting.keySet()).subList(0, concurrent)) {
                if (now - waiting.get(id) >= TICKET_TICKS) waiting.putLast(id, now);
            }
        }
        ahead.clear();
        List<UUID> active = new ArrayList<>(concurrent);
        int index = 0;
        for (var entry : waiting.entrySet()) {
            if (index < concurrent) active.add(entry.getKey());
            else {
                entry.setValue(now);
                ahead.put(entry.getKey(), index);
            }
            index++;
        }
        return active;
    }

    public static int concurrency(ServerLevel level) {
        var server = level.getServer();
        return requestsPerTick(server.getTickTimesNanos(), server.getTickCount(),
                server.tickRateManager().nanosecondsPerTick());
    }

    void enqueue(ServerLevel level, UUID instance, ChunkPos pos, boolean start) {
        long now = level.getGameTime();
        Long last = tickets.get(pos);
        if (last != null && now - last < TICKET_TICKS) {
            if (now - last >= TICKET_TICKS / 2) issue(level.getChunkSource(), pos, now);
            return;
        }
        (start ? starts : urgent).add(instance, pos);
    }

    private void issue(ServerChunkCache chunks, ChunkPos pos, long now) {
        chunks.addRegionTicket(PREPARE, pos, 0, pos);
        tickets.put(pos, now);
    }

    public int dispatch(ServerLevel level, boolean hasTime, int reservedForRecon) {
        var server = level.getServer();
        int current = server.getTickCount();
        if (lastDispatch == current) return 0;
        lastDispatch = current;
        long now = level.getGameTime();
        tickets.values().removeIf(last -> now - last >= TICKET_TICKS);
        starts.expire(1);
        urgent.expire(10);
        int allowance = concurrency(level);
        if (starts.isEmpty() && urgent.isEmpty()) return allowance;
        int base = TerrainGenerationPipeline.blocksPerTick();
        int boosted = hasTime ? startLimit(base, server.getTickTimesNanos(), current,
                server.tickRateManager().nanosecondsPerTick()) : base;
        beginTick(current);
        int remaining = Math.min(allowance - reservedForRecon, WINDOW - tickets.size());
        while (remaining > 0) {
            // 连续三个紧急请求后给新书台一次机会。空闲额度立即借给另一队。
            boolean start = urgent.isEmpty() || spent >= base || (urgentStreak >= 3 && !starts.isEmpty());
            int limit = start ? boosted : base;
            var queue = start ? starts : urgent;
            if (queue.isEmpty() || spent >= limit) break;
            ChunkPos pos = queue.poll();
            if (tickets.containsKey(pos) || (level.getChunkSource().getChunkNow(pos.x, pos.z) != null
                    && level.areEntitiesLoaded(pos.toLong()))) continue;
            int granted = reserve(current, limit);
            issue(level.getChunkSource(), pos, now);
            release(Math.max(0, granted - CHUNK_COST));
            urgentStreak = start ? 0 : Math.min(3, urgentStreak + 1);
            remaining--;
            allowance--;
        }
        return allowance;
    }

    // 恢复后给传送和玩家视距票留出接管时间。该票自行到期，不占后续批次的并发窗口。
    void handoff(ServerChunkCache chunks, ChunkPos pos) {
        tickets.remove(pos);
        chunks.addRegionTicket(PREPARE, pos, 0, pos);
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
