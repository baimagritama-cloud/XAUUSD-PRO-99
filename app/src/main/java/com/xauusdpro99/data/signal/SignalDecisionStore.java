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

    /** Observed decision rows only; absence of rows does not prove market coverage. */
    public synchronized String dailyStatistics(long nowMs, int days) {
        if (days < 1 || days > 31) throw new IllegalArgumentException("days");
        java.util.TimeZone zone = java.util.TimeZone.getTimeZone("Asia/Jakarta");
        java.util.Calendar day = java.util.Calendar.getInstance(zone);
        day.setTimeInMillis(nowMs);
        day.set(java.util.Calendar.HOUR_OF_DAY,0);
        day.set(java.util.Calendar.MINUTE,0);
        day.set(java.util.Calendar.SECOND,0);
        day.set(java.util.Calendar.MILLISECOND,0);
        day.add(java.util.Calendar.DATE,1-days);
        java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.US);
        fmt.setTimeZone(zone);
        StringBuilder out = new StringBuilder("\nSTATISTIK KEPUTUSAN SQLITE — WIB\n");
        out.append("BUY/SELL eligible, bukan transaksi atau notifikasi terkirim.\n");
        out.append("CAKUPAN: ledger bersama MainActivity dan Background Monitoring; histori lama foreground saja; cakupan per jalur belum diukur.\n");
        java.util.List<Long> observed = new java.util.ArrayList<>();
        long total = 0;
        try (android.database.Cursor c = getReadableDatabase().rawQuery(
                "SELECT date(decided_at/1000,'unixepoch','+7 hours'),"
                +"SUM(CASE WHEN eligible=1 AND direction='BUY' THEN 1 ELSE 0 END),"
                +"SUM(CASE WHEN eligible=1 AND direction='SELL' THEN 1 ELSE 0 END),"
                +"SUM(CASE WHEN eligible=1 THEN 1 ELSE 0 END),"
                +"SUM(CASE WHEN eligible=0 THEN 1 ELSE 0 END),COUNT(*) "
                +"FROM decisions WHERE decided_at>=? AND decided_at<=? GROUP BY 1 ORDER BY 1",
                new String[]{Long.toString(day.getTimeInMillis()),Long.toString(nowMs)})) {
            boolean has = c.moveToFirst();
            for (int i=0;i<days;i++,day.add(java.util.Calendar.DATE,1)) {
                String key=fmt.format(day.getTime());
                out.append(key).append(" | ");
                if (has && key.equals(c.getString(0))) {
                    long eligible=c.getLong(3);
                    out.append("BUY ").append(c.getLong(1)).append(" SELL ").append(c.getLong(2))
                       .append(" ELIGIBLE ").append(eligible).append(" BLOCKED ").append(c.getLong(4))
                       .append(" ROWS ").append(c.getLong(5)).append(" | COVERAGE UNVERIFIED\n");
                    observed.add(eligible); total+=eligible;
                    has=c.moveToNext();
                } else out.append("NO RECORDS — COVERAGE UNKNOWN\n");
            }
        }
        if (observed.isEmpty()) out.append("Rata-rata/median: NOT ENOUGH DATA\n");
        else {
            java.util.Collections.sort(observed);
            int n=observed.size();
            double median=n%2==1?observed.get(n/2):observed.get(n/2-1)/2.0+observed.get(n/2)/2.0;
            out.append(String.format(java.util.Locale.US,
                "Hari tercatat: %d/%d | Rata-rata %.2f | Median %.2f (eligible/hari tercatat)\n",n,days,total/(double)n,median));
        }
        out.append("Hari lengkap terverifikasi: 0 (cakupan belum diukur). BLOCKED adalah baris keputusan, bukan setup unik.\n");
        return out.toString();
    }

    /** Mutually exclusive indicative session combinations; not verified exchange hours. */
    static String sessionBucket(long ms, com.xauusdpro99.session.TradingSessionEngine engine) {
        java.time.Instant instant=java.time.Instant.ofEpochMilli(ms);
        java.util.List<String> active=new java.util.ArrayList<>();
        for (com.xauusdpro99.session.TradingSessionEngine.Window w:engine.windows(instant))
            if (!w.name.contains("–") && !instant.isBefore(w.open) && instant.isBefore(w.close)
                    && !active.contains(w.name)) active.add(w.name);
        return active.isEmpty()?"OUTSIDE INDICATIVE SESSIONS":String.join("+",active);
    }
    private static void countBucket(java.util.Map<String,long[]> map,String key,String direction,boolean eligible,long count) {
        long[] v=map.computeIfAbsent(key,k->new long[4]);
        if (!eligible) v[2]+=count;
        else if ("BUY".equals(direction)) v[0]+=count;
        else if ("SELL".equals(direction)) v[1]+=count;
        else v[3]+=count;
    }
    private static void appendBuckets(StringBuilder out,String title,java.util.Map<String,long[]> map) {
        out.append(title).append("\n");
        for (java.util.Map.Entry<String,long[]> e:map.entrySet()) {
            long[] v=e.getValue();
            out.append(e.getKey()).append(" | BUY ").append(v[0]).append(" SELL ").append(v[1])
               .append(" BLOCKED ").append(v[2]).append(" OTHER ELIGIBLE ").append(v[3]).append("\n");
        }
    }
    public synchronized String distributionStatistics(long nowMs,int days) {
        if(days<1||days>31)throw new IllegalArgumentException("days");
        java.time.ZoneId zone=java.time.ZoneId.of("Asia/Jakarta");
        long start=java.time.Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
            .minusDays(days-1).atStartOfDay(zone).toInstant().toEpochMilli();
        java.util.Map<String,long[]> tf=new java.util.LinkedHashMap<>(),quality=new java.util.LinkedHashMap<>(),session=new java.util.TreeMap<>();
        for(com.xauusdpro99.data.candle.CandleTimeframe t:com.xauusdpro99.data.candle.CandleTimeframe.values())tf.put(t.name(),new long[4]);
        for(SignalScoringEngine.Quality q:SignalScoringEngine.Quality.values())quality.put(q.name(),new long[4]);
        com.xauusdpro99.session.TradingSessionEngine engine=new com.xauusdpro99.session.TradingSessionEngine();
        java.util.Map<Long,String> cache=new java.util.HashMap<>();
        long rows=0;
        try(android.database.Cursor c=getReadableDatabase().rawQuery(
            "SELECT timeframe,quality,direction,eligible,decided_at/60000,COUNT(*) FROM decisions WHERE decided_at>=? AND decided_at<=? GROUP BY 1,2,3,4,5",
            new String[]{Long.toString(start),Long.toString(nowMs)})){
            while(c.moveToNext()){
                String t=c.getString(0),q=c.getString(1),d=c.getString(2);
                boolean eligible=c.getInt(3)==1;
                long minute=c.getLong(4),n=c.getLong(5);
                countBucket(tf,tf.containsKey(t)?t:"UNKNOWN",d,eligible,n);
                countBucket(quality,quality.containsKey(q)?q:"UNKNOWN",d,eligible,n);
                String bucket=cache.computeIfAbsent(minute,m->sessionBucket(m*60000L,engine));
                countBucket(session,bucket,d,eligible,n);rows+=n;
            }
        }
        StringBuilder out=new StringBuilder("\nDISTRIBUSI KEPUTUSAN — WIB\n");
        out.append("Baris tercatat: ").append(rows).append(" | COVERAGE UNVERIFIED\n");
        appendBuckets(out,"TIMEFRAME",tf);appendBuckets(out,"KATEGORI SKOR",quality);
        appendBuckets(out,"SESI INDIKATIF (overlap dihitung sekali)",session);
        out.append("Sydney/Tokyo/London/New York mengikuti zona lokal dan DST; hari libur bursa belum diverifikasi. Nol baris bukan bukti nol sinyal.\n");
        return out.toString();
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
    /** Serialize restore, eligibility evaluation and persistence across helpers.
     * A fresh controller prevents failed writes from leaving phantom cooldown state.
     * Returns decisions only after the database transaction commits.
     */
    public synchronized List<SignalFrequencyController.Decision> processAtomically(
            List<SignalScoringEngine.Result> results, long nowMs) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            SignalFrequencyController controller = new SignalFrequencyController();
            restoreController(controller, nowMs);
            List<SignalFrequencyController.Decision> decisions = controller.process(results, nowMs);
            save(decisions);
            db.setTransactionSuccessful();
            return decisions;
        } finally { db.endTransaction(); }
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
