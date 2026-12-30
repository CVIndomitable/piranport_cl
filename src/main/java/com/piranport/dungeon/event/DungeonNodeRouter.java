package com.piranport.dungeon.event;

import com.piranport.PiranPort;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.dungeon.DungeonConstants;
import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.instance.NodeBattleField;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.dungeon.instance.TerrainGenerationPipeline;
import com.piranport.dungeon.network.DungeonStatePayload;
import com.piranport.dungeon.weather.WeatherRuntime;
import com.piranport.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.UUID;

/**
 * Routes node-entry decisions out of {@link DungeonEventHandler} so the event handler
 * can focus on lifecycle (death / logout / data reload).
 *
 * <p>Each handler is responsible for atomically claiming the node (via
 * {@link DungeonInstanceManager#advanceNode}) before dispensing rewards or deducting
 * costs, so repeated entry requests cannot settle the same node twice.</p>
 *
 * <p>副本/00：玩家可分别进入同一副本，历史参与记录不构成强制传送队伍。</p>
 */
public final class DungeonNodeRouter {
    private DungeonNodeRouter() {}

    /** Result returned by the battle setup helper. */
    public record BattleSetup(ServerLevel dungeonLevel, List<ServerPlayer> players, List<UUID> playerUuids) {}
    record EntryFormation(List<com.piranport.npc.shipgirl.ShipGirlEntity> followers, List<Integer> recruits,
                          net.minecraft.core.GlobalPos anchor) {}

    public enum EntryResult { ARRIVED, UNAVAILABLE, BUILDING, INSUFFICIENT_COST, REJECTED, NOT_ARRIVED }

    public static EntryResult enterNode(ServerLevel level, DungeonInstance instance,
                                  NodeData node, StageData stage,
                                  ServerPlayer player, ItemStack keyStack) {
        return enterNode(level, instance, node, stage, player, keyStack, null);
    }

    static EntryResult enterNode(ServerLevel level, DungeonInstance instance, NodeData node, StageData stage,
                          ServerPlayer player, ItemStack keyStack, EntryFormation formation) {
        ServerLevel dungeonLevel = DungeonEventHandler.getDungeonLevel(player.server);
        if (dungeonLevel == null) return EntryResult.UNAVAILABLE;
        if (instance.pooled() && !com.piranport.dungeon.instance.ArenaSnapshots.prepare(dungeonLevel, instance, node.nodeId()))
            return EntryResult.BUILDING;
        if (instance.hasEnteredNode(node.nodeId())) {
            teleportToNode(player, instance, node.nodeId(), instance.getPlayerSpawnPos(node.nodeId()), player.getYRot(), formation);
        } else {
            if (!TerrainGenerationPipeline.isReady(dungeonLevel, instance, node)) return EntryResult.BUILDING;
            EntryResult result = switch (node.type()) {
                case RESOURCE, COST -> enterStation(instance, node, player, keyStack, formation);
                case BATTLE, BOSS, DETOUR -> node.script() != null && !node.script().isEmpty()
                        ? handleScriptedBattleNode(level, instance, node, stage, player, keyStack, formation)
                        : handleBattleNode(level, instance, node, player, keyStack, formation);
            };
            if (result != EntryResult.ARRIVED) return result;
        }
        // 传送可能被其他模组中止。只有实际抵达目标节点才能提交分歧选择。
        if (player.serverLevel() != dungeonLevel || DungeonNodeBoundary.tile(player.blockPosition())
                != DungeonNodeBoundary.tile(instance.getNodeSpawnPos(node.nodeId()))) return EntryResult.NOT_ARRIVED;
        if (shouldOpenSupplyExit(instance, node, player.getUUID())) {
            com.piranport.dungeon.block.PortalStructureHelper.openSupplyExit(dungeonLevel, instance, node.nodeId());
        }
        return EntryResult.ARRIVED;
    }

    static boolean shouldOpenSupplyExit(DungeonInstance instance, NodeData node, java.util.UUID player) {
        return node.type() == NodeData.NodeType.RESOURCE && !instance.legacyLayout()
                && instance.getState() == DungeonInstance.State.ACTIVE && !instance.hasOpenExit(node.nodeId())
                && instance.getPlayerUuids().size() == 1 && instance.getPlayerUuids().contains(player);
    }

