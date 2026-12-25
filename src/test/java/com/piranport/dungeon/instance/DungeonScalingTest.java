package com.piranport.dungeon.instance;

import com.piranport.dungeon.DungeonConstants;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DungeonScalingTest {

    @Test
    void wavesAreIndependentOfPartySize() {
        for (int players = 1; players <= 9; players++) {
            for (int waves = 1; waves <= 5; waves++) {
                assertEquals(waves, DungeonScaling.waveCount(waves, players));
            }
        }
    }

    @Test
    void waveCountClampsPlayersAndBase() {
        assertEquals(1, DungeonScaling.waveCount(0, 0));
        assertEquals(DungeonScaling.waveCount(3, 4), DungeonScaling.waveCount(3, 9));
    }

    @Test
    void healthScaleIsOnePlusHalfPerExtraPlayer() {
        assertEquals(1.0, DungeonScaling.healthScale(1));
        assertEquals(1.5, DungeonScaling.healthScale(2));
        assertEquals(2.5, DungeonScaling.healthScale(4));
        assertEquals(2.5, DungeonScaling.healthScale(7));
    }

    @Test
    void nodeDifficultyOverridesStageAndStageIsFallback() {
        assertEquals(1.8, DungeonScaling.effectiveDifficulty(1.8, 1.2));
        assertEquals(1.2, DungeonScaling.effectiveDifficulty(0.0, 1.2));
        assertEquals(1.2, DungeonScaling.effectiveDifficulty(-1.0, 1.2));
        assertEquals(0.1, DungeonScaling.effectiveDifficulty(0.01, 1.2));
        assertEquals(1.0, DungeonScaling.effectiveDifficulty(0.0, 0.0));
    }

    @Test
    void lostTransportOnlyFromChapterTwo() {
        assertFalse(DungeonScaling.lostTransportEligible("chapter_1"));
        assertTrue(DungeonScaling.lostTransportEligible("chapter_2"));
        assertTrue(DungeonScaling.lostTransportEligible("chapter_7"));
        assertFalse(DungeonScaling.lostTransportEligible("event_goldencatcat"));
        assertFalse(DungeonScaling.lostTransportEligible("tutorial"));
        assertFalse(DungeonScaling.lostTransportEligible(null));
    }

    @Test
    void firstClearParticipationRequiresBeingInsideBossTile() {
        // tile 512, center (256,256) → [0,512)
        assertTrue(DungeonScaling.isInsideNodeTile(256, 256, 256, 256, 512));
        assertTrue(DungeonScaling.isInsideNodeTile(0, 511.9, 256, 256, 512));
        assertFalse(DungeonScaling.isInsideNodeTile(512, 256, 256, 256, 512));
        assertFalse(DungeonScaling.isInsideNodeTile(-0.1, 256, 256, 256, 512));
        assertFalse(DungeonScaling.isInsideNodeTile(700, 700, 256, 256, 512));
    }

    @Test
    void dungeonGeometryUses512NodeAndOppositeSideSpawns() {
        assertEquals(512, DungeonConstants.NODE_AREA_SIZE);
        assertEquals(2048, DungeonConstants.MAP_USABLE_SIZE);
        assertEquals(4096, DungeonConstants.REGION_SIZE);
        assertEquals(1024, DungeonConstants.MAP_BORDER_PADDING);

        DungeonInstance instance = new DungeonInstance(java.util.UUID.randomUUID(), "test_stage", 0);
        assertEquals(1280, instance.getNodeSpawnPos("A").getX());
        assertEquals(1152, instance.getPlayerSpawnPos("A").getX());
        assertEquals(1152, instance.getPlayerSpawnPos("A").getZ());
        assertEquals(1408, instance.getEnemySpawnPos("A").getX());
        assertEquals(1408, instance.getEnemySpawnPos("A").getZ());
    }

    @Test
    void nodeTrackingViewContainsOnlyItsOwn32By32Chunks() {
        var center = new net.minecraft.world.level.ChunkPos(-16, 16);
        var vanilla = new net.minecraft.server.level.ChunkTrackingView.Positioned(center, 32);
        var view = new NodeChunkTrackingView(vanilla, DungeonNodeBoundary.tile(center.toLong()));
        var tracked = new java.util.HashSet<net.minecraft.world.level.ChunkPos>();
        view.forEach(tracked::add);
        assertEquals(32 * 32, tracked.size());
        assertTrue(view.contains(-32, 0));
        assertTrue(view.contains(-1, 31));
        assertFalse(view.contains(0, 16));
        assertFalse(view.contains(-33, 16));
        assertFalse(view.contains(-16, 32));
    }
}
