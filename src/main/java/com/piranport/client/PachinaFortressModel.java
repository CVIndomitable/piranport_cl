package com.piranport.client;

import com.piranport.PiranPort;
import com.piranport.npc.deepocean.DeepOceanBossEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;

/** Reclining PACHINA pilot and her skull-faced fortress, modeled from the No.994 portrait. */
final class PachinaFortressModel extends HierarchicalModel<DeepOceanBossEntity> {
    static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(PiranPort.MOD_ID, "pachina_fortress"), "main");
    private final ModelPart root;

    PachinaFortressModel(ModelPart root) { this.root = root; }

    static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition rootPart = mesh.getRoot();
        CubeListBuilder girl_headBuilder = CubeListBuilder.create();
        girl_headBuilder.texOffs(0, 0).addBox(-4.0F, -4.0F, -4.0F, 8.0F, 8.0F, 8.0F);
        girl_headBuilder.texOffs(32, 0).addBox(-4.0F, -4.0F, -4.0800F, 8.0F, 8.0F, 8.0F);
        PartDefinition girl_headPart = rootPart.addOrReplaceChild("girl_head", girl_headBuilder, PartPose.offsetAndRotation(14.0F, 5.0F, -19.0F, 0.0F, 0.0F, 0.0F));
        CubeListBuilder girl_long_hairBuilder = CubeListBuilder.create();
        girl_long_hairBuilder.texOffs(215, 187).addBox(-5.0F, -5.0F, 1.0F, 10.0F, 10.0F, 5.0F);
        girl_long_hairBuilder.texOffs(1, 187).addBox(-8.0F, -1.0F, -1.0F, 5.0F, 4.0F, 15.0F);
        girl_long_hairBuilder.texOffs(309, 187).addBox(-8.0F, 1.0F, 0.0F, 3.0F, 2.0F, 12.0F);
        girl_long_hairBuilder.texOffs(99, 187).addBox(-2.0F, 2.0F, 0.0F, 5.0F, 4.0F, 13.0F);
        girl_long_hairBuilder.texOffs(219, 208).addBox(-1.0F, 3.0F, 0.0F, 3.0F, 2.0F, 10.0F);
        girl_long_hairBuilder.texOffs(47, 245).addBox(-6.0F, -5.0F, -1.0F, 3.0F, 3.0F, 2.0F);
        PartDefinition girl_long_hairPart = girl_headPart.addOrReplaceChild("girl_long_hair", girl_long_hairBuilder, PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        CubeListBuilder girl_lying_bodyBuilder = CubeListBuilder.create();
        girl_lying_bodyBuilder.texOffs(16, 16).addBox(-7.0F, -3.0F, -2.0F, 14.0F, 7.0F, 4.0F);
        girl_lying_bodyBuilder.texOffs(77, 245).addBox(6.0F, -3.0F, -3.0F, 3.0F, 3.0F, 1.0F);
        girl_lying_bodyBuilder.texOffs(87, 245).addBox(8.0F, -1.0F, -3.0F, 4.0F, 2.0F, 1.0F);
        girl_lying_bodyBuilder.texOffs(177, 235).addBox(-7.0F, 2.0F, -3.0F, 14.0F, 2.0F, 5.0F);
        girl_lying_bodyBuilder.texOffs(345, 223).addBox(2.0F, -5.0F, -17.0F, 8.0F, 3.0F, 5.0F);
        girl_lying_bodyBuilder.texOffs(401, 223).addBox(8.0F, -5.0F, -19.0F, 5.0F, 3.0F, 5.0F);
        girl_lying_bodyBuilder.texOffs(257, 235).addBox(12.0F, -5.0F, -20.0F, 4.0F, 3.0F, 4.0F);
        girl_lying_bodyBuilder.texOffs(373, 223).addBox(0.0F, 2.0F, -16.0F, 8.0F, 3.0F, 5.0F);
        girl_lying_bodyBuilder.texOffs(423, 223).addBox(7.0F, 2.0F, -18.0F, 5.0F, 3.0F, 5.0F);
        girl_lying_bodyBuilder.texOffs(275, 235).addBox(11.0F, 2.0F, -20.0F, 4.0F, 3.0F, 4.0F);
        PartDefinition girl_lying_bodyPart = rootPart.addOrReplaceChild("girl_lying_body", girl_lying_bodyBuilder, PartPose.offsetAndRotation(0.0F, 5.0F, -15.0F, 0.0F, 0.0F, 0.0F));
        CubeListBuilder girl_lying_legsBuilder = CubeListBuilder.create();
        girl_lying_legsBuilder.texOffs(413, 187).addBox(-12.0F, 5.0F, -17.0F, 12.0F, 5.0F, 8.0F);
        girl_lying_legsBuilder.texOffs(455, 187).addBox(-12.0F, 10.0F, -17.0F, 12.0F, 5.0F, 8.0F);
        girl_lying_legsBuilder.texOffs(247, 208).addBox(-10.0F, 5.0F, -18.0F, 4.0F, 10.0F, 2.0F);
        girl_lying_legsBuilder.texOffs(383, 208).addBox(-23.0F, 5.0F, -15.0F, 12.0F, 4.0F, 7.0F);
        girl_lying_legsBuilder.texOffs(423, 208).addBox(-23.0F, 11.0F, -15.0F, 12.0F, 4.0F, 7.0F);
        girl_lying_legsBuilder.texOffs(1, 208).addBox(-31.0F, 4.0F, -15.0F, 9.0F, 5.0F, 8.0F);
        girl_lying_legsBuilder.texOffs(37, 208).addBox(-31.0F, 11.0F, -15.0F, 9.0F, 5.0F, 8.0F);
        girl_lying_legsBuilder.texOffs(227, 245).addBox(-30.0F, 4.0F, -16.0F, 5.0F, 1.0F, 1.0F);
        girl_lying_legsBuilder.texOffs(241, 245).addBox(-30.0F, 11.0F, -16.0F, 5.0F, 1.0F, 1.0F);
        PartDefinition girl_lying_legsPart = rootPart.addOrReplaceChild("girl_lying_legs", girl_lying_legsBuilder, PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        CubeListBuilder lower_cradleBuilder = CubeListBuilder.create();
        lower_cradleBuilder.texOffs(89, 128).addBox(-34.0F, 1.0F, 4.0F, 50.0F, 14.0F, 13.0F);
        lower_cradleBuilder.texOffs(261, 208).addBox(-35.0F, 0.0F, -2.0F, 52.0F, 3.0F, 8.0F);
        lower_cradleBuilder.texOffs(129, 223).addBox(-31.0F, 12.0F, -5.0F, 44.0F, 3.0F, 6.0F);
        lower_cradleBuilder.texOffs(207, 245).addBox(-12.0F, 12.0F, -7.0F, 8.0F, 1.0F, 1.0F);
        PartDefinition lower_cradlePart = rootPart.addOrReplaceChild("lower_cradle", lower_cradleBuilder, PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        CubeListBuilder monster_hullBuilder = CubeListBuilder.create();
        monster_hullBuilder.texOffs(64, 64).addBox(-20.0F, -43.0F, 4.0F, 40.0F, 35.0F, 18.0F);
        monster_hullBuilder.texOffs(453, 128).addBox(-22.0F, -22.0F, -2.0F, 9.0F, 15.0F, 12.0F);
        monster_hullBuilder.texOffs(1, 158).addBox(13.0F, -22.0F, -2.0F, 9.0F, 15.0F, 12.0F);
        PartDefinition monster_hullPart = rootPart.addOrReplaceChild("monster_hull", monster_hullBuilder, PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        CubeListBuilder monster_maskBuilder = CubeListBuilder.create();
        monster_maskBuilder.texOffs(1, 128).addBox(-16.0F, -43.0F, -6.0F, 32.0F, 17.0F, 11.0F);
        monster_maskBuilder.texOffs(45, 158).addBox(-20.0F, -37.0F, -8.0F, 9.0F, 17.0F, 10.0F);
        monster_maskBuilder.texOffs(85, 158).addBox(11.0F, -37.0F, -8.0F, 9.0F, 17.0F, 10.0F);
        monster_maskBuilder.texOffs(345, 158).addBox(-17.0F, -27.0F, -10.0F, 11.0F, 12.0F, 8.0F);
        monster_maskBuilder.texOffs(385, 158).addBox(6.0F, -27.0F, -10.0F, 11.0F, 12.0F, 8.0F);
        monster_maskBuilder.texOffs(247, 187).addBox(-11.0F, -15.0F, -11.0F, 22.0F, 6.0F, 8.0F);
        monster_maskBuilder.texOffs(181, 187).addBox(-4.0F, -48.0F, -5.0F, 8.0F, 7.0F, 8.0F);
        monster_maskBuilder.texOffs(393, 187).addBox(-2.0F, -55.0F, -3.0F, 4.0F, 9.0F, 5.0F);
        monster_maskBuilder.texOffs(125, 208).addBox(-24.0F, -34.0F, -5.0F, 8.0F, 4.0F, 8.0F);
        monster_maskBuilder.texOffs(463, 208).addBox(17.0F, -31.0F, -7.0F, 10.0F, 3.0F, 7.0F);
        monster_maskBuilder.texOffs(261, 223).addBox(-12.0F, -39.0F, -11.0F, 9.0F, 6.0F, 3.0F);
        monster_maskBuilder.texOffs(445, 223).addBox(5.0F, -38.0F, -11.0F, 7.0F, 5.0F, 3.0F);
        monster_maskBuilder.texOffs(413, 235).addBox(-10.0F, -38.0F, -13.0F, 6.0F, 4.0F, 2.0F);
        monster_maskBuilder.texOffs(33, 245).addBox(7.0F, -37.0F, -13.0F, 4.0F, 3.0F, 2.0F);
        monster_maskBuilder.texOffs(267, 245).addBox(-9.0F, -37.0F, -14.0F, 3.0F, 1.0F, 1.0F);
        monster_maskBuilder.texOffs(277, 245).addBox(8.0F, -36.0F, -14.0F, 2.0F, 1.0F, 1.0F);
        PartDefinition monster_maskPart = rootPart.addOrReplaceChild("monster_mask", monster_maskBuilder, PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        CubeListBuilder monster_open_mawBuilder = CubeListBuilder.create();
        monster_open_mawBuilder.texOffs(125, 158).addBox(-14.0F, -30.0F, -14.0F, 28.0F, 18.0F, 4.0F);
        monster_open_mawBuilder.texOffs(293, 235).addBox(-13.0F, -30.0F, -16.0F, 26.0F, 3.0F, 3.0F);
        monster_open_mawBuilder.texOffs(353, 235).addBox(-13.0F, -15.0F, -16.0F, 26.0F, 3.0F, 3.0F);
        monster_open_mawBuilder.texOffs(303, 223).addBox(-12.0F, -28.0F, -18.0F, 3.0F, 6.0F, 3.0F);
        monster_open_mawBuilder.texOffs(467, 223).addBox(-7.0F, -29.0F, -18.0F, 3.0F, 5.0F, 3.0F);
        monster_open_mawBuilder.texOffs(113, 223).addBox(-1.0F, -28.0F, -18.0F, 4.0F, 7.0F, 3.0F);
        monster_open_mawBuilder.texOffs(481, 223).addBox(6.0F, -29.0F, -18.0F, 3.0F, 5.0F, 3.0F);
        monster_open_mawBuilder.texOffs(317, 223).addBox(11.0F, -27.0F, -18.0F, 3.0F, 6.0F, 3.0F);
        monster_open_mawBuilder.texOffs(495, 223).addBox(-10.0F, -17.0F, -18.0F, 3.0F, 5.0F, 3.0F);
        monster_open_mawBuilder.texOffs(287, 223).addBox(-4.0F, -16.0F, -18.0F, 4.0F, 6.0F, 3.0F);
        monster_open_mawBuilder.texOffs(331, 223).addBox(3.0F, -16.0F, -18.0F, 3.0F, 6.0F, 3.0F);
        monster_open_mawBuilder.texOffs(1, 235).addBox(9.0F, -17.0F, -18.0F, 3.0F, 5.0F, 3.0F);
        PartDefinition monster_open_mawPart = rootPart.addOrReplaceChild("monster_open_maw", monster_open_mawBuilder, PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        CubeListBuilder cyan_heart_coreBuilder = CubeListBuilder.create();
        cyan_heart_coreBuilder.texOffs(217, 235).addBox(-8.0F, -24.0F, -19.0F, 7.0F, 5.0F, 2.0F);
        cyan_heart_coreBuilder.texOffs(237, 235).addBox(1.0F, -24.0F, -19.0F, 7.0F, 5.0F, 2.0F);
        cyan_heart_coreBuilder.texOffs(231, 223).addBox(-6.0F, -21.0F, -20.0F, 12.0F, 7.0F, 2.0F);
        cyan_heart_coreBuilder.texOffs(479, 235).addBox(-4.0F, -20.0F, -21.0F, 8.0F, 4.0F, 1.0F);
        cyan_heart_coreBuilder.texOffs(431, 235).addBox(-3.0F, -15.0F, -19.0F, 6.0F, 4.0F, 2.0F);
        cyan_heart_coreBuilder.texOffs(255, 245).addBox(-2.0F, -21.0F, -22.0F, 4.0F, 1.0F, 1.0F);
        PartDefinition cyan_heart_corePart = rootPart.addOrReplaceChild("cyan_heart_core", cyan_heart_coreBuilder, PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        CubeListBuilder rear_turretBuilder = CubeListBuilder.create();
        rear_turretBuilder.texOffs(287, 158).addBox(-8.0F, -4.0F, -2.0F, 16.0F, 8.0F, 12.0F);
        rear_turretBuilder.texOffs(137, 187).addBox(-6.0F, -7.0F, -5.0F, 12.0F, 6.0F, 9.0F);
        rear_turretBuilder.texOffs(59, 245).addBox(-3.0F, -6.0F, -7.0F, 6.0F, 2.0F, 2.0F);
        PartDefinition rear_turretPart = rootPart.addOrReplaceChild("rear_turret", rear_turretBuilder, PartPose.offsetAndRotation(0.0F, -43.0F, 13.0F, 0.0F, 0.0F, 0.0F));
        CubeListBuilder rear_gun_barrel_0Builder = CubeListBuilder.create();
        rear_gun_barrel_0Builder.texOffs(15, 235).addBox(-22.0F, -1.0F, -2.0F, 22.0F, 3.0F, 4.0F);
        rear_gun_barrel_0Builder.texOffs(99, 245).addBox(-19.0F, -1.0F, -3.0F, 16.0F, 1.0F, 1.0F);
        rear_gun_barrel_0Builder.texOffs(53, 223).addBox(-23.0F, -2.0F, -2.0F, 4.0F, 5.0F, 5.0F);
        rear_gun_barrel_0Builder.texOffs(449, 235).addBox(-24.0F, -1.0F, -1.0F, 1.0F, 3.0F, 3.0F);
        PartDefinition rear_gun_barrel_0Part = rear_turretPart.addOrReplaceChild("rear_gun_barrel_0", rear_gun_barrel_0Builder, PartPose.offsetAndRotation(0.0F, -10.0F, 0.0F, 0.0F, 0.0F, 0.3142F));
        CubeListBuilder rear_gun_barrel_1Builder = CubeListBuilder.create();
        rear_gun_barrel_1Builder.texOffs(69, 235).addBox(-22.0F, -1.0F, -2.0F, 22.0F, 3.0F, 4.0F);
        rear_gun_barrel_1Builder.texOffs(135, 245).addBox(-19.0F, -1.0F, -3.0F, 16.0F, 1.0F, 1.0F);
        rear_gun_barrel_1Builder.texOffs(73, 223).addBox(-23.0F, -2.0F, -2.0F, 4.0F, 5.0F, 5.0F);
        rear_gun_barrel_1Builder.texOffs(459, 235).addBox(-24.0F, -1.0F, -1.0F, 1.0F, 3.0F, 3.0F);
        PartDefinition rear_gun_barrel_1Part = rear_turretPart.addOrReplaceChild("rear_gun_barrel_1", rear_gun_barrel_1Builder, PartPose.offsetAndRotation(0.0F, -6.0F, 0.0F, 0.0F, 0.0F, 0.4363F));
        CubeListBuilder rear_gun_barrel_2Builder = CubeListBuilder.create();
        rear_gun_barrel_2Builder.texOffs(123, 235).addBox(-22.0F, -1.0F, -2.0F, 22.0F, 3.0F, 4.0F);
        rear_gun_barrel_2Builder.texOffs(171, 245).addBox(-19.0F, -1.0F, -3.0F, 16.0F, 1.0F, 1.0F);
        rear_gun_barrel_2Builder.texOffs(93, 223).addBox(-23.0F, -2.0F, -2.0F, 4.0F, 5.0F, 5.0F);
        rear_gun_barrel_2Builder.texOffs(469, 235).addBox(-24.0F, -1.0F, -1.0F, 1.0F, 3.0F, 3.0F);
        PartDefinition rear_gun_barrel_2Part = rear_turretPart.addOrReplaceChild("rear_gun_barrel_2", rear_gun_barrel_2Builder, PartPose.offsetAndRotation(0.0F, -2.0F, 0.0F, 0.0F, 0.0F, 0.5585F));
        CubeListBuilder left_armored_handBuilder = CubeListBuilder.create();
        left_armored_handBuilder.texOffs(182, 64).addBox(-37.0F, -24.0F, 0.0F, 17.0F, 32.0F, 18.0F);
        left_armored_handBuilder.texOffs(326, 64).addBox(-39.0F, -28.0F, -6.0F, 16.0F, 19.0F, 12.0F);
        left_armored_handBuilder.texOffs(341, 128).addBox(-34.0F, -11.0F, -8.0F, 14.0F, 14.0F, 13.0F);
        left_armored_handBuilder.texOffs(191, 158).addBox(-29.0F, 1.0F, -9.0F, 10.0F, 9.0F, 13.0F);
        left_armored_handBuilder.texOffs(217, 128).addBox(-31.0F, 6.0F, -18.0F, 15.0F, 12.0F, 15.0F);
        left_armored_handBuilder.texOffs(1, 223).addBox(-27.0F, 8.0F, -21.0F, 9.0F, 7.0F, 3.0F);
        left_armored_handBuilder.texOffs(43, 187).addBox(-20.0F, 2.0F, -22.0F, 5.0F, 11.0F, 8.0F);
        left_armored_handBuilder.texOffs(341, 187).addBox(-16.0F, 9.0F, -23.0F, 5.0F, 7.0F, 7.0F);
        left_armored_handBuilder.texOffs(425, 158).addBox(-14.0F, 4.0F, -22.0F, 5.0F, 12.0F, 8.0F);
        left_armored_handBuilder.texOffs(73, 208).addBox(-10.0F, 11.0F, -23.0F, 5.0F, 6.0F, 7.0F);
        left_armored_handBuilder.texOffs(159, 208).addBox(-31.0F, 8.0F, -23.0F, 7.0F, 5.0F, 7.0F);
        left_armored_handBuilder.texOffs(1, 245).addBox(-25.0F, 10.0F, -24.0F, 5.0F, 3.0F, 2.0F);
        PartDefinition left_armored_handPart = rootPart.addOrReplaceChild("left_armored_hand", left_armored_handBuilder, PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        CubeListBuilder right_armored_handBuilder = CubeListBuilder.create();
        right_armored_handBuilder.texOffs(254, 64).addBox(20.0F, -24.0F, 0.0F, 17.0F, 32.0F, 18.0F);
        right_armored_handBuilder.texOffs(384, 64).addBox(23.0F, -28.0F, -6.0F, 16.0F, 19.0F, 12.0F);
        right_armored_handBuilder.texOffs(397, 128).addBox(20.0F, -11.0F, -8.0F, 14.0F, 14.0F, 13.0F);
        right_armored_handBuilder.texOffs(239, 158).addBox(19.0F, 1.0F, -9.0F, 10.0F, 9.0F, 13.0F);
        right_armored_handBuilder.texOffs(279, 128).addBox(16.0F, 6.0F, -18.0F, 15.0F, 12.0F, 15.0F);
        right_armored_handBuilder.texOffs(27, 223).addBox(18.0F, 8.0F, -21.0F, 9.0F, 7.0F, 3.0F);
        right_armored_handBuilder.texOffs(71, 187).addBox(15.0F, 2.0F, -22.0F, 5.0F, 11.0F, 8.0F);
        right_armored_handBuilder.texOffs(367, 187).addBox(11.0F, 9.0F, -23.0F, 5.0F, 7.0F, 7.0F);
        right_armored_handBuilder.texOffs(453, 158).addBox(9.0F, 4.0F, -22.0F, 5.0F, 12.0F, 8.0F);
        right_armored_handBuilder.texOffs(99, 208).addBox(5.0F, 11.0F, -23.0F, 5.0F, 6.0F, 7.0F);
        right_armored_handBuilder.texOffs(189, 208).addBox(25.0F, 8.0F, -23.0F, 7.0F, 5.0F, 7.0F);
        right_armored_handBuilder.texOffs(17, 245).addBox(20.0F, 10.0F, -24.0F, 5.0F, 3.0F, 2.0F);
        PartDefinition right_armored_handPart = rootPart.addOrReplaceChild("right_armored_hand", right_armored_handBuilder, PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, 512, 512);
    }

    @Override public ModelPart root() { return root; }
    @Override public void setupAnim(DeepOceanBossEntity entity, float limbSwing, float limbSwingAmount,
                                   float ageInTicks, float netHeadYaw, float headPitch) {
        // Fortress and reclining pilot are a fixed sculpt, not a walking humanoid.
    }
}
