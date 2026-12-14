package com.piranport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.piranport.config.ModEquipmentConfig;
import com.piranport.rigging.RiggingGeometry;
import com.piranport.rigging.RiggingSocket;
import net.minecraft.client.model.PlayerModel;
import software.bernie.geckolib.util.RenderUtil;

/** 舰体、支架和武器共用的挂载参考系；模型单位为 1/16 格。 */
public final class RiggingSocketTransforms {
    private RiggingSocketTransforms() {}

    public static void applyBase(PoseStack poseStack, PlayerModel<?> parentModel,
                                 RiggingSocket socket, float launchPose) {
        switch (socket) {
            case LEG_LEFT -> parentModel.leftLeg.translateAndRotate(poseStack);
            case LEG_RIGHT -> parentModel.rightLeg.translateAndRotate(poseStack);
            default -> applyHullBase(poseStack, parentModel, launchPose);
        }
    }

    public static void applyHullBase(PoseStack poseStack, PlayerModel<?> parentModel,
                                     float launchPose) {
        parentModel.body.translateAndRotate(poseStack);
        poseStack.translate(0.0, RiggingGeometry.HULL_DOWN + launchPose * 0.035,
                RiggingGeometry.HULL_BACK - launchPose * 0.035);
        poseStack.mulPose(Axis.XP.rotationDegrees(-3.0f * launchPose));
    }

    // small_1063.geo.json 中 mount_1063 的静止骨骼中心，已换入 GeckoLib 的坐标系。
    private static final double BACK_X = -7.23207, BACK_Y = -1.01371, BACK_Z = 8.897296;
    private static final float BACK_ROLL = 42, BACK_PITCH = -10;

    private static void apply1063Frame(PoseStack poses, float t) {
        // 斜座绕开头侧，再落到右肩。局部 +Z 是面板外侧，+Y 是挂件前方。
        double arc = Math.sin(Math.PI * t);
        poses.translate((BACK_X * (1 - t) - 9.5 * t - 2.5 * arc) / 16,
                (BACK_Y * (1 - t) + 2.75 * t + 3 * arc) / 16, BACK_Z * (1 - t) / 16);
        poses.mulPose(Axis.ZP.rotationDegrees(BACK_ROLL * (1 - t)));
        poses.mulPose(Axis.XP.rotationDegrees(BACK_PITCH * (1 - t) - 90 * t));
    }

    /** 资源自带背负姿势；先消去静止变换，再与挂件共用当前帧。 */
    public static void apply1063BoneMotion(PoseStack poses, float t) {
        if (t == 0) return;
        apply1063Frame(poses, t);
        poses.mulPose(Axis.XP.rotationDegrees(-BACK_PITCH));
        poses.mulPose(Axis.ZP.rotationDegrees(-BACK_ROLL));
        poses.translate(-BACK_X / 16, -BACK_Y / 16, -BACK_Z / 16);
    }

    public static void apply1063Mount(PoseStack poses, float t, float baseOffset) {
        apply1063Frame(poses, t);
        // 外板中心 3.25，厚 1。压入 0.01 像素避免共面，抵消父层镜像但保留 FIXED 朝向。
        poses.translate(0, 0, 3.74 / 16);
        poses.mulPose(Axis.XP.rotationDegrees(90));
        poses.scale(-.42f, .42f, .42f);
        poses.translate(0, baseOffset, 0);
    }

    /** 平海 1061：在舷板动画之后，把物品底面放在侧台外表面。 */
    public static void applyPinghaiMount(PoseStack poses, boolean port, float baseOffset) {
        int side = port ? 1 : -1;
        poses.translate(side * 12.85 / 16, (port ? -2.92 : -2.47) / 16, -5.44 / 16);
        poses.mulPose(Axis.ZP.rotationDegrees(port ? -5 : -15));
        poses.mulPose(Axis.YP.rotationDegrees(port ? 33 : 11));
        poses.mulPose(Axis.XP.rotationDegrees(port ? 39 : 46));
        // 侧台外缘距轴心 2.36 像素，略压入以免共面闪烁。
        poses.translate(side * 2.35 / 16, 3.73 / 16, 0.25 / 16);
        // FIXED 把模型前方变为 -Z；沿舷板长轴 -Y 放置，模型上方朝舷外。
        poses.mulPose(Axis.XP.rotationDegrees(-90));
        poses.mulPose(Axis.ZP.rotationDegrees(-side * 90));
        // 抵消舰体父层的 Y 镜像，恢复物品面绕序与光照法线的一致性。
        poses.scale(-.36f, .36f, .36f);
        poses.translate(0, baseOffset, 0);
    }

