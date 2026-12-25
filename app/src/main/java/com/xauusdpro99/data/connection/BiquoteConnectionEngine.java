package com.xauusdpro99.data.connection;

import android.os.Handler;
import android.os.Looper;

import com.google.gson.Gson;
import com.microsoft.signalr.HubConnection;
import com.microsoft.signalr.HubConnectionBuilder;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Single-instance-per-owner BiQuote stream coordinator.
 * SignalR Java client supports WebSockets + JSON only; reconnect is deliberately
 * managed here with exponential backoff rather than assumed to be automatic.
 */
public final class BiquoteConnectionEngine {
    public enum Status { LIVE, STALE, RECONNECTING, DISCONNECTED, ERROR }

    public interface Listener {
        void onStatus(Status status, String detail);
        void onTick(BiquoteTick tick, long receivedAtEpochMs, Long sourceTimestampEpochMs);
        /** Monotonic receipt only for validated LIVE payload. Existing listeners retain their API. */
        default void onReceivedTick(BiquoteTick tick,long receivedAtEpochMs,Long sourceTimestampEpochMs,long liveReceiptNs){
            onTick(tick,receivedAtEpochMs,sourceTimestampEpochMs);
        }
        void onLog(String message);
    }

    private static final String HUB_URL = "https://biquote.io/hubs/tick";
    private static final String REST_URL = "https://biquote.io/api/XAUUSD?allowStale=false";
    private static final String SYMBOL = "XAUUSD";
    private static final long STALE_AFTER_MS = 15_000L;
    private static final long INITIAL_BACKOFF_MS = 1_000L;
    private static final long MAX_BACKOFF_MS = 60_000L;

    // Process-wide lease: a successor cannot start until the previous owner stops its hub.
    private static final java.util.concurrent.atomic.AtomicReference<BiquoteConnectionEngine> OWNER = new java.util.concurrent.atomic.AtomicReference<>();
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final AtomicBoolean connecting = new AtomicBoolean(false);
    private final AtomicBoolean started = new AtomicBoolean(false);
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final Gson gson = new Gson();

    private final java.util.concurrent.atomic.AtomicInteger subscriptionCount = new java.util.concurrent.atomic.AtomicInteger();
    public int getSubscriptionCount() { return subscriptionCount.get(); }
    public long getLastFreshStreamAtElapsedMs(){return lastFreshStreamAtMs;}
    private volatile HubConnection hub;
    private volatile Status status = Status.DISCONNECTED;
    private volatile long lastReceiveAtMs;
    private volatile long lastFreshStreamAtMs;
    // Freshness and transport liveness are independent: stale provider quotes can arrive on a healthy hub.
    private volatile long lastStreamMessageAtMs;
    private volatile HubConnection intentionallyStoppingHub;
    private volatile long subscribedAtMs;
    private volatile long nextBackoffMs = INITIAL_BACKOFF_MS;
    private final AtomicBoolean staleRecoveryQueued = new AtomicBoolean(false);
    private volatile long lastStaleRecoveryAtMs;
    private volatile boolean providerMarketClosed;
    private volatile long recoveryIntervalMs = StreamRecoveryPolicy.INITIAL_PROBE_MS;
    private final AtomicBoolean reconnectScheduled = new AtomicBoolean(false);

    public BiquoteConnectionEngine(Listener listener) {
        this.listener = listener;
        scheduler.scheduleAtFixedRate(this::checkFreshness, 1, 1, TimeUnit.SECONDS);
    }

