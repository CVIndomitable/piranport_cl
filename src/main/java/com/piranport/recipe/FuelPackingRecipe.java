package com.piranport.recipe;

import com.piranport.item.ShipFuel;
import com.piranport.registry.ModItems;
import com.piranport.registry.ModRecipeTypes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** 单格分装工业燃油。预览和结算都在容器副本上抽取，避免查看配方时扣油。 */
public final class FuelPackingRecipe extends CustomRecipe {
    public FuelPackingRecipe(CraftingBookCategory category) {
        super(category);
    }

    private int slot(CraftingInput input) {
        if (input.ingredientCount() != 1) return -1;
        for (int i = 0; i < input.size(); i++) {
            if (!input.getItem(i).isEmpty()) return i;
        }
        return -1;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        int index = slot(input);
        return index >= 0 && ShipFuel.packageBucket(input.getItem(index)).points() == 10;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return matches(input, null) ? new ItemStack(ModItems.FUEL.get()) : ItemStack.EMPTY;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        var remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        int index = slot(input);
        if (index >= 0) remaining.set(index, ShipFuel.packageBucket(input.getItem(index)).remainder());
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width >= 1 && height >= 1;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeTypes.FUEL_PACKING.get();
    }
}
