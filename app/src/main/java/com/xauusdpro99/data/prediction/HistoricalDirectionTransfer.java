package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.*;
import java.util.*;

/**
 * Shadow transfer audit: price-independent directional feature patterns from the
 * private EVTradeLabs BID archive supplement a BiQuote MID model. Neither raw
 * candles nor price levels are pooled. This is retrospective, never LIVE.
 */
public final class HistoricalDirectionTransfer {
    public static final int MAX_CANDIDATE=6000, MAX_NATIVE=480, MAX_ORIGINS=180;
    static final int MIN_ANALOGS=20, MAX_ANALOGS=48, FEATURE_LOOKBACK=12;
    public static final String CANDIDATE="EVTradeLabs candidate BID",
        NATIVE="BiQuote OHLC SQLite", DERIVED="BiQuote complete native aggregate (research)";
    private HistoricalDirectionTransfer(){}

    static int actual(Candle c){
        double range=c.high-c.low,body=c.close-c.open;
        return range<=0||Math.abs(body)<=range*.1?0:body>0?1:-1;
    }
    private static void validate(List<Candle> rows,CandleTimeframe tf,String source,int max,long now){
        if(rows==null||tf==null||tf==CandleTimeframe.W1||now<=0||rows.size()>max)
            throw new IllegalArgumentException("Transfer scope");
        long prev=0;
        for(Candle c:rows){
            if(c==null||c.timeframe!=tf||!source.equals(c.source)||c.isOpen||
                !CandleEngine.isValid(c,now)||c.openTimeMs<=prev||
                (CANDIDATE.equals(source)?c.receivedAtMs!=0:
                    c.receivedAtMs<c.closeTimeMs()||c.receivedAtMs>now))
                throw new IllegalArgumentException("Invalid/mixed transfer archive");
            prev=c.openTimeMs;
        }
    }
    /** D1 archived next-observed pairs: exact consecutive days or observed UTC Fri→Sun only.
     * This is an archive research convention, never an official opening/calendar claim. */
    static boolean adjacent(Candle a,Candle b){
        if(a.closeTimeMs()==b.openTimeMs)return true;
        return a.timeframe==CandleTimeframe.D1&&b.timeframe==CandleTimeframe.D1
            &&b.openTimeMs-a.openTimeMs==2*CandleTimeframe.D1.durationMs
            &&Math.floorMod(Math.floorDiv(a.openTimeMs,CandleTimeframe.D1.durationMs)+4,7)==5;
    }
    private static boolean contiguous(List<Candle> rows,int i){
        if(i<FEATURE_LOOKBACK)return false;
        for(int j=i-FEATURE_LOOKBACK;j<i;j++)
            if(!adjacent(rows.get(j),rows.get(j+1)))return false;
        return true;
    }
    private static int[] pattern(List<Candle> rows,int i,CandleTimeframe tf){
        if(!contiguous(rows,i))return null;
        int[] v=CausalForecastCalibration.features(rows,i,tf),p=new int[5];
        boolean present=false;
        for(int j=0;j<p.length;j++){p[j]=v[2*j];present|=p[j]!=0;}
        return present?p:null;
    }
    static final class Analog {
        final int[] feature;final int label;final long settled;
        Analog(int[] feature,int label,long settled){this.feature=feature;this.label=label;this.settled=settled;}
    }
    private static List<Analog> training(List<Candle> rows,CandleTimeframe tf){
        List<Analog> out=new ArrayList<>();
        for(int i=FEATURE_LOOKBACK;i+1<rows.size();i++){
            Candle a=rows.get(i),b=rows.get(i+1);
            if(!adjacent(a,b))continue;
            int[] p=pattern(rows,i,tf);
            if(p!=null)out.add(new Analog(p,actual(b),b.closeTimeMs()));
        }
        return out;
    }
    public static final class Vote {
        public final int n,up,down,doji;
        Vote(int up,int down,int doji){this.up=up;this.down=down;this.doji=doji;n=up+down+doji;}
        public boolean sufficient(){return n>=MIN_ANALOGS;}
        public double upProbability(){return n==0?Double.NaN:(double)up/n;}
        public double downProbability(){return n==0?Double.NaN:(double)down/n;}
        public int direction(){return !sufficient()?0:up*2>n?1:down*2>n?-1:0;}
    }
    /** Fixed nearest pattern buckets, newest first only within same distance. */
    static Vote estimate(List<Analog> archive,int[] p,long issue){
        int[] count=new int[3];int n=0;
        if(p==null)return new Vote(0,0,0);
        for(int distance=0;distance<=2&&n<MAX_ANALOGS;distance++){
            for(int i=archive.size()-1;i>=0&&n<MAX_ANALOGS;i--){
                Analog a=archive.get(i);
                if(a.settled>issue)continue; //Never use label closing after the tested origin.
                int diff=0;
                for(int j=0;j<p.length;j++)if(p[j]!=a.feature[j])diff++;
                if(diff==distance){count[a.label+1]++;n++;}
            }
        }
        return new Vote(count[2],count[0],count[1]);
    }
    public static final class Blend {
        public final int direction;
        public final double up,down;
        Blend(Vote nativeVote,Vote candidateVote){
            if(!nativeVote.sufficient()||!candidateVote.sufficient()){
                direction=0;up=down=Double.NaN;return;
            }
            // Fixed research hypothesis, no outcome-tuning: candidate prior capped to 1/3.
            up=(2*nativeVote.upProbability()+candidateVote.upProbability())/3;
            down=(2*nativeVote.downProbability()+candidateVote.downProbability())/3;
            direction=up>.5?1:down>.5?-1:0;
        }
    }
    public static final class Report {
        public final CandleTimeframe timeframe;
        public final int nativeRows,candidateRows;
        public int eligible,gapSkipped,featureSkipped,lateReceiptOrigins,candidateAvailable,
            nativeDirectional,nativeHits,candidateDirectional,candidateHits,blendDirectional,blendHits,
            paired,pairedBlendHits,pairedNativeHits,pairedPersistenceHits,blendWins,nativeWins,
            candidatePaired,candidatePairedHits,candidatePairedNativeHits,candidateWins,candidateNativeWins;
        public Vote latestNative=new Vote(0,0,0),latestCandidate=new Vote(0,0,0);
        public Blend latestBlend=new Blend(latestNative,latestCandidate);
        Report(CandleTimeframe tf,int nativeRows,int candidateRows){
            timeframe=tf;this.nativeRows=nativeRows;this.candidateRows=candidateRows;
        }
        void settle(Vote nativeVote,Vote candidateVote,Blend blend,int actual,int persistence){
            eligible++;
            if(candidateVote.sufficient())candidateAvailable++;
            int nd=nativeVote.direction(),cd=candidateVote.direction(),bd=blend.direction;
            if(nd!=0){nativeDirectional++;if(nd==actual)nativeHits++;}
            if(cd!=0){candidateDirectional++;if(cd==actual)candidateHits++;}
            if(bd!=0){blendDirectional++;if(bd==actual)blendHits++;}
            if(nd!=0&&cd!=0){
                candidatePaired++;
                boolean nh=nd==actual,ch=cd==actual;
                if(ch)candidatePairedHits++;if(nh)candidatePairedNativeHits++;
                if(ch&&!nh)candidateWins++;if(nh&&!ch)candidateNativeWins++;
            }
            if(nd!=0&&bd!=0){
                paired++;
                boolean nh=nd==actual,bh=bd==actual;
                if(nh)pairedNativeHits++;if(bh)pairedBlendHits++;
                if(persistence==actual)pairedPersistenceHits++;
                if(bh&&!nh)blendWins++;if(nh&&!bh)nativeWins++;
            }
        }
        public boolean passesResearchGate(){
            return CausalForecastCalibration.passes(pairedBlendHits,paired,pairedNativeHits)
                &&pairedBlendHits>pairedPersistenceHits;
        }
        public double latestBlendProbability(){
            return latestBlend.direction==1?latestBlend.up:latestBlend.direction==-1?latestBlend.down:Double.NaN;
        }
        private static String rate(int h,int n){
            return n==0?"— (0/0)":String.format(Locale.US,"%.1f%% (%d/%d)",100d*h/n,h,n);
        }
        private String label(){
            return latestBlend.direction==1?"BULLISH":latestBlend.direction==-1?"BEARISH":"MIXED";
        }
        public String render(){
            double prob=latestBlendProbability();
            return timeframe+" | native MID "+nativeRows+" | kandidat BID "+candidateRows
                +"\nOrigin evaluasi="+eligible+" | gap dilewati="+gapSkipped+" | fitur belum cukup="+featureSkipped
                +" | receipt setelah origin="+lateReceiptOrigins
                +"\nAnalog kandidat tersedia="+candidateAvailable+"/"+eligible
                +" | arah kandidat saja="+rate(candidateHits,candidateDirectional)
                +" | native saja="+rate(nativeHits,nativeDirectional)
                +" | gabungan shadow="+rate(blendHits,blendDirectional)
                +"\nKandidat vs native (origin sama)="+candidatePaired+" | kandidat="+rate(candidatePairedHits,candidatePaired)
                +" | native="+rate(candidatePairedNativeHits,candidatePaired)+" | menang/kalah="+candidateWins+"/"+candidateNativeWins
                +"\nCakupan gabungan="+rate(blendDirectional,eligible)
                +" | kasus berpasangan sama="+paired+" | gabungan="+rate(pairedBlendHits,paired)
                +" | native="+rate(pairedNativeHits,paired)+" | candle lalu="+rate(pairedPersistenceHits,paired)
                +" | menang/kalah="+blendWins+"/"+nativeWins
                +"\nReferensi origin terakhir (arsip, bukan LIVE): "+label()
                +" | "+(Double.isFinite(prob)?String.format(Locale.US,"Prob. analog %.1f%%",100*prob):"Prob. —")
                +" | analog native/kandidat n="+latestNative.n+"/"+latestCandidate.n
                +"\nGerbang riset: "+(passesResearchGate()?"LOLOS RETROSPEKTIF — tetap SHADOW":
                    "BELUM LOLOS / DATA BELUM CUKUP — tetap SHADOW")+"\n";
        }
    }
    public static Report evaluate(CandleTimeframe tf,List<Candle> nativeRows,List<Candle> candidates,long now){
        String nativeSource=tf!=null&&tf.nativeSupported?NATIVE:DERIVED;
        validate(nativeRows,tf,nativeSource,MAX_NATIVE,now);
        validate(candidates,tf,CANDIDATE,MAX_CANDIDATE,now);
        Report r=new Report(tf,nativeRows.size(),candidates.size());
        List<Analog> nativeTrain=training(nativeRows,tf),candidateTrain=training(candidates,tf);
        for(int i=Math.max(FEATURE_LOOKBACK,nativeRows.size()-1-MAX_ORIGINS);i+1<nativeRows.size();i++){
            if(Thread.currentThread().isInterrupted())throw new IllegalStateException("Transfer interrupted");
            Candle prior=nativeRows.get(i),next=nativeRows.get(i+1);
            if(!adjacent(prior,next)){r.gapSkipped++;continue;}
            int[] p=pattern(nativeRows,i,tf);
            if(p==null){r.featureSkipped++;continue;}
            long issue=prior.closeTimeMs();
            for(int j=i-FEATURE_LOOKBACK;j<=i;j++)
                if(nativeRows.get(j).receivedAtMs>issue){r.lateReceiptOrigins++;break;}
            Vote nv=estimate(nativeTrain,p,issue),cv=estimate(candidateTrain,p,issue);
            Blend blend=new Blend(nv,cv);
            r.settle(nv,cv,blend,actual(next),actual(prior));
        }
        if(!nativeRows.isEmpty()){
            int i=nativeRows.size()-1;long issue=nativeRows.get(i).closeTimeMs();
            int[] p=pattern(nativeRows,i,tf);
            r.latestNative=estimate(nativeTrain,p,issue);r.latestCandidate=estimate(candidateTrain,p,issue);
            r.latestBlend=new Blend(r.latestNative,r.latestCandidate);
        }
        return r;
    }

