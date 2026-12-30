package com.xauusdpro99.data.prediction;
import com.xauusdpro99.data.candle.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class M5HorizonForecastTest {
    private static final long STEP=300_000L, BASE=1_797_552_000_000L;
    private List<Candle> bars(int n){
        List<Candle> result=new ArrayList<>();
        for(int j=0;j<n;j++){
            double close=3400+j*.5,open=close-.3;
            long t=BASE+j*STEP;
            result.add(new Candle("XAUUSD",CandleTimeframe.M5,t,open,close+.5,open-.5,close,1,1,false,"BiQuote OHLC REST",t+STEP));
        }return result;
    }
    @Test public void horizonUsesEndPriceNotFirstCandleColor(){
        assertEquals(-1,M5HorizonForecast.outcome(100,99));
        assertEquals(1,M5HorizonForecast.outcome(100,102));
        assertEquals(0,M5HorizonForecast.outcome(100,100.001));
        assertEquals(-1,M5HorizonForecast.outcome(100,98));
    }
    @Test public void horizonSamplesAreSeparateAndBounded(){
        List<Candle> b=bars(300);
        for(int h:new int[]{2,3,6}){
            M5HorizonForecast.Reading r=M5HorizonForecast.estimate(b,h,1);
            assertEquals(1,r.direction);assertTrue(r.cases>=20);assertTrue(r.cases<=50);
            assertTrue(r.cases*h<=b.size()-12);
            assertEquals(r.cases,r.hits);assertEquals(0,r.pullbacks);
            assertEquals(b.get(b.size()-1).closeTimeMs()+h*STEP,r.end);
            assertEquals(b.get(b.size()-1).close,r.anchor,0);
        }
    }
    @Test public void probabilitiesDoNotReuseAnotherDirectionOrForce60Percent(){
        List<Candle> b=bars(300);
        M5HorizonForecast.Reading r=M5HorizonForecast.estimate(b,2,-1);
        assertEquals(-1,r.direction);assertEquals(0,r.hits);assertTrue(r.probability().contains("0%"));
        assertEquals(0,M5HorizonForecast.estimate(b,2,0).direction);
        assertEquals(1,M5HorizonForecast.estimate(bars(50),6,1).direction);
        assertTrue(M5HorizonForecast.estimate(bars(50),6,1).probability().contains("sampel kecil")||M5HorizonForecast.estimate(bars(50),6,1).probability().contains("—"));
    }
    @Test public void missingBarsCannotBeTreatedAsContinuous(){
        List<Candle> b=bars(300);b.remove(298);
        assertFalse(M5HorizonForecast.contiguous(b,295,298));
        assertEquals(0,M5HorizonForecast.estimate(b,2,1).cases);
    }
    @Test public void staleAndForeignDataNeverProduceForecast(){
        CandleEngine engine=new CandleEngine(CandleTimeframe.M5);List<Candle>b=bars(300);
        long now=b.get(299).closeTimeMs()+1;
        engine.replaceFromServer(b,now,"BiQuote OHLC REST");
        assertEquals(3,M5HorizonForecast.evaluate(engine.snapshot(now),null,null,now,1).size());
        assertTrue(M5HorizonForecast.evaluate(engine.snapshot(now+STEP),null,null,now+STEP,1).isEmpty());
        assertTrue(M5HorizonForecast.evaluate(null,null,null,now,1).isEmpty());
    }
}
