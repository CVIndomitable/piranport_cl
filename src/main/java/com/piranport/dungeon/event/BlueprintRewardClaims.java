package com.piranport.dungeon.event;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.piranport.PiranPort;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Each qualifying clear leaves one persistent category choice. */
@EventBusSubscriber(modid = PiranPort.MOD_ID)
public final class BlueprintRewardClaims extends SavedData {
    private static final String COMMAND = "piranport_blueprint";
    private record Claim(UUID playerId, String stage) {}
    private final Map<UUID, Claim> pending = new LinkedHashMap<>();

    static void offer(ServerPlayer player, String stage) {
        BlueprintRewardClaims data = get(player);
        UUID id = UUID.randomUUID();
        data.pending.put(id, new Claim(player.getUUID(), stage));
        data.setDirty();
        show(player, id, stage);
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(COMMAND)
                .executes(ctx -> list(ctx.getSource().getPlayerOrException()))
                .then(Commands.argument("claim", UuidArgument.uuid())
                        .then(Commands.argument("category", StringArgumentType.word())
                                .executes(ctx -> choose(ctx.getSource().getPlayerOrException(),
                                        UuidArgument.getUuid(ctx, "claim"),
                                        StringArgumentType.getString(ctx, "category"))))));
    }

    private static int list(ServerPlayer player) {
        int count = 0;
        for (var entry : get(player).pending.entrySet()) {
            if (entry.getValue().playerId().equals(player.getUUID())) {
                show(player, entry.getKey(), entry.getValue().stage());
                count++;
            }
        }
        if (count == 0) player.sendSystemMessage(Component.translatable("dungeon.piranportr.blueprint.none"));
        return count;
    }

    private static void show(ServerPlayer player, UUID id, String stage) {
        MutableComponent message = Component.translatable("dungeon.piranportr.blueprint.choose", stage);
        for (var category : MainlineRewardService.blueprintChoices(stage).keySet()) {
            String name = category.name().toLowerCase(Locale.ROOT);
            message.append(" ").append(Component.translatable("dungeon.piranportr.blueprint.category." + name)
                    .withStyle(style -> style.withColor(ChatFormatting.AQUA).withUnderlined(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                    "/" + COMMAND + " " + id + " " + name))));
        }
        player.sendSystemMessage(message);
    }

    private static int choose(ServerPlayer player, UUID id, String category) {
        BlueprintRewardClaims data = get(player);
        Claim claim = data.pending.get(id);
        if (claim != null && claim.playerId().equals(player.getUUID())) {
            for (var entry : MainlineRewardService.blueprintChoices(claim.stage()).entrySet()) {
                if (!entry.getKey().name().equalsIgnoreCase(category)) continue;
                List<Item> pool = entry.getValue();
                ItemStack stack = new ItemStack(pool.get(player.getRandom().nextInt(pool.size())));
                player.sendSystemMessage(Component.translatable("dungeon.piranportr.blueprint.received",
                        stack.getHoverName()));
                data.pending.remove(id);
                data.setDirty();
                if (!player.getInventory().add(stack)) player.drop(stack, false);
                return 1;
            }
        }
        player.sendSystemMessage(Component.translatable("dungeon.piranportr.blueprint.unavailable"));
        return 0;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag claims = new ListTag();
        pending.forEach((id, claim) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Id", id);
            entry.putUUID("Player", claim.playerId());
            entry.putString("Stage", claim.stage());
            claims.add(entry);
        });
        tag.put("Claims", claims);
        return tag;
    }

    private static BlueprintRewardClaims load(CompoundTag tag, HolderLookup.Provider registries) {
        BlueprintRewardClaims data = new BlueprintRewardClaims();
        for (Tag value : tag.getList("Claims", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            if (entry.hasUUID("Id") && entry.hasUUID("Player")) {
                data.pending.put(entry.getUUID("Id"), new Claim(entry.getUUID("Player"), entry.getString("Stage")));
            }
        }
        return data;
    }

    private static BlueprintRewardClaims get(ServerPlayer player) {
        return player.server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(BlueprintRewardClaims::new, BlueprintRewardClaims::load, null),
                "piranport_blueprint_claims");
    }
}
