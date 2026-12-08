package com.piranport.client;

import com.piranport.client.model.LightCruiserModel;
import com.piranport.npc.deepocean.DeepOceanLightCruiserEntity;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class LightCruiserRenderer extends MobRenderer<DeepOceanLightCruiserEntity, LightCruiserModel> {
    public LightCruiserRenderer(EntityRendererProvider.Context context) {
        super(context, new LightCruiserModel(context.bakeLayer(LightCruiserModel.LAYER)), .55F);
    }

    @Override
    public ResourceLocation getTextureLocation(DeepOceanLightCruiserEntity entity) {
        return LightCruiserModel.TEXTURE;
    }

    @Override
    public boolean shouldRender(DeepOceanLightCruiserEntity entity, Frustum frustum, double x, double y, double z) {
        if (super.shouldRender(entity, frustum, x, y, z)) return true;
        float scale = entity.getScale();
        return entity.shouldRender(x, y, z)
                && frustum.isVisible(entity.getBoundingBoxForCulling().inflate(1.1F * scale, 0, 1.1F * scale));
    }
}
