package com.piranport.npc.follower;

import com.piranport.npc.shipgirl.ShipGirlEntity;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 全服共用身份记录，换维度和区块卸载均不释放放出名额。 */
public final class DeployedFollowers extends SavedData {
    private final Map<UUID, Entry> entries = new HashMap<>();
    // 关闭随从时主人可能离线、在副本内或背包已满。按原身份暂存完整物品，避免掉在原地。
    private final Map<UUID, CompoundTag> pending = new HashMap<>();

    public record Entry(UUID identity, UUID owner, String character, int level, int affection, float health) {}

    public static DeployedFollowers get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(
                DeployedFollowers::new, DeployedFollowers::load, null), "piranport_deployed_followers");
    }

    public List<Entry> owned(UUID owner) {
        return entries.values().stream().filter(entry -> entry.owner().equals(owner)).toList();
    }

    public boolean contains(UUID identity) { return entries.containsKey(identity) || pending.containsKey(identity); }

    public void queueReturn(UUID identity, UUID owner, ItemStack stack, HolderLookup.Provider registries) {
        CompoundTag item = new CompoundTag();
        item.putUUID("Identity", identity);
        item.putUUID("Owner", owner);
        item.put("Stack", stack.save(registries));
        pending.putIfAbsent(identity, item);
        entries.remove(identity);
        setDirty();
    }

    public void deliverReturns(MinecraftServer server) {
        if (pending.isEmpty()) return;
        var counts = new HashMap<UUID, Integer>();
        deliver((owner, item) -> {
            var player = server.getPlayerList().getPlayer(owner);
            if (player == null || !player.isAlive() || player.isSpectator()
                    || player.level().dimension() != Level.OVERWORLD) return false;
            // 创造模式背包满时 add 也可能返回成功。只往空位交付，不允许吞物或掉地。
            var inventory = player.getInventory();
            int slot = inventory.getFreeSlot();
            if (slot < 0) return false;
            var stack = ItemStack.parseOptional(server.registryAccess(), item);
            if (stack.isEmpty()) return false;
            inventory.setItem(slot, stack);
            inventory.setChanged();
            counts.merge(owner, 1, Integer::sum);
            return true;
        });
        counts.forEach((owner, count) -> server.getPlayerList().getPlayer(owner)
                .sendSystemMessage(Component.translatable("message.piranportr.followers_returned", count)));
    }

    void deliver(java.util.function.BiPredicate<UUID, CompoundTag> accept) {
        if (pending.values().removeIf(item -> accept.test(item.getUUID("Owner"), item.getCompound("Stack")))) {
            setDirty();
        }
    }

    public void update(ShipGirlEntity girl) {
        Entry next = girl.deploymentEntry();
        if (!next.equals(entries.put(next.identity(), next))) setDirty();
    }

    public void remove(UUID identity) {
        if (entries.remove(identity) != null) setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Entry entry : entries.values()) {
            CompoundTag item = new CompoundTag();
            item.putUUID("Identity", entry.identity());
            item.putUUID("Owner", entry.owner());
            item.putString("Character", entry.character());
            item.putInt("Level", entry.level());
            item.putInt("Affection", entry.affection());
            item.putFloat("Health", entry.health());
            list.add(item);
        }
        tag.put("Followers", list);
        ListTag returns = new ListTag();
        returns.addAll(pending.values());
        tag.put("PendingReturns", returns);
        return tag;
    }

    static DeployedFollowers load(CompoundTag tag, HolderLookup.Provider registries) {
        DeployedFollowers data = new DeployedFollowers();
        for (Tag value : tag.getList("Followers", Tag.TAG_COMPOUND)) {
            CompoundTag item = (CompoundTag) value;
            Entry entry = new Entry(item.getUUID("Identity"), item.getUUID("Owner"),
                    item.getString("Character"), item.getInt("Level"), item.getInt("Affection"),
                    item.getFloat("Health"));
            data.entries.put(entry.identity(), entry);
        }
        for (Tag value : tag.getList("PendingReturns", Tag.TAG_COMPOUND)) {
            CompoundTag item = (CompoundTag) value;
            data.pending.put(item.getUUID("Identity"), item);
        }
        return data;
    }
}
