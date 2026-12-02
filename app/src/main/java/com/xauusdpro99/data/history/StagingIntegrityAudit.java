package com.xauusdpro99.data.history;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.DatabaseErrorHandler;
import java.io.File;
import java.util.*;
import com.xauusdpro99.data.candle.CandleTimeframe;

/** Read-only advisory audit. Never repairs or deletes evidence. */
public final class StagingIntegrityAudit {
    private StagingIntegrityAudit(){}
    public enum Result { HELD_VALID, HOLD_SCHEMA, HOLD_STORAGE, HOLD_ROW, HOLD_METADATA }
    private static boolean ok(SQLiteDatabase db,String sql){
        try(Cursor c=db.rawQuery(sql,null)){return c.moveToFirst()&&"ok".equals(c.getString(0))&&!c.moveToNext();}
    }
    public static Result inspect(File file,long now){
        if(file==null||!file.isFile()||now<=0)return Result.HOLD_STORAGE;
        // Override Android's default corruption handler, which may delete files.
        try(SQLiteDatabase db=SQLiteDatabase.openDatabase(file.getPath(),null,SQLiteDatabase.OPEN_READONLY,(DatabaseErrorHandler) broken -> {})){
            if(!ok(db,"PRAGMA quick_check")||!ok(db,"PRAGMA integrity_check"))return Result.HOLD_STORAGE;
            if(db.getVersion()!=3)return Result.HOLD_SCHEMA;
            Set<String> columns=new HashSet<>();
            try(Cursor q=db.rawQuery("PRAGMA table_info(candidates)",null)){while(q.moveToNext())columns.add(q.getString(1));}
            if(!columns.equals(new HashSet<>(Arrays.asList("id","digest","locator","timeframe","open_ms","close_ms","o","h","l","c","state","provider","quote_side","source_url","dataset_version","raw_timestamp","timestamp_unit","retrieved_at","comparison"))))return Result.HOLD_SCHEMA;
            boolean bucket=false,unique=false;
            try(Cursor q=db.rawQuery("PRAGMA index_list(candidates)",null)){
                while(q.moveToNext()){
                    String name=q.getString(1);
                    List<String> keys=new ArrayList<>();
                    try(Cursor k=db.rawQuery("PRAGMA index_info('"+name.replace("'","''")+"')",null)){while(k.moveToNext())keys.add(k.getString(2));}
                    if("candidate_bucket".equals(name)&&keys.equals(Arrays.asList("timeframe","open_ms","quote_side")))bucket=true;
                    if(q.getInt(2)==1&&q.getInt(4)==0&&keys.equals(Arrays.asList("digest","locator")))unique=true;
                }
            }
            if(!bucket||!unique)return Result.HOLD_SCHEMA;
            try(Cursor q=db.rawQuery("SELECT digest,locator,timeframe,open_ms,close_ms,o,h,l,c,state,provider,quote_side,source_url,dataset_version,raw_timestamp,timestamp_unit,retrieved_at,comparison FROM candidates",null)){
                while(q.moveToNext()){
                    try{
                        if(!q.getString(0).matches("[0-9a-f]{64}")||q.getString(1).trim().isEmpty()||!"HOLD".equals(q.getString(9)))return Result.HOLD_ROW;
                        CandleTimeframe tf=CandleTimeframe.valueOf(q.getString(2));
                        long t=q.getLong(3),end=q.getLong(4);
                        if(t<=0||!tf.isAligned(t)||Math.addExact(t,tf.durationMs)!=end||end>now)return Result.HOLD_ROW;
                        for(int i=5;i<=8;i++)if((q.getType(i)!=Cursor.FIELD_TYPE_FLOAT&&q.getType(i)!=Cursor.FIELD_TYPE_INTEGER)||!Double.isFinite(q.getDouble(i))||q.getDouble(i)<=0)return Result.HOLD_ROW;
                        if(q.getDouble(6)<Math.max(q.getDouble(5),q.getDouble(8))||q.getDouble(7)>Math.min(q.getDouble(5),q.getDouble(8)))return Result.HOLD_ROW;
                        for(int i=10;i<=17;i++)if(q.isNull(i)||q.getString(i).trim().isEmpty()||"UNKNOWN".equalsIgnoreCase(q.getString(i).trim()))return Result.HOLD_METADATA;
                        if(!Arrays.asList("BID","ASK","MID").contains(q.getString(11)))return Result.HOLD_METADATA;
                        java.net.URI u=java.net.URI.create(q.getString(12));
                        if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||u.getRawQuery()!=null||u.getRawFragment()!=null)return Result.HOLD_METADATA;
                        long raw=Long.parseLong(q.getString(14));String unit=q.getString(15);
                        if(!Arrays.asList("seconds","milliseconds").contains(unit)||("seconds".equals(unit)?Math.multiplyExact(raw,1000L):raw)!=t)return Result.HOLD_METADATA;
                        long retrieved=java.time.Instant.parse(q.getString(16)).toEpochMilli();
                        if(!q.getString(16).endsWith("Z")||retrieved<end||retrieved>now)return Result.HOLD_METADATA;
                        HistoricalStagingStore.Comparison.valueOf(q.getString(17));
                    }catch(RuntimeException invalid){return Result.HOLD_ROW;}
                }
            }
            return Result.HELD_VALID;
        }catch(RuntimeException unavailable){return Result.HOLD_STORAGE;}
    }
}
