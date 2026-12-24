package com.xauusdpro99.data.prediction;
import com.xauusdpro99.data.candle.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class CausalForecastCalibrationTest {
    private static List<Candle> fixture(CandleTimeframe tf,int n){
        long origin=1_790_000_000_000L;origin-=Math.floorMod(origin,tf.durationMs);
        List<Candle> out=new ArrayList<>();double price=100;
        for(int i=0;i<n;i++){
            long t=origin+i*tf.durationMs;double close=price+(i%2==0?1:-1);
            out.add(new Candle("XAUUSD",tf,t,price,Math.max(price,close)+.1,Math.min(price,close)-.1,close,1,1,false,"test fixture",t+tf.durationMs));price=close;
        }
        return out;
    }
    @Test public void gateRequiresSampleRateAndPairedBaseline(){
        assertFalse(CausalForecastCalibration.passes(29,29,0));
        assertFalse(CausalForecastCalibration.passes(29,50,0));
        assertFalse(CausalForecastCalibration.passes(40,50,40));
        assertTrue(CausalForecastCalibration.passes(40,50,24));
    }
    @Test public void adaptationCalibratesSeparatelyOnEachFrame(){
        for(CandleTimeframe tf:new CandleTimeframe[]{CandleTimeframe.M1,CandleTimeframe.M3,CandleTimeframe.M5,CandleTimeframe.M15,CandleTimeframe.H1,CandleTimeframe.H4,CandleTimeframe.D1}){
            var b=fixture(tf,260);var r=CausalForecastCalibration.walkForward(b,tf);
            assertTrue(tf.name(),r.qualified);assertEquals(tf.name(),1,r.direction);
            assertTrue(r.cases>=30);assertTrue(r.hits>r.baselineHits);
            assertTrue(r.probability("bullish").startsWith("Prob. 100%"));
        }
    }
    @Test public void currentOutcomeIsNotRequiredAndShortHistoryAbstains(){
        var b=fixture(CandleTimeframe.M1,260);
        assertFalse(CausalForecastCalibration.walkForward(b.subList(0,20),CandleTimeframe.M1).qualified);
        var a=CausalForecastCalibration.walkForward(b.subList(0,245),CandleTimeframe.M1);
        // A replacement beyond the cutoff cannot affect replay of the prefix.
        Candle future=b.get(245);b.set(245,new Candle("XAUUSD",CandleTimeframe.M1,future.openTimeMs,100,103,99,102,1,1,false,"test",future.closeTimeMs()));
        var c=CausalForecastCalibration.walkForward(b.subList(0,245),CandleTimeframe.M1);
        assertEquals(a.direction,c.direction);assertEquals(a.hits,c.hits);assertEquals(a.cases,c.cases);
        assertEquals(a.probability("bullish"),c.probability("bullish"));
        assertEquals("Prob. —",c.probability("MIXED"));
    }
}
