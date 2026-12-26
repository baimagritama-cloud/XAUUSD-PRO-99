package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.*;

/**
 * Offline direction-error evidence. Freeze price levels and optional higher
 * context before a forecast target; settle only the exact later closed bar.
 * Evidence can overlap and is not a causal explanation or intrabar path.
 * No production selection, confidence, notification or entry rule is changed.
 */
public final class PredictionErrorAudit {
    private static final int LOOKBACK=14, MAX_CASES=5000;
    private static final long HOUR=3_600_000L;
    private PredictionErrorAudit(){}

    public enum Evidence {
        FAILED_CLOSE_BREAKOUT, PRIOR_RANGE_REJECTION, HIGHER_TIMEFRAME_CONFLICT, NO_OBSERVED_EVIDENCE
    }
    public enum Mode { MARKET_TIME_REPLAY, RECEIPT_LOCKED }

    public static final class Frozen {
        public final CandleTimeframe timeframe;
        public final boolean hourly;
        public final int prediction,lead;
        public final long issue,issuedAt,targetOpen,targetEnd;
        public final String source;
        public final Mode mode;
        public final boolean lateReceipt;
        public final double resistance,support,priorClose,atr;
        public final int higherDirection;
        private Frozen(CandleTimeframe timeframe,boolean hourly,int prediction,int lead,
                       long issue,long issuedAt,long targetOpen,String source,Mode mode,boolean lateReceipt,
                       double resistance,double support,double priorClose,double atr,int higherDirection){
            this.timeframe=timeframe;this.hourly=hourly;this.prediction=prediction;this.lead=lead;
            this.issue=issue;this.issuedAt=issuedAt;this.targetOpen=targetOpen;targetEnd=targetOpen+(hourly?HOUR:timeframe.durationMs);
            this.source=source;this.mode=mode;this.lateReceipt=lateReceipt;
            this.resistance=resistance;this.support=support;this.priorClose=priorClose;this.atr=atr;
            this.higherDirection=higherDirection;
        }
    }

