package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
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
                List<LocalHistoryCandidate.Bar> derived=LocalHistoryAggregation.completeBuckets(bars,base,target);
                if(!derived.isEmpty()) LocalHistoryStaging.store(db,source,target,derived);
                counts.put(target,derived.size());
            }
            db.setTransactionSuccessful();
        } finally {db.endTransaction();}
        return Collections.unmodifiableMap(counts);
    }
}
