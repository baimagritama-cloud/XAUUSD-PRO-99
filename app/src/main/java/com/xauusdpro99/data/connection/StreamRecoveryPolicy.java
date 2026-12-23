package com.xauusdpro99.data.connection;

/** Monotonic transport recovery policy; it never determines whether a quote is LIVE. */
final class StreamRecoveryPolicy {
    static final long INITIAL_PROBE_MS=10_000L;
    static final long MAX_PROBE_MS=300_000L;
    private static final long STREAM_SILENCE_MS=30_000L;

    static boolean reconnectForSilence(long now,long subscribed,long lastMessage,
                                       boolean providerClosed,boolean probeRunning) {
        long baseline=Math.max(subscribed,lastMessage);
        return !providerClosed && !probeRunning && baseline>0 && now>=baseline
                && now-baseline>=STREAM_SILENCE_MS;
    }

    static boolean probeDue(long now,long lastProbe,boolean providerClosed,long interval) {
        long wait=providerClosed?MAX_PROBE_MS:Math.max(INITIAL_PROBE_MS,interval);
        return now>=0 && (lastProbe==0 || (now>=lastProbe && now-lastProbe>=wait));
    }

    static long nextProbeInterval(long current,boolean fresh) {
        if(fresh)return INITIAL_PROBE_MS;
        return Math.min(MAX_PROBE_MS,Math.max(INITIAL_PROBE_MS,current)*2);
    }
}
