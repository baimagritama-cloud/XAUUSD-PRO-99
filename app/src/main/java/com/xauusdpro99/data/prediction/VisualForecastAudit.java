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

/** Prospective visual forecast accuracy; distinct from entry signals and path/touch accuracy. */
public final class VisualForecastAudit {
    private static final String TAG="VisualForecastAudit";
    private static final ThreadPoolExecutor DISK=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(128),r->new Thread(r,"visual-forecast-audit"));
    static {DISK.allowCoreThreadTimeOut(true);}
    private static volatile Store store;
    private static volatile Map<String,Stats> counts=Collections.emptyMap();
    private static volatile long nextChartEnd=Long.MAX_VALUE;
    private static long lastDriftAt;
    private static String lastDriftWarnings="";
    private static final Map<String,Long> offered=new ConcurrentHashMap<>();
    private static final long END_TOLERANCE=15_000L, MISSING_AFTER=7L*86_400_000L;
    private VisualForecastAudit(){}
    public static synchronized void initialize(Context context){
        if(store!=null)return;
        AdaptiveDirectionAudit.initialize(context);
        store=new Store(context);submit(()->{counts=store.allStats();nextChartEnd=store.nextChartEnd();monitorDrift(System.currentTimeMillis());});
    }
    private static boolean submit(Runnable work){
        if(store==null)return false;
        try{DISK.execute(()->{try{work.run();}catch(RuntimeException e){Log.w(TAG,"AUDIT_FAILED",e);}});return true;}
        catch(RejectedExecutionException e){Log.w(TAG,"AUDIT_QUEUE_FULL");return false;}
    }
    static String key(String kind,CandleTimeframe tf,String model,String direction){
        return kind+":"+tf.name()+":"+model+":"+direction.toUpperCase(Locale.ROOT);
    }
    public static String label(String kind,CandleTimeframe tf,String model,String direction){
        if(direction==null)return "Prob. —";
        Stats s=counts.get(key(kind,tf,model,direction));
        return s==null?"Prob. —":s.label();
    }
    public static String label(String kind,CandleTimeframe tf,String model,String direction,String analog){
        String actual=label(kind,tf,model,direction);
        return "Prob. —".equals(actual)&&analog!=null?analog:actual;
    }
    static final class Stats {
        final int hits,n;
        Stats(int hits,int n){this.hits=hits;this.n=n;}
        String label(){return n==0?"Prob. —":String.format(Locale.US,"Prob. %.0f%% (n=%d)",100d*hits/n,n);}
    }
    private static boolean directional(String d){return "bullish".equalsIgnoreCase(d)||"bearish".equalsIgnoreCase(d);}
    public static void recordM1(M1MinuteForecast.Reading reading,CandleEngine.Snapshot snapshot,long now){
        AdaptiveDirectionAudit.observeClosed(snapshot,now);AdaptiveDirectionAudit.m1(reading,snapshot,now);
        ProspectiveDirectionLedger.observeClosed(snapshot,now);
        ProspectiveDirectionLedger.m1(reading,snapshot,now);
        if(snapshot!=null&&snapshot.timeframe==CandleTimeframe.M1&&snapshot.sourceStatus==CandleEngine.SourceStatus.LIVE&&
                !snapshot.closed.isEmpty()){
            Candle last=snapshot.closed.get(snapshot.closed.size()-1);
            if(last.receivedAtMs<=now&&CandleEngine.isValid(last,now)&&!last.isOpen&&last.receivedAtMs>=last.closeTimeMs()&&
                    mark("settle:M1",last.openTimeMs)){
                List<Candle> closed=new ArrayList<>(snapshot.closed);
                if(!submit(()->{store.settleM1(closed,now);counts=store.allStats();monitorDrift(now);}))offered.remove("settle:M1",last.openTimeMs);
            }
        }
        if(reading==null||!directional(reading.direction)||reading.dataStatus!=M1MinuteForecast.DataStatus.EVALUATED||
                now<reading.minuteOpenMs||now>=reading.minuteOpenMs+60_000L)return;
        record(reading.lateEstimate?"M1_LATE":"M1_CLOSE",CandleTimeframe.M1,reading.model,reading.direction,reading.minuteOpenMs,now,
                reading.minuteOpenMs+60_000L,reading.anchor,reading.evidence,reading.lateEstimate?null:reading.probabilityEstimate);
    }
    public static void recordM1Preview(M1MinuteForecast.Preview p,long now,double mid){
        if(p==null||!directional(p.direction)||p.targetMinute<=now||p.targetMinute-now>5_000L)return;
        record("M1_PREVIEW",CandleTimeframe.M1,"M1_PREVIEW_V1",p.direction,p.targetMinute,now,p.targetMinute+60_000L,mid,"PREVIEW_PROVISIONAL",null);
    }
    public static void recordChart(CandleTimeframe tf,ChartTimeframeForecast.Reading r,long now){
        AdaptiveDirectionAudit.chart(tf,r);
        if(r==null||!directional(r.direction.name())||!Double.isFinite(r.target))return;
        record("CHART_END",tf,r.model,r.direction.name(),r.generatedAt,r.generatedAt,r.expiresAt,r.anchor,r.evidence,r.probabilityEstimate);
    }
    private static boolean mark(String key,long window){
        Long previous=offered.put(key,window);return previous==null||previous!=window;
    }
    private static void record(String kind,CandleTimeframe tf,String model,String direction,long window,long issued,long ends,double anchor,String evidence,String analog){
        if(store==null||model==null||!directional(direction)||(!"M1_PREVIEW".equals(kind)&&issued<window)||ends<=issued||!Double.isFinite(anchor)||anchor<=0)return;
        String id="record:"+kind+":"+tf;
        if(!mark(id,window))return;
        String frozenProbability=label(kind,tf,model,direction,analog);
        if(!submit(()->{store.insert(kind,tf,model,direction,window,issued,ends,anchor,evidence,frozenProbability);
            if("CHART_END".equals(kind)||"M1_LATE".equals(kind))nextChartEnd=store.nextChartEnd();
        }))offered.remove(id,window);
    }
    private static long lastQuoteSecond=-1;
    public static synchronized void observeQuote(Long source,long now,double mid){
        AdaptiveDirectionAudit.observeQuote(source,now,mid);
        if(store==null||source==null||source<=0||source>now||now-source>END_TOLERANCE||!Double.isFinite(mid)||mid<=0)return;
        // At most one settled audit operation per source second; direction is
        // sampled on the first valid post-horizon quote, not inferred from OHLC.
        if(source<nextChartEnd)return;
        long second=source/1000L;if(second<=lastQuoteSecond)return;lastQuoteSecond=second;
        submit(()->{if(store.settleChart(source,mid,now)>0){counts=store.allStats();monitorDrift(now);}nextChartEnd=store.nextChartEnd();});
    }
    private static void monitorDrift(long now){
        long elapsed=android.os.SystemClock.elapsedRealtime();
        if(lastDriftAt!=0&&elapsed-lastDriftAt<300_000L)return;
        lastDriftAt=Math.max(1,elapsed);
        String warnings=ForecastAccuracyDrift.warningLines(store.driftReport(now));
        if(!warnings.equals(lastDriftWarnings)){lastDriftWarnings=warnings;if(!warnings.isEmpty())Log.w("ForecastDrift",warnings);}
    }
    public static String evidenceAndDriftReport(long now){
        Store current=store;
        return current==null?"\nAudit visual belum tersedia.\n":current.evidenceReport(now)+current.driftReport(now);
    }
    static final class Store extends SQLiteOpenHelper{
        Store(Context c){this(c,"xauusd_visual_forecast_accuracy.db");}
        Store(Context c,String name){super(c.getApplicationContext(),name,null,2);}
        @Override public void onCreate(SQLiteDatabase db){
            db.execSQL("CREATE TABLE visual (kind TEXT NOT NULL,frame TEXT NOT NULL,model TEXT NOT NULL,direction TEXT NOT NULL,window INTEGER NOT NULL,issued INTEGER NOT NULL,ends INTEGER NOT NULL,anchor REAL NOT NULL,result TEXT NOT NULL DEFAULT 'PENDING',actual REAL,settled_at INTEGER,evidence TEXT,issued_probability TEXT,PRIMARY KEY(kind,frame,window))");
            db.execSQL("CREATE INDEX visual_pending ON visual(kind,result,ends)");
        }
        @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
            if(oldVersion<2){db.execSQL("ALTER TABLE visual ADD COLUMN settled_at INTEGER");
                db.execSQL("ALTER TABLE visual ADD COLUMN evidence TEXT");db.execSQL("ALTER TABLE visual ADD COLUMN issued_probability TEXT");}
        }
        void insert(String kind,CandleTimeframe tf,String model,String direction,long window,long issued,long ends,double anchor){insert(kind,tf,model,direction,window,issued,ends,anchor,null,null);}
        void insert(String kind,CandleTimeframe tf,String model,String direction,long window,long issued,long ends,double anchor,String evidence,String probability){
            SQLiteDatabase db=getWritableDatabase();ContentValues v=new ContentValues();
            v.put("kind",kind);v.put("frame",tf.name());v.put("model",model);v.put("direction",direction.toUpperCase(Locale.ROOT));
            v.put("window",window);v.put("issued",issued);v.put("ends",ends);v.put("anchor",anchor);v.put("evidence",evidence);v.put("issued_probability",probability);
            db.insertWithOnConflict("visual",null,v,SQLiteDatabase.CONFLICT_IGNORE);
            db.execSQL("DELETE FROM visual WHERE kind=? AND frame=? AND window IN (SELECT window FROM visual WHERE kind=? AND frame=? ORDER BY window DESC LIMIT -1 OFFSET 300)",new Object[]{kind,tf.name(),kind,tf.name()});
        }
        void settleM1(List<Candle> closed,long now){
            SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
            try{
                Map<Long,Candle> actual=new HashMap<>();
                for(Candle c:closed){
                    if(c.timeframe!=CandleTimeframe.M1||c.isOpen||c.receivedAtMs<c.closeTimeMs()||c.receivedAtMs>now||!CandleEngine.isValid(c,now))continue;
                    if(actual.put(c.openTimeMs,c)!=null)return; // ambiguous observation
                }
                List<Long> pending=new ArrayList<>();
                try(Cursor c=db.rawQuery("SELECT DISTINCT window FROM visual WHERE kind IN ('M1_CLOSE','M1_PREVIEW') AND result='PENDING' AND ends<=?",new String[]{Long.toString(now)})){
                    while(c.moveToNext())pending.add(c.getLong(0));
                }
                for(long window:pending){
                    Candle c=actual.get(window);if(c==null)continue;
                    ContentValues v=new ContentValues();v.put("result",CandleForecastEngine.actual(c).name());v.put("actual",c.close);v.put("settled_at",now);
                    db.update("visual",v,"kind IN ('M1_CLOSE','M1_PREVIEW') AND result='PENDING' AND window=? AND ends=?",
                            new String[]{Long.toString(c.openTimeMs),Long.toString(c.closeTimeMs())});
                }
                ContentValues missing=new ContentValues();missing.put("result","MISSING");missing.put("settled_at",now);
                db.update("visual",missing,"kind IN ('M1_CLOSE','M1_PREVIEW') AND result='PENDING' AND ends<?",new String[]{Long.toString(now-MISSING_AFTER)});
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }
        int settleChart(long source,double mid,long now){
            SQLiteDatabase db=getWritableDatabase();int changed=0;
            db.beginTransaction();
            try{
                try(Cursor c=db.rawQuery("SELECT frame,window,anchor,kind FROM visual WHERE kind IN ('CHART_END','M1_LATE') AND result='PENDING' AND ends<=? AND ends>=?",
                        new String[]{Long.toString(source),Long.toString(source-END_TOLERANCE)})){
                    while(c.moveToNext()){
                        double delta=mid-c.getDouble(2);ContentValues v=new ContentValues();v.put("result",delta>=.02?"BULLISH":delta<=-.02?"BEARISH":"DOJI");v.put("actual",mid);v.put("settled_at",now);
                        changed+=db.update("visual",v,"kind=? AND frame=? AND window=? AND result='PENDING'",new String[]{c.getString(3),c.getString(0),Long.toString(c.getLong(1))});
                    }
                }
                ContentValues missing=new ContentValues();missing.put("result","MISSING");missing.put("settled_at",now);
                changed+=db.update("visual",missing,"kind IN ('CHART_END','M1_LATE') AND result='PENDING' AND ends<?",new String[]{Long.toString(source-END_TOLERANCE)});
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}return changed;
        }
        String evidenceReport(long now){
            StringBuilder out=new StringBuilder("\nDASAR PREDIKSI VISUAL TERSIMPAN (terakhir per jenis/timeframe)\n");
            try(Cursor c=getReadableDatabase().rawQuery("SELECT kind,frame,model,direction,issued,ends,evidence,issued_probability,result FROM visual v WHERE window=(SELECT MAX(window) FROM visual WHERE kind=v.kind AND frame=v.frame) AND issued<=? ORDER BY kind,frame",new String[]{Long.toString(now)})){
                while(c.moveToNext()){
                    String kind=c.getString(0),prob=c.getString(7);
                    out.append(kind).append(" ").append(c.getString(1)).append(" ").append(c.getString(3))
                        .append(c.getLong(5)<=now?" (histori)":" (masih dalam horizon, bukan konfirmasi LIVE)").append('\n');
                    out.append("CHART_END".equals(kind)?ForecastEvidenceReview.rules(c.getString(3),c.getString(2),c.getString(6),prob):ForecastEvidenceReview.m1(c.getString(6),prob)).append('\n');
                }
            }
            return out.toString();
        }
        String driftReport(long now){
            ForecastAccuracyDrift.Builder d=new ForecastAccuracyDrift.Builder(now);
            try(Cursor c=getReadableDatabase().rawQuery("SELECT kind,frame,model,window,issued,ends,settled_at,direction,result FROM visual ORDER BY window DESC LIMIT 3000",null)){
                while(c.moveToNext()){
                    String kind=c.getString(0),horizon=ForecastAccuracyDrift.visualHorizon(kind,c.getLong(3),c.getLong(4),c.getLong(5));
                    d.add(horizon==null?null:kind+" "+c.getString(1)+" ["+c.getString(2)+"] "+horizon,
                        c.getLong(3),c.getLong(4),c.getLong(5),c.isNull(6)?0:c.getLong(6),c.getString(7),c.getString(8));
                }
            }
            return d.report("PEMANTAUAN PENURUNAN AKURASI — visual (catatan lama tanpa waktu settlement tidak dinilai)");
        }
        long nextChartEnd(){
            try(Cursor c=getReadableDatabase().rawQuery("SELECT MIN(ends) FROM visual WHERE kind IN ('CHART_END','M1_LATE') AND result='PENDING'",null)){
                return c.moveToFirst()&&!c.isNull(0)?c.getLong(0):Long.MAX_VALUE;
            }
        }
        Map<String,Stats> allStats(){
            Map<String,Stats> out=new HashMap<>();
            try(Cursor c=getReadableDatabase().rawQuery("SELECT kind,frame,model,direction,COUNT(*),SUM(CASE WHEN result=direction THEN 1 ELSE 0 END) FROM visual WHERE result IN ('BULLISH','BEARISH','DOJI') GROUP BY kind,frame,model,direction",null)){
                while(c.moveToNext())out.put(key(c.getString(0),CandleTimeframe.valueOf(c.getString(1)),c.getString(2),c.getString(3)),new Stats(c.getInt(5),c.getInt(4)));
            }
            return Collections.unmodifiableMap(out);
        }
    }
}
