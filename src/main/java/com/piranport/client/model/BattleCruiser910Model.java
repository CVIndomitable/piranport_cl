package com.piranport.client.model;

import com.piranport.npc.deepocean.DeepOceanBattleCruiserEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class BattleCruiser910Model extends HierarchicalModel<DeepOceanBattleCruiserEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath("piranport", "battle_cruiser_910"), "main");
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "piranport", "textures/entity/deep_ocean/battle_cruiser_910.png");

    private static final int ATLAS_WIDTH = 512;
    private static final int ATLAS_HEIGHT = 128;
    private static final float UV_CUBE = 16.0F;
    // 尾环在地面上方留出活动空间。
    private static final float GROUND_CLEARANCE_OFFSET = -5.5F;

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart ponytail;
    private final ModelPart knees;
    private final ModelPart tail;
    private final ModelPart tailFin;

    public BattleCruiser910Model(ModelPart root) {
        this.root = root;
        ModelPart figure = root.getChild("figure");
        head = figure.getChild("head");
        ponytail = head.getChild("ponytail");
        knees = figure.getChild("knees");
        tail = root.getChild("rig").getChild("tail");
        tailFin = tail.getChild("tail_fin");
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(DeepOceanBattleCruiserEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        head.yRot = head.getInitialPose().yRot + Mth.clamp(netHeadYaw, -30, 30) * Mth.DEG_TO_RAD;
        head.xRot = head.getInitialPose().xRot + Mth.clamp(headPitch, -20, 20) * Mth.DEG_TO_RAD;
        float drift = Mth.sin(ageInTicks * .075F);
        float stride = Mth.cos(limbSwing * .65F) * limbSwingAmount;
        ponytail.zRot = ponytail.getInitialPose().zRot + drift * .09F + stride * .055F;
        knees.xRot = knees.getInitialPose().xRot + drift * .04F + stride * .065F;
        tail.yRot = tail.getInitialPose().yRot + drift * .075F + stride * .06F;
        tailFin.zRot = tailFin.getInitialPose().zRot + Mth.sin(ageInTicks * .08F - .7F) * .13F;
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition figure = pivot(root, "figure", -5.6F, -8 + GROUND_CLEARANCE_OFFSET, -7, 0, 0, -16);
        buildHead(pivot(figure, "head", 0, 0, 0, -3, -5, 6));
        buildFigure(figure);
        PartDefinition rig = pivot(root, "rig", 0, GROUND_CLEARANCE_OFFSET, 0, 0, 0, 0);
        buildRig(rig);
        buildTail(pivot(rig, "tail", 0, -11, 13, 0, 0, 0));
        return LayerDefinition.create(mesh, ATLAS_WIDTH, ATLAS_HEIGHT);
    }

    private static void buildHead(PartDefinition head) {
        box(head, "face", Material.FACE, 0, -4.1F, -.9F, 8, 7.4F, 6.7F, 0, 0, 0);
        box(head, "jaw", Material.SKIN, 0, -.25F, -.95F, 5.4F, 1.5F, 5.8F, 0, 0, 0);
        box(head, "hair_cap", Material.SILVER, 0, -7.56F, -.05F, 8.6F, 3.1F, 8.45F, 0, 0, 0);
        box(head, "hair_back", Material.SILVER_SHADE, 0, -4.95F, 3, 8.5F, 6.4F, 2.4F, 0, 0, 0);
        box(head, "hair_crown", Material.SILVER, 0, -9.05F, .6F, 6.8F, .9F, 6.3F, 0, 0, 0);
        box(head, "swept_fringe", Material.SILVER, .02F, -7.17F, -4.52F, 7.35F, 2.35F, 1.2F, 0, -5, 17);
        box(head, "fringe_tip", Material.SILVER, 2.68F, -5.86F, -4.55F, 3.65F, 1.55F, 1.1F, 0, -6, 32);
        box(head, "fringe_underside", Material.SILVER_SHADE, -1.95F, -6.89F, -4.38F,
                3.6F, 1.25F, 1.4F, 0, 5, -29);
        span(head, "left_cheek_lock", Material.SILVER, -3.9F, -7, -2.2F, -3.75F, -.3F, -3.95F, 1.35F, 1.7F);
        span(head, "right_cheek_lock", Material.SILVER_SHADE, 3.93F, -6.7F, -1.7F, 3.75F, -.9F, -3.7F, 1.3F, 1.65F);
        box(head, "headband", Material.GUNMETAL, -.45F, -8.25F, -.2F, 8.4F, .85F, 1.25F, 8, 9, -8);
        for (int side : new int[]{-1, 1}) {
            String stem = side < 0 ? "right" : "left";
            box(head, stem + "_earpiece", Material.ARMOR, side * 4.15F, -5.3F, .45F,
                    1.45F, 3.4F, 3.2F, 10, 0, side * -11);
            box(head, stem + "_ear_light", Material.PINK, side * 4.47F, -5.15F, -1.14F,
                    .8F, 1.95F, .43F, 10, 0, side * -11);
        }
        span(head, "aerial_base", Material.ARMOR, 3.6F, -7.3F, .8F, 5, -11.5F, 1, 1.5F, 1.3F);
        span(head, "aerial_tip", Material.ARMOR, 5, -11.5F, 1, 7.7F, -15.1F, 1.7F, 1.7F, 1.2F);
        span(head, "aerial_trace", Material.PINK, 5.08F, -11.5F, .33F, 7.7F, -14.8F, 1.02F, .32F, .3F);

        PartDefinition tuft = pivot(head, "ponytail", 3.55F, -7.7F, 2.35F, 0, 0, 0);
        box(tuft, "tie", Material.ARMOR, 0, 0, 0, 2.4F, 2.5F, 2.6F, 0, 0, -28);
        box(tuft, "tie_trim", Material.PINK, .55F, -.6F, -.97F, 1.6F, .45F, 1.2F, 0, 0, -28);
        span(tuft, "crest", Material.SILVER, .55F, -.55F, .3F, 3.6F, -1.6F, 1.4F, 3.45F, 3.9F);
        span(tuft, "sweep", Material.SILVER, 3.3F, -1.55F, 1.4F, 6.85F, .04F, 1.7F, 3.25F, 3.7F);
        span(tuft, "fall", Material.SILVER, 6.55F, -.1F, 1.72F, 8.05F, 4.3F, 2.2F, 2.65F, 3.05F);
        span(tuft, "curl_in", Material.SILVER_SHADE, 8.02F, 4.15F, 2.16F, 10.5F, 6.35F, 1.95F, 1.8F, 2.15F);
        span(tuft, "curl_up", Material.SILVER, 10.4F, 6.3F, 1.95F, 12.3F, 4.55F, 1.1F, 1.28F, 1.5F);
        span(tuft, "curl_tip", Material.SILVER, 12.3F, 4.55F, 1.1F, 13.95F, 7.38F, .7F, .85F, 1.12F);
        span(tuft, "loose_lock", Material.SILVER_SHADE, 4.7F, .4F, 2.15F, 6.45F, 5.75F, 2.9F, 1.3F, 1.6F);
    }

    private static void buildFigure(PartDefinition figure) {
        box(figure, "neck", Material.SKIN, 0, 1.05F, .12F, 2.6F, 2.8F, 2.7F, 2, 0, 0);
        box(figure, "midriff", Material.SKIN, .15F, 7.65F, .04F, 5.1F, 5.8F, 3.55F, -4, 0, 1);
        box(figure, "crop_jacket", Material.JACKET, 0, 4.15F, .0F, 6.9F, 5.4F, 4.6F, 3, 0, 1);
        box(figure, "left_lapel", Material.LEATHER, 1.36F, 3.4F, -2.37F, 1.38F, 3.5F, .48F, -6, 0, 28);
        box(figure, "right_lapel", Material.LEATHER, -1.35F, 3.4F, -2.37F, 1.25F, 3.5F, .48F, -6, 0, -26);
        box(figure, "hip", Material.LEATHER, .27F, 11.12F, .42F, 5.9F, 2.9F, 4.1F, 6, 0, -4);
        box(figure, "waistband", Material.ARMOR, .32F, 9.95F, -.1F, 6.05F, .75F, 3.9F, 4, 0, -9);
        box(figure, "buckle", Material.METAL, 1.24F, 10.1F, -2.23F, 1.0F, .8F, .44F, 0, 0, -9);

        span(figure, "right_upper_sleeve", Material.JACKET, -3.18F, 2.8F, .15F, -6.3F, 4.7F, -1.35F, 3.15F, 3.35F);
        span(figure, "right_forearm", Material.LEATHER, -6.15F, 4.65F, -1.36F, -8.05F, 2.95F, -4.2F, 2.55F, 2.7F);
        span(figure, "right_cuff", Material.PINK, -7.65F, 3.35F, -3.7F, -8.22F, 2.82F, -4.53F, 2.85F, 2.95F);
        box(figure, "right_glove", Material.LEATHER, -8.48F, 2.64F, -4.88F, 1.85F, 1.65F, 1.75F, 22, 12, -25);
        span(figure, "left_upper_sleeve", Material.JACKET, 3.05F, 2.84F, .24F, 5.25F, 5.6F, -.6F, 3.12F, 3.35F);
        span(figure, "left_forearm", Material.LEATHER, 5.2F, 5.6F, -.62F, 2.4F, 5.15F, -3.1F, 2.4F, 2.85F);
        box(figure, "left_glove", Material.LEATHER, 1.63F, 4.93F, -3.26F, 1.85F, 1.6F, 2.15F, 4, 25, -14);

        PartDefinition knees = pivot(figure, "knees", .4F, 11.3F, .2F, 0, 0, 0);
        span(knees, "right_thigh", Material.LEATHER, -1.55F, .55F, -.1F, -2.7F, 8.95F, -2.75F, 3.2F, 3.5F);
        span(knees, "left_thigh", Material.LEATHER, 1.57F, .51F, .39F, 1.75F, 8.15F, -1.1F, 3.45F, 3.65F);
        span(knees, "hip_seam", Material.PINK, 3.05F, .25F, -.3F, 3.2F, 5.1F, -.84F, .42F, .63F);
        span(knees, "right_boot", Material.BOOT, -2.7F, 8.9F, -2.72F, .44F, 10.12F, 5.15F, 2.75F, 3.05F);
        span(knees, "left_boot", Material.BOOT, 1.72F, 8.12F, -1.14F, 5.88F, 6.54F, 5.48F, 2.9F, 3.05F);
        box(knees, "right_heel", Material.LEATHER, .75F, 9.68F, 5.75F, 2.65F, 3.14F, 3.55F, 41, 21, 0);
        box(knees, "left_heel", Material.LEATHER, 6.27F, 6.03F, 6.16F, 2.65F, 2.78F, 3.65F, 45, 29, 0);
        box(knees, "right_sole", Material.PINK, .95F, 10.43F, 6.36F, 2.5F, .48F, 2.7F, 41, 21, 0);
        box(knees, "left_sole", Material.PINK, 6.46F, 6.73F, 6.72F, 2.45F, .48F, 2.68F, 45, 29, 0);
    }

    private static void buildRig(PartDefinition rig) {
        box(rig, "harness", Material.GUNMETAL, -1.25F, -4.35F, 4.7F, 8.6F, 8.25F, 10.0F, 0, 0, -10);
        box(rig, "reactor", Material.RIBBED, 3, -9.2F, 9.5F, 14.5F, 14, 14, 0, 0, 17);
        box(rig, "shoulder_shell", Material.HULL, 3.3F, -14.6F, 8.5F, 20, 10, 13, 9, 0, 15);
        box(rig, "shell_cap", Material.HULL, 2.4F, -19.45F, 9.35F, 15.6F, 4.6F, 10.3F, 0, 0, 10);
        box(rig, "after_shell", Material.HULL, 6, -12.4F, 15.2F, 16.3F, 12.75F, 8.4F, 0, 0, 17);
        for (int i = 0; i < 4; i++) {
            box(rig, "shell_rib_" + i, Material.HULL, 8 + i * 2.25F, -14 + i * 1.02F, 8.7F,
                    4.25F - i * .25F, 11.4F, 13.1F - i * .45F, 6, 0, 23 + i * 8);
        }

        PartDefinition port = pivot(rig, "port_jaw", -8.9F, -10.0F, 3.05F, 3, -22, -9);
        box(port, "upper_shield", Material.HULL, -6.4F, -4.55F, 0, 13.6F, 8.4F, 5.9F, 0, 0, -4);
        box(port, "upper_tip", Material.HULL, -11.7F, -5.55F, .05F, 4.45F, 7.2F, 5.7F, 0, 0, -26);
        box(port, "lower_shield", Material.HULL, -5.7F, 4.4F, .5F, 11.45F, 3.6F, 5.65F, 0, 0, -13);
        box(port, "lower_tip", Material.HULL, -9.95F, 5.38F, .44F, 4.5F, 4.0F, 5.55F, 0, 0, -16);
        box(port, "under_fin", Material.FIN, -5.95F, 8.05F, 2.08F, 8.35F, 2.1F, 4.8F, -6, -13, -30);
        box(port, "jaw_axle", Material.METAL, -3.85F, .8F, -.32F, 4.6F, 3.55F, 6.85F, 0, 0, -9);
        box(port, "jaw_light", Material.CORE, -4.2F, .78F, -3.88F, 3.45F, 2.95F, .7F, 0, 0, -9);

        PartDefinition starboard = pivot(rig, "starboard_shield", 9.7F, -2.1F, 1.8F, -8, 24, -27);
        box(starboard, "rotor", Material.GUNMETAL, 0, 0, 0, 7.5F, 7.45F, 7.0F, 0, 0, 16);
        box(starboard, "rotor_ring", Material.METAL, .15F, -.15F, -3.28F, 5.6F, 5.55F, 1.0F, 0, 0, 15);
        box(starboard, "rotor_light", Material.CORE, .15F, -.15F, -3.86F, 3.5F, 3.6F, .65F, 0, 0, 15);
        box(starboard, "downward_shield", Material.HULL, 0, 4.65F, -1.26F, 7.0F, 12.6F, 5.55F, 0, 0, 0);
        box(starboard, "shield_taper", Material.HULL, .95F, 11.4F, -1.21F, 5.3F, 7.05F, 5.15F, 0, 0, -4);
        box(starboard, "outer_grille", Material.RIBBED, 3.45F, 7.45F, -.25F, 2.05F, 14.4F, 5.15F, 0, 0, 0);
        box(starboard, "shield_tip", Material.ARMOR, 1.15F, 14.45F, -1.17F, 5.8F, 1.15F, 5.65F, 0, 0, 8);
        box(starboard, "shield_trace", Material.TRACE, .1F, 4.6F, -4.08F, 6.15F, 5.55F, .35F, 0, 0, 0);

        buildTurret(pivot(rig, "port_turret", -10.5F, -18.5F, 6.3F, -4, 67, 1), 11, 0);
        buildTurret(pivot(rig, "starboard_turret", 8.8F, -21.65F, 10.4F, -21, -57, 5), 12, 4);
    }

    private static void buildTurret(PartDefinition turret, float barrelLength, float flare) {
        box(turret, "traverse", Material.GUNMETAL, 0, 1.35F, .5F, 8.3F, 1.9F, 7.9F, 0, 0, 0);
        box(turret, "traverse_light", Material.PINK, 0, 1.95F, -.05F, 7.15F, .48F, 7.1F, 0, 0, 0);
        box(turret, "mantlet", Material.HULL, 0, -.45F, .55F, 7.6F, 3.6F, 6.7F, 0, 0, 0);
        box(turret, "roof", Material.ARMOR, 0, -2.25F, 1.1F, 6.15F, 1.15F, 5.8F, 5, 0, 0);
        for (int i = -1; i <= 1; i++) {
            PartDefinition barrel = pivot(turret, "barrel_" + (i + 1), i * 2.18F, -.65F, -2.05F,
                    -4 + i * flare, i * -3.5F, 0);
            box(barrel, "sleeve", Material.ARMOR, 0, 0, -1.25F, 1.85F, 1.9F, 3.3F, 0, 0, 0);
            box(barrel, "tube", Material.BARREL, 0, 0, -barrelLength / 2, 1.3F, 1.35F, barrelLength, 0, 0, 0);
            box(barrel, "muzzle", Material.MUZZLE, 0, 0, -barrelLength, 1.58F, 1.6F, 1.0F, 0, 0, 0);
        }
    }

    private static void buildTail(PartDefinition tail) {
        // 路径由背甲后方向外绕，再从腿部下方收向身体前侧。
        float[][] path = {
                {5, -1.5F, 1, 12.8F, 13.4F}, {10.7F, -.45F, 2.4F, 12.2F, 12.5F},
                {15.2F, 2.45F, 3.45F, 11.2F, 11.5F}, {18.75F, 6.65F, 3.9F, 10.1F, 10.6F},
                {20.45F, 12, 3.25F, 9.25F, 9.6F}, {20.65F, 17.85F, 2.0F, 8.1F, 8.8F},
                {18.9F, 23.15F, .12F, 7.3F, 8.0F}, {16.0F, 27.9F, -2.25F, 6.65F, 7.1F},
                {12.1F, 31.2F, -4.6F, 5.65F, 6.2F}, {7.55F, 33.5F, -7.55F, 4.6F, 5.4F},
                {2.8F, 34.35F, -10.45F, 3.8F, 4.6F}, {-1.7F, 34.0F, -13.0F, 3.0F, 3.9F},
                {-5.85F, 32.7F, -15.0F, 2.45F, 3.25F}, {-9.4F, 30.65F, -16.8F, 1.85F, 2.65F},
                {-12.25F, 27.65F, -18.0F, 1.15F, 1.75F}
        };
        for (int i = 0; i < path.length - 1; i++) {
            float[] a = path[i];
            float[] b = path[i + 1];
            span(tail, "tail_segment_" + i, i < 5 ? Material.HULL : Material.TAIL,
                    a[0], a[1], a[2], b[0], b[1], b[2], a[3], a[4]);
        }

        PartDefinition fin = pivot(tail, "tail_fin", -8.65F, 31, -16.4F, 8, -17, 0);
        span(fin, "fluke_spine", Material.FIN, 3.7F, 1.25F, .45F, -5.15F, -4.65F, -1.5F, 2.3F, 2.9F);
        span(fin, "outer_fluke", Material.FIN, -.65F, -.8F, .15F, -5.15F, -6.85F, 2.1F, 1.8F, 3.1F);
        span(fin, "outer_fluke_tip", Material.PINK, -4.55F, -6.0F, 1.85F, -6.35F, -8.05F, 2.45F, .55F, 1.2F);
        span(fin, "inner_fluke", Material.FIN, 1.2F, .0F, .1F, 1.45F, -5.3F, -1.05F, 1.8F, 3.0F);
        span(fin, "inner_fluke_tip", Material.PINK, 1.48F, -4.25F, -.82F, 1.65F, -6.2F, -1.24F, .72F, 1.2F);

        PartDefinition ring = pivot(fin, "tail_ring", 3.3F, .85F, .5F, 12, -18, -11);
        float radius = 4.65F;
        for (int i = 0; i < 12; i++) {
            float angle = i * Mth.TWO_PI / 12;
            float next = (i + 1) * Mth.TWO_PI / 12;
            span(ring, "ring_segment_" + i, i % 3 == 0 ? Material.PINK : Material.RING,
                    radius * Mth.cos(angle), radius * Mth.sin(angle), 0,
                    radius * Mth.cos(next), radius * Mth.sin(next), 0, .62F, .8F);
        }
        span(ring, "upper_spike", Material.PINK, -.5F, -4.65F, .05F, -4.95F, -6.77F, -.75F, .66F, .72F);
        span(ring, "lower_spike", Material.PINK, .65F, 4.52F, .05F, -3.35F, 5.95F, -.64F, .66F, .72F);
    }

    private static PartDefinition pivot(PartDefinition parent, String name, float x, float y, float z,
                                        float pitch, float yaw, float roll) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create(),
                pose(x, y, z, pitch, yaw, roll));
    }

    private static void box(PartDefinition parent, String name, Material material, float x, float y, float z,
                            float width, float height, float depth, float pitch, float yaw, float roll) {
        parent.addOrReplaceChild(name, material.cuboid(width, height, depth),
                pose(x, y, z, pitch, yaw, roll));
    }

    private static PartPose pose(float x, float y, float z, float pitch, float yaw, float roll) {
        return PartPose.offsetAndRotation(x, y, z,
                pitch * Mth.DEG_TO_RAD, yaw * Mth.DEG_TO_RAD, roll * Mth.DEG_TO_RAD);
    }

    private static void span(PartDefinition parent, String name, Material material,
                             float startX, float startY, float startZ, float endX, float endY, float endZ,
                             float width, float depth) {
        float dx = endX - startX;
        float dy = endY - startY;
        float dz = endZ - startZ;
        float planar = Mth.sqrt(dx * dx + dy * dy);
        float length = Mth.sqrt(planar * planar + dz * dz);
        parent.addOrReplaceChild(name, material.cuboid(width, length + .32F, depth),
                PartPose.offsetAndRotation((startX + endX) / 2, (startY + endY) / 2, (startZ + endZ) / 2,
                        (float) Mth.atan2(dz, planar), 0, (float) Mth.atan2(-dx, dy)));
    }

    private enum Material {
        FACE(0, 0), SKIN(64, 0), SILVER(128, 0), SILVER_SHADE(192, 0),
        JACKET(256, 0), LEATHER(320, 0), BOOT(384, 0), GUNMETAL(448, 0),
        ARMOR(0, 32), HULL(64, 32), METAL(128, 32), RIBBED(192, 32),
        TAIL(256, 32), FIN(320, 32), PINK(384, 32), RING(448, 32),
        TRACE(0, 64), BARREL(64, 64), MUZZLE(128, 64), CORE(192, 64);

        private final int u;
        private final int v;

        Material(int u, int v) {
            this.u = u;
            this.v = v;
        }

        private CubeListBuilder cuboid(float width, float height, float depth) {
            // 每种材质共用一套盒式 UV，沿三轴变形只改变顶点位置。
            CubeDeformation size = new CubeDeformation(
                    (width - UV_CUBE) / 2, (height - UV_CUBE) / 2, (depth - UV_CUBE) / 2);
            float origin = -UV_CUBE / 2;
            return CubeListBuilder.create().texOffs(u, v)
                    .addBox(origin, origin, origin, UV_CUBE, UV_CUBE, UV_CUBE, size);
        }
    }
}
        // 每一段沿圆周切线排布，让尾环从侧后方也能看出厚度。
