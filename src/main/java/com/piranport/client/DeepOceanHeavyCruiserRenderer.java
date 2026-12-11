package com.piranport.client;

import com.piranport.client.model.HeavyCruiser907Model;
import com.piranport.npc.deepocean.DeepOceanHeavyCruiserEntity;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class DeepOceanHeavyCruiserRenderer
        extends MobRenderer<DeepOceanHeavyCruiserEntity, HeavyCruiser907Model> {

    public DeepOceanHeavyCruiserRenderer(EntityRendererProvider.Context context) {
        super(context, new HeavyCruiser907Model(context.bakeLayer(HeavyCruiser907Model.LAYER)), 0.68F);
    }

    @Override
    public ResourceLocation getTextureLocation(DeepOceanHeavyCruiserEntity entity) {
        return HeavyCruiser907Model.TEXTURE;
    }

    @Override
    public boolean shouldRender(DeepOceanHeavyCruiserEntity entity, Frustum frustum, double x, double y, double z) {
        if (super.shouldRender(entity, frustum, x, y, z)) return true;
        return entity.shouldRender(x, y, z)
                && frustum.isVisible(entity.getBoundingBoxForCulling().inflate(1.2F * entity.getScale()));
    }
}
