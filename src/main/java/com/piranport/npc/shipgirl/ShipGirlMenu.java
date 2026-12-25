package com.piranport.npc.shipgirl;

import com.piranport.registry.ModMenuTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class ShipGirlMenu extends AbstractContainerMenu {
    public static final int ATTRIBUTES = 0;
    public static final int EQUIPMENT = 1;
    public static final int AFFECTION = 2;
    public static final int RECALL = 4;
    public static final int APPEARANCE = 3;
    public static final int SWITCH = 5;
    private final Container cargo;
    private final ShipGirlEntity girl;
    private final DataSlot page = DataSlot.standalone();
    private final int[] stats = new int[15];

    public static ShipGirlMenu fromNetwork(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        return new ShipGirlMenu(id, inventory, new SimpleContainer(25), null);
    }

    ShipGirlMenu(int id, Inventory inventory, Container cargo, ShipGirlEntity girl) {
        super(ModMenuTypes.SHIP_GIRL_MENU.get(), id);
        this.cargo = cargo;
        this.girl = girl;
        addDataSlot(page);
        for (int i = 0; i < stats.length; i++) {
            int index = i;
            addDataSlot(new DataSlot() {
                @Override public int get() { return girl == null ? stats[index] : girl.panelStat(index); }
                @Override public void set(int value) { stats[index] = value; }
            });
        }
        for (int i = 0; i < 25; i++) {
            int index = i;
            addSlot(new Slot(cargo, index, 9 + i % 9 * 18, 71 + i / 9 * 18) {
                @Override public boolean isActive() {
                    return page() == EQUIPMENT && (index < 18
                            || index < 22 && index - 18 < stat(11)
                            || index >= 22 && index < 25 && index - 22 < stat(12));
                }
                @Override public boolean mayPlace(ItemStack stack) {
                    return isActive() && cargo.canPlaceItem(index, stack);
                }
                @Override public boolean mayPickup(Player player) { return isActive(); }
                @Override public int getMaxStackSize() { return index < 18 ? super.getMaxStackSize() : 1; }
            });
        }
        for (int i = 0; i < 36; i++) {
            addSlot(new Slot(inventory, i < 27 ? i + 9 : i - 27,
                    9 + i % 9 * 18, 141 + i / 9 * 18 + (i >= 27 ? 4 : 0)));
        }
    }

    public int page() { return page.get(); }
    public void selectPage(int value) { page.set(value); }
    public int stat(int index) { return girl == null ? stats[index] : girl.panelStat(index); }

    @Override public boolean stillValid(Player player) { return cargo.stillValid(player); }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (!stillValid(player)) return false;
        if (button >= ATTRIBUTES && button <= APPEARANCE) {
            selectPage(button);
            return true;
        }
        if (button == SWITCH && page() == APPEARANCE && girl != null) return girl.switchAppearance();
        if (button == RECALL && girl != null && player instanceof net.minecraft.server.level.ServerPlayer owner
                && girl.recall(owner)) {
            owner.closeContainer();
            return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < 25) {
            if (!moveItemStackTo(stack, 25, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            if (page() != EQUIPMENT) return ItemStack.EMPTY;
            moveItemStackTo(stack, 18, 25, false);
            if (!stack.isEmpty()) moveItemStackTo(stack, 0, 18, false);
        }
        if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }
}
