package com.piranport.dungeon.script;

import com.piranport.PiranPort;
import com.piranport.dungeon.DungeonConstants;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.registry.ModEntityTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Goldencatcat 活动关卡脚本 — 打靶练习关。
 *
 * <p>行为：进入关卡后生成 2~3 艘金猫猫（数量基于玩家人数随机），全部击杀后生成传送门。
 * 经验炮弹、紧急维修与口粮由终点共享奖励统一结算。</p>
 */
public class GoldencatcatScript implements DungeonScript {

    public static final String TYPE_ID = "goldencatcat_activity";

    private final UUID instanceId;
    private final String nodeId;
    @Override public String nodeId() { return nodeId; }
    private final List<UUID> playerUuids;
    private final BlockPos spawnPos;

    private boolean portalSpawned = false;
    private int catsSpawned = 0;
    private int catsKilled = 0;
    private boolean finished = false;
    private boolean portalPending = false;

    public GoldencatcatScript(DungeonInstance instance, String nodeId,
                               List<UUID> playerUuids) {
        this.instanceId = instance.getInstanceId();
        this.nodeId = nodeId;
        this.playerUuids = List.copyOf(playerUuids);
        this.spawnPos = instance.getEnemySpawnPos(nodeId);
    }

    private GoldencatcatScript(CompoundTag tag) {
        this.instanceId = NbtUtils.loadUUID(tag.get("InstanceId"));
        this.nodeId = tag.getString("NodeId");
        List<UUID> players = new ArrayList<>();
        ListTag plist = tag.getList("PlayerUuids", Tag.TAG_INT_ARRAY);
        for (int i = 0; i < plist.size(); i++) {
            players.add(NbtUtils.loadUUID(plist.get(i)));
        }
        this.playerUuids = List.copyOf(players);
        this.spawnPos = NbtUtils.readBlockPos(tag, "SpawnPos").orElse(BlockPos.ZERO);
        this.portalSpawned = tag.getBoolean("PortalSpawned");
        this.portalPending = tag.getBoolean("PortalPending");
        this.catsSpawned = tag.getInt("CatsSpawned");
        this.catsKilled = tag.getInt("CatsKilled");
        this.finished = tag.getBoolean("Finished");
    }

    public static GoldencatcatScript loadFromNbt(CompoundTag tag) {
        return new GoldencatcatScript(tag);
    }

    @Override
    public String typeId() {
        return TYPE_ID;
    }

    @Override
    public void writeNbt(CompoundTag tag) {
        tag.put("InstanceId", NbtUtils.createUUID(instanceId));
        tag.putString("NodeId", nodeId);
        ListTag plist = new ListTag();
        for (UUID u : playerUuids) {
            plist.add(NbtUtils.createUUID(u));
        }
        tag.put("PlayerUuids", plist);
        tag.put("SpawnPos", NbtUtils.writeBlockPos(spawnPos));
        tag.putBoolean("PortalSpawned", portalSpawned);
        tag.putBoolean("PortalPending", portalPending);
        tag.putInt("CatsSpawned", catsSpawned);
        tag.putInt("CatsKilled", catsKilled);
        tag.putBoolean("Finished", finished);
    }

    @Override
    public boolean tick(ServerLevel dungeonLevel) {
        if (portalPending && !portalSpawned) {
            spawnCompletionPortal(dungeonLevel);
        }
        if (portalSpawned || finished) return false;
        return false;
    }

    @Override
    public boolean onEntityDeath(Entity entity) {
        if (portalSpawned || finished) return false;
        if (!entity.getTags().contains("dungeon_instance_" + instanceId)) return false;
        if (!entity.getTags().contains("dungeon_node_" + nodeId)) return false;
        if (!(entity instanceof com.piranport.entity.GoldencatcatEntity)) return false;

        catsKilled++;
        PiranPort.LOGGER.info("[Goldencatcat] Killed cat {} / {}", catsKilled, catsSpawned);

        if (catsKilled >= catsSpawned) {
            portalPending = true;
        }
        return true;
    }

    /** Called once per node entry — spawns cats and starts tracking. */
    public void onStart() {
        if (portalSpawned) return;
        PiranPort.LOGGER.info("[Goldencatcat] Preparing cats for instance {}", instanceId);
    }

    /**
     * Spawns GoldencatcatEntity instances for the given server level.
     * Called internally after reload to rehydrate state if needed.
     */
    public void spawnEntities(ServerLevel dungeonLevel) {
        if (portalSpawned || catsSpawned > 0) return;
        catsSpawned = computeCatCount();
        for (int i = 0; i < catsSpawned; i++) {
            var cat = new com.piranport.entity.GoldencatcatEntity(ModEntityTypes.GOLDENCATCAT.get(), dungeonLevel);
            var pos = target(spawnPos, i);
            cat.setPos(pos.getX() + 0.5, DungeonConstants.SPAWN_Y, pos.getZ() + 0.5);
            cat.setPersistenceRequired();
            cat.getPersistentData().putInt("PracticeZ", spawnPos.getZ() + 12 + (i / 2 - 1) * 156);
            cat.addTag("dungeon_instance_" + instanceId);
            cat.addTag("dungeon_node_" + nodeId);
            cat.addTag("dungeon_script");
            dungeonLevel.addFreshEntity(cat);
        }
        PiranPort.LOGGER.info("[Goldencatcat] Spawned {} cats at instance {}", catsSpawned, instanceId);
    }

    private void spawnCompletionPortal(ServerLevel dungeonLevel) {
        if (portalSpawned) return;
        portalSpawned = true;

        BlockPos center = spawnPos;

        // 多方块传送门系统：构建 4x5 框架结构而非实体传送门
        com.piranport.dungeon.block.PortalStructureHelper.buildPortalStructure(
                dungeonLevel, center.below(), instanceId, nodeId);

        // 奖励改由 settleNode 按《副本/21》发放；这里不再放带奖励的货船，避免双发。

        finished = true;
        PiranPort.LOGGER.info("[Goldencatcat] Multi-block portal structure built at {}", center);
    }

    private int computeCatCount() {
        return 6;
    }

    public static BlockPos target(BlockPos first, int slot) {
        int[][] positions = {{320,88},{368,112},{328,244},{384,268},{320,400},{368,424}};
        return first.offset(positions[slot][0] - 328, 0, positions[slot][1] - 244);
    }

    @Override
    public boolean isFinished() {
        return finished;
    }
}
