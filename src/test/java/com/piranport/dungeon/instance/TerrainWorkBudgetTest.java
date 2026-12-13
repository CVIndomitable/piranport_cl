package com.piranport.dungeon.instance;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TerrainWorkBudgetTest {
    private static final int BASE = 8192;
    private static final long TARGET_NANOS = 50_000_000L;

    @Test
    void boostsOnlyAfterEnoughRecentFastTicks() {
        long[] tickTimes = new long[100];
        Arrays.fill(tickTimes, 20_000_000L);

        assertEquals(BASE, TerrainWorkBudget.startLimit(BASE, tickTimes, 9, TARGET_NANOS));
        assertEquals(2 * BASE, TerrainWorkBudget.startLimit(BASE, tickTimes, 10, TARGET_NANOS));

        // 当前 tick 已写入索引 0，九个 tick 之前的样本在索引 91。
        tickTimes[91] = 32_000_000L;
        assertEquals(3 * BASE / 2, TerrainWorkBudget.startLimit(BASE, tickTimes, 100, TARGET_NANOS));
        assertEquals(2 * BASE, TerrainWorkBudget.startLimit(BASE, tickTimes, 101, TARGET_NANOS));

        tickTimes[1] = 50_000_000L;
        assertEquals(BASE, TerrainWorkBudget.startLimit(BASE, tickTimes, 101, TARGET_NANOS));
    }

    @Test
    void boundsBonusByWindowAndHonorsConfiguredBase() {
        long[] tickTimes = new long[100];
        Arrays.fill(tickTimes, 20_000_000L);
        int windowBudget = TerrainWorkBudget.WINDOW * TerrainWorkBudget.CHUNK_COST;

        assertEquals(windowBudget, TerrainWorkBudget.startLimit(24_576, tickTimes, 15, TARGET_NANOS));
        assertEquals(65_536, TerrainWorkBudget.startLimit(65_536, tickTimes, 15, TARGET_NANOS));
        assertEquals(BASE, TerrainWorkBudget.startLimit(BASE, tickTimes, 15, TARGET_NANOS / 2));
    }

    @Test
    void limitsNewChunkRequestsAfterARecentMainThreadSpike() {
        long[] tickTimes = new long[100];
        Arrays.fill(tickTimes, 20_000_000L);
        assertEquals(4, TerrainWorkBudget.requestsPerTick(tickTimes, 20, TARGET_NANOS));
        tickTimes[11] = 30_000_000L;
        assertEquals(2, TerrainWorkBudget.requestsPerTick(tickTimes, 20, TARGET_NANOS));
        tickTimes[12] = 40_000_000L;
        assertEquals(1, TerrainWorkBudget.requestsPerTick(tickTimes, 20, TARGET_NANOS));
        assertEquals(1, TerrainWorkBudget.requestsPerTick(tickTimes, 9, TARGET_NANOS));
    }

    @Test
    void sharesSpendingWithoutGivingExtraBudgetToBackgroundWork() {
        var budget = new TerrainWorkBudget();

        assertEquals(BASE, budget.reserve(100, BASE));
        budget.release(BASE / 2);
        assertEquals(3 * BASE / 2, budget.reserve(100, 2 * BASE));
        budget.release(BASE / 2);
        assertEquals(0, budget.reserve(100, BASE));
        assertEquals(BASE / 2, budget.reserve(100, 2 * BASE));
        assertEquals(0, budget.reserve(100, 2 * BASE));
        assertEquals(BASE, budget.reserve(101, BASE));
    }

    @Test
    void rotatesInstancesAndDeduplicatesRepeatedRequests() {
        var queue = new TerrainRequestQueue<String, Integer>();
        queue.add("a", 1);
        queue.add("a", 1);
        queue.add("a", 2);
        queue.add("b", 3);
        assertEquals(1, queue.poll());
        queue.expire(1);
        queue.add("a", 2);
        queue.add("b", 3);
        assertEquals(3, queue.poll());
        assertEquals(2, queue.poll());
        org.junit.jupiter.api.Assertions.assertTrue(queue.isEmpty());
    }

    @Test
    void refreshingOneNodeDoesNotDiscardOrExtendAnotherNodesRequests() {
        var queue = new TerrainRequestQueue<String, Integer>();
        queue.add("team", 1);
        queue.add("team", 2);
        for (int tick = 0; tick < 10; tick++) {
            queue.add("team", 3);
            queue.expire(10);
        }
        assertEquals(1, queue.poll());
        queue.add("team", 3);
        queue.expire(10);
        assertEquals(3, queue.poll());
        org.junit.jupiter.api.Assertions.assertTrue(queue.isEmpty());
    }

    @Test
    void queuedStartsKeepOrderAcrossLoadChangesAndSlowStartsYield() {
        var budget = new TerrainWorkBudget();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        assertEquals(List.of(a, b), budget.admitStarts(List.of(a, b, c), 2, 0));
        assertEquals(2, budget.queueAhead(c));
        assertEquals(List.of(a), budget.admitStarts(List.of(c, b, a), 1, 1));
        assertEquals(1, budget.queueAhead(b));
        assertEquals(List.of(b), budget.admitStarts(List.of(a, b, c), 1, 100));
        assertEquals(List.of(c, a), budget.admitStarts(List.of(a, c), 2, 101));
        assertEquals(0, budget.queueAhead(a));
    }
}
