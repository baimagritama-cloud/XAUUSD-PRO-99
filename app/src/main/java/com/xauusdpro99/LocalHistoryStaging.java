package com.xauusdpro99;
import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;
import java.util.List;

/** Isolated staging table; never overwrites production candles or live quotes. */
public final class LocalHistoryStaging {
    private LocalHistoryStaging() {}
    public static void store(SQLiteDatabase db,String source,int seconds,List<LocalHistoryCandidate.Bar> bars) {
        if(source==null || source.trim().isEmpty() || seconds<=0 || bars.isEmpty()) throw new IllegalArgumentException();
        db.beginTransaction();
        try {
            db.execSQL("CREATE TABLE IF NOT EXISTS local_history_candidate (source TEXT NOT NULL, seconds INTEGER NOT NULL, ts INTEGER NOT NULL, o REAL NOT NULL,h REAL NOT NULL,l REAL NOT NULL,c REAL NOT NULL,ao REAL NOT NULL,ah REAL NOT NULL,al REAL NOT NULL,ac REAL NOT NULL, PRIMARY KEY(source,seconds,ts))");
            String[] keys={"o","h","l","c","ao","ah","al","ac"};
            for(LocalHistoryCandidate.Bar bar:bars) {
                ContentValues v=new ContentValues();
                v.put("source",source);v.put("seconds",seconds);v.put("ts",bar.timestamp);
                for(int i=0;i<8;i++) v.put(keys[i],bar.price(i));
                db.insertOrThrow("local_history_candidate",null,v);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
}
