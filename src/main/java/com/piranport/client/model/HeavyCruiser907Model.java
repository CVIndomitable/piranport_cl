package com.piranport.client.model;

import com.piranport.PiranPort;
import com.piranport.npc.deepocean.DeepOceanHeavyCruiserEntity;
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

public final class HeavyCruiser907Model extends HierarchicalModel<DeepOceanHeavyCruiserEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(PiranPort.modId("heavy_cruiser_907"), "main");
    public static final ResourceLocation TEXTURE = PiranPort.modId("textures/entity/deep_ocean/heavy_cruiser_907.png");

    private final ModelPart root;
    private final ModelPart tail;
    private final ModelPart middle;
    private final ModelPart outer;
    private final ModelPart pod;

    public HeavyCruiser907Model(ModelPart root) {
        this.root = root;
        tail = root.getChild("body").getChild("tail");
        middle = tail.getChild("middle");
        outer = middle.getChild("outer");
        pod = outer.getChild("pod");
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(DeepOceanHeavyCruiserEntity entity, float stride, float speed, float age, float yaw, float pitch) {
        float phase = age * Mth.TWO_PI / 96F;
        tail.yRot = (-16F + 1.4F * Mth.sin(phase)) * Mth.DEG_TO_RAD;
        middle.yRot = (17F + 2.3F * Mth.sin(phase - .5F)) * Mth.DEG_TO_RAD;
        outer.yRot = (12F + 3.3F * Mth.sin(phase - 1F)) * Mth.DEG_TO_RAD;
        pod.yRot = (10F + 3.8F * Mth.sin(phase - 1.5F)) * Mth.DEG_TO_RAD;
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition body = joint(mesh.getRoot(), "body", 0, 6, 0, 0, 0, 0);
        PartDefinition torso = joint(body, "torso", 0, 0, 0, 1, -4, 4);
        Box.HIP.add(body, "belt", 0, -.4F, .1F, 0, 0, -4);
        Box.WAIST.add(torso, "waist", 0, -3.6F, 0, 3, 0, 0);
        Box.CHEST.add(torso, "halter", 0, -7.8F, .15F, -5, 0, 0);
        Box.COLLAR.add(torso, "collar", 0, -10.35F, .15F, 0, 0, 0);
        for (int side : new int[]{-1, 1}) {
            String name = side < 0 ? "left" : "right";
            Box.BODICE.add(torso, name + "_bodice", side * 1.85F, -7.25F, -1.32F, -10, side * -7, side * 10);
            Box.ARM.add(torso, name + "_arm", side * 4.52F, -7.6F, 0, -9, 0, side * -37);
            Box.GLOVE.add(torso, name + "_cuff", side * 6.25F, -4.9F, -.6F, -15, 0, side * -24);
            Box.POUCH.add(body, name + "_hip_plate", side * 3.5F, .35F, .35F, 4, side * 15, side * -9);
        }
        addHead(torso);
        addLeg(body, "planted", 1.85F, -.8F, -6, 15, 12, -30);
        addLeg(body, "lifted", -1.85F, 1.1F, 21, -7, 30, -11);
        addArmRigs(torso);
        addTail(body);
        return LayerDefinition.create(mesh, 128, 128);
    }

    private static void addHead(PartDefinition torso) {
        PartDefinition head = joint(torso, "head", 0, -14.3F, -.3F, -4, -5, -8);
        Box.FACE.add(head, "face", 0, 0, 0, 0, 0, 0);
        Box.CROWN.add(head, "parting", -.15F, -3.24F, .25F, 0, 0, -4);
        Box.BACK.add(head, "bob", .2F, -.1F, 2.1F, 5, 0, -8);
        Box.FRINGE.add(head, "swept_bangs", 1.55F, -2.0F, -2.84F, -4, 7, -46);
        for (int side : new int[]{-1, 1}) {
            String name = side < 0 ? "left" : "right";
            Box.LOCK.add(head, name + "_curl", side * 3.8F, .9F + side * .4F, -.1F,
                    -7, side * 10, -side * 13);
            Box.SIDECAP.add(head, name + "_ear_armor", side * 5.05F, -3.75F, .75F,
                    4, side * -18, side * -25);
            Box.HORN.add(head, name + "_swept_plate", side * 5.6F, -5.15F, 2.0F,
                    24, side * -25, side * -19);
        }
    }

    private static void addLeg(PartDefinition body, String name, float x, float z,
                               float hipPitch, float hipRoll, float kneePitch, float kneeRoll) {
        PartDefinition leg = joint(body, name, x, .5F, z, hipPitch, 0, hipRoll);
        Box.THIGH.add(leg, "thigh", 0, 3.5F, 0, 0, 0, 0);
        PartDefinition knee = joint(leg, "knee", 0, 7.3F, 0, kneePitch, 0, kneeRoll);
        Box.SHIN.add(knee, "stocking", 0, 4.1F, .1F, 0, 0, 0);
        Box.FOOT.add(knee, "boot", 0, 8.9F, -.55F, -5, 0, 0);
    }

    private static void addArmRigs(PartDefinition torso) {
        PartDefinition shield = joint(torso, "reactor_shield", -7.55F, -6.55F, -.45F, -8, -10, -9);
        Box.HOUSING.add(shield, "back", 0, -.4F, .6F, 0, 0, 0);
        Box.BLADE.add(shield, "upper_shell", 0, -4.2F, -.15F, 4, -4, -22);
        Box.BLADE.add(shield, "lower_shell", .15F, 3.3F, -.1F, -6, 6, 21);
        Box.REACTOR.add(shield, "radial_core", 0, -.25F, -1.85F, 0, 0, 0);
        for (int i = 0; i < 3; i++) {
            Box.FINGER.add(shield, "knuckle_" + i, -3.1F, -.9F + i * 1.5F, .2F, -7, -24, -20);
        }
        for (int side : new int[]{-1, 1}) {
            Box.RAIL.add(shield, "upper_rail_" + side, side * 1.25F - .4F, -5.45F, 1.35F, -61, -5, -10);
        }

        PartDefinition jaw = joint(torso, "split_shield", 7.35F, -5.0F, -.2F, -5, -12, 8);
        Box.AXLE.add(jaw, "hinge", -.4F, .6F, -.1F, 0, 0, 0);
        Box.JAW.add(jaw, "upper_plate", 2.15F, -1.8F, 0, 0, 2, 12);
        Box.WEDGE.add(jaw, "upper_tip", 5.0F, -1.5F, -.1F, 0, -8, 24);
        Box.JAW.add(jaw, "lower_plate", 2.1F, 2.5F, .5F, -4, -7, 30);
        Box.SOCKET.add(jaw, "pink_socket", .5F, .3F, -2.1F, -5, 4, 0);
        for (int side : new int[]{-1, 1}) {
            Box.RAIL.add(jaw, "rail_" + side, 5.15F, -4.0F, side * 1.05F, -1, 80, 3);
        }
    }

    private static void addTail(PartDefinition body) {
        PartDefinition base = joint(body, "tail", -1.55F, -.5F, 2, 0, -16, 0);
        Box.ROOT.add(base, "base_scute", 0, .25F, 2.6F, -5, 0, 0);
        PartDefinition middle = joint(base, "middle", 0, .52F, 5.25F, 0, 17, 0);
        Box.MIDDLE.add(middle, "mid_scute", 0, .18F, 2.55F, -3, 0, -8);
        PartDefinition outer = joint(middle, "outer", 0, .38F, 5.25F, 0, 12, 0);
        Box.OUTER.add(outer, "tip_scute", 0, .11F, 2.55F, -2, 0, 8);
        PartDefinition pod = joint(outer, "pod", 0, .21F, 5.35F, 0, 10, 0);
        Box.POD.add(pod, "stern_turret", 0, 0, 1.5F, 0, 0, 0);
        for (int side : new int[]{-1, 1}) {
            Box.FIN.add(pod, "cheek_" + side, side * 1.9F, .4F, 1.35F, 5, side * -9, side * 19);
            Box.ACCENT.add(pod, "top_prong_" + side, side * .9F, -.76F, 5.25F, 4, side * 5, 0);
            Box.ACCENT.add(pod, "low_prong_" + side, side * 1.25F, .92F, 4.95F, -10, side * 13, 0);
        }
    }

    private static PartDefinition joint(PartDefinition parent, String name, float x, float y, float z,
                                        float pitch, float yaw, float roll) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create(), pose(x, y, z, pitch, yaw, roll));
    }

    private static PartPose pose(float x, float y, float z, float pitch, float yaw, float roll) {
        return PartPose.offsetAndRotation(x, y, z, pitch * Mth.DEG_TO_RAD, yaw * Mth.DEG_TO_RAD, roll * Mth.DEG_TO_RAD);
    }

    private enum Box {
        FACE(1, 1, 9, 8, 6),
        CROWN(33, 1, 9, 3, 7),
        BACK(67, 1, 8, 6, 4),
        LOCK(93, 1, 3, 7, 3),
        FRINGE(107, 1, 3, 5, 2),
        SIDECAP(1, 17, 4, 5, 3),
        HORN(17, 17, 4, 3, 3),
        COLLAR(33, 17, 3, 2, 3),
        CHEST(47, 17, 8, 4, 5),
        BODICE(75, 17, 4, 3, 4),
        WAIST(93, 17, 6, 5, 4),
        HIP(1, 28, 7, 3, 5),
        THIGH(27, 28, 4, 8, 4),
        SHIN(45, 28, 3, 9, 3),
        FOOT(59, 28, 3, 3, 5),
        POUCH(77, 28, 2, 4, 3),
        ARM(89, 28, 3, 5, 3),
        GLOVE(103, 28, 3, 4, 3),
        HOUSING(1, 42, 6, 8, 4),
        BLADE(23, 42, 5, 6, 3),
        REACTOR(41, 42, 8, 8, 2),
        FINGER(63, 42, 2, 2, 4),
        RAIL(77, 42, 1, 1, 8),
        JAW(97, 42, 7, 4, 4),
        WEDGE(1, 56, 4, 5, 4),
        AXLE(19, 56, 4, 3, 3),
        SOCKET(35, 56, 3, 3, 2),
        ROOT(47, 56, 4, 3, 6),
        MIDDLE(69, 56, 3, 3, 6),
        OUTER(89, 56, 2, 2, 6),
        POD(107, 56, 5, 3, 5),
        FIN(1, 67, 2, 2, 4),
        ACCENT(15, 67, 1, 1, 6);

        private final int u, v, width, height, depth;

        Box(int u, int v, int width, int height, int depth) {
            this.u = u;
            this.v = v;
            this.width = width;
            this.height = height;
            this.depth = depth;
        }

        void add(PartDefinition parent, String name, float x, float y, float z, float pitch, float yaw, float roll) {
            parent.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v)
                            .addBox(-width / 2F, -height / 2F, -depth / 2F, width, height, depth),
                    pose(x, y, z, pitch, yaw, roll));
        }
    }
}
