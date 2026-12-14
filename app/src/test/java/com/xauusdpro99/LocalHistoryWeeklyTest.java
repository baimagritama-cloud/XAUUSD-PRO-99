package com.xauusdpro99;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class LocalHistoryWeeklyTest {
    private static final long START=1767484800L;
    private LocalHistoryCandidate.Bar day(long t,double n) {
        return new LocalHistoryCandidate.Bar(t,new double[]{n,n+2,n-1,n+1,n+1,n+3,n,n+2});
    }
    @Test public void scheduledHolidayDoesNotRequireInventedDay() {
        SortedMap<Long,List<Long>> schedule=new TreeMap<>();
        schedule.put(START,Arrays.asList(START,START+172800));
        List<LocalHistoryCandidate.Bar> bars=Arrays.asList(day(START,10),day(START+172800,15));
        List<LocalHistoryCandidate.Bar> result=LocalHistoryWeekly.aggregate(bars,schedule,START+604800);
        assertEquals(1,result.size());
        assertEquals(10,result.get(0).price(0),0);
        assertEquals(17,result.get(0).price(1),0);
        assertEquals(9,result.get(0).price(2),0);
        assertEquals(16,result.get(0).price(3),0);
        assertTrue(LocalHistoryWeekly.aggregate(bars,schedule,START+604799).isEmpty());
        assertTrue(LocalHistoryWeekly.aggregate(Collections.singletonList(bars.get(0)),schedule,START+604800).isEmpty());
    }
}