    private static EntryResult enterStation(DungeonInstance instance, NodeData node,
                                            ServerPlayer player, ItemStack keyStack, EntryFormation formation) {
        var manager = DungeonInstanceManager.get(player.serverLevel());
        if (instance.legacyLayout() && node.type() == NodeData.NodeType.COST) {
            for (var cost : node.cost()) {
                if (cost.resolvedItem() == null || countItem(player, cost.resolvedItem()) < cost.count()) {
                    player.sendSystemMessage(Component.translatable("dungeon.piranportr.insufficient_cost",
                            cost.count(), cost.resolvedItem() == null ? Component.literal(cost.item()) : cost.resolvedItem().getDescription()));
                    return EntryResult.INSUFFICIENT_COST;
                }
            }
        }
        if (!instance.getInstanceId().equals(com.piranport.dungeon.key.DungeonKeyItem.getInstanceId(keyStack))) return EntryResult.REJECTED;
        prepareNonBattleTerrain(instance, node, player, formation);
        if (!DungeonNodeBoundary.applies(player.level()) || DungeonNodeBoundary.tile(player.blockPosition())
                != DungeonNodeBoundary.tile(instance.getNodeSpawnPos(node.nodeId()))) return EntryResult.NOT_ARRIVED;
        if (!manager.beginBattleNode(instance.getInstanceId(), node.nodeId(), keyStack)) return EntryResult.REJECTED;
        int players = manager.countPresentPlayers(instance, player.server);
        instance.setNodePlayerCount(node.nodeId(), Math.clamp(players, 1, ModEquipmentConfig.DUNGEON_SCALING_PLAYER_CAP.get()));
        DungeonSettlementService.captureStartingFollowers(player.serverLevel(), instance, node);
        if (instance.legacyLayout()) serve(player, instance, node);
        return EntryResult.ARRIVED;
    }

    static void serve(ServerPlayer player, DungeonInstance instance, NodeData node) {
        String id = node.nodeId();
        if (instance.getState() != DungeonInstance.State.ACTIVE || !instance.hasEnteredNode(id)
                || instance.getClearedNodes().contains(id) || player.isSpectator() || !player.isAlive()) return;
        var costs = new java.util.LinkedHashMap<Item, Integer>();
        for (var cost : node.cost()) {
            Item item = cost.resolvedItem();
            if (item == null || cost.count() <= 0) return;
            costs.merge(item, cost.count(), Math::addExact);
        }
        for (var cost : costs.entrySet()) {
            if (countItem(player, cost.getKey()) < cost.getValue()) {
                player.sendSystemMessage(Component.translatable("dungeon.piranportr.insufficient_cost",
                        cost.getValue(), cost.getKey().getDescription()));
                return;
            }
        }
        // 先扣除费用，再提交节点结算；出口创建失败时立即回滚，避免节点已清而费用未扣。
        costs.forEach((item, amount) -> removeItems(player, item, amount));
        player.getInventory().setChanged();
        BlockPos exit = instance.getPlayerSpawnPos(id).offset(36, 0, 0);
        var portal = com.piranport.dungeon.block.PortalStructureHelper.buildPortalStructure(
                player.serverLevel(), exit, instance.getInstanceId(), id);
        if (portal == null || !instance.getClearedNodes().contains(id)) {
            costs.forEach((item, amount) -> player.getInventory().add(new ItemStack(item, amount)));
            player.getInventory().setChanged();
            player.sendSystemMessage(Component.translatable("dungeon.piranportr.station.settlement_failed"));
            return;
        }
        if (node.type() == NodeData.NodeType.RESOURCE) {
            player.sendSystemMessage(Component.translatable("dungeon.piranportr.resource_collected"));
        } else if (!node.costMessage().isEmpty()) player.sendSystemMessage(Component.literal(node.costMessage()));
    }

