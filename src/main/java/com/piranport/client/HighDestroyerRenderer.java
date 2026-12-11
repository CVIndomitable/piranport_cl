package com.piranport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.piranport.PiranPort;
import com.piranport.client.model.HighDestroyerModel;
import com.piranport.npc.deepocean.DeepOceanDestroyerEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class HighDestroyerRenderer extends MobRenderer<DeepOceanDestroyerEntity, HighDestroyerModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            PiranPort.MOD_ID, "textures/entity/deep_ocean/high_destroyer.png");

    public HighDestroyerRenderer(EntityRendererProvider.Context context) {
        super(context, new HighDestroyerModel(context.bakeLayer(HighDestroyerModel.LAYER_LOCATION)), 0.42F);
    }

    @Override
    protected void setupRotations(DeepOceanDestroyerEntity entity, PoseStack poseStack, float ageInTicks,
                                  float bodyYaw, float partialTick, float scale) {
        poseStack.translate(0F, waterBobOffset(entity.isAlive() && entity.isInWater(), ageInTicks), 0F);
        super.setupRotations(entity, poseStack, ageInTicks, bodyYaw, partialTick, scale);
    }

    static float waterBobOffset(boolean afloat, float ageInTicks) {
        return afloat ? 0.06F * Mth.sin(ageInTicks * (Mth.TWO_PI / 80F)) : 0F;
    }

    @Override
    public ResourceLocation getTextureLocation(DeepOceanDestroyerEntity entity) {
        return TEXTURE;
    }
}
