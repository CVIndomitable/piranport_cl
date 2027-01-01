package com.piranport.menu;

import com.piranport.ammo.AmmoRecipe;
import com.piranport.block.entity.AmmoWorkbenchBlockEntity;
import com.piranport.registry.ModMenuTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public class AmmoWorkbenchMenu extends AbstractContainerMenu {
    private final AmmoWorkbenchBlockEntity blockEntity;

    private static final int INV_X = 34;

    // Slot indices in this menu.
    private static final int INV_START = AmmoWorkbenchBlockEntity.TOTAL_SLOTS;
    private static final int HOTBAR_START = INV_START + 27;
    private static final int TOTAL_SLOTS = HOTBAR_START + 9;
    static final int INPUT_X = 35;
    static final int INPUT_Y = 122;
    static final int BLUEPRINT_X = INPUT_X + 6 * 18;

    public static AmmoWorkbenchMenu fromNetwork(int containerId, Inventory playerInventory,
                                                 FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        if (playerInventory.player.level().getBlockEntity(pos) instanceof AmmoWorkbenchBlockEntity be) {
            return new AmmoWorkbenchMenu(containerId, playerInventory, be);
        }
        throw new IllegalStateException("AmmoWorkbenchBlockEntity not found at " + pos);
    }

    public AmmoWorkbenchMenu(int containerId, Inventory playerInventory, AmmoWorkbenchBlockEntity be) {
        super(ModMenuTypes.AMMO_WORKBENCH_MENU.get(), containerId);
        this.blockEntity = be;

        IItemHandler handler = be.getItemHandler();

        addSlot(new SlotItemHandler(handler, AmmoWorkbenchBlockEntity.OUTPUT_SLOT, 207, 104));
        for (int i = 0; i < AmmoWorkbenchBlockEntity.MATERIAL_COUNT; i++) {
            addSlot(new SlotItemHandler(handler, AmmoWorkbenchBlockEntity.MATERIAL_START + i,
                    INPUT_X + i * 18, INPUT_Y));
        }
        addSlot(new SlotItemHandler(handler, AmmoWorkbenchBlockEntity.BLUEPRINT_SLOT, BLUEPRINT_X, INPUT_Y));

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9,
                        INV_X + col * 18, 158 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, INV_X + col * 18, 216));
        }

        addDataSlots(be.dataAccess);
    }

    @Nullable
    public AmmoRecipe getCraftingRecipe() { return blockEntity.getCraftingRecipe(); }
    public int getCraftingQuantity() { return blockEntity.getCraftingQuantity(); }

    public short getOrderId() { return blockEntity.getOrderId(); }
    public int getProgress() { return blockEntity.dataAccess.get(0); }
    public int getTotalTime() { return blockEntity.dataAccess.get(1); }
    public boolean isCrafting() { return getTotalTime() > 0; }
    public BlockPos getBlockPos() { return blockEntity.getBlockPos(); }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return result;
        ItemStack stack = slot.getItem();
        result = stack.copy();

        // 原版快速合并到已有栈时不会询问 mayPlace，开工后必须跳过原料格，预留退料空间。
        int inputStart = isCrafting() ? AmmoWorkbenchBlockEntity.BLUEPRINT_SLOT : AmmoWorkbenchBlockEntity.MATERIAL_START;
        if (index < INV_START) {
            if (!moveItemStackTo(stack, INV_START, TOTAL_SLOTS, true)) return ItemStack.EMPTY;
        } else if (moveItemStackTo(stack, inputStart, INV_START, false)) {
            // Slot validation routes blueprints to their dedicated slot.
        } else if (index >= INV_START && index < HOTBAR_START) {
            // Main inventory → hotbar
            if (!moveItemStackTo(stack, HOTBAR_START, TOTAL_SLOTS, false)) return ItemStack.EMPTY;
        } else if (index >= HOTBAR_START && index < TOTAL_SLOTS) {
            // Hotbar → main inventory
            if (!moveItemStackTo(stack, INV_START, HOTBAR_START, false)) return ItemStack.EMPTY;
        } else {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        if (index < INV_START || !isCrafting()) blockEntity.setChanged();
        return result;
    }

    public boolean hasBlueprint(AmmoRecipe recipe) {
        return AmmoWorkbenchBlockEntity.hasBlueprint(recipe, getSlot(AmmoWorkbenchBlockEntity.BLUEPRINT_SLOT).getItem());
    }

    @Override
    public boolean stillValid(Player player) {
        Level level = blockEntity.getLevel();
        BlockPos pos = blockEntity.getBlockPos();
        // 原地拆换另一台时，旧菜单不能继续操作新订单。
        return level != null && player.level() == level && level.isLoaded(pos) && level.getBlockEntity(pos) == blockEntity
                && stillValid(ContainerLevelAccess.create(level, pos), player, blockEntity.getBlockState().getBlock());
    }
}
