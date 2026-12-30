package com.xauusdpro99.data.prediction;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import com.xauusdpro99.data.candle.Candle;
import java.util.*;

/** Forecast issuance is immutable. Actuals are recorded only after the exact native H1 closes. */
final class D1HourlyForecastStore extends SQLiteOpenHelper {
    private static final String DRIFT_MODEL="D1_NATIVE_H1_ANALOG_V1";
    private long lastDriftAt;
    private String cachedDrift="",lastDriftWarnings="";
    private Map<String,LiveOutcomeCalibration.Result> calibrated=Collections.emptyMap();
    Map<String,LiveOutcomeCalibration.Result> calibrationSnapshot(){return calibrated;}
    static String calibrationKey(long slot,long origin,String model,String side){
        String horizon=ForecastAccuracyDrift.hourlyHorizon(slot,origin);
        return horizon==null||model==null||side==null?null:"D1_HOURLY BIQUOTE ["+model+"] "+horizon+" "+side;
    }
    static String probabilityFor(D1HourlyForecastEngine.Row row,Map<String,LiveOutcomeCalibration.Result> map){
        if(row==null||!row.valid())return "Prob. —";
        String k=calibrationKey(row.start,row.origin,DRIFT_MODEL,row.direction.name());
        LiveOutcomeCalibration.Result r=k==null?null:map.get(k);
        return r!=null&&r.n>0?r.label():historic(row.probability());
    }
    private static String historic(String label){return "Prob. —".equals(label)?label:label+" • uji historis";}
    D1HourlyForecastStore(Context c){this(c,"d1_hourly_forecasts.db");}
    D1HourlyForecastStore(Context c,String name){super(c.getApplicationContext(),name,null,3);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE forecasts (slot INTEGER NOT NULL,origin INTEGER NOT NULL,issued INTEGER NOT NULL,side TEXT NOT NULL,initial REAL NOT NULL,target REAL NOT NULL,lo REAL NOT NULL,hi REAL NOT NULL,support REAL NOT NULL,hit REAL NOT NULL,base_hit REAL NOT NULL,mae REAL NOT NULL,base_mae REAL NOT NULL,analogs INTEGER NOT NULL,n INTEGER NOT NULL,volatility TEXT NOT NULL,atr_ref REAL NOT NULL,actual_open REAL,actual_close REAL,actual_side TEXT,actual_vol TEXT,target_touched INTEGER NOT NULL DEFAULT 0,touch_evidence TEXT,settled_at INTEGER,audit_model TEXT,PRIMARY KEY(slot,origin))");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int a,int b){if(a<2){db.execSQL("ALTER TABLE forecasts ADD COLUMN target_touched INTEGER NOT NULL DEFAULT 0");db.execSQL("ALTER TABLE forecasts ADD COLUMN touch_evidence TEXT");}if(a<3){db.execSQL("ALTER TABLE forecasts ADD COLUMN settled_at INTEGER");db.execSQL("ALTER TABLE forecasts ADD COLUMN audit_model TEXT");}}
    List<D1HourlyForecastEngine.Row> save(List<D1HourlyForecastEngine.Row> rows,long now){
        List<D1HourlyForecastEngine.Row> inserted=new ArrayList<>();
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            for(D1HourlyForecastEngine.Row r:rows){
                if(!r.valid()||r.start<=now||r.origin>now)continue;
                ContentValues v=new ContentValues();v.put("slot",r.start);v.put("origin",r.origin);v.put("issued",now);
                v.put("side",r.direction.name());v.put("initial",r.initial);v.put("target",r.target);v.put("lo",r.lower);v.put("hi",r.upper);
                v.put("support",r.analogSupport);v.put("hit",r.validationHit);v.put("base_hit",r.baselineHit);
                v.put("mae",r.mae);v.put("base_mae",r.baselineMae);v.put("analogs",r.analogs);v.put("n",r.validationCount);v.put("volatility",r.volatility);v.put("atr_ref",r.atrReference);v.put("audit_model",DRIFT_MODEL);
                if(db.insertWithOnConflict("forecasts",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1L){
                    try(Cursor count=db.rawQuery("SELECT COUNT(*) FROM forecasts WHERE slot=?",new String[]{Long.toString(r.start)})){
                        if(count.moveToFirst()&&count.getInt(0)==1)inserted.add(r);
                    }
                }
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        return Collections.unmodifiableList(inserted);
    }
    void observe(List<Candle> history,long now){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            for(Candle c:history){
                if(!D1HourlyForecastEngine.nativeClosed(c,now))continue;
                touchRange(db,c.openTimeMs,c.low,c.high,"NATIVE_H1_CLOSED");
                try(Cursor issued=db.rawQuery("SELECT origin,atr_ref FROM forecasts WHERE slot=? AND actual_close IS NULL AND issued<slot",new String[]{Long.toString(c.openTimeMs)})){
                    while(issued.moveToNext()){
                        double atr=issued.getDouble(1);if(!Double.isFinite(atr)||atr<=0)continue;
                        ContentValues v=new ContentValues();v.put("actual_open",c.open);v.put("actual_close",c.close);
                        v.put("actual_side",D1HourlyForecastEngine.direction(c.close-c.open,atr).name());
                        v.put("actual_vol",D1HourlyForecastEngine.volatility((c.high-c.low)/atr));v.put("settled_at",now);
                        db.update("forecasts",v,"slot=? AND origin=? AND actual_close IS NULL AND issued<slot",
                                new String[]{Long.toString(c.openTimeMs),Long.toString(issued.getLong(0))});
                    }
                }
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    private void touchRange(SQLiteDatabase db,long slot,double low,double high,String evidence){
        if(!ForecastTargetTouch.price(low)||!ForecastTargetTouch.price(high)||low>high)return;
        db.execSQL("UPDATE forecasts SET target_touched=1,touch_evidence=? WHERE slot=? AND issued<slot AND target_touched=0 AND ((side='BULLISH' AND target<=?) OR (side='BEARISH' AND target>=?) OR (side='SIDEWAYS' AND target>=? AND target<=?))",
            new Object[]{evidence,slot,high,low,low,high});
    }
    void observeLive(java.util.List<ForecastTargetTouch.Range> ranges){
        if(ranges.isEmpty())return;
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{for(ForecastTargetTouch.Range range:ranges)touchRange(db,range.slot,range.low,range.high,"LIVE_MID");db.setTransactionSuccessful();}
        finally{db.endTransaction();}
    }
    static final class Active {
        final long slot; final String side,volatility; final double initial,target; final boolean touched; final String probability;
        Active(long slot,String side,double initial,double target,boolean touched,String volatility){this(slot,side,initial,target,touched,volatility,"Prob. —");}
        Active(long slot,String side,double initial,double target,boolean touched,String volatility,String probability){this.probability=probability;this.slot=slot;this.side=side;this.initial=initial;this.target=target;this.touched=touched;this.volatility=volatility;}
        boolean reached(java.util.List<ForecastTargetTouch.Range> ranges){
            if(touched)return true;
            for(ForecastTargetTouch.Range r:ranges)if(r.slot==slot&&ForecastTargetTouch.rangeReached(side,initial,target,r.low,r.high))return true;
            return false;
        }
        String line(java.util.List<ForecastTargetTouch.Range> ranges){return D1HourlyForecastEngine.time(slot)+"–"+D1HourlyForecastEngine.time(slot+D1HourlyForecastEngine.HOUR)+" "+side+" "+D1HourlyForecastEngine.price(target)+" • "+probability+" • VOL "+volatility+" • "+ForecastTargetTouch.status(reached(ranges));}
    }
    Active current(long now){
        long slot=Math.floorDiv(now,D1HourlyForecastEngine.HOUR)*D1HourlyForecastEngine.HOUR;
        try(Cursor c=getReadableDatabase().rawQuery("SELECT side,initial,target,target_touched,volatility,hit,n,origin,audit_model FROM forecasts WHERE slot=? AND issued<slot ORDER BY origin ASC LIMIT 1",new String[]{Long.toString(slot)})){
            if(!c.moveToFirst())return null;
            String k=calibrationKey(slot,c.getLong(7),c.getString(8),c.getString(0));
            LiveOutcomeCalibration.Result result=k==null?null:calibrated.get(k);
            return new Active(slot,c.getString(0),c.getDouble(1),c.getDouble(2),c.getInt(3)!=0,c.getString(4),result!=null&&result.n>0?result.label():historic(probability(c,5,6)));
        }
    }
    private static String probability(Cursor c,int hit,int n){return c.isNull(hit)||c.getInt(n)<=0?"Prob. —":"Prob. "+Math.round(100*c.getDouble(hit))+"% (n="+c.getInt(n)+")";}
    String report(){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*),COALESCE(SUM(CASE WHEN actual_close IS NOT NULL THEN 1 ELSE 0 END),0),COALESCE(SUM(CASE WHEN actual_side=side THEN 1 ELSE 0 END),0),COALESCE(SUM(CASE WHEN actual_vol=volatility THEN 1 ELSE 0 END),0),AVG(ABS(actual_close-target)),AVG(ABS(actual_open-initial)) FROM forecasts f WHERE origin=(SELECT MIN(origin) FROM forecasts WHERE slot=f.slot)",null)){
            if(!c.moveToFirst())return "Belum ada audit.";
            return "Audit forward (prediksi pertama tiap jam): "+c.getLong(1)+"/"+c.getLong(0)+" jam selesai\n"+
                "Arah benar (ambang 0,15 ATR): "+c.getLong(2)+"/"+c.getLong(1)+" | Volatilitas benar: "+c.getLong(3)+"/"+c.getLong(1)+"\n"+
                "MAE target close: "+(c.isNull(4)?"belum tersedia":D1HourlyForecastEngine.price(c.getDouble(4)))+
                " USD | MAE harga awal: "+(c.isNull(5)?"belum tersedia":D1HourlyForecastEngine.price(c.getDouble(5)))+" USD"+driftReport(System.currentTimeMillis());
        }
    }
    private String driftReport(long now){
        long elapsed=android.os.SystemClock.elapsedRealtime();
        if(lastDriftAt!=0&&elapsed-lastDriftAt<300_000L&&!cachedDrift.isEmpty())return cachedDrift;
        lastDriftAt=Math.max(1,elapsed);
        ForecastAccuracyDrift.Builder d=new ForecastAccuracyDrift.Builder(now);
        LiveOutcomeCalibration.Builder l=new LiveOutcomeCalibration.Builder(now);
        try(Cursor c=getReadableDatabase().rawQuery("SELECT slot,origin,issued,side,actual_side,settled_at,audit_model FROM forecasts f WHERE origin=(SELECT MIN(origin) FROM forecasts WHERE slot=f.slot) ORDER BY slot DESC LIMIT 5000",null)){
            while(c.moveToNext()){
                long slot=c.getLong(0);String horizon=ForecastAccuracyDrift.hourlyHorizon(slot,c.getLong(1));
                // Earlier schema had neither model nor observation timestamp. Never backdate either.
                d.add(horizon==null||c.isNull(6)?null:"D1_HOURLY ["+c.getString(6)+"] "+horizon,slot,c.getLong(2),
                    slot+D1HourlyForecastEngine.HOUR,c.isNull(5)?0:c.getLong(5),c.getString(3),c.getString(4));
                String scope=calibrationKey(slot,c.getLong(1),c.getString(6),c.getString(3));
                if(c.getLong(2)<slot)l.add(scope,slot,c.getLong(2),slot+D1HourlyForecastEngine.HOUR,c.isNull(5)?0:c.getLong(5),c.getString(3),c.isNull(4)?"PENDING":c.getString(4));

            }
        }
        calibrated=l.evaluate();
        cachedDrift=d.report("PEMANTAUAN PENURUNAN AKURASI — prediksi D1 per jam")+l.report("KALIBRASI REAL MARKET D1 PER JAM",48);
        String warnings=ForecastAccuracyDrift.warningLines(cachedDrift);
        if(!warnings.equals(lastDriftWarnings)){lastDriftWarnings=warnings;if(!warnings.isEmpty())android.util.Log.w("ForecastDrift",warnings);}
        return cachedDrift;
    }
    String past(long slot){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT side,initial,target,issued,actual_open,actual_close,volatility,actual_vol,target_touched,touch_evidence,hit,n,support,analogs,base_hit,mae,base_mae FROM forecasts WHERE slot=? ORDER BY origin ASC LIMIT 1",new String[]{Long.toString(slot)})){
            if(!c.moveToFirst())return "Tidak ada prediksi awal tersimpan. • Prob. —";
            return "Prediksi awal "+c.getString(0)+" "+D1HourlyForecastEngine.price(c.getDouble(1))+" → "+D1HourlyForecastEngine.price(c.getDouble(2))+
                " • "+historic(probability(c,10,11))+" (terbit "+D1HourlyForecastEngine.time(c.getLong(3))+" WIB) • VOL "+c.getString(6)+" • "+ForecastTargetTouch.status(c.getInt(8)!=0)+(c.getInt(8)!=0?" ("+("LIVE_MID".equals(c.getString(9))?"LIVE":"range H1")+")":"")+
                (c.isNull(5)?" | aktual menunggu close":" | aktual "+D1HourlyForecastEngine.price(c.getDouble(4))+" → "+D1HourlyForecastEngine.price(c.getDouble(5))+" • VOL "+c.getString(7))+"\n"+
                ForecastEvidenceReview.hourly(evidenceNumber(c,"support"),c.getInt(c.getColumnIndexOrThrow("analogs")),
                    evidenceNumber(c,"hit"),evidenceNumber(c,"base_hit"),c.getInt(c.getColumnIndexOrThrow("n")),
                    evidenceNumber(c,"mae"),evidenceNumber(c,"base_mae"));
        }
    }
    private static double evidenceNumber(Cursor c,String name){
        int i=c.getColumnIndexOrThrow(name);
        return c.isNull(i)?Double.NaN:c.getDouble(i);
    }
}
