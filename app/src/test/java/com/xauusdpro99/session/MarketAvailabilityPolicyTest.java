package com.xauusdpro99.session;
import java.time.Instant;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.xauusdpro99.session.MarketAvailabilityPolicy.*;
public class MarketAvailabilityPolicyTest {
    private final Instant now=Instant.parse("2026-11-29T06:00:00Z");
    @Test public void distinguishesStates(){
        assertEquals(State.OPEN,classify(true,"open",false,5.0,now,now));
        assertEquals(State.CLOSED,classify(true,"closed",true,900.0,now,now));
        assertEquals(State.STALE,classify(true,"open",true,5.0,now,now));
        assertEquals(State.CONNECTION_ERROR,classify(false,"closed",true,900.0,now,now));
        assertEquals(State.UNKNOWN,classify(true,"other",false,5.0,now,now));
    }
    @Test public void rejectsInvalidOrExpiredObservations(){
        assertEquals(State.UNKNOWN,classify(true,"closed",true,900.0,now.minusSeconds(91),now));
        assertEquals(State.UNKNOWN,classify(true,"open",false,5.0,now.plusSeconds(1),now));
        assertEquals(State.UNKNOWN,classify(true,"open",false,Double.NaN,now,now));
        assertEquals(State.UNKNOWN,classify(true,"open",null,5.0,now,now));
        assertEquals(State.STALE,classify(true,"open",false,100.0,now.minusSeconds(21),now));
    }
    @Test public void neverInfersScheduleFromQuote(){
        for(State s:State.values()) assertFalse(permitsVerifiedSessionAlert(s,false));
        assertTrue(permitsVerifiedSessionAlert(State.OPEN,true));
        assertFalse(permitsVerifiedSessionAlert(State.CLOSED,true));
    }
}
