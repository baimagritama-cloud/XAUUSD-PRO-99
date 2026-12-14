package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
import java.util.*;

/** Stage weekly candidates only with caller-supplied verified session dates. */
public final class LocalHistoryWeeklyStaging {
    private LocalHistoryWeeklyStaging() {}
    public static int stage(SQLiteDatabase db,String source,List<LocalHistoryCandidate.Bar> daily,
            SortedMap<Long,List<Long>> expectedWeeks,long closedBefore) {
        List<LocalHistoryCandidate.Bar> weekly=LocalHistoryWeekly.aggregate(daily,expectedWeeks,closedBefore);
        if(!weekly.isEmpty()) LocalHistoryStaging.store(db,source,604800,weekly);
        return weekly.size();
    }

    /**
     * Isolated candidate preparation only. No UI/production caller until the
     * owner accepts a provider calendar. A declared reference is NOT verification.
     * Read same-source D1 inside the transaction, and bind each emitted W1 to its
     * exact schedule digest. Conflicts roll back candles and provenance together.
     */
    public static int stageDeclaredCalendar(SQLiteDatabase db,String source,
            LocalHistoryWeeklyManifest manifest,long closedBefore) {
        if(manifest==null || source==null || !source.equals(manifest.source) || closedBefore<=0)
            throw new IllegalArgumentException("Schedule source mismatch");
        db.beginTransaction();
        try {
            List<LocalHistoryCandidate.Bar> daily=new ArrayList<>();
            // At most seven rows per declared week; do not load all D1 history.
            try(android.database.Cursor schema=db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name='local_history_candidate'",null)){
                if(schema.moveToFirst()){
                    for(long week:manifest.weeks.keySet()){
                        try(android.database.Cursor rows=db.rawQuery(
                            "SELECT ts,o,h,l,c,ao,ah,al,ac FROM local_history_candidate WHERE source=? AND seconds=86400 AND ts>=? AND ts<? ORDER BY ts",
                            new String[]{source,Long.toString(week),Long.toString(week+604800L)})){
                            while(rows.moveToNext()){
                                double[] p=new double[8];for(int i=0;i<8;i++)p[i]=rows.getDouble(i+1);
                                daily.add(new LocalHistoryCandidate.Bar(rows.getLong(0),p));
                            }
                        }
                    }
                }
            }
            List<LocalHistoryCandidate.Bar> weekly=LocalHistoryWeekly.aggregate(daily,manifest.weeks,closedBefore);
            if(!weekly.isEmpty()){
                LocalHistoryStaging.store(db,source,604800,weekly);
                db.execSQL("CREATE TABLE IF NOT EXISTS local_history_weekly_provenance (source TEXT NOT NULL,ts INTEGER NOT NULL,manifest_sha256 TEXT NOT NULL,declared_reference TEXT NOT NULL,expected_days INTEGER NOT NULL,status TEXT NOT NULL,PRIMARY KEY(source,ts))");
                try(android.database.sqlite.SQLiteStatement insert=db.compileStatement(
                    "INSERT INTO local_history_weekly_provenance(source,ts,manifest_sha256,declared_reference,expected_days,status) VALUES(?,?,?,?,?,?)")){
                    for(LocalHistoryCandidate.Bar b:weekly){
                        insert.bindString(1,source);insert.bindLong(2,b.timestamp);
                        insert.bindString(3,manifest.sha256);insert.bindString(4,manifest.reference);
                        insert.bindLong(5,manifest.weeks.get(b.timestamp).size());
                        insert.bindString(6,"DECLARED_NOT_PROVIDER_VERIFIED");
                        insert.executeInsert();
                    }
                }
            }
            db.setTransactionSuccessful();
            return weekly.size();
        } finally {db.endTransaction();}
    }
}
