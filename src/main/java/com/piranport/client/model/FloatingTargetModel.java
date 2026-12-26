package com.piranport.client.model;

import com.piranport.PiranPort;
import net.minecraft.client.model.ArmorStandArmorModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;

public final class FloatingTargetModel extends ArmorStandArmorModel {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "floating_target"), "main");

    public FloatingTargetModel(ModelPart root) {
        super(root);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4, -6, -4, 8, 6, 8), PartPose.offset(0, 1, 0));
        root.addOrReplaceChild("hat", CubeListBuilder.create()
                .texOffs(0, 14).addBox(-6, -7, -6, 12, 1, 12)
                .texOffs(32, 0).addBox(-4, -9, -4, 8, 2, 8), PartPose.offset(0, 1, 0));
        root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 27).addBox(-4, 1, -3, 8, 11, 6)
                .texOffs(28, 27).addBox(-12, 2, -2, 8, 4, 4)
                .texOffs(28, 35).addBox(4, 2, -2, 8, 4, 4)
                .texOffs(52, 27).addBox(-1, 12, -1, 2, 9, 2)
                .texOffs(0, 44).addBox(-7, 21, -6, 14, 3, 12), PartPose.ZERO);

        // Empty joints keep equipped armor in its normal pose, independent of the straw crossbar.
        root.addOrReplaceChild("right_arm", CubeListBuilder.create(), PartPose.offset(-5, 2, 0));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create(), PartPose.offset(5, 2, 0));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.offset(-1.9F, 12, 0));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.offset(1.9F, 12, 0));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(ArmorStand target, float swing, float amount, float age, float yaw, float pitch) {
        super.setupAnim(target, swing, amount, age, yaw, pitch);
        hat.visible = target.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
    }
}
