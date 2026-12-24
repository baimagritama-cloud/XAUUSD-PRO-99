package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.*;

/**
 * Fixed, interpretable candidate pool calibrated independently on each timeframe.
 * A chronological model-selection policy is evaluated on previously unseen closes.
 * There is no tuning on the current outcome, guessed probability, or trade signal.
 */
public final class CausalForecastCalibration {
    public static final int MIN_CASES=30;
    private static final int FEATURES=12, MAX_HISTORY=300, TRAIN_WINDOW=220, MODELS=10;
    private static final EnumMap<CandleTimeframe,Cache> CACHE=new EnumMap<>(CandleTimeframe.class);
    private CausalForecastCalibration(){}
    public static final class Result {
        public final int direction, hits, cases, baselineHits, eligible, model;
        public final boolean qualified;
        private final int[] analog;
        Result(int direction,int hits,int cases,int baselineHits,int eligible,int model){
            this(direction,hits,cases,baselineHits,eligible,model,new int[3]);
        }
        Result(int direction,int hits,int cases,int baselineHits,int eligible,int model,int[] analog){
            this.analog=analog.clone();this.direction=direction;this.hits=hits;this.cases=cases;this.baselineHits=baselineHits;this.eligible=eligible;this.model=model;
            qualified=direction!=0&&passes(hits,cases,baselineHits);
        }
        public boolean matches(String directionName){
            return qualified&&(direction>0?"bullish".equalsIgnoreCase(directionName):"bearish".equalsIgnoreCase(directionName));
        }
        /** Conditional empirical analog frequency; not a calibrated trade probability. */
        public String probability(String name){
            int direction="bullish".equalsIgnoreCase(name)?1:"bearish".equalsIgnoreCase(name)?-1:
                    ("doji".equalsIgnoreCase(name)||"sideways".equalsIgnoreCase(name)?0:2);
            int n=analog[0]+analog[1]+analog[2];
            if(direction==2||n<5)return "Prob. —";
            return String.format(Locale.US,"Prob. %.0f%% (analog n=%d)",100d*analog[direction+1]/n,n);
        }
        public String label(){
            if(cases==0)return eligible>=MIN_CASES?"UJI 60%: BELUM ADA MODEL LOLOS":"UJI 60%: DATA BELUM CUKUP";
            return String.format(Locale.US,"UJI ARAH %.1f%% (%d/%d) • %s",100d*hits/cases,hits,cases,
                    qualified?"LULUS":"BELUM LULUS 60%");
        }
    }
    private static final Result EMPTY=new Result(0,0,0,0,0,-1);
    public static Result insufficient(){return EMPTY;}
    public static boolean passes(int hits,int cases,int baselineHits){
        return cases>=MIN_CASES&&hits>=0&&hits<=cases&&baselineHits>=0&&baselineHits<=cases&&
                5L*hits>=3L*cases&&hits>baselineHits&&wilson(hits,cases)>.5;
    }
    private static double wilson(int hits,int n){
        if(n<=0)return 0d;double p=(double)hits/n,z=1.96,z2=z*z;
        return (p+z2/(2*n)-z*Math.sqrt(p*(1-p)/n+z2/(4d*n*n)))/(1+z2/n);
    }
    private static final class Cache {
        final long fingerprint; final Result result;
        Cache(long fingerprint,Result result){this.fingerprint=fingerprint;this.result=result;}
    }
    private static long fingerprint(List<Candle> bars){
        long h=0xcbf29ce484222325L;
        for(Candle c:bars){
            h=(h^c.openTimeMs)*0x100000001b3L;
            for(double v:new double[]{c.open,c.high,c.low,c.close})h=(h^Double.doubleToLongBits(v))*0x100000001b3L;
        }
        return h;
    }
    public static Result evaluate(CandleEngine.Snapshot snapshot,long now){
        if(snapshot==null||snapshot.sourceStatus!=CandleEngine.SourceStatus.LIVE||snapshot.closed.size()<FEATURES+MIN_CASES||
                snapshot.lastResponseAtMs<=0||snapshot.lastResponseAtMs>now)return EMPTY;
        List<Candle> bars=snapshot.closed.subList(Math.max(0,snapshot.closed.size()-MAX_HISTORY),snapshot.closed.size());
        Candle prev=null;
        for(Candle c:bars){
            if(c==null||c.timeframe!=snapshot.timeframe||c.isOpen||!CandleEngine.isValid(c,now)||
                    c.receivedAtMs<c.closeTimeMs()||c.receivedAtMs>now||(prev!=null&&prev.openTimeMs>=c.openTimeMs))return EMPTY;
            prev=c;
        }
        if(prev==null||now-prev.closeTimeMs()>4L*snapshot.timeframe.durationMs)return EMPTY;
        long fp=fingerprint(bars);
        synchronized(CACHE){
            Cache old=CACHE.get(snapshot.timeframe);
            if(old!=null&&old.fingerprint==fp)return old.result;
        }
        Result result=walkForward(bars,snapshot.timeframe);
        synchronized(CACHE){CACHE.put(snapshot.timeframe,new Cache(fp,result));}
        return result;
    }
    static boolean adjacent(Candle a,Candle b,CandleTimeframe tf){
        long gap=b.openTimeMs-a.openTimeMs;
        return tf==CandleTimeframe.D1?gap>=tf.durationMs&&gap<=4*tf.durationMs:gap==tf.durationMs;
    }
    private static int sign(double x,double threshold){return x>threshold?1:x<-threshold?-1:0;}
    private static int actual(Candle c){
        double r=c.high-c.low,body=c.close-c.open;
        return r<=0||Math.abs(body)<=r*.1?0:body>0?1:-1;
    }
    private static int[] features(List<Candle> b,int i,CandleTimeframe tf){
        int[] p=new int[MODELS];
        if(i<FEATURES)return p;
        double[] ranges=new double[FEATURES];double mean=0;
        for(int k=i-FEATURES;k<i;k++){
            if(!adjacent(b.get(k),b.get(k+1),tf))return p;
            Candle x=b.get(k);ranges[k-(i-FEATURES)]=x.high-x.low;mean+=x.close;
        }
        Arrays.sort(ranges);double scale=(ranges[5]+ranges[6])*.5;
        Candle c=b.get(i);
        if(!Double.isFinite(scale)||scale<=.02||c.high<=c.low)return p;
        int body=sign((c.close-c.open)/scale,.15);
        int mom=sign((c.close-b.get(i-2).close)/scale,.4);
        int slow=sign((c.close-b.get(i-FEATURES).close)/scale,.7);
        int wick=sign(((Math.min(c.open,c.close)-c.low)-(c.high-Math.max(c.open,c.close)))/scale,.25);
        int deviation=sign((c.close-mean/FEATURES)/scale,.5);
        int[] primary={body,mom,slow,wick,deviation};
        for(int k=0;k<primary.length;k++){p[2*k]=primary[k];p[2*k+1]=-primary[k];}
        return p;
    }
    // Pick from a fixed pool using only outcomes already closed at this origin.
    private static int choose(int[][] pred,int[] outcome,int i){
        int chosen=-1,bestN=0,bestHit=0;
        for(int m=0;m<MODELS;m++){
            int d=pred[i][m];if(d==0)continue;
            int n=0,h=0;
            for(int j=Math.max(0,i-TRAIN_WINDOW);j<i;j++){
                if(outcome[j]==2||pred[j][m]!=d)continue;
                n++;if(outcome[j]==d)h++;
            }
            if(n<MIN_CASES||5L*h<3L*n)continue;
            if(chosen<0||(long)h*bestN>(long)bestHit*n||
                    ((long)h*bestN==(long)bestHit*n&&n>bestN)){chosen=m;bestN=n;bestHit=h;}
        }
        return chosen;
    }
    static Result walkForward(List<Candle> bars,CandleTimeframe tf){
        int n=bars.size();if(n<=FEATURES+MIN_CASES)return EMPTY;
        int[][] pred=new int[n][];int[] outcome=new int[n];Arrays.fill(outcome,2);
        for(int i=0;i<n;i++){
            pred[i]=features(bars,i,tf);
            if(i+1<n&&adjacent(bars.get(i),bars.get(i+1),tf))outcome[i]=actual(bars.get(i+1));
        }
        int[] analog=new int[3];
        boolean currentFeature=false;for(int k=0;k<MODELS;k++)currentFeature|=pred[n-1][k]!=0;
        if(currentFeature){
            int selected=0;
            // Fixed nearest regime buckets, prefer recent when equally similar.
            // The next closed label for each analog must already be known.
            for(int distance=0;distance<=2&&selected<50;distance++){
                for(int j=n-2;j>=FEATURES&&selected<50;j--){
                    if(outcome[j]==2)continue;
                    int d=0;boolean feature=false;
                    for(int k=0;k<MODELS;k+=2){feature|=pred[j][k]!=0;if(pred[j][k]!=pred[n-1][k])d++;}
                    if(!feature||d!=distance)continue;
                    analog[outcome[j]+1]++;selected++;
                }
            }
        }
        int current=choose(pred,outcome,n-1);
        if(current<0){int eligible=0;for(int i=FEATURES;i<n-1;i++)if(outcome[i]!=2)eligible++;return new Result(0,0,0,0,eligible,-1,analog);}
        int direction=pred[n-1][current],hits=0,cases=0,baseline=0,eligible=0;
        // Evaluate the selection procedure itself on held-out origins (never
        // the in-sample rate used to pick an individual candidate).
        for(int i=Math.max(FEATURES,n-1-TRAIN_WINDOW);i<n-1;i++){
            if(outcome[i]==2)continue;eligible++;
            int m=choose(pred,outcome,i);
            if(m<0||pred[i][m]!=direction)continue;
            cases++;if(outcome[i]==direction)hits++;
            if(outcome[i]==actual(bars.get(i)))baseline++;
        }
        return new Result(direction,hits,cases,baseline,eligible,current,analog);
    }
}
