package com.xauusdpro99.notification;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;
import com.google.gson.Gson;
import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Separate, bounded audit database. Failure never blocks or changes market alert publication. */
public final class MarketReplayStore extends SQLiteOpenHelper {
    private static final Gson JSON=new Gson();
    private static final int RETAIN=200;
    private static final ThreadPoolExecutor DISK=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(64),r->new Thread(r,"market-replay-audit"));
    private static final java.util.concurrent.atomic.AtomicLong LAST_OBSERVE=new java.util.concurrent.atomic.AtomicLong();
    static {DISK.allowCoreThreadTimeOut(true);}
    private static MarketReplayStore instance;
    private static synchronized MarketReplayStore db(Context c){
        if(instance==null)instance=new MarketReplayStore(c.getApplicationContext());
        return instance;
    }
    private MarketReplayStore(Context c){this(c,"xauusd_market_replay.db");}
    MarketReplayStore(Context c,String name){super(c,name,null,1);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE replay (notification_id INTEGER PRIMARY KEY,payload TEXT NOT NULL,after_count INTEGER NOT NULL DEFAULT 0)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){}
    private static boolean submit(Runnable action){
        try{DISK.execute(()->{try{action.run();}catch(RuntimeException e){Log.w("MarketReplay","REPLAY_AUDIT_FAILURE",e);}});return true;}
        catch(RejectedExecutionException e){Log.w("MarketReplay","REPLAY_QUEUE_FULL");return false;}
    }
    public static void record(Context c,long id,MarketAlertEngine.Alert alert,MarketAlertEngine.Input input,long at){
        if(id<=0||alert==null||input==null)return;
        Context app=c.getApplicationContext();
        submit(()->{
            CandleTimeframe tf;
            try{tf=CandleTimeframe.valueOf(alert.timeframe);}catch(IllegalArgumentException ex){return;}
            CandleEngine.Snapshot snap=input.candles.get(tf);
            if(snap==null)return;
            MarketReplay replay=MarketReplay.capture(tf,at,alert.timestampMs,alert.price,indicator(input.indicators.get(tf)),snap.source+" | "+snap.kind+" | "+snap.sourceStatus,snap.closed);
            if(replay!=null)db(app).save(id,replay,true);
        });
    }
    private static String metric(Double value){return value==null||!Double.isFinite(value)?"--":String.format(Locale.US,"%.2f",value);}
    private static String indicator(IndicatorEngine.Result r){
        if(r==null)return "Indikator saat pencatatan tidak tersedia.";
        return "Status: "+r.validity+" | Bias: "+r.bias+" | Candle: "+r.closedBars+
            "\nRSI14 "+metric(r.rsi14)+" | Momentum14 "+metric(r.momentum14)+" | ADX14 "+metric(r.adx14)+
            "\n+DI "+metric(r.plusDi14)+" | -DI "+metric(r.minusDi14)+" | ATR14 "+metric(r.atr14)+
            "\nEMA10 "+metric(r.ema10)+" | EMA20 "+metric(r.ema20)+" | EMA50 "+metric(r.ema50)+
            "\nEMA100 "+metric(r.ema100)+" | EMA200 "+metric(r.ema200)+
            "\nIchimoku Tenkan "+metric(r.tenkan9)+" | Kijun "+metric(r.kijun26)+" | Senkou A "+metric(r.senkouA)+" | B "+metric(r.senkouB52)+
            "\nPivot "+metric(r.pivot)+" | Support "+r.swingSupports+" | Resistance "+r.swingResistances;
    }
    void save(long id,MarketReplay replay,boolean initial){
        SQLiteDatabase database=getWritableDatabase();
        ContentValues values=new ContentValues();values.put("payload",JSON.toJson(replay));values.put("after_count",replay.after.size());
        if(initial){
            values.put("notification_id",id);
            database.insertWithOnConflict("replay",null,values,SQLiteDatabase.CONFLICT_IGNORE);
            database.execSQL("DELETE FROM replay WHERE notification_id NOT IN (SELECT notification_id FROM replay ORDER BY notification_id DESC LIMIT "+RETAIN+")");
        }else database.update("replay",values,"notification_id=?",new String[]{Long.toString(id)});
    }
    private static MarketReplay decode(String value){
        try{MarketReplay r=JSON.fromJson(value,MarketReplay.class);return r!=null&&r.valid()?r:null;}
        catch(RuntimeException e){return null;}
    }
    public static void observe(Context c,Map<CandleTimeframe,CandleEngine.Snapshot> data,long now){
        long previous=LAST_OBSERVE.get();
        if(now-previous<30_000L||!LAST_OBSERVE.compareAndSet(previous,now)||data==null||data.isEmpty())return;
        Context app=c.getApplicationContext();
        Map<CandleTimeframe,CandleEngine.Snapshot> snapshot=new EnumMap<>(CandleTimeframe.class);snapshot.putAll(data);
        if(!submit(()->db(app).updatePending(snapshot,now)))LAST_OBSERVE.compareAndSet(now,previous);
    }
    void updatePending(Map<CandleTimeframe,CandleEngine.Snapshot> data,long now){
        Map<Long,MarketReplay> updates=new HashMap<>();
        try(Cursor rows=getReadableDatabase().query("replay",new String[]{"notification_id","payload"},"after_count<?",new String[]{Integer.toString(MarketReplay.AFTER_LIMIT)},null,null,null)){
            while(rows.moveToNext()){
                MarketReplay r=decode(rows.getString(1));
                if(r==null)continue;
                CandleEngine.Snapshot snap=data.get(r.frame);
                if(snap==null)continue;
                MarketReplay next=r.withObserved(snap.closed,now);
                if(next!=r)updates.put(rows.getLong(0),next);
            }
        }
        for(Map.Entry<Long,MarketReplay> entry:updates.entrySet())save(entry.getKey(),entry.getValue(),false);
    }
    MarketReplay load(long id){
        try(Cursor cursor=getReadableDatabase().query("replay",new String[]{"payload"},"notification_id=?",new String[]{Long.toString(id)},null,null,null)){
            return cursor.moveToFirst()?decode(cursor.getString(0)):null;
        }
    }
    public static void read(Context c,long id,Consumer<MarketReplay> result){
        Context app=c.getApplicationContext();
        if(!submit(()->{
            MarketReplay r=null;
            try{r=db(app).load(id);}catch(RuntimeException e){Log.w("MarketReplay","REPLAY_READ_FAILED",e);}
            result.accept(r);
        }))result.accept(null);
    }
}
