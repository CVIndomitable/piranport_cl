package com.piranport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.piranport.npc.deepocean.DeepOceanYamatoEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

public final class YamatoRenderer extends AbyssFleetRenderer<DeepOceanYamatoEntity> {
    public YamatoRenderer(EntityRendererProvider.Context context) {
        super(context, 990);
    }

    @Override
    public void render(DeepOceanYamatoEntity entity, float yaw, float partialTick, PoseStack poses,
                       MultiBufferSource buffers, int light) {
        super.render(entity, yaw, partialTick, poses, buffers, light);
        for (int slot = 0; slot < 3; slot++) {
            if ((entity.shieldMask() & (1 << slot)) == 0) continue;
            double angle = DeepOceanYamatoEntity.shieldAngle(entity.level().getGameTime(), partialTick, slot);
            poses.pushPose();
            poses.mulPose(Axis.YP.rotation((float) -angle));
            poses.translate(DeepOceanYamatoEntity.SHIELD_RADIUS, 0, 0);
            float halfWidth = DeepOceanYamatoEntity.SHIELD_HALF_WIDTH;
            SimpleEntityRenderShapes.renderCuboid(poses, buffers, light,
                    -0.04F, DeepOceanYamatoEntity.SHIELD_BOTTOM, -halfWidth,
                    0.04F, DeepOceanYamatoEntity.SHIELD_TOP, halfWidth, 0.61F, 1F, 0.68F, 0.5F);
            poses.popPose();
        }
    }
}