    public synchronized void connect() {
        if (closed.get() || started.get() || !connecting.compareAndSet(false, true)) return;
        setStatus(Status.RECONNECTING, "Menghubungkan ke BiQuote SignalR…");
        io.execute(() -> {
            try {
                if (closed.get()) { connecting.set(false); return; }
                if (OWNER.get() != this && !OWNER.compareAndSet(null, this)) {
                    android.util.Log.w("BiquoteProtocol", "Lease occupied; owner="+System.identityHashCode(OWNER.get()));
                    connecting.set(false);
                    scheduleReconnect("Menunggu pemilik SignalR sebelumnya berhenti.");
                    return;
                }
                if (closed.get()) { connecting.set(false); return; }
                HubConnection connection = HubConnectionBuilder.create(HUB_URL).build();
                // Subscription state is a separate server message, not a market tick.
                connection.on("ReceiveSubscriptionState", (com.google.gson.JsonElement state) -> {
                    if (!closed.get() && hub == connection) {
                        android.util.Log.i("BiquoteProtocol", "Subscription state received");
                        log("BiQuote subscription state received; awaiting valid tick.");
                    }
                }, com.google.gson.JsonElement.class);
                connection.on("ReceiveTick", (BiquoteTick tick) -> {
                    acceptStreamTick(connection,tick);
                }, BiquoteTick.class);
                connection.onClosed(error -> {
                    if (closed.get() || hub != connection || intentionallyStoppingHub == connection) return;
                    started.set(false);
                    if (!closed.get()) scheduleReconnect("Hub ditutup: " + messageOf(error));
                });
                HubConnection previous = hub;
                if (previous != null) stopForReconnect(previous);
                hub = null;
                lastReceiveAtMs = 0;
                lastFreshStreamAtMs=0;
                lastStreamMessageAtMs=0;
                subscribedAtMs=0;
                hub = connection;
                connection.start().timeout(20, TimeUnit.SECONDS).blockingAwait();
                connection.send("Subscribe", (Object) new String[]{SYMBOL});
                subscribedAtMs=android.os.SystemClock.elapsedRealtime();
                subscriptionCount.incrementAndGet();
                android.util.Log.i("BiquoteProtocol", "Subscribe sent; owner="+System.identityHashCode(this));
                started.set(true);
                connecting.set(false);
                log("SignalR connected; Subscribe([XAUUSD]) terkirim.");
                if (lastReceiveAtMs == 0) setStatus(Status.STALE,
                        "Terhubung; menunggu ReceiveTick XAUUSD.");
            } catch (Throwable error) {
                connecting.set(false);
                started.set(false);
                setStatus(Status.ERROR, "Koneksi gagal: " + messageOf(error));
                scheduleReconnect("Gagal start/subscribe: " + messageOf(error));
            }
        });
    }

    /** REFRESH invokes the documented GetLatestTick hub method; REST is a fallback only. */
    public void refresh() { refresh(null); }
    public void refresh(java.util.function.Consumer<String> completion) {
        if (closed.get()) { if(completion!=null)completion.accept("CLOSED"); return; }
        if (!started.get()) connect();
        io.execute(() -> {
            HubConnection current = hub;
            if (current != null && started.get()) {
                try {
                    BiquoteTick tick = current.invoke(BiquoteTick.class, "GetLatestTick", SYMBOL).timeout(10, TimeUnit.SECONDS).blockingGet();
                    String outcome=acceptTick(tick);
                    log("REFRESH SignalR GetLatestTick: "+outcome);
                    if(completion!=null)completion.accept("SIGNALR:"+outcome);
                    return;
                } catch (Throwable error) {
                    log("GetLatestTick gagal: " + messageOf(error) + "; mencoba REST snapshot.");
                    reconnectNow("GetLatestTick failed");
                }
            }
            fetchRestSnapshot(completion);
        });
    }

