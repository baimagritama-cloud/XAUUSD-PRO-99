package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
import android.database.Cursor;
import java.util.*;

/** Read-only coverage report for staged history, not production readiness. */
public final class LocalHistoryCoverage {
    private LocalHistoryCoverage() {}
    public static final int[] TIMEFRAMES={60,120,180,300,900,1800,3600,14400,28800,43200,86400,604800};
    public static Map<Integer,Integer> counts(SQLiteDatabase db,String source) {
        Map<Integer,Integer> result=new LinkedHashMap<>();
        for(int tf:TIMEFRAMES) result.put(tf,0);
        try(Cursor schema=db.rawQuery("SELECT 1 FROM sqlite_master WHERE type=\'table\' AND name=\'local_history_candidate\'",null)) {
            if(!schema.moveToFirst()) return Collections.unmodifiableMap(result);
        }
        try(Cursor c=db.rawQuery("SELECT seconds, COUNT(*) FROM local_history_candidate WHERE source=? GROUP BY seconds",new String[]{source})) {
            while(c.moveToNext()) if(result.containsKey(c.getInt(0))) result.put(c.getInt(0),c.getInt(1));
        }
        return Collections.unmodifiableMap(result);
    }
    public static int cappedTotal(Map<Integer,Integer> counts) {
        int total=0;
        for(int tf:TIMEFRAMES) total+=Math.min(300,Math.max(0,counts.getOrDefault(tf,0)));
        return total;
    }
}
