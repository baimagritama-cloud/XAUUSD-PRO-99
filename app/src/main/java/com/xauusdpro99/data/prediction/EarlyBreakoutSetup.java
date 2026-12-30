package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.*;

/** Informational M5 pre-breakout scenario; never emits BUY/SELL or replaces a locked forecast.
 * All levels exist at the setup close. Retrospective outcomes use only subsequent closed bars. */
public final class EarlyBreakoutSetup {
    private EarlyBreakoutSetup(){}
    static final int WINDOW=6, LOOKBACK=100, HORIZON=6, MIN_AUDIT=20, MIN_HITS=5;
    private static final long STEP=CandleTimeframe.M5.durationMs;
    private static final java.time.format.DateTimeFormatter WIB=java.time.format.DateTimeFormatter
        .ofPattern("dd MMM HH:mm 'WIB'",new java.util.Locale("id","ID")).withZone(java.time.ZoneId.of("Asia/Jakarta"));
    private static String clock(long ms){return WIB.format(java.time.Instant.ofEpochMilli(ms));}
    public static final class Setup {
        public final boolean bullish;
        public final long cutoff;
        public final double close,compression,position,trigger,invalidation,rangeHigh,rangeLow;
        public final List<Double> targets;
        Setup(boolean bullish,long cutoff,double close,double compression,double position,double trigger,double invalidation,double rangeHigh,double rangeLow,List<Double> targets){
            this.bullish=bullish;this.cutoff=cutoff;this.close=close;this.compression=compression;this.position=position;
            this.trigger=trigger;this.invalidation=invalidation;this.rangeHigh=rangeHigh;this.rangeLow=rangeLow;
            this.targets=Collections.unmodifiableList(new ArrayList<>(targets));
        }
        public String direction(){return bullish?"BULLISH":"BEARISH";}
        public String summary(double mid){
            StringBuilder out=new StringBuilder("Potensi dini M5 ").append(direction()).append(" • jika CLOSE ")
                .append(bullish?"> ":"< ").append(price(trigger)).append(" → ");
            if(targets.isEmpty())out.append("target belum valid");
            else for(int i=0;i<targets.size();i++){if(i>0)out.append(" → ");out.append(price(targets.get(i)));}
            out.append(" • invalidasi CLOSE ").append(bullish?"< ":"> ").append(price(invalidation)).append(" • acuan ").append(clock(cutoff));
            if(bullish?mid>trigger:mid<trigger)out.append(" • LIVE melewati batas, tunggu close");
            return out.toString();
        }
        public String evidence(){
            return String.format(Locale.US,"Bukti dini M5: range menyempit %.0f%% • posisi close %.0f%% dari batas bawah • belum terkonfirmasi.",
                100*(1-compression),100*position);
        }
    }
    public static final class Audit {
        public int n,confirmed,opposite,noClose,wickOnly,holdEvaluable,falseClose,t1Eligible,t1Reached;
        long reference;
        final List<Integer> confirmSteps=new ArrayList<>(),targetSteps=new ArrayList<>();
        public String summary(){
            String prob=n<MIN_AUDIT?"—":String.format(Locale.US,"%.0f%%",100d*confirmed/n);
            return "Audit dini M5: Prob. "+prob+" (n="+n+", konfirmasi "+confirmed+", lawan "+opposite+", belum "+noClose+
                " dalam 6 candle) • wick sebelum close "+wickOnly+" • close kembali "+falseClose+"/"+holdEvaluable+
                " • target pertama "+t1Reached+"/"+t1Eligible+". Retrospektif; bukan jaminan arah.";
        }
        public String timing(){
            String a=window(confirmSteps,n,reference),b=window(targetSteps,t1Eligible,reference);
            return "Waktu dini M5: konfirmasi "+a+"; target pertama "+b+". Referensi historis dari close acuan jika sesi kontinu, bukan jadwal.";
        }
        private static String window(List<Integer> steps,int n,long reference){
            if(n<MIN_AUDIT||steps.size()<MIN_HITS)return "belum cukup sampel ("+steps.size()+"/"+n+")";
            List<Integer> sorted=new ArrayList<>(steps);Collections.sort(sorted);
            int lo=sorted.get((sorted.size()-1)/4),hi=sorted.get(((sorted.size()-1)*3+3)/4);
            return lo+"–"+hi+" candle ("+(lo*5)+"–"+(hi*5)+" menit; "+steps.size()+"/"+n+")"+(reference>0?" sekitar "+clock(reference+lo*STEP)+" – "+clock(reference+hi*STEP):"");
        }
    }
    private static String price(double v){return String.format(Locale.US,"%.3f",v);}
    private static boolean positive(double p){return Double.isFinite(p)&&p>0;}
    public static Setup live(CandleEngine.Snapshot s,long now,double mid){
        if(s==null||s.timeframe!=CandleTimeframe.M5||s.kind!=CandleEngine.DataKind.NATIVE||
            s.sourceStatus!=CandleEngine.SourceStatus.LIVE||s.lastResponseAtMs<=0||s.lastResponseAtMs>now||!positive(mid)||s.closed.size()<12)return null;
        Candle last=s.closed.get(s.closed.size()-1);
        if(!valid(last,now)||now-last.closeTimeMs()>=STEP||s.lastResponseAtMs<last.closeTimeMs())return null;
        Setup setup=detect(s.closed,s.closed.size()-1,now);
        // A live price already beyond the opposite boundary is not an active potential setup.
        if(setup!=null&&(setup.bullish?mid<setup.invalidation:mid>setup.invalidation))return null;
        return setup;
    }
    private static boolean valid(Candle c,long observedAt){
        return c!=null&&c.timeframe==CandleTimeframe.M5&&!c.isOpen&&CandleEngine.isValid(c,observedAt)
            &&c.receivedAtMs>=c.closeTimeMs()&&c.receivedAtMs<=observedAt
            &&("BiQuote OHLC REST".equals(c.source)||"BiQuote OHLC SQLite".equals(c.source));
    }
    private static boolean contiguous(List<Candle> bars,int start,int end,long observedAt){
        if(start<0||end>=bars.size()||start>end)return false;
        for(int j=start;j<=end;j++){
            Candle b=bars.get(j);
            if(!valid(b,observedAt)||(j>start&&b.openTimeMs-bars.get(j-1).openTimeMs!=STEP))return false;
        }
        return true;
    }
    /** prefix only, even when called retrospectively on a longer array. */
    static Setup detect(List<Candle> bars,int end,long observedAt){
        if(bars==null||!contiguous(bars,end-11,end,observedAt))return null;
        int start=end-5;
        double high=0,low=Double.POSITIVE_INFINITY,priorHigh=0,priorLow=Double.POSITIVE_INFINITY;
        for(int j=end-11;j<=end;j++){
            Candle c=bars.get(j);
            if(j<start){priorHigh=Math.max(priorHigh,c.high);priorLow=Math.min(priorLow,c.low);}
            else{high=Math.max(high,c.high);low=Math.min(low,c.low);}
        }
        double width=high-low,priorWidth=priorHigh-priorLow;
        if(!positive(width)||!positive(priorWidth)||width/priorWidth>.8)return null;
        double close=bars.get(end).close,position=(close-low)/width,delta=close-bars.get(start).close;
        boolean bullish=position>=.75&&delta>0,bearish=position<=.25&&delta<0;
        if(!bullish&&!bearish)return null;
        ArrayList<Double> levels=new ArrayList<>();
        for(int j=Math.max(2,end-LOOKBACK+1);j<=end-2;j++){
            if(!contiguous(bars,j-2,j+2,observedAt))continue;
            Candle b=bars.get(j);
            double p=bullish?b.high:b.low;
            boolean swing=true,strict=false;
            for(int k=j-2;k<=j+2;k++)if(k!=j){
                double q=bullish?bars.get(k).high:bars.get(k).low;
                if(bullish?p<q:p>q){swing=false;break;}
                if(bullish?p>q:p<q)strict=true;
            }
            if(swing&&strict&&(bullish?p>=high:p<=low))levels.add(p);
        }
        levels.sort(bullish?Comparator.naturalOrder():Comparator.reverseOrder());
        double trigger=levels.isEmpty()?(bullish?high:low):levels.get(0);
        List<Double> targets=new ArrayList<>(3);double prev=trigger;
        for(double p:levels){
            if((bullish?p-prev:prev-p)<.01)continue;
            targets.add(p);prev=p;if(targets.size()==3)break;
        }
        return new Setup(bullish,bars.get(end).closeTimeMs(),close,width/priorWidth,position,trigger,bullish?low:high,high,low,targets);
    }
    /** Same direction and rule, disjoint outcome windows. Not receipt-locked/live prospective validation. */
    public static Audit audit(CandleEngine.Snapshot s,Setup current,long observedAt){
        Audit a=new Audit();
        if(s==null||current==null)return a;
        a.reference=current.cutoff;
        List<Candle> bars=s.closed;
        for(int i=11;i+HORIZON<bars.size()-1;i++){
            Setup p=detect(bars,i,observedAt);
            if(p==null||p.bullish!=current.bullish||!contiguous(bars,i,i+HORIZON,observedAt))continue;
            assess(a,p,bars,i);
            i+=HORIZON; // no reused future outcome window
        }
        return a;
    }
    static void assess(Audit a,Setup p,List<Candle> bars,int end){
        a.n++;boolean wick=false;int confirmedAt=0;
        for(int k=1;k<=HORIZON;k++){
            Candle b=bars.get(end+k);
            if(p.bullish?b.close>p.trigger:b.close<p.trigger){confirmedAt=k;break;}
            if(p.bullish?b.high>p.trigger:b.low<p.trigger)wick=true;
            if(p.bullish?b.close<p.invalidation:b.close>p.invalidation){
                a.opposite++;if(wick)a.wickOnly++;return;
            }
        }
        if(wick)a.wickOnly++;
        if(confirmedAt==0){a.noClose++;return;}
        a.confirmed++;a.confirmSteps.add(confirmedAt);
        if(confirmedAt<HORIZON)a.holdEvaluable++;
        boolean eligible=!p.targets.isEmpty();
        if(eligible)a.t1Eligible++;
        double target=eligible?p.targets.get(0):Double.NaN;
        boolean reached=eligible&&(p.bullish?bars.get(end+confirmedAt).close>=target:bars.get(end+confirmedAt).close<=target);
        if(reached){a.t1Reached++;a.targetSteps.add(confirmedAt);}
        for(int k=confirmedAt+1;k<=HORIZON;k++){
            Candle b=bars.get(end+k);
            if(!reached&&eligible&&(p.bullish?b.high>=target:b.low<=target)){reached=true;a.t1Reached++;a.targetSteps.add(k);}
            if(p.bullish?b.close<=p.trigger:b.close>=p.trigger){a.falseClose++;break;}
        }
    }
}
