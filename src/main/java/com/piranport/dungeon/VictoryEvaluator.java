package com.piranport.dungeon;

import static com.piranport.config.ModEquipmentConfig.FOLLOWERS_ENABLED;

import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.data.VictoryCondition;
import com.piranport.dungeon.escort.EscortRuntime;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.saved.DungeonObjectiveData;
import com.piranport.npc.shipgirl.ShipGirlEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/**
 * 关卡胜利条件评估器（业务判定）。
 * 依据：策划决策/副本/12-关卡多样化扩展枚举.md、§副本/06 过关判定多样化
 *
 * <p>2026-09-10 实现：8 种胜利条件（KILL_ALL / KILL_BOSS / SURVIVE / DEFEND_POINT /
 * COLLECT_ITEMS / ESCORT / PUZZLE / REACH_POINT / CAPTURE_FLAG）业务判定入口。
 * 业务参数来自 {@link StageData.VictoryObjectives}（关卡 JSON 顶层 victory_objectives 段）。</p>
 *
 * <p>策划已定稿的判定细则（2026-09-09）：</p>
 * <ul>
 *   <li>运输（REACH_POINT）：玩家到达指定位置后可以过关</li>
 *   <li>歼灭（KILL_ALL）：玩家全灭副本敌人后可以过关</li>
 *   <li>护航（ESCORT）：护航对象到达指定位置后可以过关</li>
 *   <li>夺旗（CAPTURE_FLAG）：占领进度达到 100% 或消灭本节点全部敌人后过关。</li>
 *   <li>存活（SURVIVE）：坚持 N 秒（秒数在 victory_objectives.survive_seconds）</li>
 *   <li>击破首领（KILL_BOSS）：由 DungeonEventHandler 的节点完成事件流处理</li>
 * </ul>
 *
 * <p>关卡脚本集成提示：</p>
 * <pre>
 *   if (VictoryEvaluator.checkSingle(level, instance, VictoryCondition.REACH_POINT)) {
 *       // 触发关卡完成逻辑
 *   }
 * </pre>
 */
public final class VictoryEvaluator {
    /** 《副本/12》夺旗：每 5 秒 +1%，即每 tick +0.01%。 */
    private static final double CAPTURE_GAIN_PER_TICK = 0.01;
    private static final double CAPTURE_HIT_PENALTY = 1.0;
    private static final double CAPTURE_DEATH_PENALTY = 25.0;
    private static final double CAPTURE_COMPLETE_PERCENT = 100.0;


    private VictoryEvaluator() {}

    /** 重载：保留旧 API（仅 instance 输入，缺业务字段 → 走 stage JSON 默认） */
    public static boolean check(DungeonInstance instance,
                                 Iterable<VictoryCondition> victoryConditions) {
        if (instance == null || victoryConditions == null) return false;
        for (VictoryCondition cond : victoryConditions) {
            if (checkSingle(null, instance, cond)) return true;
        }
        return false;
    }

    /** 单条件判定（推荐使用） */
    public static boolean checkSingle(ServerLevel level, DungeonInstance instance, VictoryCondition cond) {
        if (instance == null || cond == null) return false;
        StageData stage = com.piranport.dungeon.data.DungeonRegistry.INSTANCE.stageFor(instance);
        StageData.VictoryObjectives obj = (stage != null) ? stage.victoryObjectives() : StageData.VictoryObjectives.EMPTY;

        return switch (cond) {
            case KILL_ALL -> checkKillAll(level, instance, stage, obj);
            case KILL_BOSS -> stage != null && !stage.bossNodes().isEmpty()
                    && instance.getClearedNodes().containsAll(stage.bossNodes());
            case SURVIVE -> checkSurvive(level, instance, obj, instance.getCurrentNode());
            case ESCORT -> checkEscort(level, instance);
            case REACH_POINT -> checkReachPoint(level, instance, stage, obj, stage == null ? null : stage.startNode());
            case CAPTURE_FLAG -> checkCaptureFlag(level, instance, stage);
            case DEFEND_POINT, COLLECT_ITEMS, PUZZLE ->
                    // 业务判定由关卡脚本侧填充（决策 §副本/06：业务判定留待关卡脚本）
                    false;
        };
    }

    // ===== 业务判定 =====

    /**
     * KILL_ALL：关卡 JSON 配置 require_all_nodes_cleared=true 时，
     * 检查 instance 的 clearedNodes 覆盖所有 battle/boss 节点。
     * 若未配置，默认 false（关卡脚本侧自行判定）。
     */
    private static boolean checkKillAll(ServerLevel level, DungeonInstance instance, StageData stage,
                                        StageData.VictoryObjectives obj) {
        if (stage == null) return false;
        // 优先检查当前实例中仍存活的副本实体；节点已清空时允许使用持久化进度兜底。
        if (level != null) {
            String instanceTag = "dungeon_instance_" + instance.getInstanceId();
            for (String node : instance.getEnteredNodes()) {
                if (instance.leased(node) && !level.getEntitiesOfClass(LivingEntity.class, instance.nodeBox(level, node),
                        e -> e.isAlive() && e.getTags().contains(instanceTag)).isEmpty()) return false;
            }
        }
        if (!obj.requireAllNodesCleared()) return false;
        for (NodeData n : stage.nodes().values()) {
            if ((n.type() == NodeData.NodeType.BATTLE || n.type() == NodeData.NodeType.BOSS
                    || n.type() == NodeData.NodeType.DETOUR)
                    && !instance.getClearedNodes().contains(n.nodeId())) {
                return false;
            }
        }
        return true;
    }

