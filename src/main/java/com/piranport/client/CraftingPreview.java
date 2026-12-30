package com.piranport.client;

import net.createmod.ponder.api.scene.SceneBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.ShapedRecipe;

import java.util.Arrays;
import java.util.function.Consumer;

/** 使用当前世界同步的配方。保留有序配方的空格，并从标签中取一种可用材料。 */
final class CraftingPreview {
    static Consumer<SceneBuilder> prepare(ResourceLocation id) {
        var level = Minecraft.getInstance().level;
        if (level == null) return null;
        var holder = level.getRecipeManager().byKey(id).orElse(null);
        if (holder == null || !(holder.value() instanceof CraftingRecipe recipe)) return null;
        var output = recipe.getResultItem(level.registryAccess());
        if (output.isEmpty() || !output.is(PortScenes.item(id.toString()).getItem())) return null;
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
        var ingredients = recipe.getIngredients();
        if (width < 1 || width > 3 || ingredients.isEmpty() || ingredients.size() > width * 3) return null;
        ItemStack[] grid = new ItemStack[9];
        Arrays.fill(grid, ItemStack.EMPTY);
        for (int i = 0; i < ingredients.size(); i++) {
            var ingredient = ingredients.get(i);
            if (ingredient.isEmpty()) continue;
            var options = ingredient.getItems();
            if (options.length == 0) return null;
            grid[i / width * 3 + i % width] = options[0];
        }
        return scene -> PonderActions.recipe(scene, PonderActions.Layout.CRAFT, output, ItemStack.EMPTY, grid);
    }
}
