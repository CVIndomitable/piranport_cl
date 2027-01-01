package com.piranport.client;

import com.piranport.network.BattleReportPayload;
import com.piranport.network.BattleReportPayload.Weapon;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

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
    void formatPartialAndVerySmallDamage() {
        assertEquals("0", BattleReportHud.formatDamage(0));
        assertEquals("<0.1", BattleReportHud.formatDamage(.01f));
        assertEquals("1.5", BattleReportHud.formatDamage(1.5f));
        assertEquals("12", BattleReportHud.formatDamage(12));
    }
}