    /** SURVIVE：坚持 N 秒（决策 §副本/06）。 */
    private static boolean checkSurvive(ServerLevel level, DungeonInstance instance, StageData.VictoryObjectives obj, String node) {
        if (level == null || obj.surviveSeconds() <= 0 || node == null) return false;
        return com.piranport.dungeon.saved.DungeonSettlementData.get(level)
                .elapsedMillis(instance.getInstanceId(), node) >= obj.surviveSeconds() * 1000L;
    }

    /** ESCORT：当前节点是护航节点，且它的运输船已抵达目标点。 */
    private static boolean checkEscort(ServerLevel level, DungeonInstance instance) {
        StageData stage = stageFor(instance);
        NodeData node = stage == null || instance.getCurrentNode() == null
                ? null : stage.nodes().get(instance.getCurrentNode());
        return level != null && node != null && node.escort() != null
                && EscortRuntime.hasArrived(level, instance, node);
    }

    /** 到达类节点的胜利判定：护航看运输船，迂回看玩家（与 checkReachPoint 同一抵达规则）。 */
    private static boolean arrivedAtTarget(ServerLevel level, DungeonInstance instance, NodeData node) {
        if (node.escort() != null) return EscortRuntime.hasArrived(level, instance, node);
        BlockPos target = node.detourTarget(instance.getNodeSpawnPos(node.nodeId()));
        return !level.getEntitiesOfClass(Player.class, new AABB(target).inflate(8.0),
                p -> isParticipant(p, instance) && inFlag(p, target, 8) && Math.abs(p.getY() - target.getY()) <= 2).isEmpty();
    }

    private static StageData stageFor(DungeonInstance instance) {
        return com.piranport.dungeon.data.DungeonRegistry.INSTANCE.stageFor(instance);
    }

    private static boolean isParticipant(Player player, DungeonInstance instance) {
        return player.isAlive() && !player.isSpectator()
                && instance.getPlayerUuids().contains(player.getUUID())
                && instance.isInsideUsableArea(player.blockPosition());
    }

    /** 推进当前节点的目标。夺旗进度在离开占领圈后保留。 */
    public static void tick(ServerLevel level, DungeonInstance instance) {
        if (instance.getState() != DungeonInstance.State.ACTIVE) return;
        StageData stage = stageFor(instance);
        if (stage == null) return;
        for (String id : java.util.List.copyOf(instance.getEnteredNodes())) {
            if (instance.getState() != DungeonInstance.State.ACTIVE) break;
            if (!instance.running(id) || instance.getClearedNodes().contains(id)) continue;
            if (!instance.pooled() && !id.equals(instance.getCurrentNode())) continue;
            tickNode(level, instance, stage, stage.nodes().get(id));
        }
    }

    private static void tickNode(ServerLevel level, DungeonInstance instance, StageData stage, NodeData current) {
        if (current != null && current.defense()) {
            EscortRuntime.defend(level, instance, current);
            return;
        }
        if (current != null && current.completesByArrival()) {
            // 护航与迂回的胜利只看到达目标点，不走关卡级条件。
            if (current.escort() != null) EscortRuntime.tickWaves(level, instance, current);
            if (arrivedAtTarget(level, instance, current)) {
                com.piranport.dungeon.block.PortalStructureHelper.buildPortalStructure(level,
                        instance.getNodeSpawnPos(current.nodeId()).offset(4, 0, 0),
                        instance.getInstanceId(), current.nodeId());
            }
            return;
        }
        if (current != null && current.flagRadius(stage) > 0) {
            tickCaptureFlag(level, instance, current.nodeId(), current.flagRadius(stage));
            if (DungeonObjectiveData.get(level).captureProgress(instance.getInstanceId(), current.nodeId()) >= CAPTURE_COMPLETE_PERCENT) {
                com.piranport.dungeon.block.PortalStructureHelper.buildPortalStructure(level,
                        instance.getNodeSpawnPos(current.nodeId()).offset(4, 0, 0),
                        instance.getInstanceId(), current.nodeId());
            }
            return;
        }
        if (current == null) return;
        for (VictoryCondition condition : stage.victoryConditions()) {
            boolean won = switch (condition) {
                case REACH_POINT -> checkReachPoint(level, instance, stage, stage.victoryObjectives(), current.nodeId());
                case SURVIVE -> checkSurvive(level, instance, stage.victoryObjectives(), current.nodeId());
                default -> false;
            };
            if (won) {
                com.piranport.dungeon.block.PortalStructureHelper.buildPortalStructure(level,
                        instance.getNodeSpawnPos(current.nodeId()).offset(4, 0, 0),
                        instance.getInstanceId(), current.nodeId());
                break;
            }
        }
    }

