package com.piranport.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class HighDestroyerHull extends ModelPart.Cube {
    private record Face(Vector3f[] points, float[] uv, Vector3f normal) {}

    private final List<Face> faces = new ArrayList<>();
    private static final int[] BODY_TILES = {0, 0, 1, 1, 2, 2, 3, 3, 4, 4};
    private static final int ATLAS_SIZE = 512;

    static HighDestroyerHull jaws() {
        float[][] outline = {
            {540, 86, 524, 272},
            {607, 164, 583, 282},
            {678, 276, 629, 326},
            {726, 368, 668, 397},
            {749, 422, 683, 473},
            {713, 532, 686, 537},
            {710, 630, 678, 620},
            {681, 703, 646, 691},
            {619, 800, 600, 742},
            {542, 930, 538, 785},
            {447, 854, 470, 748},
            {359, 761, 407, 699},
            {305, 681, 370, 646},
            {303, 583, 346, 586},
            {314, 506, 337, 514},
            {268, 432, 339, 457},
            {254, 392, 353, 402},
            {318, 297, 390, 349},
            {402, 188, 443, 302}
        };
        Vector3f[][] rings = new Vector3f[11][outline.length];
        for (int i = 0; i < outline.length; i++) {
            float[] row = outline[i];
            float x = (row[0] - 512F) / 13.2F;
            float y = (row[1] - 508F) / 13.2F;
            float ix = (row[2] - 512F) / 13.2F;
            float iy = (row[3] - 508F) / 13.2F;
            float z = i == 0 || i == 9 ? -48F
                    : -34F - 14F * (float)Math.pow(Math.min(1F, Math.abs(y) / 32F), 1.55);
            float innerZ = -30F - 10F * (float)Math.pow(Math.abs(iy) / 21F, 1.5);
            rings[0][i] = new Vector3f(ix * .12F, iy * .12F, -12F);
            rings[1][i] = new Vector3f(ix * .66F, iy * .66F, -13F);
            rings[2][i] = new Vector3f(ix * .95F, iy * .95F, -22F);
            rings[3][i] = new Vector3f(ix, iy, innerZ + 2F);
            rings[4][i] = new Vector3f(ix * 1.012F, iy * 1.012F, innerZ);
            rings[5][i] = new Vector3f(x * .87F + ix * .13F, y * .87F + iy * .13F, z + .2F);
            rings[6][i] = new Vector3f(x, i == 0 ? -32F : i == 9 ? 32F : y, z + 2.5F);
            rings[7][i] = new Vector3f(x * 1.04F, y * .82F, -22F);
            rings[8][i] = new Vector3f(x * .79F, y * .52F, -7F);
            rings[9][i] = new Vector3f(x * .49F, y * .33F, 7F);
            rings[10][i] = new Vector3f(x * .30F, y * .20F, 14F);
        }
        return new HighDestroyerHull(rings, true, 0);
    }

    // 每一截用中心位置和两个半径描述，尾鳍沿相同截面逐渐向外收尖。
    static HighDestroyerHull tailSection(int tile, float side, float[][] profile) {
        Vector3f[][] rings = new Vector3f[profile.length][8];
        for (int i = 0; i < profile.length; i++) {
            float[] p = profile[i];
            for (int j = 0; j < 8; j++) {
                double angle = j * Math.PI / 4;
                rings[i][j] = new Vector3f(side * p[1] + p[2] * (float)Math.sin(angle),
                        p[4] - p[3] * (float)Math.cos(angle), p[0]);
            }
        }
        return new HighDestroyerHull(rings, false, tile);
    }

    private HighDestroyerHull(Vector3f[][] rings, boolean jaw, int tile) {
        this(rings, jaw, tile, bounds(rings, true), bounds(rings, false));
    }

    private HighDestroyerHull(Vector3f[][] rings, boolean jaw, int tile, Vector3f min, Vector3f max) {
        super(0, 0, min.x, min.y, min.z, max.x-min.x, max.y-min.y, max.z-min.z,
                0F, 0F, 0F, false, ATLAS_SIZE, ATLAS_SIZE, Set.of());
        int count = rings[0].length;
        for (int i = 0; i < rings.length - 1; i++) {
            for (int j = 0; j < count; j++) {
                int k = (j + 1) % count;
                face(rings[i][j], rings[i][k], rings[i+1][k], rings[i+1][j],
                        jaw && (i == 4 || i == 5), jaw ? BODY_TILES[i] : tile);
            }
        }
        for (int end : new int[]{0, rings.length - 1}) {
            Vector3f[] ring = rings[end];
            Vector3f center = new Vector3f();
            for (Vector3f point : ring) center.add(point);
            center.div(count);
            for (int j = 0; j < count; j++) {
                Vector3f a = ring[j], b = ring[(j + 1) % count];
                face(center, end == 0 ? b : a, end == 0 ? a : b, center, false, jaw ? 0 : 5);
            }
        }
    }

    private static Vector3f bounds(Vector3f[][] rings, boolean min) {
        Vector3f result = new Vector3f(rings[0][0]);
        for (var ring : rings) for (var point : ring) {
            if (min) result.min(point);
            else result.max(point);
        }
        return result;
    }

    private void face(Vector3f a, Vector3f b, Vector3f c, Vector3f d, boolean project, int tile) {
        Vector3f[] points = {a,b,c,d};
        float[] uv = new float[8];
        for (int i = 0; i < 4; i++) {
            var p = points[i];
            uv[i*2] = (project ? (p.x * 13.2F + 512F) * 220F / 1024F
                    : 226F + tile * 34F + (i == 0 || i == 3 ? .5F : 31.5F)) / ATLAS_SIZE;
            uv[i*2+1] = (project ? (p.y * 13.2F + 508F) * 220F / 1024F
                    : i < 2 ? .5F : 31.5F) / ATLAS_SIZE;
        }
        faces.add(new Face(points, uv, b.sub(a,new Vector3f()).cross(c.sub(a,new Vector3f())).normalize()));
    }

    @Override
    public void compile(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color) {
        var point = new Vector3f();
        var normal = new Vector3f();
        for (Face face : faces) {
            pose.transformNormal(face.normal,normal);
            for (int i = 0; i < 4; i++) {
                var p = face.points[i];
                pose.pose().transformPosition(p.x/16F, p.y/16F, p.z/16F, point);
                buffer.addVertex(point.x, point.y, point.z, color, face.uv[i*2], face.uv[i*2+1],
                        overlay, light, normal.x, normal.y, normal.z);
            }
        }
    }
}
