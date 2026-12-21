package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.candle.CandleEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.structure.SupplyDemandEngine;
import java.util.EnumMap;

/** In-memory display forecasts only. No voice, notification, or trade-engine consumers. */
public final class ChartTimeframeForecast {
    private final EnumMap<CandleTimeframe,Reading> active=new EnumMap<>(CandleTimeframe.class);

    public static boolean supports(CandleTimeframe tf){
        return tf==CandleTimeframe.M15||tf==CandleTimeframe.H1||tf==CandleTimeframe.D1;
    }

    public static final class Reading {
        public final CandleForecastEngine.Direction direction;
        public final double anchor,target;
        public final long generatedAt,expiresAt,session;
        private boolean touched;
        private Reading(CandleForecastEngine.Direction direction,double anchor,double target,
                        long generatedAt,long expiresAt,long session){
            this.direction=direction; this.anchor=anchor; this.target=target;
            this.generatedAt=generatedAt; this.expiresAt=expiresAt; this.session=session;
        }
        public boolean reached(double mid){
            if(Double.isFinite(target)&&Double.isFinite(mid)&&
                    (direction==CandleForecastEngine.Direction.BULLISH?mid>=target:mid<=target))touched=true;
            return touched;
        }
    }

    public Reading update(MarketAlertEngine.Input in,CandleTimeframe tf,long now,double mid){
        if(!supports(tf)||!CandleForecastEngine.positive(mid)||in==null||in.candles==null||
                in.nowMs<=0||in.nowMs>now||now-in.nowMs>120_000L)return null;
        CandleEngine.Snapshot snap=in.candles.get(tf);
        if(snap==null||snap.timeframe!=tf||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||
                snap.lastResponseAtMs<=0||snap.lastResponseAtMs>now||now-snap.lastResponseAtMs>120_000L)return null;
        if(tf==CandleTimeframe.D1&&(snap.running==null||
                snap.running.openTimeMs>now||snap.running.closeTimeMs()<=now))return null;
        long session=tf==CandleTimeframe.D1?snap.running.openTimeMs:0L;
        Reading saved=active.get(tf);
        if(saved!=null&&saved.generatedAt<=now&&now<saved.expiresAt&&saved.session==session)return saved;
        CandleForecastEngine.Forecast f=CandleForecastEngine.chartForecast(in,tf,now);
        if(f==null)return null;
        IndicatorEngine.Result i=in.indicators.get(tf);
        SupplyDemandEngine.Result zones=in.zones==null?null:in.zones.get(tf);
        double target=CandleForecastEngine.technicalTarget(f.direction,mid,i.atr14,i,zones,f.targetOpen,now);
        long until=tf==CandleTimeframe.D1?snap.running.closeTimeMs():now+tf.durationMs;
        Reading result=new Reading(f.direction,mid,target,now,until,session);
        // If no scenario can be displayed, allow the next valid refresh to find one.
        if(Double.isFinite(target))active.put(tf,result);
        return result;
    }

    public double trendTarget(MarketAlertEngine.Input in,CandleTimeframe tf,long now,double mid,String trend){
        if(!supports(tf)||!CandleForecastEngine.positive(mid)||in==null||in.indicators==null||
                in.candles==null)return Double.NaN;
        CandleForecastEngine.Direction direction="bullish".equals(trend)?CandleForecastEngine.Direction.BULLISH:
                "bearish".equals(trend)?CandleForecastEngine.Direction.BEARISH:CandleForecastEngine.Direction.MIXED;
        if(direction==CandleForecastEngine.Direction.MIXED)return Double.NaN;
        IndicatorEngine.Result i=in.indicators.get(tf);
        CandleEngine.Snapshot s=in.candles.get(tf);
        if(i==null||s==null||s.closed.isEmpty()||!CandleForecastEngine.positive(i.atr14))return Double.NaN;
        return CandleForecastEngine.technicalTarget(direction,mid,i.atr14,i,in.zones==null?null:in.zones.get(tf),
                s.closed.get(s.closed.size()-1).closeTimeMs(),now);
    }
}
