package com.piranport.dungeon.script;

import com.piranport.PiranPort;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Persists active dungeon scripts as world SavedData attached to the dungeon dimension.
 * Ticked once per server tick from the game event bus. All access is on the server main
 * thread, so a plain HashMap is safe.
 */
public final class DungeonScriptManager extends SavedData {
    private static final String DATA_NAME = "piranport_dungeon_scripts";
    /** Defensive upper bound for scripts restored from one SavedData blob. */
    private static final int MAX_SCRIPTS = 256;

    private record Key(UUID instance, String node) {}
    private final Map<Key, DungeonScript> activeScripts = new HashMap<>();
    /** 异常脚本停止调度但保留存档；重启或显式替换脚本后才重试，避免每 tick 刷屏。 */
    private final Set<Key> failedScripts = new HashSet<>();

    public DungeonScriptManager() {}

    public static DungeonScriptManager get(MinecraftServer server) {
        // Always store on overworld dataStorage (consistent with DungeonInstanceManager).
        // Storing on the dungeon dimension caused state to split between two SavedData files
        // depending on whether that dimension was loaded at access time.
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(DungeonScriptManager::new,
                        DungeonScriptManager::load, null),
                DATA_NAME);
    }

    /** Register a new script for a dungeon instance. */
    public void start(UUID instanceId, DungeonScript script) {
        var key = new Key(instanceId, script.nodeId());
        activeScripts.put(key, script);
        failedScripts.remove(key);
        setDirty();
        PiranPort.LOGGER.info("Dungeon script started for instance {}: {}",
                instanceId, script.getClass().getSimpleName());
    }

    /** Remove the script for the given instance. */
    public void remove(UUID instanceId) {
        failedScripts.removeIf(key -> key.instance().equals(instanceId));
        if (activeScripts.keySet().removeIf(key -> key.instance().equals(instanceId))) setDirty();
    }

    public DungeonScript getScript(UUID instanceId, String node) {
        return activeScripts.get(new Key(instanceId, node));
    }

    /** 脚本构造器持有不可变位置，换场时从同一阶段的存档重建，保留计时与实体引用。 */
    public boolean align(UUID id, String node, net.minecraft.core.BlockPos center) {
        var script = getScript(id, node);
        if (script == null) return true;
        var tag = new CompoundTag();
        script.writeNbt(tag);
        if (!node.equals(tag.getString("NodeId"))) return true;
        var spawn = NbtUtils.readBlockPos(tag, "SpawnPos").orElse(null);
        if (spawn == null) return false;
        int dx = (center.getX() & ~511) - (spawn.getX() & ~511);
        int dz = (center.getZ() & ~511) - (spawn.getZ() & ~511);
        if (dx == 0 && dz == 0) return true;
        for (var key : java.util.List.of("SpawnPos", "CrateDropPos", "LastDestroyerDeathPos", "BossDeathPos")) {
            NbtUtils.readBlockPos(tag, key).ifPresent(pos -> tag.put(key, NbtUtils.writeBlockPos(pos.offset(dx, 0, dz))));
        }
        var moved = DungeonScriptRegistry.create(script.typeId(), tag);
        if (moved == null) return false;
        activeScripts.put(new Key(id, node), moved);
        setDirty();
        return true;
    }

    /** 唯一的脚本调度入口：先按实际玩家位置校准实例，再推进运行中的剧情。 */
    public void tickAll(ServerLevel dungeonLevel) {
        DungeonInstanceManager instances = DungeonInstanceManager.get(dungeonLevel);
        instances.refreshPlayerPresence(dungeonLevel.getServer());
        tickNodes(dungeonLevel, instances::getInstance, (instance, script) -> {
            String node = instance.pooled() ? script.nodeId() : instance.getCurrentNode();
            return node != null && instance.running(node) && dungeonLevel.areEntitiesLoaded(
                    new ChunkPos(instance.getPlayerSpawnPos(node)).toLong());
        });
    }

    void tickAll(ServerLevel level, Function<UUID, DungeonInstance> find, Predicate<DungeonInstance> ready) {
        tickNodes(level, find, (instance, script) -> ready.test(instance));
    }

    private void tickNodes(ServerLevel dungeonLevel, Function<UUID, DungeonInstance> findInstance,
                           java.util.function.BiPredicate<DungeonInstance, DungeonScript> isReady) {
        boolean changed = false;
        Iterator<Map.Entry<Key, DungeonScript>> iter = activeScripts.entrySet().iterator();
        while (iter.hasNext()) {
            Map.Entry<Key, DungeonScript> entry = iter.next();
            UUID instanceId = entry.getKey().instance();
            DungeonInstance instance = findInstance.apply(instanceId);
            if (instance == null || instance.getState() == DungeonInstance.State.COMPLETED
                    || instance.getState() == DungeonInstance.State.CLEANUP) {
                iter.remove();
                failedScripts.remove(entry.getKey());
                changed = true;
                continue;
            }
            // SUSPENDED 保留原脚本及计时器，恢复后从同一阶段继续；CREATING 也不能提前运行。
            if (instance.getState() != DungeonInstance.State.ACTIVE
                    || failedScripts.contains(entry.getKey()) || !isReady.test(instance, entry.getValue())) continue;

            DungeonScript script = entry.getValue();
            try {
                // 现有脚本的计时器每 tick 都会变化，即使 tick() 未报告阶段转换也需要保存。
                changed = true;
                if (!script.isFinished()) script.tick(dungeonLevel);
                if (script.isFinished()) {
                    iter.remove();
                    PiranPort.LOGGER.info("Dungeon script finished for instance {}", instanceId);
                }
            } catch (Exception e) {
                failedScripts.add(entry.getKey());
                PiranPort.LOGGER.error("Dungeon script paused after an error; saved state retained for instance {}",
                        instanceId, e);
            }
        }
        if (changed) setDirty();
    }

    /**
     * Notify scripts that a dungeon entity (e.g. destroyer) died.
     */
    public void onEntityDeath(UUID instanceId, Entity entity) {
        String node = entity.getTags().stream().filter(tag -> tag.startsWith("dungeon_node_"))
                .map(tag -> tag.substring("dungeon_node_".length())).findFirst().orElse("");
        DungeonScript script = getScript(instanceId, node);
        if (script != null && script.onEntityDeath(entity)) {
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<Key, DungeonScript> entry : activeScripts.entrySet()) {
            CompoundTag e = new CompoundTag();
            e.put("InstanceId", NbtUtils.createUUID(entry.getKey().instance()));
            e.putString("Type", entry.getValue().typeId());
            CompoundTag data = new CompoundTag();
            try {
                entry.getValue().writeNbt(data);
            } catch (Exception ex) {
                PiranPort.LOGGER.error("Failed to serialize dungeon script {}",
                        entry.getValue().getClass().getSimpleName(), ex);
                continue;
            }
            e.put("Data", data);
            list.add(e);
        }
        tag.put("Scripts", list);
        return tag;
    }

    public static DungeonScriptManager load(CompoundTag tag, HolderLookup.Provider registries) {
        DungeonScriptManager mgr = new DungeonScriptManager();
        ListTag list = tag.getList("Scripts", Tag.TAG_COMPOUND);

        // Bound restored scripts so corrupt or oversized saved data cannot exhaust memory.
        int count = Math.min(list.size(), MAX_SCRIPTS);
        if (list.size() > count) {
            PiranPort.LOGGER.warn(
                    "Dungeon script save contains {} entries; loading only first {}",
                    list.size(), count);
        }

        for (int i = 0; i < count; i++) {
            CompoundTag e = list.getCompound(i);
            UUID id = null;
            try {
                id = NbtUtils.loadUUID(e.get("InstanceId"));
                String type = e.getString("Type");
                CompoundTag data = e.getCompound("Data");

                if (id == null || type == null || type.isBlank()) {
                    PiranPort.LOGGER.warn("Invalid dungeon script entry {}: missing instance/type, skipping", i);
                    continue;
                }

                DungeonScript script = DungeonScriptRegistry.create(type, data);
                if (script == null) {
                    PiranPort.LOGGER.warn(
                            "Unknown dungeon script type '{}' for instance {}, skipping", type, id);
                    continue;
                }
                mgr.activeScripts.put(new Key(id, script.nodeId()), script);
            } catch (Exception ex) {
                PiranPort.LOGGER.warn("Invalid dungeon script entry {}, skipping", i, ex);
            }
        }
        return mgr;
    }
}