    private static int lookback(CandleTimeframe tf,boolean hourly){
        return hourly?LOOKBACK:tf==CandleTimeframe.H8?11:tf==CandleTimeframe.H12?7:LOOKBACK;
    }
    // Same restricted D1 archived UTC Friday-to-Sunday convention as the direction replay.
    // Not applicable to actual receipt-locked/session forecasts or other missing days.
    private static boolean targetAllowed(CandleTimeframe tf,long issue,long target,Mode mode){
        if(target==issue)return true;
        return mode==Mode.MARKET_TIME_REPLAY&&tf==CandleTimeframe.D1&&target-issue==tf.durationMs
            &&Math.floorMod(Math.floorDiv(issue-tf.durationMs,tf.durationMs)+4,7)==5;
    }
    private static boolean knownSource(String s){
        return "BiQuote OHLC SQLite".equals(s)||"BiQuote complete native aggregate (research)".equals(s)
            ||"EVTradeLabs candidate BID".equals(s);
    }
    private static boolean sameFamily(String a,String b){
        return knownSource(a)&&knownSource(b)&&(a.equals(b)||
            (!"EVTradeLabs candidate BID".equals(a)&&!"EVTradeLabs candidate BID".equals(b)));
    }
    private static boolean valid(Candle c,CandleTimeframe tf,String source,long asOf){
        return c!=null&&c.timeframe==tf&&source.equals(c.source)&&!c.isOpen
            &&CandleEngine.isValid(c,asOf)
            &&("EVTradeLabs candidate BID".equals(source)?c.receivedAtMs==0:
                c.receivedAtMs>=c.closeTimeMs()&&c.receivedAtMs<=asOf);
    }
    /** Returns null when a frozen context cannot be justified. Only exact
     * contiguous windows; without explicit calendar parity W1 is withheld.
     * Optional higher context uses already closed bars within the same source family,
     * exact source in each series. A stale/missing higher series is not evidence;
     * late receipts remain labelled in market-time replay.
     * Market-time replay allows late archive receipt, but labels it separately. */
    /** Prediction code: -1 bearish, +1 bullish, 0 no forecast, 2 explicit sideways. */
    public static Frozen freeze(CandleTimeframe timeframe,boolean hourly,List<Candle> prefix,
                                int prediction,long issue,long targetOpen,long archiveCutoff,
                                Mode mode,boolean weeklyCalendarVerified,List<Candle> higherPrefix){
        return freezeInternal(timeframe,hourly,prefix,prediction,issue,issue,targetOpen,archiveCutoff,
            mode,weeklyCalendarVerified,higherPrefix,Double.NaN);
    }
    /** Actual hourly audit: require the original forecast's feature origin,
     * real issuance, exact later slot and stored ATR. A delayed forecast
     * published after its target slot started is not a full-slot prediction. */
    public static Frozen freezeStoredHourly(List<Candle> prefix,int prediction,long origin,long issuedAt,
            long targetOpen,long archiveCutoff,double storedAtr,List<Candle> higherPrefix){
        if(!Double.isFinite(storedAtr)||storedAtr<=0)return null;
        return freezeInternal(CandleTimeframe.D1,true,prefix,prediction,origin,issuedAt,targetOpen,archiveCutoff,
            Mode.RECEIPT_LOCKED,false,higherPrefix,storedAtr);
    }
    private static Frozen freezeInternal(CandleTimeframe timeframe,boolean hourly,List<Candle> prefix,
                                int prediction,long issue,long issuedAt,long targetOpen,long archiveCutoff,
                                Mode mode,boolean weeklyCalendarVerified,List<Candle> higherPrefix,double storedAtr){
        int lookback=lookback(timeframe,hourly);
        if(timeframe==null||mode==null||prefix==null||prefix.size()<lookback+1
            ||(hourly&&timeframe!=CandleTimeframe.D1)
            ||(timeframe==CandleTimeframe.W1&&!weeklyCalendarVerified)
            ||prediction<-1||prediction>2||issue<=0||issue>archiveCutoff
            ||issuedAt<issue||issuedAt>archiveCutoff||targetOpen<issuedAt||(!hourly&&!targetAllowed(timeframe,issue,targetOpen,mode))
            ||(hourly&&((targetOpen-issue)%HOUR!=0||targetOpen-issue>=24*HOUR)))return null;
        CandleTimeframe series=hourly?CandleTimeframe.H1:timeframe;
        if(!series.isAligned(targetOpen)||targetOpen>Long.MAX_VALUE-series.durationMs)return null;
        int end=prefix.size(),start=end-lookback-1;
        Candle last=prefix.get(end-1);
        if(last==null||last.timeframe!=series||!knownSource(last.source)||last.closeTimeMs()!=issue)return null;
        String src=last.source;
        boolean late=false;
        double resistance=Double.NEGATIVE_INFINITY,support=Double.POSITIVE_INFINITY,atr=0;
        for(int i=start;i<end;i++){
            Candle c=prefix.get(i);
            if(!valid(c,series,src,archiveCutoff)||c.closeTimeMs()>issue||
                (i>start&&!(mode==Mode.MARKET_TIME_REPLAY&&series==CandleTimeframe.D1?
                    HistoricalDirectionTransfer.adjacent(prefix.get(i-1),c):prefix.get(i-1).closeTimeMs()==c.openTimeMs)))return null;
            if(c.receivedAtMs==0||c.receivedAtMs>issuedAt)late=true;
            if(i<end-1){resistance=Math.max(resistance,c.high);support=Math.min(support,c.low);}
            if(i>start){double prior=prefix.get(i-1).close;
                atr+=Math.max(c.high-c.low,Math.max(Math.abs(c.high-prior),Math.abs(c.low-prior)));}
        }
        atr/=lookback;
        if(mode==Mode.RECEIPT_LOCKED&&late)return null;
        if(!Double.isFinite(atr)||atr<=0)return null;
        if(Double.isFinite(storedAtr)){
            if(Math.abs(storedAtr-atr)>1e-8*Math.max(1d,atr))return null;
            atr=storedAtr;
        }
        int higher=0;
        if(higherPrefix!=null&&higherPrefix.size()>=3){
            int n=higherPrefix.size();
            Candle h=higherPrefix.get(n-1);
            if(h!=null&&h.timeframe!=null&&h.timeframe.durationMs>series.durationMs
                &&(h.timeframe!=CandleTimeframe.W1||weeklyCalendarVerified)
                &&h.closeTimeMs()<=issue&&issue-h.closeTimeMs()<h.timeframe.durationMs){
                boolean good=sameFamily(src,h.source),higherLate=false;
                for(int i=n-3;i<n&&good;i++){
                    Candle c=higherPrefix.get(i);
                    if(!valid(c,h.timeframe,h.source,archiveCutoff)||c.closeTimeMs()>issue
                        ||(i>n-3&&higherPrefix.get(i-1).closeTimeMs()!=c.openTimeMs)){
                        good=false;break;
                    }
                    if(c.receivedAtMs==0||c.receivedAtMs>issuedAt){
                        higherLate=true;if(mode==Mode.RECEIPT_LOCKED){good=false;break;}
                    }
                }
                if(good){
                    late|=higherLate;
                    double a=higherPrefix.get(n-3).close,b=higherPrefix.get(n-2).close;
                    higher=h.close>b&&b>a?1:h.close<b&&b<a?-1:0;
                }
            }
        }
        return new Frozen(timeframe,hourly,prediction,hourly?(int)((targetOpen-issue)/HOUR):0,
            issue,issuedAt,targetOpen,src,mode,late,resistance,support,last.close,atr,higher);
    }
    public static final class Outcome {
        public final boolean valid,hit,abstained,dojiActual,lateReceipt;
        public final Set<Evidence> evidence;
        private Outcome(boolean valid,boolean hit,boolean abstained,boolean dojiActual,boolean late,EnumSet<Evidence> evidence){
            this.valid=valid;this.hit=hit;this.abstained=abstained;this.dojiActual=dojiActual;lateReceipt=late;
            this.evidence=Collections.unmodifiableSet(evidence);
        }
    }
    private static Outcome unknown(){return new Outcome(false,false,false,false,false,EnumSet.noneOf(Evidence.class));}
    public static Outcome settle(Frozen f,Candle actual,long archiveCutoff){
        return settleInternal(f,actual,archiveCutoff,null);
    }
    private static Outcome settleInternal(Frozen f,Candle actual,long archiveCutoff,Integer storedActualDirection){
        if(f==null||actual==null||!valid(actual,f.hourly?CandleTimeframe.H1:f.timeframe,f.source,archiveCutoff)
            ||actual.openTimeMs!=f.targetOpen||actual.closeTimeMs()!=f.targetEnd)return unknown();
        // Same body convention as HistoricalDirectionTransfer; hourly uses the
        // engine's frozen 14-TR normalization (not the realized bar range).
        double body=actual.close-actual.open;
        double tolerance=f.hourly?.15*f.atr:.1*(actual.high-actual.low);
        int observed=body>tolerance?1:body< -tolerance?-1:0;
        if(storedActualDirection!=null&&(!f.hourly||f.mode!=Mode.RECEIPT_LOCKED||
            (storedActualDirection==2?0:storedActualDirection)!=observed))return unknown();
        EnumSet<Evidence> tags=EnumSet.noneOf(Evidence.class);
        boolean abstain=f.prediction==0,hit=!abstain&&(f.prediction==2?observed==0:f.prediction==observed);
        if(!abstain&&!hit&&f.prediction!=2){
            if(f.prediction>0){
                if(f.priorClose>f.resistance&&actual.close<f.resistance)
                    tags.add(Evidence.FAILED_CLOSE_BREAKOUT);
                if(f.priorClose<=f.resistance&&actual.open<=f.resistance&&actual.high>=f.resistance
                    &&actual.close<f.resistance)tags.add(Evidence.PRIOR_RANGE_REJECTION);
            }else{
                if(f.priorClose<f.support&&actual.close>f.support)
                    tags.add(Evidence.FAILED_CLOSE_BREAKOUT);
                if(f.priorClose>=f.support&&actual.open>=f.support&&actual.low<=f.support
                    &&actual.close>f.support)tags.add(Evidence.PRIOR_RANGE_REJECTION);
            }
            if(f.higherDirection==-f.prediction)tags.add(Evidence.HIGHER_TIMEFRAME_CONFLICT);
            if(tags.isEmpty())tags.add(Evidence.NO_OBSERVED_EVIDENCE);
        }
        return new Outcome(true,hit,abstain,observed==0,f.lateReceipt,tags);
    }

