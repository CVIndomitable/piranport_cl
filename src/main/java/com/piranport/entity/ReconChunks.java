package com.piranport.entity;

import com.piranport.dungeon.instance.DungeonNodeBoundary;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** 侦察机自己的临时票。近处保持实体运行，外围只请求地形。 */
public final class ReconChunks {
    private static final TicketType<UUID> FLIGHT = TicketType.create("piranport_recon", UUID::compareTo, 120);
    private static final TicketType<UUID> VIEW = TicketType.create("piranport_recon_view", UUID::compareTo, 120);
    private static final LinkedHashSet<AircraftEntity> pending = new LinkedHashSet<>();
    private static UUID lastServed;
    private final Set<Long> flight = new HashSet<>();
    private final Set<Long> view = new HashSet<>();
    private final LinkedHashSet<Long> missing = new LinkedHashSet<>();
    private final Set<Long> desired = new LinkedHashSet<>();
    private ChunkTrackingView lastTracking;
    private long returnTarget;
    private int radius = -1;
    private long center = Long.MIN_VALUE;
    private long tile;
    private int heading = -1;
    private double speedFactor = 1;
    private int notice;
    private Vec3 unrestricted;

    Vec3 steeringVelocity(Vec3 actual) {
        return unrestricted == null ? actual : unrestricted;
    }

    // 同维度重叠范围共享只读扫描。只查 Status，主线程不等待磁盘，也不让探测触发地形生成。
    private record Location(ResourceKey<Level> dimension, long key) {}
    private record Scan(CompletableFuture<Boolean> result, int started) {}
    private static final Map<Location, Scan> scans = new HashMap<>();
    private static final int MAX_SCANS = 32;

    private static Scan scan(ServerLevel level, long key, int now) {
        CollectFields fields = new CollectFields(new FieldSelector(StringTag.TYPE, "Status"));
        var result = level.getChunkSource().chunkScanner().scanChunk(new ChunkPos(key), fields)
                .handle((ignored, error) -> error == null && fields.getResult() instanceof CompoundTag tag
                        && "minecraft:full".equals(tag.getString("Status")));
        return new Scan(result, now);
    }

