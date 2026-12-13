package com.piranport.dungeon.event;

import com.piranport.advancement.ModAdvancements;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.network.NodeClearedToastPayload;
import com.piranport.dungeon.saved.DungeonSavedData;
import com.piranport.dungeon.saved.DungeonSettlementData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 节点通关时生成逐人份额的竹筏，最终战另结算关卡奖励。
 */
public final class DungeonSettlementService {
    private DungeonSettlementService() {}

    public static boolean isCounting(DungeonInstance i, String n) {
        return i != null && n != null && i.getState() == DungeonInstance.State.ACTIVE
                && i.hasEnteredNode(n) && !i.getClearedNodes().contains(n);
    }

    public static void tickActiveNode(ServerLevel l, DungeonInstance i) {
        if (isCounting(i, i.getCurrentNode())) {
            DungeonSettlementData.get(l).tick(i.getInstanceId(), i.getCurrentNode());
        }
    }

    public static void recordKill(ServerLevel l, DungeonInstance i, String n, UUID e) {
        if (e != null && isCounting(i, n)) {
            DungeonSettlementData.get(l).recordKill(i.getInstanceId(), n, e);
        }
    }

    static void captureStartingFollowers(ServerLevel level, DungeonInstance instance, NodeData node) {
        long tile = com.piranport.dungeon.instance.DungeonNodeBoundary.tile(instance.getNodeSpawnPos(node.nodeId()));
        var ids = level.getEntities(com.piranport.registry.ModEntityTypes.SHIP_GIRL.get(), follower ->
                follower.isAlive() && follower.isRaisedFollower() && instance.getInstanceId().equals(follower.getFollowerInstance())
                        && com.piranport.dungeon.instance.DungeonNodeBoundary.tile(follower.blockPosition()) == tile)
                .stream().map(com.piranport.npc.shipgirl.ShipGirlEntity::getUUID).toList();
        DungeonSettlementData.get(level).captureFollowers(instance.getInstanceId(), node.nodeId(), ids);
    }

    public static boolean settleNode(ServerLevel l, DungeonInstance i, StageData s, NodeData n,
                                     boolean completes, BlockPos exitAnchor) {
        DungeonSettlementData d = DungeonSettlementData.get(l);
        if (!i.getClearedNodes().contains(n.nodeId())
                || !d.claimSettlement(i.getInstanceId(), n.nodeId())) {
            return false;
        }
        DungeonInstanceManager m = DungeonInstanceManager.get(l);
        DungeonSavedData first = DungeonSavedData.get(l);

        DungeonRewardRaft.spawn(l, i, s, n, exitAnchor);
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
        long tile = com.piranport.dungeon.instance.DungeonNodeBoundary.tile(i.getNodeSpawnPos(n.nodeId()));
        for (var girl : l.getEntities(com.piranport.registry.ModEntityTypes.SHIP_GIRL.get(), follower ->
                follower.isAlive() && follower.isRaisedFollower() && i.getInstanceId().equals(follower.getFollowerInstance())
                        && com.piranport.dungeon.instance.DungeonNodeBoundary.tile(follower.blockPosition()) == tile)) {
            if (com.piranport.npc.follower.DungeonFollowerManager.isHeavilyDamaged(girl)) continue;
            if (d.startedWithFollower(i.getInstanceId(), n.nodeId(), girl.getUUID())) {
                girl.awardGrowthExperience(followerXp);
            }
            if (completes) girl.addGrowthRapport(0.1);
        }
        for (UUID id : i.getPlayerUuids()) {
            ServerPlayer p = l.getServer().getPlayerList().getPlayer(id);
            if (p == null || !p.isAlive() || p.isSpectator()
                    || m.getInstanceForPlayer(p) != i) {
                continue;
            }

            boolean firstClear = false;
            if (completes) {
                // 关卡奖励只给通关瞬间位于最终战节点内的成员。
                if (FirstClearRules.eligible(i, id)) {
                    firstClear = !first.hasFirstCleared(s.stageId(), id);
                    if (firstClear) first.markFirstCleared(s.stageId(), id);
                    ModAdvancements.award(p, "dungeon/first_clear");
                    MainlineRewardService.grant(p, s, new ArrayList<>());
                }
            }

            PacketDistributor.sendToPlayer(p, new NodeClearedToastPayload(
                    s.displayName(), n.label(), firstClear));
        }
        return true;
    }
}
