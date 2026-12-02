package com.xauusdpro99.data.history;

/** Review gate only, not a license grant. Caller must independently establish evidence. */
public final class HistoricalRightsPolicy {
    private HistoricalRightsPolicy() {}
    public enum Right { UNKNOWN, DENIED, VERIFIED }
    public enum Decision { HOLD_RIGHTS, DENY, ELIGIBLE_FOR_OTHER_GATES }
    public static Decision evaluate(Right provider, Right upstream, Right intendedUse,
                                    boolean attributionRequired, boolean attributionPresent) {
        if(provider==Right.DENIED||upstream==Right.DENIED||intendedUse==Right.DENIED) return Decision.DENY;
        if(provider!=Right.VERIFIED||upstream!=Right.VERIFIED||intendedUse!=Right.VERIFIED||
           (attributionRequired&&!attributionPresent)) return Decision.HOLD_RIGHTS;
        return Decision.ELIGIBLE_FOR_OTHER_GATES;
    }
}