    private static BattleSetup prepareBattleNode(ServerLevel level, DungeonInstance instance,
                                                  NodeData node, ServerPlayer player,
                                                  ItemStack keyStack, EntryFormation formation) {
        ServerLevel dungeonLevel = DungeonEventHandler.getDungeonLevel(level.getServer());
        if (dungeonLevel == null) {
            PiranPort.LOGGER.error("Dungeon dimension not found!");
            player.sendSystemMessage(Component.literal("Error: Dungeon dimension not available"));
            return null;
        }

        if (instance.hasEnteredNode(node.nodeId())) {
            teleportToNode(player, instance, node.nodeId(), instance.getPlayerSpawnPos(node.nodeId()), player.getYRot(), formation);
            return null;
        }
        DungeonInstanceManager mgr = DungeonInstanceManager.get(level);
        if (!instance.getInstanceId().equals(com.piranport.dungeon.key.DungeonKeyItem.getInstanceId(keyStack))) return null;
        teleportToNode(player, instance, node.nodeId(), instance.getPlayerSpawnPos(node.nodeId()), player.getYRot(), formation);
        if (player.serverLevel()!=dungeonLevel || DungeonNodeBoundary.tile(player.blockPosition())
                != DungeonNodeBoundary.tile(instance.getNodeSpawnPos(node.nodeId()))) return null;
        if (!mgr.beginBattleNode(instance.getInstanceId(), node.nodeId(), keyStack)) return null;

        // 副本/22 §五：节点首次激活时锁定在线人数；后续进出不回溯本节点难度。
        // 快照按「缩放钳制」封顶（global.dungeon_scaling.scaling_player_cap），不是进本门槛——
        // 门槛决定能进来几人，钳制只决定强度按几人算，两者独立。
        // 同一瞬间快照波数：固定任务波数。脚本节点自管流程，波数恒为 1。
        int scalingCap = ModEquipmentConfig.DUNGEON_SCALING_PLAYER_CAP.get();
        int players = Math.max(1, Math.min(scalingCap, mgr.countPresentPlayers(instance, player.server)));
        instance.setNodePlayerCount(node.nodeId(), players);
        boolean scripted = node.script() != null && !node.script().isEmpty();
        instance.setNodeWaveTotal(node.nodeId(), scripted ? 1
                : com.piranport.dungeon.instance.DungeonScaling.waveCount(node.waves(), players));
        instance.setNodeWave(node.nodeId(), 1);
        mgr.setDirty();

        if (node.type() == NodeData.NodeType.BOSS) {
            DungeonBossBroadcast.announceBossNode(player.server, instance, node);
        }

        // 玩家自行进入，不将历史参与者从主世界或其他副本强制传送过来。
        List<ServerPlayer> toTeleport = List.of(player);
        List<UUID> playerUuids = List.of(player.getUUID());
        DungeonSettlementService.captureStartingFollowers(dungeonLevel, instance, node);

        return new BattleSetup(dungeonLevel, toTeleport, playerUuids);
    }

    private static void prepareNonBattleTerrain(DungeonInstance instance, NodeData node, ServerPlayer player, EntryFormation formation) {
        ServerLevel dungeonLevel = DungeonEventHandler.getDungeonLevel(player.server);
        if (dungeonLevel == null) return;
        teleportToNode(player, instance, node.nodeId(), instance.getPlayerSpawnPos(node.nodeId()), player.getYRot(), formation);
    }

    /** 所有重返路径共用副本维度与 HUD 同步；不改变正在运行脚本的当前节点。 */
    public static void teleportToNode(ServerPlayer player, DungeonInstance instance,
                                     String nodeId, BlockPos spawn, float yaw) {
        var level = DungeonEventHandler.getDungeonLevel(player.server);
        var offset = spawn.subtract(instance.getNodeSpawnPos(nodeId));
        if (level == null || !com.piranport.dungeon.instance.ArenaSnapshots.prepare(level, instance, nodeId)) return;
        teleportToNode(player, instance, nodeId, instance.getNodeSpawnPos(nodeId).offset(offset), yaw, null);
    }

