package com.piranport.handler;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TownScrollChartTest {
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
    void seaHasAnOpaqueGrid() {
        byte[] pixels = new byte[128 * 128];
        TownScrollChart.drawSea(pixels);
        for (byte pixel : pixels) assertNotEquals(0, pixel);
        assertNotEquals(pixels[0], pixels[129]);
        assertEquals(pixels[0], pixels[128 + 16]);
    }
}
