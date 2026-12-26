package com.xauusdpro99.data.candle;

import java.util.ArrayList;
import java.util.List;

/** Read-only market-time replay; never marks a historical series LIVE or supplies a running candle. */
public final class OfflineReplaySnapshot {
    private OfflineReplaySnapshot(){}
    public static CandleEngine.Snapshot nativePrefix(CandleTimeframe tf,List<Candle> input,long historicalClose){
        if(tf==null||!tf.nativeSupported||input==null||input.size()>CandleEngine.RETAIN_CLOSED)
            throw new IllegalArgumentException("Native replay range");
        List<Candle> bars=new ArrayList<>();long previous=0;int gaps=0;
        for(Candle c:input){
            if(c==null||c.timeframe!=tf||!"BiQuote OHLC SQLite".equals(c.source)||c.isOpen||
                    !CandleEngine.isValid(c,historicalClose)||c.openTimeMs<=previous||
                    c.receivedAtMs<c.closeTimeMs())
                throw new IllegalArgumentException("Invalid native archival candle");
            if(previous>0&&c.openTimeMs-previous>tf.durationMs)gaps++;
            bars.add(c);previous=c.openTimeMs;
        }
        return new CandleEngine.Snapshot(tf,bars,null,
            bars.isEmpty()?CandleEngine.DataKind.UNAVAILABLE:CandleEngine.DataKind.NATIVE,
            bars.isEmpty()?CandleEngine.SourceStatus.UNAVAILABLE:CandleEngine.SourceStatus.STALE,
            "BiQuote OHLC SQLite — archival replay only",0,previous,0,gaps);
    }
}
