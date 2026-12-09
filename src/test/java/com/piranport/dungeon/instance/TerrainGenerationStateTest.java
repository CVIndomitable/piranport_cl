package com.piranport.dungeon.instance;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 验证分帧游标和存档恢复，不启动完整 Minecraft 世界。 */
class TerrainGenerationStateTest {
    @Test
    void progressBarTracksChunkPreparation() {
        assertEquals("[..........]", TerrainGenerationPipeline.progressBar(0));
        assertEquals("[|||||.....]", TerrainGenerationPipeline.progressBar(0.5));
        assertEquals("[||||||||||]", TerrainGenerationPipeline.progressBar(1));
    }

    @Test
    void progressesInOrderAndDoesNotSkipPhase() {
        var state = new TerrainGenerationState();
        state.initialize(256, 256, 42L, 3);
        assertEquals(TerrainGenerationState.Phase.BASE, state.phase());
        state.advance(8192);
        assertEquals(8192, state.cursor());
        state.nextPhase();
        assertEquals(TerrainGenerationState.Phase.FEATURES, state.phase());
        assertEquals(0, state.cursor());
    }

    @Test
    void serializedCursorResumesAndReadyIsTerminal() {
        var source = new TerrainGenerationState();
        source.initialize(-10, 20, 123L, 5);
        source.advance(99);
        CompoundTag tag = source.save(new CompoundTag(), null);
        var restored = TerrainGenerationState.load(tag, null);
        assertTrue(restored.initialized());
        assertEquals(99, restored.cursor());
        assertEquals(-10, restored.startX());
        assertEquals(5, restored.terrainOrdinal());
        restored.markReady();
        restored.nextPhase();
        assertEquals(TerrainGenerationState.Phase.READY, restored.phase());
    }

    @Test
    void nodeBaseProgressSurvivesReloadWithoutRestarting() {
        var state = new TerrainGenerationState();
        state.initializeNode(256, 768, 42L, 2, false, false);
        assertEquals(TerrainGenerationState.Phase.BASE, state.phase());
        state.advance(12345);
        var restored = TerrainGenerationState.load(state.save(new CompoundTag(), null), null);
        restored.initializeNode(256, 768, 42L, 2, false, false);
        assertEquals(TerrainGenerationState.Phase.BASE, restored.phase());
        assertEquals(12345, restored.cursor());
    }

    @Test
    void legacyNodeSkipsBaseOnlyWhenSharedSeaExistsOrNodeWasEntered() {
        var oldNode = new TerrainGenerationState();
        oldNode.initializeNode(256, 256, 42L, 0, true, false);
        CompoundTag legacy = oldNode.save(new CompoundTag(), null);
        legacy.putInt("Version", 3);
        legacy.remove("NodeBasePlanned");

        var incomplete = TerrainGenerationState.load(legacy, null);
        incomplete.initializeNode(256, 256, 42L, 0, false, false);
        assertEquals(TerrainGenerationState.Phase.BASE, incomplete.phase());
        var completedSea = TerrainGenerationState.load(legacy, null);
        completedSea.initializeNode(256, 256, 42L, 0, true, false);
        assertEquals(TerrainGenerationState.Phase.FEATURES, completedSea.phase());
        var entered = TerrainGenerationState.load(legacy, null);
        entered.initializeNode(256, 256, 42L, 0, false, true);
        assertEquals(TerrainGenerationState.Phase.FEATURES, entered.phase());
    }

    @Test
    void legacyProgressedNodeIsNeverReset() {
        var oldNode = new TerrainGenerationState();
        oldNode.initializeNode(256, 256, 42L, 0, true, false);
        oldNode.advance(12);
        CompoundTag legacy = oldNode.save(new CompoundTag(), null);
        legacy.putInt("Version", 3);
        legacy.remove("NodeBasePlanned");
        var restored = TerrainGenerationState.load(legacy, null);
        restored.initializeNode(256, 256, 42L, 0, false, false);
        assertEquals(TerrainGenerationState.Phase.FEATURES, restored.phase());
        assertEquals(12, restored.cursor());
    }

    @Test
    void completedLegacyNodeRemainsReadyWithoutRebuilding() {
        var oldNode = new TerrainGenerationState();
        oldNode.initializeNode(256, 256, 42L, 0, true, false);
        oldNode.markReady();
        CompoundTag legacy = oldNode.save(new CompoundTag(), null);
        legacy.putInt("Version", 3);
        legacy.remove("NodeBasePlanned");
        var restored = TerrainGenerationState.load(legacy, null);
        restored.initializeNode(256, 256, 42L, 0, true, true);
        assertEquals(TerrainGenerationState.Phase.READY, restored.phase());
    }

    @Test
    void entryViewIncludesBothSpawnsAndIsClippedToTheNode() {
        // 节点位于负坐标，地区边界仍与区块编号正确对齐。
        BlockPos center = new BlockPos(-256, 64, -256);
        BlockPos player = center.offset(-128, 0, -128);
        BlockPos enemies = center.offset(128, 0, 128);
        var normalView = TerrainGenerationPipeline.initialViewChunks(center, player, enemies, 8);
        assertEquals(564, normalView.cardinality());
        assertTrue(normalView.get(8 * 32 + 8));
        assertTrue(normalView.get(24 * 32 + 24));
        assertFalse(normalView.get(31));
        assertFalse(normalView.get(31 * 32));

        var maximumView = TerrainGenerationPipeline.initialViewChunks(center, player, enemies, 32);
        assertEquals(1024, maximumView.cardinality());
        assertEquals(1024, maximumView.length());
    }

    @Test
    void persistedEntryPreparationReusesOldProgressAndFillsOnlyTheLargerView() {
        BlockPos center = new BlockPos(256, 64, 256);
        BlockPos player = center.offset(-128, 0, -128);
        BlockPos enemies = center.offset(128, 0, 128);
        var state = new TerrainGenerationState();
        state.initializeNode(center.getX(), center.getZ(), 42L, 0, false, false);
        state.setStartViewDistance(8);
        state.advance(64);

        var originalView = TerrainGenerationPipeline.initialViewChunks(center, player, enemies, 8);
        state.removePreparedChunks(originalView);
        originalView.stream().forEach(state::prepareStartChunk);
        var restored = TerrainGenerationState.load(state.save(new CompoundTag(), null), null);
        assertEquals(8, restored.startViewDistance());
        assertEquals(TerrainGenerationState.Phase.BASE, restored.phase());
        assertEquals(1024 - 64 - originalView.cardinality(), restored.remainingChunks(1024));

        var sameView = TerrainGenerationPipeline.initialViewChunks(center, player, enemies, 8);
        restored.removePreparedChunks(sameView);
        assertTrue(sameView.isEmpty());

        var largerView = TerrainGenerationPipeline.initialViewChunks(center, player, enemies, 10);
        int fullLargerView = largerView.cardinality();
        restored.removePreparedChunks(largerView);
        assertFalse(largerView.isEmpty());
        assertTrue(largerView.cardinality() < fullLargerView);
    }

    @Test
    void nodeContains1024Chunks() {
        assertEquals(1024, TerrainGenerationPipeline.nodeChunkCount());
    }
}
