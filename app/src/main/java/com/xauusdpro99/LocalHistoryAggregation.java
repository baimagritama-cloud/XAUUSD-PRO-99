package com.xauusdpro99;

import java.util.*;

/** Conservative UTC aggregation: only complete contiguous fixed-duration buckets.
 * Session-aware daily/weekly aggregation requires a separately verified calendar. */
public final class LocalHistoryAggregation {
    private LocalHistoryAggregation() {}
    public static List<LocalHistoryCandidate.Bar> completeBuckets(
            List<LocalHistoryCandidate.Bar> source, int base, int target) {
        if(base<=0 || target<base || target%base!=0) throw new IllegalArgumentException("Invalid timeframe");
        List<LocalHistoryCandidate.Bar> out=new ArrayList<>();
        long previous=-1, bucket=-1;
        int count=0;
        boolean contiguous=false;
        double[] p=new double[8];
        for(LocalHistoryCandidate.Bar bar:source) {
            long t=bar.timestamp;
            if(t<=previous || t<=0 || t%base!=0) throw new IllegalArgumentException("Invalid source ordering");
            long b=t-t%target;
            if(b!=bucket) {
                if(contiguous && count==target/base) out.add(new LocalHistoryCandidate.Bar(bucket,p));
                bucket=b; count=0; contiguous=t==b;
                for(int i=0;i<8;i++) p[i]=bar.price(i);
            } else {
                contiguous &= t-previous==base;
                for(int i=0;i<8;i+=4) {
                    p[i+1]=Math.max(p[i+1],bar.price(i+1));
                    p[i+2]=Math.min(p[i+2],bar.price(i+2));
                    p[i+3]=bar.price(i+3);
                }
            }
            count++; previous=t;
        }
        if(contiguous && count==target/base) out.add(new LocalHistoryCandidate.Bar(bucket,p));
        return Collections.unmodifiableList(out);
    }
}
