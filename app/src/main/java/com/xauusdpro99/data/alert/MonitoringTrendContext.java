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
        return "Trend H1 "+context(input,CandleTimeframe.H1,now)+", H4 "+context(input,CandleTimeframe.H4,now)+", D1 "+context(input,CandleTimeframe.D1,now)+".";
    }
    /** Canonical strong trend remains available to existing consumers. Grades below are informational only. */
    public static String label(MarketAlertEngine.Input in,CandleTimeframe tf,long now){
        Grade grade=assess(in,tf,now);
        return grade==Grade.BULLISH_STRONG?"bullish":grade==Grade.BEARISH_STRONG?"bearish":
                grade==Grade.SIDEWAYS?"sideways":"belum terkonfirmasi";
    }
    public enum Grade {
        BULLISH_STRONG("bullish","BULLISH KUAT"), BEARISH_STRONG("bearish","BEARISH KUAT"),
        POTENTIAL_BULLISH("potensi bullish","POTENSI BULLISH"), POTENTIAL_BEARISH("potensi bearish","POTENSI BEARISH"),
        SIDEWAYS("sideways","SIDWAY"), MIXED("mixed","MIXED"),
        INSUFFICIENT_EVIDENCE("bukti kurang","BUKTI ARAH BELUM CUKUP"),
        DATA_UNAVAILABLE("data belum cukup","DATA BELUM CUKUP");
        public final String label,description;
        Grade(String label,String description){this.label=label;this.description=description;}
    }
    private static String context(MarketAlertEngine.Input in,CandleTimeframe tf,long now){
        Grade g=assess(in,tf,now);
        return g==Grade.POTENTIAL_BULLISH||g==Grade.POTENTIAL_BEARISH||g==Grade.MIXED?g.label:
                g==Grade.BULLISH_STRONG?"bullish":g==Grade.BEARISH_STRONG?"bearish":
                g==Grade.SIDEWAYS?"sideways":"belum terkonfirmasi";
    }
    public static Grade assess(MarketAlertEngine.Input in,CandleTimeframe tf,long now){
        if(tf==null||in==null||in.candles==null||in.indicators==null||in.structures==null||
           in.nowMs<=0||now<in.nowMs||now-in.nowMs>tf.durationMs)return Grade.DATA_UNAVAILABLE;
        CandleEngine.Snapshot snap=in.candles.get(tf);
        IndicatorEngine.Result i=in.indicators.get(tf);
        MarketStructureEngine.Result m=in.structures.get(tf);
        if(snap==null||snap.timeframe!=tf||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||
           i==null||m==null||!tf.name().equals(i.timeframe)||!tf.name().equals(m.timeframe)||
           (i.validity!=IndicatorEngine.Validity.LIVE&&i.validity!=IndicatorEngine.Validity.NOT_ENOUGH_DATA)||
           m.validity==null||!m.validity.startsWith("VALID CLOSED OHLC"))return Grade.DATA_UNAVAILABLE;
        // EMA50/ADX/DI may be available before EMA200 and the full Indicator Center are ready.
        // This is display context, not permission to publish a directional alert or trade.
        Candle last=null;
        int count=0;
        for(Candle bar:snap.closed){
            if(bar==null||bar.isOpen||bar.timeframe!=tf||!bar.isClosedAt(now)||!CandleEngine.isValid(bar,now))return Grade.DATA_UNAVAILABLE;
            if(last!=null&&bar.openTimeMs<=last.openTimeMs)return Grade.DATA_UNAVAILABLE;
            last=bar;count++;
        }
        if(count<50||last==null||i.closedBars!=count||m.closedBars!=count||
           now-last.closeTimeMs()>tf.durationMs||!fresh(i.updatedAtMs,last.closeTimeMs(),now,tf.durationMs)||
           !fresh(m.updatedAtMs,last.closeTimeMs(),now,tf.durationMs)||
           !fresh(snap.lastResponseAtMs,last.closeTimeMs(),now,2*tf.durationMs))return Grade.DATA_UNAVAILABLE;
        TrendContinuationEngine.State state=TrendContinuationEngine.classify(m.trend,i.adx14,i.plusDi14,i.minusDi14,i.ema20,i.ema50,last.close);
        if(state==TrendContinuationEngine.State.BULLISH&&!MarketStructureEngine.transitionOpposes(m.transition,true))return Grade.BULLISH_STRONG;
        if(state==TrendContinuationEngine.State.BEARISH&&!MarketStructureEngine.transitionOpposes(m.transition,false))return Grade.BEARISH_STRONG;
        if(state==TrendContinuationEngine.State.SIDEWAYS)return Grade.SIDEWAYS;
        // The same closed snapshot has enough data to grade weak evidence. Never use an open candle.
        if(!positive(i.ema20)||!positive(i.ema50)||!positive(i.atr14)||!positive(i.momentum14)||
                !percent(i.adx14)||!percent(i.plusDi14)||!percent(i.minusDi14)||!percent(i.rsi14))
            return Grade.DATA_UNAVAILABLE;
        Candle prior=snap.closed.get(count-2),older=snap.closed.get(count-3);
        // Don't infer momentum across a missing interval (including market closures).
        boolean consecutive=last.openTimeMs-prior.openTimeMs==tf.durationMs&&prior.openTimeMs-older.openTimeMs==tf.durationMs;
        double a=(prior.close-older.close)/i.atr14,b=(last.close-prior.close)/i.atr14;
        int price=consecutive&&a>=.10&&b>=.10&&a+b>=.35?1:
                consecutive&&a<=-.10&&b<=-.10&&a+b<=-.35?-1:0;
        int structure=m.trend==MarketStructureEngine.Trend.BULLISH?1:m.trend==MarketStructureEngine.Trend.BEARISH?-1:0;
        int regime=i.ema20>i.ema50&&last.close>i.ema20&&i.plusDi14>i.minusDi14?1:
                i.ema20<i.ema50&&last.close<i.ema20&&i.minusDi14>i.plusDi14?-1:0;
        int momentum=i.rsi14>55&&i.momentum14>100?1:i.rsi14<45&&i.momentum14<100?-1:0;
        return potential(structure,regime,price,momentum,
                MarketStructureEngine.transitionOpposes(m.transition,true),
                MarketStructureEngine.transitionOpposes(m.transition,false));
    }
    /** Independent evidence families; no probability or confirmed trade is implied by the grade. */
    static Grade potential(int structure,int regime,int price,int momentum,boolean opposesUp,boolean opposesDown){
        int up=0,down=0;
        for(int vote:new int[]{structure,regime,price,momentum}){
            if(vote>0)up++;else if(vote<0)down++;
        }
        if((up>0&&down>0)||(up>0&&opposesUp)||(down>0&&opposesDown))return Grade.MIXED;
        if(up>=2&&(regime>0||price>0))return Grade.POTENTIAL_BULLISH;
        if(down>=2&&(regime<0||price<0))return Grade.POTENTIAL_BEARISH;
        return Grade.INSUFFICIENT_EVIDENCE;
    }
    private static boolean positive(Double v){return v!=null&&Double.isFinite(v)&&v>0;}
    private static boolean percent(Double v){return v!=null&&Double.isFinite(v)&&v>=0&&v<=100;}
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
