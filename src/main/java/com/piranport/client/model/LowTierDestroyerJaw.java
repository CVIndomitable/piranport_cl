package com.piranport.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class LowTierDestroyerJaw extends ModelPart.Cube {
    // 从上颚尖沿右侧到下颚尖。每行是外缘 x/y、内缘 x/y 和两者的前后位置，y 相对嘴心。
    private static final float[][] PROFILE = {
            {0, -32, 0, -21.8F, -40, -32.8F},
            {5.7F, -27.5F, 3.8F, -18.8F, -37, -31},
            {11.5F, -22, 7.6F, -15.7F, -33, -28.8F},
            {16.4F, -15.8F, 11.6F, -11.7F, -28.3F, -25.8F},
            {20, -8.8F, 14.6F, -6, -23.2F, -20.4F},
            {21.8F, -2, 16, -1, -19.4F, -17.8F},
            {21.3F, 3.6F, 16.5F, 3.1F, -20, -18.4F},
            {19.8F, 10.6F, 14.5F, 8.4F, -24.3F, -22.2F},
            {16.6F, 18.1F, 10.6F, 13.3F, -29.7F, -26.8F},
            {11.4F, 24, 6, 17.6F, -34.5F, -30.3F},
            {5.1F, 28.6F, 2.5F, 20.7F, -38, -32.8F},
            {0, 32, 0, 22.4F, -40, -33.7F}
    };
    private static final int[] ATLAS_ROWS = {372, 384, 391, 398, 402, 414, 422, 427, 432};

    private record Panel(Vector3f[] corners, Vector3f normal, int u, int v, int nextV) {}
    private final List<Panel> panels = new ArrayList<>();

    LowTierDestroyerJaw() {
        super(0, 0, -21.8F, -64, -40, 43.6F, 64, 48, 0, 0, 0, false, 512, 512, Set.of());
        int count = 2 * (PROFILE.length - 1);
        Vector3f[][] sections = new Vector3f[count][];
        for (int i = 0; i < count; i++) {
            float side = i < PROFILE.length ? 1 : -1;
            float[] p = PROFILE[Math.min(i, count - i)];
            float x = side * p[0], y = p[1], ix = side * p[2], iy = p[3];
            sections[i] = new Vector3f[]{
                    point(ix * .77F, iy * .80F, -5.5F - Math.abs(iy) * .22F),
                    point(ix * .92F, iy * .93F, p[5] + 6F),
                    point(ix, iy, p[5]),
                    point(.85F * x + .15F * ix, .85F * y + .15F * iy, p[4]),
                    point(x, y, p[4] + 2.4F),
                    point(x * .985F, y * .92F, p[4] * .55F),
                    point(x * .91F, y * .89F, 1F - Math.abs(y) * .16F),
                    point(x * .65F, y * .49F, 8F)
            };
        }
        for (int i = 0; i < count; i++) {
            Vector3f[] a = sections[i], b = sections[(i + 1) % count];
            for (int j = 0; j < a.length; j++) {
                int k = (j + 1) % a.length;
                Vector3f normal = b[k].sub(a[j], new Vector3f())
                        .cross(a[k].sub(b[j], new Vector3f())).normalize();
                panels.add(new Panel(new Vector3f[]{a[j], b[j], b[k], a[k]}, normal,
                        2 + i * 8, ATLAS_ROWS[j], ATLAS_ROWS[j + 1]));
            }
        }
    }

    private static Vector3f point(float x, float y, float z) {
        return new Vector3f(x, y - 32F, z);
    }

    @Override
    public void compile(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color) {
        var position = new Vector3f();
        var normal = new Vector3f();
        for (Panel panel : panels) {
            pose.transformNormal(panel.normal, normal);
            for (int i = 0; i < 4; i++) {
                var p = panel.corners[i];
                pose.pose().transformPosition(p.x / 16F, p.y / 16F, p.z / 16F, position);
                float u = (i == 1 || i == 2 ? panel.u + 8 : panel.u) / 512F;
                float v = (i < 2 ? panel.v : panel.nextV) / 512F;
                buffer.addVertex(position.x, position.y, position.z, color, u, v,
                        overlay, light, normal.x, normal.y, normal.z);
            }
        }
    }
}
