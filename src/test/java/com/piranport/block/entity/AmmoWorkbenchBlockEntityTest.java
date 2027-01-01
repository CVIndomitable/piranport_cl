package com.piranport.block.entity;

import com.piranport.ammo.AmmoRecipeRegistry;
import com.piranport.menu.AmmoWorkbenchMenu;
import com.piranport.registry.ModBlocks;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@org.junit.jupiter.api.Tag("mc-bootstrap")
class AmmoWorkbenchBlockEntityTest {
    private static RegistryAccess registries;

    @BeforeAll
    static void bootstrap() {
        ModRegistryFixture.bootstrap();
        registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    private static AmmoWorkbenchBlockEntity bench() {
        return new AmmoWorkbenchBlockEntity(BlockPos.ZERO, ModBlocks.AMMO_WORKBENCH.get().defaultBlockState());
    }

    private static void tick(AmmoWorkbenchBlockEntity bench, int ticks) {
        for (int i = 0; i < ticks; i++) {
            AmmoWorkbenchBlockEntity.serverTick(null, BlockPos.ZERO, bench.getBlockState(), bench);
        }
    }

    @Test
    void closesWithoutCancellingAndAnotherMenuCollectsExactlyOnceAfterReload() {
        var recipe = AmmoRecipeRegistry.findById("missile_terrier");
        var bench = bench();
        var first = new AmmoWorkbenchMenu(1, new Inventory(null), bench);
        int slot = 1;
        for (var mat : recipe.materials()) {
            bench.getItemHandler().setStackInSlot(slot++, new ItemStack(mat.item().get(), mat.getRequired(2)));
        }
        assertTrue(bench.startCrafting(recipe, 2));
        tick(bench, 7);
        first.removed(null);
        tick(bench, 105);
        assertEquals(112, bench.getCraftingProgress());

        var restored = bench();
        restored.loadWithComponents(bench.saveWithoutMetadata(registries), registries);
        var second = new AmmoWorkbenchMenu(2, new Inventory(null), restored);
        assertEquals(112, second.getProgress());
        assertEquals(recipe.craftTimeTicks() * 2, second.getTotalTime());
        assertEquals(recipe, second.getCraftingRecipe());
        assertEquals(2, second.getCraftingQuantity());
        tick(restored, second.getTotalTime() - second.getProgress() - 1);
        assertTrue(second.isCrafting());
        assertFalse(second.getSlot(0).hasItem());
        tick(restored, 1);
        assertFalse(second.isCrafting());
        assertTrue(ItemStack.matches(recipe.getResultStack(2), second.quickMoveStack(null, 0)));
        tick(restored, 200);
        assertFalse(second.getSlot(0).hasItem());
        assertTrue(restored.saveWithoutMetadata(registries).getList("pendingMaterials", Tag.TAG_COMPOUND).isEmpty());
    }

    @Test
    void twoOpenMenusShareOneOrderAndCancellationReturnsExactStacksToTheirSlots() {
        var bench = bench();
        var first = new AmmoWorkbenchMenu(1, new Inventory(null), bench);
        var inventory = new Inventory(null);
        var second = new AmmoWorkbenchMenu(2, inventory, bench);
        var recipe = AmmoRecipeRegistry.findById("shell_he_s");
        var copper = new ItemStack(Items.COPPER_INGOT, 8);
        copper.set(DataComponents.CUSTOM_NAME, Component.literal("铜"));
        var slots = bench.getItemHandler();
        slots.setStackInSlot(3, copper.copy());
        slots.setStackInSlot(5, new ItemStack(Items.GUNPOWDER, 4));
        assertTrue(bench.startCrafting(recipe, 2));
        assertFalse(bench.startCrafting(recipe, 2));
        assertEquals(4, slots.getStackInSlot(3).getCount());
        assertEquals(2, slots.getStackInSlot(5).getCount());
        tick(bench, 25);
        assertEquals(first.getProgress(), second.getProgress());
        first.removed(null);
        assertTrue(second.isCrafting());
        assertFalse(second.getSlot(3).mayPlace(copper));
        inventory.setItem(9, copper.copy());
        second.quickMoveStack(null, AmmoWorkbenchBlockEntity.TOTAL_SLOTS);
        assertEquals(4, slots.getStackInSlot(3).getCount());

        short orderId = second.getOrderId();
        bench.cancelCrafting(orderId);
        bench.cancelCrafting(orderId);
        assertFalse(second.isCrafting());
        assertTrue(ItemStack.matches(copper, slots.getStackInSlot(3)));
        assertEquals(4, slots.getStackInSlot(5).getCount());
        assertTrue(bench.startCrafting(recipe, 1));
        bench.cancelCrafting(orderId);
        assertTrue(bench.isCrafting());
        tick(bench, recipe.craftTimeTicks());
        assertTrue(ItemStack.matches(recipe.getResultStack(1), slots.getStackInSlot(0)));
    }

    @Test
    void syncsActualRecipeQuantityAndProgressToASeparateClientMenu() {
        var server = bench();
        var client = bench();
        var menu = new AmmoWorkbenchMenu(1, new Inventory(null), client);
        var recipe = AmmoRecipeRegistry.findById("shell_vt_s");
        int slot = 2;
        for (var mat : recipe.materials()) {
            server.getItemHandler().setStackInSlot(slot++, new ItemStack(mat.item().get(), mat.getRequired(3)));
        }
        server.getItemHandler().setStackInSlot(6, new ItemStack(recipe.requiredBlueprint().get()));
        assertTrue(server.startCrafting(recipe, 3));
        tick(server, 23);
        for (int i = 0; i < server.dataAccess.getCount(); i++) menu.setData(i, server.dataAccess.get(i));
        assertEquals(recipe, menu.getCraftingRecipe());
        assertEquals(3, menu.getCraftingQuantity());
        assertEquals(23, menu.getProgress());
        assertEquals(3 * recipe.craftTimeTicks(), menu.getTotalTime());
        var restored = bench();
        restored.loadWithComponents(server.saveWithoutMetadata(registries), registries);
        restored.cancelCrafting(menu.getOrderId());
        for (int i = 0; i < restored.dataAccess.getCount(); i++) menu.setData(i, restored.dataAccess.get(i));
        assertFalse(menu.isCrafting());
        assertNull(menu.getCraftingRecipe());
        assertEquals(0, menu.getCraftingQuantity());
        assertTrue(restored.getItemHandler().getStackInSlot(1).isEmpty());
        assertEquals(6, restored.getItemHandler().getStackInSlot(2).getCount());
        assertTrue(restored.getItemHandler().getStackInSlot(6).is(recipe.requiredBlueprint().get()));
    }

    @Test
    void legacyOwnerAndFullInputsDoNotLoseOrDuplicateRefunds() {
        var source = bench();
        var slots = source.getItemHandler();
        slots.setStackInSlot(1, new ItemStack(Items.COPPER_INGOT, 2));
        slots.setStackInSlot(2, new ItemStack(Items.GUNPOWDER));
        var recipe = AmmoRecipeRegistry.findById("shell_he_s");
        assertTrue(source.startCrafting(recipe, 1));
        for (int i = 1; i <= 5; i++) slots.setStackInSlot(i, new ItemStack(Items.STONE, 64));
        CompoundTag old = source.saveWithoutMetadata(registries);
        old.putUUID("craftingOwner", UUID.randomUUID());
        old.getList("pendingMaterials", Tag.TAG_COMPOUND).forEach(entry -> ((CompoundTag) entry).remove("Slot"));
        var restored = bench();
        restored.loadWithComponents(old, registries);
        restored.cancelCrafting(restored.getOrderId());
        assertFalse(restored.isCrafting());
        var reloaded = bench();
        reloaded.loadWithComponents(restored.saveWithoutMetadata(registries), registries);
        var inputs = reloaded.getItemHandler();
        inputs.extractItem(1, 64, false);
        inputs.extractItem(2, 64, false);
        tick(reloaded, 3);
        assertTrue(ItemStack.matches(new ItemStack(Items.COPPER_INGOT, 2), inputs.getStackInSlot(1)));
        assertTrue(ItemStack.matches(new ItemStack(Items.GUNPOWDER), inputs.getStackInSlot(2)));
        assertTrue(reloaded.startCrafting(recipe, 1));
    }
}
