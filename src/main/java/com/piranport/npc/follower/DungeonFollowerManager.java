package com.piranport.npc.follower;

import com.piranport.dungeon.event.DungeonEventHandler;
import com.piranport.dungeon.instance.DungeonInstance;
import com.piranport.dungeon.instance.DungeonInstanceManager;
import com.piranport.npc.shipgirl.ShipGirlEntity;
import com.piranport.registry.ModEntityTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public final class DungeonFollowerManager {
    public static final int PRIVATE_SLOTS = 5;
    private static final int DISCONNECT_GRACE = 6000;
    private static final float HEAVY_DAMAGE = 0.25f;

    private DungeonFollowerManager() {}

    public static List<ShipGirlEntity> getFollowers(ServerLevel level, UUID instanceId, UUID owner) {
        return List.copyOf(level.getEntities(ModEntityTypes.SHIP_GIRL.get(), girl ->
                girl.isAlive() && instanceId.equals(girl.getFollowerInstance()) && owner.equals(girl.getFollowerOwner())));
    }

    public static List<ShipGirlEntity> ownedOutsideDungeon(ServerPlayer player) {
        return List.copyOf(player.serverLevel().getEntities(ModEntityTypes.SHIP_GIRL.get(), girl ->
                        girl.isAlive() && girl.getFollowerInstance() == null && girl.isFollowingOrder()
                                && player.getUUID().equals(girl.getFollowerOwner()) && !isHeavilyDamaged(girl))
                .stream().sorted(Comparator.comparingDouble(player::distanceToSqr)).limit(PRIVATE_SLOTS).toList());
    }

    public static int countDeployed(ServerPlayer player) {
        int count = 0;
        for (ServerLevel level : player.server.getAllLevels()) {
            count += level.getEntities(ModEntityTypes.SHIP_GIRL.get(), girl -> girl.isAlive()
                    && girl.isRaisedFollower() && player.getUUID().equals(girl.getFollowerOwner())).size();
        }
        return count;
    }

    public static void moveToNode(ServerLevel dungeon, DungeonInstance instance,
                                  List<ShipGirlEntity> followers, Vec3 previous, BlockPos spawn, GlobalPos anchor) {
        for (ShipGirlEntity girl : followers) {
            if (girl.hasEmptyGrowthFuel()) continue;
            Vec3 offset = girl.position().subtract(previous);
            Vec3 center = Vec3.atBottomCenterOf(spawn);
            Vec3 preferred = center.add(offset);
            Vec3 landing = offset.lengthSqr() <= 32 * 32 ? safePosition(dungeon, girl, preferred, false) : null;
            if (landing == null) landing = safePosition(dungeon, girl, center, false);
            if (landing == null) continue;
            if (anchor != null) girl.attachToDungeon(instance.getInstanceId(), anchor, dungeon.getGameTime());
            if (!move(girl, dungeon, landing) && anchor != null) girl.detachFromDungeon();
        }
    }

    public static void leave(ServerLevel dungeon, DungeonInstance instance, ServerPlayer player,
                             ServerLevel destination, BlockPos landing) {
        for (ShipGirlEntity girl : getFollowers(dungeon, instance.getInstanceId(), player.getUUID())) {
            retreat(girl, destination, landing);
        }
    }

    public static void tickFollower(ShipGirlEntity girl, ServerLevel level) {
        UUID instanceId = girl.getFollowerInstance();
        if (instanceId == null) return;
        var server = level.getServer();
        DungeonInstanceManager manager = DungeonInstanceManager.get(level);
        var instance = manager.getInstance(instanceId);
        ServerPlayer owner = server.getPlayerList().getPlayer(girl.getFollowerOwner());
        boolean present = instance != null && owner != null && manager.getInstanceForPlayer(owner) == instance;
        long now = level.getGameTime();
        if (present && now % 20 == 0) girl.setFollowerLastPresent(now);
        boolean damaged = isHeavilyDamaged(girl);
        if (damaged || instance == null || instance.getState() == DungeonInstance.State.COMPLETED
                || instance.getState() == DungeonInstance.State.CLEANUP
                || owner != null && !present || now - girl.getFollowerLastPresent() >= DISCONNECT_GRACE
                || (!girl.isTemporaryFollower() && instance.getState() == DungeonInstance.State.SUSPENDED)) {
            if (damaged && owner != null) {
                owner.sendSystemMessage(Component.translatable("message.piranport.follower_heavy_damage"));
            }
            retreatToAnchor(girl, level);
        }
    }

    public static void retreatToAnchor(ShipGirlEntity girl, ServerLevel level) {
        GlobalPos anchor = girl.getFollowerAnchor();
        ServerLevel destination = anchor == null ? null : level.getServer().getLevel(anchor.dimension());
        if (destination == null) {
            destination = level.getServer().overworld();
            retreat(girl, destination, destination.getSharedSpawnPos());
        } else {
            retreat(girl, destination, DungeonEventHandler.lecternFront(destination, anchor.pos()));
        }
    }

    public static boolean isHeavilyDamaged(ShipGirlEntity girl) {
        return girl.getHealth() <= girl.getMaxHealth() * HEAVY_DAMAGE;
    }

    private static void retreat(ShipGirlEntity girl, ServerLevel destination, BlockPos anchor) {
        if (girl.isTemporaryFollower()) {
            girl.discard();
            return;
        }
        Vec3 landing = safePosition(destination, girl, Vec3.atBottomCenterOf(anchor), true);
        if (landing == null) {
            destination = destination.getServer().overworld();
            landing = safePosition(destination, girl, Vec3.atBottomCenterOf(destination.getSharedSpawnPos()), true);
        }
        if (landing != null) move(girl, destination, landing);
    }

    public static Vec3 safePosition(ServerLevel level, ShipGirlEntity girl, Vec3 preferred, boolean requireFloor) {
        for (BlockPos pos : BlockPos.withinManhattan(BlockPos.containing(preferred), 4, 4, 4)) {
            if (!level.getWorldBorder().isWithinBounds(pos)) continue;
            if (requireFloor && (!level.getFluidState(pos).isEmpty()
                    || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP))) continue;
            Vec3 point = Vec3.atBottomCenterOf(pos);
            if (level.noCollision(girl, girl.getDimensions(girl.getPose()).makeBoundingBox(point))) return point;
        }
        return null;
    }

    private static boolean move(ShipGirlEntity girl, ServerLevel destination, Vec3 landing) {
        destination.getChunkAt(BlockPos.containing(landing));
        girl.stopRiding();
        girl.getNavigation().stop();
        girl.setTarget(null);
        return girl.changeDimension(new DimensionTransition(destination, landing, Vec3.ZERO,
                girl.getYRot(), girl.getXRot(), entity -> {
            entity.setPortalCooldown();
            if (entity instanceof ShipGirlEntity moved && !DungeonEventHandler.DUNGEON_DIMENSION.equals(destination.dimension())) {
                moved.detachFromDungeon();
            }
        })) != null;
    }
}