    static void teleportToNode(ServerPlayer player, DungeonInstance instance, String nodeId,
                               BlockPos spawn, float yaw, EntryFormation formation) {
        ServerLevel dungeonLevel = DungeonEventHandler.getDungeonLevel(player.server);
        if (dungeonLevel == null || !instance.readyForPlay(nodeId)
                || instance.pooled() && !nodeId.equals(instance.nodeAt(spawn))) return;
        // 入口平台由地形管线生成，进入时不能覆写地图。
        boolean entering = DungeonInstanceManager.get(player.serverLevel()).getInstanceForPlayer(player) != instance;
        if (entering) DungeonBranchRouter.onReentry(player, instance);
        // 回城卷轴是「副本内逃生」道具，只在玩家首次进入时发一次；
        // 重返节点（已在实例里）不再发，避免反复进出刷卷轴。
        if (entering && !hasTownScroll(player)) {
            ItemStack scroll = new ItemStack(ModItems.TOWN_SCROLL.get());
            if (!player.getInventory().add(scroll)) player.drop(scroll, false);
        }
        var previous = player.position();
        var followers = entering
                ? formation == null ? List.<com.piranport.npc.shipgirl.ShipGirlEntity>of() : formation.followers()
                : com.piranport.npc.follower.DungeonFollowerManager.getFollowers(
                        dungeonLevel, instance.getInstanceId(), player.getUUID()).stream()
                        .filter(girl -> com.piranport.dungeon.instance.DungeonNodeBoundary.tile(girl.blockPosition())
                                == com.piranport.dungeon.instance.DungeonNodeBoundary.tile(player.blockPosition())).toList();
        var anchor = entering && formation != null ? formation.anchor() : null;
        player.stopRiding();
        com.piranport.dungeon.instance.DungeonNodeBoundary.assignPlayerTile(player, spawn);
        if (!instance.legacyLayout() && spawn.equals(instance.getPlayerSpawnPos(nodeId))) {
            var map = DungeonRegistry.INSTANCE.stageFor(instance);
            var destination = map == null ? null : map.nodes().get(nodeId);
            yaw = destination != null && (destination.type() == NodeData.NodeType.COST
                    || destination.type() == NodeData.NodeType.RESOURCE) ? 0 : -90;
        }
        player.teleportTo(dungeonLevel, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5,
                yaw, player.getXRot());
        if (player.serverLevel()!=dungeonLevel || DungeonNodeBoundary.tile(player.blockPosition())!=DungeonNodeBoundary.tile(spawn)) {
            if (player.serverLevel()==dungeonLevel) DungeonNodeBoundary.assignPlayerTile(player,player.blockPosition());
            else DungeonNodeBoundary.clearPlayerTile(player);
            return;
        }
        DungeonInstanceManager.get(dungeonLevel).recordEntry(instance, player.getUUID(),
                player.level().dimension(), player.blockPosition());
        player.setPortalCooldown();
        com.piranport.npc.follower.DungeonFollowerManager.moveToNode(
                dungeonLevel, instance, followers, previous, spawn, anchor);
        // 死亡快照兜底：玩家重新到达未通关节点时，若上次死亡抓拍的剩余敌人已不在，
        // 等区块实体加载完成后按原 UUID 补刷（普通 BATTLE/BOSS 节点）。
        com.piranport.dungeon.instance.DungeonNodeSnapshotService.scheduleRestore(
                dungeonLevel, instance, nodeId);
        StageData stage = DungeonRegistry.INSTANCE.stageFor(instance);
        NodeData node = stage == null ? null : stage.nodes().get(nodeId);
        String objectiveKey = node == null ? "" : NodeCaption.objectiveKey(stage, node);
        if (node != null && node.type() == NodeData.NodeType.RESOURCE
                && (instance.hasOpenExit(nodeId) || shouldOpenSupplyExit(instance, node, player.getUUID()))) {
            objectiveKey = instance.getClearedNodes().contains(nodeId)
                    ? "" : "dungeon.piranportr.optional_supply";
        }
        String sceneKey = NodeCaption.sceneKey(WeatherRuntime.effectiveScene(dungeonLevel, instance, nodeId));
        PacketDistributor.sendToPlayer(player, new DungeonStatePayload(
                stage == null ? instance.getStageId() : stage.displayName(),
                stage == null ? nodeId : stage.nodeLabel(nodeId), instance.getElapsedMillis(),
                objectiveKey, sceneKey));
        DungeonInstanceManager.get(dungeonLevel).refreshPlayerPresence(player.server);
        if (entering && stage != null && formation != null) {
            com.piranport.npc.follower.FollowerSummonPool.deploy(player, instance, stage, anchor, formation.recruits());
        }
    }

