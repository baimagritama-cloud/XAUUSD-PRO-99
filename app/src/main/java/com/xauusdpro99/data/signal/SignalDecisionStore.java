package com.xauusdpro99.data.signal;

import android.content.Context;
import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.List;

/** Durable controller decisions, not notification delivery or trade execution. */
public final class SignalDecisionStore extends SQLiteOpenHelper {
    public SignalDecisionStore(Context context) { this(context, "signal_decisions.db"); }
    SignalDecisionStore(Context context, String name) {
        super(context.getApplicationContext(), name, null, 1);
    }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE decisions (id INTEGER PRIMARY KEY, setup_key TEXT, direction TEXT, timeframe TEXT, score INTEGER NOT NULL, quality TEXT, engine_status TEXT, eligible INTEGER NOT NULL CHECK(eligible IN (0,1)), reason TEXT NOT NULL, evaluated_at INTEGER NOT NULL, decided_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX decisions_time ON decisions(decided_at)");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Unsupported signal decision migration");
    }
    public synchronized void save(List<SignalFrequencyController.Decision> decisions) {
        if (decisions.isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (SignalFrequencyController.Decision d : decisions) {
                SignalScoringEngine.Result r = d.result;
                ContentValues v = new ContentValues();
                v.put("setup_key", r.setupKey);
                v.put("direction", r.direction == null ? null : r.direction.name());
                String[] parts = r.setupKey == null ? new String[0] : r.setupKey.split("\\|", 4);
                v.put("timeframe", parts.length == 4 ? parts[1] : null);
                v.put("score", r.totalScore);
                v.put("quality", r.quality == null ? null : r.quality.name());
                v.put("engine_status", r.status == null ? null : r.status.name());
                v.put("eligible", d.published ? 1 : 0);
                v.put("reason", d.reason);
                v.put("evaluated_at", r.evaluatedAtMs);
                v.put("decided_at", d.decidedAtMs);
                db.insertOrThrow("decisions", null, v);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
}
