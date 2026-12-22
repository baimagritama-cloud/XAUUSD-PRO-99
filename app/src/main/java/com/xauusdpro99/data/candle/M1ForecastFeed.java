package com.xauusdpro99.data.candle;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Small independent OHLC read for the visible M1 card. Never publishes to the trading engines. */
public final class M1ForecastFeed implements AutoCloseable {
    private final BiquoteOhlcClient client = new BiquoteOhlcClient();
    private final CandleEngine engine = new CandleEngine(CandleTimeframe.M1);
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicBoolean running = new AtomicBoolean();
    private final Schedule schedule = new Schedule();
    private volatile CandleEngine.Snapshot recent;
    private volatile boolean closed;
    private final ExecutorService previewWorker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean previewRunning=new AtomicBoolean();
    private volatile CandleEngine.Snapshot previewRecent;
    private long previewMinute=-1L;
    public static final long FIRST_REQUEST_MS=250L;

    public CandleEngine.Snapshot snapshot(long now, boolean visibleWithLiveQuote,
                                           CandleEngine.Snapshot shared) {
        return snapshot(now,visibleWithLiveQuote,shared,null);
    }

    public CandleEngine.Snapshot snapshot(long now, boolean visibleWithLiveQuote,
                                           CandleEngine.Snapshot shared, Runnable onReady) {
        long minute = M1MinuteForecast.minuteOpen(now);
        if (usable(shared, minute, now)) return shared;
        CandleEngine.Snapshot cached = recent;
        if (usable(cached, minute, now)) return cached;
        if (!closed && visibleWithLiveQuote && running.compareAndSet(false, true)) {
            if (schedule.claim(now)) {
                try {
                    worker.execute(() -> fetch(minute,onReady));
                } catch (RejectedExecutionException ignored) {
                    running.set(false);
                }
            } else running.set(false);
        }
        return shared;
    }

    public CandleEngine.Snapshot preview(long now,boolean visibleWithLiveQuote,
                                        CandleEngine.Snapshot shared,Runnable onReady){
        long minute=M1MinuteForecast.minuteOpen(now);
        if(!M1MinuteForecast.inPreviewWindow(now))return null;
        if(M1MinuteForecast.previewUsable(shared,now))return shared;
        CandleEngine.Snapshot cached=previewRecent;
        if(M1MinuteForecast.previewUsable(cached,now))return cached;
        if(!closed&&visibleWithLiveQuote&&previewMinute!=minute&&previewRunning.compareAndSet(false,true)){
            previewMinute=minute;
            try{
                previewWorker.execute(()->fetchPreview(minute,onReady));
            }catch(RejectedExecutionException ignored){previewRunning.set(false);}
        }
        return null;
    }

    private void fetchPreview(long minute,Runnable onReady){
        boolean ready=false;
        try{
            List<Candle> bars=client.fetchM1ForecastBars();
            long now=System.currentTimeMillis();
            if(closed||M1MinuteForecast.minuteOpen(now)!=minute||!M1MinuteForecast.inPreviewWindow(now))return;
            // Isolated instance: the developing candle may never become a confirmed close.
            CandleEngine local=new CandleEngine(CandleTimeframe.M1);
            local.replaceFromServer(bars,now,"BiQuote OHLC REST (M1 preview)");
            previewRecent=local.snapshot(now);
            ready=M1MinuteForecast.previewUsable(previewRecent,now);
            android.util.Log.i("M1Forecast","M1_PREVIEW_DATA minute="+minute+" remaining_ms="+
                    (minute+CandleTimeframe.M1.durationMs-now)+" usable="+ready);
        }catch(Exception e){
            android.util.Log.w("M1Forecast","M1 preview not available: "+e.getClass().getSimpleName());
        }finally{previewRunning.set(false);}
        if(ready&&!closed&&onReady!=null)onReady.run();
    }

    private void fetch(long minute,Runnable onReady) {
        boolean completed=false;
        try {
            long before = System.currentTimeMillis();
            if (closed || M1MinuteForecast.minuteOpen(before) != minute ||
                    before - minute > M1MinuteForecast.LAST_ESTIMATE_MS) return;
            List<Candle> bars = client.fetchM1ForecastBars();
            long now = System.currentTimeMillis();
            if (closed || M1MinuteForecast.minuteOpen(now) != minute) return;
            engine.replaceFromServer(bars, now, "BiQuote OHLC REST (M1 forecast)");
            recent = engine.snapshot(now);
            completed=usable(recent,minute,now);
            android.util.Log.i("M1Forecast", "M1_REST minute="+minute+" elapsed="+(now-minute)+" request_ms="+(now-before)+
                    " lastClose="+(recent.closed.isEmpty()?0:recent.closed.get(recent.closed.size()-1).closeTimeMs())+
                    " usable="+usable(recent,minute,now));
        } catch (Exception e) {
            android.util.Log.w("M1Forecast", "Recent M1 OHLC unavailable: " + e.getClass().getSimpleName());
        } finally {
            running.set(false);
        }
        // Notify immediately after publication; no waiting for the all-TF UI polling cycle.
        if(completed&&!closed&&onReady!=null)onReady.run();
    }

    static boolean ready(CandleEngine.Snapshot snapshot, long minute, long now) {
        return snapshot != null && snapshot.timeframe == CandleTimeframe.M1 &&
                snapshot.sourceStatus == CandleEngine.SourceStatus.LIVE && snapshot.closed.size() >= 8 &&
                snapshot.lastResponseAtMs >= minute && snapshot.lastResponseAtMs <= now &&
                snapshot.closed.get(snapshot.closed.size()-1).closeTimeMs() == minute;
    }

    static boolean usable(CandleEngine.Snapshot snapshot,long minute,long now){
        return ready(snapshot,minute,now)&&M1MinuteForecast.continuousEvidence(snapshot.closed,minute,now);
    }

    static final class Schedule {
        private long minute = -1L;
        private long lastAttempt;
        private int attempts;

        // Retry the newly closed bar sooner while the provider finalizes it, then
        // back off. The single worker/running guard prevents overlapping requests.
        private static final long[] RETRY_GAPS={0L,1_500L,2_000L,4_000L,6_000L,10_000L,12_000L,12_000L};
        boolean claim(long now) {
            long open = M1MinuteForecast.minuteOpen(now);
            long elapsed = now - open;
            if (now <= 0 || open < minute || elapsed < FIRST_REQUEST_MS ||
                    elapsed > M1MinuteForecast.LAST_ESTIMATE_MS) return false;
            if (minute != open) { minute = open; attempts = 0; lastAttempt = 0L; }
            if (attempts >= RETRY_GAPS.length || (attempts > 0 && now - lastAttempt < RETRY_GAPS[attempts])) return false;
            attempts++;
            lastAttempt = now;
            return true;
        }
    }

    @Override public void close() {
        closed = true;
        worker.shutdownNow();
        previewWorker.shutdownNow();
    }
}
