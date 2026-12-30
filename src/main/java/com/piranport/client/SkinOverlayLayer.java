package com.piranport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.piranport.PiranPort;
import com.piranport.skin.ClientSkinData;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Render layer that overlays a custom skin texture on the player model
 * when they have an active skin core equipped.
 * Skin textures are located at: assets/piranportr/textures/skin/skin_{id}.png
 * These should be standard 64x64 player skin format PNG files.
 */
public class SkinOverlayLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    public SkinOverlayLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                       AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        int skinId = ClientSkinData.getActiveSkin(player.getUUID());
        if (skinId <= 0 || skinId > ClientSkinData.MAX_SKIN_ID) {
            // WHY：本方法每个玩家模型每帧都会被调用，而"没装备皮肤核心"是默认状态。
            // 这里必须静默早退，警告只在 ClientSkinData.setActiveSkin（每次同步一次）里打。
            return;
        }
        if (PlayerRenderVisibility.isHiddenFromSelfRender(player)) return;

        ResourceLocation skinTexture = ResourceLocation.fromNamespaceAndPath(
                PiranPort.MOD_ID, "textures/skin/skin_" + skinId + ".png");

        // 必须用 entityTranslucent 而非 entityCutout：皮肤是叠在玩家自身模型上的双面渲染，
        // cutout 着色器不做 alpha 混合，背面与正面深度冲突（z-fighting）会让整个皮肤变黑、
        // 只在穿模缝隙里透出彩色。
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(skinTexture));
        this.getParentModel().renderToBuffer(poseStack, vc, packedLight,
                OverlayTexture.NO_OVERLAY, -1);
    }
}
