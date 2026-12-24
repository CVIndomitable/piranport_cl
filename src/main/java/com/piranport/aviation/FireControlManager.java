package com.piranport.aviation;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 服务端火控状态 — 管理玩家→锁定目标的映射。
 *
 * <p><b>线程模型</b>: 服务端主线程访问为主，使用 ConcurrentHashMap / CopyOnWriteArrayList
 * 防御服务器关闭时并发清理导致的竞态条件。
 * <p><b>生命周期</b>: 玩家登出时通过 {@link #clearTargets(UUID)} 清理，
 * 服务端关闭时通过 {@link #clearAll()} 清理。
 * <p><b>容量限制</b>: 每个玩家最多 {@value #MAX_TARGETS} 个目标。
 */
public class FireControlManager {

    private static final Map<UUID, List<UUID>> LOCKED_TARGETS = new ConcurrentHashMap<>();
    private static final int MAX_TARGETS = 4;

    private FireControlManager() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * 蹲下+鼠标中键触发：替换整个目标列表为准心所指单目标。
     * 自动火控不应调用此方法，而应使用 {@link #addTarget} 保留玩家手动积累的目标列表。
     */
    public static void lock(UUID playerUUID, UUID targetUUID) {
        List<UUID> list = new CopyOnWriteArrayList<>();
        list.add(targetUUID);
        LOCKED_TARGETS.put(playerUUID, list);
        com.piranport.debug.PiranPortDebug.event(
                "FireControl LOCK | player={} target={}", playerUUID, targetUUID);
    }

    /** Append a target (up to MAX_TARGETS). Does nothing if already in list. */
    public static void addTarget(UUID playerUUID, UUID targetUUID) {
        List<UUID> list = LOCKED_TARGETS.computeIfAbsent(playerUUID, k -> new CopyOnWriteArrayList<>());
        if (!list.contains(targetUUID) && list.size() < MAX_TARGETS) {
            list.add(targetUUID);
            com.piranport.debug.PiranPortDebug.event(
                    "FireControl ADD | player={} target={} total={}", playerUUID, targetUUID, list.size());
        }
    }

    /** Remove all locked targets for this player. */
    public static void clearTargets(UUID playerUUID) {
        LOCKED_TARGETS.remove(playerUUID);
        com.piranport.debug.PiranPortDebug.event("FireControl CANCEL | player={}", playerUUID);
    }

    /** Remove specific dead target UUIDs. Only fully clears if no targets remain. */
    public static boolean removeDeadTargets(UUID playerUUID, java.util.function.Predicate<UUID> isDead) {
        List<UUID> list = LOCKED_TARGETS.get(playerUUID);
        if (list == null) return false;
        // 批量收集再移除，避免 CopyOnWriteArrayList.removeIf 在每次删除时复制整个数组
        List<UUID> toRemove = new java.util.ArrayList<>();
        for (UUID uuid : list) {
            if (isDead.test(uuid)) toRemove.add(uuid);
        }
        if (toRemove.isEmpty()) return false;
        list.removeAll(toRemove);
        if (list.isEmpty()) {
            LOCKED_TARGETS.remove(playerUUID);
        }
        return true;
    }

    /** Returns an unmodifiable snapshot of the player's locked targets. */
    public static List<UUID> getTargets(UUID playerUUID) {
        List<UUID> list = LOCKED_TARGETS.get(playerUUID);
        return list == null ? List.of() : List.copyOf(list);
    }

    /**
     * 该目标是否被玩家手动/火控锁定。
     * <p>供 {@code FriendlyFireHelper} 做「手动锁定优先」判断：玩家明确锁定的目标
     * 即使属于内部防呆范围（自己的飞机/女仆等）也允许命中。这里直接查列表，
     * 不复制快照，因为命中判定会在弹体逐目标检测里频繁调用。</p>
     */
    public static boolean isLocked(UUID playerUUID, UUID targetUUID) {
        if (playerUUID == null || targetUUID == null) return false;
        List<UUID> list = LOCKED_TARGETS.get(playerUUID);
        return list != null && list.contains(targetUUID);
    }

    /** 集火与远洋破袭共用列表首位，追加锁定不扩大压制范围。 */
    public static boolean isPrimaryTarget(UUID player, UUID target) {
        List<UUID> targets = LOCKED_TARGETS.get(player);
        return targets != null && !targets.isEmpty() && targets.getFirst().equals(target);
    }

    /** Remove all state (call on server stop / world unload). */
    public static void clearAll() {
        LOCKED_TARGETS.clear();
    }
}
