package com.xauusdpro99.data.candle;

/** One prospective chart badge per current M1 candle; no notification or trade consumer. */
public final class M1MinuteForecast {
    static final long OPENING_WINDOW_MS=25_000L;
    static final long MAX_SOURCE_AGE_MS=15_000L;
    private static final String MIXED="belum terkonfirmasi";
    private long minute=-1L;
    private String locked;

    public String label(CandleEngine.Snapshot snapshot,long now,Long sourceAt,double liveMid){
        if(now<=0)return MIXED;
        long open=now-Math.floorMod(now,CandleTimeframe.M1.durationMs);
        if(open<minute)return MIXED;
        if(open!=minute){minute=open;locked=null;}
        if(sourceAt==null||sourceAt<open||sourceAt>now||now-sourceAt>MAX_SOURCE_AGE_MS||
                !Double.isFinite(liveMid)||liveMid<=0)return MIXED;
        if(locked!=null)return locked;
        if(now-open>OPENING_WINDOW_MS||snapshot==null||snapshot.timeframe!=CandleTimeframe.M1||
                snapshot.closed.isEmpty())return MIXED;
        Candle prior=snapshot.closed.get(snapshot.closed.size()-1);
        // The previous candle must close at this exact boundary; don't carry an old direction over.
        if(prior==null||prior.closeTimeMs()!=open)return MIXED;
        locked=FastTimeframeTrend.direction(snapshot,CandleTimeframe.M1,now,liveMid);
        return locked==null?MIXED:locked;
    }
}
