package com.xauusdpro99.data.history;

import android.content.Context;
import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.database.Cursor;

public final class HistoricalQuarantineStore extends SQLiteOpenHelper {
    public static final String DATABASE="historical_quarantine.db";
    public HistoricalQuarantineStore(Context context) { super(context.getApplicationContext(),DATABASE,null,2); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE audit_events (id INTEGER PRIMARY KEY AUTOINCREMENT, dataset TEXT NOT NULL, digest TEXT NOT NULL, locator TEXT NOT NULL, evidence TEXT NOT NULL, validator TEXT NOT NULL, audited_at INTEGER NOT NULL, reasons TEXT NOT NULL, decision TEXT NOT NULL)");
        db.execSQL("CREATE INDEX audit_lookup ON audit_events(dataset,digest,locator,id)");
        addProvenance(db);
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion) {
        if(oldVersion==1 && newVersion==2) { addProvenance(db); return; }
        throw new IllegalStateException("Explicit quarantine migration required");
    }
    private static void addProvenance(SQLiteDatabase db) {
        for(String field: new String[]{"provider","source_url","dataset_version","raw_timestamp","timestamp_unit","timeframe","quote_side","retrieved_at"}) db.execSQL("ALTER TABLE audit_events ADD COLUMN "+field+" TEXT");
    }
    public long append(HistoricalQuarantineEngine.Event e) { return append(e,null); }
    public long append(HistoricalQuarantineEngine.Event e, Provenance p) {
        ContentValues v=new ContentValues();
        v.put("dataset",e.dataset); v.put("digest",e.digest); v.put("locator",e.locator);
        v.put("evidence",e.evidence); v.put("validator",e.version); v.put("audited_at",e.auditedAt);
        v.put("reasons",e.reasonCodes()); v.put("decision",e.decision.name());
        if(p!=null) for(int i=0;i<Provenance.FIELDS.length;i++) v.put(Provenance.FIELDS[i],p.values[i]);
        return getWritableDatabase().insertOrThrow("audit_events",null,v);
    }
    public static final class Provenance {
        private static final String[] FIELDS={"provider","source_url","dataset_version","raw_timestamp","timestamp_unit","timeframe","quote_side","retrieved_at"};
        private final String[] values;
        public Provenance(String provider,String url,String datasetVersion,String rawTimestamp,String unit,String timeframe,String side,String retrievedAt) {
            values=new String[]{provider,url,datasetVersion,rawTimestamp,unit,timeframe,side,retrievedAt};
            for(String v:values) if(v==null||v.trim().isEmpty()) throw new IllegalArgumentException("missing metadata; use UNKNOWN explicitly");
            if(!"UNKNOWN".equals(url)) {
                java.net.URI u=java.net.URI.create(url);
                if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||u.getRawQuery()!=null||u.getRawFragment()!=null) throw new IllegalArgumentException("public HTTPS source URL without credentials/query");
            }
            if(!java.util.Arrays.asList("BID","ASK","MID","BID_ASK","UNKNOWN").contains(side)) throw new IllegalArgumentException("quote side");
        }
    }
    public ContentValues readProvenance(long id) {
        try(Cursor c=getReadableDatabase().query("audit_events",Provenance.FIELDS,"id=?",new String[]{Long.toString(id)},null,null,null)) {
            if(!c.moveToFirst()) throw new IllegalArgumentException("unknown event");
            ContentValues v=new ContentValues();
            for(int i=0;i<Provenance.FIELDS.length;i++) if(c.isNull(i)) v.putNull(Provenance.FIELDS[i]); else v.put(Provenance.FIELDS[i],c.getString(i));
            return v;
        }
    }
    public long count() {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM audit_events",null)) {
            if(!c.moveToFirst()) throw new IllegalStateException("count unavailable");
            return c.getLong(0);
        }
    }
}
