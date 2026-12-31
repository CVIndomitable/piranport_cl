package com.piranport.dungeon.event;

import static com.piranport.config.ModEquipmentConfig.FOLLOWERS_ENABLED;

import com.piranport.advancement.ModAdvancements;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.network.NodeClearedToastPayload;
import com.piranport.dungeon.saved.DungeonSavedData;
import com.piranport.dungeon.saved.DungeonSettlementData;
import com.piranport.registry.DungeonKeyItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

/**
 * 节点物品汇入关卡唯一竹筏，个人通关资格单独判定。
 */
public final class DungeonSettlementService {
    private DungeonSettlementService() {}

    public static boolean isCounting(DungeonInstance i, String n) {
        return i != null && n != null && i.getState() == DungeonInstance.State.ACTIVE
                && i.hasEnteredNode(n) && !i.getClearedNodes().contains(n);
    }

    public static void tickActiveNode(ServerLevel l, DungeonInstance i) {
        if (i.pooled()) {
            for (String node : i.getEnteredNodes()) {
                if (i.running(node) && isCounting(i, node)) DungeonSettlementData.get(l).tick(i.getInstanceId(), node);
            }
        } else if (isCounting(i, i.getCurrentNode())) {
            DungeonSettlementData.get(l).tick(i.getInstanceId(), i.getCurrentNode());
        }
    }

    public static void recordKill(ServerLevel l, DungeonInstance i, String n, UUID e) {
        if (e != null && isCounting(i, n)) {
            DungeonSettlementData.get(l).recordKill(i.getInstanceId(), n, e);
        }
    }

    static void captureStartingFollowers(ServerLevel level, DungeonInstance instance, NodeData node) {
        if (!FOLLOWERS_ENABLED.get()) return;
        long tile = com.piranport.dungeon.instance.DungeonNodeBoundary.tile(instance.getNodeSpawnPos(node.nodeId()));
        var ids = level.getEntities(com.piranport.registry.ModEntityTypes.SHIP_GIRL.get(), follower ->
                follower.isAlive() && follower.isRaisedFollower() && instance.getInstanceId().equals(follower.getFollowerInstance())
                        && com.piranport.dungeon.instance.DungeonNodeBoundary.tile(follower.blockPosition()) == tile)
                .stream().map(com.piranport.npc.shipgirl.ShipGirlEntity::getUUID).toList();
        DungeonSettlementData.get(level).captureFollowers(instance.getInstanceId(), node.nodeId(), ids);
    }

    public enum SettlementResult { NOT_CLEARED, ALREADY_SETTLED, SETTLED }

    public static SettlementResult settleNode(ServerLevel l, DungeonInstance i, StageData s, NodeData n,
                                     boolean completes, BlockPos exitAnchor) {
        DungeonSettlementData d = DungeonSettlementData.get(l);
        if (!i.getClearedNodes().contains(n.nodeId())) return SettlementResult.NOT_CLEARED;
        if (!d.claimSettlement(i.getInstanceId(), n.nodeId())) {
            return SettlementResult.ALREADY_SETTLED;
        }
        DungeonInstanceManager m = DungeonInstanceManager.get(l);
        DungeonSavedData first = DungeonSavedData.get(l);

        DungeonRewardRaft.settle(l, i, s, n, exitAnchor, completes);
        long tile = com.piranport.dungeon.instance.DungeonNodeBoundary.tile(i.getNodeSpawnPos(n.nodeId()));
        if (FOLLOWERS_ENABLED.get()) settleFollowers(l, i, s, n, d, tile);
        // 拾取者与最终战参与者可以是不同玩家。
        for (ServerPlayer p : m.getPresentPlayers(i, l.getServer())) {
            if (!p.isAlive() || p.isSpectator()) continue;
            if (completes) p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("dungeon.piranportr.raft.ready"));
            UUID id = p.getUUID();
            boolean firstClear = false;
            if (participated(completes, tile, com.piranport.dungeon.instance.DungeonNodeBoundary.tile(p.blockPosition()))) {
                firstClear = !first.hasFirstCleared(s.stageId(), id);
                if (firstClear) first.markFirstCleared(s.stageId(), id);
                ModAdvancements.award(p, "dungeon/first_clear");
                // 沿用个人最终战资格，不看谁领走了共享竹筏，也不把活动关当成主线。
                if (DungeonKeyItems.ALL_STAGES.contains(s.stageId())) {
                    ModAdvancements.awardGuide(p, "stage/" + s.stageId());
                }
            }

            PacketDistributor.sendToPlayer(p, new NodeClearedToastPayload(
                    s.displayName(), n.label(), firstClear));
        }
        return SettlementResult.SETTLED;
    }

    private static void settleFollowers(ServerLevel l, DungeonInstance i, StageData s, NodeData n,
                                        DungeonSettlementData d, long tile) {
        int followerXp = switch (s.stageId()) {
            case "goldencatcat" -> 200;
            default -> {
                String[] number = s.stageId().split("-");
                if (number.length != 2 || !s.stageId().matches("[1-7]-[1-5]")) yield 0;
                int chapter = Integer.parseInt(number[0]);
                int stage = Integer.parseInt(number[1]);
                yield 30 + 10 * (chapter - 1) + (chapter >= 6 ? 5 : 0) + 5 * (stage - 1);
            }
        };
        for (var girl : l.getEntities(com.piranport.registry.ModEntityTypes.SHIP_GIRL.get(), follower ->
                follower.isAlive() && follower.isRaisedFollower() && i.getInstanceId().equals(follower.getFollowerInstance())
                        && com.piranport.dungeon.instance.DungeonNodeBoundary.tile(follower.blockPosition()) == tile)) {
            if (com.piranport.npc.follower.DungeonFollowerManager.isHeavilyDamaged(girl)) continue;
            if (d.startedWithFollower(i.getInstanceId(), n.nodeId(), girl.getUUID())) {
                girl.awardGrowthExperience(followerXp);
                girl.addGrowthRapport(0.1);
            }
        }
    }

    static boolean participated(boolean completes, long finalTile, long playerTile) {
        return completes && finalTile == playerTile;
    }
}
