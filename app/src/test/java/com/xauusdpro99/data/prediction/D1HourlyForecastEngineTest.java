package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.prediction.D1HourlyForecastEngine.*;

public class D1HourlyForecastEngineTest {
    private static final long BASE=1_762_128_000_000L/ HOUR*HOUR;
    private static List<Candle> bars(int size,long received,String source){
        ArrayList<Candle> b=new ArrayList<>();
        double p=3600;
        for(int i=0;i<size;i++){
            double change=i%3==0?-4:2,close=p+change;
            b.add(new Candle("XAUUSD",CandleTimeframe.H1,BASE+i*HOUR,p,Math.max(p,close)+.5,Math.min(p,close)-.5,close,1,1,false,source,received));
            p=close;
        }
        return b;
    }
    @Test public void providerSessionSlotsAndDistinctColors(){
        long now=BASE+300*HOUR+1000,session=now-Math.floorMod(now,24*HOUR);
        List<Row> r=build(bars(300,now,"BiQuote OHLC REST"),session,now);
        assertEquals(24,r.size());assertEquals(session,r.get(0).start);assertEquals(session+24*HOUR,r.get(23).end);
        Set<Integer> colors=new HashSet<>();for(Row x:r){colors.add(color(x.start));if(x.start<=now)assertFalse(x.valid());}
        assertEquals(24,colors.size());
        assertEquals("07:00",time(session));
    }
    @Test public void unknownHistoryAndDelayedH1WithholdEveryForecast(){
        long now=BASE+300*HOUR+1000,session=now-Math.floorMod(now,24*HOUR);
        for(List<Candle> bad:Arrays.asList(bars(300,now,"untrusted"),bars(299,now,"BiQuote OHLC REST"),bars(20,now,"BiQuote OHLC REST"))){
            List<Row> rows=build(bad,session,now);for(Row r:rows)assertFalse(r.valid());
        }
    }
    @Test public void causalFutureBarsExcludedAndEmpiricalThresholdsPreserved(){
        long now=BASE+300*HOUR+1000,session=now-Math.floorMod(now,24*HOUR);
        List<Candle> base=bars(300,now,"BiQuote OHLC REST"),extended=new ArrayList<>(base);
        extended.addAll(bars(320,now+20*HOUR,"BiQuote OHLC REST").subList(300,320));
        List<Row> a=build(base,session,now),b=build(extended,session,now);
        assertEquals(a.size(),b.size());int valid=0;
        for(int j=0;j<a.size();j++){
            Row x=a.get(j),y=b.get(j);assertEquals(x.line(),y.line());
            if(x.valid()){
                valid++;
                assertTrue(x.start>now);assertTrue(x.validationCount>=MIN_VALIDATION);assertTrue(x.analogs>=MIN_ANALOGS);
                assertTrue(x.validationHit>x.baselineHit);assertTrue(x.mae<=x.baselineMae);
                assertTrue(x.analogSupport>=.60);assertTrue(x.lower<=x.target&&x.target<=x.upper);
                assertTrue(Arrays.asList("RENDAH","SEDANG","TINGGI").contains(x.volatility));
                assertTrue(x.speech().contains("volatilitas"));
            }
        }
        assertTrue("predictable fixture must publish at least one validated estimate",valid>0);
    }
    @Test public void windowOnlyBeforeSlot(){
        long start=BASE+HOUR;
        assertFalse(D1HourlyForecastMonitor.reminderWindow(start,start-15*60_000L-1));
        assertTrue(D1HourlyForecastMonitor.reminderWindow(start,start-15*60_000L));
        assertTrue(D1HourlyForecastMonitor.reminderWindow(start,start-1));
        assertFalse(D1HourlyForecastMonitor.reminderWindow(start,start));
    }
}