    // 舰体的骨骼动画不再额外移动挂架；统一在外层采样同一时钟，避免各控制器起播相位不同。
    public static void applyThirdPersonBreathing(PoseStack poseStack, RiggingSocket socket) {
        poseStack.translate(0.0, -breathingOffset(RenderUtil.getCurrentTick()), 0.0);
    }

    public static void applyFirstPersonBreathing(PoseStack poseStack, RiggingSocket socket) {
        poseStack.translate(0.0, breathingOffset(RenderUtil.getCurrentTick()), 0.0);
    }

    public static float breathingOffset(double ticks) {
        double period = ModEquipmentConfig.RIGGING_BREATH_PERIOD_TICKS.get();
        float phase = (float) (((ticks % period) + period) % period / period * 4);
        float rise = ModEquipmentConfig.RIGGING_BREATH_RISE.get().floatValue();
        float fall = ModEquipmentConfig.RIGGING_BREATH_FALL.get().floatValue();
        float modelUnits;
        if (phase <= 1) {
            modelUnits = rise * phase;
        } else if (phase <= 2) {
            modelUnits = rise * (2 - phase);
        } else if (phase <= 3) {
            modelUnits = -fall * (phase - 2);
        } else {
            modelUnits = -fall * (4 - phase);
        }
        return modelUnits / 16.0f;
    }

    /** +Y 朝上；正俯仰表示甲板前端抬高。两个视角的前向 Z 符号相反。 */
    public static void applyDeckPose(PoseStack poseStack, float pitch, boolean firstPerson) {
        poseStack.translate(-RiggingDeckPose.HINGE_X / 16.0f, RiggingDeckPose.HINGE_Y / 16.0f, 0.0);
        poseStack.mulPose(Axis.XP.rotationDegrees(firstPerson ? -pitch : pitch));
        poseStack.translate(RiggingDeckPose.HINGE_X / 16.0f, -RiggingDeckPose.HINGE_Y / 16.0f, 0.0);
    }

    /** FIXED 绕 Y 旋转 180°，所以补偿底面中心时 X、Z 的符号与 Y 相反。 */
    public record MountOffset(float x, float y, float z) {
        public static final MountOffset CENTER = new MountOffset(0, 0, 0);
        public static final MountOffset BOTTOM = new MountOffset(0, .5f, 0);

        public static MountOffset fromBase(float x, float y, float z) {
            return new MountOffset(x - .5f, .5f - y, z - .5f);
        }

        public MountOffset scaled(float scale) {
            return scale == 1 ? this : new MountOffset(x * scale, y * scale, z * scale);
        }
    }

    /** 通用物品挂点共用同一底面；第一人称 Y 朝上、Z 朝前，第三人称两轴相反。 */
    public static void applyGeneralItem(PoseStack poses, MountPose pose, boolean firstPerson, MountOffset offset) {
        if (firstPerson) {
            poses.translate(pose.x() / 16, -pose.y() / 16, pose.z() / 16);
            poses.mulPose(Axis.YP.rotationDegrees(pose.yaw()));
            poses.mulPose(Axis.XP.rotationDegrees(-pose.pitch()));
            poses.mulPose(Axis.ZP.rotationDegrees(-pose.roll()));
        } else {
            applyMountFrame(poses, pose);
            poses.mulPose(Axis.XP.rotationDegrees(180));
        }
        poses.scale(pose.scale(), pose.scale(), pose.scale());
        // 通用挂点已按底面 y=0 预留半格。图标、背挂和甲板不做二次补偿。
        poses.translate(offset.x(), offset.y() - .5f, offset.z());
    }

