package com.piranport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.piranport.PiranPort;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;

/** First-pass entry-tier fleet models generated from the local wiki art index. */
class AbyssFleetRenderer<T extends Mob> extends HumanoidMobRenderer<T, AbyssFleetModel<T>> {
    private final ResourceLocation texture;

    AbyssFleetRenderer(EntityRendererProvider.Context context, int art) {
        super(context, new AbyssFleetModel<>(art), 0.5F);
        texture = ResourceLocation.fromNamespaceAndPath(
                PiranPort.MOD_ID, "textures/entity/abyss_fleet/" + art + ".png");
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return texture;
    }

    @Override
    protected void scale(T entity, PoseStack poses, float partialTick) {
        float scale = Math.max(0.1F, entity.getBbHeight()) / 1.8F;
        poses.scale(scale, scale, scale);
    }

    @Override
    protected float getShadowRadius(T entity) {
        return Math.max(0.3F, entity.getBbWidth() * 0.5F);
    }
}
