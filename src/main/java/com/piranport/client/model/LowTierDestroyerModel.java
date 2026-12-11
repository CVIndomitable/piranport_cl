package com.piranport.client.model;

import com.piranport.PiranPort;
import com.piranport.entity.LowTierDestroyerEntity;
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

public final class LowTierDestroyerModel extends HierarchicalModel<LowTierDestroyerEntity> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "low_tier_destroyer"), "main");
    private final ModelPart root;
    private final ModelPart tail;
    private final ModelPart peduncle;
    private final ModelPart fork;
    private final ModelPart leftFin;
    private final ModelPart rightFin;

    public LowTierDestroyerModel(ModelPart baked) {
        ModelPart body = baked.getChild("body");
        ModelPart carapace = new ModelPart(List.of(new LowTierDestroyerJaw()), Map.of());
        root = new ModelPart(List.of(), Map.of("body", body, "carapace", carapace));
        root.y = 24F;
        root.xScale = 0.481226F;
        root.yScale = 0.5F;
        root.zScale = 0.49375F;
        tail = body.getChild("tail");
        peduncle = tail.getChild("peduncle");
        fork = peduncle.getChild("tail_fin");
        leftFin = body.getChild("left_fin");
        rightFin = body.getChild("right_fin");
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(LowTierDestroyerEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        float phase = ageInTicks * Mth.TWO_PI / 64F;
        float amplitude = 1F + 0.5F * Mth.clamp(limbSwingAmount, 0F, 1F);
        tail.yRot = 0.055F * amplitude * Mth.sin(phase);
        peduncle.yRot = 0.085F * amplitude * Mth.sin(phase - 0.45F);
        fork.yRot = 0.13F * amplitude * Mth.sin(phase - 0.95F);
        float flutter = 0.04F * Mth.sin(phase + 0.3F);
        leftFin.zRot = leftFin.getInitialPose().zRot + flutter;
        rightFin.zRot = rightFin.getInitialPose().zRot - flutter;
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition body = mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO);
        addThroat(body);
        addSpine(body);
        addFins(body);
        addFigure(body);
        return LayerDefinition.create(mesh, 512, 512);
    }

    private static void addThroat(PartDefinition body) {
        body.addOrReplaceChild("throat", CubeListBuilder.create()
                .texOffs(329, 235).addBox(-1.75F, -54F, -13.3F, 2F, 4F, 12F)
                .texOffs(304, 124).addBox(-3.25F, -54F, -17.4F, 2F, 4F, 14F)
                .texOffs(358, 235).addBox(-0.25F, -54F, -13.3F, 2F, 4F, 12F)
                .texOffs(337, 124).addBox(1.25F, -54F, -17.4F, 2F, 4F, 14F)
                .texOffs(387, 235).addBox(-4F, -50F, -13.38F, 4F, 4F, 12F)
                .texOffs(370, 124).addBox(-8F, -50F, -17.48F, 4F, 4F, 14F)
                .texOffs(420, 235).addBox(0F, -50F, -13.38F, 4F, 4F, 12F)
                .texOffs(407, 124).addBox(4F, -50F, -17.48F, 4F, 4F, 14F)
                .texOffs(453, 235).addBox(-5.75F, -46F, -13.46F, 6F, 4F, 12F)
                .texOffs(444, 124).addBox(-11.25F, -46F, -17.56F, 6F, 4F, 14F)
                .texOffs(0, 252).addBox(-0.25F, -46F, -13.46F, 6F, 4F, 12F)
                .texOffs(0, 143).addBox(5.25F, -46F, -17.56F, 6F, 4F, 14F)
                .texOffs(37, 252).addBox(-6.25F, -42F, -13.54F, 6F, 4F, 12F)
                .texOffs(41, 143).addBox(-12.75F, -42F, -17.64F, 6F, 4F, 14F)
                .texOffs(74, 252).addBox(0.25F, -42F, -13.54F, 6F, 4F, 12F)
                .texOffs(82, 143).addBox(6.75F, -42F, -17.64F, 6F, 4F, 14F)
                .texOffs(111, 252).addBox(-7.75F, -38F, -13.62F, 8F, 4F, 12F)
                .texOffs(123, 143).addBox(-15.25F, -38F, -17.72F, 8F, 4F, 14F)
                .texOffs(152, 252).addBox(-0.25F, -38F, -13.62F, 8F, 4F, 12F)
                .texOffs(168, 143).addBox(7.25F, -38F, -17.72F, 8F, 4F, 14F)
                .texOffs(193, 252).addBox(-8F, -34F, -13.7F, 8F, 4F, 12F)
                .texOffs(213, 143).addBox(-16F, -34F, -17.8F, 8F, 4F, 14F)
                .texOffs(234, 252).addBox(0F, -34F, -13.7F, 8F, 4F, 12F)
                .texOffs(258, 143).addBox(8F, -34F, -17.8F, 8F, 4F, 14F)
                .texOffs(275, 252).addBox(-8.25F, -30F, -13.78F, 8F, 4F, 12F)
                .texOffs(303, 143).addBox(-16.75F, -30F, -17.88F, 8F, 4F, 14F)
                .texOffs(316, 252).addBox(0.25F, -30F, -13.78F, 8F, 4F, 12F)
                .texOffs(348, 143).addBox(8.75F, -30F, -17.88F, 8F, 4F, 14F)
                .texOffs(357, 252).addBox(-8.25F, -26F, -13.86F, 8F, 4F, 12F)
                .texOffs(393, 143).addBox(-16.75F, -26F, -17.96F, 8F, 4F, 14F)
                .texOffs(398, 252).addBox(0.25F, -26F, -13.86F, 8F, 4F, 12F)
                .texOffs(438, 143).addBox(8.75F, -26F, -17.96F, 8F, 4F, 14F)
                .texOffs(439, 252).addBox(-8F, -22F, -13.94F, 8F, 4F, 12F)
                .texOffs(0, 162).addBox(-16F, -22F, -18.04F, 8F, 4F, 14F)
                .texOffs(0, 269).addBox(0F, -22F, -13.94F, 8F, 4F, 12F)
                .texOffs(45, 162).addBox(8F, -22F, -18.04F, 8F, 4F, 14F)
                .texOffs(41, 269).addBox(-7F, -18F, -14.02F, 7F, 4F, 12F)
                .texOffs(90, 162).addBox(-14F, -18F, -18.12F, 7F, 4F, 14F)
                .texOffs(80, 269).addBox(0F, -18F, -14.02F, 7F, 4F, 12F)
                .texOffs(133, 162).addBox(7F, -18F, -18.12F, 7F, 4F, 14F)
                .texOffs(119, 269).addBox(-5.75F, -14F, -14.1F, 6F, 4F, 12F)
                .texOffs(176, 162).addBox(-11.25F, -14F, -18.2F, 6F, 4F, 14F)
                .texOffs(156, 269).addBox(-0.25F, -14F, -14.1F, 6F, 4F, 12F)
                .texOffs(217, 162).addBox(5.25F, -14F, -18.2F, 6F, 4F, 14F)
                .texOffs(193, 269).addBox(-3F, -10F, -14.18F, 3F, 4F, 12F)
                .texOffs(258, 162).addBox(-6F, -10F, -18.28F, 3F, 4F, 14F)
                .texOffs(224, 269).addBox(0F, -10F, -14.18F, 3F, 4F, 12F)
                .texOffs(293, 162).addBox(3F, -10F, -18.28F, 3F, 4F, 14F),
                PartPose.ZERO);
    }

    private static void addSpine(PartDefinition body) {
        PartDefinition gills = body.addOrReplaceChild("gills", CubeListBuilder.create(), PartPose.offset(0F, -32F, -10F));
        gills.addOrReplaceChild("gills_shell", CubeListBuilder.create()
                .texOffs(372, 0).addBox(-17F, -9.5F, -4.42F, 34F, 19F, 26F)
                .texOffs(87, 0).addBox(-14.5F, -14F, -3.92F, 29F, 28F, 25F)
                .texOffs(0, 0).addBox(-9.5F, -17F, -3.42F, 19F, 34F, 24F),
                PartPose.offsetAndRotation(0F, 0F, 0F, -0.069813F, 0F, 0F));
        PartDefinition flank = body.addOrReplaceChild("flank", CubeListBuilder.create(), PartPose.offset(0.4F, -33.4F, 4F));
        flank.addOrReplaceChild("flank_shell", CubeListBuilder.create()
                .texOffs(0, 59).addBox(-15F, -7.5F, -4.2F, 30F, 15F, 24F)
                .texOffs(275, 0).addBox(-12.5F, -11.5F, -3.7F, 25F, 23F, 23F)
                .texOffs(196, 0).addBox(-8.5F, -14F, -3.2F, 17F, 28F, 22F),
                PartPose.offsetAndRotation(0F, 0F, 0F, -0.191986F, 0.139626F, 0F));
        PartDefinition tail = body.addOrReplaceChild("tail", CubeListBuilder.create(), PartPose.offset(2F, -30.8F, 18F));
        tail.addOrReplaceChild("tail_shell", CubeListBuilder.create()
                .texOffs(249, 59).addBox(-10.5F, -5F, -3.87F, 21F, 10F, 21F)
                .texOffs(172, 59).addBox(-9F, -7.5F, -3.37F, 18F, 15F, 20F)
                .texOffs(109, 59).addBox(-6F, -9.5F, -2.87F, 12F, 19F, 19F),
                PartPose.offsetAndRotation(0F, 0F, 0F, -0.034907F, 0.087266F, 0F));
        PartDefinition peduncle = tail.addOrReplaceChild("peduncle", CubeListBuilder.create(), PartPose.offset(1F, 0.4F, 12F));
        peduncle.addOrReplaceChild("peduncle_shell", CubeListBuilder.create()
                .texOffs(434, 59).addBox(-6.5F, -3.5F, -3.43F, 13F, 7F, 17F)
                .texOffs(379, 59).addBox(-5.5F, -5F, -2.93F, 11F, 10F, 16F)
                .texOffs(334, 59).addBox(-3.5F, -6F, -2.43F, 7F, 12F, 15F),
                PartPose.offsetAndRotation(0F, 0F, 0F, -0.034907F, 0.034907F, 0F));
        PartDefinition tailFin = peduncle.addOrReplaceChild("tail_fin", CubeListBuilder.create(), PartPose.offset(0.35F, 0.3F, 9F));
        tailFin.addOrReplaceChild("tail_fin_shell", CubeListBuilder.create()
                .texOffs(255, 269).addBox(-3F, -2F, -2.88F, 6F, 4F, 12F)
                .texOffs(410, 199).addBox(-2.5F, -3F, -2.38F, 5F, 6F, 11F)
                .texOffs(443, 199).addBox(-1.5F, -3.5F, -1.88F, 3F, 7F, 10F),
                PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 0.034907F, 0F));
        tailFin.addOrReplaceChild("fork_upper", CubeListBuilder.create()
                .texOffs(0, 99).addBox(-1.5F, -3F, -0.5F, 3F, 6F, 18F),
                PartPose.offsetAndRotation(0.2F, 0F, 3.8F, 0.800496F, 0.085994F, 0F));
        tailFin.addOrReplaceChild("fork_lower", CubeListBuilder.create()
                .texOffs(43, 99).addBox(-1.5F, -2.5F, -0.5F, 3F, 5F, 15F),
                PartPose.offsetAndRotation(0.2F, 0F, 3.8F, -0.512533F, 0.080471F, 0F));
    }

    private static void addFins(PartDefinition body) {
        PartDefinition rightMount = body.addOrReplaceChild("right_mount", CubeListBuilder.create()
                .texOffs(328, 162).addBox(-3F, -4.5F, -4.5F, 6F, 9F, 9F)
                .texOffs(292, 269).addBox(-4.1F, -4F, -4F, 2F, 8F, 8F)
                .texOffs(447, 302).addBox(-5.3F, -3.5F, -3.5F, 2F, 7F, 7F)
                .texOffs(123, 346).addBox(-3.7F, 3.5F, -1.3F, 5F, 5F, 5F)
                .texOffs(144, 346).addBox(-2.6F, 7.1F, -1.3F, 4F, 5F, 5F),
                PartPose.offset(-19F, -30F, -13F));
        rightMount.addOrReplaceChild("right_spike", CubeListBuilder.create()
                .texOffs(470, 199).addBox(-1F, -1F, -0.5F, 2F, 2F, 15F),
                PartPose.offsetAndRotation(-3.8F, -1.2F, -1.6F, 0.393698F, -2.498092F, 0F));
        body.addOrReplaceChild("right_fin", CubeListBuilder.create()
                .texOffs(163, 346).addBox(-11.3F, -1F, -1.4F, 12F, 2F, 8F)
                .texOffs(149, 358).addBox(-12.3F, -1F, 1.3F, 4F, 1F, 5F),
                PartPose.offsetAndRotation(-19.6F, -25.4F, -5F, 0F, -0.366519F, -0.20944F));
        PartDefinition leftMount = body.addOrReplaceChild("left_mount", CubeListBuilder.create()
                .texOffs(359, 162).addBox(-3F, -4.5F, -4.5F, 6F, 9F, 9F)
                .texOffs(313, 269).addBox(2.1F, -4F, -4F, 2F, 8F, 8F)
                .texOffs(466, 302).addBox(3.3F, -3.5F, -3.5F, 2F, 7F, 7F)
                .texOffs(204, 346).addBox(-1.3F, 3.5F, -1.3F, 5F, 5F, 5F)
                .texOffs(225, 346).addBox(-1.4F, 7.1F, -1.3F, 4F, 5F, 5F),
                PartPose.offset(19F, -30F, -13F));
        leftMount.addOrReplaceChild("left_spike", CubeListBuilder.create()
                .texOffs(0, 217).addBox(-1F, -1F, -0.5F, 2F, 2F, 15F),
                PartPose.offsetAndRotation(3.8F, -1.2F, -1.6F, 0.393698F, 2.498092F, 0F));
        body.addOrReplaceChild("left_fin", CubeListBuilder.create()
                .texOffs(244, 346).addBox(-0.7F, -1F, -1.4F, 12F, 2F, 8F)
                .texOffs(168, 358).addBox(8.3F, -1F, 1.3F, 4F, 1F, 5F),
                PartPose.offsetAndRotation(19.6F, -25.4F, -5F, 0F, 0.366519F, 0.20944F));
    }

    private static void addFigure(PartDefinition body) {
        body.addOrReplaceChild("torso", CubeListBuilder.create()
                .texOffs(334, 269).addBox(-5.5F, -9.9F, -3.5F, 11F, 9F, 7F)
                .texOffs(285, 346).addBox(-4.6F, -1.8F, -2.64F, 9F, 4F, 6F)
                .texOffs(0, 333).addBox(-3.26F, 0.7F, -2.6F, 7F, 6F, 6F)
                .texOffs(258, 333).addBox(-3.5F, 5.4F, -2.94F, 9F, 4F, 7F)
                .texOffs(316, 346).addBox(-4.1F, 8.2F, -2.6F, 10F, 3F, 7F)
                .texOffs(0, 358).addBox(-5.1F, -8.7F, -4.56F, 5F, 5F, 4F)
                .texOffs(187, 358).addBox(-4.5F, -5.2F, -4.04F, 4F, 2F, 3F)
                .texOffs(291, 333).addBox(-5.7F, 8.7F, -2F, 5F, 5F, 6F)
                .texOffs(19, 358).addBox(0.1F, -8.7F, -4.56F, 5F, 5F, 4F)
                .texOffs(202, 358).addBox(0.5F, -5.2F, -4.04F, 4F, 2F, 3F)
                .texOffs(314, 333).addBox(2.3F, 8.7F, -2F, 5F, 5F, 6F)
                .texOffs(65, 358).addBox(2.8F, -3F, -2.9F, 3F, 4F, 4F),
                PartPose.offsetAndRotation(-0.3F, -26F, -20F, 0.05236F, -0.087266F, -0.15708F));
        body.addOrReplaceChild("neck", CubeListBuilder.create()
                .texOffs(80, 358).addBox(-2F, -2F, -2F, 4F, 4F, 4F),
                PartPose.offsetAndRotation(-0.1F, -37.6F, -21.4F, -0.10472F, 0F, -0.10472F));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 302).addBox(-4F, -4.1F, -3.5F, 8F, 8F, 7F)
                .texOffs(38, 358).addBox(-3.5F, 1.4F, -3.56F, 7F, 3F, 6F)
                .texOffs(217, 358).addBox(-2F, 3.9F, -2.8F, 4F, 1F, 4F)
                .texOffs(337, 333).addBox(-4.5F, -5.6F, -3.44F, 9F, 3F, 8F)
                .texOffs(351, 346).addBox(-4.5F, -4.1F, 1.9F, 9F, 7F, 3F)
                .texOffs(289, 358).addBox(-4F, -2.3F, -4.38F, 8F, 3F, 1F)
                .texOffs(234, 358).addBox(-1.44F, -2.7F, -5.26F, 4F, 4F, 1F)
                .texOffs(308, 358).addBox(-0.94F, -2.2F, -6.06F, 3F, 3F, 1F)
                .texOffs(317, 358).addBox(-0.5F, 0.82F, -4.28F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.3F, -44.6F, -22.5F, 0F, -0.087266F, -0.122173F));
        head.addOrReplaceChild("left_lock", CubeListBuilder.create()
                .texOffs(485, 302).addBox(-1F, -0.9F, -2.5F, 2F, 9F, 5F)
                .texOffs(97, 358).addBox(-0.5F, 7.1F, -2.3F, 2F, 5F, 3F)
                .texOffs(245, 358).addBox(-0.2F, 11.4F, -2.4F, 1F, 3F, 2F),
                PartPose.offsetAndRotation(4.1F, -1.9F, 0.5F, 0.15708F, 0.069813F, -0.174533F));
        head.addOrReplaceChild("right_lock", CubeListBuilder.create()
                .texOffs(0, 318).addBox(-1F, -0.9F, -2.5F, 2F, 9F, 5F)
                .texOffs(108, 358).addBox(-1.5F, 7.1F, -2.3F, 2F, 5F, 3F)
                .texOffs(252, 358).addBox(-0.8F, 11.4F, -2.4F, 1F, 3F, 2F),
                PartPose.offsetAndRotation(-4.1F, -1.9F, 0.5F, 0.15708F, -0.069813F, 0.087266F));
        head.addOrReplaceChild("fringe", CubeListBuilder.create()
                .texOffs(259, 358).addBox(-3.5F, -1.4F, -1F, 7F, 3F, 2F)
                .texOffs(278, 358).addBox(-3.8F, -0.1F, -1.02F, 3F, 3F, 2F),
                PartPose.offsetAndRotation(0.96F, -3.7F, -3.3F, 0.139626F, -0.15708F, -0.349066F));
        body.addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(372, 333).addBox(-2F, -2F, -0.5F, 4F, 4F, 7F),
                PartPose.offsetAndRotation(5.3F, -35.8F, -18.9F, -0.601095F, 2.27529F, 0F));
        body.addOrReplaceChild("left_cuff", CubeListBuilder.create()
                .texOffs(376, 346).addBox(-2F, -2.5F, -0.5F, 4F, 5F, 5F)
                .texOffs(119, 358).addBox(-1.5F, -1.5F, 2F, 3F, 3F, 4F),
                PartPose.offsetAndRotation(9.3F, -32.2F, -22.3F, -0.859941F, -1.707863F, 0F));
        body.addOrReplaceChild("left_shoulder", CubeListBuilder.create()
                .texOffs(395, 333).addBox(-2.5F, -2.56F, -2.5F, 5F, 5F, 6F),
                PartPose.offsetAndRotation(5.3F, -35.8F, -18.9F, -0.139626F, 0F, 0.436332F));
        body.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(27, 333).addBox(-2F, -2F, -0.5F, 4F, 4F, 8F),
                PartPose.offsetAndRotation(-5.2F, -34.2F, -18.5F, -0.990635F, -2.187988F, 0F));
        body.addOrReplaceChild("right_cuff", CubeListBuilder.create()
                .texOffs(52, 333).addBox(-2F, -2.5F, -0.5F, 4F, 5F, 7F)
                .texOffs(134, 358).addBox(-1.5F, -1.5F, 2F, 3F, 3F, 4F),
                PartPose.offsetAndRotation(-8.3F, -28.4F, -20.7F, -0.703438F, 2.327631F, 0F));
        body.addOrReplaceChild("right_shoulder", CubeListBuilder.create()
                .texOffs(418, 333).addBox(-2.5F, -2.56F, -2.5F, 5F, 5F, 6F),
                PartPose.offsetAndRotation(-5.2F, -34.2F, -18.5F, -0.139626F, 0F, -0.314159F));
        body.addOrReplaceChild("left_bind_0", CubeListBuilder.create()
                .texOffs(75, 333).addBox(-2.5F, -2.5F, -0.5F, 5F, 5F, 7F),
                PartPose.offsetAndRotation(5.1F, -22F, -14F, -0.463574F, 2.233526F, 0F));
        body.addOrReplaceChild("left_bind_1", CubeListBuilder.create()
                .texOffs(441, 333).addBox(-2.5F, -2.5F, -0.5F, 5F, 5F, 6F),
                PartPose.offsetAndRotation(9.2F, -19.4F, -17.2F, -0.840038F, 3.082837F, 0F));
        body.addOrReplaceChild("left_bind_2", CubeListBuilder.create()
                .texOffs(395, 346).addBox(-2.5F, -2.5F, -0.5F, 5F, 5F, 5F),
                PartPose.offsetAndRotation(9.4F, -15.6F, -20.6F, -0.602603F, -2.047264F, 0F));
        body.addOrReplaceChild("left_bind_3", CubeListBuilder.create()
                .texOffs(464, 333).addBox(-2.5F, -2.5F, -0.5F, 5F, 5F, 6F),
                PartPose.offsetAndRotation(6.3F, -13.2F, -22.2F, 0.044241F, -1.48214F, 0F));
        body.addOrReplaceChild("right_bind_0", CubeListBuilder.create()
                .texOffs(487, 333).addBox(-2.5F, -2.5F, -0.5F, 5F, 5F, 6F),
                PartPose.offsetAndRotation(-5.6F, -23.6F, -14.8F, -0.788504F, -2.034444F, 0F));
        body.addOrReplaceChild("right_bind_1", CubeListBuilder.create()
                .texOffs(0, 346).addBox(-2.5F, -2.5F, -0.5F, 5F, 5F, 6F),
                PartPose.offsetAndRotation(-8.8F, -20F, -16.4F, -0.726451F, -3.113822F, 0F));
        body.addOrReplaceChild("right_bind_2", CubeListBuilder.create()
                .texOffs(23, 346).addBox(-2.5F, -2.5F, -0.5F, 5F, 5F, 6F),
                PartPose.offsetAndRotation(-8.9F, -16.8F, -20F, -0.295638F, 2.340811F, 0F));
        body.addOrReplaceChild("right_bind_3", CubeListBuilder.create()
                .texOffs(46, 346).addBox(-2.5F, -2.5F, -0.5F, 5F, 5F, 6F),
                PartPose.offsetAndRotation(-5.6F, -15.4F, -23.2F, 0.126268F, 1.464812F, 0F));
    }

}
