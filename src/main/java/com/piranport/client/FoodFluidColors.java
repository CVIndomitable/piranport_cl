package com.piranport.client;

import com.piranport.registry.FoodFluids;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

@EventBusSubscriber(modid = "piranport", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class FoodFluidColors {
    @SubscribeEvent
    public static void register(RegisterClientExtensionsEvent event) {
        for (var product : FoodFluids.Product.values()) {
            var id = ResourceLocation.fromNamespaceAndPath("piranport", product.name);
            event.registerFluidType(new IClientFluidTypeExtensions() {
                @Override public int getTintColor() { return product.tint; }
                @Override public ResourceLocation getStillTexture() { return ResourceLocation.withDefaultNamespace("block/water_still"); }
                @Override public ResourceLocation getFlowingTexture() { return ResourceLocation.withDefaultNamespace("block/water_flow"); }
            }, NeoForgeRegistries.FLUID_TYPES.get(id));
        }
    }
}
