package com.xauusdpro99.data.candle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableSet;
import java.util.Set;
import java.util.TreeSet;

/**
 * Plans the documented BiQuote recent-window limit, never a presumed trading
 * calendar or unsupported start/end query. Only validated native closed
 * records count as cache/response anchors. A time gap is an unconfirmed
 * discontinuity (it may be a market closure); it does not create candles.
 *
 * All calls run on MultiTimeframeEngine's owner worker. This class doesn't
 * change the candle engine, SQL store, source status, or signal freshness.
 */
public final class NativeOhlcRecoveryPlanner {
    public static final int OVERLAP = 16; // includes current running bar + revision overlap
    private static final int RECOVERY_MARGIN = 4;
    static final long TAIL_RETRY_MS = 15 * 60_000L;
    static final long GAP_RETRY_MS = 6 * 60 * 60_000L;

    public enum Mode { BOOTSTRAP, INCREMENTAL, RECOVERY, COOLDOWN }

    private static final class Gap {
        final long firstOpen;
        final long nextKnownOpen;
        Gap(long firstOpen, long nextKnownOpen) {
            this.firstOpen = firstOpen;
            this.nextKnownOpen = nextKnownOpen;
        }
    }

    private static final class GapAttempt {
        final long nextKnownOpen;
        final long atMs;
        GapAttempt(long nextKnownOpen, long atMs) {
            this.nextKnownOpen = nextKnownOpen;
            this.atMs = atMs;
        }
    }

    private static final class State {
        long tailAnchor;
        long tailAttemptAt;
        long depthAttemptAt;
        final Map<Long, GapAttempt> gapAttemptAt = new HashMap<>();
    }

    public static final class Plan {
        public final CandleTimeframe timeframe;
        public final int limit;
        public final Mode mode;
        public final long newestCacheOpenMs;
        /** Wall-clock slots, not a proven count of missing market candles. */
        public final long elapsedTailSlots;
        public final int unconfirmedInteriorGaps;
        public final int retainedDepthDeficit;
        private final long plannedAtMs;
        private final boolean probesTail;
        private final boolean probesDepth;
        private final List<Gap> probes;
        private final NavigableSet<Long> cachedKeys;

        private Plan(CandleTimeframe timeframe, int limit, Mode mode, long newestCacheOpenMs,
                     long elapsedTailSlots, int gaps, long plannedAtMs, boolean probesTail,
                     boolean probesDepth, List<Gap> probes, NavigableSet<Long> cachedKeys) {
            this.timeframe = timeframe;
            this.limit = limit;
            this.mode = mode;
            this.newestCacheOpenMs = newestCacheOpenMs;
            this.elapsedTailSlots = elapsedTailSlots;
            this.unconfirmedInteriorGaps = gaps;
            this.retainedDepthDeficit = CandleEngine.RETAIN_CLOSED - cachedKeys.size();
            this.plannedAtMs = plannedAtMs;
            this.probesTail = probesTail;
            this.probesDepth = probesDepth;
            this.probes = Collections.unmodifiableList(new ArrayList<>(probes));
            this.cachedKeys = new TreeSet<>(cachedKeys); // private copy, never mutated after construction
        }

        @Override public String toString() {
            return "mode=" + mode + "; limit=" + limit + "; cacheNewest=" + newestCacheOpenMs
                    + "; elapsedTailSlotsUnconfirmed=" + elapsedTailSlots
                    + "; interiorGapsUnconfirmed=" + unconfirmedInteriorGaps
                    + "; interiorProbes=" + probes.size() + "; retainedDepthDeficit=" + retainedDepthDeficit
                    + "; depthProbe=" + probesDepth;
        }
    }

    /** Counts returned valid rows, not invented candles or confirmed exchange sessions. */
    public static final class Observation {
        public final int validUniqueClosed;
        public final int newTailRows;
        public final int returnedInteriorGapRows;
        public final int returnedOlderRows;
        public final long newestResponseOpenMs;
        public final boolean repairAttemptRecorded;

