package com.xauusdpro99.data.prediction;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.prediction.ForecastTargetTouch.*;

public class ForecastTargetTouchTest {
    @Test public void exactAndPassedDirectionalTargetsOnly(){
        assertTrue(reached("BULLISH",101,101));assertTrue(reached("bullish",101,102));
        assertTrue(reached("BEARISH",99,99));assertTrue(reached("bearish",99,98));
        assertFalse(reached("BULLISH",101,100));assertFalse(reached("BEARISH",99,100));
        assertFalse(reached("MIXED",101,102));assertFalse(reached("SIDEWAYS",101,102));
        assertFalse(reached("BULLISH",Double.NaN,101));assertFalse(reached("BEARISH",99,-1));
        assertEquals("SUDAH TERSENTUH",status(true));assertEquals("BELUM TERSENTUH",status(false));
    }
    @Test public void neverCountBeforeIssuanceOrAfterExpiryOrStale(){
        long issue=100_000,end=160_000;
        assertFalse(eligible(issue,end,issue-1,issue+1));
        assertFalse(eligible(issue,end,null,issue+1));
        assertFalse(eligible(issue,end,issue+1,issue+16_002));
        assertFalse(eligible(issue,end,end,end));
        assertFalse(eligible(issue,end,end-1,end));
        assertTrue(eligible(issue,end,issue+1,issue+2));
    }
    @Test public void chartTargetLatchSurvivesReversalButNotNextForecast(){
        ChartTimeframeForecast.Reading r=new ChartTimeframeForecast.Reading(CandleForecastEngine.Direction.BULLISH,100,101,100000,160000,0,99999,99.5);
        assertFalse(r.observe(99999L,100001,102));assertFalse(r.reached());
        assertTrue(r.observe(101000L,101001,101));assertTrue(r.reached());
        assertFalse(r.observe(102000L,102001,100));assertTrue(r.reached());
        ChartTimeframeForecast.Reading next=new ChartTimeframeForecast.Reading(CandleForecastEngine.Direction.BEARISH,101,99,160000,220000,0,160000,102);
        assertFalse(next.reached());assertFalse(next.observe(159999L,160001,98));
        assertTrue(next.observe(161000L,161001,98));assertTrue(next.reached());
    }
    @Test public void hourlyRangesRemainSlotLocalAndRejectStaleTicks(){
        HourRanges ranges=new HourRanges();long h=3_600_000L,slot=100*h;
        ranges.observe(slot-100,slot-100,104); // previous hour
        ranges.observe(slot+100,slot+100,100);
        ranges.observe(slot+200,slot+200,101);
        ranges.observe(slot+300,slot+16000,120); // stale, must not count
        java.util.List<Range> snapshot=ranges.snapshot();
        assertEquals(2,snapshot.size());Range current=snapshot.get(1);
        assertEquals(slot,current.slot);assertEquals(100,current.low,0);assertEquals(101,current.high,0);
        assertFalse(rangeReached("BULLISH",100,102,current.low,current.high));
        assertTrue(rangeReached("BULLISH",100,101,current.low,current.high));
        assertFalse(rangeReached("BEARISH",101,99,current.low,current.high));
        assertTrue(rangeReached("SIDEWAYS",100,100.5,current.low,current.high));
        ranges.observe(slot+h,slot+h,110);assertEquals(slot,ranges.snapshot().get(0).slot);
    }
}
