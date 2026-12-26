package com.xauusdpro99.data.candle;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

/** Deterministic synthetic fixtures, not real market performance evidence. */
public class NativeOhlcRecoveryPlannerTest {
    private static final CandleTimeframe TF = CandleTimeframe.M1;
    private static final long STEP = TF.durationMs;
    private static final long BASE = Math.floorDiv(1_700_000_000_000L, STEP) * STEP;
    private static Candle bar(long open, long received, String source) {
        return new Candle("XAUUSD", TF, open, 2000, 2002, 1998, 2001,
                1, 2, false, source, received);
    }
    private static List<Candle> bars(int first, int last, long received, String source) {
        List<Candle> result = new ArrayList<>();
        for (int i = first; i <= last; i++) result.add(bar(BASE + i * STEP, received, source));
        return result;
    }

    @Test public void bootstrapOnlyWhenNoValidatedAnchor() {
        long now = BASE + 310 * STEP;
        NativeOhlcRecoveryPlanner planner = new NativeOhlcRecoveryPlanner();
        assertEquals(1000, planner.plan(TF, new ArrayList<>(), now).limit);
        assertEquals(1000, planner.plan(TF, bars(0, 299, now, "EV candidate"), now).limit);
        assertEquals(1000, planner.plan(TF, Arrays.asList(bar(BASE, BASE, "BiQuote OHLC SQLite")), now).limit);
        assertEquals(16, planner.plan(TF, bars(0, 299, now, "BiQuote OHLC SQLite"), now).limit);
    }

    @Test public void normalRollingRequestUsesSixteenNotOneThousand() {
        NativeOhlcRecoveryPlanner planner = new NativeOhlcRecoveryPlanner();
        long now = BASE + 301 * STEP;
        List<Candle> cache = bars(0, 299, now - STEP, "BiQuote OHLC SQLite");
        NativeOhlcRecoveryPlanner.Plan plan = planner.plan(TF, cache, now);
        assertEquals(NativeOhlcRecoveryPlanner.Mode.INCREMENTAL, plan.mode);
        assertEquals(16, plan.limit);
        assertEquals(1, plan.elapsedTailSlots);
        // 98.4% fewer requested rows than previous limit (not measured bytes or latency).
        assertEquals(984, CandleEngine.REQUEST_LIMIT - plan.limit);
    }

    @Test public void disconnectReconnectGapDedupAndFreshnessAreRealEngineProperties() {
        NativeOhlcRecoveryPlanner planner = new NativeOhlcRecoveryPlanner();
        CandleEngine engine = new CandleEngine(TF);
        long before = BASE + 300 * STEP;
        engine.restoreNativeHistory(bars(0, 299, before, "BiQuote OHLC SQLite"), before);
        assertEquals(CandleEngine.SourceStatus.STALE, engine.snapshot(before).sourceStatus);
        engine.markUnavailable("synthetic disconnect");
        long now = BASE + 350 * STEP;
        NativeOhlcRecoveryPlanner.Plan recovery = planner.plan(TF, engine.snapshot(now).closed, now);
        assertEquals(NativeOhlcRecoveryPlanner.Mode.RECOVERY, recovery.mode);
        assertEquals(54, recovery.limit);
        assertEquals(50, recovery.elapsedTailSlots);
        // A failed network call has no observation, cannot consume repair or make LIVE.
        assertEquals(recovery.limit, planner.plan(TF, engine.snapshot(now).closed, now).limit);
        assertEquals(CandleEngine.SourceStatus.STALE, engine.snapshot(now).sourceStatus);
        List<Candle> response = bars(296, 349, now, "BiQuote OHLC REST");
        response.add(bar(BASE + 349 * STEP, now, "BiQuote OHLC REST")); // duplicate
        response.add(bar(BASE + 352 * STEP, now, "BiQuote OHLC REST")); // future
        response.add(bar(BASE + 300 * STEP, now, "EV candidate")); // foreign
        NativeOhlcRecoveryPlanner.Observation seen = planner.observe(TF, recovery, response, now);
        assertEquals(54, seen.validUniqueClosed);
        assertEquals(50, seen.newTailRows);
        assertTrue(seen.repairAttemptRecorded);
        engine.replaceFromServer(response, now, "BiQuote OHLC REST");
        CandleEngine.Snapshot merged = engine.snapshot(now);
        assertEquals(CandleEngine.SourceStatus.LIVE, merged.sourceStatus);
        assertEquals(300, merged.closed.size());
        assertEquals(0, merged.gapCount);
        assertEquals(BASE + 349 * STEP, merged.lastCandleOpenTimeMs);
        assertEquals(BASE + 50 * STEP, merged.closed.get(0).openTimeMs);
        assertEquals(16, planner.plan(TF, merged.closed, now + STEP).limit);
    }

