package com.xauusdpro99.data.indicator;

import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;

/** Relative directional-indicator pressure; not order-flow volume, trade probability or a signal. */
public final class HeaderDirectionalPressure {
    private HeaderDirectionalPressure(){}
    public static final class Reading {
        public final int buy,sell;
        Reading(int buy,int sell){this.buy=buy;this.sell=sell;}
        public boolean available(){return buy>=0&&sell>=0;}
    }
    private static final Reading UNAVAILABLE=new Reading(-1,-1);
    public static Reading fromDi(Double plus,Double minus){
        if(plus==null||minus==null||!Double.isFinite(plus)||!Double.isFinite(minus)||
                plus<0d||minus<0d||plus>100d||minus>100d||plus+minus<=0d)return UNAVAILABLE;
        int buy=(int)Math.round(100d*plus/(plus+minus));
        return new Reading(buy,100-buy);
    }
    /** Weighted pressure across every required timeframe. Missing/untrusted inputs make the aggregate unavailable. */
    public static Reading readAll(MarketAlertEngine.Input in,long now,boolean freshQuote){
        if(!freshQuote||in==null)return UNAVAILABLE;
        CandleTimeframe[] frames={CandleTimeframe.W1,CandleTimeframe.D1,CandleTimeframe.H4,
                CandleTimeframe.H12,CandleTimeframe.H8,CandleTimeframe.H1,CandleTimeframe.M30,
                CandleTimeframe.M15,CandleTimeframe.M5,CandleTimeframe.M3,CandleTimeframe.M2,CandleTimeframe.M1};
        java.util.EnumMap<CandleTimeframe,Reading> readings=new java.util.EnumMap<>(CandleTimeframe.class);
        for(CandleTimeframe tf:frames)readings.put(tf,read(in,tf,now,true));
        return combine(readings);
    }
    /** Combines exactly 12 valid timeframe readings using structural-to-timing weights. */
    public static Reading combine(java.util.Map<CandleTimeframe,Reading> readings){
        if(readings==null)return UNAVAILABLE;
        CandleTimeframe[] frames={CandleTimeframe.W1,CandleTimeframe.D1,CandleTimeframe.H4,
                CandleTimeframe.H12,CandleTimeframe.H8,CandleTimeframe.H1,CandleTimeframe.M30,
                CandleTimeframe.M15,CandleTimeframe.M5,CandleTimeframe.M3,CandleTimeframe.M2,CandleTimeframe.M1};
        double buy=0d,total=0d;
        for(CandleTimeframe tf:frames){
            Reading r=readings.get(tf);
            if(r==null||!r.available())return UNAVAILABLE;
            int weight=(tf==CandleTimeframe.W1||tf==CandleTimeframe.D1||tf==CandleTimeframe.H4)?3:
                    (tf==CandleTimeframe.H12||tf==CandleTimeframe.H8||tf==CandleTimeframe.H1||
                     tf==CandleTimeframe.M30||tf==CandleTimeframe.M15)?2:1;
            buy+=r.buy*weight;
            total+=weight;
        }
        int buyPercent=(int)Math.round(buy/total);
        return new Reading(buyPercent,100-buyPercent);
    }
    public static Reading read(MarketAlertEngine.Input in,CandleTimeframe tf,long now,boolean freshQuote){
        if(!freshQuote||tf==null||in==null||in.candles==null||in.indicators==null||
                in.nowMs<=0||in.nowMs>now||now-in.nowMs>tf.durationMs)return UNAVAILABLE;
        CandleEngine.Snapshot snap=in.candles.get(tf);
        IndicatorEngine.Result i=in.indicators.get(tf);
        if(snap==null||i==null||snap.timeframe!=tf||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||
                snap.closed.isEmpty()||snap.lastResponseAtMs<=0||snap.lastResponseAtMs>now||
                !tf.name().equals(i.timeframe)||i.closedBars!=snap.closed.size()||
                (i.validity!=IndicatorEngine.Validity.LIVE&&i.validity!=IndicatorEngine.Validity.NOT_ENOUGH_DATA)||
                i.updatedAtMs<=0||i.updatedAtMs>now||now-i.updatedAtMs>tf.durationMs)return UNAVAILABLE;
        Candle last=snap.closed.get(snap.closed.size()-1);
        if(last==null||last.timeframe!=tf||last.isOpen||!last.isClosedAt(now)||
                !CandleEngine.isValid(last,now)||last.closeTimeMs()>i.updatedAtMs||
                now-last.closeTimeMs()>tf.durationMs)return UNAVAILABLE;
        return fromDi(i.plusDi14,i.minusDi14);
    }
}