    private static EntryResult handleBattleNode(ServerLevel level, DungeonInstance instance,
                                          NodeData node, ServerPlayer player, ItemStack keyStack, EntryFormation formation) {
        BattleSetup setup = prepareBattleNode(level, instance, node, player, keyStack, formation);
        if (setup == null) return EntryResult.REJECTED;
        if (!node.defense() && (node.escort() == null || instance.legacyLayout())) {
            NodeBattleField.spawnEnemies(setup.dungeonLevel(), instance, node);
        }
        com.piranport.dungeon.escort.EscortRuntime.spawnTransport(setup.dungeonLevel(), instance, node);
        return EntryResult.ARRIVED;
    }

    private static EntryResult handleScriptedBattleNode(ServerLevel level, DungeonInstance instance,
                                                   NodeData node, StageData stage,
                                                   ServerPlayer player, ItemStack keyStack, EntryFormation formation) {
        BattleSetup setup = prepareBattleNode(level, instance, node, player, keyStack, formation);
        if (setup == null) return EntryResult.REJECTED;

        StageData stageData = DungeonRegistry.INSTANCE.stageFor(instance);
        String displayName = stageData != null ? stageData.displayName() : instance.getStageId();

        if ("artillery_intro".equals(node.script())) {
                var script = new com.piranport.dungeon.script.ArtilleryIntroScript(
                        instance, node.nodeId(), displayName, setup.playerUuids());
                com.piranport.dungeon.script.DungeonScriptManager.get(level.getServer())
                        .start(instance.getInstanceId(), script);
            } else if ("goldencatcat_activity".equals(node.script())) {
                var script = new com.piranport.dungeon.script.GoldencatcatScript(
                        instance, node.nodeId(), setup.playerUuids());
                script.onStart();
                script.spawnEntities(setup.dungeonLevel());
                com.piranport.dungeon.script.DungeonScriptManager.get(level.getServer())
                        .start(instance.getInstanceId(), script);
            } else if ("ulan_activity".equals(node.script())) {
                var script = new com.piranport.dungeon.script.UlanScript(
                        instance, node.nodeId(), setup.playerUuids());
                script.spawnEntities(setup.dungeonLevel());
                com.piranport.dungeon.script.DungeonScriptManager.get(level.getServer())
                        .start(instance.getInstanceId(), script);
            } else if ("boss_intro".equals(node.script())) {
                var script = new com.piranport.dungeon.script.BossIntroScript(
                        instance, node.nodeId(), displayName, setup.playerUuids(), node.enemies());
                com.piranport.dungeon.script.DungeonScriptManager.get(level.getServer())
                        .start(instance.getInstanceId(), script);
            } else {
                PiranPort.LOGGER.warn("Unknown script: {}", node.script());
                NodeBattleField.spawnEnemies(setup.dungeonLevel(), instance, node);
            }
        return EntryResult.ARRIVED;
    }

    /** 玩家背包（含副手栏，Inventory.items 为主栏）是否已持有回城卷轴。 */
    private static boolean hasTownScroll(ServerPlayer player) {
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(ModItems.TOWN_SCROLL.get())) return true;
        }
        return false;
    }

    private static int countItem(ServerPlayer player, Item item) {
        Inventory inv = player.getInventory();
        int count = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.getItem() == item) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static void removeItems(ServerPlayer player, Item item, int amount) {
        Inventory inv = player.getInventory();
        int remaining = amount;
        for (int i = 0; i < inv.getContainerSize() && remaining > 0; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.getItem() == item) {
                int take = Math.min(remaining, stack.getCount());
                stack.shrink(take);
                remaining -= take;
            }
        }
    }
}
