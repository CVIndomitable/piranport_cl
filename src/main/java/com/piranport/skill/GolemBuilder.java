package com.piranport.skill;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@EventBusSubscriber(modid = "piranportr")
public final class GolemBuilder {
    private static final String BUILDER = "PiranPortGolemBuilder";
    private static final Map<Placement, UUID> PENDING = new HashMap<>();

    private GolemBuilder() {}

    record Placement(ResourceKey<Level> dimension, long tick, BlockPos feet) {}

    static void remember(ResourceKey<Level> dimension, long tick, BlockPos head, UUID player) {
        PENDING.put(new Placement(dimension, tick, head.below(2)), player);
    }

    static UUID claim(ResourceKey<Level> dimension, long tick, BlockPos feet) {
        return PENDING.remove(new Placement(dimension, tick, feet));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof ServerPlayer player
                && !(player instanceof FakePlayer) && event.getPlacedBlock().getBlock() instanceof CarvedPumpkinBlock) {
            remember(level.dimension(), level.getGameTime(), event.getPos(), player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.loadedFromDisk() || PENDING.isEmpty()) return;
        var entity = event.getEntity();
        if (!(entity instanceof SnowGolem || entity instanceof IronGolem iron && iron.isPlayerCreated())) return;
        UUID builder = claim(level.dimension(), level.getGameTime(), entity.blockPosition());
        if (builder != null && !entity.getPersistentData().hasUUID(BUILDER)) {
            entity.getPersistentData().putUUID(BUILDER, builder);
        }
    }

    @SubscribeEvent
    public static void clear(ServerTickEvent.Post event) {
        PENDING.clear();
    }

    static ServerPlayer resolve(ServerLevel level, LivingEntity target) {
        if (!(target instanceof IronGolem || target instanceof SnowGolem)) return null;
        var data = target.getPersistentData();
        return data.hasUUID(BUILDER) && level.getEntity(data.getUUID(BUILDER)) instanceof ServerPlayer player
                ? player : null;
    }
}
