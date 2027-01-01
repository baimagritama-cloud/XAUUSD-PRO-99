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
    private static final M5TargetReceiptBook M5_TARGETS=new M5TargetReceiptBook();
    private static final M5SettlementOffer M5_SETTLEMENT=new M5SettlementOffer();
    private static volatile CalibrationSnapshot calibration=new CalibrationSnapshot(0,Collections.emptyMap());
    private static final class CalibrationSnapshot {
        final long asOf;final Map<String,LiveOutcomeCalibration.Result> rows;
        CalibrationSnapshot(long asOf,Map<String,LiveOutcomeCalibration.Result> rows){this.asOf=asOf;this.rows=rows;}
    }
    private static void refreshCounts(long now){calibration=new CalibrationSnapshot(now,store.calibration(now).evaluate());}
    private static volatile long nextChartEnd=Long.MAX_VALUE;
    private static long lastDriftAt;
    private static String lastDriftWarnings="";
    private static final Map<String,Long> offered=new ConcurrentHashMap<>();
    private static final long END_TOLERANCE=15_000L, MISSING_AFTER=7L*86_400_000L;
    private VisualForecastAudit(){}
    public static synchronized void initialize(Context context){
        if(store!=null)return;
        AdaptiveDirectionAudit.initialize(context);
        store=new Store(context);submit(()->{long now=System.currentTimeMillis();for(M5TargetReceiptBook.Entry e:store.activeM5Targets(now))M5_TARGETS.restore(e,now);refreshCounts(now);nextChartEnd=store.nextChartEnd();monitorDrift(System.currentTimeMillis());});
    }
    private static boolean submit(Runnable work){
        if(store==null)return false;
        try{DISK.execute(()->{try{work.run();}catch(RuntimeException e){Log.w(TAG,"AUDIT_FAILED",e);}});return true;}
        catch(RejectedExecutionException e){Log.w(TAG,"AUDIT_QUEUE_FULL");return false;}
    }
    static String key(String kind,CandleTimeframe tf,String model,String direction){
        return kind+":"+tf.name()+":"+model+":"+direction.toUpperCase(Locale.ROOT);
    }
    static String calibrationHorizon(String kind,long window,long issued,long ends){
        if(kind==null)return null;
        if(kind.startsWith("M5_HORIZON_")){
            int minutes="M5_HORIZON_10".equals(kind)?10:"M5_HORIZON_15".equals(kind)?15:"M5_HORIZON_30".equals(kind)?30:0;
            return minutes>0&&ends-window==minutes*60_000L&&issued>=window&&issued-window<300_000L?"close "+minutes+"m":null;
        }
        return ForecastAccuracyDrift.visualHorizon(kind,window,issued,ends);
    }
    private static String calibrationKey(String kind,CandleTimeframe tf,String model,String direction,String horizon){
        return horizon==null||tf==null||model==null||direction==null?null:key(kind,tf,model,direction)+":"+horizon;
    }
    public static String label(String kind,CandleTimeframe tf,String model,String direction){
        return label(kind,tf,model,direction,null);
    }
    public static String label(String kind,CandleTimeframe tf,String model,String direction,String analog){
        // A fixed close/preview has known scope even before a window is supplied.
        String horizon="M1_CLOSE".equals(kind)?"close 1m":"M1_PREVIEW".equals(kind)?"preview ≤5 detik":null;
        return labelForScope(kind,tf,model,direction,analog,horizon,Long.MAX_VALUE);
    }
    public static String label(String kind,CandleTimeframe tf,String model,String direction,String analog,long window,long issued,long ends){
        return labelForScope(kind,tf,model,direction,analog,calibrationHorizon(kind,window,issued,ends),Long.MAX_VALUE);
    }
    private static String labelForScope(String kind,CandleTimeframe tf,String model,String direction,String analog,String horizon,long cutoff){
        if(!directional(direction))return "Prob. —";
        String k="M1_CLOSE".equals(kind)?calibrationKey("M1_ANCHOR_CLOSE",tf,model,direction,"acuan LIVE ke close 1m"):calibrationKey(kind,tf,model,direction,horizon);
        CalibrationSnapshot c=calibration;
        LiveOutcomeCalibration.Result r=k==null||c.asOf>cutoff?null:c.rows.get(k);
        if(r!=null&&r.n>0)return r.label();
        // Candle-body historical analog frequency is not price-endpoint probability:
        // never borrow it for actual issue-mid or rolling-chart endpoint.
        return "Prob. —";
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
                if(!submit(()->{store.settleM1(closed,now);refreshCounts(now);monitorDrift(now);}))offered.remove("settle:M1",last.openTimeMs);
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
    private static String m5Kind(int bars){return "M5_HORIZON_"+(bars*5);}
    public static String m5HorizonLabel(M5HorizonForecast.Reading r){
        if(r==null||r.direction==0)return "—";
        LiveOutcomeCalibration.Result actual=calibration.rows.get(calibrationKey(m5Kind(r.bars),CandleTimeframe.M5,M5HorizonForecast.VERSION,r.direction>0?"BULLISH":"BEARISH","close "+(r.bars*5)+"m"));
        return actual==null||actual.n==0?"belum ada hasil":actual.label();
    }
    public static String m5DisplayProbability(M5HorizonForecast.Reading r){
        if(r==null||r.direction==0)return "Prob. —";
        String label=m5HorizonLabel(r);
        return "belum ada hasil".equals(label)?r.probability():label;
    }
    public static synchronized void recordM5Horizon(M5HorizonForecast.Reading r,long issued){
        if(store==null||r==null||r.direction==0||issued<r.cutoff||issued>=r.cutoff+CandleTimeframe.M5.durationMs||
                r.end<=issued||!Double.isFinite(r.anchor)||r.anchor<=0)return;
        String kind=m5Kind(r.bars),id="record:"+kind;
        if(!mark(id,r.cutoff))return;
        String evidence=(r.bars*5)+" menit: "+r.direction()+" • "+r.probability()+"; "+r.pullback()+"; arah akhir terhadap close acuan; target sentuh diaudit terpisah.";
        String dir=r.direction>0?"BULLISH":"BEARISH";
        M5TargetReceiptBook.Entry proposed=new M5TargetReceiptBook.Entry(kind,dir,r.cutoff,issued,r.end,r.target);
        boolean remembered=M5_TARGETS.remember(proposed,issued);
        if(!submit(()->{
            try{
                store.insert(kind,CandleTimeframe.M5,M5HorizonForecast.VERSION,dir,r.cutoff,issued,r.end,r.anchor,evidence,r.probability(),r.target);
                long now=System.currentTimeMillis();
                M5TargetReceiptBook.Entry durable=store.activeM5Target(kind,r.cutoff,now);
                if(durable==null)M5_TARGETS.discard(proposed);else M5_TARGETS.restore(durable,now);
            }catch(RuntimeException failure){M5_TARGETS.discard(proposed);offered.remove(id,r.cutoff);throw failure;}
        })){if(remembered)M5_TARGETS.discard(proposed);offered.remove(id,r.cutoff);}
    }
    public static void observeClosedM5(CandleEngine.Snapshot snap,long now){
        if(store==null||snap==null||snap.timeframe!=CandleTimeframe.M5||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||
                snap.lastResponseAtMs<=0||snap.lastResponseAtMs>now||snap.closed.isEmpty())return;
        Candle last=snap.closed.get(snap.closed.size()-1);
        if(!AdaptiveDirectionPair.nativeBar(last,CandleTimeframe.M5,now))return;
        List<Candle> copy=M5_SETTLEMENT.reserve(snap.closed);
        if(copy==null)return;
        if(!submit(()->{
            boolean finished=false;
            try{store.settleM5Horizons(copy,now);refreshCounts(now);finished=true;}
            finally{if(!finished)M5_SETTLEMENT.retry(copy);}
        }))M5_SETTLEMENT.retry(copy);
    }
    /** Candle objects are immutable. A repaired interior close (or new receipt)
     * changes the snapshot even when the latest open time is unchanged. */
    static final class M5SettlementOffer {
        private List<Candle> last;
        synchronized List<Candle> reserve(List<Candle> closed){
            if(closed.equals(last))return null;
            last=new ArrayList<>(closed);return last;
        }
        synchronized void retry(List<Candle> failed){if(last==failed)last=null;}
    }
    private static boolean mark(String key,long window){
        Long previous=offered.put(key,window);return previous==null||previous!=window;
    }
    private static void record(String kind,CandleTimeframe tf,String model,String direction,long window,long issued,long ends,double anchor,String evidence,String analog){
        if(store==null||model==null||!directional(direction)||(!"M1_PREVIEW".equals(kind)&&issued<window)||ends<=issued||!Double.isFinite(anchor)||anchor<=0)return;
        String id="record:"+kind+":"+tf;
        if(!mark(id,window))return;
        String frozenProbability=labelForScope(kind,tf,model,direction,analog,calibrationHorizon(kind,window,issued,ends),issued);
        if(!submit(()->{store.insert(kind,tf,model,direction,window,issued,ends,anchor,evidence,frozenProbability);
            if("CHART_END".equals(kind)||"M1_LATE".equals(kind))nextChartEnd=store.nextChartEnd();
        }))offered.remove(id,window);
    }
    private static long lastQuoteSecond=-1;
    public static synchronized void observeQuote(Long source,long now,double mid){
        AdaptiveDirectionAudit.observeQuote(source,now,mid);
        if(store==null||source==null||source<=0||source>now||now-source>END_TOLERANCE||!Double.isFinite(mid)||mid<=0)return;
        // Before the chart-end early return: M5 targets survive newer origins and Activity restart.
        // Only qualifying observed LIVE quotes are persisted, never a candle high/low inference.
        for(M5TargetReceiptBook.Entry hit:M5_TARGETS.reserveHits(source,now,mid)){
            if(!submit(()->{
                boolean finished=false;
                try{store.recordM5TargetTouch(hit,source,now,mid);finished=true;}
                finally{M5_TARGETS.completed(hit,finished);}
            }))M5_TARGETS.completed(hit,false);
        }
        // At most one settled audit operation per source second; direction is
        // sampled on the first valid post-horizon quote, not inferred from OHLC.
        if(source<nextChartEnd)return;
        long second=source/1000L;if(second<=lastQuoteSecond)return;lastQuoteSecond=second;
        submit(()->{if(store.settleChart(source,mid,now)>0){refreshCounts(now);monitorDrift(now);}nextChartEnd=store.nextChartEnd();});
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
        return current==null?"\nAudit visual belum tersedia.\n":current.evidenceReport(now)+current.m5SettledReport(now)+current.m5TargetEvidenceReport(now)+current.calibration(now).report("KALIBRASI HASIL AKTUAL — VISUAL BIQUOTE",96)+current.driftReport(now);
    }
    static final class Store extends SQLiteOpenHelper{
        Store(Context c){this(c,"xauusd_visual_forecast_accuracy.db");}
        Store(Context c,String name){super(c.getApplicationContext(),name,null,3);}
        @Override public void onCreate(SQLiteDatabase db){
            db.execSQL("CREATE TABLE visual (kind TEXT NOT NULL,frame TEXT NOT NULL,model TEXT NOT NULL,direction TEXT NOT NULL,window INTEGER NOT NULL,issued INTEGER NOT NULL,ends INTEGER NOT NULL,anchor REAL NOT NULL,result TEXT NOT NULL DEFAULT 'PENDING',actual REAL,settled_at INTEGER,evidence TEXT,issued_probability TEXT,target_price REAL,target_touch_at INTEGER,target_touch_received_at INTEGER,PRIMARY KEY(kind,frame,window))");
            db.execSQL("CREATE INDEX visual_pending ON visual(kind,result,ends)");
            db.execSQL("CREATE INDEX visual_m5_target ON visual(frame,ends,target_touch_at)");
        }
        @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
            if(oldVersion<2){db.execSQL("ALTER TABLE visual ADD COLUMN settled_at INTEGER");
                db.execSQL("ALTER TABLE visual ADD COLUMN evidence TEXT");db.execSQL("ALTER TABLE visual ADD COLUMN issued_probability TEXT");}
            if(oldVersion<3){db.execSQL("ALTER TABLE visual ADD COLUMN target_price REAL");
                db.execSQL("ALTER TABLE visual ADD COLUMN target_touch_at INTEGER");
                db.execSQL("ALTER TABLE visual ADD COLUMN target_touch_received_at INTEGER");
                db.execSQL("CREATE INDEX visual_m5_target ON visual(frame,ends,target_touch_at)");}
        }
        void insert(String kind,CandleTimeframe tf,String model,String direction,long window,long issued,long ends,double anchor){insert(kind,tf,model,direction,window,issued,ends,anchor,null,null);}
        void insert(String kind,CandleTimeframe tf,String model,String direction,long window,long issued,long ends,double anchor,String evidence,String probability){
            insert(kind,tf,model,direction,window,issued,ends,anchor,evidence,probability,Double.NaN);
        }
        void insert(String kind,CandleTimeframe tf,String model,String direction,long window,long issued,long ends,double anchor,String evidence,String probability,double target){
            SQLiteDatabase db=getWritableDatabase();ContentValues v=new ContentValues();
            v.put("kind",kind);v.put("frame",tf.name());v.put("model",model);v.put("direction",direction.toUpperCase(Locale.ROOT));
            v.put("window",window);v.put("issued",issued);v.put("ends",ends);v.put("anchor",anchor);v.put("evidence",evidence);v.put("issued_probability",probability);
            M5TargetReceiptBook.Entry e=new M5TargetReceiptBook.Entry(kind,direction.toUpperCase(Locale.ROOT),window,issued,ends,target);
            if(tf==CandleTimeframe.M5&&M5HorizonForecast.VERSION.equals(model)&&e.valid())v.put("target_price",target);
            db.insertWithOnConflict("visual",null,v,SQLiteDatabase.CONFLICT_IGNORE);
            db.execSQL("DELETE FROM visual WHERE kind=? AND frame=? AND window IN (SELECT window FROM visual WHERE kind=? AND frame=? ORDER BY window DESC LIMIT -1 OFFSET 300)",new Object[]{kind,tf.name(),kind,tf.name()});
        }
        private static M5TargetReceiptBook.Entry readTarget(Cursor c){
            return new M5TargetReceiptBook.Entry(c.getString(0),c.getString(1),c.getLong(2),c.getLong(3),c.getLong(4),c.getDouble(5));
        }
        List<M5TargetReceiptBook.Entry> activeM5Targets(long now){
            List<M5TargetReceiptBook.Entry> result=new ArrayList<>();
            try(Cursor c=getReadableDatabase().rawQuery("SELECT kind,direction,window,issued,ends,target_price FROM visual WHERE frame='M5' AND model=? AND target_price IS NOT NULL AND target_touch_at IS NULL AND issued<=? AND ends>?",
                    new String[]{M5HorizonForecast.VERSION,Long.toString(now),Long.toString(now)})){
                while(c.moveToNext()){M5TargetReceiptBook.Entry e=readTarget(c);if(e.valid())result.add(e);}
            }return result;
        }
        M5TargetReceiptBook.Entry activeM5Target(String kind,long window,long now){
            for(M5TargetReceiptBook.Entry e:activeM5Targets(now))if(e.kind.equals(kind)&&e.window==window)return e;
            return null;
        }
        boolean recordM5TargetTouch(M5TargetReceiptBook.Entry e,Long source,long now,double mid){
            if(e==null||!e.valid()||!ForecastTargetTouch.eligible(e.issued,e.end,source,now)||
                !ForecastTargetTouch.reached(e.direction,e.target,mid))return false;
            ContentValues v=new ContentValues();v.put("target_touch_at",source);v.put("target_touch_received_at",now);
            // Only the exact durable issued row can acquire a receipt; never change the frozen target.
            return getWritableDatabase().update("visual",v,"kind=? AND frame='M5' AND model=? AND window=? AND issued=? AND ends=? AND direction=? AND target_price=? AND target_touch_at IS NULL",
                    new String[]{e.kind,M5HorizonForecast.VERSION,Long.toString(e.window),Long.toString(e.issued),Long.toString(e.end),e.direction,Double.toString(e.target)})==1;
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
        // Exact native closed endpoint; every 5-minute bucket in the prediction path must exist.
        void settleM5Horizons(List<Candle> closed,long now){
            Map<Long,Candle> actual=new HashMap<>();
            for(Candle b:closed)if(AdaptiveDirectionPair.nativeBar(b,CandleTimeframe.M5,now)){
                if(actual.put(b.openTimeMs,b)!=null)return;
            }
            SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
            try{
                try(Cursor c=db.rawQuery("SELECT kind,window,issued,ends,anchor FROM visual WHERE frame='M5' AND kind IN ('M5_HORIZON_10','M5_HORIZON_15','M5_HORIZON_30') AND result='PENDING' AND ends<=?",new String[]{Long.toString(now)})){
                    while(c.moveToNext()){
                        String kind=c.getString(0);long start=c.getLong(1),issued=c.getLong(2),end=c.getLong(3);
                        int bars="M5_HORIZON_10".equals(kind)?2:"M5_HORIZON_15".equals(kind)?3:6;
                        if(end-start!=bars*CandleTimeframe.M5.durationMs)continue;
                        Candle last=null;boolean valid=true;
                        for(long t=start;t<end;t+=CandleTimeframe.M5.durationMs){
                            Candle b=actual.get(t);
                            if(b==null||b.receivedAtMs<issued){valid=false;break;}last=b;
                        }
                        if(!valid||last==null)continue;
                        int d=M5HorizonForecast.outcome(c.getDouble(4),last.close);
                        ContentValues v=new ContentValues();v.put("result",d>0?"BULLISH":d<0?"BEARISH":"DOJI");v.put("actual",last.close);v.put("settled_at",now);
                        db.update("visual",v,"kind=? AND frame='M5' AND window=? AND result='PENDING'",new String[]{kind,Long.toString(start)});
                    }
                }
                ContentValues missing=new ContentValues();missing.put("result","MISSING");missing.put("settled_at",now);
                db.update("visual",missing,"frame='M5' AND kind IN ('M5_HORIZON_10','M5_HORIZON_15','M5_HORIZON_30') AND result='PENDING' AND ends<?",new String[]{Long.toString(now-MISSING_AFTER)});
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
                    out.append(kind.startsWith("M5_HORIZON_")?String.valueOf(c.getString(6)).replace(" • "+ForecastTargetTouch.PENDING,"").replace(" • "+ForecastTargetTouch.HIT,"")+" • "+prob+" • hasil "+c.getString(8):"CHART_END".equals(kind)?ForecastEvidenceReview.rules(c.getString(3),c.getString(2),c.getString(6),prob):ForecastEvidenceReview.m1(c.getString(6),prob)).append('\n');
                }
            }
            return out.toString();
        }
        String m5SettledReport(long now){
            StringBuilder out=new StringBuilder("\nAUDIT M5 — HASIL AKHIR TERSIMPAN (WIB, bukan warna candle pertama)\n");
            for(String kind:new String[]{"M5_HORIZON_10","M5_HORIZON_15","M5_HORIZON_30"}){
                out.append(kind.substring("M5_HORIZON_".length())).append(" menit:\n");
                boolean found=false;
                try(Cursor c=getReadableDatabase().rawQuery("SELECT window,issued,ends,anchor,direction,result,actual,issued_probability,target_price,target_touch_at,target_touch_received_at FROM visual WHERE frame='M5' AND kind=? AND issued<=? AND settled_at<=? AND result IN ('BULLISH','BEARISH','DOJI') ORDER BY window DESC LIMIT 3",
                        new String[]{kind,Long.toString(now),Long.toString(now)})){
                    while(c.moveToNext()){
                        found=true;
                        out.append("Acuan ").append(MarketChatEngine.time(c.getLong(0))).append(" @ ").append(MarketChatEngine.price(c.getDouble(3)))
                            .append(" • terbit ").append(MarketChatEngine.time(c.getLong(1))).append(" • akhir ").append(MarketChatEngine.time(c.getLong(2)))
                            .append("\nPrediksi ").append(c.getString(4)).append(" • ").append(c.getString(7)==null?"Prob. —":c.getString(7))
                            .append(" • aktual ").append(c.getString(5)).append(" @ ").append(c.isNull(6)?"—":MarketChatEngine.price(c.getDouble(6)))
                            .append(c.getString(4).equals(c.getString(5))?" • BENAR\n":" • SALAH\n");
                        if(c.isNull(8))out.append("Target teknis: tidak tercatat (audit lama atau target belum valid).\n");
                        else{
                            out.append("Target teknis: ").append(MarketChatEngine.price(c.getDouble(8))).append(" • ");
                            if(!c.isNull(9)&&!c.isNull(10)&&c.getLong(10)<=now)out.append(ForecastTargetTouch.HIT).append(" (LIVE ").append(MarketChatEngine.time(c.getLong(9))).append(")\n");
                            else out.append("BELUM ADA BUKTI TERSENTUH LIVE (cakupan tick tidak dijamin).\n");
                        }
                    }
                }
                if(!found)out.append("Belum ada hasil aktual terverifikasi.\n");
            }
            return out.toString();
        }
        /** Independent receipt ledger; a missing terminal close cannot hide a
         * confirmed intrahorizon tick. All retained hits, not only three latest
         * settled direction rows. Never add a result or score from a touch. */
        String m5TargetEvidenceReport(long now){
            StringBuilder out=new StringBuilder("\nAUDIT M5 — BUKTI TARGET TERSENTUH LIVE (WIB, terpisah dari akurasi arah akhir)\n");
            boolean found=false;
            try(Cursor c=getReadableDatabase().rawQuery("SELECT kind,direction,window,issued,ends,target_price,target_touch_at,target_touch_received_at,result,settled_at FROM visual WHERE frame='M5' AND kind IN ('M5_HORIZON_10','M5_HORIZON_15','M5_HORIZON_30') AND issued<=? AND target_price IS NOT NULL AND target_touch_at IS NOT NULL AND target_touch_received_at<=? ORDER BY target_touch_at DESC,window DESC,kind",
                    new String[]{Long.toString(now),Long.toString(now)})){
                while(c.moveToNext()){
                    M5TargetReceiptBook.Entry e=readTarget(c);
                    long touch=c.getLong(6),receipt=c.getLong(7);
                    if(!e.valid()||!ForecastTargetTouch.eligible(e.issued,e.end,touch,receipt))continue;
                    found=true;
                    String result=c.getString(8);
                    boolean settled=!c.isNull(9)&&c.getLong(9)>=e.end&&c.getLong(9)<=now;
                    String directionStatus=settled&&("BULLISH".equals(result)||"BEARISH".equals(result)||"DOJI".equals(result))?
                            "ARAH AKHIR "+result: settled&&"MISSING".equals(result)?
                            "ARAH AKHIR BELUM TERVERIFIKASI (CLOSE TIDAK TERVERIFIKASI)":
                            "ARAH AKHIR BELUM TERVERIFIKASI (MENUNGGU CLOSE)";
                    out.append(e.kind.substring("M5_HORIZON_".length())).append(" menit • acuan ").append(MarketChatEngine.time(e.window))
                        .append(" • ").append(e.direction).append(" • target ").append(MarketChatEngine.price(e.target))
                        .append(" • ").append(ForecastTargetTouch.HIT).append(" (LIVE ").append(MarketChatEngine.time(touch))
                        .append(") • ").append(directionStatus).append('\n');
                }
            }
            if(!found)out.append("BELUM ADA BUKTI TERSENTUH LIVE (cakupan tick tidak dijamin).\n");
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
        LiveOutcomeCalibration.Builder calibration(long now){
            LiveOutcomeCalibration.Builder b=new LiveOutcomeCalibration.Builder(now);
            try(Cursor c=getReadableDatabase().rawQuery("SELECT kind,frame,model,direction,window,issued,ends,settled_at,result,anchor,actual FROM visual WHERE issued<=? ORDER BY window DESC LIMIT 3000",new String[]{Long.toString(now)})){
                while(c.moveToNext()){
                    String scope=calibrationKey(c.getString(0),CandleTimeframe.valueOf(c.getString(1)),c.getString(2),c.getString(3),
                            calibrationHorizon(c.getString(0),c.getLong(4),c.getLong(5),c.getLong(6)));
                    b.add(scope,c.getLong(4),c.getLong(5),c.getLong(6),c.isNull(7)?0:c.getLong(7),c.getString(3),c.getString(8));
                    // The displayed M1 price direction is relative to its locked
                    // LIVE quote, unlike the body label of the next-candle ledger.
                    // Re-use only the actually stored anchor and closed price,
                    // keeping outcome definitions and model versions separate.
                    if("M1_CLOSE".equals(c.getString(0))){
                        String anchorScope=calibrationKey("M1_ANCHOR_CLOSE",CandleTimeframe.M1,c.getString(2),c.getString(3),"acuan LIVE ke close 1m");
                        String result=c.getString(8);
                        if(LiveOutcomeCalibration.issued(result)&&!c.isNull(10)&&Double.isFinite(c.getDouble(9))&&c.getDouble(9)>0&&Double.isFinite(c.getDouble(10))&&c.getDouble(10)>0){
                            double move=c.getDouble(10)-c.getDouble(9);
                            result=move>=.02?"BULLISH":move<=-.02?"BEARISH":"DOJI";
                        }else if(!"PENDING".equals(result))result="UNKNOWN";
                        b.add(anchorScope,c.getLong(4),c.getLong(5),c.getLong(6),c.isNull(7)?0:c.getLong(7),c.getString(3),result);
                    }

                }
            }
            return b;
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


