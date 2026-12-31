package com.piranport.ammo;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;

public record AmmoRecipe(
        String id,
        AmmoCategory category,
        String typeName,
        String caliberName,
        Supplier<Item> resultItem,
        int outputCount,
        List<MaterialRequirement> materials,
        int craftTimeTicks,
        int totalMaterialValue,
        /** 合成所需蓝图；null = 不校验。蓝图不消耗，创造蓝图可替代。 */
        @Nullable Supplier<Item> requiredBlueprint
) {
    public ItemStack getResultStack(int quantity) {
        return new ItemStack(resultItem.get(), outputCount * quantity);
    }

    /** 按完整批次计算，预览、点选和服务端扣料共用同一上限。 */
    public int maxBatchesForOutput(ItemStack existing) {
        if (outputCount <= 0) return 0;
        ItemStack batch = getResultStack(1);
        if (!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, batch)) return 0;
        int capacity = Math.min(64, batch.getMaxStackSize());
        return Math.max(0, capacity - existing.getCount()) / outputCount;
    }

    public static Component outputLimitMessage(int limit) {
        return limit == 0
                ? Component.translatable("gui.piranportr.ammo_workbench.output_blocked")
                : Component.translatable("gui.piranportr.ammo_workbench.output_limit", limit);
    }

    public int totalMaterialValue() {
        return totalMaterialValue;
    }

    public Component getResultName() {
        return resultItem.get().getDefaultInstance().getHoverName();
    }

    /**
     * Calculates the total material value from all requirements.
     */
    public static int calcTotalValue(List<MaterialRequirement> materials) {
        return materials.stream()
                .mapToInt(MaterialRequirement::materialValue)
                .sum();
    }

    public record MaterialRequirement(Supplier<Item> item, int count, int materialValue) {
        public MaterialRequirement(Supplier<Item> item, int count) {
            this(item, count, 0);
        }

        public Component getDisplayName() {
            return item.get().getDefaultInstance().getHoverName();
        }

        public int getRequired(int quantity) {
            return count * quantity;
        }
    }
}
