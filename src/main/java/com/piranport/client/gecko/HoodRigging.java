package com.piranport.client.gecko;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.piranport.item.AutoCIWSItem;
import com.piranport.rigging.RiggingCategory;
import com.piranport.client.gecko.RiggingRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import com.piranport.rigging.RiggingLoadout;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import software.bernie.geckolib.cache.GeckoLibCache;
import java.util.WeakHashMap;

/** 胡德原稿为完整穿戴外观，仅替换第三人称。 */
public final class HoodRigging {
    private static final RiggingHullModelDef MODEL = RiggingHullModelRegistry.HOOD;
    private static final RiggingObjectRenderer RENDERER = new RiggingObjectRenderer(MODEL);
    private static final WeakHashMap<AbstractClientPlayer, RiggingAnimatable> INSTANCES = new WeakHashMap<>();

    private HoodRigging() {}

    public static boolean active(RiggingLoadout loadout) {
        return loadout.hullProfile() == RiggingLoadout.HULL_HOOD
                && GeckoLibCache.getBakedModels().containsKey(MODEL.geoModel());
    }

    // 对应原稿左右高位、左右低位、左右肩位。坐标已按 GeckoLib 镜像 X。
    private record Slot(float x, float y, float z, float rx, float ry, float rz,
                        float dx, float dy, float dz, float scale) {
        void apply(PoseStack poses) {
            poses.translate(x / 16, y / 16, z / 16);
            poses.mulPose(Axis.ZP.rotationDegrees(rz));
            poses.mulPose(Axis.YP.rotationDegrees(ry));
            poses.mulPose(Axis.XP.rotationDegrees(rx));
            poses.translate(dx / 16, dy / 16, dz / 16);
            poses.scale(scale, scale, scale);
        }
    }

    private static final Slot[] SLOTS = {
            new Slot(10.65f, -2.87f, -0.24f, -31f, -26f, 0f, 0f, 4.2f, 0.35f, 0.4f),
            new Slot(-10.65f, -2.87f, -0.24f, -31f, 26f, 0f, 0f, 4.2f, 0.35f, 0.4f),
            new Slot(10.65f, -2.87f, -0.24f, -31f, -26f, 0f, 0f, 1f, -8.1f, 0.4f),
            new Slot(-10.65f, -2.87f, -0.24f, -31f, 26f, 0f, 0f, 1f, -8.1f, 0.4f),
            new Slot(9f, 2.48f, 0.56f, 0f, -20f, 6f, 1.7f, 2f, 0f, 0.25f),
            new Slot(-9f, 2.48f, 0.56f, 0f, 20f, -6f, -1.7f, 2f, 0f, 0.25f)
    };

    public static void render(AbstractClientPlayer player, RiggingLoadout loadout,
                              PoseStack poses, MultiBufferSource buffers,
                              int light, float partial) {
        poses.pushPose();
        RENDERER.render(poses, INSTANCES.computeIfAbsent(player, p -> new RiggingAnimatable(MODEL)),
                buffers, null, null, light, partial);
        poses.popPose();
        int shoulder = 4;
        for (var mount : loadout.mounts()) {
            int index;
            if (mount.category() == RiggingCategory.CANNON) {
                index = switch (mount.socket()) {
                    case SIDE_LEFT_2 -> 0;
                    case SIDE_RIGHT_2 -> 1;
                    case SIDE_LEFT_1 -> 2;
                    case SIDE_RIGHT_1 -> 3;
                    default -> -1;
                };
                if (index < 0) continue;
            } else if (mount.stack().getItem() instanceof AutoCIWSItem && shoulder < SLOTS.length) {
                index = shoulder++;
            } else continue;
            poses.pushPose();
            boolean previous = RiggingRenderContext.isRiggingPass();
            try {
                SLOTS[index].apply(poses);
                // 仅翻转胡德挂件的光照法线，不改变顶点位置和面绕序。
                poses.last().normal().scale(-1f);
                RiggingRenderContext.setRiggingPass(true);
                Minecraft.getInstance().getItemRenderer().renderStatic(mount.stack(), ItemDisplayContext.FIXED,
                        light, OverlayTexture.NO_OVERLAY, poses, buffers, player.level(), player.getId());
            } finally {
                RiggingRenderContext.setRiggingPass(previous);
                poses.popPose();
            }
        }
    }
}