        private Observation(int valid, int tail, int interior, int older, long newest, boolean recorded) {
            validUniqueClosed = valid;
            newTailRows = tail;
            returnedInteriorGapRows = interior;
            returnedOlderRows = older;
            newestResponseOpenMs = newest;
            repairAttemptRecorded = recorded;
        }

        @Override public String toString() {
            return "validUniqueClosed=" + validUniqueClosed + "; newTailRows=" + newTailRows
                    + "; returnedInteriorGapRows=" + returnedInteriorGapRows
                    + "; returnedOlderRows=" + returnedOlderRows + "; newestResponseOpenMs=" + newestResponseOpenMs
                    + "; repairAttemptRecorded=" + repairAttemptRecorded;
        }
    }

    private final EnumMap<CandleTimeframe, State> states = new EnumMap<>(CandleTimeframe.class);

    public synchronized Plan plan(CandleTimeframe tf, List<Candle> cached, long nowMs) {
        requireNative(tf, nowMs);
        NavigableSet<Long> keys = validatedKeys(tf, cached, nowMs, false);
        // Bound planner memory and entries to the actual native chart retention.
        while (keys.size() > CandleEngine.RETAIN_CLOSED) keys.pollFirst();
        State state = states.computeIfAbsent(tf, ignored -> new State());
        if (keys.isEmpty()) {
            state.gapAttemptAt.clear();
            return new Plan(tf, CandleEngine.REQUEST_LIMIT, Mode.BOOTSTRAP, 0, 0, 0,
                    nowMs, false, false, Collections.emptyList(), keys);
        }

        long newest = keys.last();
        long lastClosedOpen = Math.floorDiv(nowMs, tf.durationMs) * tf.durationMs - tf.durationMs;
        long tailSlots = Math.max(0L, Math.floorDiv(lastClosedOpen - newest, tf.durationMs));
        int tailLimit = boundedLimit(tailSlots);
        // Normal short recovery already fits in the routine overlap. Avoid repeatedly
        // re-fetching a large stale tail during provider closures, while still polling
        // the overlap. A changed anchor immediately clears the tail cooldown.
        boolean wideTail = tailLimit > OVERLAP;
        boolean tailProbe = wideTail && (state.tailAnchor != newest
                || elapsed(nowMs, state.tailAttemptAt, TAIL_RETRY_MS));
        int limit = tailProbe ? tailLimit : OVERLAP;
        List<Gap> probes = new ArrayList<>();
        Set<Long> gapStarts = new HashSet<>();
        Long previous = null;
        for (long key : keys) {
            if (previous != null && key - previous > tf.durationMs) {
                long start = previous + tf.durationMs;
                gapStarts.add(start);
                GapAttempt lastAttempt = state.gapAttemptAt.get(start);
                if (lastAttempt == null || lastAttempt.nextKnownOpen != key
                        || elapsed(nowMs, lastAttempt.atMs, GAP_RETRY_MS)) {
                    probes.add(new Gap(start, key));
                    long slots = Math.max(0L, Math.floorDiv(lastClosedOpen - start, tf.durationMs) + 1L);
                    limit = Math.max(limit, boundedLimit(slots));
                }
            }
            previous = key;
        }
        state.gapAttemptAt.keySet().retainAll(gapStarts);
        // A verified shallow cache is a chart-depth deficit, not evidence of
        // missing market slots. Probe a bounded recent window occasionally so
        // a partly populated database can catch up without waiting 300 closes.
        if (keys.size() >= CandleEngine.RETAIN_CLOSED) state.depthAttemptAt = 0;
        boolean shallow = keys.size() < CandleEngine.RETAIN_CLOSED;
        boolean depthProbe = shallow && gapStarts.isEmpty() && !wideTail
                && elapsed(nowMs, state.depthAttemptAt, GAP_RETRY_MS);
        if (depthProbe) limit = Math.max(limit, CandleEngine.RETAIN_CLOSED + RECOVERY_MARGIN);
        Mode mode = tailProbe || depthProbe || !probes.isEmpty() ? Mode.RECOVERY
                : wideTail || shallow || !gapStarts.isEmpty() ? Mode.COOLDOWN : Mode.INCREMENTAL;
        return new Plan(tf, limit, mode, newest, tailSlots, gapStarts.size(), nowMs, tailProbe,
                depthProbe, probes, keys);
    }

