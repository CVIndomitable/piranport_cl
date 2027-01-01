package com.piranport.client;

import com.piranport.network.BattleReportPayload;

import java.util.ArrayList;
import java.util.List;

/** 同一目标、同一武器的紧邻命中归入同一轮。只刷新该行图标及停留时间。 */
final class BattleReportFeed {
    static final int HOLD = 50;
    static final int FADE = 6;
    private static final int MERGE_GAP = 10;
    private static final int LIMIT = 3;

    record Row(BattleReportPayload report, int updated) {
        int alpha(int now) {
            int left = HOLD + FADE - (now - updated);
            return Math.clamp(left * 255 / FADE, 0, 255);
        }

        boolean accepts(BattleReportPayload next, int now) {
            return now - updated <= MERGE_GAP && report.targetId() == next.targetId()
                    && report.weapon() == next.weapon() && (report.flags() & BattleReportPayload.FINISH) == 0;
        }
    }

    private final List<Row> rows = new ArrayList<>(LIMIT);

    void accept(BattleReportPayload incoming, int now) {
        // 兼容旧服务端的投枪战果包，整条忽略，避免挤掉其他武器的勋带。
        if (incoming.weapon() == BattleReportPayload.Weapon.SPEAR) return;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (row.accepts(incoming, now)) {
                rows.set(i, new Row(row.report.merge(incoming), now));
                return;
            }
        }
        if (rows.size() >= LIMIT) rows.removeLast();
        rows.addFirst(new Row(incoming, now));
    }

    List<Row> visible(int now) {
        rows.removeIf(row -> row.alpha(now) == 0);
        return rows;
    }

    void clear() { rows.clear(); }
}