    private void fetchRestSnapshot(java.util.function.Consumer<String> completion) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(REST_URL).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(10_000);
            connection.setRequestProperty("Accept", "application/json");
            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            if (stream == null) throw new IllegalStateException("HTTP " + code + " tanpa body");
            StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) body.append(line);
            }
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("HTTP " + code + ": " + body);
            }
            BiquoteTick tick = gson.fromJson(body.toString(), BiquoteTick.class);
            String outcome=acceptTick(tick);
            log("REFRESH REST snapshot: "+outcome);
            if(completion!=null)completion.accept("REST:"+outcome);
        } catch (Throwable error) {
            if (status != Status.LIVE || System.currentTimeMillis()-lastReceiveAtMs>STALE_AFTER_MS)
                setStatus(Status.ERROR, "Refresh gagal: " + messageOf(error));
            android.util.Log.w("BiquoteProtocol", "REST refresh failed: "+messageOf(error));
            log("REST refresh error: " + messageOf(error));
            if(completion!=null)completion.accept("REST:ERROR");
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private synchronized void acceptStreamTick(HubConnection connection, BiquoteTick tick) {
        if (closed.get() || hub != connection || intentionallyStoppingHub == connection) return;
        long now=android.os.SystemClock.elapsedRealtime();
        if (tick!=null && tick.isValidFor(SYMBOL)) lastStreamMessageAtMs=now;
        if ("LIVE".equals(acceptTick(tick))) lastFreshStreamAtMs=now;
    }

    private synchronized String acceptTick(BiquoteTick tick) {
        if (closed.get()) return "CLOSED";
        if (tick == null || !tick.isValidFor(SYMBOL)) {
            setStatus(Status.ERROR, "Payload tick tidak valid atau simbol bukan XAUUSD.");
            log("Payload ReceiveTick ditolak: null/field harga tidak valid/simbol salah.");
            return "INVALID";
        }
        long received = System.currentTimeMillis();
        final long receivedNs=android.os.SystemClock.elapsedRealtimeNanos();
        Long sourceTime = parseTimestamp(tick.timestamp != null ? tick.timestamp : tick.time);
        boolean stale = Boolean.TRUE.equals(tick.stale)
                || "closed".equalsIgnoreCase(tick.marketState)
                || (tick.quoteAgeSeconds != null && (tick.quoteAgeSeconds < 0 || tick.quoteAgeSeconds > 15))
                || !QuoteTimestampFreshness.isFresh(sourceTime, received, tick.quoteAgeSeconds);
        providerMarketClosed = "closed".equalsIgnoreCase(tick.marketState);
        if (!stale) {
            recoveryIntervalMs = StreamRecoveryPolicy.INITIAL_PROBE_MS;
            nextBackoffMs = INITIAL_BACKOFF_MS;
        }
        if (stale) {
            lastReceiveAtMs = received;
            setStatus(Status.STALE, providerMarketClosed ? "BiQuote: pasar tutup." : "BiQuote: quote tidak segar.");
        } else {
            lastReceiveAtMs = received;
            setStatus(Status.LIVE, "Tick diterima dari " + safe(tick.source));
        }
        main.post(() -> { if (!closed.get()) listener.onReceivedTick(tick, received, sourceTime, stale?0L:receivedNs); });
        return stale?"STALE":"LIVE";
    }

    private Long parseTimestamp(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        try { return Instant.parse(value).toEpochMilli(); }
        catch (Exception ignored) { return null; }
    }

    private synchronized void checkFreshness() {
        if (closed.get()) return;
        long last = lastReceiveAtMs;
        if (last > 0 && System.currentTimeMillis() - last > STALE_AFTER_MS
                && status == Status.LIVE) {
            setStatus(Status.STALE, "Tidak ada tick baru selama lebih dari 15 detik.");
        }
        // A connected and acknowledged subscription can still stop delivering fresh quotes.
        // Probe the existing hub, not a second subscription. Bound the probe and rate-limit it.
        long now=android.os.SystemClock.elapsedRealtime();
        // Never tear down a healthy transport merely because its current market data is stale.
        // Allow a bounded in-flight probe to finish before reopening a genuinely silent hub.
        if(started.get() && !connecting.get() && StreamRecoveryPolicy.reconnectForSilence(
                now,subscribedAtMs,lastStreamMessageAtMs,providerMarketClosed,staleRecoveryQueued.get())){
            android.util.Log.w("BiquoteProtocol","STREAM_SILENCE_RECONNECT messageAgeMs="+
                    (now-Math.max(subscribedAtMs,lastStreamMessageAtMs)));
            reconnectNow("ReceiveTick transport silence despite subscription");
            return;
        }
        if(started.get() && !connecting.get() && (status==Status.STALE || status==Status.ERROR)
                && StreamRecoveryPolicy.probeDue(now,lastStaleRecoveryAtMs,providerMarketClosed,recoveryIntervalMs)
                && staleRecoveryQueued.compareAndSet(false,true)){
            lastStaleRecoveryAtMs=now;
            android.util.Log.i("BiquoteProtocol","STALE_RECOVERY_PROBE");
            try{
                refresh(outcome->{
                    recoveryIntervalMs = StreamRecoveryPolicy.nextProbeInterval(recoveryIntervalMs,outcome.endsWith(":LIVE"));
                    staleRecoveryQueued.set(false);
                    android.util.Log.i("BiquoteProtocol","STALE_RECOVERY_RESULT "+outcome+" nextIntervalMs="+recoveryIntervalMs+" providerClosed="+providerMarketClosed);
                });
            }catch(java.util.concurrent.RejectedExecutionException e){
                staleRecoveryQueued.set(false);
                if(!closed.get())throw e;
            }
        }
    }

    private void scheduleReconnect(String reason) {
        if (closed.get() || !reconnectScheduled.compareAndSet(false,true)) return;
        long delay = nextBackoffMs;
        nextBackoffMs = Math.min(MAX_BACKOFF_MS, nextBackoffMs * 2);
        log(reason + " Reconnect dalam " + delay + " ms.");
        setStatus(Status.RECONNECTING, "Mencoba kembali dalam " + delay + " ms.");
        try { scheduler.schedule(() -> {
            reconnectScheduled.set(false);
            if (!closed.get() && !started.get()) connect();
        }, delay, TimeUnit.MILLISECONDS); } catch (java.util.concurrent.RejectedExecutionException e) { reconnectScheduled.set(false); if (!closed.get()) throw e; }
    }

    private synchronized void setStatus(Status next, String detail) {
        status = next;
        main.post(() -> listener.onStatus(next, detail));
    }

    private void log(String message) {
        main.post(() -> listener.onLog(message));
    }

    private String messageOf(Throwable error) {
        return error == null ? "unknown" : error.getClass().getSimpleName() + ": " + error.getMessage();
    }

    private String safe(String value) { return value == null ? "sumber tidak diberikan" : value; }

    /** Called by ConnectivityManager after network restoration. */
    public void reconnectNow(String reason) {
        if(closed.get()||!connecting.compareAndSet(false,true))return;
        io.execute(()->{
            HubConnection current=hub;
            started.set(false);
            lastReceiveAtMs=0;
            setStatus(Status.RECONNECTING, "Memulihkan koneksi BiQuote.");
            try { if(current!=null)stopForReconnect(current); } catch(Throwable error) {
                connecting.set(false);
                scheduleReconnect("Stop sebelum reconnect gagal: "+messageOf(error));
                return;
            }
            hub=null;
            connecting.set(false);
            log("Reconnect paksa: "+reason);
            connect();
        });
    }

    private void stopForReconnect(HubConnection current) {
        intentionallyStoppingHub=current;
        try { current.stop().timeout(15,TimeUnit.SECONDS).blockingAwait(); }
        catch(RuntimeException e) { intentionallyStoppingHub=null; throw e; }
    }

    public Status getStatus() { return status; }

    // Keep the lease until stop actually completes; retry without opening another hub.
    private void stopClosedHub(HubConnection current, long delay) {
        HubStopRetry.attempt(
            () -> { if (current != null) current.stop().timeout(15, TimeUnit.SECONDS).blockingAwait(); },
            () -> {
                hub = null;
                if (OWNER.compareAndSet(this, null)) android.util.Log.i("BiquoteProtocol", "Lease released");
                scheduler.shutdownNow();
            },
            (task, wait) -> scheduler.schedule(task, wait, TimeUnit.MILLISECONDS),
            error -> android.util.Log.w("BiquoteProtocol", "Stop failed; retaining lease and retrying", error),
            delay);
    }

    public void disconnect() {
        if (!closed.compareAndSet(false, true)) return;
        io.execute(() -> {
            HubConnection current = hub;
            stopClosedHub(current, 1000L);
        });
        io.shutdown();
        setStatus(Status.DISCONNECTED, "Koneksi dihentikan.");
    }
}
