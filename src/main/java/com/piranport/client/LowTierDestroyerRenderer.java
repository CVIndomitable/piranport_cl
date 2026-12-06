package com.piranport.client;

import com.piranport.PiranPort;
import com.piranport.client.model.LowTierDestroyerModel;
import com.piranport.entity.LowTierDestroyerEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class LowTierDestroyerRenderer extends MobRenderer<LowTierDestroyerEntity, LowTierDestroyerModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            PiranPort.MOD_ID, "textures/entity/deep_ocean/low_tier_destroyer.png");

    public LowTierDestroyerRenderer(EntityRendererProvider.Context context) {
        super(context, new LowTierDestroyerModel(context.bakeLayer(LowTierDestroyerModel.LAYER_LOCATION)), 0.42F);
    }

    @Override
    public ResourceLocation getTextureLocation(LowTierDestroyerEntity entity) {
        return TEXTURE;
    }
}
