package com.piranport.dungeon.saved;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 节点统计和发奖边界随世界持久化，服务端重启不会清空击杀数或再次结算。 */
public final class DungeonSettlementData extends SavedData {
    private final Map<UUID, Map<String, NodeRecord>> instances = new HashMap<>();
    private static final class NodeRecord {
        private long activeTicks;
        private final Set<UUID> defeatedEntities = new HashSet<>();
        private final Set<UUID> startingFollowers = new HashSet<>();
        private boolean settled;
    }
    private NodeRecord node(UUID instanceId, String nodeId) {
        return instances.computeIfAbsent(instanceId, ignored -> new HashMap<>())
                .computeIfAbsent(nodeId, ignored -> new NodeRecord());
    }
    public void tick(UUID instanceId, String nodeId) { NodeRecord r=node(instanceId,nodeId); if(!r.settled){r.activeTicks++;setDirty();} }
    public boolean recordKill(UUID instanceId, String nodeId, UUID entityId) { NodeRecord r=node(instanceId,nodeId); if(r.settled||!r.defeatedEntities.add(entityId))return false;setDirty();return true; }
    public int kills(UUID instanceId,String nodeId){return node(instanceId,nodeId).defeatedEntities.size();}
    public long elapsedMillis(UUID instanceId,String nodeId){return node(instanceId,nodeId).activeTicks*50L;}
    public boolean claimSettlement(UUID instanceId,String nodeId){NodeRecord r=node(instanceId,nodeId);if(r.settled)return false;r.settled=true;setDirty();return true;}

    public void captureFollowers(UUID instanceId, String nodeId, java.util.Collection<UUID> followers) {
        if (node(instanceId, nodeId).startingFollowers.addAll(followers)) setDirty();
    }

    public boolean startedWithFollower(UUID instanceId, String nodeId, UUID follower) {
        return node(instanceId, nodeId).startingFollowers.contains(follower);
    }

    /** 未通关实例从头开始时，重新开始该实例所有节点的统计和结算。 */
    public void resetInstance(UUID instanceId) {
        if (instances.remove(instanceId) != null) setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        instances.forEach((id, nodes) -> nodes.forEach((nodeId, record) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Instance", id);
            entry.putString("Node", nodeId);
            entry.putLong("ActiveTicks", record.activeTicks);
            entry.putBoolean("Settled", record.settled);
            ListTag kills = new ListTag();
            for (UUID idKilled : record.defeatedEntities) {
                CompoundTag kill = new CompoundTag();
                kill.putUUID("Entity", idKilled);
                kills.add(kill);
            }
            entry.put("Kills", kills);
            ListTag followers = new ListTag();
            for (UUID follower : record.startingFollowers) followers.add(net.minecraft.nbt.NbtUtils.createUUID(follower));
            entry.put("StartingFollowers", followers);
            list.add(entry);
        }));
        tag.put("Nodes", list);
        return tag;
    }

    public static DungeonSettlementData load(CompoundTag tag, HolderLookup.Provider registries) {
        DungeonSettlementData data = new DungeonSettlementData();
        for (Tag value : tag.getList("Nodes", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            if (!entry.hasUUID("Instance") || entry.getString("Node").isBlank()) continue;
            NodeRecord record = data.node(entry.getUUID("Instance"), entry.getString("Node"));
            record.activeTicks = Math.max(0, entry.getLong("ActiveTicks"));
            record.settled = entry.getBoolean("Settled");
            for (Tag kill : entry.getList("Kills", Tag.TAG_COMPOUND)) {
                CompoundTag entity = (CompoundTag) kill;
                if (entity.hasUUID("Entity")) record.defeatedEntities.add(entity.getUUID("Entity"));
            }
            for (Tag follower : entry.getList("StartingFollowers", Tag.TAG_INT_ARRAY)) {
                record.startingFollowers.add(net.minecraft.nbt.NbtUtils.loadUUID(follower));
            }
        }
        return data;
    }
    public static DungeonSettlementData get(ServerLevel level){return level.getServer().overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(DungeonSettlementData::new,DungeonSettlementData::load,null),"piranport_dungeon_settlements");}
}
