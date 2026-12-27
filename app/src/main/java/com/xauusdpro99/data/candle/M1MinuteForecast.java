package com.xauusdpro99.data.candle;

import java.util.Arrays;
import java.util.ArrayList;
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
    private String evidence="NONE";
    private String model="M1_RULE_V2";
    private com.xauusdpro99.data.prediction.CausalForecastCalibration.Result calibration=com.xauusdpro99.data.prediction.CausalForecastCalibration.insufficient();
    private boolean evaluated;
    private boolean lateEstimate;
    private double target=Double.NaN,anchor=Double.NaN,projectedStart=Double.NaN;
    private long anchorAt=-1L,issuedAt=-1L,evaluatedAt=-1L;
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
        public final String direction,evidence,model;
        public final String validationLabel,probabilityEstimate;
        public final double target,anchor,projectedStart;
        public final long anchorAt;
        public final boolean reached;
        public final long minuteOpenMs,evaluatedAtMs;
        public final DataStatus dataStatus;
        public final boolean lateEstimate;
        private Reading(String direction,double target,boolean reached,long minuteOpenMs,DataStatus dataStatus,boolean lateEstimate,double anchor,long anchorAt,double projectedStart,String evidence,String model,String validationLabel,String probabilityEstimate,long evaluatedAtMs){
            this.direction=direction;this.evidence=evidence;this.model=model;this.validationLabel=validationLabel;this.probabilityEstimate=probabilityEstimate;this.target=target;this.reached=reached;
            this.minuteOpenMs=minuteOpenMs;this.evaluatedAtMs=evaluatedAtMs;this.dataStatus=dataStatus;this.lateEstimate=lateEstimate;this.anchor=anchor;this.anchorAt=anchorAt;this.projectedStart=projectedStart;
        }
    }
    private Reading noDirection(long open,DataStatus status){
        return new Reading(MIXED,Double.NaN,false,open,status,status==DataStatus.EVALUATED&&lateEstimate,Double.NaN,-1L,Double.NaN,status==DataStatus.EVALUATED?evidence:"NONE",model,calibration.label(),calibration.probability(MIXED),status==DataStatus.EVALUATED?evaluatedAt:-1L);
    }

    public String label(CandleEngine.Snapshot snapshot,long now,Long sourceAt,double liveMid){
        return update(snapshot,now,sourceAt,liveMid,Collections.emptyList(),Collections.emptyList()).direction;
    }

    public Reading update(CandleEngine.Snapshot snapshot,long now,Long sourceAt,double liveMid,
                          List<Double> resistance,List<Double> support){
        long open=minuteOpen(now);
        if(now<=0||open<minute)return noDirection(open,DataStatus.QUOTE_PENDING);
        if(open!=minute){minute=open;locked=null;evidence="NONE";model="M1_RULE_V2";calibration=com.xauusdpro99.data.prediction.CausalForecastCalibration.insufficient();evaluated=false;lateEstimate=false;target=Double.NaN;anchor=Double.NaN;anchorAt=-1L;issuedAt=-1L;evaluatedAt=-1L;projectedStart=Double.NaN;reached=false;}
        if(sourceAt==null||sourceAt<open||sourceAt>now||now-sourceAt>MAX_SOURCE_AGE_MS||
                !Double.isFinite(liveMid)||liveMid<=0)return noDirection(open,DataStatus.QUOTE_PENDING);
        if(locked!=null){
            observeQuote(sourceAt,now,liveMid);
            return new Reading(locked,target,reached,open,DataStatus.EVALUATED,lateEstimate,anchor,anchorAt,projectedStart,evidence,model,calibration.label(),calibration.probability(locked),evaluatedAt);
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
        evaluatedAt=now;
        lateEstimate=now-open>OPENING_WINDOW_MS;
        String momentum=FastTimeframeTrend.direction(snapshot,CandleTimeframe.M1,now,liveMid);
        ClosedSetup setup=closedSetup(snapshot.closed);
        calibration=com.xauusdpro99.data.prediction.CausalForecastCalibration.evaluate(snapshot,now);
        if(calibration.qualified){
            String direction=calibration.direction>0?"bullish":"bearish";
            Candle last=snapshot.closed.get(snapshot.closed.size()-1);
            double normal=typicalRange(snapshot.closed);
            if(!Double.isFinite(normal)||(calibration.direction>0?liveMid<last.close-.25*normal:liveMid>last.close+.25*normal)){
                evidence="CALIBRATED_LIVE_VETO";return noDirection(open,DataStatus.EVALUATED);
            }
            locked=direction;model="M1_CAL_V1";evidence="CALIBRATED_CLOSED_OHLC";
        }else if(setup!=ClosedSetup.NONE){
            // The pattern is selected using closed OHLC alone. A current quote can
            // veto a dislocated entry, but cannot create or reverse the setup.
            String direction=setup.bullish?"bullish":"bearish";
            Candle last=snapshot.closed.get(snapshot.closed.size()-1);
            double normal=typicalRange(snapshot.closed);
            boolean displaced=setup.bullish?liveMid<last.close-.25*normal:liveMid>last.close+.25*normal;
            if(displaced){evidence="CLOSED_SETUP_LIVE_VETO";return noDirection(open,DataStatus.EVALUATED);}
            if(momentum!=null&&!momentum.equals(direction)){evidence="CONFLICT";return noDirection(open,DataStatus.EVALUATED);}
            locked=direction;evidence=setup.name();
        }else{
            locked=momentum;evidence=locked==null?"NO_CLOSED_SETUP":"MOMENTUM";
        }
        if(locked==null){
            if(!isConsolidating(snapshot.closed,open,now,liveMid))return noDirection(open,DataStatus.EVALUATED);
            locked="sideways";evidence="CONSOLIDATION";
            anchor=liveMid;anchorAt=sourceAt;
            return new Reading(locked,Double.NaN,false,open,DataStatus.EVALUATED,lateEstimate,anchor,anchorAt,projectedStart,evidence,model,calibration.label(),calibration.probability(locked),evaluatedAt);
        }
        anchor=liveMid;anchorAt=sourceAt;issuedAt=now;
        boolean up="bullish".equals(locked);
        target=selectTarget(snapshot.closed,open,now,liveMid,up,up?resistance:support);
        double candidate=selectTarget(snapshot.closed,open,now,liveMid,!up,up?support:resistance);
        projectedStart=conditionalStart(snapshot.closed,open,now,liveMid,target,candidate,up);
        return new Reading(locked,target,false,open,DataStatus.EVALUATED,lateEstimate,anchor,anchorAt,projectedStart,evidence,model,calibration.label(),calibration.probability(locked),evaluatedAt);
    }

    /** Called on each validated tick, independently of the chart refresh cadence. */
    public boolean observeQuote(Long sourceAt,long now,double mid){
        if(reached||locked==null||minuteOpen(now)!=minute||
                !com.xauusdpro99.data.prediction.ForecastTargetTouch.eligible(issuedAt,minute+CandleTimeframe.M1.durationMs,sourceAt,now)||
                !com.xauusdpro99.data.prediction.ForecastTargetTouch.reached(locked,target,mid))return false;
        reached=true;return true;
    }

    public static final long PREVIEW_WINDOW_MS=5_000L;
    public static boolean inPreviewWindow(long now){
        return now>0&&now-minuteOpen(now)>=CandleTimeframe.M1.durationMs-PREVIEW_WINDOW_MS;
    }

    // Separate, provisional reading for the NEXT candle during the final five seconds.
    // It does not change the locked current-minute forecast, database or trading signals.
    public static final class Preview {
        public final String direction;
        public final double target;
        public final long targetMinute;
        Preview(String direction,double target,long targetMinute){
            this.direction=direction;this.target=target;this.targetMinute=targetMinute;
        }
    }
    static boolean previewUsable(CandleEngine.Snapshot snapshot,long now){
        if(!inPreviewWindow(now)||snapshot==null||snapshot.timeframe!=CandleTimeframe.M1||
                snapshot.kind!=CandleEngine.DataKind.NATIVE||snapshot.sourceStatus!=CandleEngine.SourceStatus.LIVE||
                snapshot.lastResponseAtMs>now||snapshot.lastResponseAtMs<minuteOpen(now)+CandleTimeframe.M1.durationMs-PREVIEW_WINDOW_MS||
                !continuousEvidence(snapshot.closed,minuteOpen(now),now))return false;
        Candle running=snapshot.running;
        return running!=null&&running.isOpen&&CandleEngine.nativeRest(running)&&
                running.openTimeMs==minuteOpen(now)&&running.receivedAtMs>=minuteOpen(now)+CandleTimeframe.M1.durationMs-PREVIEW_WINDOW_MS&&
                running.receivedAtMs<=now&&CandleEngine.isValid(running,now);
    }
    public static Preview preview(CandleEngine.Snapshot snapshot,long now,Long quoteAt,double liveMid,
                                  List<Double> resistance,List<Double> support){
        if(!previewUsable(snapshot,now)||quoteAt==null||quoteAt>now||now-quoteAt>PREVIEW_WINDOW_MS||
                !Double.isFinite(liveMid)||liveMid<=0)return null;
        long next=minuteOpen(now)+CandleTimeframe.M1.durationMs;
        List<Candle> observations=new ArrayList<>(snapshot.closed);
        observations.add(snapshot.running); // remains OPEN; geometry only, never passed to the closed model.
        ClosedSetup setup=closedSetup(observations);
        double normal=typicalRange(observations);
        if(setup==ClosedSetup.NONE||!Double.isFinite(normal)||normal<.02||
                (setup.bullish?liveMid<snapshot.running.close-.25*normal:liveMid>snapshot.running.close+.25*normal))
            return new Preview(MIXED,Double.NaN,next);
        boolean up=setup.bullish;
        double best=Double.NaN,min=Math.max(.02,normal*.05),max=1.25*normal;
        List<Double> levels=up?resistance:support;
        if(levels!=null)for(Double level:levels)if(level!=null)best=closer(best,level,liveMid,up,min,max);
        List<Candle> bars=snapshot.closed;
        for(int j=Math.max(1,bars.size()-24);j<bars.size()-1;j++){
            Candle l=bars.get(j-1),c=bars.get(j),r=bars.get(j+1);
            if(!valid(l,minuteOpen(now),now)||!valid(c,minuteOpen(now),now)||!valid(r,minuteOpen(now),now)||
                    l.closeTimeMs()!=c.openTimeMs||c.closeTimeMs()!=r.openTimeMs)continue;
            if(up&&c.high>l.high&&c.high>r.high)best=closer(best,c.high,liveMid,true,min,max);
            if(!up&&c.low<l.low&&c.low<r.low)best=closer(best,c.low,liveMid,false,min,max);
        }
        return new Preview(up?"bullish":"bearish",best,next);
    }

    private enum ClosedSetup {
        NONE(false), BULLISH_REJECTION(true), BEARISH_REJECTION(false),
        BULLISH_BREAKOUT(true), BEARISH_BREAKOUT(false);
        final boolean bullish;
        ClosedSetup(boolean bullish){this.bullish=bullish;}
    }

    // All eight closed bars have already been validated, including exact minute
    // continuity and observed receipt times. The six earlier ranges define scale.
    private static double typicalRange(List<Candle> bars){
        int n=bars.size();
        double[] ranges=new double[6];
        for(int i=0;i<6;i++){Candle b=bars.get(n-8+i);ranges[i]=b.high-b.low;}
        Arrays.sort(ranges);
        return (ranges[2]+ranges[3])*.5;
    }

    private static ClosedSetup closedSetup(List<Candle> bars){
        int n=bars.size();
        double normal=typicalRange(bars);
        if(!Double.isFinite(normal)||normal<.02)return ClosedSetup.NONE;
        Candle c=bars.get(n-1),p=bars.get(n-2),q=bars.get(n-3);
        double range=c.high-c.low;
        if(!Double.isFinite(range)||range<.02)return ClosedSetup.NONE;
        double upper=c.high-Math.max(c.open,c.close),lower=Math.min(c.open,c.close)-c.low;
        double location=(c.close-c.low)/range,body=(c.close-c.open)/normal;
        double high=Math.max(p.high,q.high),low=Math.min(p.low,q.low);
        // A wick at a prior extreme with a close back inside shows rejection,
        // even when the candle body is small or of the opposite color.
        boolean downReject=c.high>=high-.15*normal&&c.close<high-.15*normal&&
                upper>=.45*normal&&upper>=.50*range&&upper>=2*lower+.05*normal&&location<=.40;
        boolean upReject=c.low<=low+.15*normal&&c.close>low+.15*normal&&
                lower>=.45*normal&&lower>=.50*range&&lower>=2*upper+.05*normal&&location>=.60;
        // A moderate close through BOTH prior bars can indicate continuation
        // without requiring two same-direction bodies or a very large candle.
        boolean downBreak=c.close<low-.03*normal&&body<=-.45&&location<=.22&&
                c.close-p.close<=-.25*normal;
        boolean upBreak=c.close>high+.03*normal&&body>=.45&&location>=.78&&
                c.close-p.close>=.25*normal;
        boolean up=upReject||upBreak,down=downReject||downBreak;
        if(up==down)return ClosedSetup.NONE;
        return up?(upReject?ClosedSetup.BULLISH_REJECTION:ClosedSetup.BULLISH_BREAKOUT):
                (downReject?ClosedSetup.BEARISH_REJECTION:ClosedSetup.BEARISH_BREAKOUT);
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
