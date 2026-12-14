package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
import android.database.Cursor;
import java.util.*;

/** Derive and stage fixed-duration candidates from validated base bars. */
public final class LocalHistoryDerivation {
    private LocalHistoryDerivation() {}
    public static Map<Integer,Integer> stage(SQLiteDatabase db,String source,int base,List<LocalHistoryCandidate.Bar> bars) {
        int[] targets;
        switch(base) {
            case 60: targets=new int[]{120,180};break;
            case 900: targets=new int[]{1800};break;
            case 14400: targets=new int[]{28800,43200};break;
            default: throw new IllegalArgumentException("Unsupported derivation base");
        }
        Map<Integer,Integer> counts=new LinkedHashMap<>();
        db.beginTransaction();
        try {
            for(int target:targets) {
                List<LocalHistoryCandidate.Bar> derived=new ArrayList<>(LocalHistoryAggregation.completeBuckets(bars,base,target));
                // Only touched partial buckets need a bounded read of previously staged base bars.
                Set<Long> complete=new HashSet<>();
                for(LocalHistoryCandidate.Bar b:derived) complete.add(b.timestamp);
                long previousBucket=-1;
                for(LocalHistoryCandidate.Bar b:bars) {
                    long bucket=b.timestamp-b.timestamp%target;
                    if(bucket==previousBucket) continue;
                    previousBucket=bucket;
                    if(complete.contains(bucket) || bucket>Long.MAX_VALUE-target) continue;
                    List<LocalHistoryCandidate.Bar> joined=new ArrayList<>();
                    try(Cursor c=db.rawQuery("SELECT ts,o,h,l,c,ao,ah,al,ac FROM local_history_candidate WHERE source=? AND seconds=? AND ts>=? AND ts<? ORDER BY ts",new String[]{source,Integer.toString(base),Long.toString(bucket),Long.toString(bucket+target)})) {
                        while(c.moveToNext()) {
                            double[] p=new double[8];
                            for(int i=0;i<8;i++) p[i]=c.getDouble(i+1);
                            joined.add(new LocalHistoryCandidate.Bar(c.getLong(0),p));
                        }
                    }
                    derived.addAll(LocalHistoryAggregation.completeBuckets(joined,base,target));
                }
                derived.sort(Comparator.comparingLong(b->b.timestamp));
                if(!derived.isEmpty()) LocalHistoryStaging.store(db,source,target,derived);
                counts.put(target,derived.size());
            }
            db.setTransactionSuccessful();
        } finally {db.endTransaction();}
        return Collections.unmodifiableMap(counts);
    }
}
