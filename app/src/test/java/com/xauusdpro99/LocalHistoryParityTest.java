package com.xauusdpro99;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class LocalHistoryParityTest {
    private static LocalHistoryCandidate.Bar bar(long ts,double bid) {
        return new LocalHistoryCandidate.Bar(ts,new double[]{bid,bid+2,bid-2,bid+1,bid+0.3,bid+2.3,bid-1.7,bid+1.3});
    }
    @Test public void equalSeriesAcceptedWithRequiredOverlap() {
        LocalHistoryParity.Result r=LocalHistoryParity.compare(
            Arrays.asList(bar(60,100),bar(120,101)),Arrays.asList(bar(60,100),bar(120,101)),0);
        assertEquals(2,r.matched); assertEquals(0,r.mismatched); assertTrue(r.accepted(2));
        assertFalse(r.accepted(3));
    }
    @Test public void mismatchedPricesBlockAcceptance() {
        LocalHistoryParity.Result r=LocalHistoryParity.compare(
            Collections.singletonList(bar(60,100)),Collections.singletonList(bar(60,101)),0.1);
        assertEquals(1,r.mismatched); assertEquals(1.0,r.maxAbsoluteDifference,0.00001);
        assertFalse(r.accepted(1));
    }
    @Test public void noOverlapNeverAccepted() {
        LocalHistoryParity.Result r=LocalHistoryParity.compare(
            Collections.singletonList(bar(60,100)),Collections.singletonList(bar(120,100)),0);
        assertEquals(0,r.matched);assertEquals(1,r.missingNative);
        assertEquals(1,r.missingCandidate);assertFalse(r.accepted(1));
    }
    @Test(expected=IllegalArgumentException.class)
    public void duplicateTimestampsRejected() {
        LocalHistoryParity.compare(Arrays.asList(bar(60,100),bar(60,100)),
            Collections.singletonList(bar(60,100)),0);
    }
    @Test(expected=IllegalArgumentException.class)
    public void invalidToleranceRejected() {
        LocalHistoryParity.compare(Collections.singletonList(bar(60,100)),
            Collections.singletonList(bar(60,100)),Double.NaN);
    }
}
