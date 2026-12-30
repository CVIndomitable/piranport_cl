package com.piranport.item;

import com.piranport.recipe.FuelPackingRecipe;
import com.piranport.registry.ModItems;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import java.util.List;
import com.piranport.testsupport.ModRegistryFixture;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;
import net.neoforged.neoforge.fluids.capability.wrappers.FluidBucketWrapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@org.junit.jupiter.api.Tag("mc-bootstrap")
class ShipFuelTest {
    @BeforeAll
    static void bootstrap() {
        ModRegistryFixture.bootstrap();
    }

    @Test
    void wholeBucketRequiresSpaceAndReturnsEmptyBucket() {
        var bucket = new FluidBucketWrapper(new ItemStack(Items.WATER_BUCKET));
        assertEquals(0, ShipFuel.drain(bucket, bucket.getFluidInTank(0), 9).points());
        assertTrue(bucket.getContainer().is(Items.WATER_BUCKET));
        var fill = ShipFuel.drain(bucket, bucket.getFluidInTank(0), 10);
        assertEquals(10, fill.points());
        assertTrue(fill.remainder().is(Items.BUCKET));
    }

    @Test
    void partialTankKeepsSubPointRemainder() {
        var type = DataComponentType.<SimpleFluidContent>builder().persistent(SimpleFluidContent.CODEC).build();
        var tank = new FluidHandlerItemStack(() -> type, new ItemStack(Items.BUCKET), 2000);
        tank.fill(new FluidStack(Fluids.WATER, 1250), FluidAction.EXECUTE);
        assertEquals(4, ShipFuel.drain(tank, tank.getFluid(), 4).points());
        assertEquals(850, tank.getFluid().getAmount());
        assertEquals(8, ShipFuel.drain(tank, tank.getFluid(), 20).points());
        assertEquals(50, tank.getFluid().getAmount());
    }

    @Test
    void furnaceRoundsOnceAndReturnsDeclaredContainer() {
        assertEquals(4, ShipFuel.furnace(new ItemStack(Items.OAK_PLANKS, 3), 300, 10).points());
        assertEquals(2, ShipFuel.furnace(new ItemStack(Items.STICK, 3), 100, 10).count());
        assertTrue(ShipFuel.furnace(new ItemStack(Items.LAVA_BUCKET), 20000, 100).remainder().is(Items.BUCKET));
    }

    @Test
    void packingRejectsOrdinaryFuelAndMixedInputs() {
        var recipe = new FuelPackingRecipe(CraftingBookCategory.MISC);
        for (var item : List.of(Items.COAL, Items.LAVA_BUCKET, Items.WATER_BUCKET, ModItems.FUEL.get())) {
            var input = CraftingInput.of(1, 1, List.of(new ItemStack(item)));
            assertFalse(recipe.matches(input, null));
            assertTrue(recipe.assemble(input, null).isEmpty());
        }
        assertFalse(recipe.matches(CraftingInput.of(2, 1,
                List.of(new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.PAPER))), null));
    }

    @Test
    void taggedBucketPreviewPreservesInputAndReturnsContainer() throws Exception {
        // 测试环境不加载数据包，用水桶临时模拟第三方燃油桶。
        var constructor = net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        constructor.newInstance().registerItem(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM,
                (stack, context) -> new FluidBucketWrapper(stack), Items.WATER_BUCKET);
        var registry = net.minecraft.core.registries.BuiltInRegistries.FLUID;
        var previous = registry.getTags().collect(java.util.stream.Collectors.toMap(
                pair -> pair.getFirst(), pair -> pair.getSecond().stream().toList()));
        var tag = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.FLUID,
                net.minecraft.resources.ResourceLocation.parse("piranportr:ship_fuels"));
        try {
            registry.bindTags(java.util.Map.of(tag, List.of(Fluids.WATER.builtInRegistryHolder())));
            var recipe = new FuelPackingRecipe(CraftingBookCategory.MISC);
            var bucket = new ItemStack(Items.WATER_BUCKET);
            var input = CraftingInput.of(1, 1, List.of(bucket));
            assertTrue(recipe.matches(input, null));
            assertTrue(recipe.assemble(input, null).is(ModItems.FUEL.get()));
            assertTrue(recipe.getRemainingItems(input).get(0).is(Items.BUCKET));
            assertTrue(bucket.is(Items.WATER_BUCKET));
        } finally {
            registry.bindTags(previous);
        }
    }
}
