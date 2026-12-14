package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
import java.io.*;
import java.util.*;

/** User-selected local stream to isolated staging; no network or live promotion. */
public final class LocalHistoryImport {
    private LocalHistoryImport() {}
    static final int BATCH_SIZE=4096;
    public static int importFile(SQLiteDatabase db, InputStream input, String source,
                                 int seconds, long closedBefore) throws IOException {
        boolean supported=false;
        for(int tf:new int[]{60,300,900,3600,14400,86400}) if(tf==seconds) supported=true;
        if(!supported) throw new IllegalArgumentException("Unsupported base timeframe");
        if(source==null || source.trim().isEmpty()) throw new IllegalArgumentException("Missing source");
        // Keep one outer transaction through the final JSON/GZIP validation.
        // Never commit a parsed prefix, even when the last record or CRC is invalid.
        List<LocalHistoryCandidate.Bar> batch=new ArrayList<>(BATCH_SIZE);
        boolean ownsTransaction=!db.inTransaction();
        if(ownsTransaction) db.beginTransaction();
        try {
            int count=LocalHistoryCandidate.readEach(input,seconds,closedBefore,bar->{
                batch.add(bar);
                if(batch.size()==BATCH_SIZE) {
                    stageBatch(db,source,seconds,batch);
                    batch.clear();
                }
            });
            if(!batch.isEmpty()) stageBatch(db,source,seconds,batch);
            if(ownsTransaction) db.setTransactionSuccessful();
            return count;
        } finally {if(ownsTransaction) db.endTransaction();}
    }
    private static void stageBatch(SQLiteDatabase db,String source,int seconds,List<LocalHistoryCandidate.Bar> bars) {
        LocalHistoryStaging.store(db,source,seconds,bars);
        if(seconds==60 || seconds==900 || seconds==14400)
            LocalHistoryDerivation.stage(db,source,seconds,bars);
    }
}
