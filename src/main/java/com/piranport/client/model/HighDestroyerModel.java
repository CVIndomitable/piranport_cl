package com.piranport.client.model;

import com.piranport.PiranPort;
import com.piranport.npc.deepocean.DeepOceanDestroyerEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Map;

public final class HighDestroyerModel extends HierarchicalModel<DeepOceanDestroyerEntity> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "high_destroyer"), "main");
    private final ModelPart root;
    private final ModelPart tail;
    private final ModelPart stem;
    private final ModelPart fork;

    public HighDestroyerModel(ModelPart baked) {
        float[][] fluke = {{0,1.1F,1.5F,1,.35F}, {4,3.5F,2.9F,1.3F,.45F},
                {8,6.9F,3,1.12F,.6F}, {12,10.4F,1.85F,.78F,.75F}, {15,12.8F,.25F,.25F,.85F}};
        ModelPart leftFluke = segment(HighDestroyerHull.tailSection(5, -1, fluke), 0, 0, Map.of());
        ModelPart rightFluke = segment(HighDestroyerHull.tailSection(5, 1, fluke), 0, 0, Map.of());
        fork = segment(HighDestroyerHull.tailSection(4, 0, new float[][]{
                {-2.5F,0,3.1F,2.4F,.4F}, {3,0,2.8F,1.9F,.4F}, {7,0,1.5F,1.15F,.4F}}),
                0, 10, Map.of("port_fluke", leftFluke, "starboard_fluke", rightFluke));
        stem = segment(HighDestroyerHull.tailSection(4, 0, new float[][]{
                {-2.5F,0,4.9F,3.4F,.3F}, {3,0,4.5F,3.1F,.4F}, {7,0,3.3F,2.4F,.4F}, {12,0,2.3F,1.8F,.4F}}),
                0, 16, Map.of("fork", fork));
        tail = segment(HighDestroyerHull.tailSection(4, 0, new float[][]{
                {-3,0,9,6.9F,0}, {3,0,8.6F,6.2F,.1F}, {10,0,6.1F,4.3F,.3F}, {18.5F,0,4,3,.3F}}),
                2, 7, Map.of("stem", stem));
        root = new ModelPart(List.of(HighDestroyerHull.jaws()), Map.of("details", baked, "tail", tail));
        root.setPos(0F, 8F, -.05010438F);
        root.xScale = .53523966F;
        root.yScale = .5F;
        root.zScale = .50104384F;
    }

    private static ModelPart segment(HighDestroyerHull mesh, float y, float z, Map<String, ModelPart> children) {
        var part = new ModelPart(List.of(mesh), children);
        var pose = PartPose.offset(0, y, z);
        part.setInitialPose(pose);
        part.loadPose(pose);
        return part;
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(DeepOceanDestroyerEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        float phase = ageInTicks * Mth.TWO_PI / 76F;
        tail.yRot = .038F * Mth.sin(phase);
        stem.yRot = .058F * Mth.sin(phase - .48F);
        fork.yRot = .075F * Mth.sin(phase - .96F);
    }

    public static LayerDefinition createBodyLayer() {
        var mesh = new MeshDefinition();
        var body = mesh.getRoot();
        addPilot(body);
        addEquipment(body);
        return LayerDefinition.create(mesh, 512, 512);
    }

    private static void addPilot(PartDefinition body) {
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 226).addBox(-3.9F, -4.4F, -3.1F, 8F, 8F, 6F)
                .texOffs(30, 226).addBox(-3F, 2.6F, -3F, 6F, 2F, 5F)
                .texOffs(54, 226).addBox(-3.85F, -2.9F, -3.55F, 8F, 3F, 2F)
                .texOffs(76, 226).addBox(-3.4F, 1.4F, -3.57F, 7F, 1F, 1F)
                .texOffs(94, 226).addBox(-4.4F, -5.3F, -3.25F, 9F, 2F, 7F)
                .texOffs(128, 226).addBox(-4.5F, -4.4F, 1F, 9F, 8F, 3F),
                PartPose.offsetAndRotation(0.3F, -13.5F, -34.4F, -0.05236F, -0.087266F, -0.122173F));
        head.addOrReplaceChild("fringe", CubeListBuilder.create()
                .texOffs(154, 226).addBox(-2.4F, -0.6F, -1F, 5F, 2F, 3F),
                PartPose.offsetAndRotation(-1.1F, -4.5F, -2.8F, 0F, 0F, -0.453786F));
        head.addOrReplaceChild("bang", CubeListBuilder.create()
                .texOffs(172, 226).addBox(-0.3F, -0.4F, -1F, 4F, 2F, 2F),
                PartPose.offsetAndRotation(1.9F, -4.5F, -3.05F, -0.10472F, 0.05236F, 0.593412F));
        head.addOrReplaceChild("lens", CubeListBuilder.create()
                .texOffs(186, 226).addBox(-1.8F, -1.75F, -0.7F, 4F, 4F, 2F)
                .texOffs(200, 226).addBox(-1.4F, -1.32F, -1.05F, 3F, 3F, 1F),
                PartPose.offset(-0.65F, -1.45F, -4.1F));
        head.addOrReplaceChild("port_hair", CubeListBuilder.create()
                .texOffs(210, 226).addBox(-1.1F, 0F, -1.25F, 3F, 6F, 3F)
                .texOffs(224, 226).addBox(-0.7F, 5.3F, -1.25F, 2F, 5F, 3F)
                .texOffs(236, 226).addBox(-0.55F, 9.8F, -1.5F, 2F, 3F, 2F),
                PartPose.offsetAndRotation(-3.3F, -3.4F, -0.9F, 0.069813F, -0.139626F, 0.139626F));
        head.addOrReplaceChild("port_lock", CubeListBuilder.create()
                .texOffs(246, 226).addBox(-1.2F, 0F, -0.8F, 3F, 9F, 3F)
                .texOffs(260, 226).addBox(-0.7F, 8F, -0.8F, 2F, 5F, 2F),
                PartPose.offsetAndRotation(-3.55F, -2.9F, 1.25F, 0.314159F, 0.05236F, 0.226893F));
        head.addOrReplaceChild("starboard_hair", CubeListBuilder.create()
                .texOffs(210, 226).addBox(-1.1F, 0F, -1.25F, 3F, 6F, 3F)
                .texOffs(224, 226).addBox(-0.7F, 5.3F, -1.25F, 2F, 5F, 3F)
                .texOffs(236, 226).addBox(-0.55F, 9.8F, -1.5F, 2F, 3F, 2F),
                PartPose.offsetAndRotation(3.3F, -3.4F, -0.9F, 0.069813F, 0.139626F, -0.139626F));
        head.addOrReplaceChild("starboard_lock", CubeListBuilder.create()
                .texOffs(246, 226).addBox(-1.2F, 0F, -0.8F, 3F, 9F, 3F)
                .texOffs(260, 226).addBox(-0.7F, 8F, -0.8F, 2F, 5F, 2F),
                PartPose.offsetAndRotation(3.55F, -2.9F, 1.25F, 0.314159F, -0.05236F, -0.226893F));
        body.addOrReplaceChild("neck", CubeListBuilder.create()
                .texOffs(270, 226).addBox(-1.7F, -3.1F, -1.5F, 4F, 5F, 4F),
                PartPose.offsetAndRotation(0.5F, -7.9F, -32F, -0.087266F, 0F, -0.05236F));
        PartDefinition torso = body.addOrReplaceChild("torso", CubeListBuilder.create()
                .texOffs(288, 226).addBox(-4F, -5F, -2.6F, 8F, 7F, 6F)
                .texOffs(318, 226).addBox(-3F, 1.3F, -2.1F, 6F, 5F, 5F)
                .texOffs(342, 226).addBox(-3.6F, 4.8F, -2.6F, 8F, 4F, 6F)
                .texOffs(372, 226).addBox(-3.5F, 7.85F, -2.72F, 7F, 3F, 6F),
                PartPose.offsetAndRotation(0F, -2F, -32F, -0.139626F, -0.174533F, -0.139626F));
        torso.addOrReplaceChild("port_chest", CubeListBuilder.create()
                .texOffs(400, 226).addBox(-1.8F, -1.7F, -1.8F, 4F, 4F, 3F)
                .texOffs(416, 226).addBox(-1.6F, -1.95F, -1.55F, 3F, 1F, 3F),
                PartPose.offsetAndRotation(-2.05F, -3.1F, -2.25F, -0.20944F, -0.10472F, -0.122173F));
        PartDefinition portUpperArm = torso.addOrReplaceChild("port_upper_arm", CubeListBuilder.create()
                .texOffs(430, 226).addBox(-1.35F, -0.6F, -1.35F, 3F, 6F, 3F),
                PartPose.offsetAndRotation(-4.15F, -3.6F, 0.4F, -0.314159F, -0.174533F, 0.366519F));
        portUpperArm.addOrReplaceChild("port_elbow", CubeListBuilder.create()
                .texOffs(444, 226).addBox(-1.55F, -0.25F, -1.55F, 3F, 5F, 4F)
                .texOffs(460, 226).addBox(-1.05F, 4F, -1.1F, 2F, 2F, 3F),
                PartPose.offsetAndRotation(0F, 4.3F, 0F, -0.418879F, -0.174533F, 0.296706F));
        torso.addOrReplaceChild("port_thigh", CubeListBuilder.create()
                .texOffs(472, 226).addBox(-1.95F, 0F, -2F, 4F, 6F, 5F)
                .texOffs(492, 226).addBox(-2.05F, 4.2F, -2.1F, 4F, 3F, 5F),
                PartPose.offsetAndRotation(-2.3F, 9F, 0F, -0.383972F, -0.087266F, 0.226893F));
        torso.addOrReplaceChild("starboard_chest", CubeListBuilder.create()
                .texOffs(400, 226).addBox(-1.8F, -1.7F, -1.8F, 4F, 4F, 3F)
                .texOffs(416, 226).addBox(-1.6F, -1.95F, -1.55F, 3F, 1F, 3F),
                PartPose.offsetAndRotation(2.05F, -3.1F, -2.25F, -0.20944F, 0.10472F, 0.122173F));
        PartDefinition starboardUpperArm = torso.addOrReplaceChild("starboard_upper_arm", CubeListBuilder.create()
                .texOffs(430, 226).addBox(-1.35F, -0.6F, -1.35F, 3F, 6F, 3F),
                PartPose.offsetAndRotation(4.15F, -3.6F, 0.4F, -0.314159F, 0.174533F, -0.366519F));
        starboardUpperArm.addOrReplaceChild("starboard_elbow", CubeListBuilder.create()
                .texOffs(444, 226).addBox(-1.55F, -0.25F, -1.55F, 3F, 5F, 4F)
                .texOffs(460, 226).addBox(-1.05F, 4F, -1.1F, 2F, 2F, 3F),
                PartPose.offsetAndRotation(0F, 4.3F, 0F, -0.418879F, 0.174533F, -0.296706F));
        torso.addOrReplaceChild("starboard_thigh", CubeListBuilder.create()
                .texOffs(472, 226).addBox(-1.95F, 0F, -2F, 4F, 6F, 5F)
                .texOffs(492, 226).addBox(-2.05F, 4.2F, -2.1F, 4F, 3F, 5F),
                PartPose.offsetAndRotation(2.3F, 9F, 0F, -0.383972F, 0.087266F, -0.226893F));
    }

    private static void addEquipment(PartDefinition body) {
        body.addOrReplaceChild("port_cable0", CubeListBuilder.create()
                .texOffs(0, 242).addBox(-2F, -2F, -0.55F, 4F, 4F, 8F),
                PartPose.offsetAndRotation(-11F, -11F, -22F, -0.442911F, 2.819842F, 0F));
        body.addOrReplaceChild("port_cable1", CubeListBuilder.create()
                .texOffs(26, 242).addBox(-2F, -2F, -0.55F, 4F, 4F, 6F),
                PartPose.offsetAndRotation(-9F, -8F, -28F, -0.837215F, 2.55359F, 0F));
        body.addOrReplaceChild("port_cable2", CubeListBuilder.create()
                .texOffs(48, 242).addBox(-1.5F, -1.5F, -0.55F, 3F, 3F, 6F),
                PartPose.offsetAndRotation(-7F, -4F, -31F, -0.955317F, -0.785398F, 0F));
        body.addOrReplaceChild("port_cable3", CubeListBuilder.create()
                .texOffs(68, 242).addBox(-1.5F, -1.5F, -0.55F, 3F, 3F, 5F),
                PartPose.offsetAndRotation(-9F, 0F, -29F, -1.325818F, 1.570796F, 0F));
        body.addOrReplaceChild("port_cable4", CubeListBuilder.create()
                .texOffs(68, 242).addBox(-1.5F, -1.5F, -0.55F, 3F, 3F, 5F),
                PartPose.offsetAndRotation(-8F, 4F, -29F, -0.814827F, 2.356194F, 0F));
        body.addOrReplaceChild("port_cable5", CubeListBuilder.create()
                .texOffs(86, 242).addBox(-2F, -2F, -0.55F, 4F, 4F, 5F),
                PartPose.offsetAndRotation(-6F, 7F, -31F, -0.814827F, -2.356194F, 0F));
        body.addOrReplaceChild("port_cable6", CubeListBuilder.create()
                .texOffs(106, 242).addBox(-2F, -2F, -0.55F, 4F, 4F, 4F),
                PartPose.offsetAndRotation(-8F, 10F, -33F, -1.130286F, 2.356194F, 0F));
        body.addOrReplaceChild("port_cable7", CubeListBuilder.create()
                .texOffs(86, 242).addBox(-2F, -2F, -0.55F, 4F, 4F, 5F),
                PartPose.offsetAndRotation(-7F, 13F, -34F, -0.244979F, 1.570796F, 0F));
        body.addOrReplaceChild("port_cable8", CubeListBuilder.create()
                .texOffs(124, 242).addBox(-1.5F, -1.5F, -0.55F, 3F, 3F, 4F),
                PartPose.offsetAndRotation(-3F, 14F, -34F, 0.590873F, 1.107149F, 0F));
        PartDefinition portTurret = body.addOrReplaceChild("port_turret", CubeListBuilder.create()
                .texOffs(140, 242).addBox(-3F, -4F, -4.3F, 6F, 8F, 8F)
                .texOffs(170, 242).addBox(-3.4F, -3.1F, -4.6F, 7F, 6F, 9F)
                .texOffs(204, 242).addBox(-2.9F, -2.4F, -5.1F, 6F, 5F, 9F),
                PartPose.offsetAndRotation(-17F, 2F, -28F, 0F, 0F, 0.139626F));
        portTurret.addOrReplaceChild("port_barrel", CubeListBuilder.create()
                .texOffs(236, 242).addBox(-1.3F, -1.2F, -5F, 3F, 3F, 6F)
                .texOffs(256, 242).addBox(-0.8F, -0.8F, -12F, 2F, 2F, 8F)
                .texOffs(278, 242).addBox(-0.78F, -0.78F, -13F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-1.6F, -0.4F, -3.2F, -0.226893F, 0.750492F, 0F));
        body.addOrReplaceChild("port_wing", CubeListBuilder.create()
                .texOffs(288, 242).addBox(-5F, -1.4F, -3F, 5F, 2F, 10F)
                .texOffs(320, 242).addBox(-9.25F, -1.3F, -2.3F, 5F, 2F, 8F)
                .texOffs(348, 242).addBox(-13.5F, -1.2F, -1.6F, 5F, 2F, 6F),
                PartPose.offsetAndRotation(-16F, 5F, -22F, 0.10472F, -0.20944F, 0.20944F));
        body.addOrReplaceChild("starboard_cable0", CubeListBuilder.create()
                .texOffs(0, 242).addBox(-2F, -2F, -0.55F, 4F, 4F, 8F),
                PartPose.offsetAndRotation(11F, -11F, -22F, -0.442911F, -2.819842F, 0F));
        body.addOrReplaceChild("starboard_cable1", CubeListBuilder.create()
                .texOffs(26, 242).addBox(-2F, -2F, -0.55F, 4F, 4F, 6F),
                PartPose.offsetAndRotation(9F, -8F, -28F, -0.837215F, -2.55359F, 0F));
        body.addOrReplaceChild("starboard_cable2", CubeListBuilder.create()
                .texOffs(48, 242).addBox(-1.5F, -1.5F, -0.55F, 3F, 3F, 6F),
                PartPose.offsetAndRotation(7F, -4F, -31F, -0.955317F, 0.785398F, 0F));
        body.addOrReplaceChild("starboard_cable3", CubeListBuilder.create()
                .texOffs(68, 242).addBox(-1.5F, -1.5F, -0.55F, 3F, 3F, 5F),
                PartPose.offsetAndRotation(9F, 0F, -29F, -1.325818F, -1.570796F, 0F));
        body.addOrReplaceChild("starboard_cable4", CubeListBuilder.create()
                .texOffs(68, 242).addBox(-1.5F, -1.5F, -0.55F, 3F, 3F, 5F),
                PartPose.offsetAndRotation(8F, 4F, -29F, -0.814827F, -2.356194F, 0F));
        body.addOrReplaceChild("starboard_cable5", CubeListBuilder.create()
                .texOffs(86, 242).addBox(-2F, -2F, -0.55F, 4F, 4F, 5F),
                PartPose.offsetAndRotation(6F, 7F, -31F, -0.814827F, 2.356194F, 0F));
        body.addOrReplaceChild("starboard_cable6", CubeListBuilder.create()
                .texOffs(106, 242).addBox(-2F, -2F, -0.55F, 4F, 4F, 4F),
                PartPose.offsetAndRotation(8F, 10F, -33F, -1.130286F, -2.356194F, 0F));
        body.addOrReplaceChild("starboard_cable7", CubeListBuilder.create()
                .texOffs(86, 242).addBox(-2F, -2F, -0.55F, 4F, 4F, 5F),
                PartPose.offsetAndRotation(7F, 13F, -34F, -0.244979F, -1.570796F, 0F));
        body.addOrReplaceChild("starboard_cable8", CubeListBuilder.create()
                .texOffs(124, 242).addBox(-1.5F, -1.5F, -0.55F, 3F, 3F, 4F),
                PartPose.offsetAndRotation(3F, 14F, -34F, 0.590873F, -1.107149F, 0F));
        PartDefinition starboardTurret = body.addOrReplaceChild("starboard_turret", CubeListBuilder.create()
                .texOffs(140, 242).addBox(-3F, -4F, -4.3F, 6F, 8F, 8F)
                .texOffs(170, 242).addBox(-3.4F, -3.1F, -4.6F, 7F, 6F, 9F)
                .texOffs(204, 242).addBox(-2.9F, -2.4F, -5.1F, 6F, 5F, 9F),
                PartPose.offsetAndRotation(17F, 2F, -28F, 0F, 0F, -0.139626F));
        starboardTurret.addOrReplaceChild("starboard_barrel", CubeListBuilder.create()
                .texOffs(236, 242).addBox(-1.3F, -1.2F, -5F, 3F, 3F, 6F)
                .texOffs(256, 242).addBox(-0.8F, -0.8F, -12F, 2F, 2F, 8F)
                .texOffs(278, 242).addBox(-0.78F, -0.78F, -13F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(1.6F, -0.4F, -3.2F, -0.226893F, -0.750492F, 0F));
        body.addOrReplaceChild("starboard_wing", CubeListBuilder.create()
                .texOffs(288, 242).addBox(0F, -1.4F, -3F, 5F, 2F, 10F)
                .texOffs(320, 242).addBox(4.25F, -1.3F, -2.3F, 5F, 2F, 8F)
                .texOffs(348, 242).addBox(8.5F, -1.2F, -1.6F, 5F, 2F, 6F),
                PartPose.offsetAndRotation(16F, 5F, -22F, 0.10472F, 0.20944F, -0.20944F));
    }
}
