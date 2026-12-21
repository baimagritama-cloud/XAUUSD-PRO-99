package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.prediction.CandlePathEngine.*;

public class CandlePathOrderV2Test {
    private static final long OPEN=1_800_000L, LOCK=OPEN+4_000L;
    private static final List<Zone> BANDS=Arrays.asList(new Zone(true,98,99,OPEN),new Zone(false,101,102,OPEN));

    private static List<Quote> tape(double... prices){
        List<Quote> values=new ArrayList<>();
        for(int i=0;i<prices.length;i++){long at=OPEN+i*1000L;values.add(new Quote(at,at,prices[i]));}
        return values;
    }
    private static Plan select(List<Quote> ticks,int legacy){
        return selectOrdered(CandleTimeframe.M5,OPEN,LOCK,4,ticks.get(ticks.size()-1),BANDS,ticks,legacy);
    }

    @Test public void firstMoveCanOpposeLegacyClosingRule(){
        Plan rising=select(tape(99.65,99.74,99.85,99.90,100),DOWN);
        assertNotNull(rising);assertFalse(rising.downFirst);assertEquals(DOWN,rising.legacy);assertEquals(UNKNOWN,rising.nearest);
        assertSame(BANDS.get(1),rising.first);
        Plan falling=select(tape(100.35,100.28,100.15,100.10,100),UP);
        assertNotNull(falling);assertTrue(falling.downFirst);assertEquals(UP,falling.legacy);
        assertSame(BANDS.get(0),falling.first);
        assertNotNull(select(tape(100.35,100.28,100.15,100.10,100),UNKNOWN));
    }

    @Test public void doesNotGuessThroughNoiseReversalMissingOrFutureTicks(){
        assertNull(select(tape(100,100.02,99.99,100.01,100),DOWN));
        assertNull(select(tape(99.50,99.90,100.30,100.20,100.12),DOWN));
        assertNull(select(tape(100.30,100.10,100),UP));
        assertNull(select(tape(100.50,100.40,100.30,100.20,100.10,100),UP));
        List<Quote> conflicting=tape(99.65,99.74,99.85,99.90,100);
        conflicting.add(2,new Quote(OPEN+1000,OPEN+1000,99.71));
        assertNull(select(conflicting,DOWN));
    }

    @Test public void rejectsAlreadyTouchedOrTooDistantSecondLeg(){
        assertNull(select(tape(98.9,99.4,99.6,99.8,100),DOWN));
        List<Quote> ticks=tape(99.65,99.74,99.85,99.90,100);
        List<Zone> distant=Arrays.asList(new Zone(true,97.25,98,OPEN),new Zone(false,102,102.75,OPEN));
        assertNull(selectOrdered(CandleTimeframe.M5,OPEN,LOCK,4,ticks.get(4),distant,ticks,DOWN));
    }

    @Test public void scoresKnownFirstTouchSeparatelyFromLaterCoverage(){
        Plan p=select(tape(100.35,100.28,100.15,100.10,100),UP);
        Tracker t=new Tracker(p);
        t.observe(new Quote(LOCK+500,LOCK+500,99),LOCK+500);
        assertEquals(UNKNOWN,t.verifiedFirst);
        t.observe(new Quote(LOCK+600,LOCK+600,99.2),LOCK+600);
        t.breakCoverage();
        assertEquals(DOWN,t.verifiedFirst);assertEquals(Outcome.INCOMPLETE,t.outcome);
        Tracker reverse=new Tracker(p);
        reverse.observe(new Quote(LOCK+500,LOCK+500,101),LOCK+500);
        assertTrue(reverse.waitingForFirstProof());
        reverse.observe(new Quote(LOCK+600,LOCK+600,100.9),LOCK+600);
        assertFalse(reverse.waitingForFirstProof());
        assertEquals(UP,reverse.verifiedFirst);assertEquals(Outcome.SECOND_BEFORE_FIRST,reverse.outcome);
        Tracker conflict=new Tracker(p);
        conflict.observe(new Quote(LOCK+500,LOCK+500,101),LOCK+500);
        conflict.observe(new Quote(LOCK+500,LOCK+510,100.9),LOCK+510);
        assertEquals(UNKNOWN,conflict.verifiedFirst);assertEquals(Outcome.INCOMPLETE,conflict.outcome);
    }
}
