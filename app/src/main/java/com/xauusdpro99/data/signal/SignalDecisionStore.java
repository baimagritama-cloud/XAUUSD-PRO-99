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
    /** Restore cooldown and dedup state without replaying decisions. */
    public synchronized void restoreController(SignalFrequencyController controller, long nowMs) {
        try (android.database.Cursor c = getReadableDatabase().query("decisions",
                new String[]{"setup_key","direction","decided_at"},
                "eligible=1 AND decided_at>=?",new String[]{Long.toString(nowMs-24L*60L*60L*1000L)},
                null,null,"decided_at ASC,id ASC")) {
            while (c.moveToNext()) {
                String direction = c.getString(1);
                if (!"BUY".equals(direction) && !"SELL".equals(direction)) continue;
                controller.restorePublished(c.getString(0),SignalScoringEngine.Direction.valueOf(direction),c.getLong(2),nowMs);
            }
        }
    }

    /** Read-only display; never restores publication eligibility or sends alerts. */
    public synchronized String recentHistory(int limit) {
        if (limit < 1 || limit > 100) throw new IllegalArgumentException("history limit");
        StringBuilder out = new StringBuilder("\nRIWAYAT KEPUTUSAN SQLITE — HISTORIS, BUKAN SINYAL BARU\n");
        java.text.SimpleDateFormat date = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US);
        date.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Jakarta"));
        try (android.database.Cursor c = getReadableDatabase().query("decisions",
                new String[]{"direction","timeframe","score","quality","engine_status","eligible","reason","decided_at"},
                null,null,null,null,"id DESC",Integer.toString(limit))) {
            if (c.getCount() == 0) out.append("Belum ada riwayat.\n");
            while (c.moveToNext()) {
                out.append(date.format(new java.util.Date(c.getLong(7)))).append(" WIB | ")
                    .append(c.getString(0)).append(" | ").append(c.isNull(1) ? "--" : c.getString(1))
                    .append(" | SCORE ").append(c.getInt(2)).append(" | ").append(c.getString(3))
                    .append(" | ").append(c.getString(4)).append(" | ")
                    .append(c.getInt(5)==1 ? "ELIGIBLE (HISTORIS)" : "BLOCKED")
                    .append(" — ").append(c.getString(6)).append("\n");
            }
        }
        return out.toString();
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
