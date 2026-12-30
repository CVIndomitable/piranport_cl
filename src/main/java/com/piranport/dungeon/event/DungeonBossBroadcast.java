package com.piranport.dungeon.event;

import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.network.DungeonBossOverlayPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 《副本/00》Boss 触发全实例通报：标题 + 音效 + 节点名，不新增 HUD；
 * Boss 生成后铭牌/分段血条（复用 {@link DungeonBossOverlayPayload}）对实例内全员同步，
 * 而不只是触发节点的玩家。
 */
public final class DungeonBossBroadcast {
    private DungeonBossBroadcast() {}

    /**
     * 单个 Boss 铭牌的追踪状态。
     *
     * <p>{@code recipients} 记录最近一次收到铭牌的玩家：实例被清理（通关后）时实例已经不存在，
     * 没法再按“实例内玩家”取接收者，必须靠这份记录把 visible=false 补发出去，否则客户端会
     * 一直挂着最后一次收到的血条。</p>
     */
    private static final class TrackedBoss {
        UUID bossUuid;
        final java.util.Map<UUID, String> partners = new java.util.LinkedHashMap<>();
        final String nodeId;
        String shipType;
        final java.util.Set<UUID> recipients = new java.util.HashSet<>();
        /** 实体暂时取不到（区块卸载）的连续 tick 数，超过阈值就当作已消失收起。 */
        int staleTicks;

        TrackedBoss(UUID bossUuid, String nodeId, String shipType) {
            this.bossUuid = bossUuid;
            this.nodeId = nodeId;
            this.shipType = shipType;
        }
    }

    /** 区块卸载时最多容忍 10 秒（200 tick）取不到实体，之后强制收起避免血条永久残留。 */
    private static final int MAX_STALE_TICKS = 200;

    private static DungeonBossOverlayPayload hiddenPayload() {
        return new DungeonBossOverlayPayload("", "", "", 0, 0f, 1f, false, false);
    }

