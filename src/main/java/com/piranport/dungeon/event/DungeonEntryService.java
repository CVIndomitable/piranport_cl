package com.piranport.dungeon.event;

import com.piranport.config.ModEquipmentConfig;
import com.piranport.dungeon.block.DungeonLecternBlockEntity;
import com.piranport.dungeon.data.CheckpointData;
import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.data.NodeData;
import net.minecraft.server.level.ServerLevel;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.instance.DungeonNodeSnapshotService;
import com.piranport.dungeon.instance.NodeBattleField;
import com.piranport.dungeon.instance.TerrainEntryQueue;
import com.piranport.dungeon.instance.TerrainGenerationPipeline;
import com.piranport.dungeon.key.DungeonKeyItem;
import com.piranport.dungeon.saved.DungeonObjectiveData;
import com.piranport.dungeon.saved.DungeonSettlementData;
import com.piranport.dungeon.script.DungeonScriptManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;
import java.util.List;
import com.piranport.npc.follower.FollowerFormation;
import com.piranport.npc.follower.FollowerSummonPool;

/** 讲台的首次进入、续关与节点选择共用同一套权威校验和实例绑定。 */
public final class DungeonEntryService {
    private DungeonEntryService() {}

    /**
     * 入口请求类型：决定走"推进"还是"仅传送"两条分支，避免再靠 boolean 组合猜语义。
     *
     * <ul>
     *   <li>{@link #ADVANCE} — 首次进入 / 节点选择 / 续关：按 DungeonEntryRules.canEnter 判定推进。</li>
     *   <li>{@link #RESTART} — 从头开始：未通关实例重置本轮进度，已通关实例直接回起点。</li>
     * </ul>
     */
    public enum Mode { ADVANCE, RESTART }

    /**
     * 入口被拒的原因。
     *
     * <p>此前 {@link #enter} 的每个失败分支都是裸 {@code return}——玩家看到的是"走进门没反应"，
     * 却无从知道是维度没加载、关卡找不到，还是距离太远。教学门尤其致命：门只负责把玩家
     * 交给这里，这里拒了门也不知道，于是整条链路静默失败。</p>
     *
     * <p>刻意不抛异常、不写日志了事：需要的是<b>当场可见</b>的反馈，玩家不必去翻 log。</p>
     */
    private enum Reject {
        DEAD_OR_SPECTATOR("dead_or_spectator"),
        TOO_FAR("too_far"),
        NO_LECTERN_OR_KEY("no_lectern_or_key"),
        NO_DUNGEON_LEVEL("no_dungeon_level"),
        INSTANCE_FULL("instance_full"),
        RESET_OCCUPIED("reset_occupied"),
        /**
         * 钥匙没写 stageId（空白钥匙）——与"关卡被删了"是完全不同的两回事。
         *
         * <p>补给站遗迹掉落的通用 {@code dungeon_key} 注册时 DUNGEON_STAGE_ID 默认为空串，
         * 从未绑定关卡。此前它和"关卡已删除"共用 {@link #NO_SUCH_STAGE}，玩家看到的是
         * 「钥匙上的关卡不存在（可能已被删除）」——把人引向"钥匙坏了/存档丢了"，
         * 而真实原因是"这把通用钥匙还没绑定关卡，需要改插一把对应关卡的钥匙"。</p>
         */
        BLANK_KEY("blank_key"),
        NO_SUCH_STAGE("no_such_stage"),
        REJECTED("rejected"),
        NO_NODE("no_node");

        private final String key;

        Reject(String key) {
            this.key = key;
        }

        /**
         * 提示玩家并返回，替代原先的静默 return。
         *
         * <p>带可变参数以支持文案占位符（当前仅 INSTANCE_FULL 需要传入进本门槛值），
         * 其余拒绝原因不传参数即可。</p>
         */
        void report(ServerPlayer player, Object... args) {
            player.displayClientMessage(
                    Component.translatable("dungeon.piranport.entry_blocked." + key, args), false);
        }
    }

    /** 分歧点的选择只来自玩家走入的门（branchChoices），讲台不替玩家自动判定。 */
    private static boolean canEnterWithBranches(ServerPlayer player, DungeonInstance instance,
                                                StageData stage, String nodeId) {
        // 从外面续关时，旧选择不能在本次分歧判定前解锁尚未进入的节点。
        boolean alreadyInside = instance != null
                && DungeonInstanceManager.get(player.serverLevel()).getInstanceForPlayer(player) == instance;
        return DungeonEntryRules.canEnter(instance, stage, nodeId, from ->
                alreadyInside ? instance.getBranchChoice(player.getUUID(), from) : null);
    }

