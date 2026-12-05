package com.piranport.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.piranport.PiranPort;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * TBD-1 Devastator with a long cockpit, low wing and ventral torpedo.
 *
 * <p>BOXES 由 小工具/dev_draw_<机型>_entity.py 与贴图同源生成，改模型必须同时重新生成贴图。
 */
public class TbdDevastatorModel<T extends Entity> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "tbd_devastator"), "main");

    private final ModelPart bb_main;

    public TbdDevastatorModel(ModelPart root) {
        this.bb_main = root.getChild("bb_main");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();
        partdefinition.addOrReplaceChild("bb_main",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-1.0F, -2.0F, -5.0F, 2.0F, 2.0F, 8.0F, new CubeDeformation(0.0F))
                        .texOffs(22, 0).addBox(-1.5F, -2.5F, -7.0F, 3.0F, 2.5F, 2.2F, new CubeDeformation(0.0F))
                        .texOffs(34, 0).addBox(-0.7F, -2.9F, -3.5F, 1.3F, 1.0F, 5.0F, new CubeDeformation(0.0F))
                        .texOffs(49, 0).addBox(-0.6F, -1.8F, 2.9F, 1.2F, 1.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 14).addBox(-7.0F, -1.1F, -2.8F, 6.0F, 0.1F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(21, 14).addBox(1.0F, -1.1F, -2.8F, 6.0F, 0.1F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(43, 14).addBox(-7.5F, -1.1F, -2.2F, 0.5F, 0.1F, 2.7F, new CubeDeformation(0.0F))
                        .texOffs(43, 14).addBox(7.0F, -1.1F, -2.2F, 0.5F, 0.1F, 2.7F, new CubeDeformation(0.0F))
                        .texOffs(0, 21).addBox(-2.6F, -1.4F, 4.5F, 5.2F, 0.1F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(17, 21).addBox(-0.1F, -3.7F, 4.4F, 0.2F, 2.4F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(30, 25).addBox(-0.2F, -2.9F, -7.2F, 0.5F, 3.2F, 0.2F, new CubeDeformation(0.0F))
                        .texOffs(34, 26).addBox(-0.5F, -1.9F, -7.6F, 0.9F, 1.0F, 0.7F, new CubeDeformation(0.0F))
                        .texOffs(45, 25).addBox(-1.2F, -0.5F, -1.9F, 0.7F, 1.0F, 1.0F, new CubeDeformation(0.0F))
                        .texOffs(45, 25).addBox(0.5F, -0.5F, -1.9F, 0.7F, 1.0F, 1.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 31).addBox(-0.5F, -0.2F, -3.8F, 1.0F, 1.0F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 24.0F, 0.0F));
        return LayerDefinition.create(meshdefinition, 64, 64);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay, int color) {
        bb_main.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
    }
}
