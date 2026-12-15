package com.piranport.dungeon.client;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DungeonPortalRendererTest {
    @Test
    void lookingUpKeepsOnlyTheBeamInView() {
        // 在距门 8 格处仰望，原版膨胀过的门体也已经完全在屏幕下方。
        Frustum camera = new Frustum(new Matrix4f().rotationX((float) Math.toRadians(-70)),
                new Matrix4f().perspective((float) Math.toRadians(70), 1.6f, 0.05f, 256));
        camera.prepare(100, 65.6, 208);
        assertFalse(camera.isVisible(new AABB(99, 64, 199, 101, 67, 201).inflate(0.5)));
        AABB beam = DungeonPortalRenderer.beamBounds(100, 64, 200);
        assertEquals(67, beam.minY);
        assertEquals(195, beam.maxY);
        assertTrue(camera.isVisible(beam));
        assertFalse(camera.isVisible(beam.move(500, 0, 0)));
        assertFalse(camera.isVisible(beam.move(0, -150, 0)));
    }
}
