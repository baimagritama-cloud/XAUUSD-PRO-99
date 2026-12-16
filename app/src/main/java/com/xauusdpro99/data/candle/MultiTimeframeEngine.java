package com.xauusdpro99.data.candle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MultiTimeframeEngine {
    public interface Listener {
        void onUpdated(Map<CandleTimeframe, CandleEngine.Snapshot> snapshots);
        void onLog(String message);
    }

    private final EnumMap<CandleTimeframe, CandleEngine> engines = new EnumMap<>(CandleTimeframe.class);
    private final BiquoteOhlcClient client = new BiquoteOhlcClient();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService network = Executors.newFixedThreadPool(2);
    private final Listener listener;
    private final CandleStore store;

    public MultiTimeframeEngine(Listener listener) {
        this(null, listener);
    }

    public MultiTimeframeEngine(android.content.Context context, Listener listener) {
        this.listener = listener;
        this.store = context == null ? null : new CandleStore(context);
        for (CandleTimeframe tf : CandleTimeframe.values()) engines.put(tf, new CandleEngine(tf));
        for (CandleTimeframe tf : CandleTimeframe.values()) {
            if (!tf.nativeSupported && !tf.isAggregatedFromM1() && !tf.isAggregatedFromH4() && !tf.isAggregatedFromD1()) {
                engines.get(tf).markUnavailable("UNSUPPORTED — interval tidak tercantum pada dokumentasi BiQuote");
            }
        }
    }

    private final java.util.concurrent.atomic.AtomicBoolean automaticPending=new java.util.concurrent.atomic.AtomicBoolean();
    private final java.util.concurrent.atomic.AtomicLong lastLiveMinute=new java.util.concurrent.atomic.AtomicLong(-1);
    public void onLiveQuote(long receivedAtMs){
        if(receivedAtMs<=0)return;
        long minute=receivedAtMs/60000L, previous=lastLiveMinute.get();
        // Do not consume a minute boundary while an earlier refresh is still running.
        if(minute<=previous || !automaticPending.compareAndSet(false,true))return;
        if(!lastLiveMinute.compareAndSet(previous,minute)){
            automaticPending.set(false);
            return;
        }
        try{refreshAll(null);}catch(RuntimeException e){
            lastLiveMinute.compareAndSet(minute,previous);
            automaticPending.set(false);
            throw e;
        }
    }
    public void refreshAll() {
        if(!automaticPending.compareAndSet(false,true))return;
        try{refreshAll(null);}catch(RuntimeException e){automaticPending.set(false);throw e;}
    }
    public void refreshAll(java.util.function.Consumer<String> completion) {
        worker.execute(() -> {
            long started=android.os.SystemClock.elapsedRealtime();
            try {
            int responses=0, nonempty=0, failures=0;
            List<Candle> m1 = null;
            List<Candle> h4 = null;
            List<Candle> d1 = null;
            if (store != null) {
                for (CandleTimeframe tf : CandleTimeframe.values()) {
                    if (!tf.nativeSupported) continue;
                    try { engines.get(tf).restoreNativeHistory(store.loadNative(tf, CandleEngine.RETAIN_CLOSED, System.currentTimeMillis()), System.currentTimeMillis()); }
                    catch (Exception error) { listener.onLog(tf + ": SQLite restore failed: " + error.getMessage()); }
                }
            }
            // Only network reads overlap; all engine and SQLite mutations stay on the owner worker.
            EnumMap<CandleTimeframe, java.util.concurrent.Future<List<Candle>>> requests = new EnumMap<>(CandleTimeframe.class);
            for (CandleTimeframe tf : CandleTimeframe.values()) {
                if (!tf.nativeSupported) continue;
                requests.put(tf, network.submit(() -> {
                    long begin = android.os.SystemClock.elapsedRealtime();
                    try {
                        List<Candle> bars = client.fetch(tf);
                        android.util.Log.i("OhlcTiming", "OHLC_FETCH_MS=" + (android.os.SystemClock.elapsedRealtime()-begin) + " tf=" + tf + " bars=" + bars.size() + " result=OK");
                        return bars;
                    } catch (Exception error) {
                        android.util.Log.w("OhlcTiming", "OHLC_FETCH_MS=" + (android.os.SystemClock.elapsedRealtime()-begin) + " tf=" + tf + " result=ERROR");
                        throw error;
                    }
                }));
            }
            for (CandleTimeframe tf : CandleTimeframe.values()) {
                if (!tf.nativeSupported) continue;
                try {
                    List<Candle> bars = requests.get(tf).get();
                    responses++;
                    if(!bars.isEmpty())nonempty++;
                    long received = System.currentTimeMillis();
                    engines.get(tf).replaceFromServer(bars, received, "BiQuote OHLC REST (" + tf.biquoteInterval + ")");
                    if (store != null) {
                        try { store.saveNative(tf, bars, received); }
                        catch (Exception error) { listener.onLog(tf + ": SQLite save failed: " + error.getMessage()); }
                    }
                    if (tf == CandleTimeframe.M1) m1 = bars;
                    if (tf == CandleTimeframe.H4) h4 = bars;
                    if (tf == CandleTimeframe.D1) d1 = bars;
                    listener.onLog(tf + ": requested=" + CandleEngine.REQUEST_LIMIT + "; respons " + bars.size() + " bar; disimpan "
                            + engines.get(tf).snapshot(received).closed.size() + " candle tertutup.");
                } catch (Exception error) {
                    failures++;
                    engines.get(tf).markUnavailable("ERROR OHLC: " + error.getMessage());
                    listener.onLog(tf + ": gagal mengambil OHLC — " + error.getMessage());
                }
            }
            long now = System.currentTimeMillis();
            List<Candle> history = new ArrayList<>();
            if (store != null) {
                try { history.addAll(store.loadNative(CandleTimeframe.M1, 10000, now)); }
                catch (Exception error) { listener.onLog("M1: SQLite aggregation history failed: " + error.getMessage()); }
            }
            history.addAll(engines.get(CandleTimeframe.M1).snapshot(now).closed);
            if (m1 != null) history.addAll(m1);
            CandleEngine.Snapshot m1State = engines.get(CandleTimeframe.M1).snapshot(now);
            logAggregationDepth(CandleTimeframe.M1, mergeM1History(history, now), 900);
            if (!history.isEmpty()) {
                List<Candle> sorted = mergeM1History(history, now);
                for (CandleTimeframe tf : new CandleTimeframe[]{CandleTimeframe.M2, CandleTimeframe.M3}) {
                    List<Candle> aggregated = aggregateClosedM1(sorted, tf, now);
                    engines.get(tf).replaceAggregated(aggregated, now, "AGGREGATED dari BiQuote M1 REST/SQLite (bukan candle native)",
                            m1State.sourceStatus == CandleEngine.SourceStatus.LIVE ? m1State.lastResponseAtMs : 0);
                    listener.onLog(tf + ": hasil agregasi lengkap " + aggregated.size() + " candle.");
                }
            } else {
                engines.get(CandleTimeframe.M2).markUnavailable("UNAVAILABLE — data M1 tidak berhasil diambil");
                engines.get(CandleTimeframe.M3).markUnavailable("UNAVAILABLE — data M1 tidak berhasil diambil");
            }
            long h4Now = System.currentTimeMillis();
            List<Candle> h4History = new ArrayList<>();
            if (store != null) {
                try { h4History.addAll(store.loadNative(CandleTimeframe.H4, 10000, h4Now)); }
                catch (Exception error) { listener.onLog("H4: SQLite aggregation history failed: " + error.getMessage()); }
            }
            CandleEngine.Snapshot h4State = engines.get(CandleTimeframe.H4).snapshot(h4Now);
            h4History.addAll(h4State.closed);
            if (h4 != null) h4History.addAll(h4);
            logAggregationDepth(CandleTimeframe.H4, validatedNativeHistory(h4History, CandleTimeframe.H4, h4Now), 900);
            for (CandleTimeframe tf : new CandleTimeframe[]{CandleTimeframe.H8, CandleTimeframe.H12}) {
                List<Candle> aggregated = aggregateClosedH4(h4History, tf, h4Now);
                if (aggregated.isEmpty()) {
                    engines.get(tf).markUnavailable("Tidak ada kelompok H4 lengkap");
                } else {
                    engines.get(tf).replaceAggregated(aggregated, h4Now, "AGGREGATED dari BiQuote H4 REST/SQLite (UTC)",
                            h4State.sourceStatus == CandleEngine.SourceStatus.LIVE ? h4State.lastResponseAtMs : 0);
                }
                listener.onLog(tf + ": hasil agregasi H4 lengkap " + aggregated.size() + " candle.");
            }
            long weekNow = System.currentTimeMillis();
            List<Candle> dailyHistory = new ArrayList<>();
            if (store != null) {
                try { dailyHistory.addAll(store.loadNative(CandleTimeframe.D1, 10000, weekNow)); }
                catch (Exception error) { listener.onLog("D1: SQLite weekly history failed: " + error.getMessage()); }
            }
            dailyHistory.addAll(engines.get(CandleTimeframe.D1).snapshot(weekNow).closed);
            if (d1 != null) dailyHistory.addAll(d1);
            // Report validated source weekday distribution without changing weekly session semantics.
            java.util.TreeMap<Long, Candle> observedDays = new java.util.TreeMap<>();
            for (Candle c : dailyHistory) {
                if (c != null && c.timeframe == CandleTimeframe.D1 && !c.isOpen
                        && CandleEngine.isValid(c, weekNow) && c.receivedAtMs >= c.closeTimeMs()
                        && c.receivedAtMs <= weekNow
                        && ("BiQuote OHLC REST".equals(c.source) || "BiQuote OHLC SQLite".equals(c.source))) {
                    observedDays.put(c.openTimeMs, c);
                }
            }
            logAggregationDepth(CandleTimeframe.D1, new ArrayList<>(observedDays.values()), 1800);
            int[] weekdays = new int[7];
            for (long timestamp : observedDays.keySet()) {
                int weekday = (int) Math.floorMod(Math.floorDiv(timestamp, CandleTimeframe.D1.durationMs) + 3L, 7L);
                weekdays[weekday]++;
            }
            listener.onLog("W1 D1 UTC Mon-Sun=" + java.util.Arrays.toString(weekdays)
                    + "; unique=" + observedDays.size() + "; session calendar unverified");
            List<Candle> weekly = aggregateClosedD1(dailyHistory, weekNow);
            if (weekly.isEmpty()) {
                engines.get(CandleTimeframe.W1).markUnavailable("W1: tidak ada minggu D1 lengkap sesuai aturan UTC");
            } else {
                // Conservative historical approximation until provider session calendar is verified.
                engines.get(CandleTimeframe.W1).replaceAggregated(weekly, weekNow,
                        "AGGREGATED D1 Minggu-Jumat UTC; kalender sesi belum terverifikasi", 0);
            }
            listener.onLog("W1: " + weekly.size() + " minggu historis; kalender sesi belum terverifikasi.");
            Map<CandleTimeframe, CandleEngine.Snapshot> result = snapshotAll(System.currentTimeMillis());
            for (CandleTimeframe tf : CandleTimeframe.values()) {
                CandleEngine.Snapshot state = result.get(tf);
                listener.onLog("OHLC COVERAGE " + tf + ": " + state.closed.size() + "/" + CandleEngine.RETAIN_CLOSED
                        + "; missing=" + (CandleEngine.RETAIN_CLOSED - state.closed.size())
                        + "; rejected=" + state.rejectedCount + "; gaps=" + state.gapCount
                        + "; status=" + state.sourceStatus + "; kind=" + state.kind);
            }
            listener.onUpdated(result);
            if(completion!=null)completion.accept("responses="+responses+";nonempty="+nonempty+";failures="+failures);
            long elapsed = android.os.SystemClock.elapsedRealtime()-started;
            android.util.Log.i("OhlcTiming", "OHLC_REFRESH_LATENCY_MS="+elapsed+" responses="+responses+" failures="+failures);
            listener.onLog("OHLC_REFRESH_LATENCY_MS="+elapsed);
            } finally {if(completion==null)automaticPending.set(false);}
        });
    }

    /** SQLite-only derived snapshots. Never promote cached candles to LIVE. */
    public static Map<CandleTimeframe, CandleEngine.Snapshot> restoreDerivedCache(CandleStore store, long now) {
        EnumMap<CandleTimeframe, CandleEngine.Snapshot> result = new EnumMap<>(CandleTimeframe.class);
        List<Candle> m1 = mergeM1History(store.loadNative(CandleTimeframe.M1, 10000, now), now);
        List<Candle> h4 = store.loadNative(CandleTimeframe.H4, 10000, now);
        List<Candle> d1 = store.loadNative(CandleTimeframe.D1, 10000, now);
        for (CandleTimeframe tf : new CandleTimeframe[]{CandleTimeframe.M2, CandleTimeframe.M3, CandleTimeframe.H8, CandleTimeframe.H12, CandleTimeframe.W1}) {
            List<Candle> bars = tf.isAggregatedFromM1() ? aggregateClosedM1(m1, tf, now)
                    : tf.isAggregatedFromH4() ? aggregateClosedH4(h4, tf, now) : aggregateClosedD1(d1, now);
            CandleEngine local = new CandleEngine(tf);
            local.replaceAggregated(bars, now, "SQLite historis — bukan LIVE", 0);
            result.put(tf, local.snapshot(now));
        }
        return Collections.unmodifiableMap(result);
    }

    private void logAggregationDepth(CandleTimeframe tf, List<Candle> bars, int minimum) {
        long first = bars.isEmpty() ? 0 : bars.get(0).openTimeMs;
        long last = bars.isEmpty() ? 0 : bars.get(bars.size()-1).openTimeMs;
        listener.onLog("OHLC AGGREGATION DEPTH " + tf + ": uniqueValidated=" + bars.size()
                + "; minimumFor300=" + minimum + "; minimumDeficit=" + Math.max(0, minimum-bars.size())
                + "; firstOpenMs=" + first + "; lastOpenMs=" + last
                + "; count alone does not prove complete buckets");
    }

    private static List<Candle> validatedNativeHistory(List<Candle> input, CandleTimeframe tf, long now) {
        java.util.TreeMap<Long,Candle> unique = new java.util.TreeMap<>();
        for (Candle c : input) {
            if (c == null || c.timeframe != tf || c.isOpen || !CandleEngine.isValid(c, now)
                    || c.receivedAtMs < c.closeTimeMs() || c.receivedAtMs > now
                    || !("BiQuote OHLC REST".equals(c.source) || "BiQuote OHLC SQLite".equals(c.source))) continue;
            Candle previous = unique.get(c.openTimeMs);
            if (previous == null || c.receivedAtMs >= previous.receivedAtMs) unique.put(c.openTimeMs,c);
        }
        return new ArrayList<>(unique.values());
    }

    static List<Candle> mergeM1History(List<Candle> input, long nowMs) {
        java.util.TreeMap<Long,Candle> unique = new java.util.TreeMap<>();
        for (Candle c : input) {
            if (c == null || c.timeframe != CandleTimeframe.M1 || c.isOpen
                    || !CandleEngine.isValid(c, nowMs) || c.receivedAtMs < c.closeTimeMs()
                    || c.receivedAtMs > nowMs
                    || !("BiQuote OHLC REST".equals(c.source) || "BiQuote OHLC SQLite".equals(c.source))) continue;
            Candle previous = unique.get(c.openTimeMs);
            if (previous == null || c.receivedAtMs >= previous.receivedAtMs) unique.put(c.openTimeMs, c);
        }
        return new ArrayList<>(unique.values());
    }

    static List<Candle> aggregateClosedM1(List<Candle> input, CandleTimeframe target, long nowMs) {
        if (target != CandleTimeframe.M2 && target != CandleTimeframe.M3) {
            throw new IllegalArgumentException("Hanya M2/M3 yang diagregasi dari M1");
        }
        int groupSize = target == CandleTimeframe.M2 ? 2 : 3;
        java.util.TreeMap<Long,Candle> unique = new java.util.TreeMap<>();
        for (Candle c : input) {
            if (c != null && c.timeframe == CandleTimeframe.M1 && !c.isOpen
                    && c.isClosedAt(nowMs) && CandleEngine.isValid(c, nowMs)) unique.put(c.openTimeMs,c);
        }
        List<Candle> m1 = new ArrayList<>(unique.values());
        List<Candle> output = new ArrayList<>();
        for (int i = 0; i + groupSize <= m1.size();) {
            Candle first = m1.get(i);
            long bucket = Math.floorDiv(first.openTimeMs, target.durationMs) * target.durationMs;
            if (first.openTimeMs != bucket) { i++; continue; }
            boolean complete = true;
            double high = first.high, low = first.low, volume = 0d;
            long tickVolume = 0L;
            for (int j = 0; j < groupSize; j++) {
                Candle part = m1.get(i + j);
                if (part.openTimeMs != bucket + j * CandleTimeframe.M1.durationMs || Long.MAX_VALUE - tickVolume < part.tickVolume) {
                    complete = false; break;
                }
                high = Math.max(high, part.high);
                low = Math.min(low, part.low);
                volume += part.volume;
                tickVolume += part.tickVolume;
            }
            if (complete && bucket + target.durationMs <= nowMs) {
                Candle last = m1.get(i + groupSize - 1);
                Candle bar = new Candle("XAUUSD", target, bucket, first.open, high, low, last.close,
                        volume, tickVolume, false, "AGGREGATED dari BiQuote M1", nowMs);
                if (CandleEngine.isValid(bar, nowMs)) output.add(bar);
                i += groupSize;
            } else {
                i++;
            }
        }
        if (output.size() > CandleEngine.RETAIN_CLOSED) {
            return new ArrayList<>(output.subList(output.size() - CandleEngine.RETAIN_CLOSED, output.size()));
        }
        return output;
    }

    static List<Candle> aggregateClosedH4(List<Candle> input, CandleTimeframe target, long nowMs) {
        if (!target.isAggregatedFromH4()) throw new IllegalArgumentException("Hanya H8/H12 dari H4");
        java.util.TreeMap<Long,Candle> unique = new java.util.TreeMap<>();
        for (Candle c : input) {
            if (c == null || c.timeframe != CandleTimeframe.H4 || c.isOpen
                    || !CandleEngine.isValid(c, nowMs) || c.receivedAtMs < c.closeTimeMs()
                    || c.receivedAtMs > nowMs
                    || !("BiQuote OHLC REST".equals(c.source) || "BiQuote OHLC SQLite".equals(c.source))) continue;
            Candle previous = unique.get(c.openTimeMs);
            if (previous == null || c.receivedAtMs >= previous.receivedAtMs) unique.put(c.openTimeMs, c);
        }
        List<Candle> output = new ArrayList<>();
        int count = (int)(target.durationMs / CandleTimeframe.H4.durationMs);
        for (Candle first : unique.values()) {
            long start = first.openTimeMs;
            if (!target.isAligned(start) || start + target.durationMs > nowMs) continue;
            double high = first.high, low = first.low, volume = 0;
            long ticks = 0, received = 0;
            Candle last = first;
            boolean complete = true;
            for (int i = 0; i < count; i++) {
                Candle part = unique.get(start + i * CandleTimeframe.H4.durationMs);
                if (part == null || Long.MAX_VALUE - ticks < part.tickVolume) { complete = false; break; }
                high = Math.max(high, part.high);
                low = Math.min(low, part.low);
                volume += part.volume;
                ticks += part.tickVolume;
                received = Math.max(received, part.receivedAtMs);
                last = part;
            }
            if (!complete) continue;
            Candle bar = new Candle("XAUUSD", target, start, first.open, high, low, last.close,
                    volume, ticks, false, "AGGREGATED dari BiQuote H4", received);
            if (CandleEngine.isValid(bar, nowMs)) output.add(bar);
        }
        return new ArrayList<>(output.subList(Math.max(0, output.size() - CandleEngine.RETAIN_CLOSED), output.size()));
    }

    static List<Candle> aggregateClosedD1(List<Candle> input, long nowMs) {
        java.util.TreeMap<Long,Candle> unique = new java.util.TreeMap<>();
        long day = CandleTimeframe.D1.durationMs;
        for (Candle c : input) {
            if (c == null || c.timeframe != CandleTimeframe.D1 || c.isOpen
                    || !CandleEngine.isValid(c, nowMs) || c.receivedAtMs < c.closeTimeMs()
                    || c.receivedAtMs > nowMs
                    || !("BiQuote OHLC REST".equals(c.source) || "BiQuote OHLC SQLite".equals(c.source))) continue;
            Candle previous = unique.get(c.openTimeMs);
            if (previous == null || c.receivedAtMs >= previous.receivedAtMs) unique.put(c.openTimeMs, c);
        }
        List<Candle> output = new ArrayList<>();
        for (Candle first : unique.values()) {
            long start = first.openTimeMs;
            if (!CandleTimeframe.W1.isAligned(start) || start + CandleTimeframe.W1.durationMs > nowMs) continue;
            // Do not silently omit weekend bars or guess holiday closures.
            if (unique.containsKey(start + 6 * day)) continue;
            double high = first.high, low = first.low, volume = 0;
            long ticks = 0, received = 0;
            Candle last = first;
            boolean complete = true;
            for (int i = 0; i < 6; i++) {
                Candle part = unique.get(start + i * day);
                if (part == null || Long.MAX_VALUE - ticks < part.tickVolume) { complete = false; break; }
                high = Math.max(high, part.high);
                low = Math.min(low, part.low);
                volume += part.volume;
                ticks += part.tickVolume;
                received = Math.max(received, part.receivedAtMs);
                last = part;
            }
            if (!complete) continue;
            Candle bar = new Candle("XAUUSD", CandleTimeframe.W1, start, first.open, high, low, last.close,
                    volume, ticks, false, "AGGREGATED D1 Minggu-Jumat UTC (historical)", received);
            if (CandleEngine.isValid(bar, nowMs)) output.add(bar);
        }
        return new ArrayList<>(output.subList(Math.max(0, output.size() - CandleEngine.RETAIN_CLOSED), output.size()));
    }

    public Map<CandleTimeframe, CandleEngine.Snapshot> snapshotAll(long nowMs) {
        EnumMap<CandleTimeframe, CandleEngine.Snapshot> result = new EnumMap<>(CandleTimeframe.class);
        for (Map.Entry<CandleTimeframe, CandleEngine> entry : engines.entrySet()) {
            result.put(entry.getKey(), entry.getValue().snapshot(nowMs));
        }
        return Collections.unmodifiableMap(result);
    }

    public void close() {
        if (store != null && !worker.isShutdown()) worker.execute(store::close);
        if (!worker.isShutdown()) worker.execute(network::shutdown);
        worker.shutdown();
    }
}
