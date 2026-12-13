package com.piranport.entitycore;

import com.piranport.network.EntityCoreSyncPayload;
import com.piranport.registry.ModAttachmentTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

public class EntityCoreState {
    public static int getActiveEntityCore(Player player) {
        return player.getData(ModAttachmentTypes.ACTIVE_ENTITY_CORE.get());
    }

    public static void setActiveEntityCore(ServerPlayer player, int coreId) {
        if (!EntityCoreDefinitions.isValid(coreId)) return;
        player.setData(ModAttachmentTypes.ACTIVE_ENTITY_CORE.get(), coreId);
        PacketDistributor.sendToAllPlayers(new EntityCoreSyncPayload(player.getUUID(), coreId));
    }

    public static void clearActiveEntityCore(ServerPlayer player) {
        player.setData(ModAttachmentTypes.ACTIVE_ENTITY_CORE.get(), 0);
        PacketDistributor.sendToAllPlayers(new EntityCoreSyncPayload(player.getUUID(), 0));
    }

    public static void revertEntityCore(ServerPlayer player) {
        int currentCore = getActiveEntityCore(player);
        if (currentCore <= 0) return;
        clearActiveEntityCore(player);
    }

    public static void syncAllEntityCoresToPlayer(ServerPlayer joiner) {
        for (ServerPlayer other : joiner.server.getPlayerList().getPlayers()) {
            int coreId = getActiveEntityCore(other);
            if (coreId > 0) {
                PacketDistributor.sendToPlayer(joiner,
                        new EntityCoreSyncPayload(other.getUUID(), coreId));
            }
        }
    }
}
