package com.xauusdpro99.data.history;

import android.content.Context;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/** Isolated review storage. Never exposes candles to the trading engine. */
public final class HistoricalStagingStore extends SQLiteOpenHelper {
    public static final String DATABASE="historical_staging.db";
    public HistoricalStagingStore(Context c){super(c.getApplicationContext(),DATABASE,null,3);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE candidates (id INTEGER PRIMARY KEY, digest TEXT NOT NULL, locator TEXT NOT NULL, timeframe TEXT NOT NULL, open_ms INTEGER NOT NULL, close_ms INTEGER NOT NULL, o REAL NOT NULL, h REAL NOT NULL, l REAL NOT NULL, c REAL NOT NULL, state TEXT NOT NULL CHECK(state='HOLD'), UNIQUE(digest,locator))");
        addReviewMetadata(db);
        addProvenance(db);
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){if(oldVersion>=1&&oldVersion<=2&&newVersion==3){if(oldVersion==1)addReviewMetadata(db);addProvenance(db);return;}throw new IllegalStateException("Explicit staging migration required");}
    private static void addReviewMetadata(SQLiteDatabase db){
        db.execSQL("ALTER TABLE candidates ADD COLUMN provider TEXT");
        db.execSQL("ALTER TABLE candidates ADD COLUMN quote_side TEXT");
        db.execSQL("CREATE INDEX candidate_bucket ON candidates(timeframe,open_ms,quote_side)");
    }
    private static void addProvenance(SQLiteDatabase db){
        for(String field:new String[]{"source_url","dataset_version","raw_timestamp","timestamp_unit","retrieved_at","comparison"})db.execSQL("ALTER TABLE candidates ADD COLUMN "+field+" TEXT");
    }
    public static final class Metadata {
        public final String provider,side,url,version,retrievedAt,unit;
        public Metadata(String provider,String side,String url,String version,String retrievedAt,String unit){
            this.provider=provider;this.side=side;this.url=url;this.version=version;this.retrievedAt=retrievedAt;this.unit=unit;
        }
        private void validate(long now){
            for(String x:new String[]{provider,side,url,version,retrievedAt,unit})if(x==null||x.trim().isEmpty()||"UNKNOWN".equalsIgnoreCase(x.trim()))throw new IllegalArgumentException("metadata required");
            java.net.URI u=java.net.URI.create(url);
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||u.getRawQuery()!=null||u.getRawFragment()!=null)throw new IllegalArgumentException("source URL");
            if(!java.util.Arrays.asList("seconds","milliseconds").contains(unit)||!retrievedAt.endsWith("Z"))throw new IllegalArgumentException("timestamp metadata");
            long retrieved=java.time.Instant.parse(retrievedAt).toEpochMilli();
            if(retrieved<=0||retrieved>now)throw new IllegalArgumentException("retrieval time");
        }
    }
    public static final class ProvenanceRow {
        public final Row row;
        public final long rawTimestamp;
        public ProvenanceRow(Row row,long rawTimestamp){this.row=row;this.rawTimestamp=rawTimestamp;}
    }
    /** Metadata and comparison are persisted atomically; all candidates remain HOLD. */
    public int stageProvenanceBatch(String digest,Metadata metadata,long now,java.util.List<ProvenanceRow> rows){
        if(metadata==null||rows==null||rows.isEmpty()||rows.size()>1000)throw new IllegalArgumentException("batch metadata");
        metadata.validate(now);
        java.util.List<ProvenanceRow> snapshot=new java.util.ArrayList<>(rows);
        if(snapshot.isEmpty()||snapshot.size()>1000)throw new IllegalArgumentException("batch size");
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            for(ProvenanceRow entry:snapshot){
                if(entry==null||entry.row==null)throw new IllegalArgumentException("row");
                Row row=entry.row;
                long normalized="seconds".equals(metadata.unit)?Math.multiplyExact(entry.rawTimestamp,1000L):entry.rawTimestamp;
                if(normalized!=row.open||java.time.Instant.parse(metadata.retrievedAt).toEpochMilli()<row.close)throw new IllegalArgumentException("timestamp mismatch");
                Comparison comparison=stageCompared("XAUUSD",metadata.provider,metadata.side,digest,row.locator,row.tf,row.open,row.close,now,row.o,row.h,row.l,row.c);
                ContentValues v=new ContentValues();v.put("source_url",metadata.url);v.put("dataset_version",metadata.version);v.put("raw_timestamp",Long.toString(entry.rawTimestamp));v.put("timestamp_unit",metadata.unit);v.put("retrieved_at",metadata.retrievedAt);v.put("comparison",comparison.name());
                if(db.update("candidates",v,"digest=? AND locator=?",new String[]{digest,row.locator})!=1)throw new IllegalStateException("provenance update");
            }
            db.setTransactionSuccessful();return snapshot.size();
        }finally{db.endTransaction();}
    }
    /** Atomic bounded dataset submission, not a streaming importer. No production writes. */
    public int stageDataset(String digest,Metadata metadata,long now,java.util.List<ProvenanceRow> rows){
        if(rows==null||rows.isEmpty()||rows.size()>10000)throw new IllegalArgumentException("dataset size");
        java.util.List<ProvenanceRow> snapshot=new java.util.ArrayList<>(rows);
        if(snapshot.isEmpty()||snapshot.size()>10000)throw new IllegalArgumentException("dataset size");
        SQLiteDatabase db=getWritableDatabase();
        if(db.inTransaction())throw new IllegalStateException("dataset must own transaction");
        db.beginTransaction();
        try{
            int total=0;
            for(int start=0;start<snapshot.size();start+=1000){
                total+=stageProvenanceBatch(digest,metadata,now,snapshot.subList(start,Math.min(start+1000,snapshot.size())));
            }
            if(total!=snapshot.size())throw new IllegalStateException("incomplete dataset");
            db.setTransactionSuccessful();return total;
        }finally{db.endTransaction();}
    }
    public enum Comparison { FIRST_HELD, IDENTICAL_HELD, CONFLICT_HELD, INCOMPARABLE_HELD }
    /** Retains all evidence; never chooses a production candle. XAUUSD only. */
    public Comparison stageCompared(String instrument,String provider,String side,String digest,String locator,String tf,long open,long close,long now,double o,double h,double l,double c){
        if(!"XAUUSD".equals(instrument)||provider==null||provider.trim().isEmpty()||"UNKNOWN".equalsIgnoreCase(provider.trim())||
           !java.util.Arrays.asList("BID","ASK","MID").contains(side))throw new IllegalArgumentException("explicit instrument, provider and quote side required");
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{
            long id=stage(HistoricalImportGate.Decision.HOLD,digest,locator,tf,open,close,now,o,h,l,c);
            Comparison result=Comparison.FIRST_HELD;
            try(Cursor q=db.rawQuery("SELECT provider,quote_side,o,h,l,c FROM candidates WHERE timeframe=? AND open_ms=? AND id<>?",new String[]{tf,Long.toString(open),Long.toString(id)})){
                while(q.moveToNext()){
                    if(q.isNull(0)||!side.equals(q.getString(1))){
                        if(result==Comparison.FIRST_HELD)result=Comparison.INCOMPARABLE_HELD;
                    }else if(q.getDouble(2)!=o||q.getDouble(3)!=h||q.getDouble(4)!=l||q.getDouble(5)!=c){
                        result=Comparison.CONFLICT_HELD;
                    }else if(result!=Comparison.CONFLICT_HELD)result=Comparison.IDENTICAL_HELD;
                }
            }
            ContentValues v=new ContentValues();v.put("provider",provider);v.put("quote_side",side);v.put("comparison",result.name());
            if(db.update("candidates",v,"id=?",new String[]{Long.toString(id)})!=1)throw new IllegalStateException("metadata update");
            db.setTransactionSuccessful();return result;
        }finally{db.endTransaction();}
    }
    public long stage(HistoricalImportGate.Decision decision,String digest,String locator,String tf,long open,long close,long now,double o,double h,double l,double c){
        if(decision!=HistoricalImportGate.Decision.HOLD || digest==null || !digest.matches("[0-9a-f]{64}") || locator==null || locator.trim().isEmpty()) throw new IllegalArgumentException("held candidate identity required");
        long duration;
        if(tf==null)throw new IllegalArgumentException("timeframe");
        switch(tf){
            case "M1":duration=60000L;break;case "M2":duration=120000L;break;case "M3":duration=180000L;break;
            case "M5":duration=300000L;break;case "M15":duration=900000L;break;case "M30":duration=1800000L;break;
            case "H1":duration=3600000L;break;case "H4":duration=14400000L;break;case "H8":duration=28800000L;break;
            case "H12":duration=43200000L;break;case "D1":duration=86400000L;break;case "W1":duration=604800000L;break;
            default:throw new IllegalArgumentException("timeframe");
        }
        if(open<=0||close<=open||close-open!=duration||close>now||Math.floorMod(open+(tf.equals("W1")?345600000L:0),duration)!=0)throw new IllegalArgumentException("closed UTC bucket required");
        for(double v:new double[]{o,h,l,c})if(Double.isNaN(v)||Double.isInfinite(v)||v<=0)throw new IllegalArgumentException("price");
        if(h<Math.max(o,c)||l>Math.min(o,c)||h<l)throw new IllegalArgumentException("OHLC");
        ContentValues v=new ContentValues();v.put("digest",digest);v.put("locator",locator);v.put("timeframe",tf);v.put("open_ms",open);v.put("close_ms",close);v.put("o",o);v.put("h",h);v.put("l",l);v.put("c",c);v.put("state","HOLD");
        return getWritableDatabase().insertOrThrow("candidates",null,v);
    }
    public static final class Row {
        public final String locator,tf;
        public final long open,close;
        public final double o,h,l,c;
        public Row(String locator,String tf,long open,long close,double o,double h,double l,double c){
            this.locator=locator;this.tf=tf;this.open=open;this.close=close;this.o=o;this.h=h;this.l=l;this.c=c;
        }
    }
    /** Atomic held-only batch; maximum 1000 rows per transaction. */
    public int stageBatch(HistoricalImportGate.Decision decision,String digest,long now,java.util.List<Row> rows){
        if(rows==null||rows.isEmpty()||rows.size()>1000)throw new IllegalArgumentException("batch size");
        java.util.List<Row> snapshot=new java.util.ArrayList<>(rows);
        if(snapshot.isEmpty()||snapshot.size()>1000)throw new IllegalArgumentException("batch size");
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            for(Row row:snapshot){
                if(row==null)throw new IllegalArgumentException("null row");
                stage(decision,digest,row.locator,row.tf,row.open,row.close,now,row.o,row.h,row.l,row.c);
            }
            db.setTransactionSuccessful();
            return snapshot.size();
        } finally {db.endTransaction();}
    }
    public long count(){try(Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM candidates",null)){if(!c.moveToFirst())throw new IllegalStateException();return c.getLong(0);}}
}
