package com.piranport.npc.shipgirl;

import com.piranport.artillery.ArtilleryItem;
import com.piranport.item.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** 前两行为补给，第三行为四个武器格、三个强化格和信物格。 */
final class ShipGirlInventory extends SimpleContainer {
    private final ShipGirlEntity girl;
    private final ShipGirlRoster.Hull hull;

    ShipGirlInventory(ShipGirlEntity girl, ShipGirlRoster.Hull hull) {
        super(27);
        this.girl = girl;
        this.hull = hull;
    }

    @Override
    public boolean stillValid(Player player) {
        return girl.isAlive() && player.getUUID().equals(girl.getFollowerOwner()) && girl.distanceToSqr(player) <= 64;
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
        return slot == 25 && girl.isSworn() && stack.is(com.piranport.registry.ModItems.OATH_RING.get());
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
        return result;
    }

    void loadSlots(ListTag entries) {
        for (var tag : entries) {
            if (!(tag instanceof CompoundTag entry)) continue;
            int i = entry.getInt("Slot");
            if (i < 0 || i >= getContainerSize()) continue;
            ItemStack.parse(girl.registryAccess(), entry.getCompound("Stack"))
                    .filter(stack -> canPlaceItem(i, stack)).ifPresent(stack -> setItem(i, stack));
        }
    }

    ChestMenu menu(int id, Inventory playerInventory) {
        return new ChestMenu(MenuType.GENERIC_9x3, id, playerInventory, this, 3) {
            @Override
            protected Slot addSlot(Slot slot) {
                if (!(slot.container instanceof ShipGirlInventory cargo)) return super.addSlot(slot);
                int index = slot.getContainerSlot();
                return super.addSlot(new Slot(cargo, index, slot.x, slot.y) {
                    @Override public boolean mayPlace(ItemStack stack) { return cargo.canPlaceItem(index, stack); }
                    @Override public int getMaxStackSize() { return index < 18 ? super.getMaxStackSize() : 1; }
                });
            }
        };
    }
}
