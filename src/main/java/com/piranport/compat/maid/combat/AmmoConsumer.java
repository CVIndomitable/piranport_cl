package com.piranport.compat.maid.combat;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.piranport.ammo.CreativeAmmoCache;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Predicate;

/** 每次射击重新获取可用背包，避免缓存离线主人或已经卸下的扩展背包。 */
public final class AmmoConsumer {
    private final List<IItemHandler> sources;
    private final Predicate<Item> infinite;
    private final ItemStack offhand;

    public static AmmoConsumer forMaid(EntityMaid maid) {
        Player owner = maid.getOwner() instanceof Player p ? p : null;
        return new AmmoConsumer(maid.getAvailableBackpackInv(),
                owner == null ? null : new InvWrapper(owner.getInventory()),
                item -> CreativeAmmoCache.isInfinite(owner, item),
                owner == null ? ItemStack.EMPTY : owner.getOffhandItem());
    }

    AmmoConsumer(IItemHandler backpack, IItemHandler owner, Predicate<Item> infinite, ItemStack offhand) {
        this.sources = owner == null ? List.of(backpack) : List.of(backpack, owner);
        this.infinite = infinite;
        this.offhand = offhand;
    }

    public int available(Item item, int limit) {
        if (infinite.test(item)) return limit;
        int count = 0;
        for (var source : sources) {
            count += count(source, item, limit - count);
            if (count == limit) break;
        }
        return count;
    }

    private static int count(IItemHandler source, Item item, int limit) {
        int total = 0;
        for (int i = 0; i < source.getSlots() && total < limit; i++) {
            ItemStack stack = source.getStackInSlot(i);
            if (stack.is(item)) total += Math.min(limit - total, stack.getCount());
        }
        return total;
    }

    public boolean consumeOne(Item item) {
        return infinite.test(item) || consumePhysical(item);
    }

    /** 损管只消耗实物，不享受弹药库加成。 */
    public boolean consumePhysical(Item item) {
        for (var source : sources) {
            for (int i = 0; i < source.getSlots(); i++) {
                if (source.getStackInSlot(i).is(item) && !source.extractItem(i, 1, false).isEmpty()) return true;
            }
        }
        return false;
    }

    /** 只规划不扣弹。无限弹优先，同级尊重副手选弹，未指定的实弹先用女仆库存。 */
    public List<Item> planSalvo(List<Item> candidates, int barrels) {
        var ordered = new LinkedHashSet<Item>();
        if (!offhand.isEmpty() && candidates.contains(offhand.getItem())) ordered.add(offhand.getItem());
        ordered.addAll(candidates);
        for (Item item : ordered) {
            if (infinite.test(item)) return Collections.nCopies(barrels, item);
        }
        var shots = new ArrayList<Item>(barrels);
        if (!offhand.isEmpty() && ordered.remove(offhand.getItem())) {
            Item preferred = offhand.getItem();
            shots.addAll(Collections.nCopies(available(preferred, barrels), preferred));
        }
        for (var source : sources) {
            for (Item item : ordered) {
                if (shots.size() == barrels) return shots;
                shots.addAll(Collections.nCopies(count(source, item, barrels - shots.size()), item));
            }
        }
        return shots.size() == barrels ? shots : List.of();
    }

    /** 鱼雷同口径可能有不同型号，保留每一管实际取用的型号。 */
    public List<Item> matching(Predicate<Item> matches, int limit) {
        var items = new ArrayList<Item>();
        for (var source : sources) {
            for (int i = 0; i < source.getSlots() && items.size() < limit; i++) {
                ItemStack stack = source.getStackInSlot(i);
                if (!stack.isEmpty() && matches.test(stack.getItem())) {
                    items.addAll(Collections.nCopies(Math.min(limit - items.size(), stack.getCount()), stack.getItem()));
                }
            }
        }
        return items;
    }
}
