package com.piranport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.piranport.PiranPort;
import com.piranport.client.model.LostTransportModel;
import com.piranport.npc.deepocean.DeepOceanSupplyEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class LostTransportRenderer extends MobRenderer<DeepOceanSupplyEntity, LostTransportModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            PiranPort.MOD_ID, "textures/entity/deep_ocean/lost_transport.png");
    private final AlexSlimMobRenderer<DeepOceanSupplyEntity> ordinarySupply;

    public LostTransportRenderer(EntityRendererProvider.Context context) {
        super(context, new LostTransportModel(context.bakeLayer(LostTransportModel.LAYER_LOCATION)), 1F);
        ordinarySupply = new AlexSlimMobRenderer<>(context);
    }

    @Override
    public void render(DeepOceanSupplyEntity entity, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        if (entity.isLostTransport()) {
            super.render(entity, yaw, partialTick, pose, buffers, light);
        } else {
            ordinarySupply.render(entity, yaw, partialTick, pose, buffers, light);
        }
    }

    @Override
    protected float getShadowRadius(DeepOceanSupplyEntity entity) {
        return entity.isLostTransport() ? super.getShadowRadius(entity) : ordinarySupply.getShadowRadius(entity);
    }

    @Override
    public ResourceLocation getTextureLocation(DeepOceanSupplyEntity entity) {
        return entity.isLostTransport() ? TEXTURE : ordinarySupply.getTextureLocation(entity);
    }
}
