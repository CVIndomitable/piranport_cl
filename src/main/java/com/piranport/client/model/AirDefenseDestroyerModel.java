package com.piranport.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.piranport.PiranPort;
import com.piranport.npc.deepocean.DeepOceanAirDefenseDestroyerEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import org.joml.Vector3f;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class AirDefenseDestroyerModel extends HierarchicalModel<DeepOceanAirDefenseDestroyerEntity> {
    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(PiranPort.modId("air_defense_destroyer"), "main");
    public static final ResourceLocation TEXTURE =
            PiranPort.modId("textures/entity/deep_ocean/air_defense_destroyer.png");
    private static final PartPose PILOT_POSE =
            PartPose.offset(0F, -13F, -20F);

    private final ModelPart root;
    private final ModelPart hull;
    private final ModelPart lightWings;
    private final ModelPart pilot;
    private final ModelPart head;
    private final AirDefenseDestroyerHead headSurface = new AirDefenseDestroyerHead();
    private final ModelPart tailBase;
    private final ModelPart tailMiddle;
    private final ModelPart tailEnd;
    private final ModelPart terminal;

    public AirDefenseDestroyerModel(ModelPart root) {
        this.root = root;
        // Place the tail belly at the ground plane and center the full rig fore to aft.
        root.setPos(0F, -15.73F, -7.27725F);
        hull = root.getChild("hull");
        pilot = hull.getChild("pilot");
        head = pilot.getChild("head");
        lightWings = root.getChild("light_wings");
        tailBase = hull.getChild("tail_base");
        tailMiddle = tailBase.getChild("tail_middle");
        tailEnd = tailMiddle.getChild("tail_end");
        terminal = tailEnd.getChild("terminal");
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer vertices, int light, int overlay, int color) {
        if (!root.visible) return;
        pose.pushPose();
        root.translateAndRotate(pose);
        hull.render(pose, vertices, light, overlay, color);
        if (hull.visible && pilot.visible && head.visible) {
            pose.pushPose();
            hull.translateAndRotate(pose);
            pilot.translateAndRotate(pose);
            head.translateAndRotate(pose);
            headSurface.compile(pose.last(), vertices, light, overlay, color);
            pose.popPose();
        }
        lightWings.render(pose, vertices, LightTexture.FULL_BRIGHT, overlay, color);
        pose.popPose();
    }

    @Override
    public void setupAnim(DeepOceanAirDefenseDestroyerEntity entity, float stride, float speed,
                          float age, float headYaw, float pitch) {
        float phase = age * Mth.TWO_PI / 96F;
        tailBase.yRot = 0.022F * Mth.sin(phase);
        tailMiddle.yRot = 0.038F * Mth.sin(phase - 0.52F);
        tailEnd.yRot = 0.052F * Mth.sin(phase - 1.04F);
        terminal.yRot = 0.064F * Mth.sin(phase - 1.56F);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        addScene(root.addOrReplaceChild("hull", CubeListBuilder.create(), PartPose.ZERO));
        addLightWings(root.addOrReplaceChild("light_wings", CubeListBuilder.create(), PILOT_POSE));
        return LayerDefinition.create(mesh, 512, 256);
    }

    private static void addLightWings(PartDefinition wings) {
        for (int side = -1; side <= 1; side += 2) {
            PartDefinition shoulder = wings.addOrReplaceChild(side < 0 ? "port_wing" : "starboard_wing",
                    CubeListBuilder.create(), PartPose.offset(side * 3.5F, 3.4F, 5.8F));
            addLightBlade(shoulder, "upper", side, 4, 9, 36, 0F, 0F, 46F, -15F);
            addLightBlade(shoulder, "middle", side, 32, 8, 32, 1F, 1F, 82F, -22F);
            addLightBlade(shoulder, "lower", side, 60, 6, 26, 2F, 2F, 116F, -29F);
        }
    }

    private static void addLightBlade(PartDefinition shoulder, String name, int side, int u, int width,
                                      int length, float y, float z, float spread, float sweep) {
        shoulder.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, 160).mirror(side < 0)
                        .addBox(-width / 2F, -length, -0.5F, width, length, 1),
                PartPose.offsetAndRotation(0F, y, z, sweep * Mth.DEG_TO_RAD,
                        side * 12F * Mth.DEG_TO_RAD, side * spread * Mth.DEG_TO_RAD));
    }

    private static void addPilot(PartDefinition part) {
        PartDefinition head = part.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(219, 117).addBox(-2F, -1F, -2F, 4F, 4F, 4F),
                PartPose.offsetAndRotation(0F, -2F, 0F, -.045F, .14F, -.14F));
        addPilotHead(head);
        PartDefinition leftLongHair = part.addOrReplaceChild("left_long_hair", CubeListBuilder.create()
                .texOffs(185, 1).addBox(-2.5F, 0F, -2F, 5F, 19F, 4F),
                PartPose.offsetAndRotation(-4.8F, -6F, 4.4F, 0.2443461F, -0.122173F, 0.3839724F));
        PartDefinition turn = leftLongHair.addOrReplaceChild("turn", CubeListBuilder.create()
                .texOffs(51, 85).addBox(-2F, -0.6F, -1.5F, 4F, 12F, 3F),
                PartPose.offsetAndRotation(0F, 18F, 0F, 0.4537856F, 0F, -0.418879F));
        turn.addOrReplaceChild("taper", CubeListBuilder.create()
                .texOffs(1, 117).addBox(-1F, 0F, -1F, 2F, 8F, 2F),
                PartPose.offsetAndRotation(0F, 11F, 0F, 0.418879F, 0F, -0.5061455F));
        PartDefinition rightLongHair = part.addOrReplaceChild("right_long_hair", CubeListBuilder.create()
                .texOffs(409, 39).addBox(-2.5F, 0F, -2F, 5F, 16F, 4F),
                PartPose.offsetAndRotation(4.8F, -6F, 4.4F, 0.2443461F, 0.122173F, -0.4886922F));
        PartDefinition rightTurn = rightLongHair.addOrReplaceChild("turn", CubeListBuilder.create()
                .texOffs(51, 85).addBox(-2F, -0.6F, -1.5F, 4F, 12F, 3F),
                PartPose.offsetAndRotation(0F, 15F, 0F, 0.4537856F, 0F, 0.418879F));
        rightTurn.addOrReplaceChild("taper", CubeListBuilder.create()
                .texOffs(1, 117).addBox(-1F, 0F, -1F, 2F, 8F, 2F),
                PartPose.offsetAndRotation(0F, 11F, 0F, 0.418879F, 0F, 0.5061455F));
        PartDefinition jacket = part.addOrReplaceChild("jacket", CubeListBuilder.create()
                .texOffs(67, 85).addBox(-5F, -0.5F, -3F, 10F, 9F, 6F)
                .texOffs(11, 117).addBox(-3.5F, 7.7F, -2.3F, 7F, 5F, 5F)
                .texOffs(37, 117).addBox(-4.5F, 11F, -3F, 9F, 4F, 6F)
                .texOffs(397, 117).addBox(-14F, 1.3F, -5F, 3F, 3F, 3F)
                .texOffs(69, 117).addBox(-4.4F, 29.5F, -4F, 4F, 4F, 6F)
                .texOffs(397, 117).addBox(11.5F, 5.5F, -3.6F, 3F, 3F, 3F)
                .texOffs(69, 117).addBox(5F, 29.5F, -6.4F, 4F, 4F, 6F)
                .texOffs(469, 117).addBox(-1F, 1.2F, -4F, 2F, 3F, 1F),
                PartPose.offset(0F, 1F, 0F));
        addPilotJacket(jacket);
    }

    private static void addCanister(PartDefinition part) {
        part.addOrReplaceChild("shell", CubeListBuilder.create()
                .texOffs(53, 1).addBox(-7F, -22F, -5.5F, 14F, 22F, 11F)
                .texOffs(1, 1).addBox(-5.5F, -22F, -7.1F, 11F, 22F, 14F)
                .texOffs(191, 117).addBox(-5.5F, -20.5F, -7.4F, 1F, 7F, 2F)
                .texOffs(121, 85).addBox(-7.5F, -23.3F, -6.5F, 7F, 2F, 13F)
                .texOffs(91, 117).addBox(-6.5F, -24F, -4F, 5F, 2F, 8F)
                .texOffs(191, 117).addBox(4.5F, -20.5F, -7.4F, 1F, 7F, 2F)
                .texOffs(121, 85).addBox(0.5F, -23.3F, -6.5F, 7F, 2F, 13F)
                .texOffs(91, 117).addBox(1.5F, -24F, -4F, 5F, 2F, 8F)
                .texOffs(419, 63).addBox(-7.5F, -1.8F, -6.5F, 15F, 3F, 13F)
                .texOffs(1, 102).addBox(-6F, 0.6F, -5.5F, 12F, 2F, 11F)
                .texOffs(273, 102).addBox(-4F, 1.6F, -3.6F, 8F, 3F, 8F),
                PartPose.offset(0F, 0F, 0F));
        part.addOrReplaceChild("port_flute", CubeListBuilder.create()
                .texOffs(127, 1).addBox(-2F, -10.5F, -1.5F, 4F, 21F, 3F),
                PartPose.offsetAndRotation(-5.8F, -11F, -5.65F, 0F, -0.6283185F, 0F));
        part.addOrReplaceChild("starboard_flute", CubeListBuilder.create()
                .texOffs(127, 1).addBox(-2F, -10.5F, -1.5F, 4F, 21F, 3F),
                PartPose.offsetAndRotation(5.8F, -11F, -5.65F, 0F, 0.6283185F, 0F));
    }

    private static void addSpire(PartDefinition part) {
        part.addOrReplaceChild("shell", CubeListBuilder.create()
                .texOffs(119, 117).addBox(-1.5F, -6.7F, -1.5F, 3F, 7F, 3F)
                .texOffs(337, 117).addBox(-1F, -10.7F, -1F, 2F, 5F, 2F)
                .texOffs(477, 117).addBox(-0.5F, -12.9F, -0.5F, 1F, 3F, 1F),
                PartPose.offset(0F, 0F, 0F));
        part.addOrReplaceChild("fin_l", CubeListBuilder.create()
                .texOffs(419, 117).addBox(-0.5F, -0.6F, -1F, 1F, 4F, 2F),
                PartPose.offsetAndRotation(-1F, -5.4F, 0F, 0F, 0F, 0.296706F));
        part.addOrReplaceChild("fin_r", CubeListBuilder.create()
                .texOffs(419, 117).addBox(-0.5F, -0.6F, -1F, 1F, 4F, 2F),
                PartPose.offsetAndRotation(1F, -5.4F, 0F, 0F, 0F, -0.296706F));
    }

    private static void addOverheadRack(PartDefinition hull) {
        final int segments = 32;
        final float radius = 25F;
        PartDefinition rack = hull.addOrReplaceChild("rack", CubeListBuilder.create(), PartPose.offset(0, -30, -17));
        float length = 2F * (radius + 2F) * (float) Math.tan(Math.PI / segments);
        for (int i = 0; i < segments; i++) {
            float angle = Mth.TWO_PI * i / segments;
            rack.addOrReplaceChild("rim_" + i, CubeListBuilder.create().texOffs(116, 220)
                            .addBox(-length / 2F, -1.8F, -2F, length, 3.6F, 4F),
                    PartPose.offsetAndRotation(radius * Mth.sin(angle), 0, radius * Mth.cos(angle), 0, angle, 0));
        }
        for (int i = 0; i < 4; i++) {
            float angle = (i + .35F) * Mth.HALF_PI;
            float x = Mth.sin(angle);
            float z = Mth.cos(angle);
            PartDefinition mount = rack.addOrReplaceChild("mount_" + i, CubeListBuilder.create()
                            .texOffs(307, 85).addBox(-3F, -3F, -3F, 6F, 6F, 6F),
                    PartPose.offsetAndRotation(radius * x, 0, radius * z, 0, angle, 0));
            PartDefinition pod = mount.addOrReplaceChild("canister", CubeListBuilder.create(),
                    PartPose.offsetAndRotation(0, -4, 0, -.12F, 0, 0));
            addCanister(pod);
            if (i == 0 || i == 2) {
                addSpire(pod.addOrReplaceChild("spire", CubeListBuilder.create(), PartPose.offset(-4, -23, 0)));
            }
            Vector3f start = new Vector3f(radius * x, -30F, -17 + radius * z);
            Vector3f socket = new Vector3f(x * 7.8F, 27.3F, -19F + z * 6.2F);
            addCable(hull, i, start, socket, x, z);
        }
    }

    private static void addCable(PartDefinition hull, int index, Vector3f start, Vector3f socket, float x, float z) {
        PartDefinition cable = hull.addOrReplaceChild("cable_" + index, CubeListBuilder.create(), PartPose.ZERO);
        Vector3f previous = start;
        for (int step = 1; step <= 10; step++) {
            float t = step / 10F;
            float bend = Mth.sin(t * Mth.PI);
            Vector3f next = start.lerp(socket, t, new Vector3f()).add(5.5F * x * bend, 8F * bend, 5.5F * z * bend);
            Vector3f delta = next.sub(previous, new Vector3f());
            float horizontal = (float) Math.hypot(delta.x, delta.y);
            cable.addOrReplaceChild("strand_" + step, CubeListBuilder.create().texOffs(145, 220)
                            .addBox(-.68F, -.14F, -.68F, 1.36F, delta.length() + .28F, 1.36F),
                    PartPose.offsetAndRotation(previous.x, previous.y, previous.z,
                            (float) Math.atan2(delta.z, horizontal), 0, (float) Math.atan2(-delta.x, delta.y)));
            previous = next;
        }
        cable.addOrReplaceChild("ferrule", CubeListBuilder.create().texOffs(163, 220)
                        .addBox(-1.4F, -1.6F, -1.4F, 2.8F, 3.2F, 2.8F),
                PartPose.offset(socket.x, socket.y, socket.z));
    }

    private static void addScene(PartDefinition part) {
        addOverheadRack(part);
        PartDefinition pilot = part.addOrReplaceChild("pilot", CubeListBuilder.create(), PILOT_POSE);
        addPilot(pilot);
        // 上翘的尾端用叠甲接回水平尾身，前端顶面同时支承双脚和四个缆座。
        PartDefinition rise = part.addOrReplaceChild("upright_tail", CubeListBuilder.create()
                        .texOffs(184, 220).addBox(-8F, -13F, -6F, 16F, 13F, 12F)
                        .texOffs(250, 223).addBox(-9F, -9F, -7F, 18F, 3F, 14F),
                PartPose.offsetAndRotation(0F, 36F, -16.2F, .29F, 0F, 0F));
        rise.addOrReplaceChild("ankle", CubeListBuilder.create().texOffs(320, 234)
                        .addBox(-7.5F, -5F, -6F, 15F, 7F, 12F),
                PartPose.offset(0F, -8F, 0F));
        PartDefinition prow = part.addOrReplaceChild("prow", CubeListBuilder.create()
                .texOffs(429, 39).addBox(-9F, -2F, -7F, 18F, 6F, 14F)
                .texOffs(175, 85).addBox(-7F, 2F, -5F, 14F, 3F, 12F)
                .texOffs(385, 233).addBox(-9F, -3F, -6F, 18F, 1F, 12F),
                PartPose.offset(0F, 24.5F, -20.5F));
        prow.addOrReplaceChild("port_armor", CubeListBuilder.create()
                .texOffs(477, 63).addBox(-3F, -3F, -5F, 6F, 6F, 10F)
                .texOffs(35, 129).addBox(-1.5F, -1.5F, -5.4F, 3F, 1F, 1F)
                .texOffs(61, 102).addBox(-1.85F, -1.2F, -14F, 1F, 1F, 12F)
                .texOffs(61, 102).addBox(0.85F, -1.2F, -14F, 1F, 1F, 12F),
                PartPose.offsetAndRotation(-9F, -1F, 0F, -0.1570796F, -0.122173F, -0.2443461F));
        prow.addOrReplaceChild("starboard_armor", CubeListBuilder.create()
                .texOffs(477, 63).addBox(-3F, -3F, -5F, 6F, 6F, 10F)
                .texOffs(35, 129).addBox(-1.5F, -1.5F, -5.4F, 3F, 1F, 1F)
                .texOffs(61, 102).addBox(-1.85F, -1.2F, -14F, 1F, 1F, 12F)
                .texOffs(61, 102).addBox(0.85F, -1.2F, -14F, 1F, 1F, 12F),
                PartPose.offsetAndRotation(9F, -1F, 0F, -0.1570796F, 0.122173F, 0.2443461F));
        PartDefinition tailBase = part.addOrReplaceChild("tail_base", CubeListBuilder.create(),
                PartPose.offset(0F, 32F, -16F));
        addSceneTailBase(tailBase);
    }

    private static void addPilotHead(PartDefinition part) {
        part.addOrReplaceChild("left_fringe", CubeListBuilder.create()
                .texOffs(133, 117).addBox(-1.5F, -.6F, -.8F, 3F, 5F, 2F),
                PartPose.offsetAndRotation(-4.25F, -10.9F, -4.85F, .04F, -.05F, .31F));
        part.addOrReplaceChild("left_cheek_lock", CubeListBuilder.create()
                .texOffs(401, 63).addBox(-1.5F, -1F, -2.5F, 3F, 11F, 5F)
                .texOffs(317, 117).addBox(-1F, 9F, -1.5F, 2F, 4F, 3F),
                PartPose.offsetAndRotation(-5.5F, -8F, -1.6F, 0.1047198F, -0.1396263F, 0.1745329F));
        part.addOrReplaceChild("left_headpiece", CubeListBuilder.create()
                .texOffs(493, 102).addBox(-1F, 0.2282704F, -1.5F, 2F, 7F, 3F)
                .texOffs(463, 117).addBox(-0.5F, 1F, -1.9F, 1F, 3F, 1F),
                PartPose.offsetAndRotation(-5.6F, -6F, -0.2F, 0.1616354F, 0F, 2.3177519F));
        part.addOrReplaceChild("left_headpiece_tip", CubeListBuilder.create()
                .texOffs(329, 117).addBox(-0.5F, -0.0352485F, -1F, 1F, 5F, 2F),
                PartPose.offsetAndRotation(-10.5F, -10.6F, 0.8F, 0.1424838F, 0F, 2.3417028F));
        part.addOrReplaceChild("right_fringe", CubeListBuilder.create()
                .texOffs(237, 117).addBox(-1.5F, -.5F, -.8F, 3F, 5F, 2F),
                PartPose.offsetAndRotation(3.25F, -10.95F, -4.9F, .03F, .035F, -.55F));
        part.addOrReplaceChild("right_cheek_lock", CubeListBuilder.create()
                .texOffs(401, 63).addBox(-1.5F, -1F, -2.5F, 3F, 11F, 5F)
                .texOffs(317, 117).addBox(-1F, 9F, -1.5F, 2F, 4F, 3F),
                PartPose.offsetAndRotation(5.5F, -8F, -1.6F, 0.1047198F, 0.1396263F, -0.1745329F));
        part.addOrReplaceChild("right_headpiece", CubeListBuilder.create()
                .texOffs(493, 102).addBox(-1F, 0.2282704F, -1.5F, 2F, 7F, 3F)
                .texOffs(463, 117).addBox(-0.5F, 1F, -1.9F, 1F, 3F, 1F),
                PartPose.offsetAndRotation(5.6F, -6F, -0.2F, 0.1616354F, 0F, -2.3177519F));
        part.addOrReplaceChild("right_headpiece_tip", CubeListBuilder.create()
                .texOffs(329, 117).addBox(-0.5F, -0.0352485F, -1F, 1F, 5F, 2F),
                PartPose.offsetAndRotation(10.5F, -10.6F, 0.8F, 0.1424838F, 0F, -2.3417028F));
    }

    private static void addPilotJacket(PartDefinition part) {
        part.addOrReplaceChild("left_lapel", CubeListBuilder.create()
                .texOffs(147, 117).addBox(-1.5F, -0.3F, -1.5F, 3F, 6F, 3F),
                PartPose.offsetAndRotation(-3F, 0F, -2.4F, -0.1396263F, -0.1047198F, -0.3141593F));
        part.addOrReplaceChild("left_coat_tail", CubeListBuilder.create()
                .texOffs(233, 102).addBox(-2F, -0.5F, -1.5F, 4F, 9F, 3F),
                PartPose.offsetAndRotation(-3.6F, 10.5F, 1.5F, 0.3665191F, -0.2094395F, 0.3665191F));
        part.addOrReplaceChild("left_upper_arm", CubeListBuilder.create()
                .texOffs(161, 117).addBox(-1.5F, 0.0734218F, -2F, 3F, 5F, 4F),
                PartPose.offsetAndRotation(-4.8F, 1F, 0F, -0.0973004F, 0F, 0.6747409F));
        part.addOrReplaceChild("left_forearm", CubeListBuilder.create()
                .texOffs(177, 117).addBox(-1.5F, -0.0806679F, -1.5F, 3F, 6F, 3F),
                PartPose.offsetAndRotation(-8F, 5F, -0.5F, -0.5396271F, 0F, 2.0255156F));
        part.addOrReplaceChild("left_thigh", CubeListBuilder.create()
                .texOffs(101, 85).addBox(-2F, -0.1137949F, -2.5F, 4F, 10F, 5F),
                PartPose.offsetAndRotation(-2.5F, 14F, 0F, -0.3662869F, 0F, 0.1651487F));
        part.addOrReplaceChild("left_stocking", CubeListBuilder.create()
                .texOffs(463, 85).addBox(-1.5F, 0.1652974F, -2F, 3F, 9F, 4F),
                PartPose.offsetAndRotation(-4F, 23F, -3.5F, 0.3845155F, 0F, -0.1860582F));
        part.addOrReplaceChild("right_lapel", CubeListBuilder.create()
                .texOffs(147, 117).addBox(-1.5F, -0.3F, -1.5F, 3F, 6F, 3F),
                PartPose.offsetAndRotation(3F, 0F, -2.4F, -0.1396263F, 0.1047198F, 0.3141593F));
        part.addOrReplaceChild("right_coat_tail", CubeListBuilder.create()
                .texOffs(233, 102).addBox(-2F, -0.5F, -1.5F, 4F, 9F, 3F),
                PartPose.offsetAndRotation(3.6F, 10.5F, 1.5F, 0.3665191F, 0.2094395F, -0.3665191F));
        part.addOrReplaceChild("right_upper_arm", CubeListBuilder.create()
                .texOffs(161, 117).addBox(-1.5F, 0.0124689F, -2F, 3F, 5F, 4F),
                PartPose.offsetAndRotation(4.8F, 1F, 0F, -0.0996687F, 0F, -0.9272952F));
        part.addOrReplaceChild("right_forearm", CubeListBuilder.create()
                .texOffs(251, 117).addBox(-1.5F, 0.2018512F, -1.5F, 3F, 5F, 3F),
                PartPose.offsetAndRotation(8.8F, 4F, -0.5F, -0.3005999F, 0F, -0.9505468F));
        part.addOrReplaceChild("right_thigh", CubeListBuilder.create()
                .texOffs(287, 85).addBox(-2F, -0.0951731F, -2.5F, 4F, 9F, 5F),
                PartPose.offsetAndRotation(2.5F, 14F, 0F, 0.1595932F, 0F, -0.3399304F));
        part.addOrReplaceChild("right_stocking", CubeListBuilder.create()
                .texOffs(463, 85).addBox(-1.5F, -0.088651F, -2F, 3F, 9F, 4F),
                PartPose.offsetAndRotation(5.4F, 22.2F, 1.4F, -0.4452763F, 0F, -0.2023216F));
        part.addOrReplaceChild("tie", CubeListBuilder.create()
                .texOffs(411, 117).addBox(-1F, 0F, -0.5F, 2F, 5F, 1F),
                PartPose.offsetAndRotation(0F, 4F, -3.1F, -0.1047198F, 0F, 0.2443461F));
    }

    private record Uv(int u, int v) {}

    private static void addSceneTailBase(PartDefinition base) {
        PartDefinition middle = base.addOrReplaceChild("tail_middle", CubeListBuilder.create(), PartPose.offset(0, 0, 25));
        PartDefinition end = middle.addOrReplaceChild("tail_end", CubeListBuilder.create(), PartPose.offset(0, 0, 24));
        PartDefinition terminal = end.addOrReplaceChild("terminal", CubeListBuilder.create(), PartPose.offset(0, 0, 15));
        addRing(base, 0, 28, 10, 13, 0,
                new Uv(413, 1), new Uv(1, 39), new Uv(205, 1), new Uv(381, 117), new Uv(337, 85));
        addRing(base, 1, 30, 11, 13, 8,
                new Uv(245, 1), new Uv(319, 1), new Uv(143, 1), new Uv(381, 117), new Uv(229, 85));
        addRing(base, 2, 28, 11, 12, 17,
                new Uv(55, 39), new Uv(123, 39), new Uv(375, 1), new Uv(381, 117), new Uv(369, 85));
        addRing(middle, 3, 25, 10, 12, 0,
                new Uv(259, 39), new Uv(323, 39), new Uv(175, 39), new Uv(381, 117), new Uv(89, 102));
        addRing(middle, 4, 22, 9, 12, 8,
                new Uv(1, 63), new Uv(61, 63), new Uv(373, 39), new Uv(381, 117), new Uv(119, 102));
        addRing(middle, 5, 18, 8, 12, 16,
                new Uv(143, 63), new Uv(197, 63), new Uv(109, 63), new Uv(381, 117), new Uv(147, 102));
        addRing(end, 6, 14, 7, 11, 0,
                new Uv(283, 63), new Uv(329, 63), new Uv(241, 63), new Uv(427, 117), new Uv(419, 102));
        addRing(end, 7, 10, 5, 10, 8,
                new Uv(399, 85), new Uv(337, 85), new Uv(261, 85), new Uv(427, 117), new Uv(199, 117));
        addRing(terminal, 8, 7, 4, 10, 0,
                new Uv(173, 102), new Uv(205, 102), new Uv(437, 85), new Uv(427, 117), new Uv(199, 117));
        addRing(terminal, 9, 4, 3, 9, 7,
                new Uv(443, 102), new Uv(469, 102), new Uv(249, 102), new Uv(451, 117), new Uv(299, 117));
    }

    private static void addRing(PartDefinition joint, int index, int width, int height, int length, int z,
                                Uv belly, Uv spine, Uv flank, Uv lamp, Uv ridge) {
        int bellyWidth = Math.round(width * .75F);
        int spineWidth = Math.max(2, Math.round(width * .48F));
        int flankWidth = Math.max(2, Math.round(width * .23F));
        int ridgeWidth = Math.max(2, Math.round(width * .18F));
        int ridgeHeight = Math.max(2, Math.round(height * .44F));
        int ridgeLength = Math.max(3, length - 3);
        int lampLength = Math.max(2, (int) (length * .43F));
        PartDefinition ring = joint.addOrReplaceChild("ring_" + index, CubeListBuilder.create()
                .texOffs(belly.u(), belly.v()).addBox(-bellyWidth / 2F, .6F - (height - 1) / 2F,
                        length * .02F, bellyWidth, height - 1, length)
                .texOffs(spine.u(), spine.v()).addBox(-spineWidth / 2F, -height * .27F - (height - 1) / 2F,
                        -length * .05F, spineWidth, height - 1, length),
                PartPose.offset(0, Math.max(0, 2.4F - index * .27F), z));
        for (int side = -1; side <= 1; side += 2) {
            String name = side < 0 ? "port" : "starboard";
            ring.addOrReplaceChild(name + "_scute", CubeListBuilder.create()
                    .texOffs(flank.u(), flank.v()).addBox(-flankWidth / 2F, -height / 2F, 0, flankWidth, height, length)
                    .texOffs(lamp.u(), lamp.v()).addBox(side * (flankWidth / 2F - .55F) - 1, -1.8F,
                            length * .58F - lampLength / 2F, 2, 2, lampLength),
                    PartPose.offsetAndRotation(side * width * .34F, -height * .12F, .5F,
                            .122173F, side * .1047198F, -side * .3665191F));
            ring.addOrReplaceChild(name + "_ridge", CubeListBuilder.create()
                    .texOffs(ridge.u(), ridge.v()).addBox(-ridgeWidth / 2F, -ridgeHeight / 2F,
                            length * .22F - ridgeLength / 2F, ridgeWidth, ridgeHeight, ridgeLength),
                    PartPose.offsetAndRotation(side * spineWidth * .44F, -height * .55F, length * .29F,
                            .2094395F, side * .1570796F, -side * .2792527F));
        }
    }
}
