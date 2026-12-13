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
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.ChestBoat;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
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

    static void spawn(ServerLevel level, DungeonInstance instance, StageData stage, NodeData node, BlockPos exit) {
        if (node.rewards().isEmpty()) return;
        double scale = DungeonScaling.effectiveDifficulty(node.difficultyScale(), stage.difficultyScale());

        UUID instanceId = instance.getInstanceId();
        UUID raftId = UUID.randomUUID();
        BlockPos pos = new BlockPos(exit.getX(), DungeonConstants.SPAWN_Y, exit.getZ() + 5);
        DungeonRaftRewards data = DungeonRaftRewards.get(level);
        data.activate(instanceId, node.nodeId(), raftId, instance.getPlayerUuids(),
                () -> RewardDispatcher.rollShare(node.rewards(), scale, level.getRandom()));
        data.queueSpawn(instanceId, raftId, pos);
        if (!place(level, instanceId, raftId, pos)) {
            PiranPort.LOGGER.warn("Reward raft pending retry for {} / {}", instanceId, node.nodeId());
        }
    }

    // 旧存档仅保存实体 UUID，在实体加载时按节点格补记归属。
    private static void bindLegacy(DungeonRaftRewards data, DungeonInstance instance, UUID raft, BlockPos pos) {
        if (instance == null) return;
        for (String node : instance.getClearedNodes()) {
            if (DungeonNodeBoundary.tile(pos) == DungeonNodeBoundary.tile(instance.getNodeSpawnPos(node))) {
                data.bindLegacy(instance.getInstanceId(), raft, node);
                return;
            }
        }
    }

    static boolean restart(ServerLevel level, DungeonInstance instance) {
        var data = DungeonRaftRewards.get(level);
        UUID id = instance.getInstanceId();
        for (UUID raft : data.unassigned(id)) {
            Entity entity = level.getEntity(raft);
            if (entity != null) bindLegacy(data, instance, raft, entity.blockPosition());
            else for (var task : data.pendingSpawns()) {
                if (task.raft().equals(raft)) bindLegacy(data, instance, raft, task.pos());
            }
        }
        return data.restart(id);
    }

    private static boolean place(ServerLevel level, UUID instance, UUID id, BlockPos pos) {
        ChestBoat raft = new ChestBoat(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        raft.setUUID(id);
        raft.setVariant(Boat.Type.BAMBOO);
        raft.getPersistentData().putUUID(INSTANCE_ID, instance);
        if (!level.addFreshEntity(raft)) return false;
        DungeonRaftRewards.get(level).spawned(id);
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
            if (!level.areEntitiesLoaded(ChunkPos.asLong(task.pos()))
                    || !level.isPositionEntityTicking(task.pos())) continue;
            Entity existing = level.getEntity(task.raft());
            if (existing == null) place(level, task.instance(), task.raft(), task.pos());
            else if (task.instance().equals(instanceId(existing))) data.spawned(task.raft());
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
        var data = DungeonRaftRewards.get(level);
        if (data.unassigned(id).contains(event.getEntity().getUUID())) {
            bindLegacy(data, DungeonInstanceManager.get(level).getInstance(id), event.getEntity().getUUID(),
                    event.getEntity().blockPosition());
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
        DungeonInstance instance = DungeonInstanceManager.get(level).getInstanceForPlayer(player);
        if (instance == null || !id.equals(instance.getInstanceId()) || !player.isAlive() || player.isSpectator()) return;

        DungeonRaftRewards data = DungeonRaftRewards.get(level);
        if (!data.contains(id, raft.getUUID())) return;
        UUID playerId = player.getUUID();
        DungeonRaftRewards.Share share = data.shares(id, raft.getUUID()).get(playerId);
        player.openMenu(new SimpleMenuProvider((menuId, inventory, owner) -> {
            // A previous menu has already closed by the time the provider runs.
            if (share != null && share.open()) {
                return new RewardMenu(menuId, inventory, share, raft, () -> {
                    if (data.contains(id, raft.getUUID())) drop(raft, share);
                });
            }
            // An opened share can still contain items after an interrupted server session.
            if (share != null) drop(raft, share);
            return new RewardMenu(menuId, inventory, new SimpleContainer(27), raft, () -> {});
        }, Component.translatable("item.minecraft.bamboo_chest_raft")));
    }

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        Entity raft = event.getEntity();
        if (!(raft instanceof ChestBoat) || raft.tickCount % 10 != 0
                || !(raft.level() instanceof ServerLevel level)) return;
        UUID id = instanceId(raft);
        if (id == null) return;
        var shares = DungeonRaftRewards.get(level).shares(id, raft.getUUID());
        for (ServerPlayer player : level.players()) {
            DungeonRaftRewards.Share share = shares.get(player.getUUID());
            if (share != null && !share.opened() && player.distanceToSqr(raft) < 128 * 128) {
                level.sendParticles(player, ParticleTypes.SMOKE, true, raft.getX(), raft.getY() + 1,
                        raft.getZ(), 6, 0.3, 0.2, 0.3, 0.02);
            }
        }
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        Entity raft = event.getEntity();
        UUID id = instanceId(raft);
        Entity.RemovalReason reason = raft.getRemovalReason();
        if (id != null && reason != null && reason.shouldDestroy()
                && event.getLevel() instanceof ServerLevel level) {
            // 重置先停用旧筏，queueSpawn 对已清理记录无效。异常移除只补实体，不掉落个人库存。
            DungeonRaftRewards.get(level).queueSpawn(id, raft.getUUID(), raft.blockPosition());
        }
    }

    private static void drop(Entity raft, SimpleContainer share) {
        for (ItemStack stack : share.removeAllItems()) raft.spawnAtLocation(stack, 0.3f);
    }

    private static final class RewardMenu extends ChestMenu {
        private final Entity raft;
        private final Runnable onClose;

        RewardMenu(int id, Inventory inventory, SimpleContainer container, Entity raft, Runnable onClose) {
            super(container.getContainerSize() <= 27 ? MenuType.GENERIC_9x3 : MenuType.GENERIC_9x6,
                    id, inventory, container, container.getContainerSize() <= 27 ? 3 : 6);
            this.raft = raft;
            this.onClose = onClose;
        }

        @Override
        protected Slot addSlot(Slot slot) {
            if (slot.container == getContainer()) {
                slot = new Slot(slot.container, slot.getContainerSlot(), slot.x, slot.y) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return false;
                    }
                };
            }
            return super.addSlot(slot);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return index < getRowCount() * 9 ? super.quickMoveStack(player, index) : ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return player.level() == raft.level() && raft.isAlive() && player.distanceToSqr(raft) <= 64;
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            onClose.run();
        }
    }
}
