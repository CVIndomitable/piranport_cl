package com.piranport.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Tank and pipe contents only. No world blocks or buckets. */
public final class FoodFluids {
    private static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, "piranport");
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, "piranport");

    public enum Product {
        APPLE_JUICE("apple_juice", 0xFFEDAC40), PINEAPPLE_JUICE("pineapple_juice", 0xFFFFDA55),
        WATERMELON_JUICE("watermelon_juice", 0xFFEE595C), SOYBEAN_MILK("soybean_milk", 0xFFFFF3CD),
        EDIBLE_OIL("edible_oil", 0xFFDA941B), BRINE("brine", 0xFF8DDAE6);

        public final String name;
        public final int tint;

        Product(String name, int tint) {
            this.name = name;
            this.tint = tint;
        }
    }

    public static void register(IEventBus bus) {
        for (Product product : Product.values()) {
            var type = TYPES.register(product.name, () -> new FluidType(FluidType.Properties.create()
                    .descriptionId("fluid_type.piranport." + product.name)) {});
            var source = FLUIDS.register(product.name, () -> new BaseFlowingFluid.Source(properties(product)));
            FLUIDS.register("flowing_" + product.name, () -> new BaseFlowingFluid.Flowing(properties(product)));
        }
        TYPES.register(bus);
        FLUIDS.register(bus);
    }

    private static BaseFlowingFluid.Properties properties(Product product) {
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("piranport", product.name);
        return new BaseFlowingFluid.Properties(() -> NeoForgeRegistries.FLUID_TYPES.get(id),
                () -> net.minecraft.core.registries.BuiltInRegistries.FLUID.get(id),
                () -> net.minecraft.core.registries.BuiltInRegistries.FLUID.get(id.withPrefix("flowing_")));
    }
}
