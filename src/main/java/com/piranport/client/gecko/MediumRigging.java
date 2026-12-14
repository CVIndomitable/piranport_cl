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
    private static final RiggingHullModelDef SMALL = RiggingHullModelRegistry.SMALL_1063;
    private static final RiggingObjectRenderer SMALL_RENDERER = new RiggingObjectRenderer(SMALL);
    private static final WeakHashMap<AbstractClientPlayer, RiggingAnimatable> SMALL_INSTANCES = new WeakHashMap<>();
    private static final RiggingObjectRenderer RENDERER = new RiggingObjectRenderer(MODEL);
    private static final WeakHashMap<AbstractClientPlayer, RiggingAnimatable> INSTANCES = new WeakHashMap<>();
    private static final WeakHashMap<AbstractClientPlayer, Integer> START = new WeakHashMap<>();
    private static final Set<String> RIGHT_ONLY = Set.of("frame", "bridge", "mast", "tails", "port");

    private MediumRigging() {}

    private static final WeakHashMap<AbstractClientPlayer, Shoulder> SHOULDERS = new WeakHashMap<>();

    private static final class Shoulder {
        int slot = -1;
        float progress;
        float time = -1;
    }

    private static void renderShoulder(AbstractClientPlayer player, RiggingLoadout loadout, PoseStack poses,
                                       MultiBufferSource buffers, int light, float partial) {
        if (loadout.mounts().isEmpty()) return;
        Shoulder state = SHOULDERS.computeIfAbsent(player, p -> new Shoulder());
        var chosen = loadout.mounts().getFirst();
        for (var mount : loadout.mounts()) {
            if (mount.sourceSlot() == loadout.selectedSlot()) {
                chosen = mount;
                break;
            }
            if (mount.sourceSlot() == state.slot) chosen = mount;
        }
        state.slot = chosen.sourceSlot();
        boolean raised = state.slot == loadout.selectedSlot();
        float now = player.tickCount + partial;
        float dt = state.time < 0 ? 0 : Math.max(0, now - state.time);
        state.time = now;
        state.progress = Math.clamp(state.progress + (raised ? dt : -dt) / 6f, 0f, 1f);
        float t = state.progress * state.progress * (3 - 2 * state.progress);
        poses.pushPose();
        boolean previous = RiggingRenderContext.isRiggingPass();
        try {
            poses.translate(-7.5 / 16, (1 + 4 * t + 3 * Math.sin(Math.PI * t)) / 16, (5 - 11 * t) / 16);
            poses.mulPose(Axis.XP.rotationDegrees(90 * (1 - t)));
            poses.scale(.42f, .42f, .42f);
            RiggingRenderContext.setRiggingPass(true);
            Minecraft.getInstance().getItemRenderer().renderStatic(chosen.stack(), ItemDisplayContext.FIXED,
                    light, OverlayTexture.NO_OVERLAY, poses, buffers, player.level(), player.getId());
        } finally {
            RiggingRenderContext.setRiggingPass(previous);
            poses.popPose();
        }
    }

    public static boolean active(RiggingLoadout loadout) {
        if (loadout.hullProfile() == RiggingLoadout.HULL_SMALL_1063) {
            return GeckoLibCache.getBakedModels().containsKey(SMALL.geoModel());
        }
        return loadout.hullProfile() == RiggingLoadout.HULL_MEDIUM_1061
                && GeckoLibCache.getBakedModels().containsKey(MODEL.geoModel());
    }

    // 只改短暂的显示偏移，不移动实体或碰撞箱。
    public static Vec3 departure(TorpedoEntity entity, float partial) {
        if (entity.tickCount >= 7 || !(entity.getOwner() instanceof AbstractClientPlayer player)
                || !RiggingClientState.isRenderedAsTransformed(player)
                || RiggingClientState.resolveLoadout(player).hullProfile() != RiggingLoadout.HULL_MEDIUM_1061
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
        if (loadout.hullProfile() == RiggingLoadout.HULL_SMALL_1063) {
            var small = SMALL_INSTANCES.computeIfAbsent(player, p -> new RiggingAnimatable(SMALL));
            poses.pushPose();
            SMALL_RENDERER.render(poses, small, buffers, null, null, light, partial);
            poses.popPose();
            renderShoulder(player, loadout, poses, buffers, light, partial);
            return;
        }
        SHOULDERS.remove(player);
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
                // 平海两侧倾角不同，挂点沿用原方罩相对舷板轴心的偏移。
                poses.translate(side * 12.85 / 16, (i == 0 ? -2.92 : -2.47) / 16, -5.44 / 16);
                poses.mulPose(Axis.ZP.rotationDegrees(i == 0 ? -5 : -15));
                poses.mulPose(Axis.YP.rotationDegrees(i == 0 ? 33 : 11));
                poses.mulPose(Axis.XP.rotationDegrees(i == 0 ? 39 : 46));
                poses.translate(side * 3.0 / 16, 3.75 / 16, 0.07 / 16);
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
