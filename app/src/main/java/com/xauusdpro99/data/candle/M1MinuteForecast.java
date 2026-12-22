package com.xauusdpro99.data.candle;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** One prospective chart forecast per current M1 candle; no notification or trade consumer. */
public final class M1MinuteForecast {
    static final long OPENING_WINDOW_MS=25_000L;
    static final long LAST_ESTIMATE_MS=55_000L;
    static final long MAX_SOURCE_AGE_MS=15_000L;
    private static final String MIXED="belum terkonfirmasi";
    private long minute=-1L;
    private String locked;
    private boolean evaluated;
    private boolean lateEstimate;
    private double target=Double.NaN,anchor=Double.NaN,projectedStart=Double.NaN;
    private long anchorAt=-1L;
    private boolean reached;

    // A future provider timestamp cannot become evidence before the phone received that tick.
    // Match the connection's ordinary two-second clock tolerance, only on this chart.
    public static Long quoteTimeForChart(Long sourceAt,long receivedAt,long now){
        return quoteTimeForChart(sourceAt,receivedAt,now,null);
    }
    // Use provider-reported age for the same bounded lead the connection accepts.
    // Clamp to receipt; never use evidence before it was observed.
    public static Long quoteTimeForChart(Long sourceAt,long receivedAt,long now,Double providerAge){
        if(sourceAt==null||sourceAt<=0||receivedAt<=0||receivedAt>now)return null;
        if(providerAge!=null&&(!Double.isFinite(providerAge)||providerAge<0||providerAge>15))return null;
        long lead=sourceAt-receivedAt;
        if(lead>2_000L&&(lead>10_000L||providerAge==null))return null;
        return Math.min(sourceAt,receivedAt);
    }

    public enum DataStatus { QUOTE_PENDING, CANDLE_PENDING, CANDLE_GAP, TOO_LATE, EVALUATED }

    static long minuteOpen(long now) { return now-Math.floorMod(now,CandleTimeframe.M1.durationMs); }

    public static final class Reading {
        public final String direction;
        public final double target,anchor,projectedStart;
        public final long anchorAt;
        public final boolean reached;
        public final long minuteOpenMs;
        public final DataStatus dataStatus;
        public final boolean lateEstimate;
        private Reading(String direction,double target,boolean reached,long minuteOpenMs,DataStatus dataStatus,boolean lateEstimate,double anchor,long anchorAt,double projectedStart){
            this.direction=direction;this.target=target;this.reached=reached;
            this.minuteOpenMs=minuteOpenMs;this.dataStatus=dataStatus;this.lateEstimate=lateEstimate;this.anchor=anchor;this.anchorAt=anchorAt;this.projectedStart=projectedStart;
        }
    }
    private Reading noDirection(long open,DataStatus status){
        return new Reading(MIXED,Double.NaN,false,open,status,status==DataStatus.EVALUATED&&lateEstimate,Double.NaN,-1L,Double.NaN);
    }

    public String label(CandleEngine.Snapshot snapshot,long now,Long sourceAt,double liveMid){
        return update(snapshot,now,sourceAt,liveMid,Collections.emptyList(),Collections.emptyList()).direction;
    }

    public Reading update(CandleEngine.Snapshot snapshot,long now,Long sourceAt,double liveMid,
                          List<Double> resistance,List<Double> support){
        long open=minuteOpen(now);
        if(now<=0||open<minute)return noDirection(open,DataStatus.QUOTE_PENDING);
        if(open!=minute){minute=open;locked=null;evaluated=false;lateEstimate=false;target=Double.NaN;anchor=Double.NaN;anchorAt=-1L;projectedStart=Double.NaN;reached=false;}
        if(sourceAt==null||sourceAt<open||sourceAt>now||now-sourceAt>MAX_SOURCE_AGE_MS||
                !Double.isFinite(liveMid)||liveMid<=0)return noDirection(open,DataStatus.QUOTE_PENDING);
        if(locked!=null){
            if(Double.isFinite(target)&&("bullish".equals(locked)?liveMid>=target:liveMid<=target))reached=true;
            return new Reading(locked,target,reached,open,DataStatus.EVALUATED,lateEstimate,anchor,anchorAt,projectedStart);
        }
        // MIXED is a valid result if the engine already evaluated this minute. Closing
        // the opening window must not relabel an evaluated result as missing data.
        if(evaluated&&now-open>OPENING_WINDOW_MS)return noDirection(open,DataStatus.EVALUATED);
        // Only use the exact prior native close, not a cached direction from the previous minute.
        if(!M1ForecastFeed.ready(snapshot,open,now))return noDirection(open,evaluated?DataStatus.EVALUATED:DataStatus.CANDLE_PENDING);
        if(!continuousEvidence(snapshot.closed,open,now))return noDirection(open,evaluated?DataStatus.EVALUATED:DataStatus.CANDLE_GAP);
        // A late first calculation is a remaining-minute estimate, not an opening forecast.
        if(now-open>LAST_ESTIMATE_MS)return noDirection(open,DataStatus.TOO_LATE);
        evaluated=true;
        lateEstimate=now-open>OPENING_WINDOW_MS;
        locked=FastTimeframeTrend.direction(snapshot,CandleTimeframe.M1,now,liveMid);
        if(locked==null){
            if(!isConsolidating(snapshot.closed,open,now,liveMid))return noDirection(open,DataStatus.EVALUATED);
            locked="sideways";
            anchor=liveMid;anchorAt=sourceAt;
            return new Reading(locked,Double.NaN,false,open,DataStatus.EVALUATED,lateEstimate,anchor,anchorAt,projectedStart);
        }
        anchor=liveMid;anchorAt=sourceAt;
        boolean up="bullish".equals(locked);
        target=selectTarget(snapshot.closed,open,now,liveMid,up,up?resistance:support);
        double candidate=selectTarget(snapshot.closed,open,now,liveMid,!up,up?support:resistance);
        projectedStart=conditionalStart(snapshot.closed,open,now,liveMid,target,candidate,up);
        return new Reading(locked,target,false,open,DataStatus.EVALUATED,lateEstimate,anchor,anchorAt,projectedStart);
    }

