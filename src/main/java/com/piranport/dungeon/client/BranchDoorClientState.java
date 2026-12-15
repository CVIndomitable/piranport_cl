package com.piranport.dungeon.client;

import com.piranport.dungeon.data.BranchRule;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.entity.DungeonPortalEntity;
import com.piranport.dungeon.event.BranchDoors;
import com.piranport.dungeon.network.ClientDungeonData;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 本地玩家的分歧门快照缓存，按（实例，来源节点）分组。
 *
 * <p>快照是每个玩家私有的：别人的门在本地显示为“无状态”，不会套用本人的亮灭。
 * 只在主线程读写（网络包经 enqueueWork 入队、渲染在主线程），因此用普通 HashMap。</p>
 */
public final class BranchDoorClientState {
    private BranchDoorClientState() {}

    private static final Map<String, Map<String, BranchDoors.Door>> DOORS = new HashMap<>();

    static void clear() {
        DOORS.clear();
    }

    public static void put(UUID instanceId, String fromNode, List<BranchDoors.Door> doors) {
        Map<String, BranchDoors.Door> byTarget = new HashMap<>();
        for (BranchDoors.Door door : doors) byTarget.put(door.target(), door);
        DOORS.put(key(instanceId.toString(), fromNode), byTarget);
    }

    @Nullable
    public static BranchDoors.Door find(String instanceKey, String fromNode, String target) {
        Map<String, BranchDoors.Door> byTarget = DOORS.get(key(instanceKey, fromNode));
        return byTarget == null ? null : byTarget.get(target);
    }

    public static boolean isLit(DungeonPortalEntity portal) {
        var stage = ClientDungeonData.getStage(portal.getStageId());
        var source = stage == null ? null : stage.nodes().get(portal.getSourceNodeId());
        String target = portal.getTargetNodeId();
        return stateFor(source, target, find(portal.getInstanceKey(), portal.getSourceNodeId(), target))
                == BranchDoors.State.LIT;
    }

    /** 门面、光柱与粒子统一按个人快照显示。尚未掷骰时不提前暴露概率路线。 */
    static BranchDoors.State stateFor(@Nullable NodeData source, String target, @Nullable BranchDoors.Door door) {
        if (door != null) return door.state();
        if (target.isBlank()) return BranchDoors.State.LIT;
        // 实体会先于关卡信息到达。等同步完成，避免所有支路先闪亮半秒。
        if (source == null) return BranchDoors.State.HIDDEN;
        if (!source.hasBranches() || target.equals(source.branchDefault())) return BranchDoors.State.LIT;
        BranchDoors.State pending = BranchDoors.State.HIDDEN;
        for (BranchRule rule : source.branches()) {
            if (!target.equals(rule.to()) || rule.chance() != null) continue;
            if (!rule.hasAnyCondition()) return BranchDoors.State.LIT;
            pending = BranchDoors.State.DARK;
        }
        return pending;
    }

    private static String key(String instanceKey, String fromNode) {
        return instanceKey + "|" + fromNode;
    }
}
