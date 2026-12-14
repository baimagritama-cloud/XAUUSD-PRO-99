package com.xauusdpro99;
import java.util.*;

/** Aggregates D1 only against an explicitly supplied, verified session calendar.
 * Missing expected days reject the week; no synthetic candles. */
public final class LocalHistoryWeekly {
    private LocalHistoryWeekly() {}
    public static List<LocalHistoryCandidate.Bar> aggregate(
            List<LocalHistoryCandidate.Bar> daily, SortedMap<Long,List<Long>> expectedWeeks,
            long closedBefore) {
        Map<Long,LocalHistoryCandidate.Bar> index=new HashMap<>();
        for(LocalHistoryCandidate.Bar b:daily)
            if(index.put(b.timestamp,b)!=null) throw new IllegalArgumentException("Duplicate day");
        List<LocalHistoryCandidate.Bar> out=new ArrayList<>();
        long priorEnd=Long.MIN_VALUE;
        for(Map.Entry<Long,List<Long>> week:expectedWeeks.entrySet()) {
            long start=week.getKey();
            if(start<=0 || start%86400L!=0 || start<priorEnd || start>Long.MAX_VALUE-604800L) throw new IllegalArgumentException("Overlapping week");
            long end=start+604800L; priorEnd=end;
            List<Long> days=week.getValue();
            if(days==null || days.isEmpty() || days.size()>7) throw new IllegalArgumentException("Invalid schedule");
            long previous=start-1; boolean complete=end<=closedBefore;
            double[] p=new double[8]; boolean first=true;
            for(long day:days) {
                if(day<=previous || day<start || day>end-86400L || day%86400L!=0) throw new IllegalArgumentException("Invalid session day");
                previous=day;
                LocalHistoryCandidate.Bar b=index.get(day);
                if(b==null) {complete=false;continue;}
                if(first) {for(int i=0;i<8;i++) p[i]=b.price(i);first=false;}
                else for(int i=0;i<8;i+=4) {
                    p[i+1]=Math.max(p[i+1],b.price(i+1));
                    p[i+2]=Math.min(p[i+2],b.price(i+2));
                    p[i+3]=b.price(i+3);
                }
            }
            // A stored daily candle absent from the declared schedule is a mismatch,
            // not a holiday that may be silently discarded.
            for(long day=start;day<end;day+=86400L)
                if(index.containsKey(day) && !days.contains(day)) complete=false;
            if(complete && !first) out.add(new LocalHistoryCandidate.Bar(start,p));
        }
        return Collections.unmodifiableList(out);
    }
}
