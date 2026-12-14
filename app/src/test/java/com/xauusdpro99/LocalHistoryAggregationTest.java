package com.xauusdpro99;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class LocalHistoryAggregationTest {
    private LocalHistoryCandidate.Bar bar(long t,double o,double h,double l,double c) {
        return new LocalHistoryCandidate.Bar(t,new double[]{o,h,l,c,o+1,h+1,l+1,c+1});
    }
    @Test public void completeBucketPreservesBidAndAsk() {
        List<LocalHistoryCandidate.Bar> result=LocalHistoryAggregation.completeBuckets(
            Arrays.asList(bar(120,10,13,9,12),bar(180,12,15,11,14)),60,120);
        assertEquals(1,result.size());
        assertEquals(120L,result.get(0).timestamp);
        double[] expected={10,15,9,14,11,16,10,15};
        for(int i=0;i<8;i++) assertEquals(expected[i],result.get(0).price(i),0);
    }
    @Test public void missingMinuteNeverFabricated() {
        assertTrue(LocalHistoryAggregation.completeBuckets(
            Arrays.asList(bar(180,10,13,9,12),bar(300,12,15,11,14)),60,180).isEmpty());
    }
    @Test(expected=IllegalArgumentException.class) public void duplicateRejected() {
        LocalHistoryAggregation.completeBuckets(Arrays.asList(bar(120,10,13,9,12),bar(120,10,13,9,12)),60,120);
    }
    @Test public void capacityForCompleteM2AndM3() {
        List<LocalHistoryCandidate.Bar> bars=new ArrayList<>();
        for(int i=0;i<900;i++) bars.add(bar(1800L+60L*i,10,13,9,12));
        assertEquals(450,LocalHistoryAggregation.completeBuckets(bars,60,120).size());
        assertEquals(300,LocalHistoryAggregation.completeBuckets(bars,60,180).size());
    }
}
