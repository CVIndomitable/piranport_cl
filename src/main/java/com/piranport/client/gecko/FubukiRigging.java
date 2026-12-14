package com.piranport.client.gecko;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.piranport.client.CatalogGunRenderer;
import com.piranport.client.RiggingSocketTransforms;
import com.piranport.rigging.RiggingCategory;
import com.piranport.rigging.RiggingLoadout;
import com.piranport.rigging.RiggingSocket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import software.bernie.geckolib.cache.GeckoLibCache;

import java.util.Set;
import java.util.WeakHashMap;

public final class FubukiRigging {
    private static final RiggingHullModelDef MODEL = RiggingHullModelRegistry.FUBUKI;
    private static final RiggingObjectRenderer RENDERER = new RiggingObjectRenderer(MODEL);
    private static final WeakHashMap<AbstractClientPlayer, RiggingAnimatable> INSTANCES = new WeakHashMap<>();
    private static final Set<String> BODY = Set.of("part_2", "part_4", "part_5", "part_6");

    private FubukiRigging() {}

    public static boolean active(RiggingLoadout loadout) {
        return loadout.hullProfile() == RiggingLoadout.HULL_FUBUKI
                && GeckoLibCache.getBakedModels().containsKey(MODEL.geoModel());
    }

    public static void render(AbstractClientPlayer player, PlayerModel<AbstractClientPlayer> model,
                              RiggingLoadout loadout, PoseStack poses, MultiBufferSource buffers,
                              int light, float partial) {
        var instance = INSTANCES.computeIfAbsent(player, p -> new RiggingAnimatable(MODEL));
        // 头饰跟随转头，围巾与腰架跟随身体；不复制人台的固定姿势。
        for (int i = 0; i < 2; i++) {
            poses.pushPose();
            (i == 0 ? model.head : model.body).translateAndRotate(poses);
            poses.scale(1, -1, 1);
            RENDERER.setHiddenBoneCubes(i == 0 ? BODY : Set.of("part_1"));
            RENDERER.render(poses, instance, buffers, null, null, light, partial);
            poses.popPose();
        }
        var mc = Minecraft.getInstance();
        for (var mount : loadout.mounts()) {
            poses.pushPose();
            boolean previous = RiggingRenderContext.isRiggingPass();
            try {
                if (mount.category() == RiggingCategory.CANNON) {
                    model.translateToHand(HumanoidArm.LEFT, poses);
                    poses.mulPose(Axis.XP.rotationDegrees(-90));
                    poses.mulPose(Axis.YP.rotationDegrees(180));
                    poses.translate(-1.0 / 16, .125, -.625);
                    mc.gameRenderer.itemInHandRenderer.renderItem(player, mount.stack(),
                            ItemDisplayContext.THIRD_PERSON_LEFT_HAND, true, poses, buffers, light);
                } else if (mount.category() == RiggingCategory.TORPEDO) {
                    model.body.translateAndRotate(poses);
                    RiggingSocketTransforms.applyFubukiMount(poses, mount.socket() == RiggingSocket.WAIST_LEFT,
                            CatalogGunRenderer.mountedOffset(mount.stack()));
                    RiggingRenderContext.setRiggingPass(true);
                    mc.getItemRenderer().renderStatic(mount.stack(), ItemDisplayContext.FIXED, light,
                            OverlayTexture.NO_OVERLAY, poses, buffers, player.level(), player.getId());
                }
            } finally {
                RiggingRenderContext.setRiggingPass(previous);
                poses.popPose();
            }
        }
    }
}
