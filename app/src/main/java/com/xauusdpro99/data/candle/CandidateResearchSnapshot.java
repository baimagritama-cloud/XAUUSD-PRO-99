package com.xauusdpro99.data.candle;

import java.util.*;

/** Explicitly stale, local research snapshot; never inserts into native store. */
public final class CandidateResearchSnapshot {
    private CandidateResearchSnapshot(){}
    public static CandleEngine.Snapshot create(CandleTimeframe tf,List<Candle> input,long now){
        if(tf==null || input==null || input.size()>300)throw new IllegalArgumentException("Candidate range");
        List<Candle> bars=new ArrayList<>();long previous=0;int gaps=0;
        for(Candle c:input){
            if(c==null || c.timeframe!=tf || c.isOpen || !"EVTradeLabs candidate BID".equals(c.source)
                || !CandleEngine.isValid(c,now) || c.openTimeMs<=previous)
                throw new IllegalArgumentException("Invalid candidate candle");
            if(previous>0 && c.openTimeMs-previous>tf.durationMs)gaps++;
            bars.add(c);previous=c.openTimeMs;
        }
        return new CandleEngine.Snapshot(tf,bars,null,
            bars.isEmpty()?CandleEngine.DataKind.UNAVAILABLE:CandleEngine.DataKind.AGGREGATED,
            bars.isEmpty()?CandleEngine.SourceStatus.UNAVAILABLE:CandleEngine.SourceStatus.STALE,
            "EVTradeLabs candidate BID; not BiQuote mid; not trading data",0,previous,0,gaps);
    }
}
