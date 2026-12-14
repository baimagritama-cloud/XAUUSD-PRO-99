package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
import android.database.Cursor;
import java.util.*;

/** Read back validated staged bars in timestamp order, without live promotion. */
public final class LocalHistoryReadback {
    private LocalHistoryReadback() {}
    public static List<LocalHistoryCandidate.Bar> read(SQLiteDatabase db,String source,int seconds,int limit) {
        if(source==null || seconds<=0 || limit<=0 || limit>600000) throw new IllegalArgumentException();
        try(Cursor schema=db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name='local_history_candidate'",null)) {
            if(!schema.moveToFirst()) return Collections.emptyList();
        }
        List<LocalHistoryCandidate.Bar> out=new ArrayList<>();
        try(Cursor c=db.rawQuery("SELECT ts,o,h,l,c,ao,ah,al,ac FROM local_history_candidate WHERE source=? AND seconds=? ORDER BY ts DESC LIMIT ?",new String[]{source,Integer.toString(seconds),Integer.toString(limit)})) {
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
