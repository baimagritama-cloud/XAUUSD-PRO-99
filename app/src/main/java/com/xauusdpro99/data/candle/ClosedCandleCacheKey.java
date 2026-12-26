package com.xauusdpro99.data.candle;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Exact, bounded engine-local cache dependency for closed-candle calculations.
 * Receipt/running-candle changes alone do not alter closed OHLC calculations.
 * Snapshot source status is checked every call; this key cannot make a source LIVE.
 */
public final class ClosedCandleCacheKey {
    private final CandleEngine.Snapshot snapshot;
    private final List<Candle> bars;
    private final boolean lastOnly;
    private final long validatedAt;

    private ClosedCandleCacheKey(CandleEngine.Snapshot snapshot,List<Candle> bars,
                                 boolean lastOnly,long now) {
        this.snapshot=snapshot;this.bars=bars;this.lastOnly=lastOnly;this.validatedAt=now;
    }

    /** Invalid or future rows never become reusable cache keys. */
    public static ClosedCandleCacheKey capture(CandleEngine.Snapshot snapshot,long now,boolean lastOnly) {
        List<Candle> bars=new ArrayList<>();
        if(snapshot!=null){
            int n=snapshot.closed.size();
            for(int i=lastOnly?Math.max(0,n-1):0;i<n;i++){
                Candle c=snapshot.closed.get(i);
                if(c==null||c.isOpen||c.timeframe!=snapshot.timeframe||!CandleEngine.isValid(c,now)
                   ||(!bars.isEmpty()&&c.openTimeMs<=bars.get(bars.size()-1).openTimeMs))return null;
                bars.add(c);
            }
        }
        return new ClosedCandleCacheKey(snapshot,bars,lastOnly,now);
    }

    public boolean matches(CandleEngine.Snapshot next,long now) {
        // Wall-clock rollback can make previously closed bars future bars.
        if(now<validatedAt)return false;
        if(snapshot==null||next==null)return snapshot==next;
        if(snapshot.timeframe!=next.timeframe||snapshot.kind!=next.kind
           ||snapshot.sourceStatus!=next.sourceStatus||!Objects.equals(snapshot.source,next.source))return false;
        int n=next.closed.size();
        int start=lastOnly?Math.max(0,n-1):0;
        if(n-start!=bars.size())return false;
        for(int i=start;i<n;i++)if(!sameBar(bars.get(i-start),next.closed.get(i)))return false;
        return true;
    }

    private static boolean sameBar(Candle a,Candle b){
        // The immutable source stamp (REST/SQLite/aggregate) is a dependency.
        // receivedAtMs is deliberately not compared: it is not read by any
        // closed-candle calculation, and sourceStatus is independently matched.
        return a==b||(b!=null&&a.timeframe==b.timeframe&&a.openTimeMs==b.openTimeMs
            &&Double.compare(a.open,b.open)==0&&Double.compare(a.high,b.high)==0
            &&Double.compare(a.low,b.low)==0&&Double.compare(a.close,b.close)==0
            &&Double.compare(a.volume,b.volume)==0&&a.tickVolume==b.tickVolume&&a.isOpen==b.isOpen
            &&Objects.equals(a.symbol,b.symbol)&&Objects.equals(a.source,b.source));
    }
}
