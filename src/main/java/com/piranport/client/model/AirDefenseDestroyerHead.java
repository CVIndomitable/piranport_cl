package com.piranport.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import org.joml.Vector3f;

final class AirDefenseDestroyerHead {
    private record Vertex(Vector3f point, float u, float v) {}
    private record Quad(Vertex[] vertices, Vector3f normal) {}
    private final List<Quad> faces = new ArrayList<>();

    AirDefenseDestroyerHead() {
        // 各圈从头顶到下巴依次给出高度、半宽、前后深度和纹理行。
        float[][] profile = {
                {-12.4F, 2.2F, -1.8F, 2.6F, 0}, {-11.85F, 4.1F, -3.45F, 4.5F, 2},
                {-10.4F, 5.48F, -4.64F, 5.55F, 6}, {-8.3F, 6.0F, -5F, 6F, 12},
                {-5.8F, 6.08F, -5.08F, 5.95F, 20}, {-3.5F, 5.6F, -5F, 5.5F, 27},
                {-1.5F, 4.45F, -4.76F, 4.7F, 33}, {.15F, 2.85F, -4.16F, 3.65F, 38},
                {.8F, 1.6F, -3.35F, 2.15F, 40}
        };
        float[] x = {-1, -.7F, 0, .7F, 1, .94F, .58F, -.58F, -.94F, -1};
        float[] depth = {.29F, .055F, 0, .055F, .29F, .79F, 1, 1, .79F, .29F};
        float[] u = {0, 5.4F, 18, 30.6F, 36, 51, 61, 76, 86, 96};
        Vertex[][] rings = new Vertex[profile.length][x.length];
        for (int row = 0; row < profile.length; row++) {
            float[] p = profile[row];
            for (int i = 0; i < x.length; i++) {
                float faceU = row >= 5 && i <= 4 ? 18F + (u[i] - 18F) * p[1] / 6F : u[i];
                rings[row][i] = vertex(x[i] * p[1], p[0], p[2] + depth[i] * (p[3] - p[2]), faceU, p[4]);
            }
        }
        for (int j = 1; j < rings.length; j++) {
            for (int i = 0; i < x.length - 1; i++) {
                quad(rings[j-1][i], rings[j][i], rings[j][i+1], rings[j-1][i+1]);
            }
        }
        for (int i = 0; i < x.length - 1; i++) {
            Vertex top = vertex(0, -12.4F, .4F, 55, 0);
            Vertex bottom = vertex(0, .8F, -.6F, 18, 40);
            quad(top, rings[0][i], rings[0][i+1], top);
            Vertex[] chin = rings[rings.length - 1];
            quad(bottom, chin[i+1], chin[i], bottom);
        }
    }

    private static Vertex vertex(float x, float y, float z, float u, float v) {
        return new Vertex(new Vector3f(x, y, z).div(16F), (2.5F + u) / 512F, (208.5F + v) / 256F);
    }

    private void quad(Vertex a, Vertex b, Vertex c, Vertex d) {
        Vector3f normal = b.point.sub(a.point, new Vector3f()).cross(c.point.sub(a.point, new Vector3f())).normalize();
        faces.add(new Quad(new Vertex[]{a, b, c, d}, normal));
    }

    void compile(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color) {
        Vector3f point = new Vector3f();
        Vector3f normal = new Vector3f();
        for (Quad face : faces) {
            pose.transformNormal(face.normal, normal);
            for (Vertex vertex : face.vertices) {
                pose.pose().transformPosition(vertex.point, point);
                buffer.addVertex(point.x, point.y, point.z, color, vertex.u, vertex.v,
                        overlay, light, normal.x, normal.y, normal.z);
            }
        }
    }
}
