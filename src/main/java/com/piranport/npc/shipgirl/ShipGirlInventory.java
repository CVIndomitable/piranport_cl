package com.piranport.npc.shipgirl;

import static com.piranport.config.ModEquipmentConfig.FOLLOWERS_ENABLED;

import com.piranport.artillery.ArtilleryItem;
import com.piranport.item.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** 前两行为补给，第三行为四个武器格、三个强化格。 */
final class ShipGirlInventory extends SimpleContainer {
    private final ShipGirlEntity girl;
    private final ShipGirlRoster.Hull hull;

    ShipGirlInventory(ShipGirlEntity girl, ShipGirlRoster.Hull hull) {
        super(25);
        this.girl = girl;
        this.hull = hull;
    }

    @Override
    public boolean stillValid(Player player) {
        return FOLLOWERS_ENABLED.get() && girl.isAlive() && player.getUUID().equals(girl.getFollowerOwner()) && girl.distanceToSqr(player) <= 64;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot < 18) return true;
        var item = stack.getItem();
        if (slot < 22) return slot - 18 < hull.weaponSlots()
                && (item instanceof ArtilleryItem || item instanceof TorpedoLauncherItem || item instanceof AircraftItem);
        if (slot < 25) return slot - 22 < hull.enhancementSlots()
                && (item instanceof ArmorPlateItem || item instanceof EngineItem || item instanceof SonarItem
                || item instanceof AutoCIWSItem || item instanceof RadarItem || item instanceof FireControlRadarItem
                || item instanceof DepthChargeLauncherItem);
        return false;
    }

    Stream<ItemStack> equipment() {
        return IntStream.range(18, 25).mapToObj(this::getItem).filter(stack -> !stack.isEmpty());
    }

    boolean consume(Predicate<ItemStack> accepts, int count) {
        if (!hasSupply(accepts, count)) return false;
        for (int i = 0; i < 18 && count > 0; i++) {
            ItemStack stack = getItem(i);
            if (stack.isEmpty() || !accepts.test(stack)) continue;
            int take = Math.min(count, stack.getCount());
            removeItem(i, take);
            count -= take;
        }
        return true;
    }

    boolean hasSupply(Predicate<ItemStack> accepts, int count) {
        return IntStream.range(0, 18).mapToObj(this::getItem)
                .filter(accepts).mapToInt(ItemStack::getCount).sum() >= count;
    }

    ItemStack selectSupply(Predicate<ItemStack> accepts, int count) {
        for (int i = 0; i < 18; i++) {
            ItemStack stack = getItem(i);
            if (!stack.isEmpty() && accepts.test(stack)
                    && hasSupply(other -> ItemStack.isSameItemSameComponents(stack, other), count)) return stack;
        }
        return ItemStack.EMPTY;
    }

    ItemStack storeSupply(ItemStack offered) {
        ItemStack remaining = offered.copy();
        for (int i = 0; i < 18 && !remaining.isEmpty(); i++) {
            ItemStack stack = getItem(i);
            if (stack.isEmpty()) {
                setItem(i, remaining);
                return ItemStack.EMPTY;
            }
            if (!ItemStack.isSameItemSameComponents(remaining, stack)) continue;
            int add = Math.min(remaining.getCount(), stack.getMaxStackSize() - stack.getCount());
            stack.grow(add);
            remaining.shrink(add);
            if (add > 0) setChanged();
        }
        return remaining;
    }

    ListTag saveSlots() {
        ListTag result = new ListTag();
        for (int i = 0; i < getContainerSize(); i++) {
            ItemStack stack = getItem(i);
            if (stack.isEmpty()) continue;
            CompoundTag entry = new CompoundTag();
            entry.putInt("Slot", i);
            entry.put("Stack", stack.save(girl.registryAccess()));
            result.add(entry);
        }
        if (!refund.isEmpty()) {
            CompoundTag entry = new CompoundTag();
            entry.putInt("Slot", -1);
            entry.put("Stack", refund.save(girl.registryAccess()));
            result.add(entry);
        }
        return result;
    }

    // 旧档额外放入的戒指优先退回补给栏，满仓时随核心保留，待主人取回。
    private ItemStack refund = ItemStack.EMPTY;

    void refundTo(Player owner) {
        if (!refund.isEmpty()) {
            owner.getInventory().placeItemBackInInventory(refund);
            refund = ItemStack.EMPTY;
        }
    }

    void loadSlots(ListTag entries) {
        refund = ItemStack.EMPTY;
        for (var tag : entries) {
            if (!(tag instanceof CompoundTag entry)) continue;
            int i = entry.getInt("Slot");
            if (i == 25 || i == -1) {
                refund = ItemStack.parse(girl.registryAccess(), entry.getCompound("Stack")).orElse(ItemStack.EMPTY);
                continue;
            }
            if (i < 0 || i >= getContainerSize()) continue;
            ItemStack.parse(girl.registryAccess(), entry.getCompound("Stack"))
                    .filter(stack -> canPlaceItem(i, stack)).ifPresent(stack -> setItem(i, stack));
        }
        refund = storeSupply(refund);
    }

}
