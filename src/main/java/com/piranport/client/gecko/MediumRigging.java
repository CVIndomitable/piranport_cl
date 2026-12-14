package com.piranport.client.gecko;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.piranport.client.CatalogGunRenderer;
import com.piranport.client.RiggingClientState;
import com.piranport.client.RiggingSocketTransforms;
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

    private static void render1063(AbstractClientPlayer player, RiggingLoadout loadout, PoseStack poses,
                                   MultiBufferSource buffers, int light, float partial) {
        Shoulder state = SHOULDERS.computeIfAbsent(player, p -> new Shoulder());
        var chosen = loadout.mounts().isEmpty() ? null : loadout.mounts().getFirst();
        for (var mount : loadout.mounts()) {
            if (mount.sourceSlot() == loadout.selectedSlot()) {
                chosen = mount;
                break;
            }
            if (mount.sourceSlot() == state.slot) chosen = mount;
        }
        state.slot = chosen == null ? -1 : chosen.sourceSlot();
        boolean raised = state.slot >= 0 && state.slot == loadout.selectedSlot();
        float now = player.tickCount + partial;
        float dt = state.time < 0 ? 0 : Math.max(0, now - state.time);
        state.time = now;
        state.progress = Math.clamp(state.progress + (raised ? dt : -dt) / 6f, 0f, 1f);
        float t = state.progress * state.progress * (3 - 2 * state.progress);
        var small = SMALL_INSTANCES.computeIfAbsent(player, p -> new RiggingAnimatable(SMALL));
        SMALL_RENDERER.setShoulderProgress(t);
        poses.pushPose();
        SMALL_RENDERER.render(poses, small, buffers, null, null, light, partial);
        poses.popPose();
        if (chosen == null) return;
        poses.pushPose();
        boolean previous = RiggingRenderContext.isRiggingPass();
        try {
            RiggingSocketTransforms.apply1063Mount(poses, t, CatalogGunRenderer.mountedBaseOffset(chosen.stack()));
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
            render1063(player, loadout, poses, buffers, light, partial);
            return;
        }
        SHOULDERS.remove(player);
        var instance = INSTANCES.computeIfAbsent(player, p -> new RiggingAnimatable(MODEL));
        for (int i = 0; i < 2; i++) {
            poses.pushPose();
            boolean previous = RiggingRenderContext.isRiggingPass();
            try {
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
                var stack = loadout.mounts().get(i).stack();
                RiggingRenderContext.setRiggingPass(true);
                RiggingSocketTransforms.applyPinghaiMount(poses, i == 0, CatalogGunRenderer.mountedBaseOffset(stack));
                Minecraft.getInstance().getItemRenderer().renderStatic(stack,
                        ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, poses, buffers,
                        player.level(), player.getId());
            } finally {
                RiggingRenderContext.setRiggingPass(previous);
                poses.popPose();
            }
        }
    }
}