    /** 吹雪改：沿原稿腰架向外展开，底面朝向腰架。纯旋转保留面绕序和法线。 */
    public static void applyFubukiMount(PoseStack poses, boolean left, MountOffset offset) {
        int side = left ? 1 : -1;
        // 斜面靠在腰架外角 (±9.05, 5.4)，略嵌入以免悬空。
        poses.translate(side * 9.55 / 16, 11.45 / 16, 4.95 / 16);
        poses.mulPose(Axis.YP.rotationDegrees(-57 * side));
        poses.mulPose(Axis.XP.rotationDegrees(6));
        poses.mulPose(Axis.ZP.rotationDegrees(-90 * side));
        poses.scale(.42f, .42f, .42f);
        poses.translate(offset.x(), offset.y(), offset.z());
    }

    public static void applyMountOffset(PoseStack poseStack, MountPose pose) {
        poseStack.translate(pose.x() / 16.0f, pose.y() / 16.0f, pose.z() / 16.0f);
    }

    public static void applyMountRotations(PoseStack poseStack, MountPose pose) {
        poseStack.mulPose(Axis.YP.rotationDegrees(pose.yaw()));
        poseStack.mulPose(Axis.XP.rotationDegrees(pose.pitch()));
        poseStack.mulPose(Axis.ZP.rotationDegrees(pose.roll()));
    }

    public static void applyMountFrame(PoseStack poseStack, MountPose pose) {
        applyMountOffset(poseStack, pose);
        applyMountRotations(poseStack, pose);
    }

    /** X 朝左、Y 朝下；第一人称取正 Z 为前，第三人称取负 Z 为前。 */
    public static MountPose mountPose(RiggingSocket socket, boolean firstPerson) {
        float forward = firstPerson ? 1.0f : -1.0f;
        return switch (socket) {
            // 旧腿挂点仅保留网络序号兼容，新快照分配 WAIST_*。
            case LEG_LEFT -> new MountPose(2.6f, 6.0f, 0.0f, 90.0f, 0.0f, 90.0f, 0.40f);
            case LEG_RIGHT -> new MountPose(-2.6f, 6.0f, 0.0f, -90.0f, 0.0f, -90.0f, 0.40f);
            // 底座补偿为 8 × scale；平台顶面 y=1.8，故挂点 y=1.8-3.36。
            case SIDE_LEFT_1, SIDE_LEFT_2, SIDE_RIGHT_1, SIDE_RIGHT_2 -> {
                var mount = RiggingGeometry.sideMount(socket);
                yield new MountPose(mount.left(), RiggingGeometry.SideMount.DOWN, mount.forward() * forward,
                        180.0f, 0.0f, 0.0f, RiggingGeometry.SIDE_ITEM_SCALE);
            }
            case BACK_1 -> new MountPose(2.2f, -0.84f, 3.4f, 90.0f, 0.0f, 0.0f, 0.38f);
            case BACK_2 -> new MountPose(-2.2f, -0.84f, 3.4f, -90.0f, 0.0f, 0.0f, 0.38f);
            case DECK_1, DECK_2 -> new MountPose(RiggingDeckPose.CENTER_X, 0.4f,
                    RiggingDeckPose.aircraftZ(socket, firstPerson), 0.0f, -90.0f, 0.0f, 0.34f);
            // 腰架横梁中心 z=0.5，外侧 x=±8；半格预留沿侧向移动。
            case WAIST_LEFT -> new MountPose(10.88f, 9.0f, 0.5f, 180.0f, 0.0f, -90.0f, 0.36f);
            case WAIST_RIGHT -> new MountPose(-10.88f, 9.0f, 0.5f, 180.0f, 0.0f, 90.0f, 0.36f);
        };
    }

    public record MountPose(float x, float y, float z, float yaw, float pitch, float roll, float scale) {}
}
