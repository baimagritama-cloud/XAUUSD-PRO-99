package com.xauusdpro99.session;

import java.time.Duration;
import java.time.Instant;

public final class MarketAvailabilityPolicy {
    private MarketAvailabilityPolicy() {}
    public enum State { OPEN, CLOSED, STALE, CONNECTION_ERROR, UNKNOWN }
    public static State classify(boolean requestSucceeded, String marketState,
            Boolean stale, Double quoteAgeSeconds, Instant observedAt, Instant now) {
        if (!requestSucceeded) return State.CONNECTION_ERROR;
        if (observedAt == null || now == null || observedAt.isAfter(now)
                || Duration.between(observedAt, now).compareTo(Duration.ofSeconds(90)) > 0)
            return State.UNKNOWN;
        if ("closed".equalsIgnoreCase(marketState)) return State.CLOSED;
        if (!"open".equalsIgnoreCase(marketState)) return State.UNKNOWN;
        if (stale == null || quoteAgeSeconds == null || !Double.isFinite(quoteAgeSeconds)
                || quoteAgeSeconds < 0) return State.UNKNOWN;
        if (stale || quoteAgeSeconds + Duration.between(observedAt, now).toMillis()/1000.0 > 120)
            return State.STALE;
        return State.OPEN;
    }
    /** Current quote state cannot prove a future holiday or shortened session. */
    public static boolean permitsVerifiedSessionAlert(State state, boolean verifiedSchedule) {
        return verifiedSchedule && state == State.OPEN;
    }
}
