package com.xauusdpro99.data.history;

/** Planning policy only. Never grants import permission or feed freshness. */
public final class HistoricalSourcePolicy {
    private HistoricalSourcePolicy() {}
    public enum Source { BIQUOTE_REST, BIQUOTE_SQLITE, EXTERNAL, QUARANTINE, SYNTHETIC, UNKNOWN }
    public enum Decision { KEEP_EXISTING, NATIVE_CANDIDATE, HOLD_EXTERNAL, REJECT }
    public static Decision evaluate(Source incoming, Source existing, boolean structurallyValid, boolean closed) {
        if(incoming==null || !structurallyValid || !closed) return Decision.REJECT;
        switch(incoming) {
            case BIQUOTE_REST:
                return Decision.NATIVE_CANDIDATE;
            case BIQUOTE_SQLITE:
                return existing==Source.BIQUOTE_REST || existing==Source.BIQUOTE_SQLITE
                    ? Decision.KEEP_EXISTING : Decision.NATIVE_CANDIDATE;
            case EXTERNAL:
                return existing==Source.BIQUOTE_REST || existing==Source.BIQUOTE_SQLITE
                    ? Decision.KEEP_EXISTING : Decision.HOLD_EXTERNAL;
            case QUARANTINE:
                return Decision.HOLD_EXTERNAL;
            default:
                return Decision.REJECT;
        }
    }
}
