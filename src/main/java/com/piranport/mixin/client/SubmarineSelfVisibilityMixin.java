package com.piranport.mixin.client;

import com.piranport.client.PlayerRenderVisibility;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class SubmarineSelfVisibilityMixin {
    @Inject(method = "isBodyVisible", at = @At("HEAD"), cancellable = true)
    private void piranport$showLocalSubmarine(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof AbstractClientPlayer player
                && PlayerRenderVisibility.shouldShowSubmarineSelf(player)) {
            cir.setReturnValue(true);
        }
    }
}
