package com.piranport.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.vertex.PoseStack;
import com.piranport.skin.ClientSkinData;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerRenderer.class)
public abstract class SkinCoreArmMixin {
    // 左右手共用此处的手臂和袖子贴图，第一人称不会执行第三人称的皮肤覆盖层。
    @ModifyExpressionValue(method = "renderHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/PlayerSkin;texture()Lnet/minecraft/resources/ResourceLocation;"))
    private ResourceLocation piranport$armTexture(ResourceLocation original, PoseStack poseStack,
                                                  MultiBufferSource buffer, int light, AbstractClientPlayer player) {
        ResourceLocation texture = ClientSkinData.getActiveTexture(player.getUUID());
        return texture != null ? texture : original;
    }
}
