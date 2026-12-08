package com.piranport.client;

import com.piranport.client.model.BattleCruiser910Model;
import com.piranport.npc.deepocean.DeepOceanBattleCruiserEntity;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class DeepOceanBattleCruiserRenderer
        extends MobRenderer<DeepOceanBattleCruiserEntity, BattleCruiser910Model> {

    public DeepOceanBattleCruiserRenderer(EntityRendererProvider.Context context) {
        super(context, new BattleCruiser910Model(context.bakeLayer(BattleCruiser910Model.LAYER)), .76F);
    }

    @Override
    public ResourceLocation getTextureLocation(DeepOceanBattleCruiserEntity entity) {
        return BattleCruiser910Model.TEXTURE;
    }

    @Override
    public boolean shouldRender(DeepOceanBattleCruiserEntity entity, Frustum frustum, double x, double y, double z) {
        if (super.shouldRender(entity, frustum, x, y, z)) return true;
        return entity.shouldRender(x, y, z)
                && frustum.isVisible(entity.getBoundingBoxForCulling().inflate(1.4F * entity.getScale()));
    }
}
