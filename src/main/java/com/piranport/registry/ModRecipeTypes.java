package com.piranport.registry;

import com.piranport.PiranPort;
import com.piranport.recipe.FuelPackingRecipe;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModRecipeTypes {
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, PiranPort.MOD_ID);

    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<FuelPackingRecipe>> FUEL_PACKING =
            RECIPE_SERIALIZERS.register("fuel_packing", () -> new SimpleCraftingRecipeSerializer<>(FuelPackingRecipe::new));
}
