package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Descriptive market context and fixed, retrospective regime hypotheses. Not a trade signal. */
public final class MarketRegimeEngine {
    public enum Regime { TREND_UP, TREND_DOWN, SIDEWAYS, EXTREME_VOLATILITY, TRANSITION, UNAVAILABLE }
    private static final int HISTORY=36, BASE=24, TREND=12, RECENT=5;
    private MarketRegimeEngine(){}
    public static final class Result {
        public final Regime regime;
        public final double efficiency, rangeRatio, displacement;
        public final int sampleCount;
        Result(Regime regime,double efficiency,double ratio,double displacement,int n){
            this.regime=regime;this.efficiency=efficiency;rangeRatio=ratio;this.displacement=displacement;sampleCount=n;
        }
        public String label(){
            switch(regime){
                case TREND_UP:return "TREND NAIK";
                case TREND_DOWN:return "TREND TURUN";
                case SIDEWAYS:return "SIDEWAYS";
                case EXTREME_VOLATILITY:return "VOLATILITAS EKSTREM";
                case TRANSITION:return "TRANSISI / MIXED";
                default:return "DATA BELUM CUKUP / STALE";
            }
        }
        public String detail(){
            if(regime==Regime.UNAVAILABLE)return label();
            return String.format(Locale.US,"%s | efisiensi %.2f | rasio range %.2f | n=%d",
                label(),efficiency,rangeRatio,sampleCount);
        }
        /** Candidate hypothesis only. No changes to incumbent forecast or entry gate. */
        public String hypothesis(){
            switch(regime){
                case TREND_UP:case TREND_DOWN:return "kelanjutan tren (uji bayangan)";
                case SIDEWAYS:return "reversi ke rata-rata (uji bayangan)";
                default:return "abstain (uji bayangan)";
            }
        }
    }
    private static final Result EMPTY=new Result(Regime.UNAVAILABLE,Double.NaN,Double.NaN,Double.NaN,0);
    public static Result evaluate(CandleEngine.Snapshot snapshot,long now){
        if(!usable(snapshot,now))return EMPTY;
        int n=snapshot.closed.size();
        return evaluatePrefix(snapshot.closed,snapshot.timeframe,n,now);
    }
    private static boolean usable(CandleEngine.Snapshot s,long now){
        if(s==null||s.timeframe==null||s.closed==null||s.closed.size()<HISTORY||
           s.sourceStatus!=CandleEngine.SourceStatus.LIVE||s.lastResponseAtMs<=0||
           s.lastResponseAtMs>now||now-s.lastResponseAtMs>Math.max(120_000L,2*s.timeframe.durationMs))return false;
        Candle c=s.closed.get(s.closed.size()-1);
        return valid(c,s.timeframe,now)&&now-c.closeTimeMs()<=Math.max(120_000L,2*s.timeframe.durationMs);
    }
    private static boolean valid(Candle c,CandleTimeframe tf,long now){
        return c!=null&&c.timeframe==tf&&!c.isOpen&&CandleEngine.isValid(c,now)
                &&c.receivedAtMs>=c.closeTimeMs()&&c.receivedAtMs<=now;
    }
    private static boolean adjacent(Candle a,Candle b,CandleTimeframe tf){
        long gap=b.openTimeMs-a.openTimeMs;
        // D1 is a sequence of observed daily session bars, not a synthesized seven-day series.
        // Missing intraday/weekly intervals invalidate the window. Daily gaps above four days do too.
        return tf==CandleTimeframe.D1?gap>=tf.durationMs&&gap<=4*tf.durationMs&&gap%tf.durationMs==0:gap==tf.durationMs;
    }
    static Result evaluatePrefix(List<Candle> bars,CandleTimeframe tf,int end,long cutoff){
        if(bars==null||tf==null||end<HISTORY||end>bars.size())return EMPTY;
        int start=end-HISTORY;
        for(int i=start;i<end;i++){
            Candle c=bars.get(i);
            if(!valid(c,tf,cutoff)||(i>start&&!adjacent(bars.get(i-1),c,tf)))return EMPTY;
        }
        double[] baseline=new double[BASE];
        for(int i=0;i<BASE;i++)baseline[i]=bars.get(start+i).high-bars.get(start+i).low;
        Arrays.sort(baseline);
        double median=(baseline[BASE/2-1]+baseline[BASE/2])*.5;
        if(!Double.isFinite(median)||median<=0)return EMPTY;
        double recent=0;
        for(int i=end-RECENT;i<end;i++)recent+=bars.get(i).high-bars.get(i).low;
        double ratio=recent/(RECENT*median);
        double displacement=bars.get(end-1).close-bars.get(end-TREND-1).close;
        double walk=0;
        for(int i=end-TREND;i<end;i++)walk+=Math.abs(bars.get(i).close-bars.get(i-1).close);
        double efficiency=walk>0?Math.abs(displacement)/walk:0;
        double normalized=displacement/median;
        if(!Double.isFinite(ratio)||!Double.isFinite(efficiency)||!Double.isFinite(normalized))return EMPTY;
        Regime regime;
        if(ratio>=2.5)regime=Regime.EXTREME_VOLATILITY;
        else if(efficiency>=.60&&Math.abs(normalized)>=2)regime=normalized>0?Regime.TREND_UP:Regime.TREND_DOWN;
        else if(efficiency<=.35&&Math.abs(normalized)<=2)regime=Regime.SIDEWAYS;
        else regime=Regime.TRANSITION;
        return new Result(regime,efficiency,ratio,normalized,HISTORY);
    }
    private static int direction(Candle c){
        double r=c.high-c.low,body=c.close-c.open;
        return r<=0||Math.abs(body)<=r*.1?0:body>0?1:-1;
    }
    private static int hypothesis(List<Candle> b,int end,Result r){
        if(r.regime==Regime.TREND_UP)return 1;
        if(r.regime==Regime.TREND_DOWN)return -1;
        if(r.regime!=Regime.SIDEWAYS)return 0;
        double mean=0;
        for(int i=end-TREND;i<end;i++)mean+=b.get(i).close;
        mean/=TREND;
        double price=b.get(end-1).close;
        return mean>price?1:mean<price?-1:0;
    }
    public static final class Audit {
        public final int eligible, paired, wins, baselineWins;
        Audit(int eligible,int paired,int wins,int baselineWins){
            this.eligible=eligible;this.paired=paired;this.wins=wins;this.baselineWins=baselineWins;
        }
        public String detail(){
            if(paired==0)return "uji bayangan: n=0; akurasi belum terukur (eligible="+eligible+")";
            return String.format(Locale.US,"uji bayangan: %d/%d | baseline %d/%d | cakupan %d/%d (bukan probabilitas LIVE)",wins,paired,baselineWins,paired,paired,eligible);
        }
    }
    /**
     * Paired closed-next-bar comparisons on a single latest known snapshot.
     * Each feature window excludes its following outcome. Not a recorded live-forward trial:
     * old receipt times may be after a retrospective origin, so do not claim online accuracy.
     */
    public static Audit audit(CandleEngine.Snapshot s,long cutoff,Regime only){
        if(!usable(s,cutoff)||only==null||only==Regime.UNAVAILABLE)return new Audit(0,0,0,0);
        List<Candle> b=s.closed;
        int eligible=0,paired=0,wins=0,baseWins=0;
        for(int end=Math.max(HISTORY,b.size()-264);end<b.size();end++){
            Result r=evaluatePrefix(b,s.timeframe,end,cutoff);
            if(r.regime!=only)continue;
            Candle previous=b.get(end-1),next=b.get(end);
            if(!valid(next,s.timeframe,cutoff)||!adjacent(previous,next,s.timeframe))continue;
            eligible++;
            int candidate=hypothesis(b,end,r),base=direction(previous),actual=direction(next);
            if(candidate==0||base==0)continue; // identical directional issued-case cohort
            paired++;if(candidate==actual)wins++;if(base==actual)baseWins++;
        }
        return new Audit(eligible,paired,wins,baseWins);
    }
}