    @Test public void interiorGapProbeCountsOnlyReturnedRowsAndLeavesUnreturnedGap() {
        NativeOhlcRecoveryPlanner planner = new NativeOhlcRecoveryPlanner();
        long now = BASE + 300 * STEP;
        List<Candle> cache = bars(0, 249, now, "BiQuote OHLC SQLite");
        cache.addAll(bars(255, 299, now, "BiQuote OHLC SQLite")); // 5 uncertain slots
        NativeOhlcRecoveryPlanner.Plan plan = planner.plan(TF, cache, now);
        assertEquals(1, plan.unconfirmedInteriorGaps);
        assertEquals(54, plan.limit);
        List<Candle> partial = bars(252, 299, now, "BiQuote OHLC REST");
        NativeOhlcRecoveryPlanner.Observation seen = planner.observe(TF, plan, partial, now);
        assertEquals(3, seen.returnedInteriorGapRows);
        CandleEngine engine = new CandleEngine(TF);
        engine.restoreNativeHistory(cache, now);
        engine.replaceFromServer(partial, now, "BiQuote OHLC REST");
        assertEquals(1, engine.snapshot(now).gapCount);
        assertEquals(298, engine.snapshot(now).closed.size());
        // A narrowed gap is a new recovery question. Retry immediately after
        // partial progress, then cool down only when the same hole persists.
        NativeOhlcRecoveryPlanner.Plan narrowed =
                planner.plan(TF, engine.snapshot(now).closed, now + STEP);
        assertTrue(narrowed.limit > 16);
        planner.observe(TF, narrowed, partial, now + STEP);
        assertEquals(16, planner.plan(TF, engine.snapshot(now).closed, now + 2 * STEP).limit);
    }

    @Test public void holidayLikeNoProgressUsesCooldownButReopeningReplans() {
        NativeOhlcRecoveryPlanner planner = new NativeOhlcRecoveryPlanner();
        long now = BASE + 3_000 * STEP;
        List<Candle> cache = bars(0, 299, BASE + 300 * STEP, "BiQuote OHLC SQLite");
        NativeOhlcRecoveryPlanner.Plan first = planner.plan(TF, cache, now);
        assertEquals(1000, first.limit); // bounded recovery only, no promise of completeness
        List<Candle> stale = bars(284, 299, now, "BiQuote OHLC REST");
        assertTrue(planner.observe(TF, first, stale, now).repairAttemptRecorded);
        NativeOhlcRecoveryPlanner.Plan quiet = planner.plan(TF, cache, now + STEP);
        assertEquals(16, quiet.limit);
        assertEquals(NativeOhlcRecoveryPlanner.Mode.COOLDOWN, quiet.mode);
        assertEquals(1000, planner.plan(TF, cache, now + NativeOhlcRecoveryPlanner.TAIL_RETRY_MS).limit);
        // A real new anchor triggers a new bounded repair immediately after overlap poll.
        long reopened = now + 2 * STEP;
        List<Candle> reconnect = bars(3000, 3001, reopened, "BiQuote OHLC REST");
        NativeOhlcRecoveryPlanner.Observation recovered = planner.observe(TF, quiet, reconnect, reopened);
        assertEquals(2, recovered.newTailRows);
        cache.addAll(reconnect);
        assertEquals(1000, planner.plan(TF, cache, reopened).limit);
    }

    @Test public void invalidEmptyAndOlderResponsesDoNotConsumeTailRepair() {
        NativeOhlcRecoveryPlanner planner = new NativeOhlcRecoveryPlanner();
        long now = BASE + 500 * STEP;
        List<Candle> cache = bars(0, 299, BASE + 300 * STEP, "BiQuote OHLC SQLite");
        NativeOhlcRecoveryPlanner.Plan p = planner.plan(TF, cache, now);
        assertFalse(planner.observe(TF, p, new ArrayList<>(), now).repairAttemptRecorded);
        assertFalse(planner.observe(TF, p, bars(480, 499, now, "BiQuote OHLC SQLite"), now).repairAttemptRecorded);
        assertFalse(planner.observe(TF, p, bars(480, 499, now, "EV candidate"), now).repairAttemptRecorded);
        assertFalse(planner.observe(TF, p, bars(100, 110, now, "BiQuote OHLC REST"), now).repairAttemptRecorded);
        assertTrue(planner.plan(TF, cache, now).limit > 16);
    }

    @Test public void shallowCacheGetsBoundedDepthProbeNotFullRefetch() {
        NativeOhlcRecoveryPlanner planner = new NativeOhlcRecoveryPlanner();
        long now = BASE + 300 * STEP;
        List<Candle> shallow = bars(290, 299, now, "BiQuote OHLC SQLite");
        NativeOhlcRecoveryPlanner.Plan plan = planner.plan(TF, shallow, now);
        assertEquals(304, plan.limit);
        assertEquals(290, plan.retainedDepthDeficit);
        NativeOhlcRecoveryPlanner.Observation seen =
                planner.observe(TF, plan, bars(280, 299, now, "BiQuote OHLC REST"), now);
        assertEquals(10, seen.returnedOlderRows);
        assertTrue(seen.repairAttemptRecorded);
        assertEquals(16, planner.plan(TF, shallow, now).limit);
    }

    @Test public void independentTimeframesDoNotShareCooldown() {
        NativeOhlcRecoveryPlanner planner = new NativeOhlcRecoveryPlanner();
        long now = BASE + 3000 * STEP;
        List<Candle> m1 = bars(0, 299, BASE + 300 * STEP, "BiQuote OHLC SQLite");
        NativeOhlcRecoveryPlanner.Plan m1Plan = planner.plan(TF, m1, now);
        planner.observe(TF, m1Plan, bars(284, 299, now, "BiQuote OHLC REST"), now);
        CandleTimeframe h4 = CandleTimeframe.H4;
        long h4Open = (Math.floorDiv(BASE, h4.durationMs) - 10) * h4.durationMs;
        Candle h4Bar = new Candle("XAUUSD", h4, h4Open, 2000, 2002, 1998, 2001, 1, 2,
                false, "BiQuote OHLC SQLite", h4Open + h4.durationMs);
        assertEquals(16, planner.plan(TF, m1, now + STEP).limit);
        assertTrue(planner.plan(h4, Arrays.asList(h4Bar), now + STEP).limit > 16);
    }
}
