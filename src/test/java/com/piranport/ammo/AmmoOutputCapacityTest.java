package com.piranport.ammo;

import com.piranport.block.entity.AmmoWorkbenchBlockEntity;
import com.piranport.registry.ModBlocks;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class AmmoOutputCapacityTest {
    @BeforeAll
    static void bootstrap() {
        ModRegistryFixture.bootstrap();
    }

    @Test
    void oversizedOrdersLeaveAllMaterialsInPlace() {
        var recipe = AmmoRecipeRegistry.findById("shell_he_s");
        var bench = new AmmoWorkbenchBlockEntity(BlockPos.ZERO, ModBlocks.AMMO_WORKBENCH.get().defaultBlockState());
        var slots = bench.getItemHandler();
        slots.setStackInSlot(1, new ItemStack(Items.COPPER_INGOT, 34));
        slots.setStackInSlot(2, new ItemStack(Items.GUNPOWDER, 17));

        for (int quantity : new int[]{9, 17, 0, -1, Integer.MAX_VALUE}) {
            assertNull(bench.takeRecipeMaterials(recipe, quantity), "批数 " + quantity);
            assertEquals(34, slots.getStackInSlot(1).getCount());
            assertEquals(17, slots.getStackInSlot(2).getCount());
        }
        slots.setStackInSlot(0, recipe.getResultStack(1));
        assertNull(bench.takeRecipeMaterials(recipe, 8));
        assertNotNull(bench.takeRecipeMaterials(recipe, 7));
        assertEquals(20, slots.getStackInSlot(1).getCount());
        assertEquals(10, slots.getStackInSlot(2).getCount());
    }

    @Test
    void subtractsExistingItemsAndRoundsDownToWholeBatches() {
        var recipe = AmmoRecipeRegistry.findById("shell_he_s");
        assertEquals(8, recipe.maxBatchesForOutput(ItemStack.EMPTY));
        assertEquals(7, recipe.maxBatchesForOutput(recipe.getResultStack(1)));
        assertEquals(6, recipe.maxBatchesForOutput(recipe.getResultStack(1).copyWithCount(9)));
        assertEquals(0, recipe.maxBatchesForOutput(recipe.getResultStack(8)));
        assertEquals(0, recipe.maxBatchesForOutput(new ItemStack(Items.IRON_INGOT)));
        var named = recipe.getResultStack(1);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("test"));
        assertEquals(0, recipe.maxBatchesForOutput(named));
    }

    @Test
    void respectsSmallerStackSizes() {
        var recipe = new AmmoRecipe("test", AmmoCategory.SHELL, "", "", () -> Items.ENDER_PEARL,
                3, List.of(), 1, 0, null);
        assertEquals(5, recipe.maxBatchesForOutput(ItemStack.EMPTY));
        assertEquals(4, recipe.maxBatchesForOutput(recipe.getResultStack(1)));
    }

    @Test
    void cancelKeepsMenuOwnerUntilClosed() {
        var owner = UUID.randomUUID();
        var saved = new CompoundTag();
        saved.putUUID("craftingOwner", owner);
        saved.putString("craftingRecipeId", "shell_he_s");
        saved.putInt("craftingQuantity", 2);
        saved.putInt("craftingTotalTime", 80);
        saved.putInt("craftingProgress", 25);
        var bench = new AmmoWorkbenchBlockEntity(BlockPos.ZERO, ModBlocks.AMMO_WORKBENCH.get().defaultBlockState());
        bench.loadWithComponents(saved, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        assertTrue(bench.isCrafting());
        bench.cancelCrafting();
        assertFalse(bench.isCrafting());
        assertEquals(owner, bench.getCraftingOwner());
        bench.releaseOccupant(false);
        assertNull(bench.getCraftingOwner());
    }
}
