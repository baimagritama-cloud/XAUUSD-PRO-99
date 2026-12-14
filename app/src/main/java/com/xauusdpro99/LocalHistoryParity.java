package com.xauusdpro99;

import java.util.*;

/** Explicit candidate-vs-native comparison. Never promotes candidate history. */
public final class LocalHistoryParity {
    private LocalHistoryParity() {}

    public static final class Result {
        public final int matched, missingNative, missingCandidate, mismatched;
        public final double maxAbsoluteDifference;
        Result(int matched,int missingNative,int missingCandidate,int mismatched,double maxAbsoluteDifference) {
            this.matched=matched; this.missingNative=missingNative; this.missingCandidate=missingCandidate;
            this.mismatched=mismatched; this.maxAbsoluteDifference=maxAbsoluteDifference;
        }
        /** No automatic acceptance from sparse or absent overlap. */
        public boolean accepted(int minimumMatched) {
            return minimumMatched>0 && matched>=minimumMatched && mismatched==0;
        }
    }

    /** Both sequences must be strictly increasing and refer to the same timeframe.
     * Comparison includes bid and ask OHLC; tolerance is an explicit caller policy.
     */
    public static Result compare(List<LocalHistoryCandidate.Bar> candidate,
                                 List<LocalHistoryCandidate.Bar> nativeBars,
                                 double absoluteTolerance) {
        if(candidate==null || nativeBars==null || !Double.isFinite(absoluteTolerance)
                || absoluteTolerance<0) throw new IllegalArgumentException("Invalid parity inputs");
        checkOrdered(candidate); checkOrdered(nativeBars);
        int i=0,j=0,matched=0,missingNative=0,missingCandidate=0,mismatched=0;
        double max=0;
        while(i<candidate.size() && j<nativeBars.size()) {
            LocalHistoryCandidate.Bar a=candidate.get(i), b=nativeBars.get(j);
            if(a.timestamp<b.timestamp) { missingNative++; i++; continue; }
            if(a.timestamp>b.timestamp) { missingCandidate++; j++; continue; }
            matched++;
            boolean bad=false;
            for(int k=0;k<8;k++) {
                double x=a.price(k), y=b.price(k);
                if(!Double.isFinite(x) || !Double.isFinite(y) || x<=0 || y<=0)
                    throw new IllegalArgumentException("Invalid OHLC");
                double difference=Math.abs(x-y);
                max=Math.max(max,difference);
                if(difference>absoluteTolerance) bad=true;
            }
            if(bad) mismatched++;
            i++; j++;
        }
        missingNative+=candidate.size()-i;
        missingCandidate+=nativeBars.size()-j;
        return new Result(matched,missingNative,missingCandidate,mismatched,max);
    }
    private static void checkOrdered(List<LocalHistoryCandidate.Bar> bars) {
        long previous=0;
        for(LocalHistoryCandidate.Bar b:bars) {
            if(b==null || b.timestamp<=previous) throw new IllegalArgumentException("Unordered or duplicate bars");
            previous=b.timestamp;
        }
    }
}
