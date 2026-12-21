package com.xauusdpro99.data.candle;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class FastTimeframeTrendTest {
    private static long start(CandleTimeframe tf){return 15L*tf.durationMs;}
    private static long now(CandleTimeframe tf){return start(tf)+8*tf.durationMs+1000;}

    private static CandleEngine.Snapshot snapshot(CandleTimeframe tf,CandleEngine.SourceStatus status,
            double openPrior,double closePrior,double openLast,double closeLast,boolean gap){
        long current=now(tf);
        List<Candle> bars=new ArrayList<>();
        for(int i=0;i<8;i++){
            long begin=start(tf)+(i-(gap&&i<6?1:0))*tf.durationMs;
            double open=i==6?openPrior:i==7?openLast:3650;
            double close=i==6?closePrior:i==7?closeLast:3650;
            double low=Math.min(open,close)-(i<6?.5:.08),high=Math.max(open,close)+(i<6?.5:.08);
            bars.add(new Candle("XAUUSD",tf,begin,open,high,low,close,0,0,false,"fixture",begin+tf.durationMs));
        }
        return new CandleEngine.Snapshot(tf,bars,null,CandleEngine.DataKind.AGGREGATED,status,"fixture",current,bars.get(7).openTimeMs,0,gap?1:0);
    }

    private static String label(CandleTimeframe tf,double a,double b,double c,double d,double tick){
        return FastTimeframeTrend.direction(snapshot(tf,CandleEngine.SourceStatus.LIVE,a,b,c,d,false),tf,now(tf),tick);
    }

    @Test public void fallingAndRisingUseTheirOwnFastTimeframe(){
        for(CandleTimeframe tf:new CandleTimeframe[]{CandleTimeframe.M1,CandleTimeframe.M2}){
            assertEquals("bearish",label(tf,3650,3649.65,3649.65,3649.2,3649.18));
            assertEquals("bullish",label(tf,3650,3650.36,3650.36,3650.8,3650.83));
        }
    }

    @Test public void fastBreakNeedsBodyClosedBeyondLevelAndLivePriceHolding(){
        for(CandleTimeframe tf:new CandleTimeframe[]{CandleTimeframe.M1,CandleTimeframe.M2}){
            assertEquals("bearish",label(tf,3650,3650,3650,3648.6,3648.55));
            assertNull(label(tf,3650,3650,3650,3648.6,3650.1));
            assertEquals("bullish",label(tf,3650,3650,3650,3651.4,3651.47));
            assertNull(label(tf,3650,3650,3650,3651.4,3649.9));
        }
    }

    @Test public void noisyStaleGappedAndWrongFrameDoNotForceLabel(){
        CandleTimeframe tf=CandleTimeframe.M2;
        assertNull(label(tf,3650,3649.99,3650.01,3649.98,3649.8));
        assertNull(label(tf,3650,3649.65,3649.65,3649.2,3650.1));
        assertNull(label(tf,3650,3649.65,3649.65,3649.2,Double.NaN));
        assertNull(FastTimeframeTrend.direction(snapshot(tf,CandleEngine.SourceStatus.STALE,3650,3649.65,3649.65,3649.2,false),tf,now(tf),3649.1));
        assertNull(FastTimeframeTrend.direction(snapshot(tf,CandleEngine.SourceStatus.LIVE,3650,3649.65,3649.65,3649.2,true),tf,now(tf),3649.1));
        assertNull(FastTimeframeTrend.direction(snapshot(tf,CandleEngine.SourceStatus.LIVE,3650,3649.65,3649.65,3649.2,false),tf,now(tf)+tf.durationMs,3649.1));
        assertNull(FastTimeframeTrend.direction(snapshot(tf,CandleEngine.SourceStatus.LIVE,3650,3649.65,3649.65,3649.2,false),CandleTimeframe.M1,now(tf),3649.1));
    }
}
