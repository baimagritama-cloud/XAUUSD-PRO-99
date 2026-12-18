package com.xauusdpro99.data.alert;

import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.structure.MarketStructureEngine;

/** Informational higher-frame context only; never alters direction, target or publication gates. */
public final class MonitoringTrendContext {
    private MonitoringTrendContext(){}
    public static boolean applies(MarketAlertEngine.Type type){
        return type!=null&&type!=MarketAlertEngine.Type.NEWS_ALERT&&!MarketAlertEngine.isTradeAlert(type);
    }
    public static String summary(MarketAlertEngine.Type type,MarketAlertEngine.Input input,long now){
        if(!applies(type))return "";
        return "Trend H1 "+label(input,CandleTimeframe.H1,now)+", H4 "+label(input,CandleTimeframe.H4,now)+", D1 "+label(input,CandleTimeframe.D1,now)+".";
    }
    /** Same informational per-frame classifier for notification context and chart columns. */
    public static String label(MarketAlertEngine.Input in,CandleTimeframe tf,long now){
        if(tf==null||in==null||in.candles==null||in.indicators==null||in.structures==null||
           in.nowMs<=0||now<in.nowMs||now-in.nowMs>tf.durationMs)return "belum terkonfirmasi";
        CandleEngine.Snapshot snap=in.candles.get(tf);
        IndicatorEngine.Result i=in.indicators.get(tf);
        MarketStructureEngine.Result m=in.structures.get(tf);
        if(snap==null||snap.timeframe!=tf||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||
           i==null||m==null||!tf.name().equals(i.timeframe)||!tf.name().equals(m.timeframe)||
           (i.validity!=IndicatorEngine.Validity.LIVE&&i.validity!=IndicatorEngine.Validity.NOT_ENOUGH_DATA)||
           m.validity==null||!m.validity.startsWith("VALID CLOSED OHLC"))return "belum terkonfirmasi";
        // EMA50/ADX/DI may be available before EMA200 and the full Indicator Center are ready.
        // This is display context, not permission to publish a directional alert or trade.
        Candle last=null;
        int count=0;
        for(Candle bar:snap.closed){
            if(bar==null||bar.isOpen||bar.timeframe!=tf||!bar.isClosedAt(now)||!CandleEngine.isValid(bar,now))return "belum terkonfirmasi";
            if(last!=null&&bar.openTimeMs<=last.openTimeMs)return "belum terkonfirmasi";
            last=bar;count++;
        }
        if(count<50||last==null||i.closedBars!=count||m.closedBars!=count||
           now-last.closeTimeMs()>tf.durationMs||!fresh(i.updatedAtMs,last.closeTimeMs(),now,tf.durationMs)||
           !fresh(m.updatedAtMs,last.closeTimeMs(),now,tf.durationMs)||
           !fresh(snap.lastResponseAtMs,last.closeTimeMs(),now,2*tf.durationMs))return "belum terkonfirmasi";
        TrendContinuationEngine.State state=TrendContinuationEngine.classify(m.trend,i.adx14,i.plusDi14,i.minusDi14,i.ema20,i.ema50,last.close);
        if(state==TrendContinuationEngine.State.BULLISH&&!MarketStructureEngine.transitionOpposes(m.transition,true))return "bullish";
        if(state==TrendContinuationEngine.State.BEARISH&&!MarketStructureEngine.transitionOpposes(m.transition,false))return "bearish";
        if(state==TrendContinuationEngine.State.SIDEWAYS)return "sideways";
        return "belum terkonfirmasi";
    }
    private static boolean fresh(long at,long closedAt,long now,long limit){
        return at>=closedAt&&at<=now&&now-at<=limit;
    }
    public static String append(String base,String context){
        if(context==null||context.isEmpty())return base;
        if(base==null||base.trim().isEmpty())return context;
        String clean=base.trim();
        return clean+(clean.endsWith(".")?" ":". ")+context;
    }
}
