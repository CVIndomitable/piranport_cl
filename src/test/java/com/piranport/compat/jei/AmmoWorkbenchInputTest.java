package com.piranport.compat.jei;

import com.piranport.ammo.AmmoCategory;
import com.piranport.ammo.AmmoRecipeRegistry;
import com.piranport.block.entity.AmmoWorkbenchBlockEntity;
import com.piranport.registry.ModBlocks;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

@Tag("mc-bootstrap")
class AmmoWorkbenchInputTest {
    @BeforeAll
    static void bootstrap() {
        ModRegistryFixture.bootstrap();
    }

    @Test
    void oldOutputInventoryLoadsWithFiveMaterialSlotsAndOneReusableBlueprintSlot() {
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var state = ModBlocks.AMMO_WORKBENCH.get().defaultBlockState();
        var workbench = new AmmoWorkbenchBlockEntity(BlockPos.ZERO, state);
        var oldInventory = new ItemStackHandler(1);
        oldInventory.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        var saved = new CompoundTag();
        saved.put("inventory", oldInventory.serializeNBT(registries));
        workbench.loadWithComponents(saved, registries);
        var inventory = workbench.getItemHandler();
        assertEquals(7, inventory.getSlots());
        assertTrue(inventory.getStackInSlot(0).is(Items.IRON_INGOT));

        var recipe = Arrays.stream(AmmoCategory.values()).flatMap(category ->
                AmmoRecipeRegistry.getRecipesForCategory(category).stream())
                .filter(candidate -> candidate.requiredBlueprint() != null).findFirst().orElseThrow();
        int slot = AmmoWorkbenchBlockEntity.MATERIAL_START;
        for (var requirement : recipe.materials()) {
            inventory.setStackInSlot(slot++, new ItemStack(requirement.item().get(), requirement.count()));
        }
        // 先取走旧存档的异种产物，确保下一个断言验证的是缺蓝图。
        assertTrue(inventory.extractItem(0, 1, false).is(Items.IRON_INGOT));
        assertNull(workbench.takeRecipeMaterials(recipe, 1));
        var print = new ItemStack(recipe.requiredBlueprint().get());
        int blueprintSlot = AmmoWorkbenchBlockEntity.BLUEPRINT_SLOT;
        assertTrue(inventory.insertItem(blueprintSlot, print, false).isEmpty());
        assertNotNull(workbench.takeRecipeMaterials(recipe, 1));
        assertTrue(inventory.getStackInSlot(blueprintSlot).is(print.getItem()));
    }
}
