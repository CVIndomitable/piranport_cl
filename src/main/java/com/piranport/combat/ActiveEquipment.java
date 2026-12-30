package com.piranport.combat;

import com.piranport.npc.shipgirl.ShipGirlEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.InterModComms;
import net.neoforged.fml.event.lifecycle.InterModEnqueueEvent;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** 用游戏和 JDK 类型交接可选能力，双方不需要对方的类路径。 */
public final class ActiveEquipment {
    private record Ability(int weight, Consumer<ServerPlayer> use) {}
    private static final Map<Item, Ability> ABILITIES = new ConcurrentHashMap<>();
    private static final Map<ServerPlayer, Item> SELECTED = new WeakHashMap<>();

    public static void publish(InterModEnqueueEvent event) {
        for (String addon : new String[]{"piranportr_daily", "piranportr_engineering"}) {
            InterModComms.sendTo(addon, "register_active_v1", () ->
                    (BiFunction<Item, Map.Entry<Integer, Consumer<ServerPlayer>>, Predicate<ServerPlayer>>) ActiveEquipment::register);
        }
        // null 表示不具备用餐资格。实际扣餐前再次校验，不能复用过期的授权。
        InterModComms.sendTo("piranportr_daily", "meal_v1", () ->
                (BiFunction<Mob, ServerPlayer, Predicate<ItemStack>>) (mob, player) ->
                        mob instanceof ShipGirlEntity girl && girl.canDine(player)
                                ? stack -> girl.canDine(player) && girl.applyFood(player, stack) : null);
    }

    private static Predicate<ServerPlayer> register(Item item, Map.Entry<Integer, Consumer<ServerPlayer>> spec) {
        if (spec.getKey() < 0 || ABILITIES.putIfAbsent(item, new Ability(spec.getKey(), spec.getValue())) != null)
            throw new IllegalArgumentException(item.toString());
        return player -> equipped(player).contains(item);
    }

    public static int weight(Item item) {
        Ability ability = ABILITIES.get(item);
        return ability == null ? -1 : ability.weight();
    }

    private static java.util.List<Item> equipped(ServerPlayer player) {
        if (player.isSpectator() || !player.isAlive()) return java.util.List.of();
        return TransformationManager.getCoreStoredContents(TransformationManager.findTransformedCore(player))
                .stream().map(ItemStack::getItem).filter(ABILITIES::containsKey).distinct().toList();
    }

    public static void dispatch(ServerPlayer player, boolean cycle) {
        var items = equipped(player);
        if (items.isEmpty()) {
            SELECTED.remove(player);
            return;
        }
        int index = Math.max(0, items.indexOf(SELECTED.get(player)));
        Item item = items.get((index + (cycle ? 1 : 0)) % items.size());
        SELECTED.put(player, item);
        if (cycle) player.displayClientMessage(item.getDescription(), true);
        else ABILITIES.get(item).use().accept(player);
    }
}
