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
        String node = instance == null ? null : instance.nodeAt(entity.blockPosition());
        NodeArena arena = node == null ? null : instance.arenas.get(node);
        if (data.hasUUID(OWNER) && !(entity instanceof ShipGirlEntity && !event.loadedFromDisk())) {
            // 区块晚到的旧副本已封存，不能跟随下一位租户重新出现。
            if (arena == null || !instance.getInstanceId().equals(data.getUUID(OWNER))
                    || arena.epoch != data.getLong(EPOCH) || event.loadedFromDisk() && arena.parked.containsKey(entity.getUUID())) {
                event.setCanceled(true);
                return;
            }
        }
        if (instance == null || !instance.pooled()) return;
        if (entity instanceof DungeonPortalEntity door && (!instance.getInstanceId().equals(door.getInstanceId())
                || !node.equals(door.getNodeId()))) {
            event.setCanceled(true);
            return;
        }
        if (event.loadedFromDisk() && !data.hasUUID(OWNER)) arena.pinned = true;
        data.putUUID(OWNER, instance.getInstanceId());
        data.putLong(EPOCH, arena.epoch);
        if (arena.unloaded.remove(entity.getUUID()) != null) manager.setDirty();
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !DungeonNodeBoundary.applies(level)
                || event.getEntity() instanceof Player) return;
        Entity entity = event.getEntity();
        var manager = DungeonInstanceManager.get(level);
        var instance = manager.at(entity.blockPosition());
        if (instance == null || !instance.pooled()) return;
        String node = instance.nodeAt(entity.blockPosition());
        if (node == null) return;
        var arena = instance.arenas.get(node);
        if (arena == null || arena.parked.containsKey(entity.getUUID())) return;
        // 原版先停止追踪，再设置卸载原因。此时实体已经无法从 getAllEntities 找到。
        if (entity.getRemovalReason() == null || entity.getRemovalReason() == Entity.RemovalReason.UNLOADED_TO_CHUNK) {
            CompoundTag state = snapshot(instance, entity);
            if (state == null) arena.pinned = true;
            else arena.unloaded.put(entity.getUUID(), state);
            manager.setDirty();
        } else if (arena.unloaded.remove(entity.getUUID()) != null) manager.setDirty();
    }

    private static CompoundTag snapshot(DungeonInstance instance, Entity entity) {
        var arena = instance.arenas.get(instance.nodeAt(entity.blockPosition()));
        if (entity.isPassenger() || entity.isVehicle() || entity instanceof ShipGirlEntity
                || !instance.isInsideUsableArea(entity.blockPosition())) return null;
        var data = entity.getPersistentData();
        if (!data.hasUUID(OWNER) || !instance.getInstanceId().equals(data.getUUID(OWNER))
                || data.getLong(EPOCH) != arena.epoch) return null;
        try {
            CompoundTag state = new CompoundTag();
            if (!entity.save(state)) {
                if (entity.getRemovalReason() != Entity.RemovalReason.UNLOADED_TO_CHUNK) return null;
                state.putString("id", EntityType.getKey(entity.getType()).toString());
                entity.saveWithoutId(state);
            }
            return state.hasUUID("UUID") && state.contains("id") ? arena.local(state) : null;
        } catch (RuntimeException failure) {
            PiranPort.LOGGER.error("副本实体无法封存，保留场地 {}", instance.getInstanceId(), failure);
            return null;
        }
    }

    /** 在场保存仅建立磁盘恢复清单，不能改变当前租约或卸掉正在运行的实体。 */
    static CompoundTag recovery(ServerLevel level, DungeonInstanceManager manager) {
        var result = new CompoundTag();
        for (var instance : manager.tenants()) {
            for (var arena : instance.arenas.values()) {
                if (!arena.leased || arena.pinned) continue;
                var backup = new CompoundTag();
                backup.putUUID("Owner", instance.getInstanceId());
                backup.putLong("Epoch", arena.epoch);
                backup.put("Live", new net.minecraft.nbt.ListTag());
                result.put(Long.toString(arena.tile), backup);
            }
        }
        for (var entity : level.getAllEntities()) {
            if (entity instanceof Player) continue;
            String key = Long.toString(DungeonNodeBoundary.tile(entity.blockPosition()));
            if (!result.contains(key)) continue;
            var instance = manager.at(entity.blockPosition());
            var state = snapshot(instance, entity);
            if (state == null || !entity.isAlive()) result.remove(key);
            else result.getCompound(key).getList("Live", net.minecraft.nbt.Tag.TAG_COMPOUND).add(state);
        }
        return result;
    }

    @SubscribeEvent
    public static void idle(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (server.getTickCount() % 20 != 0) return;
        var level = DungeonEventHandler.getDungeonLevel(server);
        if (level == null) return;
        var manager = DungeonInstanceManager.get(level);
        for (var instance : manager.tenants()) {
            for (var entry : instance.arenas.entrySet()) {
                var arena = entry.getValue();
                String node = entry.getKey();
                if (!arena.leased || arena.pinned) continue;
                if (instance.running(node) && instance.getState() == DungeonInstance.State.ACTIVE
                        || TerrainEntryQueue.get(server).waitingFor(instance.getInstanceId(), node)
                        || level.players().stream().anyMatch(p -> DungeonNodeBoundary.tile(p.blockPosition()) == arena.tile)) {
                    arena.idleSeconds = 0;
                    continue;
                }
                if (++arena.idleSeconds >= 3) freeze(level, manager, instance, node, arena);
            }
        }
    }

    private static void freeze(ServerLevel level, DungeonInstanceManager manager, DungeonInstance instance,
                               String node, NodeArena arena) {
        var states = new LinkedHashMap<>(arena.unloaded);
        List<Entity> live = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (DungeonNodeBoundary.tile(entity.blockPosition()) != arena.tile) continue;
            if (entity instanceof Player || entity instanceof ShipGirlEntity || !entity.isAlive()) return;
            var state = snapshot(instance, entity);
            // 临时隐藏的区块有可能不经过重新入场事件就恢复可见，此时以活实体的最新状态为准。
            if (state == null || arena.parked.containsKey(entity.getUUID())) {
                PiranPort.LOGGER.warn("副本 {} 有无法封存的实体 {}，暂停复用", instance.getInstanceId(), entity.getUUID());
                arena.pinned = true;
                manager.setDirty();
                return;
            }
            states.put(entity.getUUID(), state);
            live.add(entity);
        }
        // 磁盘记录先切到已封存。即便清场后立刻停服也不会再次认领原坐标。
        arena.leased = false;
        arena.parked.putAll(states);
        arena.unloaded.clear();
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
            arena.leased = true;
            states.keySet().forEach(arena.parked::remove);
            arena.unloaded.putAll(states);
            for (var entity : live) arena.unloaded.remove(entity.getUUID());
            arena.pinned = true;
            manager.setDirty();
            PiranPort.LOGGER.error("副本场地保存失败 {}", instance.getInstanceId(), failed);
            return;
        }
        // 箱船的 discard 会把库存抛在原地。按卸载移除，禁止触发销毁掉落。
        for (var entity : live) entity.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        manager.release(instance, node);
    }

    /** 书台、过门及回访统一先准备目标，传送前只使用本次认领后的落点。 */
    public static boolean prepare(ServerLevel level, DungeonInstance instance, String node) {
        var manager = DungeonInstanceManager.get(level);
        var stage = com.piranport.dungeon.data.DungeonRegistry.INSTANCE.stageFor(instance);
        if (stage == null || !stage.nodes().containsKey(node) || !manager.acquire(instance, node)) return false;
        if (!instance.pooled()) return TerrainGenerationPipeline.tick(level, instance, stage.nodes().get(node));
        var arena = instance.arenas.get(node);
        arena.idleSeconds = 0;
        if (!TerrainGenerationPipeline.tick(level, instance, stage.nodes().get(node))) return false;
        if (!com.piranport.dungeon.script.DungeonScriptManager.get(level.getServer())
                .align(instance.getInstanceId(), node, NodeArena.center(arena.tile))) return false;
        if (arena.parked.isEmpty()) return true;
        var budget = TerrainWorkBudget.get(level);
        // 每批只处理已加载的区块。未就绪清单仍归节点，超过窗口大小时也能继续推进。
        for (var id : List.copyOf(arena.parked.keySet())) {
            CompoundTag state;
            try {
                state = arena.world(arena.parked.get(id));
            } catch (IllegalArgumentException invalid) {
                PiranPort.LOGGER.error("节点 {} / {} 的实体 {} 无法恢复", instance.getInstanceId(), node, id, invalid);
                arena.pinned = true;
                manager.setDirty();
                return false;
            }
            BlockPos pos = DungeonNodeSnapshotService.readPos(state);
            if (pos == null || !node.equals(instance.nodeAt(pos)) || manager.at(pos) != instance) return false;
            ChunkPos chunk = new ChunkPos(pos);
            if (!level.areEntitiesLoaded(chunk.toLong()) || level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null) {
                budget.enqueue(level, instance.getInstanceId(), chunk, false);
                continue;
            }
            if (level.getEntity(id) != null) return false;
            // 只有本节点清单中的对象能换代，旧区块与迟到回调不享有这个入口。
            var extra = state.getCompound("NeoForgeData");
            if (extra.hasUUID(OWNER) && !instance.getInstanceId().equals(extra.getUUID(OWNER))) return false;
            extra.putUUID(OWNER, instance.getInstanceId());
            extra.putLong(EPOCH, arena.epoch);
            state.put("NeoForgeData", extra);
            var entity = EntityType.create(state, level).orElse(null);
            if (entity == null || !entity.getUUID().equals(id)) return false;
            DungeonNodeSnapshotService.ensureFleetGroup(level, entity);
            if (!level.addFreshEntity(entity)) return false;
            arena.parked.remove(id);
            DungeonNodeSnapshotService.onRestored(level, instance, stage.nodes().get(node), entity);
            budget.handoff(level.getChunkSource(), chunk);
            manager.setDirty();
        }
        return arena.parked.isEmpty();
    }
}