    /**
     * REACH_POINT：玩家到达节点坐标 + reach_point_offset 偏移位置。
     * 任意 instance 内玩家距离目标点 ≤ 4 格即视为抵达。
     */
    private static boolean checkReachPoint(ServerLevel level, DungeonInstance instance,
                                           StageData stage, StageData.VictoryObjectives obj, String node) {
        if (level == null || stage == null || !instance.leased(node) || obj.reachPointOffset() == null) return false;
        BlockPos center = instance.getNodeSpawnPos(node);
        BlockPos target = center.offset(
                obj.reachPointOffset()[0],
                obj.reachPointOffset()[1],
                obj.reachPointOffset()[2]);
        AABB box = new AABB(target).inflate(4.0);
        return !level.getEntitiesOfClass(Player.class, box, p -> isParticipant(p, instance)).isEmpty();
    }

    /** 每 tick 圈内每名玩家 +0.01%，即《副本/12》的每 5 秒 +1%；多人在圈内按人数叠加。 */
    private static void tickCaptureFlag(ServerLevel level, DungeonInstance instance, String id, int radius) {
        BlockPos center = instance.getNodeSpawnPos(id);
        AABB box = new AABB(center).inflate(radius);
        var players = level.getEntitiesOfClass(Player.class, box,
                p -> isParticipant(p, instance) && inFlag(p, center, radius));
        if (players.isEmpty()) return;
        var followers = FOLLOWERS_ENABLED.get() ? level.getEntitiesOfClass(ShipGirlEntity.class, box,
                girl -> girl.isAlive() && instance.getInstanceId().equals(girl.getFollowerInstance())
                        && inFlag(girl, center, radius)) : java.util.List.<ShipGirlEntity>of();
        // 随从只给在圈内的主人加速，每名随从按半名玩家计。
        long assisting = followers.stream().filter(girl -> players.stream()
                .anyMatch(player -> player.getUUID().equals(girl.getFollowerOwner()))).count();
        DungeonObjectiveData.get(level).addCaptureProgress(instance.getInstanceId(),
                id, (players.size() + assisting * 0.5) * CAPTURE_GAIN_PER_TICK);
    }

    /** 圈内玩家被深海炮弹、航弹或鱼雷击中：进度 −1%。 */
    public static void onFlagPlayerHit(ServerLevel level, DungeonInstance instance, ServerPlayer player) {
        penalizeFlag(level, instance, player, CAPTURE_HIT_PENALTY);
    }

    /** 圈内玩家死亡（随后回书台即退出副本）：进度 −25%。 */
    public static void onFlagPlayerDied(ServerLevel level, DungeonInstance instance, ServerPlayer player) {
        penalizeFlag(level, instance, player, CAPTURE_DEATH_PENALTY);
    }

    private static void penalizeFlag(ServerLevel level, DungeonInstance instance, Player player, double amount) {
        StageData stage = stageFor(instance);
        String nodeId = instance.nodeAt(player.blockPosition());
        if (stage == null || nodeId == null || instance.getState() != DungeonInstance.State.ACTIVE) return;
        NodeData node = stage.nodes().get(nodeId);
        if (node == null || node.flagRadius(stage) == 0) return;
        if (instance.getClearedNodes().contains(nodeId) || !instance.getPlayerUuids().contains(player.getUUID())) return;
        BlockPos center = instance.getNodeSpawnPos(nodeId);
        if (!inFlag(player, center, node.flagRadius(stage))) return;
        DungeonObjectiveData.get(level).addCaptureProgress(instance.getInstanceId(), nodeId, -amount);
    }

    private static boolean inFlag(Entity entity, BlockPos center, int radius) {
        double dx = entity.getX() - (center.getX() + 0.5);
        double dz = entity.getZ() - (center.getZ() + 0.5);
        return dx * dx + dz * dz <= (double) radius * radius;
    }

    /**
     * CAPTURE_FLAG：进度满 100% 过关；或触发 KILL_ALL。
     * 圈心为当前节点中心，进度由 {@link #tickCaptureFlag} 与受击/死亡扣减共同推进。
     */
    private static boolean checkCaptureFlag(ServerLevel level, DungeonInstance instance, StageData stage) {
        if (level == null || stage == null || instance.getCurrentNode() == null) return false;
        NodeData node = stage.nodes().get(instance.getCurrentNode());
        if (node == null || node.flagRadius(stage) == 0) return false;
        return DungeonObjectiveData.get(level)
                .captureProgress(instance.getInstanceId(), instance.getCurrentNode()) >= CAPTURE_COMPLETE_PERCENT;
    }
}
