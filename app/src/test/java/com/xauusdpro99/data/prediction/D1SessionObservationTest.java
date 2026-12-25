package com.xauusdpro99.data.prediction;

import org.junit.Test;
import static org.junit.Assert.*;

public class D1SessionObservationTest {
    private static final long HOUR=3_600_000L;
    private static final long BUCKET=1_762_128_000_000L/ (24*HOUR)*(24*HOUR);
    private void tick(D1SessionObservation s,String state,boolean live,long at,Long source){s.tick(state,live,at,source,at);}
    @Test public void shiftedObservedOpeningNotDailyBoundary(){
        D1SessionObservation s=new D1SessionObservation();
        long open=BUCKET+3*HOUR+20_000L;
        tick(s,"closed",false,open-20_000L,open-2*HOUR);
        tick(s,"open",true,open,open-1000);
        D1SessionObservation.Snapshot o=s.snapshot(open);
        assertTrue(o.live);assertTrue(o.observedOpening());
        assertEquals(open-1000,o.source);assertEquals(open-20_000L,o.lower);
        assertEquals(BUCKET+3*HOUR,o.firstSlot(BUCKET,HOUR));
        long version=o.version;
        tick(s,"open",true,open+1000,open+1000);
        assertEquals(version,s.snapshot(open+1000).version);
        assertEquals(o.source,s.snapshot(open+1000).source);
    }
    @Test public void missingQuoteRecoveryHasOnlyConditionalUtcWindow(){
        D1SessionObservation s=new D1SessionObservation();
        long now=BUCKET+23*HOUR+1000;
        tick(s,null,false,now-1000,null); // missing provider quote is not CLOSED
        tick(s,"open",true,now,now);
        D1SessionObservation.Snapshot resumed=s.snapshot(now);
        assertTrue(resumed.live);assertFalse(resumed.observedOpening());
        assertEquals(BUCKET,resumed.conditionalWindow(BUCKET,HOUR,now));
    }
    @Test public void startupReconnectAndLongHolidayGapDoNotInventOpening(){
        D1SessionObservation s=new D1SessionObservation();long t=BUCKET+HOUR;
        tick(s,"open",true,t,t);
        assertFalse(s.snapshot(t).observedOpening());
        tick(s,"closed",false,t+1000,t);
        assertFalse(s.snapshot(t+1000).live);
        long next=t+48*HOUR;
        tick(s,"open",true,next,next);
        assertFalse(s.snapshot(next).observedOpening());
        tick(s,"closed",false,next+1000,next);
        s.disconnect();tick(s,"open",true,next+2000,next+2000);
        assertFalse(s.snapshot(next+2000).observedOpening());
    }
    @Test public void staleMissingReplayAndAmbiguousStatusNeverIdentifyOpening(){
        D1SessionObservation s=new D1SessionObservation();long t=BUCKET+HOUR;
        tick(s,"closed",false,t,t-100000);
        tick(s,"open",false,t+1000,t-20000);
        tick(s,"open",true,t+2000,t+2000);
        assertFalse(s.snapshot(t+2000).observedOpening());
        tick(s,"closed",false,t+3000,t+2000);
        tick(s,"open",true,t+4000,null);
        assertFalse(s.snapshot(t+4000).observedOpening());
        tick(s,"closed",false,t+3000,t+3000); // replay ignored
        assertTrue(s.snapshot(t+4000).live);
        tick(s,"closed",false,t+5000,t+4000);
        tick(s,null,true,t+6000,t+6000);
        assertFalse(s.snapshot(t+6000).observedOpening());
        assertFalse(s.snapshot(t+22000).live);
    }
    @Test public void interruptedSessionTerminatesOldPlanAndObservesNewOpen(){
        D1SessionObservation s=new D1SessionObservation();long t=BUCKET+HOUR;
        tick(s,"closed",false,t,t-100000);tick(s,"open",true,t+2000,t+2000);
        long old=s.snapshot(t+2000).version;
        tick(s,"closed",false,t+3000,t+2000);
        assertFalse(s.snapshot(t+3000).live);
        assertNotEquals(old,s.snapshot(t+3000).version);
        tick(s,"open",true,t+4000,t+4000);
        assertEquals(t+4000,s.snapshot(t+4000).source);
        assertTrue(s.snapshot(t+4000).observedOpening());
        assertNotEquals(old,s.snapshot(t+4000).version);
    }
    @Test public void staleLiveGapCannotReviveOldSessionOrQueuedSpeech(){
        D1SessionObservation s=new D1SessionObservation();long t=BUCKET+HOUR;
        tick(s,"closed",false,t,t-100000);
        tick(s,"open",true,t+2000,t+2000);
        D1SessionObservation.Snapshot prior=s.snapshot(t+2000);
        assertTrue(prior.observedOpening());
        tick(s,"open",true,t+3000,t+3000);
        assertTrue(s.snapshot(t+3000).sameLiveSession(prior));
        assertFalse(s.snapshot(t+19000).sameLiveSession(prior));
        tick(s,"open",true,t+20000,t+20000);
        assertTrue(s.snapshot(t+20000).live);
        assertFalse(s.snapshot(t+20000).observedOpening());
        assertFalse(s.snapshot(t+20000).sameLiveSession(prior));
        D1SessionObservation.Snapshot resumed=s.snapshot(t+20000);
        tick(s,"closed",false,t+21000,t+20000);
        tick(s,"open",true,t+22000,t+22000);
        assertTrue(s.snapshot(t+22000).observedOpening());
        assertFalse(s.snapshot(t+22000).sameLiveSession(resumed));
        assertFalse(s.snapshot(t+22000).sameLiveSession(prior));
    }
}
