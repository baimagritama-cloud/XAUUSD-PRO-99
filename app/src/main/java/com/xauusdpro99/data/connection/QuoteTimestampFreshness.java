package com.xauusdpro99.data.connection;

/** Allow bounded clock skew without extending the 15-second maximum quote age. */
final class QuoteTimestampFreshness {
    static boolean isFresh(Long source, long received) {
        return source != null && source > 0 && received > 0
                && source >= received - 15000L && source <= received + 2000L;
    }
    // Provider-reported age corroborates a bounded forward clock discrepancy.
    // Never extend the maximum past age or accept missing source timestamps.
    static boolean isFresh(Long source,long received,Double providerAge) {
        if(providerAge!=null && (!Double.isFinite(providerAge)||providerAge<0||providerAge>15))return false;
        return isFresh(source,received) || (source!=null && received>0 && source>received+2000L
                && source<=received+10000L && providerAge!=null);
    }
}
