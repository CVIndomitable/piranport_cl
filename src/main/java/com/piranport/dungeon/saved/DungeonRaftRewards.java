package com.piranport.dungeon.saved;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

/** 每个实例一份战利品。阶段依次为收集、待领取、已领取，领取标记和通关记录一起保留。 */
public final class DungeonRaftRewards extends SavedData {
    // 领取操作号沿用唯一竹筏 UUID。物品已按领取人生成，重登续办不再抽奖。
    public record Delivery(UUID operation, UUID recipient, String stage, List<ItemStack> items, int choices) {}
    private final Map<UUID, Delivery> delivering = new LinkedHashMap<>();

    public boolean start(UUID id, UUID raft, UUID recipient, String stage, List<ItemStack> extra, int choices) {
        if (!contains(id, raft)) return false;
        var items = new ArrayList<>(loot.getOrDefault(id, List.of()));
        items.addAll(extra);
        delivering.put(id, new Delivery(raft, recipient, stage, items, choices));
        claimed.add(id);
        clear(id);
        return true;
    }

    public void resume(UUID recipient, java.util.function.Predicate<ItemStack> give,
                       java.util.function.Consumer<String> offer) {
        for (var id : List.copyOf(delivering.keySet())) {
            Delivery delivery = delivering.get(id);
            if (delivery == null || !delivery.recipient().equals(recipient)) continue;
            var items = delivery.items();
            while (!items.isEmpty()) {
                setDirty();
                if (!give.test(items.getFirst())) return;
                items.removeFirst();
            }
            for (int left = delivery.choices(); left > 0; left--) {
                offer.accept(delivery.stage());
                delivering.put(id, new Delivery(delivery.operation(), recipient, delivery.stage(), items, left - 1));
                setDirty();
            }
            delivering.remove(id);
            setDirty();
        }
    }

    public record Pending(UUID instance, UUID raft, BlockPos pos, double scale, String node) {
        public BlockPos destination(com.piranport.dungeon.instance.DungeonInstance owner) {
            if (!owner.pooled()) return pos;
            String target = node.isEmpty() ? owner.getCurrentNode() : node;
            if (target == null || !owner.readyForPlay(target)) return null;
            var center = owner.getNodeSpawnPos(target);
            return new BlockPos((center.getX() & ~511) + (pos.getX() & 511), pos.getY(),
                    (center.getZ() & ~511) + (pos.getZ() & 511));
        }
    }
    private final Map<UUID, List<ItemStack>> loot = new HashMap<>();
    private final Map<UUID, Pending> ready = new HashMap<>();
    private final Set<UUID> claimed = new HashSet<>();
    private final Set<UUID> pending = new HashSet<>();

    public void collect(UUID id, List<ItemStack> items) {
        if (claimed.contains(id) || ready.containsKey(id) || items.isEmpty()) return;
        loot.computeIfAbsent(id, ignored -> new ArrayList<>()).addAll(items);
        setDirty();
    }

    public double rewardScale(UUID id) {
        Pending target = ready.get(id);
        return target == null ? 1.0 : target.scale();
    }

    public boolean finish(UUID id, UUID raft, BlockPos pos, double scale) {
        return finish(id, raft, pos, scale, "");
    }

    public boolean finish(UUID id, UUID raft, BlockPos pos, double scale, String node) {
        if (claimed.contains(id) || ready.containsKey(id)) return false;
        ready.put(id, new Pending(id, raft, pos.immutable(), scale, node));
        pending.add(id);
        setDirty();
        return true;
    }

    public boolean contains(UUID id, UUID raft) {
        Pending target = ready.get(id);
        return target != null && target.raft().equals(raft);
    }

    public void retry(UUID id, UUID raft) {
        if (contains(id, raft)) pending.add(id);
    }

    public List<Pending> pendingSpawns() {
        return pending.stream().map(ready::get).toList();
    }

    public void spawned(UUID instance) { pending.remove(instance); }

    /** 服务端主线程先核销再交付。空列表也代表有效领取，避免无节点物品的关卡遗漏通关奖。 */
    public Optional<List<ItemStack>> claim(UUID id, UUID raft) {
        if (!contains(id, raft)) return Optional.empty();
        claimed.add(id);
        List<ItemStack> items = loot.getOrDefault(id, List.of());
        clear(id);
        return Optional.of(items);
    }

    public int unclaimed(UUID id) { return ready.containsKey(id) || loot.containsKey(id) ? 1 : 0; }

    public void purge(UUID id) {
        delivering.remove(id);
        claimed.remove(id);
        clear(id);
    }

    private void clear(UUID id) {
        pending.remove(id);
        ready.remove(id);
        loot.remove(id);
        setDirty();
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        Set<UUID> ids = new HashSet<>(loot.keySet());
        ids.addAll(ready.keySet());
        ids.addAll(claimed);
        ListTag records = new ListTag();
        for (UUID id : ids) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Instance", id);
            entry.putBoolean("Claimed", claimed.contains(id));
            Pending target = ready.get(id);
            if (target != null) {
                entry.putDouble("RewardScale", target.scale());
                entry.putUUID("Raft", target.raft());
                entry.putString("Node", target.node());
                entry.putLong("Anchor", target.pos().asLong());
            }
            var delivery = delivering.get(id);
            if (delivery != null) {
                entry.putUUID("Operation", delivery.operation());
                entry.putUUID("Recipient", delivery.recipient());
                entry.putString("Stage", delivery.stage());
                entry.putInt("Choices", delivery.choices());
            }
            ListTag items = new ListTag();
            for (ItemStack stack : delivery == null ? loot.getOrDefault(id, List.<ItemStack>of()) : delivery.items()) {
                if (!stack.isEmpty()) items.add(stack.save(registries));
            }
            entry.put("Items", items);
            records.add(entry);
        }
        tag.put("Stages", records);
        return tag;
    }

    public static DungeonRaftRewards load(CompoundTag tag, HolderLookup.Provider registries) {
        DungeonRaftRewards data = new DungeonRaftRewards();
        for (Tag value : tag.getList("Stages", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            UUID id = entry.getUUID("Instance");
            if (entry.getBoolean("Claimed")) {
                data.claimed.add(id);
                if (entry.hasUUID("Recipient") && entry.hasUUID("Operation")) {
                    List<ItemStack> items = new ArrayList<>();
                    for (Tag item : entry.getList("Items", Tag.TAG_COMPOUND)) {
                        ItemStack.parse(registries, item).ifPresent(items::add);
                    }
                    data.delivering.put(id, new Delivery(entry.getUUID("Operation"), entry.getUUID("Recipient"),
                            entry.getString("Stage"), items, entry.getInt("Choices")));
                }
                continue;
            }
            for (Tag item : entry.getList("Items", Tag.TAG_COMPOUND)) {
                ItemStack.parse(registries, item).ifPresent(stack ->
                        data.loot.computeIfAbsent(id, ignored -> new ArrayList<>()).add(stack));
            }
            if (entry.hasUUID("Raft")) {
                data.ready.put(id, new Pending(id, entry.getUUID("Raft"), BlockPos.of(entry.getLong("Anchor")), entry.getDouble("RewardScale"), entry.getString("Node")));
                data.pending.add(id);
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
