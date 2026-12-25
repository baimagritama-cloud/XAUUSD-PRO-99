package com.xauusdpro99;
import android.database.sqlite.SQLiteStatement;
import android.database.sqlite.SQLiteDatabase;
import java.util.List;

/** Isolated staging table; never overwrites production candles or live quotes. */
public final class LocalHistoryStaging {
    private LocalHistoryStaging() {}
    static void ensureTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS local_history_candidate (source TEXT NOT NULL, seconds INTEGER NOT NULL, ts INTEGER NOT NULL, o REAL NOT NULL,h REAL NOT NULL,l REAL NOT NULL,c REAL NOT NULL,ao REAL NOT NULL,ah REAL NOT NULL,al REAL NOT NULL,ac REAL NOT NULL, PRIMARY KEY(source,seconds,ts))");
    }
    public static void store(SQLiteDatabase db,String source,int seconds,List<LocalHistoryCandidate.Bar> bars) {
        if(source==null || source.trim().isEmpty() || seconds<=0 || bars==null || bars.isEmpty()) throw new IllegalArgumentException();
        db.beginTransaction();
        try {
            ensureTable(db);
            // Reuse the prepared INSERT, preserving strict conflict rejection.
            try(SQLiteStatement insert=db.compileStatement("INSERT INTO local_history_candidate(source,seconds,ts,o,h,l,c,ao,ah,al,ac) VALUES(?,?,?,?,?,?,?,?,?,?,?)")) {
                insert.bindString(1,source);
                insert.bindLong(2,seconds);
                for(LocalHistoryCandidate.Bar bar:bars) {
                    if(bar==null || bar.timestamp<=0 || bar.timestamp%(seconds==604800?86400:seconds)!=0) throw new IllegalArgumentException("Invalid candidate timestamp");
                    for(int i=0;i<8;i++){
                        double v=bar.price(i);
                        if(!Double.isFinite(v)||v<=0) throw new IllegalArgumentException("Invalid candidate price");
                    }
                    for(int i=0;i<8;i+=4){
                        if(bar.price(i+2)>Math.min(bar.price(i),bar.price(i+3)) ||
                            bar.price(i+1)<Math.max(bar.price(i),bar.price(i+3)))
                            throw new IllegalArgumentException("Invalid candidate OHLC");
                    }
                    for(int i=0;i<4;i++) if(bar.price(i)>bar.price(i+4))
                        throw new IllegalArgumentException("Crossed candidate BID/ASK");
                    insert.bindLong(3,bar.timestamp);
                    for(int i=0;i<8;i++) insert.bindDouble(4+i,bar.price(i));
                    insert.executeInsert();
                }
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
}

