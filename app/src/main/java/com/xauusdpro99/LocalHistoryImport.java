package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
import java.io.*;
import java.util.*;

/** User-selected local stream to isolated staging; no network or live promotion. */
public final class LocalHistoryImport {
    private LocalHistoryImport() {}
    public static int importFile(SQLiteDatabase db, InputStream input, String source,
                                 int seconds, long closedBefore) throws IOException {
        boolean supported=false;
        for(int tf:new int[]{60,300,900,3600,14400,86400}) if(tf==seconds) supported=true;
        if(!supported) throw new IllegalArgumentException("Unsupported base timeframe");
        List<LocalHistoryCandidate.Bar> bars=LocalHistoryCandidate.read(input,seconds,closedBefore);
        db.beginTransaction();
        try {
            LocalHistoryStaging.store(db,source,seconds,bars);
            if(seconds==60 || seconds==900 || seconds==14400)
                LocalHistoryDerivation.stage(db,source,seconds,bars);
            db.setTransactionSuccessful();
        } finally {db.endTransaction();}
        return bars.size();
    }
}
