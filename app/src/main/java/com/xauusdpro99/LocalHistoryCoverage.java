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

    /** One source-scoped SQL snapshot: counts and timestamp bounds, not a LIVE claim. */
    public static String auditTsv(SQLiteDatabase db,String source) {
        if(source==null || source.trim().isEmpty() || source.matches("(?s).*[\t\r\n].*"))
            throw new IllegalArgumentException("Invalid source");
        long[][] stats=new long[TIMEFRAMES.length][3];
        boolean[] present=new boolean[TIMEFRAMES.length];
        try(Cursor schema=db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name='local_history_candidate'",null)) {
            if(schema.moveToFirst()) {
                try(Cursor rows=db.rawQuery("SELECT seconds,COUNT(*),MIN(ts),MAX(ts) FROM local_history_candidate WHERE source=? GROUP BY seconds",new String[]{source})) {
                    while(rows.moveToNext()) {
                        for(int i=0;i<TIMEFRAMES.length;i++) if(rows.getInt(0)==TIMEFRAMES[i]) {
                            stats[i][0]=rows.getLong(1);stats[i][1]=rows.getLong(2);stats[i][2]=rows.getLong(3);
                            present[i]=true;break;
                        }
                    }
                }
            }
        }
        String[] labels={"M1","M2","M3","M5","M15","M30","H1","H4","H8","H12","D1","W1"};
        StringBuilder out=new StringBuilder("source\ttimeframe\tseconds\tstored_count\tcapped_count\tdeficit\tfirst_open_utc_epoch_s\tlast_open_utc_epoch_s\tstatus\n");
        long total=0,capped=0;
        for(int i=0;i<TIMEFRAMES.length;i++){
            long count=stats[i][0], cap=Math.min(300,count);total+=count;capped+=cap;
            out.append(source).append('\t').append(labels[i]).append('\t').append(TIMEFRAMES[i]).append('\t')
                .append(count).append('\t').append(cap).append('\t').append(300-cap).append('\t')
                .append(present[i]?Long.toString(stats[i][1]):"").append('\t')
                .append(present[i]?Long.toString(stats[i][2]):"").append("\tCANDIDATE_ONLY\n");
        }
        out.append(source).append("\tTOTAL\t\t").append(total).append('\t').append(capped)
            .append('\t').append(3600-capped).append("\t\t\t")
            .append(capped==3600?"CANDIDATE_COUNT_MET_NOT_LIVE":"CANDIDATE_COUNT_NOT_MET").append('\n');
        return out.toString();
    }
}
