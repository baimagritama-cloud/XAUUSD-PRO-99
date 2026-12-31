package com.xauusdpro99.data.prediction;
import java.util.Map;

/** Tick-observed path evidence only. Full route and first touched side are
 * different events, with separately timed persistence and calibration. */
final class LivePathCalibration {
    private static final String FIRST="FIRST_MODEL", FULL="A_TO_B";
    private final LiveOutcomeCalibration.Builder b;
    LivePathCalibration(long asOf){b=new LiveOutcomeCalibration.Builder(asOf);}
    static String key(String tf,int pick,String metric){
        return "PATH_V2 "+tf+" "+(pick<0?"DOWN_FIRST":"UP_FIRST")+" "+metric;
    }
    private static String side(int d){return d==-1?"BEARISH":d==1?"BULLISH":"UNKNOWN";}
    void add(String tf,long duration,int version,long candle,long locked,long ends,int pick,int first,int nearest,int legacy,
             long firstAt,long secondAt,long firstVerifiedAt,long settledAt,String result){
        if(version!=2||tf==null||duration<=0||ends-candle!=duration||locked<candle||locked-candle>30_000L||
                (pick!=-1&&pick!=1))return;
        final String firstKey=key(tf,pick,FIRST),fullKey=key(tf,pick,FULL);
        b.register(firstKey);b.register(fullKey);
        long source=firstAt>0?firstAt:secondAt;
        // Preserve first proof even if a subsequent connection gap invalidates
        // full order. Never count an old untimed observation or infer from OHLC.
        boolean verified=(first==-1||first==1)&&source>locked&&source<ends&&firstVerifiedAt>=source;
        String actual=verified?side(first):"UNKNOWN";
        long firstEligible=verified?Math.max(firstVerifiedAt,ends):0;
        b.add(firstKey,candle,locked,ends,firstEligible,side(pick),actual);
        if(nearest!=0)b.add(key(tf,pick,"FIRST_NEAREST"),candle,locked,ends,firstEligible,side(nearest),actual);
        if(legacy!=0)b.add(key(tf,pick,"FIRST_LEGACY"),candle,locked,ends,firstEligible,side(legacy),actual);
        boolean recorded=settledAt>=locked;
        String full="PENDING".equals(result)?"PENDING":
                recorded&&"BOTH_ORDERED".equals(result)?"BULLISH":
                recorded&&("SECOND_BEFORE_FIRST".equals(result)||"INVALIDATED".equals(result)||"FIRST_ONLY".equals(result)||"NEITHER".equals(result))?"BEARISH":"UNKNOWN";
        // BULLISH here is only a binary code for route success, not price direction.
        // Result can finish early, but hold out its label until entire horizon closes.
        b.add(fullKey,candle,locked,ends,recorded?Math.max(settledAt,ends):0,"BULLISH",full);
    }
    Map<String,LiveOutcomeCalibration.Result> evaluate(){return b.evaluate();}
    String report(){return b.report("KALIBRASI JALUR DUA ARAH — TICK LIVE (A dahulu terpisah dari A→B)",48);}
    static String label(Map<String,LiveOutcomeCalibration.Result> map,String tf,int pick){
        if(pick!=1&&pick!=-1)return "Prob. jalur —";
        LiveOutcomeCalibration.Result first=map.get(key(tf,pick,FIRST)),full=map.get(key(tf,pick,FULL));
        return "A dahulu (bersyarat ada sentuhan): "+(first==null||first.n==0?"Prob. —":first.label())+
               "\nA→B lengkap: "+(full==null||full.n==0?"Prob. —":full.label());
    }
}
