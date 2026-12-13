package com.piranport.entity;

import com.piranport.dungeon.instance.DungeonNodeBoundary;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 侦察机自己的临时票。近处保持实体运行，外围只请求地形。 */
public final class ReconChunks {
    private static final TicketType<UUID> FLIGHT = TicketType.create("piranport_recon", UUID::compareTo, 120);
    private static final TicketType<UUID> VIEW = TicketType.create("piranport_recon_view", UUID::compareTo, 120);
    private static final LinkedHashSet<AircraftEntity> pending = new LinkedHashSet<>();
    private static UUID lastServed;
    private final Set<Long> flight = new HashSet<>();
    private final Set<Long> view = new HashSet<>();
    private final LinkedHashSet<Long> missing = new LinkedHashSet<>();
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

    public static boolean hasPending() { return !pending.isEmpty(); }

    public static void clear() {
        pending.clear();
        lastServed = null;
    }

    void notifyOwner(ServerPlayer owner, double factor, int tick) {
        int next = factor == 0 ? 2 : factor < 0.999 ? 1 : 0;
        if (next != 0 && (notice != next || tick % 30 == 0)) {
            owner.displayClientMessage(net.minecraft.network.chat.Component.translatable(next == 2
                    ? "message.piranport.recon_wait" : "message.piranport.recon_slow"), true);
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
        if (current != center || range != radius || boundary != tile || facing != heading) {
            center = current;
            radius = range;
            tile = boundary;
            heading = facing;
            rebuild(craft, direction);
        }
        if (craft.tickCount % 60 == 0) {
            for (long key : flight) ticket(craft, key, true, true);
            for (long key : view) ticket(craft, key, false, true);
        }
        if (!missing.isEmpty()) pending.add(craft);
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
                if (Math.abs(x) <= 1 && Math.abs(z) <= 1) near.add(key);
                else if (radius > 0) outer.add(key);
            }
        }
        var priority = Comparator.<Long>comparingDouble(key -> {
            int x = ChunkPos.getX(key) - cx, z = ChunkPos.getZ(key) - cz;
            return x * x + z * z - 2 * (x * dx + z * dz);
        });
        outer.sort(priority);
        Set<Long> desired = new LinkedHashSet<>();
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
        if (pending.isEmpty()) return;
        var queue = new ArrayDeque<>(pending);
        pending.clear();
        int count = queue.size();
        for (int i = 0; i < count; i++) {
            var previous = queue.removeFirst();
            queue.addLast(previous);
            if (previous.getUUID().equals(lastServed)) break;
        }
        while (allowance > 0 && !queue.isEmpty()) {
            var craft = queue.removeFirst();
            var state = craft.reconChunks;
            if (craft.isRemoved() || state == null || state.missing.isEmpty()) continue;
            long key = state.missing.removeFirst();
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
        if (speed < 1e-6) {
            speedFactor = 1;
            return 1;
        }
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
            if (level.getChunkSource().getChunkNow(x, z) == null || (distance <= speed
                    && !level.isPositionEntityTicking(new BlockPos(x << 4, craft.getBlockY(), z << 4)))) {
                target = Math.clamp((distance - 1) / lookahead, 0, 1);
                target = Math.min(target, Math.max(0, distance - 0.1) / speed);
                break;
            }
        }
        speedFactor = Math.min(target, speedFactor + 0.1);
        if (speedFactor < 1) craft.setDeltaMovement(velocity.scale(speedFactor));
        if (speedFactor == 0) {
            craft.lastHorizontalDir = null;
            unrestricted = Vec3.ZERO;
        }
        return speedFactor;
    }
}