    /**
     * Record an attempt only on a nonempty validated native REST closed response.
     * Errors, malformed data, SQLite/candidate rows and running-only responses
     * never consume recovery. The engine/store still own merge and dedupe.
     */
    public synchronized Observation observe(CandleTimeframe tf, Plan plan, List<Candle> server, long nowMs) {
        requireNative(tf, nowMs);
        if (plan == null || plan.timeframe != tf)
            throw new IllegalArgumentException("Recovery plan/response mismatch");
        if (nowMs < plan.plannedAtMs) return new Observation(0, 0, 0, 0, 0, false);
        NavigableSet<Long> returned = validatedKeys(tf, server, nowMs, true);
        if (returned.isEmpty()) return new Observation(0, 0, 0, 0, 0, false);
        int tail = 0, interior = 0, older = 0;
        for (long t : returned) {
            if (plan.cachedKeys.contains(t)) continue;
            if (t > plan.newestCacheOpenMs) tail++;
            else if (!plan.cachedKeys.isEmpty() && t > plan.cachedKeys.first()) interior++;
            else older++;
        }
        State state = states.computeIfAbsent(tf, ignored -> new State());
        boolean responseReachesAnchor = returned.last() >= plan.newestCacheOpenMs;
        boolean recorded = false;
        if (responseReachesAnchor && plan.probesTail) {
            state.tailAnchor = plan.newestCacheOpenMs;
            state.tailAttemptAt = nowMs;
            recorded = true;
        }
        if (responseReachesAnchor && plan.probesDepth) {
            state.depthAttemptAt = nowMs;
            recorded = true;
        }
        for (Gap gap : plan.probes) {
            if (responseReachesAnchor || returned.ceiling(gap.firstOpen) != null
                    && returned.ceiling(gap.firstOpen) < gap.nextKnownOpen) {
                state.gapAttemptAt.put(gap.firstOpen, new GapAttempt(gap.nextKnownOpen, nowMs));
                recorded = true;
            }
        }
        return new Observation(returned.size(), tail, interior, older, returned.last(), recorded);
    }

    private static boolean elapsed(long now, long then, long interval) {
        return then <= 0 || now < then || now - then >= interval;
    }

    private static int boundedLimit(long slots) {
        if (slots >= CandleEngine.REQUEST_LIMIT - RECOVERY_MARGIN) return CandleEngine.REQUEST_LIMIT;
        return Math.max(OVERLAP, RECOVERY_MARGIN + (int) slots);
    }

    private static NavigableSet<Long> validatedKeys(CandleTimeframe tf, List<Candle> rows,
                                                    long nowMs, boolean restOnly) {
        NavigableSet<Long> keys = new TreeSet<>();
        if (rows == null) return keys;
        for (Candle c : rows) {
            if (c == null || c.timeframe != tf || c.isOpen || !CandleEngine.isValid(c, nowMs)
                    || c.receivedAtMs < c.closeTimeMs() || c.receivedAtMs > nowMs) continue;
            if (CandleEngine.nativeRest(c) || (!restOnly && "BiQuote OHLC SQLite".equals(c.source)))
                keys.add(c.openTimeMs);
        }
        return keys;
    }

    private static void requireNative(CandleTimeframe tf, long nowMs) {
        if (tf == null || !tf.nativeSupported || nowMs <= 0)
            throw new IllegalArgumentException("Native timeframe and positive epoch required");
    }
}
