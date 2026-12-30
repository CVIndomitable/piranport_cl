package com.piranport.npc.follower;

import com.piranport.npc.shipgirl.ShipGirlEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/** 编队成员状态与选择校验，不负责打开界面或进入副本。 */
public final class FollowerFormation {
    private FollowerFormation() {}

    public record Member(UUID id, String character, int level, int affection, int health, String status, int roles) {}

    public static String status(ShipGirlEntity girl, BlockPos pos) {
        if (!girl.isAlive() || girl.getFollowerInstance() != null
                || girl.distanceToSqr(Vec3.atCenterOf(pos)) > 32 * 32) return "far";
        if (DungeonFollowerManager.isHeavilyDamaged(girl)) return "damaged";
        if (!girl.isFollowingOrder()) return "stationary";
        return girl.hasEmptyGrowthFuel() ? "empty_fuel" : "ready";
    }

    public static List<ShipGirlEntity> resolve(ServerPlayer player, BlockPos pos, List<UUID> ids) {
        if (ids.size() > DungeonFollowerManager.PRIVATE_SLOTS || new HashSet<>(ids).size() != ids.size()) return null;
        var result = new ArrayList<ShipGirlEntity>();
        for (UUID id : ids) {
            if (!(player.serverLevel().getEntity(id) instanceof ShipGirlEntity girl)
                    || !girl.isRaisedFollower() || !player.getUUID().equals(girl.getFollowerOwner())
                    || !status(girl, pos).equals("ready")) return null;
            result.add(girl);
        }
        return List.copyOf(result);
    }

    public static void report(ServerPlayer player, String reason) {
        player.displayClientMessage(Component.translatable("dungeon.piranportr.formation." + reason), true);
    }
}