    /** Research-only complete native aggregation, never writes production data. */
    public static List<Candle> derive(CandleTimeframe target,List<Candle> parent,long now){
        CandleTimeframe pt=target.isAggregatedFromM1()?CandleTimeframe.M1:
            target.isAggregatedFromH4()?CandleTimeframe.H4:null;
        if(pt==null)throw new IllegalArgumentException("Unverified aggregation");
        int parts=(int)(target.durationMs/pt.durationMs);
        validate(parent,pt,NATIVE,MAX_NATIVE*parts,now);
        Map<Long,Candle> map=new HashMap<>();
        for(Candle c:parent)map.put(c.openTimeMs,c);
        List<Candle> out=new ArrayList<>();
        for(Candle a:parent){
            if(!target.isAligned(a.openTimeMs)||a.openTimeMs+target.durationMs>now)continue;
            double hi=a.high,lo=a.low,close=a.close;long receipt=a.receivedAtMs;
            boolean complete=true;
            for(int j=0;j<parts;j++){
                Candle c=map.get(a.openTimeMs+j*pt.durationMs);
                if(c==null){complete=false;break;}
                hi=Math.max(hi,c.high);lo=Math.min(lo,c.low);close=c.close;
                receipt=Math.max(receipt,c.receivedAtMs);
            }
            if(complete)out.add(new Candle("XAUUSD",target,a.openTimeMs,a.open,hi,lo,close,
                0,0,false,DERIVED,receipt));
        }
        return Collections.unmodifiableList(new ArrayList<>(out.subList(Math.max(0,out.size()-MAX_NATIVE),out.size())));
    }
}