    public static void enter(ServerPlayer player, BlockPos lecternPos, boolean fromCheckpoint, String requestedNode,
                             Mode mode, List<UUID> selected, List<Integer> recruits) {
        if (!player.isAlive() || player.isSpectator()) {
            Reject.DEAD_OR_SPECTATOR.report(player);
            return;
        }
        if (player.distanceToSqr(lecternPos.getX() + 0.5, lecternPos.getY() + 0.5,
                lecternPos.getZ() + 0.5) > 64.0) {
            // 8 格上限：站在门里的玩家永远够得到，但门外远处的脚本调用会被挡掉。
            Reject.TOO_FAR.report(player);
            return;
        }
        if (!(player.level().getBlockEntity(lecternPos) instanceof DungeonLecternBlockEntity lectern)
                || !lectern.hasKey()) {
            Reject.NO_LECTERN_OR_KEY.report(player);
            return;
        }
        if (DungeonEventHandler.getDungeonLevel(player.server) == null) {
            // 副本维度拿不到（未注册/未加载）。这是"世界开着但门永远不工作"的典型原因。
            Reject.NO_DUNGEON_LEVEL.report(player);
            return;
        }
        ItemStack key = lectern.getKeyStack();
        // 关卡钥匙直接返回物品自带的固定关卡；通用活动钥匙读组件。
        String resolvedStageId = DungeonKeyItem.resolveStageId(key);
        // 空白通用钥匙（无 stageId）单独报错：它从未绑定关卡，不是"关卡被删了"。
        // 玩家需要的是"先去拿一把对应关卡的钥匙"这个指引，而不是去怀疑存档损坏。
        if (resolvedStageId == null || resolvedStageId.isEmpty()) {
            Reject.BLANK_KEY.report(player);
            return;
        }
        StageData stage = DungeonRegistry.INSTANCE.getStage(resolvedStageId);
        if (stage == null) {
            Reject.NO_SUCH_STAGE.report(player);
            return;
        }
        DungeonInstanceManager manager = DungeonInstanceManager.get(player.serverLevel());
        UUID id = DungeonKeyItem.getInstanceId(key);
        DungeonInstance instance = id == null ? null : manager.getInstance(id);
        // 回起点必须有已绑定的实例：它必须作用于原实例，不能就地新建实例，
        // 否则会给空白实例绑定钥匙、擦掉钥匙对应进度（与下面的缺失守卫同一理由）。
        // 这条也要给反馈：钥匙未绑定实例（存档损坏）时按钮不能再次变成"点了没反应"。
        if (mode == Mode.RESTART && instance == null) {
            Reject.REJECTED.report(player);
            return;
        }
        // 已绑定但缺失的实例不能被空白实例覆盖，否则会擦掉钥匙对应进度。
        if (id != null && (instance == null || !instance.getStageId().equals(stage.stageId()))) {
            Reject.REJECTED.report(player);
            return;
        }

        // 地形队列也会重新进入此方法，须在修改书台、成员和进度前检查实时位置。
        if (mode == Mode.RESTART && manager.hasResetBlocker(instance, player)) {
            Reject.RESET_OCCUPIED.report(player);
            return;
        }

        // 回起点固定落在关卡起点，忽略 checkpoint 与客户端指定的节点。
        CheckpointData checkpoint = mode == Mode.RESTART ? null
                : fromCheckpoint ? DungeonEntryRules.latestCheckpoint(instance, stage, player.getUUID()) : null;
        String nodeId = mode == Mode.RESTART ? stage.startNode()
                : requestedNode != null ? requestedNode
                : checkpoint != null ? checkpoint.nodeId() : stage.startNode();
        // 推进路径走 canEnter；回起点刻意绕开它（canEnter 在 current 未清时会拒绝请求），
        // 在上面的多人保护之外再检查实例状态，避免战斗中途按钮静默失效。
        boolean allowed = mode == Mode.RESTART
                ? DungeonEntryRules.canRestartFromBeginning(instance, stage)
                : canEnterWithBranches(player, instance, stage, nodeId);
        if (!allowed) {
            if (mode != Mode.RESTART && DungeonEntryRules.canEnter(instance, stage, nodeId)) {
                // 节点图可达但被分歧带路挡住：告诉玩家自己的路线
                player.displayClientMessage(Component.translatable(
                        "dungeon.piranport.branch.blocked", nodeId), false);
                return;
            }
            // 拒绝时给玩家可见反馈：此前的静默 return 让"从头开始"看起来像按钮坏了。
            Reject.REJECTED.report(player);
            return;
        }

        var followers = FollowerFormation.resolve(player, lecternPos, selected);
        if (followers == null) {
            FollowerFormation.report(player, "changed");
            return;
        }
        if (!FollowerSummonPool.canAfford(player, recruits)) {
            player.displayClientMessage(Component.translatable("dungeon.piranport.followers.unaffordable"), true);
            return;
        }

        // 掉线保留的是直接重连资格，容量按实际在线人数计算。
        int capacity = ModEquipmentConfig.DUNGEON_CAPACITY_MAX_PLAYERS.get();
        if (instance != null && manager.getInstanceForPlayer(player) != instance
                && manager.countPresentPlayers(instance, player.server) >= capacity) {
            Reject.INSTANCE_FULL.report(player, capacity);
            return;
        }

        if (instance == null) {
            instance = manager.createInstance(stage.stageId(), lecternPos,
                    player.level().dimension().location().toString());
            if (instance == null) return;
        }
        // 《副本/18》ulan：新实例首次进本时锁定形态并推进当日计数。
        // 已有形态说明这把钥匙已经进过本，死亡重进/记录点返场不重复计数。
        if ("ulan".equals(stage.stageId()) && instance.getActivityVariant() == null) {
            instance.setActivityVariant(UlanActivityRules.pickVariant(player));
        }
        lectern.bindInstance(instance.getInstanceId());
        instance.setLecternPos(lecternPos);
        instance.setLecternDimension(player.level().dimension().location().toString());
        manager.syncKey(instance, key);
        manager.setDirty();

        ServerLevel dungeonLevel = DungeonEventHandler.getDungeonLevel(player.server);
        NodeData requested = stage.nodes().get(nodeId);
        // 地形是入口的前置条件：只登记实例钥匙，不登记节点和传送玩家。
        if (dungeonLevel == null || requested == null) {
            if (requested == null) {
                Reject.NO_NODE.report(player);
            } else {
                Reject.NO_DUNGEON_LEVEL.report(player);
            }
            return;
        }
        boolean reset = mode == Mode.RESTART && instance.getState() != DungeonInstance.State.COMPLETED;
        if ((reset || !instance.hasEnteredNode(nodeId) || nodeId.equals(stage.startNode()))
                && !TerrainGenerationPipeline.isReady(dungeonLevel, instance, requested)) {
            TerrainEntryQueue.get(player.server).enqueue(player, lecternPos, nodeId, fromCheckpoint,
                    mode, selected, recruits);
            player.displayClientMessage(Component.translatable(
                    "dungeon.piranport.advance_building", stage.nodeLabel(nodeId)), true);
            return;
        }
        // 等起点就绪后再重置，避免队列重试重复清理同一实例。
        if (reset) {
            UUID instanceId = instance.getInstanceId();
            if (!DungeonRewardRaft.restart(dungeonLevel, instance)) {
                player.displayClientMessage(Component.translatable("dungeon.piranport.entry_blocked.legacy_raft"), false);
                return;
            }
            NodeBattleField.cleanupRegion(dungeonLevel, instance);
            DungeonNodeSnapshotService.clearInstance(dungeonLevel, instanceId);
            DungeonObjectiveData.get(dungeonLevel).resetInstance(instanceId);
            DungeonSettlementData.get(dungeonLevel).resetInstance(instanceId);
            DungeonScriptManager.get(player.server).remove(instanceId);
            instance.resetProgress();
            manager.syncKey(instance, key);
            manager.setDirty();
        }

        var returnAnchor = net.minecraft.core.GlobalPos.of(player.level().dimension(), lecternPos);
        if (checkpoint != null && mode != Mode.RESTART) {
            float yaw = switch (checkpoint.facing()) {
                case "north" -> 180f;
                case "east" -> -90f;
                case "west" -> 90f;
                default -> 0f;
            };
            DungeonNodeRouter.teleportToNode(player, instance, nodeId,
                    DungeonEntryRules.checkpointPosition(instance, checkpoint), yaw,
                    new DungeonNodeRouter.EntryFormation(followers, recruits, returnAnchor));
        } else {
            DungeonNodeRouter.enterNode(player.serverLevel(), instance, stage.nodes().get(nodeId),
                    stage, player, key, new DungeonNodeRouter.EntryFormation(followers, recruits, returnAnchor));
        }
        if (player.serverLevel() == dungeonLevel) {
            player.setData(com.piranport.registry.ModAttachmentTypes.DUNGEON_RETURN,
                    java.util.Optional.of(returnAnchor));
        }
        markEntered(player);
        lectern.setChanged();
        manager.refreshPlayerPresence(player.server);
    }

    /**
     * 首次成功进本时写入玩家持久标记"已进入过副本"（随死亡复制）。
     * 书台遗迹开箱按它决定放 1-1 钥匙还是金猫猫活动钥匙（副本/17 §二）。
     */
    private static void markEntered(ServerPlayer player) {
        if (player.level() == DungeonEventHandler.getDungeonLevel(player.server)) {
            com.piranport.dungeon.key.EnteredDungeonCondition.markEntered(player);
        }
    }
}
