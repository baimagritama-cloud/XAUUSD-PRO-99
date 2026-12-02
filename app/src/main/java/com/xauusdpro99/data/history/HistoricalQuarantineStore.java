package com.xauusdpro99.data.history;

import android.content.Context;
import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.database.Cursor;

public final class HistoricalQuarantineStore extends SQLiteOpenHelper {
    public static final String DATABASE="historical_quarantine.db";
    public HistoricalQuarantineStore(Context context) { super(context.getApplicationContext(),DATABASE,null,1); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE audit_events (id INTEGER PRIMARY KEY AUTOINCREMENT, dataset TEXT NOT NULL, digest TEXT NOT NULL, locator TEXT NOT NULL, evidence TEXT NOT NULL, validator TEXT NOT NULL, audited_at INTEGER NOT NULL, reasons TEXT NOT NULL, decision TEXT NOT NULL)");
        db.execSQL("CREATE INDEX audit_lookup ON audit_events(dataset,digest,locator,id)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion) {
        throw new IllegalStateException("Explicit quarantine migration required");
    }
    public long append(HistoricalQuarantineEngine.Event e) {
        ContentValues v=new ContentValues();
        v.put("dataset",e.dataset); v.put("digest",e.digest); v.put("locator",e.locator);
        v.put("evidence",e.evidence); v.put("validator",e.version); v.put("audited_at",e.auditedAt);
        v.put("reasons",e.reasonCodes()); v.put("decision",e.decision.name());
        return getWritableDatabase().insertOrThrow("audit_events",null,v);
    }
    public long count() {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM audit_events",null)) {
            if(!c.moveToFirst()) throw new IllegalStateException("count unavailable");
            return c.getLong(0);
        }
    }
}