    /** 向所有看过这块铭牌的玩家补发隐藏包。实例已不存在时也能定位接收者。 */
    private static void hideFor(MinecraftServer server, TrackedBoss tracked) {
        DungeonBossOverlayPayload payload = hiddenPayload();
        for (UUID id : tracked.recipients) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) PacketDistributor.sendToPlayer(player, payload);
        }
        tracked.recipients.clear();
    }

    // 分流后各节点独立登记。客户端共用一个铭牌槽，仍按《副本/22》优先对全实例通报首领。
    private record Key(UUID instance, String node) {}
    private static final Map<Key, TrackedBoss> BOSSES = new java.util.LinkedHashMap<>();

    /** Boss 节点激活瞬间：对实例内所有在场玩家发标题 + 音效 + 节点名。 */
    public static void announceBossNode(MinecraftServer server, DungeonInstance instance, NodeData node) {
        var stage = DungeonRegistry.INSTANCE.stageFor(instance);
        String stageName = stage == null ? instance.getStageId() : stage.displayName();
        Component title = Component.translatable("dungeon.piranportr.boss_alert.title");
        Component subtitle = Component.translatable("dungeon.piranportr.boss_alert.subtitle",
                stageName, node.nodeId());
        DungeonInstanceManager mgr = DungeonInstanceManager.get(server.overworld());
        for (ServerPlayer player : mgr.getPresentPlayers(instance, server)) {
            player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
            player.connection.send(new ClientboundSetTitleTextPacket(title));
            player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
            player.sendSystemMessage(Component.translatable("dungeon.piranportr.boss_alert.chat",
                    stageName, node.nodeId()));
            player.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 1.0f, 1.0f);
        }
    }

    /** NodeBattleField 生成 Boss 节点敌人后登记旗舰，供铭牌同步。 */
    public static void trackBoss(DungeonInstance instance, NodeData node, List<Entity> spawned, String flagshipEntityId) {
        if (node.type() != NodeData.NodeType.BOSS) return;
        for (Entity e : spawned) {
            if (e instanceof LivingEntity && e.getTags().contains("dungeon_flagship")) {
                String shipType = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                        .getKey(e.getType()).getPath().replace('_', ' ');
                Key key = new Key(instance.getInstanceId(), node.nodeId());
                TrackedBoss current = BOSSES.get(key);
                if (current == null) {
                    BOSSES.put(key, new TrackedBoss(e.getUUID(), node.nodeId(), shipType));
                } else if (!current.bossUuid.equals(e.getUUID())) {
                    current.partners.put(e.getUUID(), shipType);
                }
            }
        }
    }

    /** 护航节点刷出运输船后登记：血量同样以 Boss 条显示给实例内全员。 */
    public static void trackEscort(DungeonInstance instance, Entity transport, String nodeId) {
        String shipType = transport.getType().getDescription().getString();
        BOSSES.put(new Key(instance.getInstanceId(), nodeId), new TrackedBoss(transport.getUUID(), nodeId, shipType));
    }

    /** 每 5 tick 推一次铭牌；Boss 死亡/消失后推一次 visible=false 收起。 */
    public static void tick(ServerLevel dungeonLevel) {
        if (BOSSES.isEmpty()) return;
        MinecraftServer server = dungeonLevel.getServer();
        DungeonInstanceManager mgr = DungeonInstanceManager.get(dungeonLevel);
        var overlays = new HashMap<UUID, DungeonBossOverlayPayload>();
        var selected = new HashMap<UUID, TrackedBoss>();
        Iterator<Map.Entry<Key, TrackedBoss>> it = BOSSES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Key, TrackedBoss> entry = it.next();
            DungeonInstance instance = mgr.getInstance(entry.getKey().instance());
            TrackedBoss tracked = entry.getValue();
            if (instance == null || instance.getState() == DungeonInstance.State.CLEANUP
                    || !instance.leased(tracked.nodeId)) {
                // 实例已结束：实例对象没了，只能按接收者记录补发隐藏，否则客户端血条永久残留。
                hideFor(server, tracked);
                it.remove();
                continue;
            }
            if (instance.pooled() && !instance.running(tracked.nodeId)) {
                hideFor(server, tracked);
                continue;
            }
            Entity boss = dungeonLevel.getEntity(tracked.bossUuid);
            boolean nodeCleared = instance.getClearedNodes().contains(tracked.nodeId);
            // 现有 HUD 只有一个铭牌槽。首位阵亡后立即转到仍在场的另一位。
            if (!nodeCleared && (boss == null || !boss.isAlive())) {
                for (var partner : java.util.List.copyOf(tracked.partners.entrySet())) {
                    Entity other = dungeonLevel.getEntity(partner.getKey());
                    if (other == null || !other.isAlive()) continue;
                    tracked.partners.put(tracked.bossUuid, tracked.shipType);
                    tracked.bossUuid = partner.getKey();
                    tracked.shipType = partner.getValue();
                    tracked.partners.remove(tracked.bossUuid);
                    boss = other;
                    break;
                }
            }
            if (boss == null && !nodeCleared) {
                // 区块卸载导致暂时取不到实体：先保持客户端现状，但超过阈值必须收起，
                // 否则 Boss 被移除而节点又没标记清空时，旧血条会一直挂着。
                if (++tracked.staleTicks > MAX_STALE_TICKS) {
                    hideFor(server, tracked);
                    it.remove();
                }
                continue;
            }
            tracked.staleTicks = 0;
            boolean alive = boss instanceof LivingEntity living && living.isAlive();
            float health = alive ? Math.max(0f, ((LivingEntity) boss).getHealth()) : 0f;
            float maxHealth = alive ? Math.max(1f, ((LivingEntity) boss).getMaxHealth()) : 1f;
            int segment = alive ? Math.max(0, Math.min(4, (int) Math.ceil(health / maxHealth * 4.0f))) : 0;
            String name = alive ? boss.getDisplayName().getString() : "";
            var stage = DungeonRegistry.INSTANCE.stageFor(instance);
            DungeonBossOverlayPayload payload = new DungeonBossOverlayPayload(name, tracked.shipType,
                    stage == null ? "" : stage.chapter(), segment, health, maxHealth, alive, false);

            if (!alive || nodeCleared) {
                hideFor(server, tracked);
                it.remove();
                continue;
            }
            UUID id = instance.getInstanceId();
            boolean flagship = stage != null && stage.bossNodes().contains(tracked.nodeId);
            if (!selected.containsKey(id) || flagship) {
                selected.put(id, tracked);
                overlays.put(id, payload);
            }
        }
        // 先撤下旧铭牌再统一发本轮结果，避免旧节点的隐藏包覆盖刚恢复的目标。
        for (var entry : BOSSES.entrySet()) {
            if (entry.getValue() != selected.get(entry.getKey().instance())) hideFor(server, entry.getValue());
        }
        selected.forEach((id, tracked) -> {
            var players = mgr.getPresentPlayers(mgr.getInstance(id), server);
            java.util.Set<UUID> present = new java.util.HashSet<>();
            for (ServerPlayer player : players) {
                present.add(player.getUUID());
                PacketDistributor.sendToPlayer(player, overlays.get(id));
            }
            tracked.recipients.removeAll(present);
            hideFor(server, tracked);
            tracked.recipients.addAll(present);
        });
    }

    public static void clearSession() { BOSSES.clear(); }
}