    private int prefetch(ServerLevel level, int now, int scanBudget) {
        int checked = 0;
        for (long key : missing) {
            if (checked++ >= 4 || scans.size() >= MAX_SCANS || scanBudget == 0) break;
            if (level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key)) != null) continue;
            Location location = new Location(level.dimension(), key);
            if (scans.containsKey(location)) continue;
            scans.put(location, scan(level, key, now));
            scanBudget--;
        }
        return scanBudget;
    }

    public static boolean hasPending() { return !pending.isEmpty(); }

    public static void clear() {
        pending.clear();
        lastServed = null;
        scans.clear();
    }

    void notifyOwner(ServerPlayer owner, double factor, int tick) {
        int next = factor == 0 ? 2 : factor < 0.999 ? 1 : 0;
        if (next != 0 && (notice != next || tick % 30 == 0)) {
            owner.displayClientMessage(net.minecraft.network.chat.Component.translatable(next == 2
                    ? "message.piranportr.recon_wait" : "message.piranportr.recon_slow"), true);
        }
        notice = next;
    }


    private static void ticket(AircraftEntity craft, long key, boolean core, boolean add) {
        var chunks = ((ServerLevel) craft.level()).getChunkSource();
        var type = core ? FLIGHT : VIEW;
        var pos = new ChunkPos(key);
        if (add) chunks.addRegionTicket(type, pos, core ? 2 : 0, craft.getUUID());
        else chunks.removeRegionTicket(type, pos, core ? 2 : 0, craft.getUUID());
    }

    void update(AircraftEntity craft, ServerPlayer owner, boolean returning, Vec3 direction) {
        ServerLevel level = owner.serverLevel();
        if (level != craft.level()) {
            release(craft);
            return;
        }
        int range = returning ? 0 : Math.min(5, level.getServer().getPlayerList().getViewDistance());
        long current = craft.chunkPosition().toLong();
        long boundary = DungeonNodeBoundary.applies(level) ? DungeonNodeBoundary.playerTile(owner) : Long.MIN_VALUE;
        int facing = returning ? 0 : (int) Math.round(Math.atan2(direction.z, direction.x) * 4 / Math.PI);
        long target = returning ? returnTarget(craft, direction) : current;
        if (current != center || range != radius || boundary != tile || facing != heading || target != returnTarget) {
            returnTarget = target;
            center = current;
            radius = range;
            tile = boundary;
            heading = facing;
            rebuild(craft, direction);
        }
        // 玩家视距缩小或本体跨区块后，原版会卸载部分已发地形；仅补发仍在侦察范围内的差集。
        var tracking = owner.getChunkTrackingView();
        if (!returning && lastTracking != null && !tracking.equals(lastTracking)) {
            for (long key : desired) {
                int x = ChunkPos.getX(key), z = ChunkPos.getZ(key);
                if (lastTracking.contains(x, z) && !tracking.contains(x, z)) craft.reconPendingSend.add(key);
            }
        }
        lastTracking = tracking;
        if (craft.tickCount % 60 == 0) {
            for (long key : flight) ticket(craft, key, true, true);
            for (long key : view) ticket(craft, key, false, true);
        }
        if (!missing.isEmpty()) pending.add(craft);
    }

    // 返航只覆盖当前区块和实际航向前方一格区块距离内的矩形，最多四块。
    private static long returnTarget(AircraftEntity craft, Vec3 home) {
        Vec3 velocity = craft.getDeltaMovement();
        Vec3 forward = velocity.horizontalDistance() > 1e-6 ? velocity : home;
        double scale = Math.min(16, home.horizontalDistance()) / Math.max(1e-6, forward.horizontalDistance());
        return ChunkPos.asLong(BlockPos.containing(craft.position().add(forward.scale(scale))));
    }

    private void rebuild(AircraftEntity craft, Vec3 direction) {
        int cx = ChunkPos.getX(center), cz = ChunkPos.getZ(center);
        Set<Long> near = new LinkedHashSet<>();
        List<Long> outer = new ArrayList<>();
        int reach = radius == 0 ? 1 : radius;
        double length = direction.horizontalDistance();
        double dx = length > 0 ? direction.x / length : 0;
        double dz = length > 0 ? direction.z / length : 0;
        for (int x = -reach; x <= reach; x++) {
            for (int z = -reach; z <= reach; z++) {
                long key = ChunkPos.asLong(cx + x, cz + z);
                if (tile != Long.MIN_VALUE && DungeonNodeBoundary.tile(key) != tile) continue;
                if (radius == 0 && ((x != 0 && cx + x != ChunkPos.getX(returnTarget))
                        || (z != 0 && cz + z != ChunkPos.getZ(returnTarget)))) continue;
                if (Math.abs(x) <= 1 && Math.abs(z) <= 1) near.add(key);
                else if (radius > 0) outer.add(key);
            }
        }
        var priority = Comparator.<Long>comparingDouble(key -> {
            int x = ChunkPos.getX(key) - cx, z = ChunkPos.getZ(key) - cz;
            return x * x + z * z - 2 * (x * dx + z * dz);
        });
        outer.sort(priority);
        desired.clear();
        near.stream().sorted(priority).forEachOrdered(desired::add);
        desired.addAll(outer);
        if (radius == 0) craft.reconPendingSend.clear();
        else {
            var previous = new HashSet<>(craft.reconPendingSend);
            craft.reconPendingSend.clear();
            for (long key : desired) {
                if (previous.contains(key) || (!flight.contains(key) && !view.contains(key))) {
                    craft.reconPendingSend.add(key);
                }
            }
        }
        // 先保住当前位置，再释放旧票，防止跨区块时飞机失去实体刻。
        if (near.contains(center) && flight.add(center)) ticket(craft, center, true, true);
        for (long key : flight) if (!near.contains(key)) ticket(craft, key, true, false);
        flight.retainAll(near);
        for (long key : view) if (!desired.contains(key) || near.contains(key)) ticket(craft, key, false, false);
        view.retainAll(desired);
        view.removeAll(near);
        missing.clear();
        missing.addAll(desired);
        missing.removeAll(flight);
        missing.removeAll(view);
    }

    /** 每轮每架最多一个申请，下一刻从上次获配者之后继续。 */
    public static void dispatch(int allowance) {
        if (pending.isEmpty()) {
            if (!scans.isEmpty()) scans.clear();
            return;
        }
        int now = pending.getFirst().level().getServer().getTickCount();
        scans.entrySet().removeIf(entry -> now - entry.getValue().started() > 40);
        int scanBudget = 4;
        boolean generated = false;
        var queue = new ArrayDeque<>(pending);
        pending.clear();
        int count = queue.size();
        for (int i = 0; i < count; i++) {
            var previous = queue.removeFirst();
            queue.addLast(previous);
            if (previous.getUUID().equals(lastServed)) break;
        }
        // 每四刻保留一次纯轮转机会，持续返航也不能让其他玩家一直等候。
        if (now % 4 != 0) {
            for (int i = 0; i < count; i++) {
                var first = queue.getFirst();
                if (first.reconChunks != null && first.reconChunks.radius == 0) break;
                queue.addLast(queue.removeFirst());
            }
        }
        while (allowance > 0 && !queue.isEmpty()) {
            var craft = queue.removeFirst();
            var state = craft.reconChunks;
            if (craft.isRemoved() || state == null || state.missing.isEmpty()) continue;
            long key = state.missing.getFirst();
            ServerLevel level = (ServerLevel) craft.level();
            if (state.radius > 0 && level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key)) == null) {
                scanBudget = state.prefetch(level, now, scanBudget);
                Scan check = scans.get(new Location(level.dimension(), key));
                if (check != null && !check.result().isDone() && now - check.started() < 3) continue;
                if (check == null || !check.result().getNow(false)) {
                    if (generated) continue;
                    generated = true;
                }
            }
            state.missing.removeFirst();
            boolean core = Math.abs(ChunkPos.getX(key) - ChunkPos.getX(state.center)) <= 1
                    && Math.abs(ChunkPos.getZ(key) - ChunkPos.getZ(state.center)) <= 1;
            ticket(craft, key, core, true);
            (core ? state.flight : state.view).add(key);
            lastServed = craft.getUUID();
            allowance--;
            if (!state.missing.isEmpty()) queue.addLast(craft);
        }
    }

    void release(AircraftEntity craft) {
        pending.remove(craft);
        for (long key : flight) ticket(craft, key, true, false);
        for (long key : view) ticket(craft, key, false, false);
        flight.clear();
        view.clear();
        missing.clear();
        desired.clear();
        lastTracking = null;
        craft.reconPendingSend.clear();
        radius = -1;
        speedFactor = 1;
    }

    /** 沿实际航向逐个检查穿越的区块边界，斜飞也不能跳过短暂穿越的区块。 */
    double limit(AircraftEntity craft, Vec3 velocity) {
        ServerLevel level = (ServerLevel) craft.level();
        double speed = velocity.horizontalDistance();
        // 保留未限速的惯性基准，避免上一刻的减速系数在下一刻重复相乘。
        unrestricted = velocity;
        if (speed < 1e-6) return 1;
        int x = craft.getBlockX() >> 4, z = craft.getBlockZ() >> 4;
        double dx = velocity.x / speed, dz = velocity.z / speed;
        int sx = dx > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        double tx = dx == 0 ? Double.POSITIVE_INFINITY : ((x + (sx > 0 ? 1 : 0)) * 16 - craft.getX()) / dx;
        double tz = dz == 0 ? Double.POSITIVE_INFINITY : ((z + (sz > 0 ? 1 : 0)) * 16 - craft.getZ()) / dz;
        double target = 1;
        double lookahead = Math.min(64, Math.max(16, (radius - 1) * 16));
        while (Math.min(tx, tz) <= Math.max(speed, lookahead)) {
            double distance = Math.min(tx, tz);
            if (tx == distance) { x += sx; tx += 16 / Math.abs(dx); }
            if (tz == distance) { z += sz; tz += 16 / Math.abs(dz); }
            long key = ChunkPos.asLong(x, z);
            if (tile != Long.MIN_VALUE && DungeonNodeBoundary.tile(key) != tile) {
                // 固定关卡边界属于玩法限制，不能用它抵扣燃油。
                if (distance <= speed) {
                    craft.setDeltaMovement(0, velocity.y, 0);
                    unrestricted = null;
                    craft.lastHorizontalDir = null;
                }
                speedFactor = 1;
                return 1;
            }
            // 转弯时下一个实际穿越的区块可能与上一刻预测不同，优先补入返航范围。
            if (radius == 0 && distance <= speed && !desired.contains(key)) {
                returnTarget = key;
                rebuild(craft, velocity);
                if (!missing.isEmpty()) pending.add(craft);
            }
            if (level.getChunkSource().getChunkNow(x, z) == null || (distance <= speed
                    && !level.isPositionEntityTicking(new BlockPos(x << 4, craft.getBlockY(), z << 4)))) {
                target = Math.clamp((distance - 1) / lookahead, 0, 1);
                target = Math.min(target, Math.max(0, distance - 0.1) / speed);
                break;
            }
        }
        // 每刻最多恢复十个百分点，消除浮点累加造成的末刻残差。
        speedFactor = Math.min(target, speedFactor + 0.1);
        if (target == 1 && 1 - speedFactor < 1e-9) speedFactor = 1;
        if (speedFactor < 1) craft.setDeltaMovement(velocity.scale(speedFactor));
        if (speedFactor == 0) {
            craft.lastHorizontalDir = null;
            unrestricted = Vec3.ZERO;
        }
        return speedFactor;
    }
}
