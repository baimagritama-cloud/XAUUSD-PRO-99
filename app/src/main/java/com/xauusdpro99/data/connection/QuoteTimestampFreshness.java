package com.xauusdpro99.data.connection;

/** Allow bounded clock skew without extending the 15-second maximum quote age. */
final class QuoteTimestampFreshness {
    static boolean isFresh(Long source, long received) {
        return source != null && source > 0 && received > 0
                && source >= received - 15000L && source <= received + 2000L;
    }
}
