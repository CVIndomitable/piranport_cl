package com.piranport.client.gecko;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.piranport.client.AircraftRiggingModelRenderer;
import com.piranport.client.RiggingDeckClientState;
import com.piranport.client.RiggingDeckPose;
import com.piranport.client.AircraftLaunchVisualClientState;
import com.piranport.client.AircraftLandingVisualClientState;
import com.piranport.rigging.RiggingCategory;
import com.piranport.rigging.RiggingLoadout;
import com.piranport.rigging.RiggingMount;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import software.bernie.geckolib.cache.GeckoLibCache;

import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** 纯航空舰装的固定外观与甲板共用同一局部坐标系，不再绘制独立强化挂件。 */
public final class CoralSeaRigging {
    private static final RiggingHullModelDef MODEL = RiggingHullModelRegistry.CORAL_SEA;
    private static final RiggingObjectRenderer RENDERER = new RiggingObjectRenderer(MODEL);
    // 第一人称仅绘制左手甲板，避免背架、桅杆和连接臂穿过相机。
    private static final Set<String> FIRST_PERSON_HIDDEN = Set.of(
            "back", "fork_arm", "deck_arm", "bridge", "mast", "crown", "light",
            "wing_l", "wing_r", "fork", "fin", "strap");
    private static final Map<AbstractClientPlayer, RiggingAnimatable> INSTANCES = new WeakHashMap<>();

    private CoralSeaRigging() {}

    public static boolean active(RiggingLoadout loadout) {
        return loadout.hullProfile() == RiggingLoadout.HULL_CORAL_SEA
                && GeckoLibCache.getBakedModels().containsKey(MODEL.geoModel());
    }

    // 原稿跑道纵向为 +Y，表面朝 -Z。展开后纵向为 +Z，表面朝 +Y。
    static void applyDeck(PoseStack poses, float pitch) {
        float fold = Math.clamp(-pitch / 45f, 0f, 1f);
        poses.translate((19 + 2 * fold) / 16, (2.5f - 6.02f * fold) / 16, -4.94f / 16);
        poses.mulPose(Axis.ZP.rotationDegrees(34 * fold));
        poses.mulPose(Axis.YP.rotationDegrees(-16 * fold));
        poses.mulPose(Axis.XP.rotationDegrees(90 - 83 * fold + Math.max(0, pitch)));
    }

    public static void render(AbstractClientPlayer player, RiggingLoadout loadout, PoseStack poses,
                              MultiBufferSource buffers, int light, float partial, boolean firstPerson) {
        int id = player.getId();
        float pitch = RiggingDeckClientState.coralPitch(id, partial);
        poses.pushPose();
        // 第一人称以 +Z 为前；整套舰装只翻转一次，后续全部使用第三人称甲板坐标。
        if (firstPerson) poses.scale(1, 1, -1);
        RENDERER.setHiddenBoneCubes(firstPerson ? FIRST_PERSON_HIDDEN
                : (pitch > -44.9f ? Set.of("strap") : Set.of()));
        RENDERER.setDeckPitch(pitch, false);
        poses.pushPose();
        RENDERER.render(poses, INSTANCES.computeIfAbsent(player, p -> new RiggingAnimatable(MODEL)),
                buffers, null, null, light, partial);
        poses.popPose();

        applyDeck(poses, pitch);
        poses.translate(1.3f / 16, 0, -3.41f / 16);
        poses.mulPose(Axis.XP.rotationDegrees(-90));
        for (RiggingMount original : loadout.mounts()) {
            if (original.category() != RiggingCategory.AIRCRAFT) continue;
            RiggingMount mount = RiggingDeckClientState.parkedMount(id, loadout, original, partial);
            if (mount == null) continue;
            poses.pushPose();
            poses.translate(0, 0, RiggingDeckPose.aircraftZ(mount.socket(), false) / 16);
            AircraftRiggingModelRenderer.render(mount.stack(), poses, buffers, light,
                    AircraftRiggingModelRenderer.DECK_SCALE, true);
            poses.popPose();
        }
        // 起降交接直接使用左手跑道坐标，第一人称已在根节点翻转。
        AircraftLaunchVisualClientState.renderDeckAircraft(id, poses, buffers, light, partial, false, true);
        AircraftLandingVisualClientState.renderDeckAircraft(id, poses, buffers, light, partial, false, true);
        poses.popPose();
    }
}
