package com.piranport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.piranport.client.model.HighDestroyerModel;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

class HighDestroyerModelTest {
    @Test
    void waterBobIsSmallAndSmoothEvenWhenTheDestroyerIsIdle() {
        assertEquals(0F, HighDestroyerRenderer.waterBobOffset(true, 0F), .0001F);
        assertEquals(.06F, HighDestroyerRenderer.waterBobOffset(true, 20F), .0001F);
        assertEquals(-.06F, HighDestroyerRenderer.waterBobOffset(true, 60F), .0001F);
        assertEquals(0F, HighDestroyerRenderer.waterBobOffset(true, 80F), .0001F);
        float betweenTicks = HighDestroyerRenderer.waterBobOffset(true, .5F);
        assertTrue(betweenTicks > 0F && betweenTicks < HighDestroyerRenderer.waterBobOffset(true, 1F));
        assertEquals(0F, HighDestroyerRenderer.waterBobOffset(false, 20F));
    }

    @Test
    void renderedVerticesSpanThreeByTwoByTwoBlocks() throws Exception {
        var model = new HighDestroyerModel(HighDestroyerModel.createBodyLayer().bakeRoot());
        var min = new Vector3f(Float.POSITIVE_INFINITY);
        var max = new Vector3f(Float.NEGATIVE_INFINITY);
        var consumer = (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
                new Class<?>[]{VertexConsumer.class}, (proxy, method, args) -> {
                    assertEquals("addVertex", method.getName());
                    var vertex = new Vector3f((float)args[0], (float)args[1], (float)args[2]);
                    min.min(vertex);
                    max.max(vertex);
                    for (int i : new int[]{4, 5}) assertTrue((float)args[i] >= 0F && (float)args[i] <= 1F);
                    for (int i : new int[]{8, 9, 10}) assertTrue(Float.isFinite((float)args[i]));
                    return null;
                });
        model.renderToBuffer(new PoseStack(), consumer, 0, 0, -1);
        var size = max.sub(min);
        assertEquals(3F, size.z, .001F);
        assertEquals(2F, size.y, .001F);
        assertEquals(2F, size.x, .001F);
        try (var stream = getClass().getResourceAsStream("/assets/piranport/textures/entity/deep_ocean/high_destroyer.png")) {
            assertNotNull(stream);
            var atlas = ImageIO.read(stream);
            assertEquals(512, atlas.getWidth());
            assertEquals(512, atlas.getHeight());
        }
    }

    @Test
    void tailSweepsGentlyToBothSidesWhileExtendingBehindTheBody() {
        var model = new HighDestroyerModel(HighDestroyerModel.createBodyLayer().bakeRoot());
        var tail = model.root().getChild("tail");
        var stem = tail.getChild("stem");
        var fork = stem.getChild("fork");
        float minX = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        for (int tick = 0; tick < 76; tick++) {
            model.setupAnim(null, 0, 0, tick, 0, 0);
            var pose = new PoseStack();
            model.root().translateAndRotate(pose);
            tail.translateAndRotate(pose);
            stem.translateAndRotate(pose);
            fork.translateAndRotate(pose);
            var middle = pose.last().pose().transformPosition(0, .85F/16F, 15F/16F, new Vector3f());
            minX = Math.min(minX, middle.x);
            maxX = Math.max(maxX, middle.x);
            assertTrue(middle.z > 1.45F);
            assertEquals(.589F, middle.y, .002F);
        }
        assertTrue(minX < -.07F && maxX > .07F);
        assertTrue(maxX - minX < .32F);
    }
}
