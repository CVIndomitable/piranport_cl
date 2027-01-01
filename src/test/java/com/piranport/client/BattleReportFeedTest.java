package com.piranport.client;

import com.piranport.network.BattleReportPayload;
import com.piranport.network.BattleReportPayload.Weapon;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BattleReportFeedTest {
    private final BattleReportFeed feed = new BattleReportFeed();

    private static BattleReportPayload hit(int target, Weapon weapon, int count, float damage, int flags) {
        return new BattleReportPayload(target, Component.literal("目标" + target), weapon, count, damage, flags);
    }

    @Test
    void aggregateOneSalvoAndKeepEffectWithoutMixingTargetsOrWeapons() {
        feed.accept(hit(1, Weapon.SHELL, 2, 8, BattleReportPayload.FIRE), 20);
        feed.accept(hit(2, Weapon.SHELL, 1, 2, 0), 22);
        feed.accept(hit(1, Weapon.TORPEDO, 1, 5, 0), 23);
        feed.accept(hit(1, Weapon.SHELL, 1, 4, BattleReportPayload.SUNK), 25);
        var rows = feed.visible(25);
        assertEquals(3, rows.size());
        assertEquals(Weapon.TORPEDO, rows.getFirst().report().weapon());
        assertEquals(2, rows.get(1).report().targetId());
        assertEquals(hit(1, Weapon.SHELL, 3, 12, BattleReportPayload.FIRE | BattleReportPayload.SUNK), rows.getLast().report());
    }

    @Test
    void separateVolleysAndExpireAfterLastHit() {
        feed.accept(hit(1, Weapon.OVERPEN, 1, .5f, 0), 0);
        feed.accept(hit(1, Weapon.OVERPEN, 2, 1, 0), 10);
        feed.accept(hit(1, Weapon.OVERPEN, 1, 0, 0), 21);
        assertEquals(2, feed.visible(21).size());
        var row = feed.visible(21).getLast();
        assertEquals(1.5f, row.report().damage());
        assertEquals(255, row.alpha(60));
        assertTrue(row.alpha(64) > 0 && row.alpha(64) < 255);
        assertEquals(1, feed.visible(66).size());
        assertTrue(feed.visible(77).isEmpty());
    }

    @Test
    void boundBurstAndClearWorld() {
        for (int i = 0; i < 50; i++) feed.accept(hit(i, Weapon.GUN, 1, 1, 0), i);
        assertEquals(3, feed.visible(50).size());
        assertEquals(49, feed.visible(50).getFirst().report().targetId());
        feed.clear();
        assertTrue(feed.visible(0).isEmpty());
    }

    @Test
    void gungnirNeverShowsOrDisplacesRibbons() {
        var shell = hit(1, Weapon.SHELL, 1, 4, 0);
        feed.accept(shell, 0);
        for (int flags : List.of(0, BattleReportPayload.SUNK, BattleReportPayload.DOWNED)) {
            feed.accept(hit(2, Weapon.SPEAR, 1, 10, flags), 1);
            BattleReportHud.drawRow((x1, y1, x2, y2, color) -> fail("投枪不显示勋带"),
                    Weapon.SPEAR, flags, 200, 0, 255);
        }
        assertEquals(List.of(new BattleReportFeed.Row(shell, 0)), feed.visible(1));
    }

    @Test
    void oldKillFlagFallsBackToSunkWithoutAddingAnotherMedal() {
        assertEquals(BattleReportPayload.SUNK, hit(1, Weapon.SHELL, 1, 2, 16).flags());
        assertEquals(BattleReportPayload.DOWNED, hit(1, Weapon.SHELL, 1, 2, 16 | BattleReportPayload.DOWNED).flags());
    }

    @Test
    void rocketsMergeWithMissilesEvenForLegacyReports() {
        feed.accept(hit(1, Weapon.MISSILE, 1, 5, 0), 10);
        feed.accept(hit(1, Weapon.ROCKET, 2, 6, BattleReportPayload.SUNK), 12);
        assertEquals(List.of(new BattleReportFeed.Row(hit(1, Weapon.MISSILE, 3, 11, BattleReportPayload.SUNK), 12)),
                feed.visible(12));
    }

    @Test
    void renderOnlyCompactDistinctIconsWithinRightMargin() {
        var patterns = new HashSet<String>();
        int[] shell = null, missile = null;
        for (Weapon weapon : Weapon.values()) {
            if (weapon == Weapon.SPEAR) continue;
            int[] pixels = new int[32 * 20];
            BattleReportHud.drawRow((x1, y1, x2, y2, color) -> {
                for (int y = y1; y < y2; y++) {
                    Arrays.fill(pixels, y * 32 + x1, y * 32 + x2, color);
                }
            }, weapon, 0, 32, 0, 255);
            if (weapon == Weapon.RAILGUN) {
                assertArrayEquals(shell, pixels);
            } else if (weapon == Weapon.ROCKET) {
                assertArrayEquals(missile, pixels);
            } else {
                if (weapon == Weapon.SHELL) shell = pixels;
                if (weapon == Weapon.MISSILE) missile = pixels;
                assertTrue(patterns.add(Arrays.toString(pixels)), weapon.name());
            }
        }

        var finishes = new HashSet<String>();
        for (int flag : List.of(BattleReportPayload.SUNK, BattleReportPayload.DOWNED)) {
            int[] icon = new int[32 * 20];
            BattleReportHud.drawRow((x1, y1, x2, y2, color) -> {
                if (x1 < 35) return;
                for (int y = y1; y < y2; y++) {
                    Arrays.fill(icon, y * 32 + x1 - 35, y * 32 + x2 - 35, color);
                }
            }, Weapon.SHELL, flag, 67, 0, 255);
            assertTrue(finishes.add(Arrays.toString(icon)));
            if (flag == BattleReportPayload.SUNK) {
                // 船底每向下一个像素就向右一个像素，水位处船身连续，下面留空。
                for (int step = 0; step <= 7; step++) {
                    int edge = (9 + step) * 32 + 8 + step;
                    assertEquals(0xfff4d6, icon[edge] & 0xffffff);
                    assertNotEquals(0xfff4d6, icon[edge - 1] & 0xffffff);
                }
                for (int x = 15; x < 24; x++) assertEquals(0xfff4d6, icon[16 * 32 + x] & 0xffffff);
                for (int x = 8; x < 24; x++) assertNotEquals(0xfff4d6, icon[17 * 32 + x] & 0xffffff);
            }
        }
        var starts = new ArrayList<Integer>();
        BattleReportHud.drawRow((x1, y1, x2, y2, color) -> {
            assertTrue(x1 >= 160 && x2 <= 312 && y1 >= 48 && y2 <= 68);
            if (x2 - x1 == 32 && y2 - y1 == 20) starts.add(x1);
        }, Weapon.BOMB, BattleReportPayload.CRITICAL | BattleReportPayload.FIRE | BattleReportPayload.SUNK,
                312, 48, 255);
        assertEquals(List.of(280, 245, 210, 175), starts);
    }
}
