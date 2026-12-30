package com.piranport.dungeon.event;

import com.piranport.PiranPort;
import com.piranport.dungeon.VictoryEvaluator;
import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.key.DungeonKeyItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.piranport.dungeon.block.DungeonLecternBlock;
import com.piranport.registry.ModAttachmentTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.UUID;

/**
 * Central event handler for the dungeon system.
 * Handles death, logout, data reload, and node transition logic.
 *
 * <p>整合版副本系统总体设计 2026-09-07 修订口径：
 * <ul>
 *   <li>§2.2 钥匙插在讲台上，玩家不携带进副本（阶段 2 起切换为读讲台 BE）</li>
 *   <li>§3.1 联机大厅/队长机制已作废（副本/10），所有玩家平等</li>
 *   <li>§3.3 死亡回门口 lecternPos（不读 playerCheckpoints，记录点仅 ContinueScreen 用）</li>
 *   <li>§3.3 不死图腾按原版逻辑在受致命伤害时结算（不取消事件）</li>
 *   <li>§3.4 副本永不自动删除（SUSPENDED 自动清理已移除）</li>
 * </ul>
 */
@EventBusSubscriber(modid = PiranPort.MOD_ID)
public class DungeonEventHandler {

    public static final ResourceKey<Level> DUNGEON_DIMENSION =
            ResourceKey.create(Registries.DIMENSION,
                    ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "dungeon"));

    /**
     * Gets the dungeon dimension level, or null if not available.
     */
    public static ServerLevel getDungeonLevel(MinecraftServer server) {
        return server.getLevel(DUNGEON_DIMENSION);
    }

    /**
     * Checks if a player is currently in the dungeon dimension.
     */
    public static boolean isInDungeon(ServerPlayer player) {
        return player.level().dimension().equals(DUNGEON_DIMENSION);
    }

    // ===== Key Authority Helpers (整合版 §2.2：钥匙插在讲台上) =====

    /**
     * 从副本实例对应的讲台 BE 读取钥匙 ItemStack。
     * 整合版 §2.2：钥匙权威源是讲台 BE（讲台在 instance.lecternDimension 维度的 instance.lecternPos 位置），
     * 不再扫玩家背包。读到的钥匙其 DUNGEON_INSTANCE_ID 应等于 instance.getInstanceId()。
     *
     * @return BE 中的钥匙；若讲台缺失或 BE 中无钥匙，返回 ItemStack.EMPTY
     */
    static ItemStack readKeyFromLectern(DungeonInstance instance, MinecraftServer server) {
        if (instance.getLecternPos() == null || instance.getLecternDimension() == null) {
            return ItemStack.EMPTY;
        }
        ResourceLocation parsed = ResourceLocation.tryParse(instance.getLecternDimension());
        if (parsed == null) return ItemStack.EMPTY;
        ServerLevel lecternLevel = server.getLevel(
                ResourceKey.create(Registries.DIMENSION, parsed));
        if (lecternLevel == null) return ItemStack.EMPTY;

        net.minecraft.world.level.block.entity.BlockEntity be =
                lecternLevel.getBlockEntity(instance.getLecternPos());
        if (!(be instanceof com.piranport.dungeon.block.DungeonLecternBlockEntity lectern)) {
            return ItemStack.EMPTY;
        }
        ItemStack key = lectern.getKeyStack();
        if (key.getItem() instanceof DungeonKeyItem) return key;
        return ItemStack.EMPTY;
    }

    static void markLecternChanged(DungeonInstance instance, MinecraftServer server) {
        if (instance.getLecternPos() == null || instance.getLecternDimension() == null) return;
        ResourceLocation id = ResourceLocation.tryParse(instance.getLecternDimension());
        if (id == null) return;
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (level != null && level.getBlockEntity(instance.getLecternPos()) instanceof
                com.piranport.dungeon.block.DungeonLecternBlockEntity lectern) lectern.setChanged();
    }

    // ===== Event Listeners =====

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new com.piranport.dungeon.data.DungeonDataLoader());
    }

    /**
     * 副本维度由数据包（{@code data/piranportr/dimension/dungeon.json}）定义，随服务器启动一次性构造/加载，
     * 不是每个实例各建一个维度。这里打一行确认维度可用，避免把「实例建造」误当成「构造维度」。
     */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (getDungeonLevel(event.getServer()) == null) {
            PiranPort.LOGGER.warn("[副本生成] 维度 {} 未加载：副本实例将无法建造，请检查数据包 dimension 定义",
                    DUNGEON_DIMENSION.location());
        } else {
            ServerLevel dungeon = getDungeonLevel(event.getServer());
            for (var instance : com.piranport.dungeon.instance.DungeonInstanceManager.get(event.getServer().overworld()).getAllInstances()) {
                com.piranport.dungeon.instance.TerrainGenerationPipeline.registerPlans(dungeon, instance);
            }
            PiranPort.LOGGER.info("[副本生成] 维度 {} 已构造完成（服务器启动随数据包加载，非每实例新建）",
                    DUNGEON_DIMENSION.location());
        }
    }

    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        if (event.getEntity() instanceof com.piranport.npc.shipgirl.ShipGirlEntity girl
                && girl.getFollowerInstance() != null && girl.level() instanceof ServerLevel level) {
            event.setCanceled(true);
            girl.setHealth(1);
            com.piranport.npc.follower.DungeonFollowerManager.retreatToAnchor(girl, level);
            return;
        }
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!isInDungeon(player)) return;

        // 整合版 §3.3：不死图腾按原版逻辑在受致命伤害时结算——持有图腾时不取消事件，让原版 totem 流程触发
        if (hasTotemOfUndying(player)) {
            return;
        }

        // 取消死亡，保持库存（无论世界规则如何），加 40 tick 无敌帧
        event.setCanceled(true);
        player.setHealth(player.getMaxHealth());
        player.invulnerableTime = 40; // 2 seconds of damage immunity frames
        // 仅清除 HARMFUL 类别效果，保留装填加速/规避加成/食物 buff
        player.clearFire();
        java.util.List<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>> harmful =
                new java.util.ArrayList<>();
        for (var inst : player.getActiveEffects()) {
            net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effectHolder = inst.getEffect();
            if (effectHolder != null && effectHolder.value() != null
                    && effectHolder.value().getCategory()
                    == net.minecraft.world.effect.MobEffectCategory.HARMFUL) {
                harmful.add(effectHolder);
            }
        }
        for (var h : harmful) player.removeEffect(h);

        // 整合版 §3.3：死亡回门口（讲台）—— 钥匙权威源在讲台 BE（整合版 §2.2），
        // 通过 player → ACTIVE instance 反查讲台位置，再从 BE 读钥匙。
        DungeonInstanceManager mgr = DungeonInstanceManager.get((ServerLevel) player.level());
        DungeonInstance instance = mgr.getInstanceForPlayer(player);
        if (instance != null) {
            com.piranport.handler.TownScrollChart.onDungeonDeath(player, instance);
            // 《副本/12》玩家死亡不重置敌人：传送离开前把当前仍存活的敌人抓成快照，
            // 下次重返该节点时若原实体已不在则按快照补刷（脚本节点除外）。
            com.piranport.dungeon.instance.DungeonNodeSnapshotService.captureBeforeExit(
                    (ServerLevel) player.level(), instance);
            VictoryEvaluator.onFlagPlayerDied((ServerLevel) player.level(), instance, player);
            // 书台可能已被拆除或插入了另一把钥匙，不能用现存书台反查死亡玩家的实例。
            DungeonInstance target = instance;

            // 2026-10-18：删除复活确认界面。与不死图腾的原版结算一致——背包里有图腾
            // 就直接消耗并传送回当前节点，不再弹确认框；没有图腾才回讲台。
            String node = target.pooled() ? target.nodeAt(player.blockPosition()) : target.getCurrentNode();
            int totemSlot = findTotemSlot(player);
            ServerLevel dungeonLevel = getDungeonLevel(player.server);
            boolean revived = false;
            if (totemSlot >= 0 && node != null && dungeonLevel != null) {
                player.getInventory().getItem(totemSlot).shrink(1);
                BlockPos spawn = target.getPlayerSpawnPos(node);
                DungeonNodeBoundary.assignPlayerTile(player, spawn);
                player.teleportTo(dungeonLevel,
                        spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5,
                        player.getYRot(), player.getXRot());
                revived = true;
            }

            if (!revived) {
                teleportToLectern(player, target);
                player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                        totemSlot < 0
                                ? "dungeon.piranportr.revive_no_totem"
                                : "dungeon.piranportr.revive_unavailable"));
            }
        } else {
            player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                    "dungeon.piranportr.revive_unavailable"));
        }
    }

    /** 背包（含副手）中第一个不死图腾的槽位；没有时返回 -1。 */
    private static int findTotemSlot(ServerPlayer player) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).is(Items.TOTEM_OF_UNDYING)) return i;
        }
        return -1;
    }

    /**
     * 整合版 §3.3：不死图腾是减少死亡的设计，不是死亡后的处理。
     * 受致命伤害时若持有图腾，按原版逻辑结算，此时并未实际死亡。
     */
    private static boolean hasTotemOfUndying(ServerPlayer player) {
        // 原版 LivingEntity.checkTotemDeathProtection 只检查主手和副手；
        // 背包里的图腾不会触发原版保护——若这里误判为持有，事件不取消，
        // 玩家会真死并在主世界重生，违背「死亡回门口」设计。
        return player.getMainHandItem().is(Items.TOTEM_OF_UNDYING)
                || player.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        DungeonProgressionRouter.forgetPlayer(player.getUUID());
        DungeonBranchRouter.forgetPlayer(player.getUUID());
        com.piranport.dungeon.item.TownScrollItem.clearIntent(player.getUUID());
        com.piranport.npc.follower.FollowerSummonPool.close(player);

        DungeonInstanceManager mgr = DungeonInstanceManager.get(player.server.overworld());
        var leaving = mgr.getInstanceForPlayer(player);
        if (leaving != null && mgr.countPresentPlayers(leaving, player.server) <= 1) {
            com.piranport.dungeon.instance.DungeonNodeSnapshotService.captureBeforeExit(player.serverLevel(), leaving);
        }
        mgr.handlePlayerDisconnect(player);
    }

    /** 重连先回个人书台，不撤走仍在队友场内作战的随从。 */
    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        DungeonInstanceManager manager = DungeonInstanceManager.get(player.serverLevel());
        if (isInDungeon(player)) {
            // 玩家离线期间管理员可能已清理原实例，保留的个人回程锚点仍可使用。
            teleportToLectern(player, null);
        }
        manager.refreshPlayerPresence(player.server);
    }

    /** 包含其他模组或指令发起的跨维度退出，统一交由实例管理器判断是否全员离开。 */
    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getFrom().equals(DUNGEON_DIMENSION) && !event.getTo().equals(DUNGEON_DIMENSION)) {
            DungeonNodeBoundary.clearPlayerTile(player);
            com.piranport.npc.follower.FollowerSummonPool.close(player);
            player.removeData(ModAttachmentTypes.DUNGEON_RETURN);
        }
        DungeonInstanceManager.get(player.serverLevel()).refreshPlayerPresence(player.server);
    }

    // ===== Node Entry Logic — delegated to DungeonNodeRouter =====

    /** Called when a player selects a node to enter. */
    public static void enterNode(ServerLevel level, DungeonInstance instance,
                                   NodeData node, StageData stage,
                                   ServerPlayer player, ItemStack keyStack) {
        DungeonNodeRouter.enterNode(level, instance, node, stage, player, keyStack);
    }

    // (Battle / Resource / Cost / Scripted handlers live in DungeonNodeRouter.)

    // ===== Portal Completion =====

    /** 真实胜利判定的唯一节点完成入口；奖励和结算界面在此立即处理。 */
    public static void onNodeCompleted(ServerLevel dungeonLevel, DungeonInstance instance,
                                       String nodeId, BlockPos exitAnchor) {
        StageData stage = DungeonRegistry.INSTANCE.stageFor(instance);
        if (stage == null) return;

        NodeData node = stage.nodes().get(nodeId);
        if (node == null) return;

        DungeonInstanceManager manager = DungeonInstanceManager.get(dungeonLevel);
        if (!manager.markNodeCleared(instance.getInstanceId(), nodeId,
                readKeyFromLectern(instance, dungeonLevel.getServer()))) return;
        // 节点已通关：死亡快照失效，避免重返时把已结算的敌人补刷回来。
        com.piranport.dungeon.instance.DungeonNodeSnapshotService.clearNode(
                dungeonLevel, instance.getInstanceId(), nodeId);
        com.piranport.dungeon.escort.EscortRuntime.releaseTransport(dungeonLevel, instance, nodeId);
        markLecternChanged(instance, dungeonLevel.getServer());
        boolean completes;
        if (stage.bossNodes().isEmpty()) {
            // 无 Boss 的活动关：终点节点（无出边）全部清完才算通关。分歧关允许跳过某条支路，
            // 若要求所有战斗节点都清，玩家走 A→C 绕过 B 时将永远无法通关。
            completes = stage.nodes().keySet().stream()
                    .filter(id -> stage.edges().stream().noneMatch(e -> e.from().equals(id)))
                    .allMatch(instance.getClearedNodes()::contains);
        } else {
            completes = node.type() == NodeData.NodeType.BOSS
                    && stage.bossNodes().stream().allMatch(instance.getClearedNodes()::contains);
        }
        var settlement = DungeonSettlementService.settleNode(dungeonLevel, instance, stage, node, completes, exitAnchor);
        if (settlement == DungeonSettlementService.SettlementResult.NOT_CLEARED) return;
        if (completes && manager.completeInstance(instance.getInstanceId())) {
            // 脚本调度器会收尾。钥匙、节点出口和战利品保留，供参与者自行离开和回访。
            refreshLecternStatus(instance, dungeonLevel.getServer());
        }
        for (ServerPlayer member : manager.getPresentPlayers(instance, dungeonLevel.getServer())) {
            DungeonBranchRouter.refreshSeenDoors(member, instance, stage);
        }
    }

    /** 已完成节点的出口按玩家独立使用，不把其他成员从战场强制传走。 */
    public static void onPortalEntered(ServerPlayer player, DungeonInstance instance, String nodeId) {
        onPortalEntered(player, instance, nodeId, "");
    }

    /** 玩家走近已清分歧节点的门群时，定格并发送本次进本的亮灭结果。 */
    public static void onPortalApproached(ServerPlayer player, DungeonInstance instance, NodeData node) {
        if (!instance.getClearedNodes().contains(node.nodeId())
                || DungeonInstanceManager.get(player.serverLevel()).getInstanceForPlayer(player) != instance) {
            return;
        }
        DungeonBranchRouter.reachGroup(player, instance, node);
    }

    /**
     * @param targetNodeId 这扇门明确通往的节点；空串表示旧存档的单门自动选路。
     */
    public static void onPortalEntered(ServerPlayer player, DungeonInstance instance, String nodeId,
                                       String targetNodeId) {
        if (!instance.getClearedNodes().contains(nodeId)
                || instance.pooled() && !nodeId.equals(instance.nodeAt(player.blockPosition()))
                || DungeonInstanceManager.get(player.serverLevel()).getInstanceForPlayer(player) != instance) {
            return;
        }
        // 中间节点的门负责推进或回访，终点门送触发者回书台。
        StageData stage = DungeonRegistry.INSTANCE.stageFor(instance);
        NodeData node = stage == null ? null : stage.nodes().get(nodeId);
        if (node != null && DungeonProgressionRouter.tryAdvance(
                player, instance, stage, node, targetNodeId)) {
            return;
        }
        teleportToLectern(player, instance);
    }

    /** 结算后立即同步书台的已通关字幕和钥匙进度。 */
    private static void refreshLecternStatus(DungeonInstance instance, MinecraftServer server) {
        if (instance.getLecternPos() == null || instance.getLecternDimension() == null) return;
        ResourceLocation parsed = ResourceLocation.tryParse(instance.getLecternDimension());
        if (parsed == null) return;
        ServerLevel lecternLevel = server.getLevel(ResourceKey.create(Registries.DIMENSION, parsed));
        if (lecternLevel != null && lecternLevel.getBlockEntity(instance.getLecternPos())
                instanceof com.piranport.dungeon.block.DungeonLecternBlockEntity lectern) {
            lectern.setChanged();
            lectern.refreshStatus();
        }
    }

    // ===== Utility Methods =====

    /**
     * 回进本书台面前；实例没有书台坐标时回主世界出生点（《副本/00》§3.3）。
     * 两条路径都先清客户端副本 HUD，跨维度不会可靠触发客户端状态清理。
     */
    public static boolean teleportToLectern(ServerPlayer player, DungeonInstance instance) {
        if (instance != null) DungeonInstanceManager.get(player.serverLevel()).touch(instance);
        var anchor = player.getData(ModAttachmentTypes.DUNGEON_RETURN).orElse(null);
        BlockPos lecternPos = anchor != null ? anchor.pos() : instance != null ? instance.getLecternPos() : null;
        ServerLevel targetLevel = anchor != null ? player.server.getLevel(anchor.dimension())
                : instance != null ? resolveLecternLevel(player, instance) : null;
        if (instance == null && targetLevel == getDungeonLevel(player.server)) targetLevel = null;
        net.minecraft.world.phys.Vec3 landing = null;
        if (targetLevel != null && lecternPos != null) {
            BlockPos front = lecternFront(targetLevel, lecternPos);
            if (!front.equals(lecternPos)) landing = safeLanding(targetLevel, front);
            if (landing == null) landing = findSafeLanding(targetLevel, lecternPos);
        }
        if (landing == null) {
            targetLevel = player.server.overworld();
            BlockPos spawn = targetLevel.getSharedSpawnPos();
            landing = findSafeLanding(targetLevel, spawn);
            if (landing == null) landing = net.minecraft.world.phys.Vec3.atBottomCenterOf(spawn);
        }

        PacketDistributor.sendToPlayer(player, new com.piranport.dungeon.network.DungeonStatePayload("", "", 0L, "", ""));
        if (instance != null) {
            var manager = DungeonInstanceManager.get(player.serverLevel());
            if (instance.getState() == DungeonInstance.State.ACTIVE && manager.countPresentPlayers(instance, player.server) <= 1) {
                com.piranport.dungeon.instance.DungeonNodeSnapshotService.captureBeforeExit(player.serverLevel(), instance);
            }
            com.piranport.npc.follower.DungeonFollowerManager.leave(player.serverLevel(), instance, player, targetLevel, BlockPos.containing(landing));
        }
        player.stopRiding();
        player.teleportTo(targetLevel, landing.x, landing.y, landing.z,
                player.getYRot(), player.getXRot());
        player.removeData(ModAttachmentTypes.DUNGEON_RETURN);
        return true;
    }

    public static BlockPos lecternFront(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getBlock() instanceof DungeonLecternBlock
                ? pos.relative(state.getValue(DungeonLecternBlock.FACING)) : pos;
    }

    private static net.minecraft.world.phys.Vec3 findSafeLanding(ServerLevel level, BlockPos center) {
        for (BlockPos pos : BlockPos.withinManhattan(center, 8, 6, 8)) {
            var landing = safeLanding(level, pos);
            if (landing != null) return landing;
        }
        return null;
    }

    // 与原版床和重生锚共用安全落点判定，保留台阶等非整格地面的实际高度。
    private static net.minecraft.world.phys.Vec3 safeLanding(ServerLevel level, BlockPos pos) {
        if (!level.getWorldBorder().isWithinBounds(pos) || !level.getFluidState(pos).isEmpty()
                || !level.getFluidState(pos.above()).isEmpty()) return null;
        return net.minecraft.world.entity.vehicle.DismountHelper.findSafeDismountLocation(
                net.minecraft.world.entity.EntityType.PLAYER, level, pos, true);
    }

    private static ServerLevel resolveLecternLevel(ServerPlayer player, DungeonInstance instance) {
        String dimKey = instance.getLecternDimension();
        ServerLevel targetLevel = null;
        if (dimKey != null) {
            ResourceLocation parsed = ResourceLocation.tryParse(dimKey);
            if (parsed != null) {
                ResourceKey<Level> targetDim = ResourceKey.create(Registries.DIMENSION, parsed);
                targetLevel = player.server.getLevel(targetDim);
            }
            if (targetLevel == null) {
                PiranPort.LOGGER.warn(
                        "Could not resolve lectern dimension '{}' for instance {} — falling back to overworld",
                        dimKey, instance.getInstanceId());
            }
        }
        return targetLevel != null ? targetLevel : player.server.overworld();
    }

    public static void checkAndSuspendIfEmpty(MinecraftServer server,
                                                DungeonInstance instance) {
        DungeonInstanceManager.get(server.overworld()).refreshPlayerPresence(server);
    }

    // ===== Boundary Protection (整合版 §2.1 / 副本/01) =====

    /** 越过所在节点的 512×512 边界时拉回该节点，门传送会更新玩家所属节点。 */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!isInDungeon(player)) return;

        DungeonInstanceManager mgr = DungeonInstanceManager.get((ServerLevel) player.level());
        DungeonInstance instance = mgr.getInstanceForPlayer(player);
        long assigned = DungeonNodeBoundary.playerTile(player);
        if (assigned != DungeonNodeBoundary.tile(player.blockPosition())) {
            var source = mgr.at(DungeonNodeBoundary.clampInside(player.blockPosition(), assigned));
            if (source != null && source.getPlayerUuids().contains(player.getUUID())) instance = source;
        }
        if (instance == null) return;

        if (player.tickCount % 1200 == 0) mgr.touch(instance);
        BlockPos pos = player.blockPosition();
        long tile = DungeonNodeBoundary.playerTile(player);
        if (DungeonNodeBoundary.tile(pos) == tile && instance.isInsideUsableArea(pos)) {
            DungeonNodeBoundary.assignPlayerTile(player, pos);
            return;
        }

        player.stopRiding();
        BlockPos clamped = DungeonNodeBoundary.clampInside(pos, tile);
        // 仅修 X/Z 坐标，保留原 Y（防止从空中拉回水里）
        player.teleportTo(player.server.getLevel(player.level().dimension()),
                clamped.getX() + 0.5, player.getY(), clamped.getZ() + 0.5,
                player.getYRot(), player.getXRot());
        PiranPort.LOGGER.debug("Boundary-clamped player {} from {} to {} in instance {}",
                player.getName().getString(), pos, clamped, instance.getInstanceId());

        // 鞘翅低空滑出边界时，钳制落点可能是开阔海面——脚下 5 格无实体方块则改送节点平台，
        // 否则玩家会被拉回虚空/水面上方直接坠落。
        ServerLevel dungeonLevel = (ServerLevel) player.level();
        BlockPos feet = player.blockPosition();
        boolean groundBelow = false;
        for (int dy = 0; dy <= 5; dy++) {
            if (!dungeonLevel.getBlockState(feet.below(dy)).isAir()) {
                groundBelow = true;
                break;
            }
        }
        if (!groundBelow && player.getY() < com.piranport.dungeon.DungeonConstants.SEA_LEVEL) {
            String nodeId = instance.pooled() ? instance.nodeAt(player.blockPosition()) : instance.getCurrentNode();
            BlockPos spawn = nodeId != null ? instance.getPlayerSpawnPos(nodeId) : null;
            if (spawn != null && DungeonNodeBoundary.tile(spawn) == tile) {
                player.teleportTo(dungeonLevel, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5,
                        player.getYRot(), player.getXRot());
                PiranPort.LOGGER.debug("Boundary-clamp had no ground below; relocated player {} to node spawn {}",
                        player.getName().getString(), spawn);
            }
        }
    }

    // ===== Checkpoint (整合版 §3.2) =====

    /**
     * 整合版 §3.2：玩家踩到记录点方块 → 标记玩家最新 checkpoint + S2C 反馈（标题 + 轻快音效）。
     * 解锁条件由 {@link com.piranport.dungeon.data.CheckpointData#isUnlocked} 判断。
     *
     * <p>决策要求"信标光柱 + 屏幕标题 + 轻快音效"三件套：标题 + 音效由 CheckpointReachedPayload 客户端播放，
     * 光柱由 {@link DungeonCheckpointBeacon} 每 10 tick 以 END_ROD 粒子柱下发。</p>
     */
    public static void onCheckpointReached(net.minecraft.server.level.ServerPlayer player,
                                              BlockPos pos) {
        DungeonInstanceManager mgr = DungeonInstanceManager.get((ServerLevel) player.level());
        UUID playerUuid = player.getUUID();
        DungeonInstance instance = mgr.getInstanceForPlayer(player);
        if (instance == null) return;
        if (!isInDungeon(player)) return;

        com.piranport.dungeon.data.StageData stage =
                com.piranport.dungeon.data.DungeonRegistry.INSTANCE.stageFor(instance);
        if (stage == null) return;

        com.piranport.dungeon.data.CheckpointData matched = null;
        for (com.piranport.dungeon.data.CheckpointData cp : stage.checkpoints()) {
            if (DungeonEntryRules.checkpointPosition(instance, cp).equals(pos)) {
                matched = cp;
                break;
            }
        }
        if (matched == null) return;

        boolean nodeCleared = instance.getClearedNodes().contains(matched.nodeId());
        if (!matched.isUnlocked(nodeCleared)) {
            return;
        }

        String previousCpId = instance.getLatestCheckpointFor(playerUuid);
        if (matched.id().equals(previousCpId)) {
            return;
        }
        instance.markCheckpointReached(playerUuid, matched.id());
        mgr.setDirty();

        PacketDistributor.sendToPlayer(player,
                new com.piranport.dungeon.network.CheckpointReachedPayload(
                        stage.displayName(), matched.id()));
        PiranPort.LOGGER.info("Player {} reached checkpoint '{}' in stage {}",
                player.getName().getString(), matched.id(), instance.getStageId());
    }


    /** 整合服务器可在同一 JVM 重开，运行时队列不得跟随存档切换。 */
    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        DungeonProgressionRouter.clearSession();
        DungeonBranchRouter.clearSession();
        DungeonBossBroadcast.clearSession();
        com.piranport.dungeon.BossAntiStuckScheduler.clearSession();
        com.piranport.dungeon.instance.DungeonNodeSnapshotService.clearSession();
        com.piranport.dungeon.instance.TerrainGenerationProgress.clearSession();
        com.piranport.dungeon.item.TownScrollItem.clearSession();
    }
}
