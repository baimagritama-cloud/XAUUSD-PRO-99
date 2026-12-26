package com.xauusdpro99.data.candle;

import org.junit.Test;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.Assert.*;

public class IndependentTimeframeSyncTest {
    /** Controlled network fixture only: production still fetches actual BiQuote bars. */
    private static List<Candle> fixture(CandleTimeframe tf) {
        long now=System.currentTimeMillis();
        long end=Math.floorDiv(now,tf.durationMs)*tf.durationMs;
        List<Candle> bars=new ArrayList<>();
        for(int n=12;n>0;n--)
            bars.add(new Candle("XAUUSD",tf,end-n*tf.durationMs,2000,2001,1999,2000,
                1,1,false,"BiQuote OHLC REST",now));
        return bars;
    }

    @Test public void laterMinutePublishesFastTwiceWhileHigherNativeRequestBlocked() throws Exception {
        CountDownLatch slowBlocked=new CountDownLatch(1), release=new CountDownLatch(1);
        CountDownLatch firstFast=new CountDownLatch(1), secondFast=new CountDownLatch(1), full=new CountDownLatch(1);
        AtomicInteger fastCount=new AtomicInteger(), fullCount=new AtomicInteger();
        List<Integer> m1Limits=Collections.synchronizedList(new ArrayList<>());
        AtomicReference<Map<CandleTimeframe,CandleEngine.Snapshot>> first=new AtomicReference<>(), second=new AtomicReference<>(), completed=new AtomicReference<>();
        MultiTimeframeEngine engine=new MultiTimeframeEngine(null,new MultiTimeframeEngine.Listener(){
            public void onLog(String message){}
            public void onFastUpdated(Map<CandleTimeframe,CandleEngine.Snapshot> data){
                int count=fastCount.incrementAndGet();
                if(count==1){first.set(data);firstFast.countDown();}
                if(count==2){second.set(data);secondFast.countDown();}
            }
            public void onUpdated(Map<CandleTimeframe,CandleEngine.Snapshot> data){
                completed.set(data);fullCount.incrementAndGet();full.countDown();
            }
        },(tf,limit)->{
            if(tf==CandleTimeframe.M1)m1Limits.add(limit);
            if(tf==CandleTimeframe.H1){slowBlocked.countDown();if(!release.await(10,TimeUnit.SECONDS))throw new IllegalStateException("fixture timeout");}
            return fixture(tf);
        },(line,success)->{});
        try {
            engine.onLiveQuote(60_000L);
            assertTrue(slowBlocked.await(3,TimeUnit.SECONDS));
            assertTrue(firstFast.await(3,TimeUnit.SECONDS));
            assertEquals(0,fullCount.get());
            assertEquals(12,first.get().size());
            for(CandleTimeframe tf:new CandleTimeframe[]{CandleTimeframe.M1,CandleTimeframe.M2,CandleTimeframe.M3,CandleTimeframe.M5,CandleTimeframe.M15})
                assertFalse(tf.name(),first.get().get(tf).closed.isEmpty());
            assertEquals(CandleEngine.SourceStatus.UNAVAILABLE,first.get().get(CandleTimeframe.H1).sourceStatus);
            // A callback may still be unwinding. Do not consume a minute while pending.
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
            while(secondFast.getCount()>0 && System.nanoTime()<deadline){
                engine.onLiveQuote(120_000L);
                secondFast.await(20,TimeUnit.MILLISECONDS);
            }
            assertEquals("second minute did not wait for H1",0,secondFast.getCount());
            assertNotSame(first.get(),second.get());
            assertEquals(0,fullCount.get());
            assertEquals(2,m1Limits.size());
            assertEquals(CandleEngine.REQUEST_LIMIT,m1Limits.get(0).intValue());
            assertTrue("validated cache permits smaller incremental recovery window",m1Limits.get(1)<CandleEngine.REQUEST_LIMIT);
            try { second.get().clear(); fail("mutable publication"); } catch(UnsupportedOperationException expected){}
            release.countDown();
            assertTrue(full.await(3,TimeUnit.SECONDS));
            assertEquals(1,fullCount.get());
            assertEquals(12,completed.get().size());
            assertFalse(completed.get().get(CandleTimeframe.H1).closed.isEmpty());
        } finally {release.countDown();engine.close();}
    }

    @Test public void higherContextRequiresActualLatestClosedH1AndH4() {
        long now=14_400_000L*1000+2*60_000L;
        EnumMap<CandleTimeframe,CandleEngine.Snapshot> map=new EnumMap<>(CandleTimeframe.class);
        for(CandleTimeframe tf:new CandleTimeframe[]{CandleTimeframe.H1,CandleTimeframe.H4}){
            CandleEngine engine=new CandleEngine(tf);
            long closedBoundary=Math.floorDiv(now,tf.durationMs)*tf.durationMs;
            Candle closed=new Candle("XAUUSD",tf,closedBoundary-tf.durationMs,2000,2001,1999,2000,1,1,false,"BiQuote OHLC REST",now);
            engine.replaceFromServer(Collections.singletonList(closed),now,"BiQuote");
            map.put(tf,engine.snapshot(now));
        }
        assertTrue(MultiTimeframeEngine.fastHigherContextReady(map,now));
        assertFalse("new H1 bucket needs observed close",MultiTimeframeEngine.fastHigherContextReady(map,now+CandleTimeframe.H1.durationMs));
        CandleEngine missing=new CandleEngine(CandleTimeframe.H4);
        map.put(CandleTimeframe.H4,missing.snapshot(now));
        assertFalse(MultiTimeframeEngine.fastHigherContextReady(map,now));
    }

    @Test public void failedFastNativeRemainsUnavailableAndManualCompletesOnlyAfterFull() throws Exception {
        CountDownLatch fast=new CountDownLatch(1), slowBlocked=new CountDownLatch(1), release=new CountDownLatch(1), complete=new CountDownLatch(1);
        AtomicReference<Map<CandleTimeframe,CandleEngine.Snapshot>> early=new AtomicReference<>();
        AtomicReference<String> result=new AtomicReference<>();
        MultiTimeframeEngine engine=new MultiTimeframeEngine(null,new MultiTimeframeEngine.Listener(){
            public void onLog(String message){}
            public void onFastUpdated(Map<CandleTimeframe,CandleEngine.Snapshot> data){early.set(data);fast.countDown();}
            public void onUpdated(Map<CandleTimeframe,CandleEngine.Snapshot> data){}
        },(tf,limit)->{
            if(tf==CandleTimeframe.M5)throw new IllegalStateException("controlled failure");
            if(tf==CandleTimeframe.D1){slowBlocked.countDown();release.await(10,TimeUnit.SECONDS);}
            return fixture(tf);
        },(line,success)->{});
        try {
            engine.refreshAll(outcome->{result.set(outcome);complete.countDown();});
            assertTrue(slowBlocked.await(3,TimeUnit.SECONDS));
            assertTrue(fast.await(3,TimeUnit.SECONDS));
            assertEquals(CandleEngine.SourceStatus.UNAVAILABLE,early.get().get(CandleTimeframe.M5).sourceStatus);
            assertTrue(early.get().get(CandleTimeframe.M5).closed.isEmpty());
            assertEquals(1,complete.getCount());
            release.countDown();
            assertTrue(complete.await(3,TimeUnit.SECONDS));
            assertEquals("responses=6;nonempty=6;failures=1",result.get());
        } finally {release.countDown();engine.close();}
    }
}
