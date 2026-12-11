package com.piranport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.piranport.client.model.LostTransportModel;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LostTransportModelTest {
    @Test
    void flukesSweepBackAndOutThroughoutTheTailSway() {
        var model = new LostTransportModel(LostTransportModel.createBodyLayer().bakeRoot());
        var tail = model.root().getChild("assembly").getChild("whale").getChild("tail");
        for (float tick : new float[]{0F, 16.5F, 49.5F}) {
            model.setupAnim(null, 0F, 1F, tick, 0F, 0F);
            var pose = new PoseStack();
            tail.translateAndRotate(pose);
            assertFlukeSweepsBack(tail.getChild("port_fluke"), pose, -1);
            assertFlukeSweepsBack(tail.getChild("starboard_fluke"), pose, 1);
        }
    }

    private static void assertFlukeSweepsBack(ModelPart fluke, PoseStack parentPose, int side) {
        fluke.visit(parentPose, (pose, path, index, cube) -> {
            var edge = new Vector3f((cube.minX + cube.maxX) / 2F, cube.minY, (cube.minZ + cube.maxZ) / 2F);
            pose.pose().transformDirection(edge);
            assertTrue(side * edge.x > 0F, "fluke opens outward");
            assertTrue(edge.z > 0.2F * Math.abs(edge.x), "fluke sweeps behind its joint");
            assertTrue(Math.abs(edge.y) < 0.15F * edge.length(), "fluke stays near horizontal");
        });
    }

    @Test
    void assembledWhaleAndRiderOccupyThreeBlocksOnEveryAxis() throws Exception {
        var model = new LostTransportModel(LostTransportModel.createBodyLayer().bakeRoot());
        var min = new Vector3f(Float.POSITIVE_INFINITY);
        var max = new Vector3f(Float.NEGATIVE_INFINITY);
        model.root().visit(new PoseStack(), (pose, path, index, cube) -> {
            for (float x : new float[]{cube.minX, cube.maxX}) {
                for (float y : new float[]{cube.minY, cube.maxY}) {
                    for (float z : new float[]{cube.minZ, cube.maxZ}) {
                        var point = pose.pose().transformPosition(x / 16F, y / 16F, z / 16F, new Vector3f());
                        min.min(point);
                        max.max(point);
                    }
                }
            }
        });
        var size = max.sub(min);
        assertEquals(3F, size.x, 0.001F, "width");
        assertEquals(3F, size.y, 0.001F, "height");
        assertEquals(3F, size.z, 0.001F, "length");
        try (var stream = getClass().getResourceAsStream("/assets/piranport/textures/entity/deep_ocean/lost_transport.png")) {
            assertNotNull(stream);
            var texture = ImageIO.read(stream);
            assertEquals(512, texture.getWidth());
            assertEquals(512, texture.getHeight());
        }
    }
}
