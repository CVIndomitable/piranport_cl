package com.piranport.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.piranport.client.model.LowTierDestroyerModel;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import static org.junit.jupiter.api.Assertions.*;

class LowTierDestroyerModelTest {
    @Test
    void tailSwingsToBothSidesAtBodyMidheight() {
        var model = new LowTierDestroyerModel(LowTierDestroyerModel.createBodyLayer().bakeRoot());
        ModelPart body = model.root().getChild("body");
        ModelPart tail = body.getChild("tail");
        ModelPart peduncle = tail.getChild("peduncle");
        ModelPart fork = peduncle.getChild("tail_fin");
        float leftmost = Float.POSITIVE_INFINITY;
        float rightmost = Float.NEGATIVE_INFINITY;
        for (int tick = 0; tick < 64; tick++) {
            model.setupAnim(null, 0, 1, tick, 0, 0);
            PoseStack stack = new PoseStack();
            for (ModelPart joint : new ModelPart[]{tail, peduncle, fork}) {
                joint.translateAndRotate(stack);
                float y = stack.last().pose().m31();
                assertEquals(-2F, y, 0.15F, "Tail joints should follow the middle of the body");
            }
            Vector3f tip = stack.last().pose().transformPosition(0F, 0F, 1F, new Vector3f());
            leftmost = Math.min(leftmost, tip.x);
            rightmost = Math.max(rightmost, tip.x);
        }
        assertTrue(leftmost < 0F && rightmost > 0F, "The tail should cross the body centerline");
    }

    @Test
    void restingModelIsThreeBlocksLongTwoHighTwoWideAndArticulatesTheTail() throws Exception {
        var model = new LowTierDestroyerModel(LowTierDestroyerModel.createBodyLayer().bakeRoot());
        ModelPart fin = model.getAnyDescendantWithName("tail_fin").orElseThrow();
        Vector3f minimum = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f maximum = new Vector3f(Float.NEGATIVE_INFINITY);
        model.root().visit(new PoseStack(), (pose, path, index, cube) -> {
            for (float x : new float[]{cube.minX, cube.maxX}) {
                for (float y : new float[]{cube.minY, cube.maxY}) {
                    for (float z : new float[]{cube.minZ, cube.maxZ}) {
                        Vector3f corner = pose.pose().transformPosition(x / 16F, y / 16F, z / 16F, new Vector3f());
                        minimum.min(corner);
                        maximum.max(corner);
                    }
                }
            }
        });
        Vector3f size = maximum.sub(minimum);
        assertEquals(2F, size.x, 0.001F, "width");
        assertEquals(2F, size.y, 0.001F, "height");
        assertEquals(3F, size.z, 0.001F, "length");
        model.setupAnim(null, 0, 0, 0, 0, 0);
        float first = fin.yRot;
        model.setupAnim(null, 0, 0, 32, 0, 0);
        assertTrue(Math.abs(first) > 0.005F);
        assertEquals(-first, fin.yRot, 0.001F);
        try (var stream = getClass().getResourceAsStream("/assets/piranport/textures/entity/deep_ocean/low_tier_destroyer.png")) {
            assertNotNull(stream);
            var skin = ImageIO.read(stream);
            assertEquals(512, skin.getWidth());
            assertEquals(512, skin.getHeight());
        }
    }
}
