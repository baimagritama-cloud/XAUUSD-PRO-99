package com.xauusdpro99.data.prediction;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.prediction.NewsConfidenceContext.*;
import java.util.Arrays;
import java.util.Collections;

public class NewsConfidenceContextTest {
    static final long NOW=1_800_000_000_000L,MIN=60_000L;
    private static Event e(long delta,Impact impact,boolean cancel,boolean actual){
        return new Event(NOW+delta*MIN,NOW-1,impact,cancel,actual);
    }
    @Test public void preAndPostWindowsAndBoundary(){
        Result a=evaluate(true,NOW-1,Collections.singletonList(e(30,Impact.HIGH,false,false)),NOW);
        assertEquals(Risk.HIGH_CAUTION,a.risk);assertTrue(a.before);assertFalse(a.after);assertFalse(a.actualKnown);
        Result b=evaluate(true,NOW-1,Collections.singletonList(e(-30,Impact.HIGH,false,true)),NOW);
        assertEquals(Risk.HIGH_CAUTION,b.risk);assertFalse(b.before);assertTrue(b.after);assertTrue(b.actualKnown);
        assertEquals(Risk.NO_KNOWN_WINDOW,evaluate(true,NOW-1,Collections.singletonList(e(31,Impact.HIGH,false,false)),NOW).risk);
        assertEquals(Risk.CAUTION,evaluate(true,NOW-1,Collections.singletonList(e(15,Impact.MEDIUM,false,false)),NOW).risk);
        assertEquals(Risk.NO_KNOWN_WINDOW,evaluate(true,NOW-1,Collections.singletonList(e(-16,Impact.MEDIUM,false,false)),NOW).risk);
    }
    @Test public void staleFutureAndUnavailableNeverReportedClear(){
        Event high=e(1,Impact.HIGH,false,false);
        assertEquals(Risk.UNAVAILABLE,evaluate(false,NOW-1,Collections.singletonList(high),NOW).risk);
        assertEquals(Risk.UNAVAILABLE,evaluate(true,NOW-31*MIN,Collections.singletonList(high),NOW).risk);
        assertEquals(Risk.UNAVAILABLE,evaluate(true,NOW+1,Collections.singletonList(high),NOW).risk);
        assertEquals(Risk.UNAVAILABLE,evaluate(true,NOW-1,Collections.emptyList(),NOW).risk);
        assertEquals(Risk.UNAVAILABLE,evaluate(true,NOW-1,Collections.singletonList(new Event(NOW+MIN,NOW+1,Impact.HIGH,false,false)),NOW).risk);
    }
    @Test public void cancelledLowAndUnknownImpactDistinct(){
        Result r=evaluate(true,NOW-1,Arrays.asList(e(1,Impact.HIGH,true,false),e(0,Impact.LOW,false,true),e(2,Impact.UNKNOWN,false,false)),NOW);
        assertEquals(Risk.CAUTION,r.risk);assertEquals(1,r.relevant);assertTrue(r.before);assertFalse(r.actualKnown);
        assertTrue(r.label().contains("persentase tidak diubah"));
    }
}
