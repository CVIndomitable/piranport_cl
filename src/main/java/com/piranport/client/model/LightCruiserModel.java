package com.piranport.client.model;

import com.piranport.PiranPort;
import com.piranport.npc.deepocean.DeepOceanLightCruiserEntity;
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

public final class LightCruiserModel extends HierarchicalModel<DeepOceanLightCruiserEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(PiranPort.modId("light_cruiser"), "main");
    public static final ResourceLocation TEXTURE = PiranPort.modId("textures/entity/deep_ocean/light_cruiser.png");

    private final ModelPart root;
    private final ModelPart tail;
    private final ModelPart middle;
    private final ModelPart outer;
    private final ModelPart fluke;

    public LightCruiserModel(ModelPart root) {
        this.root = root;
        tail = root.getChild("body").getChild("tail");
        middle = tail.getChild("middle");
        outer = middle.getChild("outer");
        fluke = outer.getChild("fluke");
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(DeepOceanLightCruiserEntity entity, float walk, float speed, float age, float yaw, float pitch) {
        float phase = age * Mth.TWO_PI / 92F;
        tail.yRot = .025F * Mth.sin(phase);
        middle.yRot = .045F * Mth.sin(phase - .45F);
        outer.yRot = .065F * Mth.sin(phase - .9F);
        fluke.yRot = .075F * Mth.sin(phase - 1.35F);
    }

    private static PartPose pose(float x, float y, float z, float pitch, float yaw, float roll) {
        return PartPose.offsetAndRotation(x, y, z, pitch * Mth.DEG_TO_RAD, yaw * Mth.DEG_TO_RAD, roll * Mth.DEG_TO_RAD);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition body = mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create(), PartPose.offset(0, 7, 0));
        body.addOrReplaceChild("collar", CubeListBuilder.create().texOffs(55, 15)
                        .addBox(-1.5F, -1, -1.5F, 3, 2, 3), PartPose.offset(0, -10.45F, 0));
        body.addOrReplaceChild("jacket", CubeListBuilder.create().texOffs(69, 15)
                        .addBox(-3.5F, -2, -2, 7, 4, 4), pose(0, -7.8F, 0, -4, 0, 0));
        body.addOrReplaceChild("waist", CubeListBuilder.create().texOffs(107, 15)
                        .addBox(-2.5F, -2.5F, -1.5F, 5, 5, 3), pose(0, -3.95F, -0.2F, 4, 0, 0));
        body.addOrReplaceChild("hips", CubeListBuilder.create().texOffs(1, 25)
                        .addBox(-3.5F, -1.5F, -2, 7, 3, 4), pose(0, -0.35F, 0.25F, 0, 0, 4));
        addHead(body);
        for (int side : new int[]{-1, 1}) {
            String name = side < 0 ? "left" : "right";
            addLimbs(body, name, side);
        }
        addArmShields(body);
        addTail(body);
        return LayerDefinition.create(mesh, 128, 64);
    }

    private static void addHead(PartDefinition body) {
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create(), pose(0, -13.8F, -0.3F, -2, -6, -5));
        head.addOrReplaceChild("face", CubeListBuilder.create().texOffs(1, 1)
                        .addBox(-3.5F, -3, -3, 7, 6, 6), PartPose.offset(0, 0, 0));
        head.addOrReplaceChild("crown", CubeListBuilder.create().texOffs(29, 1)
                        .addBox(-4, -1.5F, -3.5F, 8, 3, 7), pose(0, -2.45F, 0.2F, 0, 0, -3));
        head.addOrReplaceChild("back", CubeListBuilder.create().texOffs(61, 1)
                        .addBox(-3.5F, -2.5F, -2, 7, 5, 4), PartPose.offset(0, -0.3F, 2.05F));
        head.addOrReplaceChild("fringe", CubeListBuilder.create().texOffs(95, 1)
                        .addBox(-1, -1.5F, -1, 2, 3, 2), pose(-1.3F, -2.4F, -2.75F, 0, 0, 22));
        head.addOrReplaceChild("forelock", CubeListBuilder.create().texOffs(95, 1)
                        .addBox(-1, -1.5F, -1, 2, 3, 2), pose(0.5F, -2.9F, -2.72F, 0, 0, -33));
        head.addOrReplaceChild("mask", CubeListBuilder.create().texOffs(17, 15)
                        .addBox(-3.5F, -1, -1, 7, 2, 2), PartPose.offset(0, -0.5F, -2.47F));
        head.addOrReplaceChild("socket", CubeListBuilder.create().texOffs(37, 15)
                        .addBox(-1.5F, -1.5F, -0.5F, 3, 3, 1), PartPose.offset(-0.75F, -0.65F, -3.65F));
        head.addOrReplaceChild("optic", CubeListBuilder.create().texOffs(47, 15)
                        .addBox(-1, -1, -0.5F, 2, 2, 1), PartPose.offset(-0.75F, -0.65F, -4.2F));
        for (int side : new int[]{-1, 1}) {
            String name = side < 0 ? "left" : "right";
            head.addOrReplaceChild(name + "_temple", CubeListBuilder.create().texOffs(85, 1)
                            .addBox(-1, -3, -1, 2, 6, 2), pose(side * 3.25F, 0.25F, -0.7F, -11, 0, side * -11));
            head.addOrReplaceChild(name + "_swept", CubeListBuilder.create().texOffs(105, 1)
                            .addBox(-1.5F, -1, -2.5F, 3, 2, 5), pose(side * 2.8F, 0.2F, 1.8F, -15, side * 22, side * -12));
            head.addOrReplaceChild(name + "_aerial", CubeListBuilder.create().texOffs(1, 15)
                            .addBox(-0.5F, -0.5F, -3, 1, 1, 6), pose(side * 3.4F, -3.9F, 1.6F, 14, side * 30, 0));
        }
    }

    private static void addLimbs(PartDefinition body, String name, int side) {
        body.addOrReplaceChild(name + "_front_panel", CubeListBuilder.create().texOffs(93, 15)
                        .addBox(-1.5F, -1.5F, -1.5F, 3, 3, 3), pose(side * 1.55F, -7.4F, -1.4F, -10, side * -8, side * 10));
        body.addOrReplaceChild(name + "_coat_tail", CubeListBuilder.create().texOffs(9, 51)
                        .addBox(-1, -2.5F, -1, 2, 5, 2), pose(side * 2.7F, -5.85F, 1.6F, 18, 0, side * -12));
        body.addOrReplaceChild(name + "_sleeve", CubeListBuilder.create().texOffs(25, 25)
                        .addBox(-1.5F, -2.5F, -1.5F, 3, 5, 3), pose(side * 4.25F, -6.95F, 0, 0, 0, side * -27));
        body.addOrReplaceChild(name + "_forearm", CubeListBuilder.create().texOffs(39, 25)
                        .addBox(-1.5F, -1.5F, -1.5F, 3, 3, 3), pose(side * 5.8F, -4.2F, -0.25F, -15, 0, side * -22));
        PartDefinition turret = body.addOrReplaceChild(name + "_turret", CubeListBuilder.create(), pose(side * 5.2F, -8.65F, 1, 0, side * -57, side * 10));
        turret.addOrReplaceChild("housing", CubeListBuilder.create().texOffs(53, 25)
                        .addBox(-2.5F, -2, -2.5F, 5, 4, 5), pose(0, 0, 0, -14, 0, 0));
        turret.addOrReplaceChild("upper_rail", CubeListBuilder.create().texOffs(75, 25)
                        .addBox(-0.5F, -0.5F, -3.5F, 1, 1, 7), pose(-1, -1.6F, -3.6F, -14, 0, 0));
        turret.addOrReplaceChild("lower_rail", CubeListBuilder.create().texOffs(75, 25)
                        .addBox(-0.5F, -0.5F, -3.5F, 1, 1, 7), pose(1, -1.6F, -3.6F, -14, 0, 0));
        PartDefinition hip = body.addOrReplaceChild(name + "_hip", CubeListBuilder.create(), pose(side * 1.7F, 0.35F, side * -.62F, side * -7, 0, side * 14));
        hip.addOrReplaceChild("thigh", CubeListBuilder.create().texOffs(77, 36)
                        .addBox(-1.5F, -3.5F, -2, 3, 7, 4), PartPose.offset(0, 3.45F, 0));
        PartDefinition knee = hip.addOrReplaceChild("knee", CubeListBuilder.create(), pose(0, 6.8F, 0, side < 0 ? 6 : 17, 0, side < 0 ? 29 : -43));
        knee.addOrReplaceChild("calf", CubeListBuilder.create().texOffs(93, 36)
                        .addBox(-1.5F, -4, -1.5F, 3, 8, 3), PartPose.offset(0, 3.8F, 0.25F));
        knee.addOrReplaceChild("ankle", CubeListBuilder.create().texOffs(107, 36)
                        .addBox(-1.5F, -1.5F, -2.5F, 3, 3, 5), pose(0, 8.4F, -0.32F, -6, 0, 0));
        knee.addOrReplaceChild("knee_light", CubeListBuilder.create().texOffs(1, 51)
                        .addBox(-1, -1, -0.5F, 2, 2, 1), PartPose.offset(0, 0.35F, -1.6F));
    }

    private static void addArmShields(PartDefinition body) {
        PartDefinition port = body.addOrReplaceChild("port", CubeListBuilder.create(), pose(-6.4F, -3.5F, -0.2F, -9, -21, 14));
        port.addOrReplaceChild("bracer", CubeListBuilder.create().texOffs(107, 25)
                        .addBox(-2, -1.5F, -2, 4, 3, 4), PartPose.offset(0, 0, 0));
        port.addOrReplaceChild("upper_blade", CubeListBuilder.create().texOffs(1, 36)
                        .addBox(-1.5F, -3.5F, -3, 3, 7, 6), pose(-1.8F, 1, 0, 0, 0, 58));
        port.addOrReplaceChild("lower_blade", CubeListBuilder.create().texOffs(21, 36)
                        .addBox(-1.5F, -2.5F, -2, 3, 5, 4), pose(-2.1F, 5.2F, 0.3F, -10, 0, -36));
        port.addOrReplaceChild("hub", CubeListBuilder.create().texOffs(37, 36)
                        .addBox(-1.5F, -1.5F, -1, 3, 3, 2), PartPose.offset(-1.25F, 3, -2.25F));
        port.addOrReplaceChild("jaw", CubeListBuilder.create().texOffs(49, 36)
                        .addBox(-1, -1, -2.5F, 2, 2, 5), pose(-2, 3, -3.2F, 0, 23, 12));
        port.addOrReplaceChild("jaw_light", CubeListBuilder.create().texOffs(65, 36)
                        .addBox(-1, -0.5F, -1.5F, 2, 1, 3), pose(-2.85F, 3, -5.2F, 0, 23, 12));
        PartDefinition starboard = body.addOrReplaceChild("starboard", CubeListBuilder.create(), pose(6.45F, -3.55F, 0.25F, 4, 12, -12));
        starboard.addOrReplaceChild("bracer", CubeListBuilder.create().texOffs(107, 25)
                        .addBox(-2, -1.5F, -2, 4, 3, 4), PartPose.offset(0, 0, 0));
        starboard.addOrReplaceChild("outer_shell", CubeListBuilder.create().texOffs(1, 36)
                        .addBox(-1.5F, -3.5F, -3, 3, 7, 6), pose(1.4F, 2.1F, 0.2F, -8, -17, -9));
        starboard.addOrReplaceChild("front_shell", CubeListBuilder.create().texOffs(21, 36)
                        .addBox(-1.5F, -2.5F, -2, 3, 5, 4), pose(0, 2.9F, -1.3F, -10, 25, 4));
        starboard.addOrReplaceChild("point", CubeListBuilder.create().texOffs(21, 36)
                        .addBox(-1.5F, -2.5F, -2, 3, 5, 4), pose(1, 5.5F, 1, 18, 18, -9));
    }

    private static void addTail(PartDefinition body) {
        PartDefinition tail = body.addOrReplaceChild("tail", CubeListBuilder.create(), PartPose.offset(8.45F, 1.1F, 2.75F));
        tail.addOrReplaceChild("sleeve", CubeListBuilder.create().texOffs(19, 51)
                        .addBox(-2, -2, -2.5F, 4, 4, 5), pose(0, 0.15F, 1.7F, 0, 0, 20));
        PartDefinition middle = tail.addOrReplaceChild("middle", CubeListBuilder.create(), PartPose.offset(0, 0.25F, 3.7F));
        middle.addOrReplaceChild("scales", CubeListBuilder.create().texOffs(39, 51)
                        .addBox(-1.5F, -1.5F, -3, 3, 3, 6), pose(0, 0.32F, 2.55F, -5, 0, -20));
        PartDefinition outer = middle.addOrReplaceChild("outer", CubeListBuilder.create(), PartPose.offset(0, 0.52F, 5.35F));
        outer.addOrReplaceChild("scales", CubeListBuilder.create().texOffs(59, 51)
                        .addBox(-1, -1, -3, 2, 2, 6), pose(0, 0.1F, 2.6F, 0, 0, 26));
        PartDefinition fluke = outer.addOrReplaceChild("fluke", CubeListBuilder.create(), PartPose.offset(0, 0.15F, 5.4F));
        fluke.addOrReplaceChild("left_edge", CubeListBuilder.create().texOffs(77, 51)
                        .addBox(-1, -0.5F, -2.5F, 2, 1, 5), pose(-1.15F, 0, 1.8F, 0, -23, -10));
        fluke.addOrReplaceChild("right_edge", CubeListBuilder.create().texOffs(77, 51)
                        .addBox(-1, -0.5F, -2.5F, 2, 1, 5), pose(1.15F, 0, 1.8F, 0, 23, 10));
        fluke.addOrReplaceChild("left_tip", CubeListBuilder.create().texOffs(93, 51)
                        .addBox(-1, -0.5F, -1.5F, 2, 1, 3), pose(-1.28F, 0, 4.6F, 0, 31, -8));
        fluke.addOrReplaceChild("right_tip", CubeListBuilder.create().texOffs(93, 51)
                        .addBox(-1, -0.5F, -1.5F, 2, 1, 3), pose(1.28F, 0, 4.6F, 0, -31, 8));
        fluke.addOrReplaceChild("keel", CubeListBuilder.create().texOffs(93, 51)
                        .addBox(-1, -0.5F, -1.5F, 2, 1, 3), PartPose.offset(0, 0, 5.9F));
    }
}
