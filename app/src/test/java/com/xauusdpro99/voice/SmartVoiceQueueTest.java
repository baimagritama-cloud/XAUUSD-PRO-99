package com.xauusdpro99.voice;

import org.junit.Test;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.Assert.*;
import static com.xauusdpro99.voice.SmartVoiceQueue.Lane.*;

/** Deterministic tests of the same queue selection and pending-start guard invoked by VoiceEngine. */
public class SmartVoiceQueueTest {
    private static final class Request implements SmartVoiceQueue.Entry {
        final String label;
        final SmartVoiceQueue.Lane lane;
        final int directionalPriority;
        Request(String label,SmartVoiceQueue.Lane lane,int directionalPriority){this.label=label;this.lane=lane;this.directionalPriority=directionalPriority;}
        public SmartVoiceQueue.Lane lane(){return lane;}
        public boolean directional(){return directionalPriority>=0;}
    }
    private static Request r(String label,SmartVoiceQueue.Lane lane){return new Request(label,lane,-1);}
    private static List<String> drain(Request... input){
        List<Request> pending=new ArrayList<>(Arrays.asList(input));List<String> result=new ArrayList<>();
        while(!pending.isEmpty()){
            Request next=SmartVoiceQueue.pick(pending,(a,b)->a.directionalPriority>b.directionalPriority);
            assertNotNull(next);assertTrue(pending.remove(next));result.add(next.label);
        }
        return result;
    }
    @Test public void actualAlertsKeepDirectionalPriorityAndNonGroupedBarriers(){
        // A pending prediction may not overtake any actual alert, trade alert, news or manual request.
        assertEquals(Arrays.asList("M5 monitor","H4 monitor","BUY","M15 monitor","NEWS","M3 forecast","M1 forecast"),
            drain(r("M1 forecast",OTHER_FORECAST),new Request("H4 monitor",STANDARD,1),r("M3 forecast",SCALP),
                new Request("M5 monitor",STANDARD,2),r("BUY",STANDARD),new Request("M15 monitor",STANDARD,2),r("NEWS",STANDARD)));
    }
    @Test public void scalpValidPathsAndDirectionsAheadOfPendingStatusM1D1(){
        assertEquals(Arrays.asList("M5 path","M3 directional","M15 path","M15 status","D1","M1"),
            drain(r("D1",OTHER_FORECAST),r("M15 status",SCALP_STATUS),r("M1",OTHER_FORECAST),
                r("M5 path",SCALP),r("M3 directional",SCALP),r("M15 path",SCALP)));
        assertTrue(SmartVoiceQueue.scalpFrame("M3"));assertTrue(SmartVoiceQueue.scalpFrame("M5"));assertTrue(SmartVoiceQueue.scalpFrame("M15"));
        for(String other:Arrays.asList("M1","M2","M30","H1","H4","H8","H12","D1","W1"))assertFalse(SmartVoiceQueue.scalpFrame(other));
    }
    @Test public void zoneVoiceRemainsFifoBarrierNotMergedOrStarvedByScalp(){
        assertEquals(Arrays.asList("M1","zone","M3","D1","zone next","M15"),
            drain(r("M1",OTHER_FORECAST),r("zone",AUXILIARY),r("D1",OTHER_FORECAST),r("M3",SCALP),
                r("zone next",AUXILIARY),r("M15",SCALP)));
        assertNull(SmartVoiceQueue.pick(Collections.<Request>emptyList(),(a,b)->false));
    }
    @Test public void technicalQueueAgeBoundariesAndStatusUsesOwnFreshness(){
        assertTrue(SmartVoiceQueue.queueAgeValid(true,1000,1000));
        assertTrue(SmartVoiceQueue.queueAgeValid(true,1000,16000));
        assertFalse(SmartVoiceQueue.queueAgeValid(true,1000,16001));
        assertFalse(SmartVoiceQueue.queueAgeValid(true,1000,999));
        assertTrue(SmartVoiceQueue.queueAgeValid(false,1000,30001));
    }
    private static SmartVoiceQueue.ForecastStamp stamp(long epoch,long open,long close,String model,double price){
        return new SmartVoiceQueue.ForecastStamp(epoch,open,close,model,price);
    }
    @Test public void mergingRequiresProvenSameOriginOpeningModelAndExactTarget(){
        SmartVoiceQueue.ForecastStamp first=stamp(8,900000,1080000,"rule",2652.123);
        assertTrue(first.compatible(stamp(8,900000,1200000,"rule",2652.123)));
        assertFalse(first.compatible(stamp(8,900000,1200000,"rule",2652.124))); // same UI rounding, different actual target
        assertFalse(first.compatible(stamp(9,900000,1200000,"rule",2652.123)));
        assertFalse(first.compatible(stamp(8,900001,1200000,"rule",2652.123)));
        assertFalse(first.compatible(stamp(8,900000,900000,"rule",2652.123)));
        assertFalse(first.compatible(stamp(8,900000,1200000,"other",2652.123)));
        assertFalse(first.compatible(stamp(8,900000,1200000,"rule",Double.NaN)));
        assertFalse(stamp(-1L,900000,1080000,"rule",2652.123).compatible(stamp(-1L,900000,1200000,"rule",2652.123)));
        assertFalse(first.compatible(null));
    }
    @Test public void actualStartFailsWhenAnyOfFrozenGroupMembersExpires(){
        AtomicBoolean m3=new AtomicBoolean(true),m5=new AtomicBoolean(true);
        SmartVoiceQueue.PendingStart group=new SmartVoiceQueue.PendingStart(Arrays.asList(m3::get,m5::get));
        assertTrue(group.waiting());assertFalse(group.cancelIfInvalid());
        m3.set(false);
        assertFalse(group.begin());assertTrue(group.cancelled());assertFalse(group.started());
        m3.set(true);assertFalse(group.begin()); // no revival after reconnect or a later valid price
    }
    @Test public void m1PreviewCannotBeginAfterItsDeadlineDespiteAcceptedTts(){
        long minute=120000L;
        AtomicLong wall=new AtomicLong(minute-1);
        M1ForecastVoiceMessage m1=new M1ForecastVoiceMessage(minute,true,"bullish",2652d);
        SmartVoiceQueue.PendingStart guard=new SmartVoiceQueue.PendingStart(Collections.singletonList(()->m1.fresh(wall.get())));
        assertFalse(guard.cancelIfInvalid());wall.set(minute);
        assertTrue(guard.cancelIfInvalid());assertFalse(guard.begin());assertTrue(guard.cancelled());
    }
    @Test public void liveSessionOrSettingsInvalidationCancelsD1PendingStartOnly(){
        AtomicBoolean liveSession=new AtomicBoolean(true),predictionSetting=new AtomicBoolean(true),zoneSetting=new AtomicBoolean(true);
        SmartVoiceQueue.PendingStart d1=new SmartVoiceQueue.PendingStart(Arrays.asList(liveSession::get,predictionSetting::get));
        assertFalse(d1.cancelIfInvalid());predictionSetting.set(false);
        assertTrue(d1.cancelIfInvalid());assertFalse(d1.begin());assertTrue(zoneSetting.get());
        predictionSetting.set(true);
        SmartVoiceQueue.PendingStart oldSession=new SmartVoiceQueue.PendingStart(Arrays.asList(liveSession::get,predictionSetting::get));
        liveSession.set(false);assertFalse(oldSession.begin());assertTrue(oldSession.cancelled());
    }
    @Test public void onceActualStartIsValidDoNotPreemptAndRejectDuplicateCallback(){
        AtomicBoolean fresh=new AtomicBoolean(true);
        SmartVoiceQueue.PendingStart guard=new SmartVoiceQueue.PendingStart(Collections.singletonList(fresh::get));
        assertTrue(guard.begin());assertTrue(guard.started());assertFalse(guard.waiting());
        fresh.set(false);assertFalse(guard.cancelIfInvalid());assertFalse(guard.begin());assertFalse(guard.cancelled());
    }
    @Test public void missingOrThrowingFreshnessCannotProduceExposure(){
        SmartVoiceQueue.PendingStart empty=new SmartVoiceQueue.PendingStart(Collections.emptyList());
        assertFalse(empty.begin());assertTrue(empty.cancelled());
        SmartVoiceQueue.PendingStart broken=new SmartVoiceQueue.PendingStart(Collections.singletonList(()->{throw new IllegalStateException("fixture");}));
        assertTrue(broken.cancelIfInvalid());assertFalse(broken.begin());
    }
    @Test public void callbackAndWatchdogCancellationRaceCannotReviveInvalidForecast() throws Exception {
        SmartVoiceQueue.PendingStart guard=new SmartVoiceQueue.PendingStart(Collections.singletonList(()->false));
        CountDownLatch barrier=new CountDownLatch(1);AtomicBoolean started=new AtomicBoolean(false);
        Thread callback=new Thread(()->{try{barrier.await();started.set(guard.begin());}catch(InterruptedException e){Thread.currentThread().interrupt();}});
        Thread watchdog=new Thread(()->{try{barrier.await();guard.cancelIfInvalid();}catch(InterruptedException e){Thread.currentThread().interrupt();}});
        callback.start();watchdog.start();barrier.countDown();callback.join();watchdog.join();
        assertFalse(started.get());assertTrue(guard.cancelled());
    }
}
