package com.piranport.rigging;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.piranport.client.RiggingDeckPose;
import com.piranport.client.RiggingSocketTransforms;
import com.piranport.client.RiggingSocketTransforms.MountOffset;
import com.piranport.client.gecko.GeneralHullCovers;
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
        var bone = hullBone("small_1063", "mount_1063");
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

    private static JsonObject hullBone(String hull, String name) throws IOException {
        try (var stream = RiggingMountPoseTest.class.getResourceAsStream(
                "/assets/piranportr/geo/rigging/hull/" + hull + ".geo.json")) {
            assertNotNull(stream);
            var geometry = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
            return geometry.getAsJsonArray("bones").asList().stream().map(e -> e.getAsJsonObject())
                    .filter(b -> b.get("name").getAsString().equals(name)).findFirst().orElseThrow();
        }
    }

    private static Vector3f fixedBase(PoseStack poses, Vector3f base, float scale, Vector3f up) {
        poses.mulPose(Axis.YP.rotationDegrees(180));
        poses.scale(scale, scale, scale);
        poses.translate(-.5, -.5, -.5);
        var matrix = poses.last().pose();
        assertTrue(matrix.determinant3x3() > 0);
        assertEquals(1, poses.last().normal().transform(new Vector3f(0, 1, 0)).normalize().dot(up), 1e-5);
        return matrix.transformPosition(new Vector3f(base)).mul(16);
    }

    @Test
    void generalPlatformsAndCoversMatchInBothViews() throws IOException {
        var base = new Vector3f(8.5f, 8.45f, 7.2f).div(16);
        for (boolean fp : new boolean[]{false, true}) {
            for (var socket : RiggingLoadoutResolver.sideSockets(false)) {
                var pose = RiggingSocketTransforms.mountPose(socket, fp);
                var stack = new PoseStack();
                var offset = MountOffset.fromBase(base.x, base.y, base.z).scaled(.6f);
                RiggingSocketTransforms.applyGeneralItem(stack, pose, fp, offset);
                var contact = fixedBase(stack, base, .6f, new Vector3f(0, fp ? 1 : -1, 0));
                var arm = hullBone("general_hull", pose.x() > 0 ? "arm_right" : "arm_left");
                var platform = arm.getAsJsonArray("cubes").get(1).getAsJsonObject();
                float top = vector(platform, "origin").y + vector(platform, "size").y;
                assertEquals(top, contact.y * (fp ? 1 : -1), 1e-5);
                assertEquals(pose.x(), contact.x, 1e-5);
                assertEquals(pose.z(), contact.z, 1e-5);
                var cover = hullBone("general_hull", GeneralHullCovers.coverFor(socket, fp));
                var pivot = vector(cover, "pivot");
                assertEquals(-pivot.x, contact.x, 1e-5);
                assertTrue(pivot.z * contact.z > 0);
                assertEquals(fp ? 1 : -1, stack.last().pose().transformDirection(new Vector3f(0, 0, 1)).normalize().z, 1e-5);
            }
        }
    }

    @Test
    void generalWaistBasesStayCenteredEvenOnAsymmetricModels() throws IOException {
        for (var socket : List.of(RiggingSocket.WAIST_LEFT, RiggingSocket.WAIST_RIGHT)) {
            int side = socket == RiggingSocket.WAIST_LEFT ? 1 : -1;
            var rack = hullBone("waist_torpedo_rack", side > 0 ? "rack_right" : "rack_left");
            var bar = rack.getAsJsonArray("cubes").get(2).getAsJsonObject();
            var center = vector(bar, "origin").add(vector(bar, "size").mul(side > 0 ? 0 : 1, .5f, .5f));
            for (boolean fp : new boolean[]{false, true}) {
                for (var base : List.of(new Vector3f(.5f, 0, -.1f), new Vector3f(8, 5, 7.5f).div(16))) {
                    var stack = new PoseStack();
                    RiggingSocketTransforms.applyGeneralItem(stack, RiggingSocketTransforms.mountPose(socket, fp), fp,
                            MountOffset.fromBase(base.x, base.y, base.z));
                    var contact = fixedBase(stack, base, 1, new Vector3f(side, 0, 0));
                    assertEquals(0, contact.mul(-1, fp ? 1 : -1, 1).distance(center), 1e-5);
                    var forward = stack.last().pose().transformDirection(new Vector3f(0, 0, 1)).normalize();
                    assertEquals(fp ? 1 : -1, forward.z, 1e-5);
                }
            }
        }
    }

    @Test
    void fubukiPodsFaceOutAndMeetBothYokeCorners() throws IOException {
        var yoke = hullBone("fubuki", "part_2").getAsJsonArray("cubes");
        for (int side : new int[]{-1, 1}) {
            var block = yoke.get(side > 0 ? 8 : 6).getAsJsonObject();
            var corner = vector(block, "origin").add(vector(block, "size").mul(side > 0 ? 0 : 1, .5f, 1)).mul(-1, -1, 1);
            var up = new Vector3f(side, 0, 0).rotateY((float) Math.toRadians(-57 * side));
            for (var base : List.of(new Vector3f(.5f, 0, -.1f), new Vector3f(8, 5, 7.5f).div(16))) {
                var stack = new PoseStack();
                RiggingSocketTransforms.applyFubukiMount(stack, side > 0, MountOffset.fromBase(base.x, base.y, base.z));
                var contact = fixedBase(stack, base, 1, up);
                float inset = new Vector3f(corner).sub(contact).dot(up);
                assertTrue(inset > 0 && inset < .15f);
                assertTrue(Math.abs(corner.y - contact.y) < vector(block, "size").y / 2);
                var forward = stack.last().pose().transformDirection(new Vector3f(0, 0, 1)).normalize();
                assertTrue(forward.x * side > 0 && forward.z < 0);
                assertEquals(Math.sin(Math.toRadians(6)), forward.y, 1e-5);
            }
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
