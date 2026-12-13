package com.piranport.dungeon.saved;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The raft entity holds only the instance ID. Member inventories stay in the settlement world. */
public final class DungeonRaftRewards extends SavedData {
    private final Map<UUID, Map<UUID, Map<UUID, Share>>> instances = new HashMap<>();

    // 保留节点的个人库存，重开只撤销旧实体 UUID 的使用权。
    private final Map<UUID, String> nodes = new HashMap<>();
    private final Set<UUID> inactive = new HashSet<>();

    public void activate(UUID instance, String node, UUID raft, Set<UUID> members,
                         Supplier<List<ItemStack>> roll) {
        var rafts = instances.computeIfAbsent(instance, ignored -> new HashMap<>());
        UUID old = rafts.keySet().stream().filter(id -> node.equals(nodes.get(id))).findFirst().orElse(null);
        Map<UUID, Share> shares = old == null ? new HashMap<>() : rafts.get(old);
        for (UUID player : members) {
            shares.computeIfAbsent(player, ignored -> new Share(this, roll.get()));
        }
        if (old != null) {
            rafts.remove(old);
            inactive.remove(old);
            pending.remove(old);
            nodes.remove(old);
        }
        nodes.put(raft, node);
        rafts.put(raft, shares);
        setDirty();
    }

    public Set<UUID> unassigned(UUID instance) {
        var ids = new HashSet<>(instances.getOrDefault(instance, Map.of()).keySet());
        ids.removeIf(nodes::containsKey);
        return ids;
    }

    public boolean bindLegacy(UUID instance, UUID raft, String node) {
        if (!contains(instance, raft) || nodes.containsKey(raft)
                || instances.get(instance).keySet().stream().anyMatch(id -> node.equals(nodes.get(id)))) return false;
        nodes.put(raft, node);
        setDirty();
        return true;
    }

    public long unclaimed(UUID instance) {
        return instances.getOrDefault(instance, Map.of()).values().stream()
                .flatMap(shares -> shares.values().stream()).filter(share -> !share.opened()).count();
    }

    public void purge(UUID instance) {
        var removed = instances.remove(instance);
        if (removed == null) return;
        for (UUID raft : removed.keySet()) {
            nodes.remove(raft);
            inactive.remove(raft);
            pending.remove(raft);
        }
        setDirty();
    }

    public boolean restart(UUID instance) {
        if (!unassigned(instance).isEmpty()) return false;
        for (UUID raft : instances.getOrDefault(instance, Map.of()).keySet()) {
            inactive.add(raft);
            pending.remove(raft);
        }
        setDirty();
        return true;
    }

    public record Pending(UUID instance, UUID raft, BlockPos pos) {}
    private final Map<UUID, Pending> pending = new HashMap<>();

    public void queueSpawn(UUID instance, UUID raft, BlockPos pos) {
        if (!contains(instance, raft)) return;
        pending.put(raft, new Pending(instance, raft, pos.immutable()));
        setDirty();
    }

    public List<Pending> pendingSpawns() {
        return List.copyOf(pending.values());
    }

    public void spawned(UUID raft) {
        if (pending.remove(raft) != null) setDirty();
    }

    public static final class Share extends SimpleContainer {
        private final DungeonRaftRewards data;
        private boolean opened;

        private Share(DungeonRaftRewards data, List<ItemStack> items) {
            super(sizeFor(items.size()));
            this.data = data;
            for (int i = 0; i < items.size(); i++) getItems().set(i, items.get(i));
        }

        private static int sizeFor(int count) {
            return count <= 27 ? 27 : Math.max(count, 54);
        }

        public boolean opened() {
            return opened;
        }

        public boolean open() {
            if (opened) return false;
            opened = true;
            setChanged();
            return true;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            data.setDirty();
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack item = super.removeItemNoUpdate(slot);
            if (!item.isEmpty()) data.setDirty();
            return item;
        }
    }

    public void add(UUID instance, UUID raft, Map<UUID, List<ItemStack>> rewards) {
        Map<UUID, Share> shares = new HashMap<>();
        rewards.forEach((player, items) -> shares.put(player, new Share(this, items)));
        instances.computeIfAbsent(instance, key -> new HashMap<>()).put(raft, shares);
        setDirty();
    }

    public Map<UUID, Share> shares(UUID instance, UUID raft) {
        if (inactive.contains(raft)) return Map.of();
        return instances.getOrDefault(instance, Map.of()).getOrDefault(raft, Map.of());
    }

    public boolean contains(UUID instance, UUID raft) {
        return !inactive.contains(raft) && instances.getOrDefault(instance, Map.of()).containsKey(raft);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag rafts = new ListTag();
        instances.forEach((instance, byRaft) -> byRaft.forEach((raft, shares) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Instance", instance);
            entry.putUUID("Raft", raft);
            if (nodes.containsKey(raft)) entry.putString("Node", nodes.get(raft));
            if (inactive.contains(raft)) entry.putBoolean("Inactive", true);
            Pending task = pending.get(raft);
            if (task != null) entry.putLong("PendingSpawn", task.pos().asLong());
            ListTag players = new ListTag();
            shares.forEach((player, share) -> {
                CompoundTag record = new CompoundTag();
                record.putUUID("Player", player);
                record.putBoolean("Opened", share.opened());
                record.put("Items", share.createTag(registries));
                players.add(record);
            });
            entry.put("Players", players);
            rafts.add(entry);
        }));
        tag.put("Rafts", rafts);
        return tag;
    }

    public static DungeonRaftRewards load(CompoundTag tag, HolderLookup.Provider registries) {
        DungeonRaftRewards data = new DungeonRaftRewards();
        for (Tag value : tag.getList("Rafts", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            if (!entry.hasUUID("Instance") || !entry.hasUUID("Raft")) continue;
            Map<UUID, Share> shares = new HashMap<>();
            for (Tag member : entry.getList("Players", Tag.TAG_COMPOUND)) {
                CompoundTag record = (CompoundTag) member;
                if (!record.hasUUID("Player")) continue;
                List<ItemStack> items = record.getList("Items", Tag.TAG_COMPOUND).stream()
                        .map(saved -> ItemStack.parse(registries, saved))
                        .flatMap(java.util.Optional::stream)
                        .toList();
                Share share = new Share(data, items);
                share.opened = record.getBoolean("Opened");
                shares.put(record.getUUID("Player"), share);
            }
            data.instances.computeIfAbsent(entry.getUUID("Instance"), key -> new HashMap<>())
                    .put(entry.getUUID("Raft"), shares);
            UUID raft = entry.getUUID("Raft");
            if (!entry.getString("Node").isEmpty()) data.nodes.put(raft, entry.getString("Node"));
            if (entry.getBoolean("Inactive")) data.inactive.add(raft);
            if (entry.contains("PendingSpawn", Tag.TAG_LONG)) {
                data.queueSpawn(entry.getUUID("Instance"), entry.getUUID("Raft"),
                        BlockPos.of(entry.getLong("PendingSpawn")));
            }
        }
        return data;
    }

    public static DungeonRaftRewards get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                new Factory<>(DungeonRaftRewards::new, DungeonRaftRewards::load, null),
                "piranport_dungeon_raft_rewards");
    }
}
