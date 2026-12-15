package com.piranport.item;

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
}
