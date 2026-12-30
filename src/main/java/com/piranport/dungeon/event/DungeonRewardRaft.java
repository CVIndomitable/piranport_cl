package com.piranport.dungeon.event;

import com.piranport.PiranPort;
import com.piranport.dungeon.DungeonConstants;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.StageData;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.dungeon.instance.DungeonScaling;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import com.piranport.dungeon.saved.DungeonRaftRewards;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.ChestBoat;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.UUID;

@EventBusSubscriber(modid = PiranPort.MOD_ID)
public final class DungeonRewardRaft {
    private static final String INSTANCE_ID = "piranportRewardInstance";

    private DungeonRewardRaft() {}

    static void settle(ServerLevel level, DungeonInstance instance, StageData stage, NodeData node,
                       BlockPos exit, boolean completes) {
        var data = DungeonRaftRewards.get(level);
        UUID id = instance.getInstanceId();
        double scale = DungeonScaling.healthScale(instance.getNodePlayerCount(node.nodeId()));
        data.collect(id, RewardDispatcher.rollShare(node.rewards(), scale, level.getRandom()));
        if (!completes) return;
        BlockPos pos = instance.legacyLayout() ? new BlockPos(exit.getX(), DungeonConstants.SPAWN_Y, exit.getZ() + 5)
                : exit.offset(-12, 0, 12);
        UUID raft = UUID.randomUUID();
        if (data.finish(id, raft, pos, scale, node.nodeId()) && !place(level, id, raft, pos)) {
            PiranPort.LOGGER.warn("Reward raft pending retry for {}", id);
        }
    }

    private static boolean place(ServerLevel level, UUID instance, UUID id, BlockPos pos) {
        ChestBoat raft = new ChestBoat(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        raft.setUUID(id);
        raft.setVariant(Boat.Type.BAMBOO);
        raft.getPersistentData().putUUID(INSTANCE_ID, instance);
        if (!level.addFreshEntity(raft)) return false;
        DungeonRaftRewards.get(level).spawned(instance);
        return true;
    }

    // Retry only the missing entity, never replay settlement or reroll a member's items.
    @SubscribeEvent
    public static void retryPending(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || !level.dimension().equals(DungeonEventHandler.DUNGEON_DIMENSION)
                || level.getGameTime() % 100 != 0) return;
        DungeonRaftRewards data = DungeonRaftRewards.get(level);
        for (var task : data.pendingSpawns()) {
            var owner = DungeonInstanceManager.get(level).getInstance(task.instance());
            var pos = owner == null ? null : task.destination(owner);
            if (pos == null || DungeonInstanceManager.get(level).at(pos) != owner || !level.areEntitiesLoaded(ChunkPos.asLong(pos))
                    || !level.isPositionEntityTicking(pos)) continue;
            Entity existing = level.getEntity(task.raft());
            if (existing == null) place(level, task.instance(), task.raft(), pos);
            else if (task.instance().equals(instanceId(existing))) data.spawned(task.instance());
        }
    }

    private static UUID instanceId(Entity entity) {
        if (entity instanceof ChestBoat && entity.getPersistentData().hasUUID(INSTANCE_ID)) {
            return entity.getPersistentData().getUUID(INSTANCE_ID);
        }
        return null;
    }

    @SubscribeEvent
    public static void protectRewardRaft(EntityInvulnerabilityCheckEvent event) {
        // 原版无敌标记可被创造玩家等绕过；仅对带奖励标记的箱子竹筏覆盖判定。
        if (instanceId(event.getEntity()) != null) event.setInvulnerable(true);
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        UUID id = instanceId(event.getEntity());
        if (id == null || !(event.getLevel() instanceof ServerLevel level)) return;
        if (!DungeonRaftRewards.get(level).contains(id, event.getEntity().getUUID())) {
            event.setCanceled(true);
            return;
        }
        // 新生成和旧存档读入走同一入口。
        event.getEntity().setInvulnerable(true);
    }

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        UUID id = instanceId(event.getTarget());
        if (id == null || !(event.getEntity() instanceof ServerPlayer player)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.CONSUME);
        ChestBoat raft = (ChestBoat) event.getTarget();
        ServerLevel level = player.serverLevel();
        var instance = DungeonInstanceManager.get(level).getInstance(id);
        if (instance == null || instance.getState() != DungeonInstance.State.COMPLETED
                || !player.isAlive() || player.isSpectator() || !DungeonNodeBoundary.sameNode(player, raft)) return;
        var stage = com.piranport.dungeon.data.DungeonRegistry.INSTANCE.stageFor(instance);
        if (stage == null) return;
        var rewards = DungeonRaftRewards.get(level);
        double scale = rewards.rewardScale(id);
        if (!rewards.contains(id, raft.getUUID()) || !player.canInteractWithEntity(raft, 0)
                || DungeonInstanceManager.get(level).getInstanceForPlayer(player) != instance) return;
        var extra = new java.util.ArrayList<ItemStack>();
        MainlineRewardService.rollForRecipient(player, stage, scale, extra);
        int choices = MainlineRewardService.blueprintChoices(stage.stageId()).isEmpty() ? 0 : RewardDispatcher.quantity(1, scale);
        if (!rewards.start(id, raft.getUUID(), player.getUUID(), stage.stageId(), extra, choices)) return;
        raft.discard();
        deliver(player);
        player.sendSystemMessage(Component.translatable("dungeon.piranportr.raft.claimed"));
    }

    @SubscribeEvent
    public static void onLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) deliver(player);
    }

    private static void deliver(ServerPlayer player) {
        DungeonRaftRewards.get(player.serverLevel()).resume(player.getUUID(), stack -> {
            if (stack.isEmpty()) return true;
            player.getInventory().add(stack);
            return stack.isEmpty() || player.drop(stack.copy(), false) != null;
        }, stage -> BlueprintRewardClaims.offer(player, stage));
    }

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        Entity raft = event.getEntity();
        if (raft.tickCount % 10 != 0 || instanceId(raft) == null || !(raft.level() instanceof ServerLevel level)) return;
        level.sendParticles(ParticleTypes.SMOKE, raft.getX(), raft.getY() + 1, raft.getZ(), 6, 0.3, 0.2, 0.3, 0.02);
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        Entity raft = event.getEntity();
        UUID id = instanceId(raft);
        if (raft.getRemovalReason() == null || raft.getRemovalReason() == Entity.RemovalReason.UNLOADED_TO_CHUNK) return;
        if (id != null && raft.level() instanceof ServerLevel level) {
            DungeonRaftRewards.get(level).retry(id, raft.getUUID());
        }
    }
}
