package com.piranport.client.model;

import com.piranport.PiranPort;
import com.piranport.npc.deepocean.DeepOceanSupplyEntity;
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

public final class LostTransportModel extends HierarchicalModel<DeepOceanSupplyEntity> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "lost_transport"), "main");
    private final ModelPart root;
    private final ModelPart tail;
    private final ModelPart leftPonytail;
    private final ModelPart rightPonytail;

    public LostTransportModel(ModelPart root) {
        this.root = root;
        // 使用贴图的双倍像素密度，静止姿态最外缘为 48 × 48 × 48 模型像素。
        root.setPos(1.772617F, 5.266254F, -2.362811F);
        root.xScale = 0.556107F;
        root.yScale = 0.550993F;
        root.zScale = 0.491754F;
        ModelPart assembly = root.getChild("assembly");
        tail = assembly.getChild("whale").getChild("tail");
        ModelPart head = assembly.getChild("rider").getChild("head");
        leftPonytail = head.getChild("left_ponytail");
        rightPonytail = head.getChild("right_ponytail");
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(DeepOceanSupplyEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        float phase = ageInTicks * 0.095F;
        tail.yRot = (0.065F + 0.06F * Mth.clamp(limbSwingAmount, 0F, 1F)) * Mth.sin(phase);
        float drift = 0.037F * Mth.sin(phase - 0.6F);
        leftPonytail.zRot = leftPonytail.getInitialPose().zRot + drift;
        rightPonytail.zRot = rightPonytail.getInitialPose().zRot - drift;
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition assembly = mesh.getRoot().addOrReplaceChild("assembly", CubeListBuilder.create(), PartPose.ZERO);
        addWhale(assembly);
        addFigure(assembly);
        addEscort(assembly);
        return LayerDefinition.create(mesh, 512, 512);
    }

    private static void addWhale(PartDefinition assembly) {
        PartDefinition whale = assembly.addOrReplaceChild("whale", CubeListBuilder.create()
                .texOffs(161, 265).addBox(-4F, -12F, -44F, 8F, 4F, 4F)
                .texOffs(187, 265).addBox(-8F, -8F, -44F, 16F, 4F, 4F)
                .texOffs(1, 286).addBox(-10F, -4F, -44F, 20F, 2F, 4F)
                .texOffs(282, 161).addBox(-10F, -2F, -44F, 20F, 10F, 4F)
                .texOffs(51, 286).addBox(-8F, 8F, -44F, 16F, 2F, 4F)
                .texOffs(229, 265).addBox(-4F, 10F, -44F, 8F, 4F, 4F)
                .texOffs(255, 265).addBox(-10F, -18F, -40F, 20F, 4F, 4F)
                .texOffs(332, 161).addBox(-14F, -14F, -40F, 28F, 10F, 4F)
                .texOffs(93, 286).addBox(-16F, -4F, -40F, 32F, 2F, 4F)
                .texOffs(1, 143).addBox(-16F, -2F, -40F, 32F, 12F, 4F)
                .texOffs(1, 211).addBox(-14F, 10F, -40F, 28F, 8F, 4F)
                .texOffs(305, 265).addBox(-10F, 18F, -40F, 20F, 4F, 4F)
                .texOffs(356, 239).addBox(-14F, -22F, -36F, 28F, 4F, 6F)
                .texOffs(1, 121).addBox(-18F, -18F, -36F, 36F, 14F, 6F)
                .texOffs(355, 265).addBox(-20F, -4F, -36F, 40F, 2F, 6F)
                .texOffs(105, 95).addBox(-20F, -2F, -36F, 40F, 16F, 6F)
                .texOffs(75, 143).addBox(-18F, 14F, -36F, 36F, 10F, 6F)
                .texOffs(426, 239).addBox(-14F, 24F, -36F, 28F, 4F, 6F)
                .texOffs(67, 211).addBox(-18F, -26F, -30F, 36F, 4F, 8F)
                .texOffs(331, 67).addBox(-22F, -22F, -30F, 44F, 16F, 8F)
                .texOffs(1, 253).addBox(-24F, -6F, -30F, 48F, 2F, 8F)
                .texOffs(367, 37).addBox(-24F, -4F, -30F, 48F, 18F, 8F)
                .texOffs(199, 95).addBox(-22F, 14F, -30F, 44F, 14F, 8F)
                .texOffs(157, 211).addBox(-18F, 28F, -30F, 36F, 4F, 8F)
                .texOffs(398, 161).addBox(-20F, -28F, -22F, 40F, 4F, 10F)
                .texOffs(319, 1).addBox(-24F, -24F, -22F, 48F, 18F, 10F)
                .texOffs(247, 211).addBox(-26F, -6F, -22F, 52F, 2F, 10F)
                .texOffs(1, 37).addBox(-26F, -4F, -22F, 52F, 18F, 10F)
                .texOffs(1, 67).addBox(-24F, 14F, -22F, 48F, 16F, 10F)
                .texOffs(1, 179).addBox(-20F, 30F, -22F, 40F, 4F, 10F)
                .texOffs(161, 143).addBox(-20F, -28F, -12F, 40F, 4F, 12F)
                .texOffs(67, 1).addBox(-24F, -24F, -12F, 48F, 18F, 12F)
                .texOffs(103, 179).addBox(-26F, -6F, -12F, 52F, 2F, 12F)
                .texOffs(189, 1).addBox(-26F, -4F, -12F, 52F, 18F, 12F)
                .texOffs(127, 37).addBox(-24F, 14F, -12F, 48F, 16F, 12F)
                .texOffs(267, 143).addBox(-20F, 30F, -12F, 40F, 4F, 12F)
                .texOffs(233, 179).addBox(-18F, -26F, 0F, 36F, 4F, 10F)
                .texOffs(119, 67).addBox(-22F, -22F, 0F, 44F, 16F, 10F)
                .texOffs(373, 211).addBox(-24F, -6F, 0F, 48F, 2F, 10F)
                .texOffs(249, 37).addBox(-24F, -4F, 0F, 48F, 18F, 10F)
                .texOffs(305, 95).addBox(-22F, 14F, 0F, 44F, 12F, 10F)
                .texOffs(327, 179).addBox(-18F, 26F, 0F, 36F, 4F, 10F)
                .texOffs(421, 179).addBox(-14F, -24F, 10F, 28F, 4F, 10F)
                .texOffs(415, 95).addBox(-18F, -20F, 10F, 36F, 12F, 10F)
                .texOffs(1, 225).addBox(-20F, -8F, 10F, 40F, 2F, 10F)
                .texOffs(229, 67).addBox(-20F, -6F, 10F, 40F, 16F, 10F)
                .texOffs(87, 121).addBox(-18F, 10F, 10F, 36F, 10F, 10F)
                .texOffs(1, 195).addBox(-14F, 20F, 10F, 28F, 4F, 10F)
                .texOffs(103, 225).addBox(-10F, -20F, 20F, 20F, 4F, 8F)
                .texOffs(373, 143).addBox(-14F, -16F, 20F, 28F, 8F, 8F)
                .texOffs(115, 253).addBox(-16F, -8F, 20F, 32F, 2F, 8F)
                .texOffs(181, 121).addBox(-16F, -6F, 20F, 32F, 12F, 8F)
                .texOffs(79, 195).addBox(-14F, 6F, 20F, 28F, 6F, 8F)
                .texOffs(161, 225).addBox(-10F, 12F, 20F, 20F, 4F, 8F)
                .texOffs(219, 225).addBox(-4F, -16F, 28F, 8F, 4F, 8F)
                .texOffs(253, 225).addBox(-8F, -12F, 28F, 16F, 4F, 8F)
                .texOffs(197, 253).addBox(-10F, -8F, 28F, 20F, 2F, 8F)
                .texOffs(447, 143).addBox(-10F, -6F, 28F, 20F, 8F, 8F)
                .texOffs(255, 253).addBox(-8F, 2F, 28F, 16F, 2F, 8F)
                .texOffs(303, 225).addBox(-4F, 4F, 28F, 8F, 4F, 8F),
                PartPose.offset(-12F, 0F, 0F));
        PartDefinition tail = whale.addOrReplaceChild("tail", CubeListBuilder.create()
                .texOffs(1, 1).addBox(-8F, -8F, -2F, 16F, 18F, 16F)
                .texOffs(437, 67).addBox(-6F, -4F, 7F, 12F, 12F, 12F)
                .texOffs(305, 253).addBox(-6F, -2F, 12.6F, 12F, 6F, 4F),
                PartPose.offset(0F, -4F, 23.5F));
        tail.addOrReplaceChild("port_fluke", CubeListBuilder.create()
                .texOffs(83, 239).addBox(-3.5F, -7F, -2F, 7F, 7F, 4F)
                .texOffs(260, 195).addBox(-5.54F, -16F, -2F, 12F, 9F, 4F)
                .texOffs(107, 239).addBox(-6.08F, -23F, -2F, 14F, 7F, 4F)
                .texOffs(449, 265).addBox(-3.62F, -28F, -1.5F, 10F, 5F, 3F)
                .texOffs(261, 286).addBox(-0.66F, -30F, -1.5F, 5F, 2F, 3F),
                PartPose.offsetAndRotation(-2F, 4F, 12.43F, -1.640609F, -1.134464F, 0F));
        tail.addOrReplaceChild("starboard_fluke", CubeListBuilder.create()
                .texOffs(337, 225).addBox(-3.5F, -8F, -2F, 7F, 8F, 4F)
                .texOffs(294, 195).addBox(-6.04F, -17F, -2F, 13F, 9F, 4F)
                .texOffs(145, 239).addBox(-6.58F, -24F, -2F, 15F, 7F, 4F)
                .texOffs(477, 265).addBox(-4.12F, -29F, -1.5F, 11F, 5F, 3F)
                .texOffs(167, 286).addBox(-0.66F, -32F, -1.5F, 5F, 3F, 3F),
                PartPose.offsetAndRotation(2F, 4F, 12.43F, -1.640609F, 1.064651F, 0F));
        whale.addOrReplaceChild("port_sail", CubeListBuilder.create()
                .texOffs(361, 225).addBox(-3.5F, -8F, -2F, 7F, 8F, 4F)
                .texOffs(153, 195).addBox(-5.54F, -18F, -2F, 12F, 10F, 4F)
                .texOffs(385, 225).addBox(-6.08F, -26F, -2F, 14F, 8F, 4F)
                .texOffs(1, 276).addBox(-3.62F, -31F, -1.5F, 10F, 5F, 3F)
                .texOffs(185, 286).addBox(-0.66F, -34F, -1.5F, 5F, 3F, 3F),
                PartPose.offsetAndRotation(-10F, -20F, 2F, -0.383972F, 0.087266F, -0.680678F));
        whale.addOrReplaceChild("starboard_sail", CubeListBuilder.create()
                .texOffs(427, 121).addBox(-4.5F, -12F, -2.5F, 9F, 12F, 5F)
                .texOffs(381, 121).addBox(-8.04F, -26F, -2.5F, 17F, 14F, 5F)
                .texOffs(1, 161).addBox(-8.58F, -37F, -2.5F, 19F, 11F, 5F)
                .texOffs(185, 239).addBox(-5.62F, -44F, -2F, 14F, 7F, 4F)
                .texOffs(29, 276).addBox(-1.16F, -48F, -2F, 6F, 4F, 4F),
                PartPose.offsetAndRotation(20F, -16F, 8F, -0.349066F, -0.139626F, 0.698132F));
        whale.addOrReplaceChild("port_flipper", CubeListBuilder.create()
                .texOffs(223, 239).addBox(-2.5F, -6F, -2.5F, 5F, 6F, 5F)
                .texOffs(423, 225).addBox(-4.04F, -13F, -2.5F, 9F, 7F, 5F)
                .texOffs(245, 239).addBox(-4.08F, -19F, -2.5F, 10F, 6F, 5F)
                .texOffs(51, 276).addBox(-2.12F, -23F, -2F, 7F, 4F, 4F)
                .texOffs(203, 286).addBox(0.34F, -25F, -2F, 3F, 2F, 4F),
                PartPose.offsetAndRotation(-20F, -10F, -14F, 0.558505F, 0.523599F, -2.321288F));
        whale.addOrReplaceChild("starboard_flipper", CubeListBuilder.create()
                .texOffs(453, 225).addBox(-2.5F, -7F, -2.5F, 5F, 7F, 5F)
                .texOffs(330, 195).addBox(-4.54F, -15F, -2.5F, 10F, 8F, 5F)
                .texOffs(277, 239).addBox(-4.58F, -21F, -2.5F, 11F, 6F, 5F)
                .texOffs(75, 276).addBox(-2.62F, -25F, -2F, 8F, 4F, 4F)
                .texOffs(249, 276).addBox(-0.16F, -28F, -2F, 4F, 3F, 4F),
                PartPose.offsetAndRotation(20F, -10F, -22F, 0.575959F, -0.349066F, 2.426008F));
        whale.addOrReplaceChild("port_hinge", CubeListBuilder.create()
                .texOffs(263, 121).addBox(-4F, -5F, -5F, 8F, 10F, 10F)
                .texOffs(475, 225).addBox(-5.2F, -3F, -3F, 2F, 6F, 6F),
                PartPose.offset(-22F, -10F, -20F));
        whale.addOrReplaceChild("port_eye", CubeListBuilder.create()
                .texOffs(101, 276).addBox(-3F, -2F, -2.6F, 6F, 4F, 4F),
                PartPose.offsetAndRotation(-14F, -19F, -35.3F, -0.174533F, -0.314159F, 0F));
        whale.addOrReplaceChild("starboard_hinge", CubeListBuilder.create()
                .texOffs(301, 121).addBox(-4F, -5F, -5F, 8F, 10F, 10F)
                .texOffs(493, 225).addBox(3.2F, -3F, -3F, 2F, 6F, 6F),
                PartPose.offset(22F, -10F, -20F));
        whale.addOrReplaceChild("starboard_eye", CubeListBuilder.create()
                .texOffs(123, 276).addBox(-3F, -2F, -2.6F, 6F, 4F, 4F),
                PartPose.offsetAndRotation(14F, -19F, -35.3F, -0.174533F, 0.314159F, 0F));
        whale.addOrReplaceChild("lure", CubeListBuilder.create()
                .texOffs(488, 253).addBox(-1.5F, -6F, -1.5F, 3F, 6F, 3F)
                .texOffs(145, 276).addBox(-1.5F, -8F, -5.5F, 3F, 2F, 6F)
                .texOffs(279, 286).addBox(-1.5F, -6.8F, -6.5F, 3F, 2F, 3F)
                .texOffs(267, 276).addBox(-2F, -5.4F, -7.6F, 4F, 4F, 3F),
                PartPose.offset(-6F, -26F, -22F));
        whale.addOrReplaceChild("saddle", CubeListBuilder.create()
                .texOffs(1, 95).addBox(-3F, -4F, -8F, 10F, 8F, 16F)
                .texOffs(51, 161).addBox(-1F, -5F, -7F, 6F, 2F, 14F),
                PartPose.offsetAndRotation(22F, -10F, -8F, 0.174533F, 0F, -0.349066F));
        PartDefinition lowerArmor = whale.addOrReplaceChild("lower_armor", CubeListBuilder.create()
                .texOffs(55, 95).addBox(-4F, -2F, 0F, 10F, 10F, 14F)
                .texOffs(448, 253).addBox(-4.6F, 4F, 8F, 11F, 2F, 8F),
                PartPose.offsetAndRotation(8F, 14F, 14F, -0.575959F, 0.20944F, -0.20944F));
        lowerArmor.addOrReplaceChild("lower_blade", CubeListBuilder.create()
                .texOffs(418, 195).addBox(-3.5F, -8F, -2.5F, 7F, 8F, 5F)
                .texOffs(244, 161).addBox(-6.04F, -18F, -2.5F, 13F, 10F, 5F)
                .texOffs(444, 195).addBox(-6.58F, -26F, -2.5F, 15F, 8F, 5F)
                .texOffs(129, 265).addBox(-4.12F, -31F, -2F, 11F, 5F, 4F)
                .texOffs(462, 276).addBox(-0.66F, -34F, -2F, 5F, 3F, 4F),
                PartPose.offsetAndRotation(4F, 6F, 6F, 2.164208F, -0.314159F, 2.268928F));
    }

    private static void addFigure(PartDefinition assembly) {
        PartDefinition rider = assembly.addOrReplaceChild("rider", CubeListBuilder.create()
                .texOffs(457, 121).addBox(-5F, -10F, -3.4F, 10F, 10F, 7F)
                .texOffs(1, 239).addBox(-4F, 0F, -2.8F, 8F, 6F, 6F)
                .texOffs(31, 239).addBox(-5F, 4F, -3F, 10F, 5F, 7F)
                .texOffs(283, 276).addBox(-3F, -11.4F, -2.2F, 6F, 2F, 5F)
                .texOffs(307, 276).addBox(-1.8F, -13.2F, -1.6F, 4F, 3F, 4F)
                .texOffs(165, 276).addBox(-4.9F, -9.4F, -4.5F, 4.8F, 5F, 3F)
                .texOffs(183, 276).addBox(0.2F, -9.4F, -4.5F, 4.8F, 5F, 3F),
                PartPose.offsetAndRotation(16F, -11F, -18F, 0.05236F, -0.15708F, -0.087266F));
        PartDefinition head = rider.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(339, 121).addBox(-5.5F, -5.7F, -4.5F, 11F, 11F, 9F)
                .texOffs(187, 195).addBox(-6F, -7F, -4.9F, 12F, 3.2F, 10.4F)
                .texOffs(362, 195).addBox(-5.7F, -5.2F, 2.5F, 11.4F, 9.4F, 3F),
                PartPose.offsetAndRotation(0F, -17.4F, -0.3F, -0.069813F, 0.139626F, 0.069813F));
        head.addOrReplaceChild("fringe", CubeListBuilder.create()
                .texOffs(219, 286).addBox(-5.4F, -5.2F, -5.3F, 4.4F, 3.3F, 2F)
                .texOffs(325, 276).addBox(-1.6F, -5.8F, -5.76F, 3.2F, 4.8F, 2F)
                .texOffs(234, 286).addBox(1.6F, -6.2F, -5.4F, 3.6F, 3.2F, 2F),
                PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 0F, 0.122173F));
        head.addOrReplaceChild("left_temple", CubeListBuilder.create()
                .texOffs(166, 161).addBox(-1.1F, -4F, -3.2F, 2.3F, 9.6F, 5F),
                PartPose.offsetAndRotation(-4.8F, -0.4F, -1.3F, 0.069813F, 0F, -0.139626F));
        head.addOrReplaceChild("left_ponytail", CubeListBuilder.create()
                .texOffs(338, 276).addBox(-2.6F, -1.1F, -1.6F, 2.8F, 3.2F, 3.6F)
                .texOffs(1, 265).addBox(-5.4F, -1.5F, -2F, 3.6F, 4F, 5F)
                .texOffs(21, 265).addBox(-9.4F, -0.8F, -1.5F, 4.8F, 3.4F, 5F)
                .texOffs(339, 253).addBox(-12F, -3F, -0.5F, 4F, 5F, 4.4F)
                .texOffs(201, 276).addBox(-12.4F, -5.2F, 1.4F, 2.8F, 4F, 3.2F)
                .texOffs(293, 286).addBox(-11.6F, -6.2F, 2.2F, 3.6F, 2.4F, 2.6F),
                PartPose.offsetAndRotation(-5.3F, -3.2F, 1.2F, -0.139626F, 0.139626F, -0.122173F));
        head.addOrReplaceChild("right_temple", CubeListBuilder.create()
                .texOffs(183, 161).addBox(-1.1F, -4F, -3.2F, 2.3F, 9.6F, 5F),
                PartPose.offsetAndRotation(4.8F, -0.4F, -1.3F, 0.069813F, 0F, 0.139626F));
        head.addOrReplaceChild("right_ponytail", CubeListBuilder.create()
                .texOffs(353, 276).addBox(-0.2F, -1.1F, -1.6F, 2.8F, 3.2F, 3.6F)
                .texOffs(43, 265).addBox(2F, -1.5F, -2F, 3.6F, 4F, 5F)
                .texOffs(63, 265).addBox(4.6F, -0.8F, -1.5F, 4.8F, 3.4F, 5F)
                .texOffs(358, 253).addBox(8.6F, -3F, -0.5F, 4F, 5F, 4.4F)
                .texOffs(215, 276).addBox(10.6F, -5.2F, 1.4F, 2.8F, 4F, 3.2F)
                .texOffs(308, 286).addBox(8.8F, -6.2F, 2.2F, 3.6F, 2.4F, 2.6F),
                PartPose.offsetAndRotation(5.3F, -3.2F, 1.2F, -0.139626F, -0.139626F, 0.122173F));
        PartDefinition leftArm = rider.addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(67, 239).addBox(-1.7F, -0.4F, -1.6F, 3.4F, 7.6F, 3.6F),
                PartPose.offsetAndRotation(-5F, -8.8F, -1.3F, -0.15708F, -0.069813F, 0.244346F));
        leftArm.addOrReplaceChild("left_forearm", CubeListBuilder.create()
                .texOffs(377, 253).addBox(-1.52F, 0F, -1.6F, 3F, 6.4F, 3.2F)
                .texOffs(368, 276).addBox(-1.4F, 5.6F, -1.3F, 2.8F, 3.6F, 2.8F),
                PartPose.offsetAndRotation(0F, 6.8F, 0F, -1.134464F, 0.226893F, -1.064651F));
        PartDefinition rightArm = rider.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(311, 239).addBox(-1.7F, -0.6F, -1.6F, 3.4F, 7.2F, 3.6F),
                PartPose.offsetAndRotation(5F, -8.8F, -0.8F, -0.418879F, 0.05236F, -0.139626F));
        rightArm.addOrReplaceChild("right_forearm", CubeListBuilder.create()
                .texOffs(392, 253).addBox(-1.5F, 0F, -1.5F, 3F, 6.4F, 3F)
                .texOffs(248, 286).addBox(-1.3F, 5.6F, -1.2F, 2.6F, 3.4F, 2.6F),
                PartPose.offsetAndRotation(0F, 6.2F, 0F, -1.884956F, 0.087266F, 0.383972F));
        PartDefinition leftThigh = rider.addOrReplaceChild("left_thigh", CubeListBuilder.create()
                .texOffs(406, 253).addBox(-2.2F, -0.7F, -2.1F, 4.4F, 5F, 4.8F)
                .texOffs(200, 161).addBox(-2.32F, 3.2F, -2.2F, 4.6F, 9.2F, 5F)
                .texOffs(382, 276).addBox(-2.36F, 3.6F, -2.24F, 4.7F, 1.1F, 5.1F),
                PartPose.offsetAndRotation(-2.8F, 8F, 0F, -0.226893F, -0.139626F, 0.174533F));
        leftThigh.addOrReplaceChild("left_shin", CubeListBuilder.create()
                .texOffs(93, 161).addBox(-1.96F, -0.3F, -2F, 4F, 11.6F, 4.2F)
                .texOffs(85, 265).addBox(-1.92F, 10F, -3.7F, 4F, 3.2F, 5.8F),
                PartPose.offsetAndRotation(0F, 11.8F, 0F, 0.366519F, 0F, -0.139626F));
        PartDefinition rightThigh = rider.addOrReplaceChild("right_thigh", CubeListBuilder.create()
                .texOffs(427, 253).addBox(-2.2F, -0.7F, -2.1F, 4.4F, 5F, 4.8F)
                .texOffs(222, 161).addBox(-2.32F, 3.2F, -2.2F, 4.6F, 9.2F, 5F)
                .texOffs(404, 276).addBox(-2.36F, 3.6F, -2.24F, 4.7F, 1.1F, 5.1F),
                PartPose.offsetAndRotation(2.8F, 8F, 0F, -0.837758F, 0.087266F, 0.314159F));
        rightThigh.addOrReplaceChild("right_shin", CubeListBuilder.create()
                .texOffs(112, 161).addBox(-1.96F, -0.3F, -2F, 4F, 11.6F, 4.2F)
                .texOffs(107, 265).addBox(-1.92F, 10F, -3.7F, 4F, 3.2F, 5.8F),
                PartPose.offsetAndRotation(0F, 11.8F, 0F, 1.466077F, -0.15708F, -0.645772F));
        rider.addOrReplaceChild("mantle", CubeListBuilder.create()
                .texOffs(393, 195).addBox(-3F, 0F, -2F, 6.6F, 8F, 4.8F)
                .texOffs(234, 195).addBox(-2.6F, 6F, -2F, 7.4F, 9.4F, 4.6F),
                PartPose.offsetAndRotation(-5.2F, -10.2F, 0.5F, -0.296706F, 0.436332F, -0.593412F));
        rider.addOrReplaceChild("mantle_tip", CubeListBuilder.create()
                .texOffs(426, 276).addBox(-1.5F, -4F, -1.5F, 3F, 4F, 3F)
                .texOffs(229, 276).addBox(-2.54F, -9F, -1.5F, 6F, 5F, 3F)
                .texOffs(440, 276).addBox(-2.58F, -13F, -1.5F, 7F, 4F, 3F)
                .texOffs(323, 286).addBox(-1.12F, -16F, -1F, 5F, 3F, 2F)
                .texOffs(349, 286).addBox(0.84F, -17F, -1F, 2F, 1F, 2F),
                PartPose.offsetAndRotation(3.6F, 2F, 3F, 2.164208F, 0.244346F, -0.767945F));
    }

    private static void addEscort(PartDefinition assembly) {
        assembly.addOrReplaceChild("escort_pod", CubeListBuilder.create()
                .texOffs(131, 161).addBox(-3.6F, -3.4F, -3F, 7.2F, 6.8F, 9F)
                .texOffs(327, 239).addBox(-3.2F, -0.2F, -4F, 6.4F, 4F, 6.8F)
                .texOffs(339, 286).addBox(-1.3F, -1.4F, -4.6F, 2.6F, 2.2F, 1.4F),
                PartPose.offsetAndRotation(30F, 12F, 10F, 0.15708F, -0.383972F, 0.139626F));
    }
}