    public static final class Counts {
        public int attempted,evaluable,directional,hits,misses,abstained,unknown,dojiActual,lateReceipt;
        public int verifiedHigherContext,sidewaysPredictions,sidewaysHits;
        public final EnumMap<Evidence,Integer> evidence=new EnumMap<>(Evidence.class);
        private Counts(){for(Evidence tag:Evidence.values())evidence.put(tag,0);}
        private void add(Frozen f,Outcome outcome){
            attempted++;
            if(!outcome.valid){unknown++;return;}
            evaluable++;
            if(outcome.lateReceipt)lateReceipt++;
            if(outcome.dojiActual)dojiActual++;
            if(outcome.abstained){abstained++;return;}
            if(f.prediction==2){sidewaysPredictions++;if(outcome.hit)sidewaysHits++;return;}
            directional++;
            if(f.higherDirection!=0)verifiedHigherContext++;
            if(outcome.hit)hits++;else misses++;
            for(Evidence tag:outcome.evidence)evidence.put(tag,evidence.get(tag)+1);
        }
        public String detail(){
            return "uji="+attempted+" | arah="+directional+"/"+evaluable+" | benar="+hits+"/"+directional+
                " | meleset="+misses+" | sideways="+sidewaysHits+"/"+sidewaysPredictions+" | abstain="+abstained+" | belum dapat dinilai="+unknown+
                " | receipt tidak terkunci="+lateReceipt+" | doji aktual="+dojiActual+
                " | konteks TF atas tersedia="+verifiedHigherContext+"/"+directional+
                " | gagal breakout close="+evidence.get(Evidence.FAILED_CLOSE_BREAKOUT)+"/"+misses+
                " | penolakan batas range="+evidence.get(Evidence.PRIOR_RANGE_REJECTION)+"/"+misses+
                " | konflik TF atas="+evidence.get(Evidence.HIGHER_TIMEFRAME_CONFLICT)+"/"+misses+
                " | tanpa bukti teramati="+evidence.get(Evidence.NO_OBSERVED_EVIDENCE)+"/"+misses;
        }
    }

