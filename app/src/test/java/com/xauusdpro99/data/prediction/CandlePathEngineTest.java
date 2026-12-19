package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.prediction.CandlePathEngine.*;

public class CandlePathEngineTest {
    static final long OPEN=1_800_000, LOCK=OPEN+1000;
    static Quote q(long delta,double p){return new Quote(LOCK+delta,LOCK+delta,p);}
    static Zone demand=new Zone(true,98,99,OPEN-1),supply=new Zone(false,101,102,OPEN);
    static Plan plan(boolean bullish){return select(CandleTimeframe.M3,OPEN,LOCK,bullish,4,q(-1,100),Arrays.asList(demand,supply));}

    @Test public void createsTwoCausalZonesOnlyAndNoArtificialFallback(){
        Plan p=plan(true);assertNotNull(p);assertSame(demand,p.first);assertSame(supply,p.second);assertTrue(p.downFirst);assertTrue(p.invalidation<98);
        Plan reverse=plan(false);assertNotNull(reverse);assertSame(supply,reverse.first);assertSame(demand,reverse.second);assertFalse(reverse.downFirst);assertTrue(reverse.invalidation>102);
        assertNull(select(CandleTimeframe.M3,OPEN,LOCK,true,4,q(-1,100),Arrays.asList(demand,new Zone(false,101,102,OPEN+1))));
        assertNull(select(CandleTimeframe.M3,OPEN,LOCK,true,4,q(-1,98.5),Arrays.asList(demand,supply)));
        assertNull(select(CandleTimeframe.M3,OPEN,LOCK+31000,true,4,q(-1,100),Arrays.asList(demand,supply)));
        assertNull(select(CandleTimeframe.M3,OPEN,LOCK,true,4,new Quote(OPEN-1,LOCK,100),Arrays.asList(demand,supply)));
    }
    @Test public void distinguishesActualOrderFromTheSameExtremes(){
        Tracker a=new Tracker(plan(true));a.observe(q(1000,98.5),LOCK+1000);a.observe(q(2000,101.5),LOCK+2000);
        assertEquals(Outcome.BOTH_ORDERED,a.outcome);assertEquals(LOCK+1000,a.firstAt);assertEquals(LOCK+2000,a.secondAt);
        Tracker b=new Tracker(plan(true));b.observe(q(1000,101.5),LOCK+1000);b.observe(q(2000,98.5),LOCK+2000);
        assertEquals(Outcome.SECOND_BEFORE_FIRST,b.outcome);assertEquals(0,b.firstAt);
        Tracker c=new Tracker(plan(false));c.observe(q(1000,101.5),LOCK+1000);c.observe(q(2000,98.5),LOCK+2000);
        assertEquals(Outcome.BOTH_ORDERED,c.outcome);
    }
    @Test public void ignoresPrelockAndRejectsGapConflictingTimestampAndSkippedZone(){
        Tracker a=new Tracker(plan(true));a.observe(q(-1,98.5),LOCK);a.observe(q(11000,101.5),LOCK+11000);
        assertEquals(0L,a.firstAt);assertEquals(Outcome.INCOMPLETE,a.outcome);
        Tracker b=new Tracker(plan(true));b.observe(q(1000,98.5),LOCK+1000);b.observe(q(1000,98.5),LOCK+1000);
        assertEquals(Outcome.PENDING,b.outcome);b.observe(q(1000,98.4),LOCK+1000);assertEquals(Outcome.INCOMPLETE,b.outcome);
        Tracker c=new Tracker(plan(true));c.observe(q(1000,97),LOCK+1000);assertEquals(Outcome.INCOMPLETE,c.outcome);
    }
    @Test public void expiresOnlyWithCoverageAndNeverUsesTheNextCandle(){
        Tracker a=new Tracker(plan(true));
        for(long p=LOCK+5000;p<a.plan.close;p+=5000)a.observe(new Quote(p,p,100),p);
        a.observe(new Quote(a.plan.close,a.plan.close,101.5),a.plan.close);
        assertEquals(Outcome.PENDING,a.outcome);a.expire(a.plan.close+5000);assertEquals(Outcome.NEITHER,a.outcome);
        Tracker b=new Tracker(plan(true));b.observe(q(1000,98.5),LOCK+1000);b.expire(b.plan.close+5000);
        assertEquals(Outcome.INCOMPLETE,b.outcome);
        Tracker c=new Tracker(plan(true));c.observe(q(1000,98.5),LOCK+1000);c.observe(q(2000,97),LOCK+2000);
        assertEquals(Outcome.INVALIDATED,c.outcome);
    }
}
