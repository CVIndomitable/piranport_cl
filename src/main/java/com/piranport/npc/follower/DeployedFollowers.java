package com.piranport.npc.follower;

import com.piranport.npc.shipgirl.ShipGirlEntity;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 全服共用身份记录，换维度和区块卸载均不释放放出名额。 */
public final class DeployedFollowers extends SavedData {
    private final Map<UUID, Entry> entries = new HashMap<>();

    public record Entry(UUID identity, UUID owner, String character, int level, int affection, float health) {}

    public static DeployedFollowers get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(
                DeployedFollowers::new, DeployedFollowers::load, null), "piranport_deployed_followers");
    }

    public List<Entry> owned(UUID owner) {
        return entries.values().stream().filter(entry -> entry.owner().equals(owner)).toList();
    }

    public boolean contains(UUID identity) { return entries.containsKey(identity); }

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
        return tag;
    }

    private static DeployedFollowers load(CompoundTag tag, HolderLookup.Provider registries) {
        DeployedFollowers data = new DeployedFollowers();
        for (Tag value : tag.getList("Followers", Tag.TAG_COMPOUND)) {
            CompoundTag item = (CompoundTag) value;
            Entry entry = new Entry(item.getUUID("Identity"), item.getUUID("Owner"),
                    item.getString("Character"), item.getInt("Level"), item.getInt("Affection"),
                    item.getFloat("Health"));
            data.entries.put(entry.identity(), entry);
        }
        return data;
    }
}
