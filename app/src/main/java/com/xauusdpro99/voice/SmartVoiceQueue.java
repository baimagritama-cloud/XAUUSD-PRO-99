package com.xauusdpro99.voice;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;

/** Pure queue policy. Only pending forecast work is reordered; an active utterance is never preempted. */
final class SmartVoiceQueue {
    static final long TECHNICAL_QUEUE_TTL_MS = 15_000L;
    enum Lane { STANDARD, SCALP, SCALP_STATUS, OTHER_FORECAST, AUXILIARY }
    interface Entry {
        Lane lane();
        boolean directional();
    }
    private SmartVoiceQueue() {}

    /**
     * Actual market alerts, news and manual requests keep their existing FIFO/directional-segment
     * priority ahead of optional forecasts. Zone voice remains a FIFO barrier within low-priority
     * work; M3/M5/M15 actionable forecasts outrank status/M1/D1 only inside a forecast segment.
     */
    static <T extends Entry> T pick(Iterable<T> queue, BiPredicate<T,T> preferDirectional) {
        T best = null;
        for (T item : queue) {
            if (item.lane() != Lane.STANDARD) continue;
            if (best == null) {
                best = item;
                if (!item.directional()) break;
            } else if (!item.directional()) break;
            else if (preferDirectional.test(item, best)) best = item;
        }
        if (best != null) return best;
        for (T item : queue) {
            if (item.lane() == Lane.AUXILIARY) return best == null ? item : best;
            if (best == null || rank(item.lane()) < rank(best.lane())) best = item;
        }
        return best;
    }
    private static int rank(Lane lane) {
        return lane == Lane.SCALP ? 0 : lane == Lane.SCALP_STATUS ? 1 : 2;
    }
    static boolean scalpFrame(String frame) {
        return "M3".equals(frame) || "M5".equals(frame) || "M15".equals(frame);
    }
    static boolean queueAgeValid(boolean technical, long offeredElapsedMs, long nowElapsedMs) {
        return !technical || (nowElapsedMs >= offeredElapsedMs && nowElapsedMs - offeredElapsedMs <= TECHNICAL_QUEUE_TTL_MS);
    }

    /** Only the service's originating, validated market epoch can prove common source provenance. */
    static final class ForecastStamp {
        final long sourceEpoch, open, close;
        final String model;
        final double target;
        ForecastStamp(long sourceEpoch, long open, long close, String model, double target) {
            this.sourceEpoch=sourceEpoch; this.open=open; this.close=close; this.model=model; this.target=target;
        }
        boolean compatible(ForecastStamp other) {
            // Different timeframe lengths are compatible only at the same next-candle opening, with
            // exactly the same actual target. The text still names each timeframe's own next candle.
            // Neither a new target nor a common end time is inferred. Each member is revalidated later.
            return other != null && sourceEpoch >= 0 && sourceEpoch == other.sourceEpoch &&
                    open > 0 && open == other.open && close > open && other.close > other.open &&
                    model != null && !model.isEmpty() && model.equals(other.model) &&
                    Double.isFinite(target) && target > 0 && Double.compare(target, other.target) == 0;
        }
    }

    /**
     * Gate frozen to the exact members in the submitted text. A stale group member invalidates that
     * entire already-submitted text; it cannot be silently replaced after calling TextToSpeech.speak.
     * Atomic state is shared by the TTS callback and the main-thread pending-start watchdog.
     */
    static final class PendingStart {
        private static final int WAITING=0, STARTED=1, CANCELLED=2;
        private final List<BooleanSupplier> checks;
        private final AtomicInteger state=new AtomicInteger(WAITING);
        PendingStart(List<BooleanSupplier> checks) { this.checks=new ArrayList<>(checks); }
        private boolean valid() {
            if (checks.isEmpty()) return false;
            for (BooleanSupplier check : checks) {
                try { if (check == null || !check.getAsBoolean()) return false; }
                catch (RuntimeException e) { return false; }
            }
            return true;
        }
        boolean begin() {
            if (state.get() != WAITING) return false;
            if (!valid()) { state.compareAndSet(WAITING,CANCELLED); return false; }
            return state.compareAndSet(WAITING,STARTED);
        }
        boolean cancelIfInvalid() {
            if (state.get() != WAITING || valid()) return false;
            return state.compareAndSet(WAITING,CANCELLED);
        }
        boolean waiting() { return state.get() == WAITING; }
        boolean started() { return state.get() == STARTED; }
        boolean cancelled() { return state.get() == CANCELLED; }
    }
}
