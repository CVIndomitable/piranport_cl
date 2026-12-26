package com.piranport.client;

import com.piranport.PiranPort;
import com.piranport.client.model.FloatingTargetModel;
import net.minecraft.client.renderer.entity.ArmorStandRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.decoration.ArmorStand;

/** Keep the vanilla equipment layers and the hit wobble. */
public final class FloatingTargetRenderer extends ArmorStandRenderer {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            PiranPort.MOD_ID, "textures/entity/floating_target.png");

    public FloatingTargetRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new FloatingTargetModel(context.bakeLayer(FloatingTargetModel.LAYER));
    }

    @Override
    public ResourceLocation getTextureLocation(ArmorStand target) {
        return TEXTURE;
    }
}
