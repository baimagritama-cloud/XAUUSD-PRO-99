package com.xauusdpro99.data.indicator;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.alert.MarketAlertEngine;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class HeaderDirectionalPressureTest {
    @Test public void normalizedDirectionalMovement(){
        HeaderDirectionalPressure.Reading r=HeaderDirectionalPressure.fromDi(28d,12d);
        assertTrue(r.available());assertEquals(70,r.buy);assertEquals(30,r.sell);
        r=HeaderDirectionalPressure.fromDi(7d,7d);assertEquals(50,r.buy);assertEquals(50,r.sell);
        r=HeaderDirectionalPressure.fromDi(1d,2d);assertEquals(33,r.buy);assertEquals(67,r.sell);
        r=HeaderDirectionalPressure.fromDi(0d,10d);assertEquals(0,r.buy);assertEquals(100,r.sell);
    }
    @Test public void usesOnlyMatchingFreshClosedIndicator(){
        long cutoff=1798729200000L,now=cutoff+1000;CandleTimeframe tf=CandleTimeframe.M5;
        List<Candle> bars=new ArrayList<>();
        for(int i=0;i<60;i++){
            double p=100+i;
            bars.add(new Candle("XAUUSD",tf,cutoff-(60-i)*tf.durationMs,p,p+1.5,p-.5,p+1,0,0,false,"BiQuote OHLC REST",now));
        }
        CandleEngine engine=new CandleEngine(tf);engine.replaceFromServer(bars,now,"BiQuote OHLC REST");
        CandleEngine.Snapshot snap=engine.snapshot(now);
        IndicatorEngine.Result ind=new IndicatorEngine().calculate(snap,null,now);
        MarketAlertEngine.Input in=new MarketAlertEngine.Input(Collections.singletonMap(tf,snap),Collections.singletonMap(tf,ind),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyList(),now);
        HeaderDirectionalPressure.Reading r=HeaderDirectionalPressure.read(in,tf,now,true);
        assertTrue(r.available());assertEquals(100,r.buy);assertEquals(0,r.sell);
        assertFalse(HeaderDirectionalPressure.read(in,CandleTimeframe.M15,now,true).available());
        assertFalse(HeaderDirectionalPressure.read(in,tf,now,false).available());
        assertFalse(HeaderDirectionalPressure.read(in,tf,now+tf.durationMs+1,true).available());
    }
    @Test public void weightedAggregateUsesAllTwelveTimeframes(){
        EnumMap<CandleTimeframe,HeaderDirectionalPressure.Reading> all=new EnumMap<>(CandleTimeframe.class);
        for(CandleTimeframe tf:CandleTimeframe.values()){
            int buy=(tf==CandleTimeframe.W1||tf==CandleTimeframe.D1||tf==CandleTimeframe.H4)?100:
                    (tf==CandleTimeframe.H12||tf==CandleTimeframe.H8||tf==CandleTimeframe.H1||
                     tf==CandleTimeframe.M30||tf==CandleTimeframe.M15)?50:0;
            all.put(tf,new HeaderDirectionalPressure.Reading(buy,100-buy));
        }
        HeaderDirectionalPressure.Reading r=HeaderDirectionalPressure.combine(all);
        assertTrue(r.available());assertEquals(61,r.buy);assertEquals(39,r.sell);
        all.remove(CandleTimeframe.M1);
        assertFalse("Partial timeframe coverage must not be presented as a 12-TF total",
                HeaderDirectionalPressure.combine(all).available());
    }
    @Test public void missingFlatInvalidOrUntrustedDataNeverInventPercent(){
        for(Double[] p:new Double[][]{{null,1d},{1d,null},{0d,0d},{-1d,1d},{101d,2d},{Double.NaN,1d},{1d,Double.POSITIVE_INFINITY}})
            assertFalse(HeaderDirectionalPressure.fromDi(p[0],p[1]).available());
        assertFalse(HeaderDirectionalPressure.read(null,CandleTimeframe.M5,1000,true).available());
        assertFalse(HeaderDirectionalPressure.read(null,CandleTimeframe.M5,1000,false).available());
    }
}
