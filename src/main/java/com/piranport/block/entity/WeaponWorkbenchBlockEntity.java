package com.piranport.block.entity;

import com.piranport.compat.MaterialCompat;
import com.piranport.crafting.WeaponWorkbenchRecipe;
import com.piranport.crafting.WeaponWorkbenchRecipeRegistry;
import com.piranport.crafting.WeaponWorkbenchTabs;
import com.piranport.menu.WeaponWorkbenchMenu;
import com.piranport.registry.ModBlockEntityTypes;
import com.piranport.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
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
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class WeaponWorkbenchBlockEntity extends BlockEntity implements MenuProvider {
    public static final int BLUEPRINT_SLOT = 0;
    public static final int MATERIAL_START = 1;
    public static final int MATERIAL_END = 6;
    public static final int OUTPUT_SLOT = 7;
    public static final int TOTAL_SLOTS = 8;

    private static final int DATA_SIZE = 5;
    private static final int SAVE_INTERVAL_TICKS = 20;
    private final ItemStackHandler itemHandler = new ItemStackHandler(TOTAL_SLOTS) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (slot == OUTPUT_SLOT) return false;
            return super.isItemValid(slot, stack);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (slot == OUTPUT_SLOT) return stack;
            // 合成中禁止再塞料，否则合成进度算的是旧配方快照、消耗的却是新料，可越权刷出产物
            if (isCrafting) return stack;
            return super.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (isCrafting && slot != OUTPUT_SLOT) return ItemStack.EMPTY;
            return super.extractItem(slot, amount, simulate);
        }
    };

    private int selectedTab = 0;
    private int selectedRecipe = 0;
    private int craftingProgress = 0;
    private int craftingTotalTime = 0;
    private boolean isCrafting = false;

    // 占用者。持久化到 NBT：多人互斥不能只依赖 removed() 回收 —— 异常离场（未送达 removed）
    // 或原版跨维度传送强制切换 containerMenu 时，旧实现重载后 currentUser==null，
    // 第二人 tryOpen 直接放行，原主进行中的合成料被整箱取走。
    @Nullable
    private UUID currentUser;

    public int getSelectedTab() { return selectedTab; }

    public void setSelectedTab(int v) {
        if (v < 0 || v >= WeaponWorkbenchTabs.TAB_COUNT) return;
        selectedTab = v;
    }

    public int getSelectedRecipe() { return selectedRecipe; }

    public void setSelectedRecipe(int v) {
        if (v < 0) return;
        int size = WeaponWorkbenchRecipeRegistry.getRecipesForTab(selectedTab).size();
        if (v >= size) return;
        selectedRecipe = v;
    }

    public final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> selectedTab;
                case 1 -> selectedRecipe;
                case 2 -> craftingProgress;
                case 3 -> craftingTotalTime;
                case 4 -> isCrafting ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            // Server-authoritative: ignore writes on server side; accept on client (vanilla sync)
            if (level != null && !level.isClientSide) return;
            switch (index) {
                case 0 -> selectedTab = value;
                case 1 -> selectedRecipe = value;
                case 2 -> craftingProgress = value;
                case 3 -> craftingTotalTime = value;
                case 4 -> isCrafting = value != 0;
            }
        }

        @Override
        public int getCount() { return DATA_SIZE; }
    };

    public WeaponWorkbenchBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntityTypes.WEAPON_WORKBENCH.get(), pos, state);
    }

    public ItemStackHandler getItemHandler() { return itemHandler; }

    public boolean isCrafting() { return isCrafting; }

    // ===== 多人互斥 =====

    /** @return 当前占用者的 UUID；无人占用时为 null */
    @Nullable
    public UUID getCurrentUser() { return currentUser; }

    // 每刻核对服务端实际打开的菜单。选配方、放料和等待合成都不应使占用过期。
    private boolean isOccupancyLive() {
        return currentUser != null && openWorkbenchOf(currentUser) == this;
    }

    @Nullable
    WeaponWorkbenchBlockEntity openWorkbenchOf(UUID playerId) {
        Player owner = level == null ? null : level.getPlayerByUUID(playerId);
        if (owner == null || !owner.isAlive()) return null;
        return owner.containerMenu instanceof WeaponWorkbenchMenu menu ? menu.getBlockEntity() : null;
    }

    /** 释放占用（不回收物品，物品回收见 refundAllSlotsTo）。 */
    public void releaseOccupancy() {
        if (currentUser == null) return;
        currentUser = null;
        setChanged();
    }

    public boolean tryOpen(Player player) {
        if (currentUser != null) {
            if (isOccupancyLive()) return currentUser.equals(player.getUUID());
            reclaimOrphanedContents();
        }
        setCurrentUser(player.getUUID());
        return true;
    }

    public void setCurrentUser(@Nullable UUID uuid) {
        this.currentUser = uuid;
        setChanged();
    }

    /**
     * 把某个槽位整体退还给原占用者。
     * 占用者离线 / 已死 / 背包塞不下时掉落在此方块位置，保证物品永不蒸发
     * （对齐 AmmoWorkbenchBlockEntity.refundPendingMaterials 的做法）。
     */
    private boolean refundSlotToOwner(int slot, @Nullable UUID owner, Player onlineOwner) {
        ItemStack stack = itemHandler.extractItem(slot, Integer.MAX_VALUE, false);
        if (stack.isEmpty()) return false;
        if (onlineOwner != null && onlineOwner.isAlive()) {
            if (!onlineOwner.addItem(stack)) onlineOwner.drop(stack, false);
        } else if (level != null) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(),
                    worldPosition.getZ(), stack);
        }
        return true;
    }

    /** 占用者离线/已死时，把台上所有物品交给占用人（离线则掉落原地）。 */
    private void refundAllSlotsTo(@Nullable UUID owner) {
        Player onlineOwner = (level != null && owner != null) ? level.getPlayerByUUID(owner) : null;
        for (int i = 0; i < TOTAL_SLOTS; i++) {
            refundSlotToOwner(i, owner, onlineOwner);
        }
    }

    // 异常离场时也要返还尚未开工的材料和已完成的产物，避免留给下一位玩家。
    private void reclaimOrphanedContents() {
        UUID owner = currentUser;
        boolean interrupted = isCrafting;
        cancelCrafting();
        refundAllSlotsTo(owner);
        releaseOccupancy();
        if (interrupted && owner != null) {
            // 顺手通知在线的原主，让他知道合成被中断了
            Player onlineOwner = level != null ? level.getPlayerByUUID(owner) : null;
            if (onlineOwner != null && onlineOwner.isAlive()) {
                onlineOwner.displayClientMessage(
                        Component.translatable("message.piranportr.workbench_craft_interrupted"), false);
            }
        }
    }

    // ===== 合成逻辑 =====

    public void cancelCrafting() {
        isCrafting = false;
        craftingProgress = 0;
        craftingTotalTime = 0;
    }

    public boolean startCrafting() {
        WeaponWorkbenchRecipe recipe = WeaponWorkbenchRecipeRegistry.getRecipe(selectedTab, selectedRecipe);
        if (recipe == null) return false;
        if (!canCraft(recipe)) return false;

        isCrafting = true;
        craftingProgress = 0;
        craftingTotalTime = recipe.craftingTime();
        setChanged();
        return true;
    }

    public boolean canCraft(WeaponWorkbenchRecipe recipe) {
        ItemStack bp = itemHandler.getStackInSlot(BLUEPRINT_SLOT);
        // requiredBlueprint == null = 无需蓝图（副本/21 §1.2），蓝图格可空
        if (!com.piranport.crafting.WeaponWorkbenchRecipeRegistry.blueprintSatisfied(recipe, bp)) return false;
        for (ItemStack required : recipe.materials()) {
            int needed = required.getCount();
            for (int i = MATERIAL_START; i <= MATERIAL_END; i++) {
                ItemStack inSlot = itemHandler.getStackInSlot(i);
                if (MaterialCompat.matches(required, inSlot)) {
                    needed -= inSlot.getCount();
                }
            }
            if (needed > 0) return false;
        }
        ItemStack output = itemHandler.getStackInSlot(OUTPUT_SLOT);
        if (!output.isEmpty()) {
            ItemStack result = recipe.getResultStack();
            if (!ItemStack.isSameItem(output, result)) return false;
            if (output.getCount() + result.getCount() > output.getMaxStackSize()) return false;
        }
        return true;
    }

    private void consumeMaterials(WeaponWorkbenchRecipe recipe) {
        for (ItemStack required : recipe.materials()) {
            int toConsume = required.getCount();
            for (int i = MATERIAL_START; i <= MATERIAL_END && toConsume > 0; i++) {
                ItemStack inSlot = itemHandler.getStackInSlot(i);
                if (MaterialCompat.matches(required, inSlot)) {
                    int consume = Math.min(toConsume, inSlot.getCount());
                    inSlot.shrink(consume);
                    itemHandler.setStackInSlot(i, inSlot);
                    toConsume -= consume;
                }
            }
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state,
                                  WeaponWorkbenchBlockEntity be) {
        if (be.currentUser != null && !be.isOccupancyLive()) {
            be.reclaimOrphanedContents();
            return;
        }

        if (!be.isCrafting) return;

        if (be.craftingProgress < be.craftingTotalTime) {
            be.craftingProgress++;
        }

        if (be.craftingProgress >= be.craftingTotalTime) {
            WeaponWorkbenchRecipe recipe =
                    WeaponWorkbenchRecipeRegistry.getRecipe(be.selectedTab, be.selectedRecipe);
            if (recipe == null) {
                // Recipe disappeared (mod update) — safely cancel, no materials deducted yet.
                be.cancelCrafting();
            } else if (be.canCraft(recipe)) {
                be.consumeMaterials(recipe);
                ItemStack result = recipe.getResultStack();
                ItemStack current = be.itemHandler.getStackInSlot(OUTPUT_SLOT);
                if (current.isEmpty()) {
                    be.itemHandler.setStackInSlot(OUTPUT_SLOT, result);
                } else {
                    current.grow(result.getCount());
                    be.itemHandler.setStackInSlot(OUTPUT_SLOT, current);
                }
                be.isCrafting = false;
                be.craftingProgress = 0;
                be.craftingTotalTime = 0;
            }
            // else: hold at max progress until player unblocks (clears output / restores materials)
        }

        // Throttle setChanged to avoid flooding chunk-save queue every tick.
        if (be.craftingProgress == 0
                || be.craftingProgress >= be.craftingTotalTime
                || be.craftingProgress % SAVE_INTERVAL_TICKS == 0) {
            be.setChanged();
        }
    }

    // ===== Persistence =====

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("inventory", itemHandler.serializeNBT(registries));
        tag.putInt("selectedTab", selectedTab);
        tag.putInt("selectedRecipe", selectedRecipe);
        tag.putInt("craftingProgress", craftingProgress);
        tag.putInt("craftingTotalTime", craftingTotalTime);
        tag.putBoolean("isCrafting", isCrafting);
        if (currentUser != null) tag.putUUID("currentUser", currentUser);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("inventory")) itemHandler.deserializeNBT(registries, tag.getCompound("inventory"));
        selectedTab = Math.max(0, Math.min(
                WeaponWorkbenchTabs.TAB_COUNT - 1, tag.getInt("selectedTab")));
        selectedRecipe = Math.max(0, tag.getInt("selectedRecipe"));
        craftingProgress = Math.max(0, tag.getInt("craftingProgress"));
        craftingTotalTime = Math.max(0, tag.getInt("craftingTotalTime"));
        isCrafting = tag.getBoolean("isCrafting");
        currentUser = tag.hasUUID("currentUser") ? tag.getUUID("currentUser") : null;
    }

    // ===== MenuProvider =====

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.piranportr.weapon_workbench");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new WeaponWorkbenchMenu(containerId, playerInventory, this);
    }
}
