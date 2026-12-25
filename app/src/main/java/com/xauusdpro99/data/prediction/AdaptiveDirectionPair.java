package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.*;
import java.util.*;

/** Fixed shadow candidate rules, never used to issue a live signal. */
final class AdaptiveDirectionPair {
    static final int MODELS=4;
    static final String[] NAMES={"MAJORITY3","REVERSAL3","MOMENTUM8","MEAN_REVERSION8"};
    private AdaptiveDirectionPair(){}
    static boolean directional(int d){return d==1||d==-1;}
    static int dir(String s){return "BULLISH".equalsIgnoreCase(s)?1:"BEARISH".equalsIgnoreCase(s)?-1:0;}
    static int sign(double d){return d>0?1:d<0?-1:0;}
    static int actual(Candle c){double range=c.high-c.low;return range<=0||Math.abs(c.close-c.open)<=range*.1?0:sign(c.close-c.open);}
    static boolean nativeBar(Candle c,CandleTimeframe tf,long asOf){
        return c!=null&&c.timeframe==tf&&!c.isOpen&&c.isClosedAt(asOf)&&CandleEngine.isValid(c,asOf)&&
            c.receivedAtMs>=c.closeTimeMs()&&c.receivedAtMs<=asOf&&
            ("BiQuote OHLC REST".equals(c.source)||"BiQuote OHLC SQLite".equals(c.source)||
                (tf==CandleTimeframe.M3&&"AGGREGATED dari BiQuote M1".equals(c.source)));
    }
    static int[] predictions(CandleEngine.Snapshot snap,long cutoff,long asOf){
        int[] p=new int[MODELS];
        if(snap==null||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||snap.lastResponseAtMs<=0||
            snap.lastResponseAtMs>asOf||snap.closed.size()<8||cutoff>asOf)return p;
        List<Candle> b=snap.closed;int last=b.size()-1;Candle prev=null;double mean=0,range=0;int votes=0;
        for(int i=last-7;i<=last;i++){
            Candle c=b.get(i);
            if(!nativeBar(c,snap.timeframe,asOf)||c.closeTimeMs()>cutoff||(prev!=null&&!CausalForecastCalibration.adjacent(prev,c,snap.timeframe)))return p;
            prev=c;range+=c.high-c.low;mean+=c.close;
            if(i>=last-2)votes+=actual(c);
        }
        if(prev.closeTimeMs()!=cutoff||asOf-cutoff>4L*snap.timeframe.durationMs||range<=0)return p;
        int maj=Math.abs(votes)>=2?sign(votes):0;double scale=range/8d,move=prev.close-b.get(last-7).close,deviation=prev.close-mean/8d;
        p[0]=maj;p[1]=-maj;p[2]=Math.abs(move)>=scale*.5?sign(move):0;p[3]=Math.abs(deviation)>=scale*.5?-sign(deviation):0;
        return p;
    }
    static String encode(int[] p){StringBuilder s=new StringBuilder();for(int i=0;i<MODELS;i++)s.append(p!=null&&i<p.length&&p[i]<0?'D':p!=null&&i<p.length&&p[i]>0?'U':'X');return s.toString();}
    static int at(String s,int i){if(s==null||i<0||i>=s.length())return 0;return s.charAt(i)=='U'?1:s.charAt(i)=='D'?-1:0;}
    static final class Stats {
        int settled,incCoverage,shadowCoverage,pairs,incHits,shadowHits,wins,losses;
        void add(int inc,int shadow,int actual){settled++;if(directional(inc))incCoverage++;if(directional(shadow))shadowCoverage++;
            if(!directional(inc)||!directional(shadow))return;pairs++;boolean a=inc==actual,b=shadow==actual;
            if(a)incHits++;if(b)shadowHits++;if(b&&!a)wins++;if(a&&!b)losses++;}
        boolean qualifies(){return CausalForecastCalibration.passes(shadowHits,pairs,incHits)&&wins>losses&&pairs*2L>=incCoverage;}
        String report(){return String.format(Locale.US,"n aktual=%d; arah lama=%d, baru=%d; pasangan=%d; lama %s, baru %s; menang baru=%d, kalah=%d; %s",settled,incCoverage,shadowCoverage,pairs,pct(incHits,pairs),pct(shadowHits,pairs),wins,losses,qualifies()?"KANDIDAT LULUS AUDIT (belum dipromosikan)":"BELUM ADA BUKTI LULUS");}
    }
    private static String pct(int h,int n){return n==0?"—":String.format(Locale.US,"%.1f%% (%d/%d)",100d*h/n,h,n);}
    static int choose(Stats[] prior,int[] p){int best=-1;for(int i=0;i<MODELS;i++){
        Stats s=prior[i];if(!directional(p[i])||!s.qualifies())continue;
        if(best<0||(long)s.shadowHits*prior[best].pairs>(long)prior[best].shadowHits*s.pairs||
                (long)s.shadowHits*prior[best].pairs==(long)prior[best].shadowHits*s.pairs&&s.pairs>prior[best].pairs)best=i;}
        // Fixed preregistered default; never choose from the unresolved outcome.
        return best>=0?best:0;
    }
}
