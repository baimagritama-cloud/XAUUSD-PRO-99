package com.xauusdpro99.data.candle;

import java.util.Arrays;
import java.util.List;

/** Chart-only M1/M2 direction; not used for notifications, trade signals or orders. */
public final class FastTimeframeTrend {
    private static final int BASE_BARS=6;
    private FastTimeframeTrend(){}

    public static boolean supports(CandleTimeframe tf){return tf==CandleTimeframe.M1||tf==CandleTimeframe.M2;}

    /** Returns null if the fast chart has no independently confirmed directional evidence. */
    public static String direction(CandleEngine.Snapshot snapshot,CandleTimeframe tf,long now,double liveMid){
        if(!supports(tf)||snapshot==null||snapshot.timeframe!=tf||snapshot.sourceStatus!=CandleEngine.SourceStatus.LIVE||
                !Double.isFinite(liveMid)||liveMid<=0||snapshot.lastResponseAtMs>now)return null;
        List<Candle> bars=snapshot.closed;
        if(bars.size()<BASE_BARS+2)return null;
        int offset=bars.size()-BASE_BARS-2;
        double[] ranges=new double[BASE_BARS];
        Candle previous=null;
        for(int i=offset;i<bars.size();i++){
            Candle bar=bars.get(i);
            if(bar==null||bar.isOpen||bar.timeframe!=tf||!CandleEngine.isValid(bar,now)||
                    bar.receivedAtMs<bar.closeTimeMs()||bar.receivedAtMs>now||
                    (previous!=null&&bar.openTimeMs-previous.openTimeMs!=tf.durationMs))return null;
            if(i-offset<BASE_BARS)ranges[i-offset]=bar.high-bar.low;
            previous=bar;
        }
        Candle last=bars.get(bars.size()-1),prior=bars.get(bars.size()-2),older=bars.get(bars.size()-3);
        if(now-last.closeTimeMs()>tf.durationMs||snapshot.lastResponseAtMs<last.closeTimeMs())return null;
        Arrays.sort(ranges);
        double normal=(ranges[2]+ranges[3])*.5;
        if(!Double.isFinite(normal)||normal<.02)return null;
        double stepA=(prior.close-older.close)/normal,stepB=(last.close-prior.close)/normal;
        double body=(last.close-last.open)/normal;
        boolean upTwo=stepA>=.12&&stepB>=.12&&stepA+stepB>=.70&&body>=.15;
        boolean downTwo=stepA<=-.12&&stepB<=-.12&&stepA+stepB<=-.70&&body<=-.15;
        boolean upBreak=body>=1.10&&last.close>prior.high&&liveMid>prior.high;
        boolean downBreak=body<=-1.10&&last.close<prior.low&&liveMid<prior.low;
        if((upTwo||upBreak)&&liveMid>=last.close-.25*normal)return "bullish";
        if((downTwo||downBreak)&&liveMid<=last.close+.25*normal)return "bearish";
        return null;
    }
}
