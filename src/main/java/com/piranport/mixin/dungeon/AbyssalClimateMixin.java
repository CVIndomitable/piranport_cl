package com.piranport.mixin.dungeon;

import com.mojang.datafixers.util.Pair;
import com.piranport.worldgen.AbyssalOceanBiomeModifier;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;

@Mixin(MultiNoiseBiomeSourceParameterList.class)
abstract class AbyssalClimateMixin {
    @Shadow @Final @Mutable private Climate.ParameterList<Holder<Biome>> parameters;

    // Split the offshore band by temperature instead of adding a tied duplicate climate point.
    @Inject(method = "<init>", at = @At("RETURN"))
    private void piranport$offshore(MultiNoiseBiomeSourceParameterList.Preset preset,
                                     HolderGetter<Biome> registry, CallbackInfo ci) {
        if (preset != MultiNoiseBiomeSourceParameterList.Preset.OVERWORLD) return;
        // Bootstrap's UniversalLookup.get creates a placeholder even for absent mod biomes.
        if (registry instanceof HolderLookup<Biome> lookup
                && lookup.listElementIds().noneMatch(AbyssalOceanBiomeModifier.KEY::equals)) return;
        var ocean = registry.get(AbyssalOceanBiomeModifier.KEY);
        if (ocean.isEmpty()) return;
        var values = new ArrayList<Pair<Climate.ParameterPoint, Holder<Biome>>>();
        for (var entry : parameters.values()) {
            var point = entry.getFirst();
            var temp = point.temperature();
            if (!entry.getSecond().is(Biomes.MUSHROOM_FIELDS) || temp.min() >= 0 || temp.max() < 0) {
                values.add(entry);
                continue;
            }
            values.add(Pair.of(piranport$temperature(point, new Climate.Parameter(temp.min(), -1)), ocean.get()));
            values.add(Pair.of(piranport$temperature(point, new Climate.Parameter(0, temp.max())), entry.getSecond()));
        }
        parameters = new Climate.ParameterList<>(values);
    }

    private static Climate.ParameterPoint piranport$temperature(Climate.ParameterPoint point, Climate.Parameter temperature) {
        return new Climate.ParameterPoint(temperature, point.humidity(), point.continentalness(), point.erosion(),
                point.depth(), point.weirdness(), point.offset());
    }
}
