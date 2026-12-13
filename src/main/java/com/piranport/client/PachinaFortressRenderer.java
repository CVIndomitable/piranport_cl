package com.piranport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.piranport.PiranPort;
import com.piranport.npc.deepocean.DeepOceanBossEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Dedicated static fortress renderer for PACHINA's lying pilot, monster maw, turret and armored hands. */
final class PachinaFortressRenderer extends MobRenderer<DeepOceanBossEntity, PachinaFortressModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            PiranPort.MOD_ID, "textures/entity/pachina_fortress.png");

    PachinaFortressRenderer(EntityRendererProvider.Context context) {
        super(context,
                new PachinaFortressModel(context.bakeLayer(PachinaFortressModel.LAYER_LOCATION)),
                0.9F);
    }

    @Override
    public ResourceLocation getTextureLocation(DeepOceanBossEntity entity) {
        return TEXTURE;
    }

    @Override
    protected void scale(DeepOceanBossEntity entity, PoseStack poses, float partialTick) {
        float scale = Math.max(0.1F, entity.getBbHeight()) / 1.8F;
        poses.scale(scale, scale, scale);
    }

    @Override
    protected float getShadowRadius(DeepOceanBossEntity entity) {
        return Math.max(0.5F, entity.getBbWidth() * 0.55F);
    }
}
