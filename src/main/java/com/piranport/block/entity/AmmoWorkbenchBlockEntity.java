package com.piranport.block.entity;

import com.piranport.ammo.AmmoRecipe;
import com.piranport.ammo.AmmoRecipeRegistry;
import com.piranport.menu.AmmoWorkbenchMenu;
import com.piranport.registry.ModBlockEntityTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

public class AmmoWorkbenchBlockEntity extends BlockEntity implements MenuProvider {
    public static final int OUTPUT_SLOT = 0;
    public static final int MATERIAL_START = 1;
    public static final int MATERIAL_COUNT = 5;
    public static final int BLUEPRINT_SLOT = MATERIAL_START + MATERIAL_COUNT;
    public static final int TOTAL_SLOTS = BLUEPRINT_SLOT + 1;

    private static final int DATA_SIZE = 5;
    private static final int SAVE_INTERVAL_TICKS = 20;

    private final ItemStackHandler itemHandler = new ItemStackHandler(TOTAL_SLOTS) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (slot == OUTPUT_SLOT || (isCrafting() && slot != BLUEPRINT_SLOT)) return false;
            boolean blueprint = AmmoRecipeRegistry.isAmmoBlueprint(stack);
            return slot == BLUEPRINT_SLOT ? blueprint : !blueprint;
        }
    };

    // 订单归合成台所有。所有打开菜单的玩家共享进度，关闭菜单不影响生产。
    private int craftingProgress;
    private int craftingTotalTime;
    @Nullable
    private AmmoRecipe craftingRecipe;
    private int craftingQuantity;
    // 同一台连续开工时，迟到的取消请求只对当时看到的订单有效。菜单数据按 short 传输。
    private short orderId;

    // 开工时扣料并按原料格暂存，取消时物品及其组件原样退回。
    private NonNullList<ItemStack> pendingMaterials = NonNullList.create();
    private ItemStack pendingOutput = ItemStack.EMPTY;

    public final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> craftingProgress;
                case 1 -> craftingTotalTime;
                case 2 -> craftingRecipe == null ? -1 : AmmoRecipeRegistry.indexOf(craftingRecipe);
                case 3 -> craftingQuantity;
                case 4 -> orderId;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            if (level != null && !level.isClientSide) return;
            switch (index) {
                case 0 -> craftingProgress = value;
                case 1 -> craftingTotalTime = value;
                case 2 -> craftingRecipe = AmmoRecipeRegistry.getByIndex(value);
                case 3 -> craftingQuantity = value;
                case 4 -> orderId = (short) value;
            }
        }

        @Override
        public int getCount() { return DATA_SIZE; }
    };

    public AmmoWorkbenchBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntityTypes.AMMO_WORKBENCH.get(), pos, state);
    }

    public ItemStackHandler getItemHandler() { return itemHandler; }

    public static boolean hasBlueprint(AmmoRecipe recipe, ItemStack blueprint) {
        return recipe.requiredBlueprint() == null || blueprint.is(recipe.requiredBlueprint().get())
                || blueprint.is(com.piranport.registry.ModItems.CREATIVE_BLUEPRINT.get());
    }

    public NonNullList<ItemStack> takeRecipeMaterials(AmmoRecipe recipe, int quantity) {
        if (isCrafting() || !pendingMaterials.isEmpty() || !pendingOutput.isEmpty()) return null;
        if (quantity <= 0 || quantity > recipe.maxBatchesForOutput(itemHandler.getStackInSlot(OUTPUT_SLOT))) return null;
        if (!hasBlueprint(recipe, itemHandler.getStackInSlot(BLUEPRINT_SLOT))) return null;
        int[] counts = new int[MATERIAL_COUNT];
        for (AmmoRecipe.MaterialRequirement material : recipe.materials()) {
            int needed = material.getRequired(quantity);
            for (int i = 0; i < MATERIAL_COUNT && needed > 0; i++) {
                ItemStack stack = itemHandler.getStackInSlot(MATERIAL_START + i);
                if (!com.piranport.compat.MaterialCompat.matches(material.item().get(), stack)) continue;
                int used = Math.min(needed, stack.getCount() - counts[i]);
                counts[i] += used;
                needed -= used;
            }
            if (needed > 0) return null;
        }
        NonNullList<ItemStack> taken = NonNullList.withSize(MATERIAL_COUNT, ItemStack.EMPTY);
        for (int i = 0; i < MATERIAL_COUNT; i++) {
            if (counts[i] > 0) taken.set(i, itemHandler.extractItem(MATERIAL_START + i, counts[i], false));
        }
        return taken;
    }

    public boolean isCrafting() { return craftingTotalTime > 0; }

    /** @return 当前合成进度（tick） */
    public int getCraftingProgress() { return craftingProgress; }

    /** @return 当前合成总耗时（tick） */
    public int getCraftingTotalTime() { return craftingTotalTime; }

    @Nullable
    public AmmoRecipe getCraftingRecipe() { return craftingRecipe; }
    public int getCraftingQuantity() { return craftingQuantity; }

    public short getOrderId() { return orderId; }

    /** 服务端串行校验并扣料，两个菜单同时下单也只能成功一次。 */
    public boolean startCrafting(AmmoRecipe recipe, int quantity) {
        NonNullList<ItemStack> taken = takeRecipeMaterials(recipe, quantity);
        if (taken == null) return false;
        orderId++;
        craftingRecipe = recipe;
        craftingQuantity = quantity;
        craftingProgress = 0;
        craftingTotalTime = recipe.craftTimeTicks() * quantity;
        pendingMaterials = taken;
        setChanged();
        return true;
    }

    private void clearJob() {
        craftingProgress = 0;
        craftingTotalTime = 0;
        craftingRecipe = null;
        craftingQuantity = 0;
        setChanged();
    }

    public void cancelCrafting(short expectedOrderId) {
        if (!isCrafting() || orderId != expectedOrderId) return;
        clearJob();
        refundPendingMaterials();
    }

    private void refundPendingMaterials() {
        NonNullList<ItemStack> remaining = NonNullList.create();
        for (int i = 0; i < pendingMaterials.size(); i++) {
            ItemStack stack = pendingMaterials.get(i);
            if (stack.isEmpty()) continue;
            if (i < MATERIAL_COUNT) stack = itemHandler.insertItem(MATERIAL_START + i, stack, false);
            // 旧存档没有记录原格，且合成中允许补料。放不下的部分留在台内，腾出空位再退。
            if (!stack.isEmpty()) stack = ItemHandlerHelper.insertItemStacked(itemHandler, stack, false);
            if (!stack.isEmpty()) remaining.add(stack);
        }
        pendingMaterials = remaining;
    }

    /** 拆台时只掉落实物，包括暂存的原料或尚未放入输出格的成品。 */
    public void dumpContentsOnBreak() {
        if (level == null) return;
        double x = worldPosition.getX();
        double y = worldPosition.getY();
        double z = worldPosition.getZ();
        for (ItemStack stack : pendingMaterials) {
            if (!stack.isEmpty()) Containers.dropItemStack(level, x, y, z, stack);
        }
        pendingMaterials = NonNullList.create();
        if (!pendingOutput.isEmpty()) {
            Containers.dropItemStack(level, x, y, z, pendingOutput);
            pendingOutput = ItemStack.EMPTY;
        }
        for (int i = 0; i < TOTAL_SLOTS; i++) {
            ItemStack stack = itemHandler.extractItem(i, Integer.MAX_VALUE, false);
            if (!stack.isEmpty()) Containers.dropItemStack(level, x, y, z, stack);
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state,
                                  AmmoWorkbenchBlockEntity be) {
        if (!be.pendingOutput.isEmpty() && tryPutIntoOutput(be, be.pendingOutput)) {
            be.pendingOutput = ItemStack.EMPTY;
            be.setChanged();
        }
        if (!be.isCrafting()) {
            if (!be.pendingMaterials.isEmpty()) be.refundPendingMaterials();
            return;
        }

        AmmoRecipe recipe = be.craftingRecipe;
        // 配方失效或旧订单超出一格时原样退料，不能生成无法保存的物品栈。
        if (recipe == null || be.craftingQuantity <= 0 || be.craftingProgress > be.craftingTotalTime
                || be.pendingMaterials.isEmpty()) {
            be.cancelCrafting(be.orderId);
            return;
        }
        if (++be.craftingProgress >= be.craftingTotalTime) {
            if (be.craftingQuantity > recipe.maxBatchesForOutput(ItemStack.EMPTY)) {
                be.cancelCrafting(be.orderId);
                return;
            }
            ItemStack result = recipe.getResultStack(be.craftingQuantity);
            be.pendingMaterials = NonNullList.create();
            if (!tryPutIntoOutput(be, result)) be.pendingOutput = result;
            be.clearJob();
        } else if (be.craftingProgress % SAVE_INTERVAL_TICKS == 0) {
            be.setChanged();
        }
    }

    private static boolean tryPutIntoOutput(AmmoWorkbenchBlockEntity be, ItemStack result) {
        ItemStack current = be.itemHandler.getStackInSlot(OUTPUT_SLOT);
        if (current.isEmpty()) {
            be.itemHandler.setStackInSlot(OUTPUT_SLOT, result);
            return true;
        }
        if (ItemStack.isSameItemSameComponents(current, result)
                && current.getCount() + result.getCount() <= current.getMaxStackSize()) {
            current.grow(result.getCount());
            be.itemHandler.setStackInSlot(OUTPUT_SLOT, current);
            return true;
        }
        return false;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("inventory", itemHandler.serializeNBT(registries));
        tag.putInt("craftingProgress", craftingProgress);
        tag.putInt("craftingTotalTime", craftingTotalTime);
        if (craftingRecipe != null) tag.putString("craftingRecipeId", craftingRecipe.id());
        tag.putInt("craftingQuantity", craftingQuantity);
        tag.putShort("orderId", orderId);

        ListTag pending = new ListTag();
        for (int i = 0; i < pendingMaterials.size(); i++) {
            ItemStack stack = pendingMaterials.get(i);
            if (stack.isEmpty()) continue;
            CompoundTag entry = new CompoundTag();
            entry.putInt("Slot", i);
            pending.add(stack.save(registries, entry));
        }
        tag.put("pendingMaterials", pending);

        if (!pendingOutput.isEmpty()) {
            tag.put("pendingOutput", pendingOutput.save(registries));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("inventory")) {
            CompoundTag inventory = tag.getCompound("inventory").copy();
            inventory.putInt("Size", TOTAL_SLOTS);
            itemHandler.deserializeNBT(registries, inventory);
        }
        craftingProgress = Math.max(0, Math.min(Integer.MAX_VALUE / 2, tag.getInt("craftingProgress")));
        craftingTotalTime = Math.max(0, Math.min(Integer.MAX_VALUE / 2, tag.getInt("craftingTotalTime")));
        craftingRecipe = isCrafting() ? AmmoRecipeRegistry.findById(tag.getString("craftingRecipeId")) : null;
        craftingQuantity = Math.max(0, tag.getInt("craftingQuantity"));
        orderId = tag.getShort("orderId");

        pendingMaterials = NonNullList.create();
        ListTag list = tag.getList("pendingMaterials", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            ItemStack stack = ItemStack.parse(registries, entry).orElse(ItemStack.EMPTY);
            if (stack.isEmpty()) continue;
            int slot = entry.getInt("Slot");
            while (slot < MATERIAL_COUNT && pendingMaterials.size() < slot) pendingMaterials.add(ItemStack.EMPTY);
            pendingMaterials.add(stack);
        }

        if (tag.contains("pendingOutput", Tag.TAG_COMPOUND)) {
            pendingOutput = ItemStack.parse(registries, tag.getCompound("pendingOutput"))
                    .orElse(ItemStack.EMPTY);
        } else {
            pendingOutput = ItemStack.EMPTY;
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.piranportr.ammo_workbench");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new AmmoWorkbenchMenu(containerId, playerInventory, this);
    }
}
