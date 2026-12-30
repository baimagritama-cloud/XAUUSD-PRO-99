package com.xauusdpro99.data.prediction;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import com.xauusdpro99.data.candle.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.function.BooleanSupplier;

/** A locked forecast per frame and target open; only actual closed OHLC can settle a forecast. */
final class CandleForecastStore extends SQLiteOpenHelper {
    static final String DB="xauusd_next_candle_forecast.db";
    private static final int RETAIN_PER_FRAME=1000;
    private static final long MISSING_AFTER_MS=7L*86_400_000L;
    private static final class ProbabilityCache {
        final long issue;final String model,side,label;
        ProbabilityCache(long issue,String model,String side,String label){this.issue=issue;this.model=model;this.side=side;this.label=label;}
    }
    private final EnumMap<CandleTimeframe,ProbabilityCache> probabilityCache=new EnumMap<>(CandleTimeframe.class);
    private synchronized String calibratedForIssue(SQLiteDatabase db,CandleTimeframe tf,String model,String side,long issue){
        ProbabilityCache p=probabilityCache.get(tf);
        if(p!=null&&p.issue==issue&&Objects.equals(model,p.model)&&Objects.equals(side,p.side))return p.label;
        String label=calibratedProbability(db,tf,model,side,issue);
        probabilityCache.put(tf,new ProbabilityCache(issue,model,side,label));
        return label;
    }
    CandleForecastStore(Context c){this(c,DB);}
    CandleForecastStore(Context c,String name){super(c.getApplicationContext(),name,null,3);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE forecasts (frame TEXT NOT NULL,target_open INTEGER NOT NULL,target_close INTEGER NOT NULL,generated_at INTEGER NOT NULL,stored_at INTEGER NOT NULL,version TEXT NOT NULL,prediction TEXT NOT NULL,bullish INTEGER NOT NULL,bearish INTEGER NOT NULL,evidence TEXT NOT NULL,result TEXT NOT NULL DEFAULT 'PENDING',actual_open REAL,actual_close REAL,settled_at INTEGER,target_price REAL,actual_high REAL,actual_low REAL,target_touch_at INTEGER,PRIMARY KEY(frame,target_open))");
        db.execSQL("CREATE INDEX forecast_pending ON forecasts(frame,result,target_close)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
        if(oldVersion<2){
            db.execSQL("ALTER TABLE forecasts ADD COLUMN target_price REAL");
            db.execSQL("ALTER TABLE forecasts ADD COLUMN actual_high REAL");
            db.execSQL("ALTER TABLE forecasts ADD COLUMN actual_low REAL");
        }
        if(oldVersion<3)db.execSQL("ALTER TABLE forecasts ADD COLUMN target_touch_at INTEGER");
    }
    List<CandleForecastEngine.Forecast> apply(Map<CandleTimeframe,CandleEngine.Snapshot> snapshots,List<CandleForecastEngine.Forecast> forecasts,long observedAt,long now){
        return apply(snapshots,forecasts,observedAt,now,()->true,()->true);
    }
    List<CandleForecastEngine.Forecast> apply(Map<CandleTimeframe,CandleEngine.Snapshot> snapshots,List<CandleForecastEngine.Forecast> forecasts,long observedAt,long now,BooleanSupplier ownerCurrent,BooleanSupplier publicationCurrent){
        if(!ownerCurrent.getAsBoolean())return Collections.emptyList();
        List<CandleForecastEngine.Forecast> inserted=new ArrayList<>();
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{
            if(!ownerCurrent.getAsBoolean())return Collections.emptyList();
            for(CandleTimeframe tf:CandleForecastEngine.FRAMES)settle(db,tf,snapshots.get(tf),observedAt,now);
            for(CandleForecastEngine.Forecast f:forecasts){
                if(!ownerCurrent.getAsBoolean()||!publicationCurrent.getAsBoolean())return Collections.emptyList();
                if(insert(db,f,now))inserted.add(f);
            }
            for(CandleTimeframe tf:CandleForecastEngine.FRAMES){
                db.execSQL("DELETE FROM forecasts WHERE frame=? AND target_open IN (SELECT target_open FROM forecasts WHERE frame=? ORDER BY target_open DESC LIMIT -1 OFFSET "+RETAIN_PER_FRAME+")",new Object[]{tf.name(),tf.name()});
            }
            if(!ownerCurrent.getAsBoolean()||(!inserted.isEmpty()&&!publicationCurrent.getAsBoolean()))return Collections.emptyList();
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        return Collections.unmodifiableList(inserted);
    }
    private boolean insert(SQLiteDatabase db,CandleForecastEngine.Forecast f,long now){
        if(f==null||!CandleForecastEngine.supports(f.frame)||!f.frame.isAligned(f.targetOpen)||
            !CandleForecastEngine.onTime(f.targetOpen,f.generatedAt)||now<f.generatedAt||
            !CandleForecastEngine.onTime(f.targetOpen,now)||now>=f.targetClose())return false;
        ContentValues v=new ContentValues();
        v.put("frame",f.frame.name());v.put("target_open",f.targetOpen);v.put("target_close",f.targetClose());
        v.put("generated_at",f.generatedAt);v.put("stored_at",now);v.put("version",f.model);
        v.put("prediction",f.direction.name());v.put("bullish",f.bullish);v.put("bearish",f.bearish);v.put("evidence",f.evidence);
        if(Double.isFinite(f.targetPrice)&&f.targetPrice>0)v.put("target_price",f.targetPrice);
        return db.insertWithOnConflict("forecasts",null,v,SQLiteDatabase.CONFLICT_IGNORE)>0;
    }
    private void settle(SQLiteDatabase db,CandleTimeframe tf,CandleEngine.Snapshot snap,long observedAt,long now){
        if(snap==null||snap.timeframe!=tf||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||observedAt>now)return;
        Map<Long,Candle> closed=new HashMap<>();
        for(Candle bar:snap.closed){
            if(bar==null||bar.timeframe!=tf||bar.isOpen||!CandleEngine.isValid(bar,observedAt)||
                !bar.isClosedAt(observedAt)||bar.receivedAtMs<bar.closeTimeMs()||bar.receivedAtMs>observedAt)continue;
            if(closed.put(bar.openTimeMs,bar)!=null)return; // ambiguous record: do not settle
        }
        List<long[]> pending=new ArrayList<>();
        try(Cursor c=db.rawQuery("SELECT target_open,target_close FROM forecasts WHERE frame=? AND result='PENDING' AND target_close<=?",
                new String[]{tf.name(),Long.toString(observedAt)})){
            while(c.moveToNext())pending.add(new long[]{c.getLong(0),c.getLong(1)});
        }
        for(long[] row:pending){
                long target=row[0],end=row[1];
                Candle bar=closed.get(target);
                ContentValues v=new ContentValues();
                if(bar!=null&&bar.closeTimeMs()==end){
                    v.put("result",CandleForecastEngine.actual(bar).name());
                    v.put("actual_open",bar.open);v.put("actual_close",bar.close);v.put("actual_high",bar.high);v.put("actual_low",bar.low);v.put("settled_at",now);
                }else if(observedAt-end>MISSING_AFTER_MS){
                    v.put("result","MISSING");v.put("settled_at",now);
                }else continue;
                db.update("forecasts",v,"frame=? AND target_open=? AND result='PENDING'",new String[]{tf.name(),Long.toString(target)});
        }
    }
    void recordTouch(CandleTimeframe tf,long start,long at){
        ContentValues v=new ContentValues();v.put("target_touch_at",at);
        getWritableDatabase().update("forecasts",v,"frame=? AND target_open=? AND stored_at<=? AND target_close>? AND target_touch_at IS NULL",new String[]{tf.name(),Long.toString(start),Long.toString(at),Long.toString(at)});
    }
    static final class Latest{
        final long start,end,created,storedAt,touchAt;
        final String label,result,evidence,probability,model;
        final double targetPrice;
        Latest(long start,long end,long created,String label,String result,String evidence,double targetPrice,long storedAt,long touchAt,String probability){this(start,end,created,label,result,evidence,targetPrice,storedAt,touchAt,probability,null);}
        Latest(long start,long end,long created,String label,String result,String evidence,double targetPrice,long storedAt,long touchAt,String probability,String model){
            this.model=model;this.probability=probability;this.storedAt=storedAt;this.touchAt=touchAt;this.start=start;this.end=end;this.created=created;this.label=label;this.result=result;this.evidence=evidence;this.targetPrice=targetPrice;
        }
    }
    Map<CandleTimeframe,Latest> latest(){
        Map<CandleTimeframe,Latest> result=new EnumMap<>(CandleTimeframe.class);
        SQLiteDatabase db=getReadableDatabase();
        for(CandleTimeframe tf:CandleForecastEngine.FRAMES)try(Cursor c=db.rawQuery(
                "SELECT target_open,target_close,generated_at,prediction,result,evidence,target_price,stored_at,target_touch_at,version FROM forecasts WHERE frame=? ORDER BY target_open DESC LIMIT 1",new String[]{tf.name()})){
            if(c.moveToFirst())result.put(tf,new Latest(c.getLong(0),c.getLong(1),c.getLong(2),c.getString(3),c.getString(4),c.getString(5),c.isNull(6)?Double.NaN:c.getDouble(6),c.getLong(7),c.isNull(8)?0:c.getLong(8),withAnalog(calibratedForIssue(db,tf,c.getString(9),c.getString(3),c.getLong(2)),c.getString(5)),c.getString(9)));
        }
        return Collections.unmodifiableMap(result);
    }
    static String withAnalog(String observed,String evidence){
        if(!"Prob. —".equals(observed)||evidence==null)return observed;
        int at=evidence.lastIndexOf("; Prob. ");
        return at>=0?evidence.substring(at+2):observed;
    }
    static String probability(SQLiteDatabase db,CandleTimeframe tf,String version,String direction,long asOf){
        if(!"BULLISH".equals(direction)&&!"BEARISH".equals(direction)&&!"DOJI".equals(direction))return "Prob. —";
        try(Cursor c=db.rawQuery("SELECT COUNT(*),SUM(CASE WHEN result=prediction THEN 1 ELSE 0 END) FROM forecasts WHERE frame=? AND version=? AND prediction=? AND settled_at<=? AND result IN ('BULLISH','BEARISH','DOJI')",
            new String[]{tf.name(),version,direction,Long.toString(asOf)})){
            if(c.moveToFirst()&&c.getInt(0)>0)return String.format(Locale.US,"Prob. %.0f%% (n=%d)",100d*c.getInt(1)/c.getInt(0),c.getInt(0));
        }
        return "Prob. —";
    }
    static String calibratedProbability(SQLiteDatabase db,CandleTimeframe tf,String version,String direction,long asOf){
        if(!LiveOutcomeCalibration.issued(direction)||asOf<=0)return "Prob. —";
        LiveOutcomeCalibration.Builder b=new LiveOutcomeCalibration.Builder(asOf);
        String scope="NEXT_CLOSE "+tf+" "+version+" "+direction;
        try(Cursor c=db.rawQuery("SELECT target_open,generated_at,target_close,settled_at,prediction,result,stored_at FROM forecasts WHERE frame=? AND version=? AND prediction=? AND stored_at<=? ORDER BY target_open DESC LIMIT 1000",
                new String[]{tf.name(),version,direction,Long.toString(asOf)})){
            while(c.moveToNext())b.add(scope,c.getLong(0),Math.max(c.getLong(1),c.getLong(6)),c.getLong(2),c.isNull(3)?0:c.getLong(3),c.getString(4),c.getString(5));
        }
        LiveOutcomeCalibration.Result r=b.evaluate().get(scope);
        return r==null?"Prob. —":r.label();
    }
    String summary(long now){
        StringBuilder out=new StringBuilder("Prediksi candle berikutnya M3, M5, M15\nProb. adalah frekuensi hasil historis model dan arah yang sama; label analog berarti frekuensi candle historis serupa, bukan akurasi model atau jaminan peluang transaksi; bukan sinyal entry. Sampel n kecil bersifat indikatif. Model baru dipakai hanya jika lolos evaluasi kausal; fallback aturan awal tetap estimasi.\nMIXED = tidak memprediksi arah. DOJI = body maksimal 10% dari range.\nPrediksi dikunci maksimum 30 detik setelah candle sebelumnya close; data terlambat/kurang tidak dihitung.\nPersentase historis bukan peluang profit; <30 sampel ditandai kecil. Aktual DOJI dihitung salah untuk prediksi arah; prediksi DOJI dievaluasi tersendiri.\n");
        SimpleDateFormat fmt=new SimpleDateFormat("dd/MM HH:mm:ss 'WIB'",Locale.US);fmt.setTimeZone(TimeZone.getTimeZone("Asia/Jakarta"));
        Map<CandleTimeframe,Latest> latest=latest();
        for(CandleTimeframe tf:CandleForecastEngine.FRAMES){
            Latest item=latest.get(tf);
            out.append("\n").append(tf).append(": ");
            if(item==null)out.append("menunggu candle LIVE yang cukup dan tepat waktu");
            else{
                out.append(item.label).append(" | target ").append(fmt.format(new Date(item.start))).append("–").append(fmt.format(new Date(item.end)))
                    .append(" • ").append(item.probability).append("\nDibuat ").append(fmt.format(new Date(item.created))).append(" | hasil ").append(resultText(item.result));
                if(now>=item.end&&"PENDING".equals(item.result))out.append(" (menunggu OHLC tertutup)");
                else if(now>=item.end)out.append(" (histori, bukan prediksi aktif)");
                out.append("\nTarget teknis: ").append(Double.isFinite(item.targetPrice)?String.format(Locale.US,"%.2f",item.targetPrice):"belum terkonfirmasi");
                if(Double.isFinite(item.targetPrice))out.append(" • ").append(ForecastTargetTouch.status(item.touchAt>0)).append(item.touchAt>0?" (LIVE "+fmt.format(new Date(item.touchAt))+")":" (belum ada bukti LIVE sesudah terbit)");
                out.append("\nBukti: ").append(item.evidence).append("\n").append(ForecastEvidenceReview.rules(item.label,item.model,item.evidence,item.probability));
            }
            out.append("\n");
            // Keep distinct algorithm versions apart and use the recorded context, never today's trend.
            Map<String,ForecastAccuracy> byVersion=new LinkedHashMap<>();
            try(Cursor c=getReadableDatabase().rawQuery("SELECT version,prediction,result,evidence,COUNT(*) FROM forecasts WHERE frame=? GROUP BY version,prediction,result,evidence ORDER BY version",new String[]{tf.name()})){
                while(c.moveToNext()){
                    String version=c.getString(0);
                    ForecastAccuracy stats=byVersion.get(version);
                    if(stats==null){stats=new ForecastAccuracy();byVersion.put(version,stats);}
                    stats.add(c.getString(1),c.getString(2),c.getString(3),c.getInt(4));
                }
            }
            if(byVersion.isEmpty())out.append("Akurasi historis: belum teruji (0 sampel)\n");
            for(Map.Entry<String,ForecastAccuracy> entry:byVersion.entrySet())out.append("Versi ").append(entry.getKey()).append('\n').append(entry.getValue().report());
            try(Cursor c=getReadableDatabase().rawQuery("SELECT version,COUNT(*),SUM(CASE WHEN (prediction='BULLISH' AND actual_high>=target_price) OR (prediction='BEARISH' AND actual_low<=target_price) THEN 1 ELSE 0 END) FROM forecasts WHERE frame=? AND target_price IS NOT NULL AND actual_high IS NOT NULL AND actual_low IS NOT NULL GROUP BY version ORDER BY version",new String[]{tf.name()})){
                while(c.moveToNext())out.append("Target tersentuh dalam range candle [").append(c.getString(0)).append("]: ").append(c.getInt(2)).append("/").append(c.getInt(1)).append(" (bukan bukti sesudah suara).\n");
            }
        }
        out.append("\n10 hasil terakhir: prediksi → aktual\n");
        try(Cursor c=getReadableDatabase().rawQuery("SELECT frame,target_open,prediction,result FROM forecasts ORDER BY target_open DESC,frame LIMIT 10",null)){
            while(c.moveToNext())out.append(c.getString(0)).append(" ").append(fmt.format(new Date(c.getLong(1)))).append(": ").append(c.getString(2)).append(" → ").append(resultText(c.getString(3))).append('\n');
        }
        return out.append("\nRetensi 1.000 catatan per timeframe.").append(driftReport(now)).toString();
    }
    String driftReport(long now){
        ForecastAccuracyDrift.Builder d=new ForecastAccuracyDrift.Builder(now);
        try(Cursor c=getReadableDatabase().rawQuery("SELECT frame,version,target_open,generated_at,stored_at,target_close,settled_at,prediction,result FROM forecasts ORDER BY target_open DESC LIMIT 3000",null)){
            while(c.moveToNext())d.add("NEXT_CLOSE "+c.getString(0)+" ["+c.getString(1)+"]",c.getLong(2),
                Math.max(c.getLong(3),c.getLong(4)),c.getLong(5),c.isNull(6)?0:c.getLong(6),c.getString(7),c.getString(8));
        }
        return d.report("PEMANTAUAN PENURUNAN AKURASI — next candle");
    }
    private static String resultText(String result){return "PENDING".equals(result)?"menunggu":"MISSING".equals(result)?"data hilang":result;}
}
