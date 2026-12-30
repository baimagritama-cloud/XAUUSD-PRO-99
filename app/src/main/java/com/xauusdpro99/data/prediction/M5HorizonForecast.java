package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.structure.SupplyDemandEngine;
import java.util.*;

/** Descriptive M5 multi-close scenario; distinct from next-candle direction, trade signals and tick order. */
public final class M5HorizonForecast {
    public static final String VERSION="M5_HORIZON_ANALOG_V1";
    private static final int[] HORIZONS={2,3,6};
    static final int MIN_CASES=5,SMALL_SAMPLE=20,MAX_CASES=50,FEATURES=12;
    private static final long STEP=CandleTimeframe.M5.durationMs;
    private M5HorizonForecast(){}
    public static final class Tracker {
        private long origin,issued;
        private List<Reading> rows=Collections.emptyList();
        private MarketAlertEngine.Input cachedInput;
        private boolean visible;
        public List<Reading> update(MarketAlertEngine.Input input,long now,double mid,long quoteAt){
            visible=false;
            if(!CandleForecastEngine.positive(mid)||quoteAt<=0||quoteAt>now||now-quoteAt>15_000L)return Collections.emptyList();
            if(input==null||input.candles==null||input.indicators==null||input.nowMs<=0||input.nowMs>now||now-input.nowMs>120_000L)return Collections.emptyList();
            CandleEngine.Snapshot snap=input.candles.get(CandleTimeframe.M5);
            if(snap==null||snap.closed.isEmpty()||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||
                    snap.lastResponseAtMs<=0||snap.lastResponseAtMs>now||now-snap.lastResponseAtMs>120_000L)return Collections.emptyList();
            long cutoff=snap.closed.get(snap.closed.size()-1).closeTimeMs();
            if(cutoff>now||now-cutoff>=STEP)return Collections.emptyList();
            if(origin==cutoff&&issued<=now&&!rows.isEmpty()){visible=true;return rows;}
            if(cachedInput==input&&origin==cutoff){visible=true;return rows;}
            CandleForecastEngine.Forecast f=CandleForecastEngine.m5HorizonDirection(input,now);
            int direction=f==null?0:AdaptiveDirectionPair.dir(f.direction.name());
            List<Reading> proposed=evaluate(snap,input.indicators.get(CandleTimeframe.M5),input.zones==null?null:input.zones.get(CandleTimeframe.M5),now,direction);
            List<Reading> locked=new ArrayList<>();for(Reading r:proposed){double t=r.target;
                if(ForecastTargetTouch.reached(r.direction>0?"BULLISH":"BEARISH",t,mid))t=Double.NaN;
                locked.add(new Reading(r.bars,r.direction,r.cases,r.hits,r.pullbacks,r.cutoff,r.anchor,t));}
            rows=Collections.unmodifiableList(locked);
            origin=cutoff;issued=now;cachedInput=input;visible=true;
            return rows;
        }
        public List<Reading> current(long now){return visible&&origin>0&&issued<=now&&now>=origin&&now-origin<STEP?rows:Collections.emptyList();}
        public long issued(){return issued;}
        public boolean observeQuote(Long source,long now,double mid){
            boolean changed=false;for(Reading r:rows){
                if(!r.touched&&ForecastTargetTouch.eligible(issued,r.end,source,now)&&
                    ForecastTargetTouch.reached(r.direction>0?"BULLISH":r.direction<0?"BEARISH":"MIXED",r.target,mid)){r.touched=true;changed=true;}
            }return changed;
        }
    }
    public static final class Reading {
        public final int bars,direction,cases,hits,pullbacks;
        public final long cutoff,end;
        public final double anchor,target;
        private boolean touched;
        public boolean touched(){return touched;}
        Reading(int bars,int direction,int cases,int hits,int pullbacks,long cutoff,double anchor,double target){
            this.bars=bars;this.direction=direction;this.cases=cases;this.hits=hits;this.pullbacks=pullbacks;
            this.cutoff=cutoff;this.end=cutoff+bars*STEP;this.anchor=anchor;this.target=target;
        }
        public String direction(){return direction>0?"POTENSI BULLISH":direction<0?"POTENSI BEARISH":"BUKTI ARAH BELUM CUKUP";}
        public String probability(){return direction==0||cases<MIN_CASES?"Prob. — (n="+cases+")":String.format(Locale.US,"Prob. %.0f%% (analog n=%d)",100d*hits/cases,cases)+(cases<SMALL_SAMPLE?" • sampel kecil":"");}
        public String pullback(){return hits==0||cases<MIN_CASES?"pullback —":String.format(Locale.US,"pullback close awal %d/%d kasus searah",pullbacks,hits);}
        public String summary(){
            return (bars*5)+" menit: "+direction()+(Double.isFinite(target)?String.format(Locale.US," ke %.2f bersyarat",target):" • target belum valid")+" • "+probability()+(Double.isFinite(target)?" • "+ForecastTargetTouch.status(touched):"");
        }
    }
    static int outcome(double anchor,double end){return end-anchor>=.02?1:anchor-end>=.02?-1:0;}
    static boolean contiguous(List<Candle> b,int from,int to){
        for(int j=from+1;j<=to;j++)if(b.get(j).openTimeMs-b.get(j-1).openTimeMs!=STEP)return false;
        return true;
    }
    static int distance(int[] a,int[] b){int d=0;for(int k=0;k<a.length;k+=2)if(a[k]!=b[k])d++;return d;}
    static boolean any(int[] a){for(int k:a)if(k!=0)return true;return false;}
    // Rank only completed non-overlapping outcomes. For same rank, use newest evidence first.
    // Direction comes from fixed closed-candle evidence, not a model fitted to next-close outcomes.
    // Do not count overlapping forecast paths as separate independent samples.
    static Reading estimate(List<Candle> b,int horizon,int priorDirection){
        int n=b.size(),last=n-1;
        if(n<FEATURES+MIN_CASES)return null;
        Candle origin=b.get(last);long cutoff=origin.closeTimeMs();
        int[] cur=CausalForecastCalibration.features(b,last,CandleTimeframe.M5);
        if(!any(cur))return new Reading(horizon,priorDirection,0,0,0,cutoff,origin.close,Double.NaN);
        int[] counts=new int[3],pull=new int[3];
        List<Integer> selected=new ArrayList<>();
        int[] distances=new int[n];Arrays.fill(distances,99);
        for(int j=last-horizon;j>=FEATURES;j--){
            if(!contiguous(b,j-FEATURES,j+horizon))continue;
            int[] prior=CausalForecastCalibration.features(b,j,CandleTimeframe.M5);
            if(any(prior))distances[j]=distance(cur,prior);
        }
        for(int d=0;d<=2&&selected.size()<MAX_CASES;d++){
            for(int j=last-horizon;j>=FEATURES&&selected.size()<MAX_CASES;j--){
                if(distances[j]!=d)continue;
                boolean overlap=false;for(int used:selected)if(Math.abs(used-j)<horizon){overlap=true;break;}
                if(overlap)continue;
                selected.add(j);
                int dir=outcome(b.get(j).close,b.get(j+horizon).close);
                counts[dir+1]++;
                if(dir!=0&&outcome(b.get(j).close,b.get(j+1).close)==-dir)pull[dir+1]++;
            }
        }
        int cases=selected.size(),dir=0;
        if(priorDirection==1||priorDirection==-1)dir=priorDirection;
        return new Reading(horizon,dir,cases,dir==0?0:counts[dir+1],dir==0?0:pull[dir+1],cutoff,origin.close,Double.NaN);
    }
    static List<Reading> evaluate(CandleEngine.Snapshot snap,IndicatorEngine.Result ind,SupplyDemandEngine.Result zones,long now,int direction){
        if(snap==null||snap.timeframe!=CandleTimeframe.M5||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||
                snap.lastResponseAtMs<=0||snap.lastResponseAtMs>now||snap.closed.size()<FEATURES+MIN_CASES)return Collections.emptyList();
        List<Candle> b=snap.closed;Candle prev=null;
        for(Candle c:b){
            if(!AdaptiveDirectionPair.nativeBar(c,CandleTimeframe.M5,now)||(prev!=null&&c.openTimeMs<=prev.openTimeMs))return Collections.emptyList();
            prev=c;
        }
        long cutoff=prev.closeTimeMs();
        if(cutoff>now||now-cutoff>=STEP||snap.lastResponseAtMs<cutoff)return Collections.emptyList();
        boolean targetValid=ind!=null&&"M5".equals(ind.timeframe)&&ind.closedBars==b.size()&&ind.updatedAtMs>=cutoff&&ind.updatedAtMs<=now&&
            (ind.validity==IndicatorEngine.Validity.LIVE||ind.validity==IndicatorEngine.Validity.NOT_ENOUGH_DATA)&&CandleForecastEngine.positive(ind.atr14);
        List<Reading> result=new ArrayList<>(3);
        for(int h:HORIZONS){
            Reading r=estimate(b,h,direction);
            if(r==null)continue;
            double target=Double.NaN;
            if(r.direction!=0&&targetValid){
                CandleForecastEngine.Direction dir=r.direction>0?CandleForecastEngine.Direction.BULLISH:CandleForecastEngine.Direction.BEARISH;
                target=CandleForecastEngine.horizonTechnicalTarget(dir,r.anchor,ind.atr14*Math.sqrt(h),ind,zones,cutoff,now,1d);
            }
            result.add(new Reading(h,r.direction,r.cases,r.hits,r.pullbacks,r.cutoff,r.anchor,target));
        }
        return Collections.unmodifiableList(result);
    }
}
