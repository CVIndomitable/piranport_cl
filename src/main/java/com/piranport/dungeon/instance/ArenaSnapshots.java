package com.piranport.dungeon.instance;

import com.piranport.PiranPort;
import com.piranport.dungeon.entity.DungeonPortalEntity;
import com.piranport.dungeon.event.DungeonEventHandler;
import com.piranport.npc.shipgirl.ShipGirlEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.*;

/** 固定布局的实体清单与租用记录同档保存。旧场地不加入池，带外部资产的场地保留原位。 */
@EventBusSubscriber(modid = PiranPort.MOD_ID)
public final class ArenaSnapshots {
    private static final String OWNER = "PiranArenaOwner";
    private static final String EPOCH = "PiranArenaEpoch";
    private ArenaSnapshots() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void pause(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        Entity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level) || !DungeonNodeBoundary.applies(level)
                || entity instanceof Player || entity instanceof ShipGirlEntity) return;
        var instance = DungeonInstanceManager.get(level).at(entity.blockPosition());
        if (instance == null || !instance.pooled()) return;
        String node = instance.nodeAt(entity.blockPosition());
        if (node != null && (instance.getState() == DungeonInstance.State.SUSPENDED || !instance.running(node))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !DungeonNodeBoundary.applies(level)
                || event.getEntity() instanceof Player) return;
        var manager = DungeonInstanceManager.get(level);
        Entity entity = event.getEntity();
        var instance = manager.at(entity.blockPosition());
        var data = entity.getPersistentData();
        if (event.loadedFromDisk() && data.hasUUID(OWNER)) {
            // 区块晚到的旧副本已封存，不能跟随下一位租户重新出现。
            if (instance == null || !instance.getInstanceId().equals(data.getUUID(OWNER))
                    || instance.epoch() != data.getLong(EPOCH) || instance.parked().containsKey(entity.getUUID())) {
                event.setCanceled(true);
                return;
            }
        }
        if (instance == null || !instance.pooled()) return;
        if (entity instanceof DungeonPortalEntity door && !instance.getInstanceId().equals(door.getInstanceId())) {
            event.setCanceled(true);
            return;
        }
        if (event.loadedFromDisk() && !data.hasUUID(OWNER)) instance.pin();
        data.putUUID(OWNER, instance.getInstanceId());
        data.putLong(EPOCH, instance.epoch());
        if (instance.unloaded.remove(entity.getUUID()) != null) manager.setDirty();
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !DungeonNodeBoundary.applies(level)
                || event.getEntity() instanceof Player) return;
        Entity entity = event.getEntity();
        var manager = DungeonInstanceManager.get(level);
        var instance = manager.at(entity.blockPosition());
        if (instance == null || !instance.pooled() || instance.parked().containsKey(entity.getUUID())) return;
        if (entity.getRemovalReason() == Entity.RemovalReason.UNLOADED_TO_CHUNK) {
            CompoundTag state = snapshot(instance, entity);
            if (state == null) instance.pin();
            else instance.unloaded.put(entity.getUUID(), state);
            manager.setDirty();
        }
    }

    private static CompoundTag snapshot(DungeonInstance instance, Entity entity) {
        if (entity.isPassenger() || entity.isVehicle() || entity instanceof ShipGirlEntity
                || !instance.isInsideUsableArea(entity.blockPosition())) return null;
        var data = entity.getPersistentData();
        if (!data.hasUUID(OWNER) || !instance.getInstanceId().equals(data.getUUID(OWNER))
                || data.getLong(EPOCH) != instance.epoch()) return null;
        try {
            CompoundTag state = new CompoundTag();
            if (!entity.save(state)) {
                if (entity.getRemovalReason() != Entity.RemovalReason.UNLOADED_TO_CHUNK) return null;
                state.putString("id", EntityType.getKey(entity.getType()).toString());
                entity.saveWithoutId(state);
            }
            return state.hasUUID("UUID") && state.contains("id") ? state : null;
        } catch (RuntimeException failure) {
            PiranPort.LOGGER.error("副本实体无法封存，保留场地 {}", instance.getInstanceId(), failure);
            return null;
        }
    }

    @SubscribeEvent
    public static void idle(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (server.getTickCount() % 20 != 0) return;
        var level = DungeonEventHandler.getDungeonLevel(server);
        if (level == null) return;
        var manager = DungeonInstanceManager.get(level);
        for (var instance : manager.tenants()) {
            if (instance.pinned || !instance.parked().isEmpty()) continue;
            if (instance.getState() == DungeonInstance.State.ACTIVE
                    || TerrainEntryQueue.get(server).waitingFor(instance.getInstanceId())
                    || level.players().stream().anyMatch(p -> manager.at(p.blockPosition()) == instance)) {
                instance.idleSeconds = 0;
                continue;
            }
            if (++instance.idleSeconds < 3) continue;
            freeze(level, manager, instance);
        }
    }

    private static void freeze(ServerLevel level, DungeonInstanceManager manager, DungeonInstance instance) {
        var states = new LinkedHashMap<>(instance.unloaded);
        List<Entity> live = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (manager.at(entity.blockPosition()) != instance) continue;
            if (entity instanceof Player || entity instanceof ShipGirlEntity || !entity.isAlive()) return;
            var state = snapshot(instance, entity);
            if (state == null || states.putIfAbsent(entity.getUUID(), state) != null) {
                PiranPort.LOGGER.warn("副本 {} 有无法封存的实体 {}，暂停复用", instance.getInstanceId(), entity.getUUID());
                instance.pin();
                manager.setDirty();
                return;
            }
            live.add(entity);
        }
        instance.parked().putAll(states);
        instance.unloaded.clear();
        manager.setDirty();
        // 在同一服务器线程先持久化所有原件，再撤销旧对象。未能写回则保留场地。
        try {
            var storage = level.getServer().overworld().getDataStorage();
            storage.save();
            // NeoForge 默认异步落盘并记录而不抛出 IO 错误，必须等待并回读相同版本。
            net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
            var record = storage.readTagFromDisk("piranport_instances", null, 0);
            boolean verified = false;
            for (var raw : record.getCompound("data").getList("Instances", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                CompoundTag saved = (CompoundTag) raw;
                if (instance.getInstanceId().equals(saved.getUUID("InstanceId"))) {
                    verified = saved.equals(instance.save());
                    break;
                }
            }
            if (!verified) throw new java.io.IOException("场地存档回读不一致");
        } catch (RuntimeException | java.io.IOException failed) {
            instance.parked().clear();
            instance.unloaded.putAll(states);
            for (var entity : live) instance.unloaded.remove(entity.getUUID());
            instance.pin();
            manager.setDirty();
            PiranPort.LOGGER.error("副本场地保存失败 {}", instance.getInstanceId(), failed);
            return;
        }
        // 箱船的 discard 会把库存抛在原地。按卸载移除，禁止触发销毁掉落。
        for (var entity : live) entity.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        manager.release(instance);
    }

    public static boolean restore(ServerLevel level, DungeonInstance instance) {
        if (!instance.pooled()) return true;
        if (!instance.leased()) return false;
        instance.idleSeconds = 0;
        TerrainGenerationPipeline.registerPlans(level, instance);
        if (instance.parked().isEmpty()) return true;
        var manager = DungeonInstanceManager.get(level);
        var budget = TerrainWorkBudget.get(level);
        boolean ready = true;
        for (var state : instance.parked().values()) {
            BlockPos pos = DungeonNodeSnapshotService.readPos(state);
            if (pos == null || manager.at(pos) != instance) return false;
            ChunkPos chunk = new ChunkPos(pos);
            if (!level.areEntitiesLoaded(chunk.toLong()) || level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null) {
                budget.enqueue(level, instance.getInstanceId(), chunk, false);
                ready = false;
            }
        }
        if (!ready) return false;
        for (var id : List.copyOf(instance.parked().keySet())) {
            var state = instance.parked().get(id);
            Entity existing = level.getEntity(id);
            if (existing != null) return false;
            var entity = EntityType.create(state.copy(), level).orElse(null);
            if (entity == null || !entity.getUUID().equals(id)) return false;
            DungeonNodeSnapshotService.ensureFleetGroup(level, entity);
            if (!level.addFreshEntity(entity)) return false;
            instance.parked().remove(id);
            budget.complete(level.getChunkSource(), entity.chunkPosition());
            manager.setDirty();
        }
        return true;
    }
}
