package com.piranport.client.gecko;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.piranport.client.RiggingClientState;
import com.piranport.entity.TorpedoEntity;
import com.piranport.rigging.RiggingLoadout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.GeckoLibCache;

import java.util.Set;
import java.util.WeakHashMap;

public final class MediumRigging {
    private static final RiggingHullModelDef MODEL = RiggingHullModelRegistry.MEDIUM;
    private static final RiggingObjectRenderer RENDERER = new RiggingObjectRenderer(MODEL);
    private static final WeakHashMap<AbstractClientPlayer, RiggingAnimatable> INSTANCES = new WeakHashMap<>();
    private static final WeakHashMap<AbstractClientPlayer, Integer> START = new WeakHashMap<>();
    private static final Set<String> RIGHT_ONLY = Set.of("frame", "bridge", "mast", "tails", "port");

    private MediumRigging() {}

    public static boolean active(RiggingLoadout loadout) {
        return loadout.hullProfile() == RiggingLoadout.HULL_MEDIUM_1061
                && GeckoLibCache.getBakedModels().containsKey(MODEL.geoModel());
    }

    // 只改短暂的显示偏移，不移动实体或碰撞箱。
    public static Vec3 departure(TorpedoEntity entity, float partial) {
        if (entity.tickCount >= 7 || !(entity.getOwner() instanceof AbstractClientPlayer player)
                || !RiggingClientState.isRenderedAsTransformed(player)
                || !active(RiggingClientState.resolveLoadout(player))) return Vec3.ZERO;
        START.merge(player, player.tickCount - entity.tickCount, Math::max);
        float age = entity.tickCount + partial;
        double blend = Math.clamp((age - 2) / 5, 0f, 1f);
        Vec3 origin = player.getPosition(partial).add(new Vec3(-.81, 1.06, .46)
                .yRot((float) Math.toRadians(-player.yBodyRot)));
        return origin.subtract(entity.getPosition(partial)).scale(1 - blend * blend * (3 - 2 * blend));
    }

    public static void render(AbstractClientPlayer player, RiggingLoadout loadout, PoseStack poses,
                              MultiBufferSource buffers, int light, float partial) {
        float age = player.tickCount - START.getOrDefault(player, -100) + partial;
        float weight = Math.clamp(Math.min(age / 2, (12 - age) / 7), 0f, 1f);
        var instance = INSTANCES.computeIfAbsent(player, p -> new RiggingAnimatable(MODEL));
        for (int i = 0; i < 2; i++) {
            poses.pushPose();
            boolean previous = RiggingRenderContext.isRiggingPass();
            try {
                int side = i == 0 ? 1 : -1;
                if (i == 1) {
                    poses.translate(-12.85 / 16, -2.47 / 16, -5.44 / 16);
                    poses.mulPose(Axis.XP.rotationDegrees(46 * weight * weight * (3 - 2 * weight)));
                    poses.translate(12.85 / 16, 2.47 / 16, 5.44 / 16);
                }
                RENDERER.setHiddenBoneCubes(i == 0 ? Set.of("starboard") : RIGHT_ONLY);
                poses.pushPose();
                RENDERER.render(poses, instance, buffers, null, null, light, partial);
                poses.popPose();
                if (i >= loadout.mounts().size()) continue;
                poses.translate(side * 16.5 / 16, -2.5 / 16, -5.44 / 16);
                poses.scale(.36f, .36f, .36f);
                RiggingRenderContext.setRiggingPass(true);
                Minecraft.getInstance().getItemRenderer().renderStatic(loadout.mounts().get(i).stack(),
                        ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, poses, buffers,
                        player.level(), player.getId());
            } finally {
                RiggingRenderContext.setRiggingPass(previous);
                poses.popPose();
            }
        }
    }
}
