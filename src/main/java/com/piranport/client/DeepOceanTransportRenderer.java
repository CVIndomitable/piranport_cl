package com.piranport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.piranport.npc.deepocean.DeepOceanTransportEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/** 末地船式阶梯船艏、开放甲板和抬高的尾舱。 */
public class DeepOceanTransportRenderer extends EntityRenderer<DeepOceanTransportEntity> {
    private record Palette(int hull, int trim, int deck, int accent) {}

    private static final Palette END = new Palette(0xD5C992, 0x86689B, 0xE6DAB1, 0xC2A9D4);
    private static final Palette NETHER = new Palette(0x623337, 0x342429, 0xA45049, 0xE2984E);
    private static final Palette OCEAN = new Palette(0x548C7B, 0x315D58, 0x8EBBB0, 0x9EECD9);

    public DeepOceanTransportRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 1.0f;
    }

    @Override
    public void render(DeepOceanTransportEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - entityYaw));

        VertexConsumer consumer = SimpleEntityRenderShapes.translucentConsumer(buffer);
        Matrix4f pose = poseStack.last().pose();
        Palette palette = switch (entity.getLivery()) {
            case END -> END;
            case NETHER -> NETHER;
            case OCEAN -> OCEAN;
        };
        box(consumer, pose, packedLight, palette.trim, -0.66F,-0.40F,-1.96F, 0.66F,0.05F,2.32F);
        box(consumer, pose, packedLight, palette.hull, -1.0F,0.05F,-1.88F, 1.0F,0.54F,2.38F);
        box(consumer, pose, packedLight, palette.hull, -0.72F,0.21F,-2.38F, 0.72F,0.60F,-1.88F);
        box(consumer, pose, packedLight, palette.hull, -0.36F,0.37F,-2.82F, 0.36F,0.67F,-2.38F);
        box(consumer, pose, packedLight, palette.trim, -0.17F,0.51F,-3.14F, 0.17F,0.75F,-2.82F);
        box(consumer, pose, packedLight, palette.deck, -0.80F,0.54F,-1.86F, 0.80F,0.69F,2.22F);
        box(consumer, pose, packedLight, palette.trim, -1.02F,0.54F,-1.86F, -0.80F,0.82F,2.32F);
        box(consumer, pose, packedLight, palette.trim, 0.80F,0.54F,-1.86F, 1.02F,0.82F,2.32F);
        box(consumer, pose, packedLight, palette.hull, -0.76F,0.69F,0.98F, 0.76F,1.54F,2.27F);
        box(consumer, pose, packedLight, palette.accent, -0.56F,1.20F,0.95F, 0.56F,1.41F,0.99F);
        box(consumer, pose, packedLight, palette.trim, -0.91F,1.54F,0.82F, 0.91F,1.76F,2.44F);
        box(consumer, pose, packedLight, palette.deck, -0.66F,1.76F,0.99F, 0.66F,1.93F,2.30F);
        box(consumer, pose, packedLight, palette.trim, -0.06F,0.69F,-0.59F, 0.06F,2.14F,-0.47F);
        box(consumer, pose, packedLight, palette.accent, -0.03F,1.53F,-0.47F, 0.03F,2.09F,0.04F);

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void box(VertexConsumer vertices, Matrix4f pose, int light, int color,
                            float x0, float y0, float z0, float x1, float y1, float z1) {
        SimpleEntityRenderShapes.renderCuboid(vertices, pose, x0, y0, z0, x1, y1, z1,
                (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 1, light);
    }

    @Override
    public ResourceLocation getTextureLocation(DeepOceanTransportEntity entity) {
        return ResourceLocation.withDefaultNamespace("textures/entity/boat/oak.png");
    }
}
