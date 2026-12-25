package com.xauusdpro99.data.prediction;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;
import com.xauusdpro99.data.candle.*;
import java.util.*;
import java.util.concurrent.*;

/** Prospective paired shadow audit. Separate from LIVE publication, voice, and trade decisions. */
final class AdaptiveDirectionAudit {
    private static final String TAG="AdaptiveDirectionAudit";
    private static final long TOL=15_000L, MISSING=7L*86_400_000L;
    private static final ThreadPoolExecutor DISK=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(128),r->new Thread(r,"adaptive-direction-audit"));
    static{DISK.allowCoreThreadTimeOut(true);}
    private static volatile Store store;
    private static volatile long nextQuoteEnd=Long.MAX_VALUE;
    private static final Map<String,Long> offered=new ConcurrentHashMap<>();
    private static long quoteSecond=-1;
    private AdaptiveDirectionAudit(){}
    static synchronized void initialize(Context c){if(store!=null)return;store=new Store(c,"xauusd_adaptive_direction_v1.db");submit(()->refreshEnd(store));}
    private static void refreshEnd(Store s){nextQuoteEnd=s.nextQuoteEnd();}
    private static boolean submit(Runnable work){if(store==null)return false;try{DISK.execute(()->{try{work.run();}catch(RuntimeException e){Log.w(TAG,"AUDIT_IO_FAILED",e);}});return true;}catch(RejectedExecutionException e){Log.w(TAG,"AUDIT_QUEUE_FULL");return false;}}
    private static boolean mark(String key,long v){Long old=offered.put(key,v);return old==null||old!=v;}
    // Called from the existing audit dialog's background reader only, never on the live path.
    static String report(){Store s=store;if(s==null)return "\nAudit adaptif: menunggu sampel berpasangan nyata.";try{return s.report();}catch(RuntimeException e){Log.w(TAG,"AUDIT_REPORT_FAILED",e);return "\nAudit adaptif: gagal dibaca.";}}
    static int[] predictions(CandleEngine.Snapshot snap,long cutoff,long now){return AdaptiveDirectionPair.predictions(snap,cutoff,now);}
    static void next(CandleForecastEngine.Forecast f,CandleEngine.Snapshot snap,long now){
        if(f==null||snap==null||snap.timeframe!=f.frame||f.generatedAt<f.targetOpen||now<f.generatedAt||now>=f.targetClose())return;
        record("NEXT_CLOSE",f.frame,f.model,f.direction.name(),f.targetOpen,f.generatedAt,f.targetClose(),0,predictions(snap,f.targetOpen,f.generatedAt));
    }
    static void m1(M1MinuteForecast.Reading r,CandleEngine.Snapshot snap,long now){
        if(r==null||snap==null||snap.timeframe!=CandleTimeframe.M1||r.dataStatus!=M1MinuteForecast.DataStatus.EVALUATED||!AdaptiveDirectionPair.directional(AdaptiveDirectionPair.dir(r.direction))||now<r.minuteOpenMs||now>=r.minuteOpenMs+60_000L)return;
        record(r.lateEstimate?"M1_LATE":"NEXT_CLOSE",CandleTimeframe.M1,r.model,r.direction,r.minuteOpenMs,now,r.minuteOpenMs+60_000L,r.anchor,predictions(snap,r.minuteOpenMs,now));
    }
    static void chart(CandleTimeframe tf,ChartTimeframeForecast.Reading r){
        if(r==null||!Double.isFinite(r.target))return;
        record("CHART_END",tf,r.model,r.direction.name(),r.generatedAt,r.generatedAt,r.expiresAt,r.anchor,r.shadows);
    }
    private static boolean quoteKind(String kind){return "CHART_END".equals(kind)||"M1_LATE".equals(kind);}
    private static void record(String kind,CandleTimeframe tf,String model,String inc,long window,long issued,long ends,double anchor,int[] shadows){
        if(store==null||tf==null||model==null||issued<=0||window<=0||issued<window||ends<=issued||shadows==null||
            (quoteKind(kind)&&(!Double.isFinite(anchor)||anchor<=0)))return;
        String key="record:"+kind+":"+tf;if(!mark(key,window))return;String encoded=AdaptiveDirectionPair.encode(shadows);
        if(!submit(()->{Store s=store;s.insert(kind,tf,model,AdaptiveDirectionPair.dir(inc),window,issued,ends,anchor,encoded);if(quoteKind(kind))refreshEnd(s);} ))offered.remove(key,window);
    }
    static void observeClosed(CandleEngine.Snapshot snap,long now){
        if(store==null||snap==null||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||snap.lastResponseAtMs<=0||snap.lastResponseAtMs>now||snap.closed.isEmpty())return;
        Candle last=snap.closed.get(snap.closed.size()-1);if(!AdaptiveDirectionPair.nativeBar(last,snap.timeframe,now))return;
        String key="settle:"+snap.timeframe;if(!mark(key,last.openTimeMs))return;
        List<Candle> copy=new ArrayList<>(snap.closed);CandleTimeframe tf=snap.timeframe;
        if(!submit(()->store.settleClosed(tf,copy,now)))offered.remove(key,last.openTimeMs);
    }
    static synchronized void observeQuote(Long source,long now,double mid){
        if(store==null||source==null||source<=0||source>now||now-source>TOL||!Double.isFinite(mid)||mid<=0||source<nextQuoteEnd)return;
        long second=source/1000L;if(second<=quoteSecond)return;
        if(submit(()->{Store s=store;s.settleQuote(source,now,mid);refreshEnd(s);}))quoteSecond=second;
    }
    static final class Store extends SQLiteOpenHelper {
        Store(Context c,String name){super(c.getApplicationContext(),name,null,1);}
        @Override public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE pair(kind TEXT NOT NULL,frame TEXT NOT NULL,model TEXT NOT NULL,window INTEGER NOT NULL,issued INTEGER NOT NULL,ends INTEGER NOT NULL,anchor REAL NOT NULL,inc INTEGER NOT NULL,candidates TEXT NOT NULL,chosen INTEGER NOT NULL,shadow INTEGER NOT NULL,actual INTEGER,settled_at INTEGER,PRIMARY KEY(kind,frame,window))");db.execSQL("CREATE INDEX pair_pending ON pair(kind,frame,ends,actual)");}
        @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){}
        void insert(String kind,CandleTimeframe tf,String model,int inc,long window,long issued,long ends,double anchor,String candidates){
            SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{
                AdaptiveDirectionPair.Stats[] prior=new AdaptiveDirectionPair.Stats[AdaptiveDirectionPair.MODELS];for(int i=0;i<prior.length;i++)prior[i]=new AdaptiveDirectionPair.Stats();
                try(Cursor c=db.rawQuery("SELECT inc,candidates,actual FROM pair WHERE kind=? AND frame=? AND model=? AND actual BETWEEN -1 AND 1 AND ends<=? AND settled_at<=? ORDER BY window DESC LIMIT 300",new String[]{kind,tf.name(),model,Long.toString(issued),Long.toString(issued)})){
                    while(c.moveToNext())for(int i=0;i<prior.length;i++)prior[i].add(c.getInt(0),AdaptiveDirectionPair.at(c.getString(1),i),c.getInt(2));}
                int[] p=new int[prior.length];for(int i=0;i<p.length;i++)p[i]=AdaptiveDirectionPair.at(candidates,i);int chosen=AdaptiveDirectionPair.choose(prior,p);
                ContentValues v=new ContentValues();v.put("kind",kind);v.put("frame",tf.name());v.put("model",model);v.put("window",window);v.put("issued",issued);v.put("ends",ends);v.put("anchor",Double.isFinite(anchor)?anchor:0d);v.put("inc",inc);v.put("candidates",candidates);v.put("chosen",chosen);v.put("shadow",p[chosen]);
                db.insertWithOnConflict("pair",null,v,SQLiteDatabase.CONFLICT_IGNORE);
                db.execSQL("DELETE FROM pair WHERE kind=? AND frame=? AND window IN (SELECT window FROM pair WHERE kind=? AND frame=? ORDER BY window DESC LIMIT -1 OFFSET 1000)",new Object[]{kind,tf.name(),kind,tf.name()});db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }
        void settleClosed(CandleTimeframe tf,List<Candle> bars,long now){
            Map<Long,Candle> actual=new HashMap<>();for(Candle c:bars){if(!AdaptiveDirectionPair.nativeBar(c,tf,now))continue;if(actual.put(c.openTimeMs,c)!=null)return;}
            SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{
                try(Cursor c=db.rawQuery("SELECT window,ends FROM pair WHERE kind='NEXT_CLOSE' AND frame=? AND actual IS NULL AND ends<=?",new String[]{tf.name(),Long.toString(now)})){
                    while(c.moveToNext()){Candle b=actual.get(c.getLong(0));if(b!=null&&b.closeTimeMs()==c.getLong(1))settle(db,"NEXT_CLOSE",tf.name(),c.getLong(0),AdaptiveDirectionPair.actual(b),now);}}
                ContentValues v=new ContentValues();v.put("actual",2);v.put("settled_at",now);db.update("pair",v,"kind='NEXT_CLOSE' AND frame=? AND actual IS NULL AND ends<?",new String[]{tf.name(),Long.toString(now-MISSING)});db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }
        private static void settle(SQLiteDatabase db,String kind,String frame,long window,int outcome,long now){ContentValues v=new ContentValues();v.put("actual",outcome);v.put("settled_at",now);db.update("pair",v,"kind=? AND frame=? AND window=? AND actual IS NULL",new String[]{kind,frame,Long.toString(window)});}
        void settleQuote(long source,long now,double mid){SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{
            try(Cursor c=db.rawQuery("SELECT kind,frame,window,anchor FROM pair WHERE kind IN ('CHART_END','M1_LATE') AND actual IS NULL AND ends<=? AND ends>=?",new String[]{Long.toString(source),Long.toString(source-TOL)})){
                while(c.moveToNext()){double d=mid-c.getDouble(3);settle(db,c.getString(0),c.getString(1),c.getLong(2),d>=.02?1:d<=-.02?-1:0,now);}}
            ContentValues v=new ContentValues();v.put("actual",2);v.put("settled_at",now);db.update("pair",v,"kind IN ('CHART_END','M1_LATE') AND actual IS NULL AND ends<?",new String[]{Long.toString(source-TOL)});db.setTransactionSuccessful();
        }finally{db.endTransaction();}}
        long nextQuoteEnd(){try(Cursor c=getReadableDatabase().rawQuery("SELECT MIN(ends) FROM pair WHERE kind IN ('CHART_END','M1_LATE') AND actual IS NULL",null)){return c.moveToFirst()&&!c.isNull(0)?c.getLong(0):Long.MAX_VALUE;}}
        String report(){StringBuilder out=new StringBuilder("\nAUDIT ADAPTIF BERPASANGAN (shadow)\nPrediksi produksi vs kandidat terkunci sebelum hasil; model dan horizon terpisah. Kandidat dipilih hanya dari hasil yang sudah diterima saat terbit. DOJI/MIXED tanpa prediksi arah dihitung abstain; aktual doji salah untuk prediksi arah. M1 dan chart hanya prediksi arah yang diterbitkan; cakupan diukur dalam sampel yang tercatat. Tidak mengubah sinyal atau menjamin profit.\n");
            Map<String,AdaptiveDirectionPair.Stats> by=new LinkedHashMap<>();Map<String,int[]> unavailable=new LinkedHashMap<>();
            try(Cursor c=getReadableDatabase().rawQuery("SELECT kind,frame,model,inc,shadow,actual FROM pair ORDER BY kind,frame,model",null)){
                while(c.moveToNext()){String k=c.getString(0)+" "+c.getString(1)+" ["+c.getString(2)+"]";AdaptiveDirectionPair.Stats st=by.get(k);if(st==null){st=new AdaptiveDirectionPair.Stats();by.put(k,st);unavailable.put(k,new int[2]);}
                    if(c.isNull(5)){unavailable.get(k)[0]++;continue;}int actual=c.getInt(5);if(actual==2){unavailable.get(k)[1]++;continue;}st.add(c.getInt(3),c.getInt(4),actual);}}
            if(by.isEmpty())out.append("Belum ada sampel nyata.\n");else for(Map.Entry<String,AdaptiveDirectionPair.Stats> e:by.entrySet()){int[] n=unavailable.get(e.getKey());out.append(e.getKey()).append('\n').append(e.getValue().report()).append(" • menunggu ").append(n[0]).append(" • hilang ").append(n[1]).append('\n');}return out.toString();
        }
    }
}
