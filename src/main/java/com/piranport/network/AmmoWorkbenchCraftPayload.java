package com.piranport.network;

import com.piranport.PiranPort;
import com.piranport.ammo.AmmoRecipe;
import com.piranport.ammo.AmmoRecipeRegistry;
import com.piranport.block.entity.AmmoWorkbenchBlockEntity;
import com.piranport.menu.AmmoWorkbenchMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public record AmmoWorkbenchCraftPayload(BlockPos pos, String recipeId, int quantity)
        implements CustomPacketPayload {

    public static final Type<AmmoWorkbenchCraftPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "ammo_workbench_craft"));

    private static final int MAX_RECIPE_ID_LEN = 64;
    private static final int MAX_QUANTITY = 64;
    // 频率限制：每玩家每 10 tick 一次请求（约 0.5 秒）
    private static final long MIN_TICKS_BETWEEN_REQUESTS = 10L;
    private static final Map<UUID, Long> LAST_REQUEST_TICK = new ConcurrentHashMap<>();
    // 每 6000 tick（约5分钟）清理离线玩家的过期条目
    private static final long CLEANUP_INTERVAL_TICKS = 6000L;
    private static long lastCleanupGameTick = 0;

    public static final StreamCodec<FriendlyByteBuf, AmmoWorkbenchCraftPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> { buf.writeBlockPos(p.pos); buf.writeUtf(p.recipeId, MAX_RECIPE_ID_LEN); buf.writeVarInt(p.quantity); },
                    buf -> new AmmoWorkbenchCraftPayload(buf.readBlockPos(), buf.readUtf(MAX_RECIPE_ID_LEN), buf.readVarInt())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(AmmoWorkbenchCraftPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;

            if (!acceptRequest(player.getUUID(), player.level().getGameTime())) return;

            BlockPos pos = payload.pos;
            if (!player.level().isLoaded(pos)) return;
            int minY = player.level().getMinBuildHeight();
            int maxY = player.level().getMaxBuildHeight();
            if (pos.getY() < minY || pos.getY() >= maxY) return;
            if (player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) > 64.0) return;

            // Must have the corresponding menu open and bound to this position.
            if (!(player.containerMenu instanceof AmmoWorkbenchMenu menu)) return;
            if (!menu.getBlockPos().equals(pos)) return;
            if (!menu.stillValid(player)) return;

            if (!(player.level().getBlockEntity(pos) instanceof AmmoWorkbenchBlockEntity be)) return;
            if (!be.isOwnedBy(player) || be.isCrafting()) return;

            // Validate recipe
            AmmoRecipe recipe = AmmoRecipeRegistry.findById(payload.recipeId);
            if (recipe == null) return;

            int qty = Math.min(MAX_QUANTITY, Math.max(1, payload.quantity));

            // Check output slot can hold result (same-item stackable or empty)
            ItemStack pendingResult = recipe.getResultStack(qty);
            ItemStack existing = be.getItemHandler().getStackInSlot(AmmoWorkbenchBlockEntity.OUTPUT_SLOT);
            if (!existing.isEmpty()) {
                if (!ItemStack.isSameItem(existing, pendingResult)) return;
                if (existing.getCount() + pendingResult.getCount() > existing.getMaxStackSize()) return;
            }

            NonNullList<ItemStack> taken = be.takeRecipeMaterials(recipe, qty);
            if (taken == null) return;

            be.startCrafting(player, payload.recipeId, qty, taken);
        });
    }

    public static void forgetPlayer(UUID id) { LAST_REQUEST_TICK.remove(id); }

    public static void clearSession() {
        LAST_REQUEST_TICK.clear();
        lastCleanupGameTick = 0;
    }

    static boolean acceptRequest(UUID uuid, long now) {
        // 频率限制
        // 定期清理过期条目
        if (now - lastCleanupGameTick > CLEANUP_INTERVAL_TICKS) {
            lastCleanupGameTick = now;
            LAST_REQUEST_TICK.entrySet().removeIf(e -> now - e.getValue() > CLEANUP_INTERVAL_TICKS);
        }
        Long last = LAST_REQUEST_TICK.get(uuid);
        if (last != null && now >= last && now - last < MIN_TICKS_BETWEEN_REQUESTS) return false;
        LAST_REQUEST_TICK.put(uuid, now);
        return true;
    }
}
