package com.piranport.dungeon.client;

import com.piranport.dungeon.data.BranchRule;
import com.piranport.dungeon.data.NodeData;
import com.piranport.dungeon.data.SceneData;
import com.piranport.dungeon.data.TerrainType;
import com.piranport.dungeon.event.BranchDoors;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.util.List;
import java.util.Set;

import static com.piranport.dungeon.client.BranchDoorClientState.stateFor;
import static com.piranport.dungeon.event.BranchDoors.State.*;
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

    @Test
    void pendingConditionsNeverRevealRandomExitsAndSnapshotWins() {
        var source = node(SceneData.DAY, List.of(
                new BranchRule("small", null, null, null, null, "B"),
                new BranchRule(null, null, null, null, 0.5, "D"),
                new BranchRule(null, null, null, null, null, "E")), "C");
        assertEquals(HIDDEN, stateFor(null, "B", null));
        assertEquals(DARK, stateFor(source, "B", null));
        assertEquals(LIT, stateFor(source, "C", null));
        assertEquals(HIDDEN, stateFor(source, "D", null));
        assertEquals(LIT, stateFor(source, "E", null));
        for (var state : BranchDoors.State.values()) {
            assertEquals(state, stateFor(source, "C", new BranchDoors.Door("C", state, 0, -1)));
        }
        assertEquals(LIT, stateFor(null, "", null));
        assertEquals(LIT, stateFor(node(SceneData.DAY, List.of(), null), "B", null));
    }

    @Test
    void allWeatherAndReturnFramesHaveAnOpenSilhouetteAndMeetTheBeam() throws IOException {
        try (var stream = getClass().getResourceAsStream("/assets/piranportr/textures/entity/dungeon_exit.png")) {
            assertNotNull(stream);
            var sheet = ImageIO.read(stream);
            assertEquals(16 * 32, sheet.getWidth());
            assertEquals(7 * 52, sheet.getHeight());
            for (SceneData scene : SceneData.values()) {
                int row = DungeonPortalRenderer.sheetRow(true, node(scene, List.of(), null));
                assertTrue(row >= 0 && row < 5);
            }
            assertEquals(5, DungeonPortalRenderer.sheetRow(true, null));
            assertEquals(6, DungeonPortalRenderer.sheetRow(false, null));
            for (int row = 0; row < 6; row++) {
                for (int frame = 0; frame < 16; frame++) {
                    int x = frame * 32, y = row * 52;
                    assertEquals(0, sheet.getRGB(x, y) >>> 24);
                    assertEquals(255, sheet.getRGB(x + 16, y) >>> 24);
                    assertTrue(sheet.getRGB(x + 16, y + 26) >>> 24 > 200);
                }
            }
            assertEquals(0, sheet.getRGB(16, 6 * 52) >>> 24);
        }
    }

    private static NodeData node(SceneData scene, List<BranchRule> rules, String fallback) {
        return new NodeData("A", NodeData.NodeType.BATTLE, null, List.of(), List.of(), "", 0, 0,
                null, TerrainType.T1_OCEAN, Set.of(), scene, 0, 1,
                rules, fallback, null, null, null, 0, NodeData.Effect.NONE);
    }
}
