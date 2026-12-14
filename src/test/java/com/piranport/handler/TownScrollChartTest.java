package com.piranport.handler;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TownScrollChartTest {
    @Test
    void teamSharingExcludesOtherNodesAndPlayersInTransit() {
        assertTrue(TownScrollChart.sharesTile(-1L, -1L, -1L));
        assertFalse(TownScrollChart.sharesTile(-1L, 2L, 2L));
        assertFalse(TownScrollChart.sharesTile(-1L, -1L, 2L));
        assertFalse(TownScrollChart.sharesTile(-1L, 2L, -1L));
    }

    @Test
    void nodeEdgesDoNotWrapAndSpawnsAreOpposite() {
        assertEquals(-128, TownScrollChart.coordinate(-256));
        assertEquals(-64, TownScrollChart.coordinate(-128));
        assertEquals(0, TownScrollChart.coordinate(0));
        assertEquals(64, TownScrollChart.coordinate(128));
        assertEquals(127, TownScrollChart.coordinate(255.9));
    }

    @Test
    void bonusOnlyExtendsEquippedRadarWithinSimulationLimit() {
        assertEquals(0, TownScrollChart.effectiveRange(0, 16, 120));
        assertEquals(48, TownScrollChart.effectiveRange(32, 16, 120));
        assertEquals(56, TownScrollChart.effectiveRange(64, 16, 56));
    }

    @Test
    void echoesExpireAfterOneScanPeriod() {
        for (int period : new int[]{20, 40}) {
            var scan = new ChartEchoes.Scan(100, period, java.util.List.of(7));
            assertTrue(scan.at(99).isEmpty());
            assertEquals(java.util.List.of(7), scan.at(100 + period));
            assertTrue(scan.at(101 + period).isEmpty());
        }
    }

    @Test
    void seaHasAnOpaqueGrid() {
        byte[] pixels = new byte[128 * 128];
        TownScrollChart.drawSea(pixels);
        for (byte pixel : pixels) assertNotEquals(0, pixel);
        assertNotEquals(pixels[0], pixels[129]);
        assertEquals(pixels[0], pixels[128 + 16]);
    }
}
