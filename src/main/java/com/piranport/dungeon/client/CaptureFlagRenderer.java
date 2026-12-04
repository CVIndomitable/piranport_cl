package com.piranport.dungeon.client;

import com.piranport.PiranPort;
import com.piranport.dungeon.instance.DungeonNodeBoundary;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = PiranPort.MOD_ID, value = Dist.CLIENT)
public final class CaptureFlagRenderer {
    private static final RenderType ICON = RenderType.entityCutoutNoCull(
            ResourceLocation.withDefaultNamespace("textures/mob_effect/bad_omen.png"));

    private CaptureFlagRenderer() {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var client = Minecraft.getInstance();
        var flag = DungeonHudLayer.captureFlag();
        if (flag == null || client.player == null || !DungeonNodeBoundary.applies(client.player.level())
                || DungeonNodeBoundary.tile(flag) != DungeonNodeBoundary.tile(client.player.blockPosition())) return;
        Vec3 offset = Vec3.atCenterOf(flag).subtract(event.getCamera().getPosition());
        if (offset.lengthSqr() > 160 * 160) return;

        var poses = event.getPoseStack();
        poses.pushPose();
        poses.translate(offset.x, offset.y, offset.z);
        poses.mulPose(event.getCamera().rotation());
        var buffers = client.renderBuffers().bufferSource();
        var vertices = buffers.getBuffer(ICON);
        var pose = poses.last();
        for (int corner = 0; corner < 4; corner++) {
            float u = corner == 0 || corner == 3 ? 0 : 1;
            float v = corner < 2 ? 1 : 0;
            vertices.addVertex(pose, 3 * (u - 0.5F), 3 * (0.5F - v), 0)
                    .setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
        }
        buffers.endBatch(ICON);
        poses.popPose();
    }
}
