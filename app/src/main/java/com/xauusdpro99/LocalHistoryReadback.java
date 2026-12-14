package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
import android.database.Cursor;
import java.util.*;

/** Read back validated staged bars in timestamp order, without live promotion. */
public final class LocalHistoryReadback {
    private LocalHistoryReadback() {}
    public static List<LocalHistoryCandidate.Bar> read(SQLiteDatabase db,String source,int seconds,int limit) {
        return readThrough(db,source,seconds,limit,Long.MAX_VALUE);
    }
    public static List<LocalHistoryCandidate.Bar> readClosed(SQLiteDatabase db,String source,int seconds,int limit,long nowSeconds) {
        if(nowSeconds<=0 || seconds<=0)throw new IllegalArgumentException();
        return readThrough(db,source,seconds,limit,nowSeconds-seconds);
    }
    private static List<LocalHistoryCandidate.Bar> readThrough(SQLiteDatabase db,String source,int seconds,int limit,long maxOpen) {
        if(source==null || seconds<=0 || limit<=0 || limit>600000) throw new IllegalArgumentException();
        try(Cursor schema=db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name='local_history_candidate'",null)) {
            if(!schema.moveToFirst()) return Collections.emptyList();
        }
        List<LocalHistoryCandidate.Bar> out=new ArrayList<>();
        try(Cursor c=db.rawQuery("SELECT ts,o,h,l,c,ao,ah,al,ac FROM local_history_candidate WHERE source=? AND seconds=? AND ts<=? ORDER BY ts DESC LIMIT ?",new String[]{source,Integer.toString(seconds),Long.toString(maxOpen),Integer.toString(limit)})) {
            while(c.moveToNext()) {
                double[] p=new double[8];
                for(int i=0;i<8;i++) p[i]=c.getDouble(i+1);
                out.add(new LocalHistoryCandidate.Bar(c.getLong(0),p));
            }
        }
        Collections.reverse(out);
        return Collections.unmodifiableList(out);
    }
}
