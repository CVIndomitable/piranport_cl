package com.piranport.client.gecko;

import com.mojang.blaze3d.vertex.PoseStack;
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

    public static void render(AbstractClientPlayer player, PoseStack poses, MultiBufferSource buffers,
                              int light, float partial) {
        RENDERER.render(poses, INSTANCES.computeIfAbsent(player, p -> new RiggingAnimatable(MODEL)),
                buffers, null, null, light, partial);
    }
}
