package com.piranport.rigging;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.piranport.client.RiggingDeckPose;
import com.piranport.client.RiggingSocketTransforms;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RiggingMountPoseTest {
    @Test
    void small1063FollowsActualBackPlateAndFacesForwardOnShoulder() throws IOException {
        JsonObject bone;
        try (var stream = getClass().getResourceAsStream("/assets/piranport/geo/rigging/hull/small_1063.geo.json")) {
            assertNotNull(stream);
            var geometry = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
            bone = geometry.getAsJsonArray("bones").asList().stream().map(e -> e.getAsJsonObject())
                    .filter(b -> b.get("name").getAsString().equals("mount_1063")).findFirst().orElseThrow();
        }
        var pivot = vector(bone, "pivot").mul(-1, 1, 1).div(16);
        var angles = vector(bone, "rotation");
        var panel = bone.getAsJsonArray("cubes").get(1).getAsJsonObject();
        var surface = vector(panel, "origin").add(vector(panel, "size").mul(.5f, .5f, 1)).mul(-1, 1, 1).div(16);
        for (int step = 0; step <= 12; step++) {
            float t = step / 12f;
            PoseStack plate = new PoseStack();
            plate.scale(1, -1, 1);
            RiggingSocketTransforms.apply1063BoneMotion(plate, t);
            plate.translate(pivot.x, pivot.y, pivot.z);
            plate.mulPose(Axis.ZP.rotationDegrees(angles.z));
            plate.mulPose(Axis.YP.rotationDegrees(-angles.y));
            plate.mulPose(Axis.XP.rotationDegrees(-angles.x));
            plate.translate(-pivot.x, -pivot.y, -pivot.z);
            var frame = plate.last().pose();
            var up = frame.transformDirection(new Vector3f(0, 0, 1));
            var forward = frame.transformDirection(new Vector3f(0, 1, 0));
            var contact = frame.transformPosition(new Vector3f(surface)).fma(-.01f / 16, up);
            assertTrue(contact.x < -4f / 16);
            if (step == 0) {
                assertTrue(contact.z > 4f / 16 && forward.x < 0 && forward.y < 0);
            } else if (step == 12) {
                assertEquals(-1, forward.z, 1e-5);
                assertEquals(-1, up.y, 1e-5);
                assertEquals(0, contact.z, 1e-5);
            }
            for (float bottom : new float[]{0, 2.75f / 16, 5.05f / 16}) {
                PoseStack item = new PoseStack();
                item.scale(1, -1, 1);
                RiggingSocketTransforms.apply1063Mount(item, t, .5f - bottom);
                item.mulPose(Axis.YP.rotationDegrees(180));
                item.translate(-.5, -.5, -.5);
                var matrix = item.last().pose();
                assertTrue(matrix.determinant3x3() > 0);
                assertEquals(0, matrix.transformPosition(new Vector3f(.5f, bottom, .5f)).distance(contact), 1e-5);
                assertEquals(1, matrix.transformDirection(new Vector3f(0, 0, 1)).normalize().dot(forward), 1e-5);
                assertEquals(1, item.last().normal().transform(new Vector3f(0, 1, 0)).normalize().dot(up), 1e-5);
            }
        }
    }

    private static Vector3f vector(JsonObject object, String name) {
        var a = object.getAsJsonArray(name);
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }

    @Test
    void pinghaiMountSitsOnSidePlateWithOutwardNormalsAndCorrectWinding() {
        for (boolean port : new boolean[]{true, false}) {
            int side = port ? 1 : -1;
            for (float lift : new float[]{0, 23, 46}) {
                if (port && lift != 0) continue;
                PoseStack plate = new PoseStack();
                plate.scale(1, -1, 1);
                plate.translate(side * 12.85 / 16, (port ? -2.92 : -2.47) / 16, -5.44 / 16);
                plate.mulPose(Axis.XP.rotationDegrees(lift));
                plate.mulPose(Axis.ZP.rotationDegrees(port ? -5 : -15));
                plate.mulPose(Axis.YP.rotationDegrees(port ? 33 : 11));
                plate.mulPose(Axis.XP.rotationDegrees(port ? 39 : 46));
                var outward = plate.last().pose().transformDirection(new Vector3f(side, 0, 0));
                var forward = plate.last().pose().transformDirection(new Vector3f(0, -1, 0));
                var face = plate.last().pose().transformPosition(new Vector3f(side * 2.36f, 3.73f, .25f).div(16));
                for (float bottom : new float[]{0f, 5.2f / 16, 8.45f / 16}) {
                    PoseStack item = new PoseStack();
                    item.scale(1, -1, 1);
                    item.translate(-12.85 / 16, -2.47 / 16, -5.44 / 16);
                    item.mulPose(Axis.XP.rotationDegrees(lift));
                    item.translate(12.85 / 16, 2.47 / 16, 5.44 / 16);
                    RiggingSocketTransforms.applyPinghaiMount(item, port, .5f - bottom);
                    item.mulPose(Axis.YP.rotationDegrees(180));
                    item.translate(-.5, -.5, -.5);
                    var matrix = item.last().pose();
                    assertTrue(matrix.determinant3x3() > 0);
                    assertEquals(1, item.last().normal().transform(new Vector3f(0, 1, 0)).normalize().dot(outward), 1e-5);
                    assertEquals(1, matrix.transformDirection(new Vector3f(0, 0, 1)).normalize().dot(forward), 1e-5);
                    var base = matrix.transformPosition(new Vector3f(.5f, bottom, .5f));
                    assertEquals(-.01f / 16, base.sub(face).dot(outward), 1e-5);
                }
            }
        }
    }

    @Test
    void aircraftReplacesRightSpareGunSockets() {
        assertEquals(List.of(RiggingSocket.SIDE_LEFT_2, RiggingSocket.SIDE_LEFT_1),
                RiggingLoadoutResolver.sideSockets(true));
        assertEquals(4, RiggingLoadoutResolver.sideSockets(false).size());
        assertEquals(RiggingSocket.SIDE_LEFT_2, RiggingLoadoutResolver.sideSockets(false).getFirst());
    }

    @Test
    void leftFrontMountOpposesDeckWithEitherForwardAxis() {
        for (boolean firstPerson : new boolean[]{false, true}) {
            var mainHand = RiggingSocketTransforms.mountPose(RiggingSocket.SIDE_LEFT_2, firstPerson);
            var aircraft = RiggingSocketTransforms.mountPose(RiggingSocket.DECK_1, firstPerson);
            var rightFront = RiggingSocketTransforms.mountPose(RiggingSocket.SIDE_RIGHT_2, firstPerson);
            int forward = firstPerson ? 1 : -1;
            assertTrue(mainHand.x() > 0 && mainHand.z() * forward > 0);
            assertTrue(aircraft.x() < 0);
            assertEquals(-mainHand.x(), rightFront.x());
            assertEquals(mainHand.z(), rightFront.z());
        }
    }

    @Test
    void torpedoBasesFaceLegsWhileTopsFaceOutwardAndTubesFaceForward() {
        for (RiggingSocket socket : List.of(RiggingSocket.WAIST_LEFT, RiggingSocket.WAIST_RIGHT)) {
            float side = socket == RiggingSocket.WAIST_LEFT ? 1 : -1;
            var mount = RiggingSocketTransforms.mountPose(socket, false);
            PoseStack stack = new PoseStack();
            RiggingSocketTransforms.applyMountFrame(stack, mount);
            stack.mulPose(Axis.XP.rotationDegrees(180));
            stack.scale(mount.scale(), mount.scale(), mount.scale());
            stack.mulPose(Axis.YP.rotationDegrees(180));
            stack.translate(-0.5, -0.5, -0.5);
            Vector3f up = stack.last().pose().transformDirection(new Vector3f(0, 1, 0)).normalize();
            Vector3f front = stack.last().pose().transformDirection(new Vector3f(0, 0, 1)).normalize();
            Vector3f base = stack.last().pose().transformPosition(new Vector3f(0.5f, 0, 0.5f));
            assertEquals(side, up.x, 1e-5);
            assertEquals(0, up.y, 1e-5);
            assertEquals(-1, front.z, 1e-5);
            assertEquals(side * 8 / 16, base.x, 1e-5);
            assertEquals(9 / 16.0f, base.y, 1e-5);
        }
    }

    @Test
    void deckPitchMatchesBothViewsAndKeepsHingeFixed() {
        assertEquals(-45, RiggingDeckPose.pitchDegrees(0, 0, -45, 15));
        assertEquals(15, RiggingDeckPose.pitchDegrees(1, 0, -45, 15));
        assertEquals(0, RiggingDeckPose.pitchDegrees(0, 1, -45, 15));
        assertEquals(0, RiggingDeckPose.pitchDegrees(1, 1, -45, 15));
        for (boolean firstPerson : new boolean[]{false, true}) {
            for (float pitch : new float[]{-45, 0, 15}) {
                PoseStack stack = new PoseStack();
                RiggingSocketTransforms.applyDeckPose(stack, pitch, firstPerson);
                Vector3f hinge = new Vector3f(-RiggingDeckPose.HINGE_X / 16, RiggingDeckPose.HINGE_Y / 16, 0);
                Vector3f transformed = stack.last().pose().transformPosition(new Vector3f(hinge));
                assertEquals(0, transformed.distance(hinge), 1e-5);
                Vector3f up = stack.last().pose().transformDirection(new Vector3f(0, 1, 0));
                Vector3f front = stack.last().pose().transformDirection(new Vector3f(0, 0, firstPerson ? 1 : -1));
                assertEquals(Math.sin(Math.toRadians(pitch)), front.y, 1e-5);
                assertEquals(Math.cos(Math.toRadians(pitch)), up.y, 1e-5);
                assertEquals(0, up.x, 1e-5, "不再向舷外竖翻");
            }
        }
    }

    @Test
    void forwardAircraftSocketStaysAheadOfRearSocketInBothViews() {
        for (boolean firstPerson : new boolean[]{false, true}) {
            float direction = firstPerson ? 1 : -1;
            float front = direction * RiggingDeckPose.aircraftZ(RiggingSocket.DECK_1, firstPerson);
            float rear = direction * RiggingDeckPose.aircraftZ(RiggingSocket.DECK_2, firstPerson);
            assertTrue(rear < 0 && front > 0 && front < RiggingDeckPose.EDGE_Z);
        }
    }

    @Test
    void breathingIsContinuousAndPeriodic() {
        assertEquals(0, RiggingSocketTransforms.breathingOffset(0), 1e-6);
        assertEquals(0.35f / 16, RiggingSocketTransforms.breathingOffset(20), 1e-6);
        assertEquals(-0.22f / 16, RiggingSocketTransforms.breathingOffset(60), 1e-6);
        for (double tick : new double[]{-1, 0, 19.5, 20, 40, 60, 79.9}) {
            assertEquals(RiggingSocketTransforms.breathingOffset(tick),
                    RiggingSocketTransforms.breathingOffset(tick + 80), 1e-6);
        }
    }
}
