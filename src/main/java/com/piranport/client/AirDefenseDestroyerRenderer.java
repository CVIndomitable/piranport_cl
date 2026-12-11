package com.piranport.client;

import com.piranport.client.model.AirDefenseDestroyerModel;
import com.piranport.npc.deepocean.DeepOceanAirDefenseDestroyerEntity;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

public final class AirDefenseDestroyerRenderer extends MobRenderer<DeepOceanAirDefenseDestroyerEntity, AirDefenseDestroyerModel> {
    public AirDefenseDestroyerRenderer(EntityRendererProvider.Context context) {
        super(context, new AirDefenseDestroyerModel(context.bakeLayer(AirDefenseDestroyerModel.LAYER_LOCATION)), .65F);
    }

    @Override
    public boolean shouldRender(DeepOceanAirDefenseDestroyerEntity entity, Frustum frustum, double x, double y, double z) {
        if (super.shouldRender(entity, frustum, x, y, z)) return true;
        // 装甲尾和发射筒远超原有碰撞箱，转身时也要保留可见部分。
        float scale = entity.getScale();
        return entity.shouldRender(x, y, z) && frustum.isVisible(new AABB(
                -4 * scale, -.1 * scale, -4 * scale, 4 * scale, 7 * scale, 4 * scale
        ).move(entity.position()));
    }

    @Override
    public ResourceLocation getTextureLocation(DeepOceanAirDefenseDestroyerEntity entity) {
        return AirDefenseDestroyerModel.TEXTURE;
    }
}