    public static final class Builder {
        private final Mode mode;
        private final EnumMap<CandleTimeframe,Counts> byTf=new EnumMap<>(CandleTimeframe.class);
        private final Counts hourly=new Counts();
        private final Counts[] lead=new Counts[24];
        private final Set<String> origins=new HashSet<>();
        private int dropped,duplicates;
        public Builder(Mode mode){
            this.mode=Objects.requireNonNull(mode);
            for(CandleTimeframe tf:CandleTimeframe.values())byTf.put(tf,new Counts());
            for(int i=0;i<lead.length;i++)lead[i]=new Counts();
        }
        /** Caller maintains one builder per model/source. Missing freeze/context
         * and outcome stay in unknown denominator; no fabricated wrong result. */
        public void record(CandleTimeframe tf,boolean isHourly,int leadHours,long issue,long targetOpen,
                           Frozen f,Candle actual,long archiveCutoff){
            recordInternal(tf,isHourly,leadHours,issue,targetOpen,f,actual,archiveCutoff,null);
        }
        /** For persisted hourly results only, require stored actual (±1,
         * sideways=2 or 0) to match the exact candle and frozen stored ATR. */
        public void recordStoredHourly(int leadHours,long origin,long targetOpen,Frozen f,Candle actual,
                                       int storedActualDirection,long archiveCutoff){
            if(storedActualDirection<-1||storedActualDirection>2)f=null;
            recordInternal(CandleTimeframe.D1,true,leadHours,origin,targetOpen,f,actual,archiveCutoff,storedActualDirection);
        }
        private void recordInternal(CandleTimeframe tf,boolean isHourly,int leadHours,long issue,long targetOpen,
                           Frozen f,Candle actual,long archiveCutoff,Integer storedActualDirection){
            if(tf==null||issue<=0||targetOpen<issue||(!isHourly&&(leadHours!=0||!targetAllowed(tf,issue,targetOpen,mode)))
                ||(isHourly&&(tf!=CandleTimeframe.D1||leadHours<0||leadHours>=24||targetOpen-issue!=leadHours*HOUR))){
                dropped++;return;
            }
            if(origins.size()>=MAX_CASES){dropped++;return;}
            String key=tf+":"+isHourly+":"+issue+":"+targetOpen;
            if(!origins.add(key)){duplicates++;return;}
            boolean good=f!=null&&f.mode==mode&&f.timeframe==tf&&f.hourly==isHourly&&f.lead==leadHours
                &&f.issue==issue&&f.targetOpen==targetOpen;
            Frozen trusted=good?f:null;
            Outcome result=settleInternal(trusted,actual,archiveCutoff,storedActualDirection);
            Counts c=isHourly?hourly:byTf.get(tf);
            c.add(trusted,result);
            if(isHourly)lead[leadHours].add(trusted,result);
        }
        public Counts timeframe(CandleTimeframe tf){return byTf.get(tf);}
        public Counts hourly(){return hourly;}
        public Counts lead(int hour){return lead[hour];}
        public String render(){
            StringBuilder s=new StringBuilder("\nAUDIT KESALAHAN ARAH • ").append(mode)
                .append("\nBukti deskriptif dari OHLC tertutup, bukan penyebab pasti atau urutan intrabar. Batas range dari 14 candle sebelum origin (H8:11, H12:7). D1 arsip menerima pasangan UTC Jumat–Minggu sesuai konvensi riset, bukan jadwal resmi. Kategori dapat tumpang tindih; tidak mengubah prediksi LIVE.\n");
            for(CandleTimeframe tf:CandleTimeframe.values())s.append(tf).append(" | ").append(byTf.get(tf).detail()).append('\n');
            s.append("D1 per jam | ").append(hourly.detail()).append('\n');
            for(int h=0;h<lead.length;h++)if(lead[h].attempted!=0)
                s.append("D1 lead ").append(h).append("j | ").append(lead[h].detail()).append('\n');
            return s.append("Duplikat diabaikan=").append(duplicates).append("; di luar lingkup/batas=")
                .append(dropped).append('\n').toString();
        }
    }
}
