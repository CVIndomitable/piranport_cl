package com.piranport.dungeon.event;

import static com.piranport.config.ModEquipmentConfig.FOLLOWERS_ENABLED;

import com.piranport.combat.TransformationManager;
import com.piranport.npc.follower.DeployedFollowers;
import com.piranport.npc.follower.DungeonFollowerManager;
import com.piranport.npc.follower.FollowerFormation.Member;
import com.piranport.npc.follower.FollowerSummonPool;
import com.piranport.npc.follower.StageFormationInfo;
import static com.piranport.npc.follower.FollowerFormation.report;
import static com.piranport.npc.follower.FollowerFormation.resolve;
import static com.piranport.npc.follower.FollowerFormation.status;

import com.piranport.dungeon.block.DungeonCheckpointBlock;
import com.piranport.dungeon.block.DungeonLecternBlockEntity;
import com.piranport.dungeon.data.DungeonRegistry;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.dungeon.key.DungeonKeyItem;
import com.piranport.dungeon.network.FormationActionPayload;
import com.piranport.dungeon.network.OpenContinueScreenPayload;
import com.piranport.item.ShipGirlCoreItem;
import com.piranport.npc.shipgirl.ShipGirlEntity;
import com.piranport.npc.shipgirl.ShipGirlRoster;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class DungeonFormationController {
    private DungeonFormationController() {}

    private static boolean nearby(ServerPlayer player, BlockPos pos) {
        return player.isAlive() && !player.isSpectator() && player.serverLevel().hasChunkAt(pos)
                && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64;
    }

    public static void openLectern(ServerPlayer player, BlockPos pos) {
        FollowerSummonPool.close(player);
        sendLectern(player, pos);
    }

    private static StageData boundStage(ServerPlayer player, DungeonLecternBlockEntity lectern) {
        var key = lectern.getKeyStack();
        var id = DungeonKeyItem.getInstanceId(key);
        if (id == null) return DungeonRegistry.INSTANCE.getStage(DungeonKeyItem.resolveStageId(key));
        var instance = DungeonInstanceManager.get(player.serverLevel()).getInstance(id);
        return instance == null ? null : DungeonRegistry.INSTANCE.stageFor(instance);
    }

    private static void sendLectern(ServerPlayer player, BlockPos pos) {
        if (!(player.serverLevel().getBlockEntity(pos) instanceof DungeonLecternBlockEntity lectern)) return;
        var stage = boundStage(player, lectern);
        if (stage == null) return;
        if (!FOLLOWERS_ENABLED.get()) {
            send(player, pos, false, List.of(), stage);
            return;
        }
        var members = new ArrayList<Member>();
        var seen = new HashSet<UUID>();
        for (var entry : DeployedFollowers.get(player.server).owned(player.getUUID())) {
            var girl = player.serverLevel().getEntity(entry.identity()) instanceof ShipGirlEntity loaded ? loaded : null;
            members.add(girl == null
                    ? member(entry, "far", 0)
                    : member(girl.deploymentEntry(), status(girl, pos), roles(girl)));
            seen.add(entry.identity());
        }
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var data = ShipGirlCoreItem.ownedState(player, inventory.getItem(i));
            if (data == null || !seen.add(data.getUUID("Identity"))) continue;
            members.add(new Member(data.getUUID("Identity"), data.getString("Character"), data.getInt("Level"),
                    (int) data.getDouble("Affection"), (int) Math.ceil(data.getFloat("Health")), "core", 0));
        }
        send(player, pos, false, members, stage);
    }

    private static Member member(DeployedFollowers.Entry entry, String status, int roles) {
        return new Member(entry.identity(), entry.character(), entry.level(), entry.affection(),
                (int) Math.ceil(entry.health()), status, roles);
    }

    private static int roles(ShipGirlEntity girl) {
        return roleFlags(girl.getFollowerRoles());
    }

    private static int roleFlags(Set<String> roles) {
        return (roles.contains("反潜") ? 1 : 0) | (roles.contains("防空") ? 2 : 0)
                | (roles.contains("侦察") ? StageFormationInfo.RECON : 0)
                | (roles.contains("声呐") ? StageFormationInfo.SONAR : 0);
    }

    private static void send(ServerPlayer player, BlockPos pos, boolean checkpoint, List<Member> members, StageData stage) {
        var sorted = members.stream().sorted(Comparator.comparing(Member::character).thenComparing(Member::id)).toList();
        var equipment = PlayerBranchEquipment.read(player, TransformationManager.findTransformedCore(player));
        PacketDistributor.sendToPlayer(player, new OpenContinueScreenPayload(pos, checkpoint, sorted,
                StageFormationInfo.from(stage, roleFlags(equipment.roles())
                        | (equipment.depthCharges() ? StageFormationInfo.DEPTH : 0))));
    }

    public static void handle(ServerPlayer player, FormationActionPayload request) {
        BlockPos pos = request.pos();
        if (!nearby(player, pos)) return;
        if (DungeonEventHandler.isInDungeon(player)) {
            if (FOLLOWERS_ENABLED.get()) checkpointAction(player, request);
            return;
        }
        if (!(player.serverLevel().getBlockEntity(pos) instanceof DungeonLecternBlockEntity lectern)
                || !lectern.hasKey()) return;
        switch (request.action()) {
            case "deploy" -> {
                if (!FOLLOWERS_ENABLED.get() || request.followers().size() != 1
                        || !player.level().dimension().equals(Level.OVERWORLD)) return;
                var inventory = player.getInventory();
                for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                    var stack = inventory.getItem(slot);
                    var data = ShipGirlCoreItem.ownedState(player, stack);
                    if (data == null || !data.getUUID("Identity").equals(request.followers().getFirst())) continue;
                    var place = player.blockPosition().relative(player.getDirection(), 2);
                    if (!ShipGirlCoreItem.deploy(player, stack, place)) report(player, "deploy_failed");
                    break;
                }
                sendLectern(player, pos);
            }
            case "enter", "continue" -> prepareEntry(player, request, lectern);
            default -> { }
        }
    }

    private static void prepareEntry(ServerPlayer player, FormationActionPayload request, DungeonLecternBlockEntity lectern) {
        var stage = boundStage(player, lectern);
        if (stage == null) return;
        // 旧界面的选人失效，仍沿用同一套钥匙、续关和回访校验。
        List<UUID> selected = FOLLOWERS_ENABLED.get() ? request.followers() : List.of();
        if (resolve(player, request.pos(), selected) == null) {
            report(player, "changed");
            sendLectern(player, request.pos());
            return;
        }
        var key = lectern.getKeyStack().copy();
        var instanceId = DungeonKeyItem.getInstanceId(key);
        var instance = instanceId == null ? null : DungeonInstanceManager.get(player.serverLevel()).getInstance(instanceId);
        var origin = GlobalPos.of(player.level().dimension(), request.pos());
        int slots = DungeonFollowerManager.PRIVATE_SLOTS - selected.size();
        if (instance != null && instance.getState() == DungeonInstance.State.COMPLETED) slots = 0;
        FollowerSummonPool.plan(player, stage, slots, false,
                recruits -> {
                    if (player.level().dimension() != origin.dimension() || !nearby(player, origin.pos())
                            || player.serverLevel().getBlockEntity(origin.pos()) != lectern
                            || !DungeonKeyItem.resolveStageId(key).equals(DungeonKeyItem.resolveStageId(lectern.getKeyStack()))
                            || !java.util.Objects.equals(instanceId, DungeonKeyItem.getInstanceId(lectern.getKeyStack()))) return;
                    DungeonEntryService.enter(player, request.pos(), request.action().equals("continue"),
                            request.node().isEmpty() ? null : request.node(),
                            selected, recruits);
                });
    }

    private record Checkpoint(DungeonInstance instance, StageData stage, List<ShipGirlEntity> followers) {}

    private static Checkpoint checkpoint(ServerPlayer player, BlockPos pos) {
        if (!nearby(player, pos) || !DungeonEventHandler.isInDungeon(player)) return null;
        var instance = DungeonInstanceManager.get(player.serverLevel()).getInstanceForPlayer(player);
        if (instance == null || instance.getState() != DungeonInstance.State.ACTIVE
                || DungeonSettlementService.isCounting(instance, instance.nodeAt(pos))) return null;
        var stage = DungeonRegistry.INSTANCE.stageFor(instance);
        if (stage == null) return null;
        boolean reached = stage.checkpoints().stream().anyMatch(data ->
                instance.hasReachedCheckpoint(player.getUUID(), data.id())
                        && DungeonEntryRules.checkpointPosition(instance, data).equals(pos));
        if (!reached) return null;
        long tile = DungeonNodeBoundary.tile(pos);
        var followers = DungeonFollowerManager.getFollowers(player.serverLevel(), instance.getInstanceId(), player.getUUID())
                .stream().filter(girl -> DungeonNodeBoundary.tile(girl.blockPosition()) == tile).toList();
        return new Checkpoint(instance, stage, followers);
    }

    public static void openCheckpoint(ServerPlayer player, BlockPos pos) {
        if (!FOLLOWERS_ENABLED.get()) return;
        Checkpoint checkpoint = checkpoint(player, pos);
        if (checkpoint == null) {
            report(player, "checkpoint_blocked");
            return;
        }
        FollowerSummonPool.close(player);
        var members = checkpoint.followers().stream().map(girl -> girl.isRaisedFollower()
                ? member(girl.deploymentEntry(), "raised", roles(girl))
                : new Member(girl.getUUID(), "shipgirl_" + girl.identitySkin(), 0, 0, (int) Math.ceil(girl.getHealth()),
                        "temporary", roles(girl))).toList();
        send(player, pos, true, members, checkpoint.stage());
    }

    private static void checkpointAction(ServerPlayer player, FormationActionPayload request) {
        if (!request.action().equals("reform")) return;
        var point = checkpoint(player, request.pos());
        if (point == null) return;
        Set<UUID> remove = new HashSet<>(request.followers());
        if (!point.followers().stream().map(ShipGirlEntity::getUUID).collect(java.util.stream.Collectors.toSet()).containsAll(remove)) return;
        int slots = DungeonFollowerManager.PRIVATE_SLOTS - DungeonFollowerManager.getFollowers(
                player.serverLevel(), point.instance().getInstanceId(), player.getUUID()).size() + remove.size();
        FollowerSummonPool.plan(player, point.stage(), slots, true, recruits -> {
            var current = checkpoint(player, request.pos());
            if (current == null || current.instance() != point.instance()
                    || !FollowerSummonPool.canAfford(player, recruits)) return;
            var removed = current.followers().stream().filter(girl -> remove.contains(girl.getUUID())).toList();
            if (removed.size() != remove.size()) return;
            int occupied = DungeonFollowerManager.getFollowers(player.serverLevel(),
                    current.instance().getInstanceId(), player.getUUID()).size();
            if (occupied - removed.size() + recruits.size() > DungeonFollowerManager.PRIVATE_SLOTS) return;
            var anchor = player.getData(com.piranport.registry.ModAttachmentTypes.DUNGEON_RETURN).orElse(null);
            if (anchor == null && !recruits.isEmpty()) return;
            for (var girl : removed) {
                if (girl.isRaisedFollower()) girl.packCore(player);
                else girl.discard();
            }
            FollowerSummonPool.deploy(player, current.instance(), current.stage(), anchor, recruits);
        });
    }
}
