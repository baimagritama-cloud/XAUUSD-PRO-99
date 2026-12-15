package com.xauusdpro99.data.pattern;

import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class CandlePatternEngineTest {
    private static final long NOW=1_800_000_000_000L;
    private List<Candle> make(double[][] v){
        List<Candle> out=new ArrayList<>();long end=Math.floorDiv(NOW,300_000L)*300_000L,start=end-v.length*300_000L;
        for(int i=0;i<v.length;i++)out.add(new Candle("XAUUSD",CandleTimeframe.M5,start+i*300_000L,v[i][0],v[i][1],v[i][2],v[i][3],0,0,false,"BiQuote OHLC REST",NOW));
        return out;
    }
    private CandleEngine.Snapshot snapshot(List<Candle> bars){CandleEngine e=new CandleEngine(CandleTimeframe.M5);e.replaceFromServer(bars,NOW,"UNIT TEST");return e.snapshot(NOW);}
    private CandlePatternEngine.Pattern find(List<CandlePatternEngine.Pattern> ps,String name){for(CandlePatternEngine.Pattern p:ps)if(p.name.equals(name))return p;return null;}
    private double[][] flat15(){double[][] v=new double[15][4];for(int i=0;i<15;i++){double close=101-i*0.10;v[i]=new double[]{close-0.1,close+0.8,close-0.8,close};}return v;}

    @Test public void bullishEngulfingIsDetectedOnClosedBars(){
        List<Candle> bars=make(new double[][]{{105,106,99,100},{99,108,98,107}});
        CandlePatternEngine.Pattern p=find(new CandlePatternEngine().detect(snapshot(bars),null,NOW),"Bullish Engulfing");
        assertNotNull(p);assertEquals(CandlePatternEngine.Direction.BULLISH,p.direction);
        assertEquals(CandlePatternEngine.Status.DETECTED,p.status);assertEquals(107d,p.formationPrice,0.000001);
    }
    @Test public void hammerUsesWickBodyAndAtrGeometry(){
        double[][] v=flat15();List<double[]> all=new ArrayList<>();for(double[] x:v)all.add(x);
        all.add(new double[]{100,101.1,98.4,100.8});
        List<Candle> bars=make(all.toArray(new double[0][0]));
        CandlePatternEngine.Pattern p=find(new CandlePatternEngine().detect(snapshot(bars),null,NOW),"Hammer");
        assertNotNull(p);assertTrue(p.lowerWick>=2*p.body);assertEquals(CandlePatternEngine.Status.DETECTED,p.status);
    }
    @Test public void demandZoneConfirmsLocationButNotEntry(){
        List<Candle> bars=make(new double[][]{{105,106,99,100},{99,108,98,107}});
        CandlePatternEngine.PriceZone zone=new CandlePatternEngine.PriceZone(CandlePatternEngine.ZoneType.DEMAND,97,101,"DEMAND M15");
        CandlePatternEngine.Context ctx=new CandlePatternEngine.Context(null,null,java.util.Collections.singletonList(zone));
        CandlePatternEngine.Pattern p=find(new CandlePatternEngine().detect(snapshot(bars),ctx,NOW),"Bullish Engulfing");
        assertNotNull(p);assertEquals(CandlePatternEngine.Status.LOCATION_CONFIRMED,p.status);assertEquals("DEMAND M15",p.location);
    }
    @Test public void followingCloseConfirmsOrInvalidates(){
        List<Candle> confirm=make(new double[][]{{105,106,99,100},{99,108,98,107},{107,110,106,109}});
        CandlePatternEngine.Pattern p=find(new CandlePatternEngine().detect(snapshot(confirm),null,NOW),"Bullish Engulfing");
        assertNotNull(p);assertEquals(CandlePatternEngine.Status.ENTRY_CONFIRMED,p.status);
        List<Candle> invalid=make(new double[][]{{105,106,99,100},{99,108,98,107},{107,108,96,97}});
        CandlePatternEngine.Pattern q=find(new CandlePatternEngine().detect(snapshot(invalid),null,NOW),"Bullish Engulfing");
        assertNotNull(q);assertEquals(CandlePatternEngine.Status.INVALIDATED,q.status);
    }
    @Test public void runningAndUnavailableCandlesAreNotUsed(){
        List<Candle> bars=make(new double[][]{{105,106,99,100},{99,108,98,107}});
        bars.add(new Candle("XAUUSD",CandleTimeframe.M5,bars.get(1).openTimeMs+300_000L,107,111,106,110,0,0,true,"BiQuote OHLC REST",NOW));
        assertNotNull(find(new CandlePatternEngine().detect(snapshot(bars),null,NOW),"Bullish Engulfing"));
        CandleEngine empty=new CandleEngine(CandleTimeframe.M5);
        assertTrue(new CandlePatternEngine().detect(empty.snapshot(NOW),null,NOW).isEmpty());
    }
    @Test public void malformedOhlcIsRejected(){
        List<Candle> bars=make(new double[][]{{105,106,99,100},{99,108,98,107}});
        Candle c=bars.get(1);bars.set(1,new Candle("XAUUSD",CandleTimeframe.M5,c.openTimeMs,99,97,98,107,0,0,false,"BiQuote OHLC REST",NOW));
        assertTrue(new CandlePatternEngine().detect(snapshot(bars),null,NOW).isEmpty());
    }
    @Test public void atrWarmupDoesNotBorrowFutureBars(){
        double[][] v=flat15();
        v[7]=new double[]{100,100.05,98,100};
        List<Candle> bars=make(v);
        long early=bars.get(7).closeTimeMs();
        boolean observed=false;
        for(CandlePatternEngine.Pattern p:new CandlePatternEngine().detect(snapshot(bars),null,NOW)){
            if(p.timestampMs==early){
                observed=true;
                assertEquals(0d,p.atrRelative,0d);
                assertNotEquals("Hammer",p.name);
                assertNotEquals("Bullish Pin Bar",p.name);
            }
        }
        assertTrue(observed);
    }
    @Test public void lowerTimeframesNeverPublishPatterns(){
        for(CandleTimeframe tf:new CandleTimeframe[]{CandleTimeframe.M1,CandleTimeframe.M2,CandleTimeframe.M3}){
            long end=Math.floorDiv(NOW,tf.durationMs)*tf.durationMs;
            List<Candle> bars=new ArrayList<>();
            bars.add(new Candle("XAUUSD",tf,end-2*tf.durationMs,105,106,99,100,0,0,false,"BiQuote OHLC REST",NOW));
            bars.add(new Candle("XAUUSD",tf,end-tf.durationMs,99,108,98,107,0,0,false,"BiQuote OHLC REST",NOW));
            CandleEngine e=new CandleEngine(tf);
            if(tf.nativeSupported)e.replaceFromServer(bars,NOW,"UNIT TEST");
            else e.replaceAggregated(bars,NOW,"UNIT TEST");
            assertEquals(2,e.snapshot(NOW).closed.size());
            assertFalse(CandlePatternEngine.supportsTimeframe(tf));
            assertTrue(new CandlePatternEngine().detect(e.snapshot(NOW),null,NOW).isEmpty());
        }
    }
}