    static boolean continuousEvidence(List<Candle> bars,long open,long now){
        int end=bars.size();
        if(end<8)return false;
        for(int j=end-8;j<end;j++){
            Candle c=bars.get(j);
            if(!valid(c,open,now)||c.closeTimeMs()!=open-(end-1-j)*CandleTimeframe.M1.durationMs)return false;
        }
        return true;
    }

    private static boolean isConsolidating(List<Candle> bars,long open,long now,double liveMid){
        if(bars.size()<8)return false;
        int n=bars.size();
        double[] ranges=new double[6];
        for(int k=n-8;k<n;k++){
            Candle c=bars.get(k);
            if(!valid(c,open,now)||(k>n-8&&bars.get(k-1).closeTimeMs()!=c.openTimeMs))return false;
            if(k<n-2)ranges[k-(n-8)]=c.high-c.low;
        }
        Arrays.sort(ranges);
        double typical=(ranges[2]+ranges[3])*.5;
        if(!Double.isFinite(typical)||typical<.02)return false;
        Candle a=bars.get(n-2),b=bars.get(n-1);
        double span=Math.max(a.high,b.high)-Math.min(a.low,b.low);
        return span<=typical*.85&&Math.abs(a.close-a.open)<=typical*.25&&
                Math.abs(b.close-b.open)<=typical*.25&&Math.abs(a.close-b.close)<=typical*.28&&
                liveMid>=Math.min(a.low,b.low)&&liveMid<=Math.max(a.high,b.high);
    }

    private static double selectTarget(List<Candle> bars,long open,long now,double mid,boolean up,List<Double> levels){
        int count=bars.size();
        if(count<8)return Double.NaN;
        double[] ranges=new double[6];
        for(int j=0;j<6;j++){
            Candle c=bars.get(count-8+j);
            if(!valid(c,open,now))return Double.NaN;
            ranges[j]=c.high-c.low;
        }
        Arrays.sort(ranges);
        double typical=(ranges[2]+ranges[3])*.5;
        if(!Double.isFinite(typical)||typical<.02)return Double.NaN;
        double remaining=(open+CandleTimeframe.M1.durationMs-now)/(double)CandleTimeframe.M1.durationMs;
        // A late estimate cannot use a full minute's price budget.
        double fraction=now-open>OPENING_WINDOW_MS?Math.sqrt(Math.max(0,remaining)):1d;
        double min=Math.max(.02,typical*.05),max=typical*1.25*fraction,best=Double.NaN;
        if(levels!=null)for(Double level:levels)if(level!=null)best=closer(best,level,mid,up,min,max);
        for(int j=Math.max(1,count-24);j<count-1;j++){
            Candle l=bars.get(j-1),c=bars.get(j),r=bars.get(j+1);
            if(!valid(l,open,now)||!valid(c,open,now)||!valid(r,open,now)||
                    l.closeTimeMs()!=c.openTimeMs||c.closeTimeMs()!=r.openTimeMs)continue;
            if(up&&c.high>l.high&&c.high>r.high)best=closer(best,c.high,mid,true,min,max);
            if(!up&&c.low<l.low&&c.low<r.low)best=closer(best,c.low,mid,false,min,max);
        }
        return best;
    }

    private static boolean valid(Candle c,long open,long now){
        return c!=null&&!c.isOpen&&c.timeframe==CandleTimeframe.M1&&c.closeTimeMs()<=open&&
            c.receivedAtMs>=c.closeTimeMs()&&c.receivedAtMs<=now&&CandleEngine.isValid(c,now);
    }

    // A retest at an observed level is conditional, not a guaranteed first leg.
    private static double conditionalStart(List<Candle> bars,long open,long now,double mid,double target,double candidate,boolean up){
        if(!Double.isFinite(target)||!Double.isFinite(candidate)||bars.size()<8)return Double.NaN;
        double[] ranges=new double[6];
        for(int j=0;j<6;j++){
            Candle b=bars.get(bars.size()-8+j);
            if(!valid(b,open,now))return Double.NaN;
            ranges[j]=b.high-b.low;
        }
        Arrays.sort(ranges);
        double scale=(ranges[2]+ranges[3])*.5;
        if(now-open>OPENING_WINDOW_MS)scale*=Math.sqrt(Math.max(0,(open+CandleTimeframe.M1.durationMs-now)/(double)CandleTimeframe.M1.durationMs));
        double approach=up?mid-candidate:candidate-mid;
        double leg=up?target-candidate:candidate-target;
        if(approach<.02||approach>.35*scale||leg<=0||approach+leg>1.35*scale)return Double.NaN;
        return candidate;
    }

    private static double closer(double best,double level,double mid,boolean up,double min,double max){
        if(!Double.isFinite(level)||level<=0)return best;
        double rounded=Math.round(level*100d)/100d;
        double gap=up?rounded-mid:mid-rounded;
        if(gap<min||gap>max)return best;
        return !Double.isFinite(best)||(up?rounded<best:rounded>best)?rounded:best;
    }
}
