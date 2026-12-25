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
    @Test public void boundedNearestSelectionMatchesOriginalStableFullSort(){
        Random random=new Random(713L);
        for(int run=0;run<100;run++){
            double[] distance=new double[run==0?2400:50+random.nextInt(2351)];
            List<Integer> full=new ArrayList<>();
            for(int j=0;j<distance.length;j++){
                distance[j]=run==0?1.0:random.nextInt(12)*0.25; // many exact ties
                full.add(j);
            }
            full.sort(Comparator.comparingDouble(j->distance[j])); // original stable distance-only sort
            Comparator<Integer> rank=(a,b)->compareNeighbor(distance[a],a,distance[b],b);
            PriorityQueue<Integer> best=new PriorityQueue<>(32,rank.reversed());
            for(int j=0;j<distance.length;j++)retainNearest(best,j,rank);
            List<Integer> bounded=new ArrayList<>(best);bounded.sort(rank);
            assertEquals(full.subList(0,32),bounded);
        }
    }
    @Test public void boundedNativeHistoryUsesOlderSQLiteNotCacheAsLiveOrigin(){
        long now=BASE+600*HOUR+1000,session=now-Math.floorMod(now,24*HOUR);
        List<Candle> rest=bars(600,now,"BiQuote OHLC REST").subList(300,600);
        List<Candle> sqlite=new ArrayList<>(bars(600,now,"BiQuote OHLC SQLite"));
        sqlite.addAll(bars(601,now+HOUR,"BiQuote OHLC SQLite").subList(600,601));
        sqlite.addAll(bars(300,now,"candidate"));
        List<Candle> merged=extendNativeHistory(rest,sqlite,now);
        assertEquals(600,merged.size());
        assertEquals("BiQuote OHLC SQLite",merged.get(0).source);
        assertEquals("BiQuote OHLC REST",merged.get(300).source);
        assertEquals("BiQuote OHLC REST",merged.get(599).source);
        assertEquals(now,merged.get(0).receivedAtMs);
        assertEquals(24,build(merged,session,now).size());
        assertTrue(extendNativeHistory(Collections.emptyList(),sqlite,now).isEmpty());
        for(Row row:build(bars(600,now,"BiQuote OHLC SQLite"),session,now))assertFalse(row.valid());
        List<Candle> futureReceipt=bars(300,now+1,"BiQuote OHLC SQLite");
        assertEquals(300,extendNativeHistory(rest,futureReceipt,now).size());
    }
    @Test public void observedOpeningCanForecastAcrossUtcMidnightWithoutDeclaringOfficialClose(){
        long midnight=BASE-Math.floorMod(BASE,24*HOUR)+24*HOUR;
        long opening=midnight-HOUR+1000;
        D1SessionObservation observer=new D1SessionObservation();
        observer.tick("closed",false,opening-1000,opening-1000L,opening-1000);
        observer.tick("open",true,opening,opening,opening);
        D1SessionObservation.Snapshot observation=observer.snapshot(opening);
        assertTrue(observation.observedOpening());
        long start=observation.conditionalWindow(midnight-24*HOUR,HOUR,opening);
        assertEquals(midnight-HOUR,start);
        List<Row> slots=build(Collections.emptyList(),start,opening);
        assertEquals(24,slots.size());assertEquals(midnight,slots.get(1).start);
        assertTrue(slots.get(1).start>opening);
        assertFalse(slots.get(1).valid()); // no valid fresh H1 evidence cannot fabricate forecast
        assertFalse(observation.sameLiveSession(observer.snapshot(opening+16000)));
    }
    @Test public void windowOnlyBeforeSlot(){
        long start=BASE+HOUR;
        assertFalse(D1HourlyForecastMonitor.reminderWindow(start,start-15*60_000L-1));
        assertTrue(D1HourlyForecastMonitor.reminderWindow(start,start-15*60_000L));
        assertTrue(D1HourlyForecastMonitor.reminderWindow(start,start-1));
        assertFalse(D1HourlyForecastMonitor.reminderWindow(start,start));
    }
}
