package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import java.util.*;

/**
 * Offline next-candle calibration-component audit, not a simulation of live notifications.
 * Every decision receives only an immutable market-time closed prefix; settlement takes
 * place afterwards on the next adjacent closed candle. No ticks, fills, trade or live gates.
 */
public final class CausalMarketReplay {
    public enum Source {
        NATIVE("BiQuote OHLC SQLite"), CANDIDATE_BID("EVTradeLabs candidate BID");
        final String candleSource;
        Source(String candleSource){this.candleSource=candleSource;}
    }
    public static final int WINDOW=300, MAX_ORIGINS=180, MIN_PREFIX=50;
    public static final int MAX_ROWS=WINDOW+MAX_ORIGINS;
    public static final String SCOPE="CAL_V1_WALK_FORWARD + SWING-ONLY HORIZON TARGET (OFFLINE)";
    private CausalMarketReplay(){}
    public static final class Decision {
        public final long issuedAt;public final int direction,candidateDirection;public final boolean qualified;
        public final double target,candidateTarget;public final IndicatorEngine.Volatility volatility;
        public final boolean sideways;
        Decision(long issuedAt,int direction,int candidateDirection,boolean qualified,double target,double candidateTarget,
                 IndicatorEngine.Volatility volatility,boolean sideways){
            this.issuedAt=issuedAt;this.direction=direction;this.candidateDirection=candidateDirection;
            this.qualified=qualified;this.target=target;this.candidateTarget=candidateTarget;
            this.volatility=volatility;this.sideways=sideways;
        }
    }
    /** Immutable closed prefix, no next or later candles passed to forecasting. */
    public static Decision predict(Source source,CandleTimeframe tf,List<Candle> prefix,long archiveCutoff){
        validate(source,tf,prefix,archiveCutoff);
        if(prefix.size()<MIN_PREFIX||prefix.size()>WINDOW)throw new IllegalArgumentException("Replay prefix size");
        final List<Candle> frozen=Collections.unmodifiableList(new ArrayList<>(prefix));
        final Candle last=frozen.get(frozen.size()-1);final long issue=last.closeTimeMs();
        CandleEngine.Snapshot snap=source==Source.NATIVE?
            OfflineReplaySnapshot.nativePrefix(tf,frozen,issue):CandidateResearchSnapshot.create(tf,frozen,issue);
        if(snap.sourceStatus!=CandleEngine.SourceStatus.STALE||snap.lastResponseAtMs!=0||snap.running!=null)
            throw new IllegalStateException("Replay freshness leakage");
        IndicatorEngine.Result ind=new IndicatorEngine().calculateForChart(snap,null,issue);
        CausalForecastCalibration.Result cal=CausalForecastCalibration.walkForward(frozen,tf);
        int candidate=cal.direction,d=cal.qualified?candidate:0;
        double target=candidate==0||ind.atr14==null?Double.NaN:
            ForecastHorizonLevel.select(candidate,last.close,ind.atr14,1d,candidate>0?ind.swingResistances:ind.swingSupports);
        return new Decision(issue,d,candidate,cal.qualified,d==0?Double.NaN:target,target,ind.volatility,
            ind.adx14!=null&&ind.adx14<20);
    }
    private static void validate(Source source,CandleTimeframe tf,List<Candle> rows,long now){
        if(source==null||tf==null||rows==null||now<=0||
            (source==Source.NATIVE&&!tf.nativeSupported)||tf==CandleTimeframe.W1)
            throw new IllegalArgumentException("Replay source/timeframe (W1 calendar unverified)");
        long previous=0;
        for(Candle c:rows){
            if(c==null||c.timeframe!=tf||!source.candleSource.equals(c.source)||c.isOpen||
                !CandleEngine.isValid(c,now)||c.openTimeMs<=previous||
                (source==Source.NATIVE&&(c.receivedAtMs<c.closeTimeMs()||c.receivedAtMs>now))||
                (source==Source.CANDIDATE_BID&&c.receivedAtMs!=0))
                throw new IllegalArgumentException("Invalid, future or mixed-source archive");
            previous=c.openTimeMs;
        }
    }
    private static int actual(Candle c){
        double range=c.high-c.low,body=c.close-c.open;
        return range==0||Math.abs(body)<=range*.1?0:body>0?1:-1;
    }
    public static final class Counts {
        public final int eligible,directional,hits,baselineHits,dojiActual,targets,touched;
        Counts(int[] m){eligible=m[0];directional=m[1];hits=m[2];baselineHits=m[3];
            dojiActual=m[4];targets=m[5];touched=m[6];}
        public String summary(){
            return "n="+eligible+" | cakupan="+ratio(directional,eligible)+" | arah="+ratio(hits,directional)+
                " | baseline arah candle lalu="+ratio(baselineHits,directional)+" | doji aktual="+dojiActual+
                " | target swing tersentuh (OHLC)="+ratio(touched,targets);
        }
    }
    private static String ratio(int numerator,int denominator){
        return denominator==0?"— (0/0)":String.format(Locale.US,"%.1f%% (%d/%d)",100d*numerator/denominator,numerator,denominator);
    }
    public static final class Report{
        public final Source source;public final CandleTimeframe timeframe;
        public final int archiveRows,gapSkipped,warmupSkipped,lateReceiptOrigins;
        public final long firstIssue,lastIssue,p95Nanos,maxNanos;public final Counts overall,shadow;
        public final int priorDirectional,priorHits;
        public final Map<IndicatorEngine.Volatility,Counts> volatility;
        public final Counts sideways;
        Report(Source source,CandleTimeframe tf,int rows,int gaps,int warmup,int late,long first,long last,
               long p95,long max,int[] total,int[] shadowCounts,int priorDirectional,int priorHits,
               Map<IndicatorEngine.Volatility,int[]> regimes,int[] side){
            this.source=source;this.timeframe=tf;archiveRows=rows;gapSkipped=gaps;warmupSkipped=warmup;
            lateReceiptOrigins=late;firstIssue=first;lastIssue=last;p95Nanos=p95;maxNanos=max;
            overall=new Counts(total);shadow=new Counts(shadowCounts);sideways=new Counts(side);
            this.priorDirectional=priorDirectional;this.priorHits=priorHits;
            EnumMap<IndicatorEngine.Volatility,Counts> v=new EnumMap<>(IndicatorEngine.Volatility.class);
            for(Map.Entry<IndicatorEngine.Volatility,int[]> e:regimes.entrySet())v.put(e.getKey(),new Counts(e.getValue()));
            volatility=Collections.unmodifiableMap(v);
        }
        public String render(){
            StringBuilder s=new StringBuilder(timeframe.name()).append(" | ").append(source.name())
                .append(" | arsip=").append(archiveRows).append(" | gap dilewati=").append(gapSkipped)
                .append(" | warmup dilewati=").append(warmupSkipped).append('\n')
                .append("LOLOS KALIBRASI: ").append(overall.summary()).append('\n')
                .append("SHADOW KANDIDAT (termasuk belum lolos; tidak diterbitkan): ").append(shadow.summary()).append('\n')
                .append("Baseline candle lalu semua origin — cakupan ").append(ratio(priorDirectional,overall.eligible))
                .append("; akurasi ").append(ratio(priorHits,priorDirectional)).append('\n');
            if(overall.eligible==0)s.append("Tidak ada sampel berpasangan; perlu histori candle tertutup lebih banyak.\n");
            if(overall.eligible>0&&overall.directional==0)s.append("Tidak ada override arah yang lolos kalibrasi; akurasi tidak dapat dihitung, bukan 0%.\n");
            if(overall.eligible>0)s.append("Rentang origin UTC epoch ms: ").append(firstIssue).append(" — ").append(lastIssue).append('\n');
            if(overall.eligible>0)s.append(String.format(Locale.US,"waktu analisis (wall-clock) p95 %.3f ms / max %.3f ms; n=%d\n",
                p95Nanos/1e6,maxNanos/1e6,overall.eligible));
            if(source==Source.NATIVE)s.append("Origin dengan receipt arsip > waktu replay: ").append(lateReceiptOrigins).append('\n');
            for(Map.Entry<IndicatorEngine.Volatility,Counts> e:volatility.entrySet())
                if(e.getValue().eligible>0)s.append(e.getKey()).append(": ").append(e.getValue().summary()).append('\n');
            if(sideways.eligible>0)s.append("Sideways (ADX<20): ").append(sideways.summary()).append('\n');
            return s.toString();
        }
    }
    private static void settle(int[] m,int direction,double target,Candle prior,Candle next){
        m[0]++;int a=actual(next);if(a==0)m[4]++;
        if(direction==0)return;
        m[1]++;if(a==direction)m[2]++;if(a==actual(prior))m[3]++;
        if(Double.isFinite(target)){
            m[5]++;if(touched(direction,target,next))m[6]++;
        }
    }
    static boolean touched(int direction,double target,Candle next){
        return Double.isFinite(target)&&next!=null&&
            (direction==1?next.high>=target:direction==-1&&next.low<=target);
    }
    public static Report evaluate(Source source,CandleTimeframe tf,List<Candle> archived,long now){
        if(archived==null||archived.size()>MAX_ROWS)throw new IllegalArgumentException("Replay work bound");
        validate(source,tf,archived,now);
        List<Candle> rows=Collections.unmodifiableList(new ArrayList<>(archived));
        final int[] total=new int[7],shadow=new int[7],sideways=new int[7];int priorDirectional=0,priorHits=0;
        EnumMap<IndicatorEngine.Volatility,int[]> regimes=new EnumMap<>(IndicatorEngine.Volatility.class);
        for(IndicatorEngine.Volatility v:IndicatorEngine.Volatility.values())regimes.put(v,new int[7]);
        List<Long> elapsed=new ArrayList<>();int gaps=0,warmup=0,late=0;long first=0,last=0;
        for(int i=Math.max(0,rows.size()-1-MAX_ORIGINS);i+1<rows.size();i++){
            if(Thread.currentThread().isInterrupted())throw new IllegalStateException("Replay interrupted");
            if(i+1<MIN_PREFIX){warmup++;continue;}
            Candle prior=rows.get(i),next=rows.get(i+1);
            // No claim that first candle after a missing interval was the target; no fill.
            if(next.openTimeMs!=prior.closeTimeMs()){gaps++;continue;}
            final List<Candle> prefix=rows.subList(Math.max(0,i+1-WINDOW),i+1);
            long tick=System.nanoTime();Decision p=predict(source,tf,prefix,now);
            elapsed.add(Math.max(0,System.nanoTime()-tick));
            if(first==0)first=p.issuedAt;last=p.issuedAt;
            if(source==Source.NATIVE)for(Candle c:prefix)if(c.receivedAtMs>p.issuedAt){late++;break;}
            settle(total,p.direction,p.target,prior,next);
            settle(shadow,p.candidateDirection,p.candidateTarget,prior,next);
            settle(regimes.get(p.volatility),p.direction,p.target,prior,next);
            if(p.sideways)settle(sideways,p.direction,p.target,prior,next);
            int priorDirection=actual(prior);if(priorDirection!=0){priorDirectional++;if(priorDirection==actual(next))priorHits++;}
        }
        Collections.sort(elapsed);long p95=elapsed.isEmpty()?0:elapsed.get((int)Math.ceil(.95*elapsed.size())-1);
        return new Report(source,tf,rows.size(),gaps,warmup,late,first,last,p95,
            elapsed.isEmpty()?0:elapsed.get(elapsed.size()-1),total,shadow,priorDirectional,priorHits,regimes,sideways);
    }
}
