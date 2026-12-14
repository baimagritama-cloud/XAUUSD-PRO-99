package com.xauusdpro99;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class LocalHistoryWeeklyCalendarTest {
    private static LocalHistoryCandidate.Bar day(long ts,double price) {
        return new LocalHistoryCandidate.Bar(ts,new double[]{
            price,price+2,price-2,price+1,
            price+0.2,price+2.2,price-1.8,price+1.2});
    }
    private static SortedMap<Long,List<Long>> schedule(long start,long... days) {
        SortedMap<Long,List<Long>> s=new TreeMap<>();
        List<Long> list=new ArrayList<>();
        for(long d:days) list.add(d);
        s.put(start,list);return s;
    }
    @Test public void aggregatesOnlyExplicitClosedSessions() {
        long d=86400L, start=10*d;
        List<LocalHistoryCandidate.Bar> daily=Arrays.asList(day(start,100),day(start+d,103),day(start+2*d,101));
        List<LocalHistoryCandidate.Bar> out=LocalHistoryWeekly.aggregate(daily,
            schedule(start,start,start+d,start+2*d),start+7*d);
        assertEquals(1,out.size());
        assertEquals(start,out.get(0).timestamp);
        assertEquals(105,out.get(0).price(1),0.0001);
        assertEquals(98,out.get(0).price(2),0.0001);
        assertEquals(102,out.get(0).price(3),0.0001);
    }
    @Test public void missingExpectedSessionRejectsWeek() {
        long d=86400L,start=10*d;
        assertTrue(LocalHistoryWeekly.aggregate(
            Arrays.asList(day(start,100),day(start+2*d,101)),
            schedule(start,start,start+d,start+2*d),start+7*d).isEmpty());
    }
    @Test public void unexpectedSundayOrHolidayBarRejectsWeek() {
        long d=86400L,start=10*d;
        assertTrue(LocalHistoryWeekly.aggregate(
            Arrays.asList(day(start,100),day(start+d,101)),
            schedule(start,start),start+7*d).isEmpty());
    }
    @Test public void openWeekNeverEmitted() {
        long d=86400L,start=10*d;
        assertTrue(LocalHistoryWeekly.aggregate(
            Collections.singletonList(day(start,100)),schedule(start,start),
            start+6*d).isEmpty());
    }
    @Test(expected=IllegalArgumentException.class)
    public void overlappingWeeksRejected() {
        long d=86400L,start=10*d;
        SortedMap<Long,List<Long>> s=new TreeMap<>();
        s.put(start,Collections.singletonList(start));
        s.put(start+6*d,Collections.singletonList(start+6*d));
        LocalHistoryWeekly.aggregate(Collections.singletonList(day(start,100)),s,start+14*d);
    }
}
