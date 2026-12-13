package com.piranport.mixin.player;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.piranport.entity.ReconMapOrigin;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MapItem.class)
abstract class ReconMapItemMixin {
    @ModifyExpressionValue(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getX()D"))
    private double piranport$sampleX(double original, Level level, Entity holder, MapItemSavedData map) {
        ReconMapOrigin origin = ReconMapOrigin.forUpdate(holder, map);
        return origin == null ? original : origin.x();
    }

    @ModifyExpressionValue(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getZ()D"))
    private double piranport$sampleZ(double original, Level level, Entity holder, MapItemSavedData map) {
        ReconMapOrigin origin = ReconMapOrigin.forUpdate(holder, map);
        return origin == null ? original : origin.z();
    }
}
