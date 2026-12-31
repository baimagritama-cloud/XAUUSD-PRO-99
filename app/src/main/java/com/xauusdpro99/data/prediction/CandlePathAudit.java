package com.xauusdpro99.data.prediction;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;
import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.data.connection.BiquoteTick;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.structure.SupplyDemandEngine;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

import static com.xauusdpro99.data.prediction.CandlePathEngine.*;

/** Observes actual BiQuote source timestamps. Does not write into the trade or notification ledgers. */
public final class CandlePathAudit {
    private static final String TAG="CandlePathAudit", VERSION="PATH_V2";
    private static final ThreadPoolExecutor DISK=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(256),r->new Thread(r,"candle-path-audit"));
    private static final AtomicLong STREAM_EPOCH=new AtomicLong();
    static {DISK.allowCoreThreadTimeOut(true);}
    private static volatile CandlePathAudit shared;
    private final Store store;
    private final Map<String,Tracker> pending=new LinkedHashMap<>();
    private final Map<String,CandlePathVoice> voices=new HashMap<>();
    private static String key(CandleTimeframe frame,long open){return frame.name()+":"+open;}
    private volatile Quote last;
    private final Deque<Quote> tape=new ArrayDeque<>();
    private final EnumMap<CandleTimeframe,PathInput> awaiting=new EnumMap<>(CandleTimeframe.class);
    private long unreliableThrough;

    private static final class PathInput {
        final CandleForecastEngine.Forecast forecast;
        final double atr;
        final List<Zone> zones;
        final BiConsumer<CandleForecastEngine.Forecast,CandlePathVoice> speech;
        final BooleanSupplier ownerCurrent,publicationCurrent;
        PathInput(CandleForecastEngine.Forecast f,double atr,List<Zone> zones,BiConsumer<CandleForecastEngine.Forecast,CandlePathVoice> speech,BooleanSupplier ownerCurrent,BooleanSupplier publicationCurrent){
            this.forecast=f;this.atr=atr;this.zones=zones;this.speech=speech;
            this.ownerCurrent=ownerCurrent;this.publicationCurrent=publicationCurrent;
        }
    }
    private final EnumMap<CandleTimeframe,Long> statusOffered=new EnumMap<>(CandleTimeframe.class);
    private long epoch;
    private CandlePathAudit(Context c){store=new Store(c);}
    public static synchronized void initialize(Context c){
        if(shared!=null)return;
        CandlePathAudit a=new CandlePathAudit(c.getApplicationContext());
        submit(()->{
            ContentValues discarded=new ContentValues();discarded.put("result",Outcome.INCOMPLETE.name());discarded.put("settled_at",System.currentTimeMillis());
            a.store.getWritableDatabase().update("paths",discarded,"result=?",new String[]{Outcome.PENDING.name()});
        });
        shared=a;
    }
    private static boolean submit(Runnable run){
        try{DISK.execute(()->{try{run.run();}catch(RuntimeException e){Log.w(TAG,"PATH_AUDIT_WORK_FAILED",e);}});return true;}
        catch(RejectedExecutionException e){STREAM_EPOCH.incrementAndGet();Log.w(TAG,"PATH_QUEUE_GAP");return false;}
    }
    /** Drop pending coverage on source loss or a monitoring-owner connection reset. */
    public static void invalidate(){
        CandlePathAudit a=shared;
        if(a==null)return;
        STREAM_EPOCH.incrementAndGet();
        submit(a::reconcile);
    }
    private void reconcile(){
        long current=STREAM_EPOCH.get();
        if(current==epoch)return;
        epoch=current;last=null;
        tape.clear();awaiting.clear();unreliableThrough=System.currentTimeMillis();
        for(Tracker t:pending.values())t.breakCoverage();
        for(CandlePathVoice voice:voices.values())voice.cancel();
        flush();
    }
    public static final class RolloverStatus {
        public final CandleTimeframe frame;
        public final long open;
        private final long epoch;
        RolloverStatus(CandleTimeframe frame,long open,long epoch){this.frame=frame;this.open=open;this.epoch=epoch;}
    }
    public static boolean statusFresh(RolloverStatus status,long now){
        CandlePathAudit a=shared;
        Quote q=a==null?null:a.last;
        return status!=null&&q!=null&&status.epoch==STREAM_EPOCH.get()&&q.valid(now)&&
                CandlePathCadence.statusOpen(status.frame,q.source,now)==status.open;
    }
    public static void tick(BiquoteTick tick,long received,Long source,boolean live){
        tick(tick,received,source,live,null);
    }
    public static void tick(BiquoteTick tick,long received,Long source,boolean live,
                            Consumer<RolloverStatus> statusSpeech){
        CandlePathAudit a=shared;if(a==null)return;
        long now=System.currentTimeMillis(), queuedEpoch=STREAM_EPOCH.get();
        Quote quote=live&&tick!=null&&source!=null&&tick.isValidFor("XAUUSD")?new Quote(source,received,tick.mid):null;
        submit(()->{
            a.reconcile();
            if(queuedEpoch!=a.epoch)return;
            a.observeQuote(quote,now);
            if(quote!=null&&quote==a.last&&quote.valid(now))a.retryPaths(System.currentTimeMillis());
            if(statusSpeech!=null&&quote!=null&&quote==a.last&&quote.valid(now))
                a.offerStatus(quote,now,statusSpeech);
        });
    }
    private void offerStatus(Quote q,long now,Consumer<RolloverStatus> speech){
        for(CandleTimeframe frame:CandleForecastEngine.FRAMES){
            long open=CandlePathCadence.statusOpen(frame,q.source,now);
            if(open<0||statusOffered.getOrDefault(frame,-1L)>=open)continue;
            statusOffered.put(frame,open);
            speech.accept(new RolloverStatus(frame,open,epoch));
        }
    }
    private void observeQuote(Quote q,long now){
        expire(now);
        if(q==null||!q.valid(now)){
            if(last!=null)unreliableThrough=Math.max(unreliableThrough,now);
            last=null;tape.clear();
            for(Tracker t:pending.values())t.breakCoverage();
        }else{
            Quote previous=tape.peekLast();
            if(previous!=null&&(q.source<previous.source||(q.source==previous.source&&q.mid!=previous.mid))){
                unreliableThrough=Math.max(unreliableThrough,previous.source);
                last=null;tape.clear();
            }else if(previous==null||q.source>previous.source){
                last=q;tape.addLast(q);
                while(tape.size()>192||q.source-tape.peekFirst().source>35_000L)tape.removeFirst();
            }
            for(Tracker t:pending.values())t.observe(q,now);
        }
        for(Map.Entry<String,CandlePathVoice> entry:voices.entrySet())entry.getValue().update(pending.get(entry.getKey()),last);
        flush();
    }
    static void onInserted(MarketAlertEngine.Input input,List<CandleForecastEngine.Forecast> inserted,
                           BiConsumer<CandleForecastEngine.Forecast,CandlePathVoice> speech){
        onInserted(input,inserted,speech,()->true,()->true);
    }
    static void onInserted(MarketAlertEngine.Input input,List<CandleForecastEngine.Forecast> inserted,
                           BiConsumer<CandleForecastEngine.Forecast,CandlePathVoice> speech,
                           BooleanSupplier ownerCurrent,BooleanSupplier publicationCurrent){
        if(inserted.isEmpty()||!ownerCurrent.getAsBoolean()||!publicationCurrent.getAsBoolean())return;
        CandlePathAudit a=shared;
        long queuedEpoch=STREAM_EPOCH.get();
        if(a==null||input.zones==null||!submit(()->{
            for(CandleForecastEngine.Forecast f:inserted){
                if(!ownerCurrent.getAsBoolean())continue;
                CandlePathVoice voice=null;
                try{
                    a.reconcile();long now=System.currentTimeMillis();a.expire(now);a.flush();
                    if(queuedEpoch==a.epoch&&ownerCurrent.getAsBoolean()&&publicationCurrent.getAsBoolean()){
                        a.store.observeOpportunity(f,now);
                        PathInput candidate=prepare(input,f,speech,ownerCurrent,publicationCurrent);
                        if(candidate!=null&&CandleForecastEngine.onTime(f.targetOpen,now)){
                            Plan plan=a.tryLock(candidate,now);
                            if(plan!=null)voice=a.track(plan,speech!=null);
                            else a.awaiting.put(f.frame,candidate);
                        }
                    }
                }catch(RuntimeException e){Log.w(TAG,"PATH_LOCK_FAILED",e);}
                if(ownerCurrent.getAsBoolean()&&publicationCurrent.getAsBoolean())dispatchSpeech(speech,f,voice);
            }
        }))for(CandleForecastEngine.Forecast f:inserted)if(ownerCurrent.getAsBoolean()&&publicationCurrent.getAsBoolean())dispatchSpeech(speech,f,null);
    }
    private static void dispatchSpeech(BiConsumer<CandleForecastEngine.Forecast,CandlePathVoice> hook,CandleForecastEngine.Forecast f,CandlePathVoice voice){
        if(hook!=null)try{
            Log.i(TAG,"FORECAST_VOICE_OFFER tf="+f.frame+" path="+(voice!=null)+
                    " close_to_offer_ms="+(System.currentTimeMillis()-f.targetOpen));
            hook.accept(f,voice);
        }catch(RuntimeException e){Log.w(TAG,"PATH_VOICE_DISPATCH_FAILED",e);}
    }
    private static PathInput prepare(MarketAlertEngine.Input input,CandleForecastEngine.Forecast f,
                                     BiConsumer<CandleForecastEngine.Forecast,CandlePathVoice> speech,
                                     BooleanSupplier ownerCurrent,BooleanSupplier publicationCurrent){
        IndicatorEngine.Result indicator=input.indicators.get(f.frame);
        SupplyDemandEngine.Result source=input.zones.get(f.frame);
        if(indicator==null||indicator.atr14==null||source==null||!f.frame.name().equals(source.timeframe)||
            source.validity==null||!source.validity.startsWith("VALID CLOSED OHLC")||
            source.updatedAtMs<f.targetOpen||source.updatedAtMs>f.generatedAt)return null;
        List<Zone> zones=new ArrayList<>();
        for(SupplyDemandEngine.Zone z:source.activeZones())
            zones.add(new Zone(z.type==SupplyDemandEngine.ZoneType.DEMAND,z.lower,z.upper,z.confirmedAtMs));
        return new PathInput(f,indicator.atr14,zones,speech,ownerCurrent,publicationCurrent);
    }
    private Plan tryLock(PathInput input,long now){
        CandleForecastEngine.Forecast f=input.forecast;
        if(!input.ownerCurrent.getAsBoolean()||!input.publicationCurrent.getAsBoolean())return null;
        if(unreliableThrough>=f.targetOpen||pending.containsKey(key(f.frame,f.targetOpen)))return null;
        int legacy=f.direction==CandleForecastEngine.Direction.BULLISH?DOWN:
            f.direction==CandleForecastEngine.Direction.BEARISH?UP:UNKNOWN;
        Plan plan=selectOrdered(f.frame,f.targetOpen,now,input.atr,last,input.zones,new ArrayList<>(tape),legacy);
        return plan!=null&&input.ownerCurrent.getAsBoolean()&&input.publicationCurrent.getAsBoolean()&&store.insert(plan)?plan:null;
    }
    private void retryPaths(long now){
        Iterator<PathInput> it=awaiting.values().iterator();
        while(it.hasNext()){
            PathInput candidate=it.next();
            if(!candidate.ownerCurrent.getAsBoolean()||!CandleForecastEngine.onTime(candidate.forecast.targetOpen,now)||unreliableThrough>=candidate.forecast.targetOpen){it.remove();continue;}
            Plan plan=tryLock(candidate,now);
            if(plan==null)continue;
            it.remove();
            CandlePathVoice voice=track(plan,candidate.speech!=null);
            if(voice!=null&&candidate.ownerCurrent.getAsBoolean()&&candidate.publicationCurrent.getAsBoolean())dispatchSpeech(candidate.speech,candidate.forecast,voice);
        }
    }
    private CandlePathVoice track(Plan plan,boolean narrate){
        String id=key(plan.frame,plan.open);
        pending.put(id,new Tracker(plan));
        if(!narrate)return null;
        CandlePathVoice voice=new CandlePathVoice(plan,epoch);voices.put(id,voice);
        return voice;
    }
    public static boolean voiceFresh(CandlePathVoice voice,long now,Double bid,Double ask){
        return voice!=null&&voice.fresh(STREAM_EPOCH.get(),now,bid,ask);
    }
    private void expire(long now){for(Tracker t:pending.values())t.expire(now);}
    private void flush(){
        Iterator<Tracker> it=pending.values().iterator();
        while(it.hasNext()){
            Tracker t=it.next();
            if(t.plan.version==2&&t.verifiedFirst!=UNKNOWN&&!t.firstSaved){store.saveFirst(t);t.firstSaved=true;}
            if(t.outcome!=Outcome.PENDING){
                CandlePathVoice voice=voices.remove(key(t.plan.frame,t.plan.open));if(voice!=null)voice.cancel();
                if(t.waitingForFirstProof())continue;
                store.finish(t);it.remove();
            }
        }
    }
    public static void read(Consumer<String> callback){
        CandlePathAudit a=shared;
        if(a==null){callback.accept("Audit jalur belum siap.");return;}
        if(!submit(()->{
            String report;
            try{a.reconcile();long now=System.currentTimeMillis();a.expire(now);a.flush();report=a.store.report(now,a.pending);}
            catch(RuntimeException e){Log.w(TAG,"PATH_READ_FAILED",e);report="Audit jalur gagal dibaca.";}
            callback.accept(report);
        }))callback.accept("Audit jalur sibuk. Coba lagi.");
    }
    private static String chartTime(long t){
        SimpleDateFormat f=new SimpleDateFormat("dd/MM HH:mm:ss 'WIB'",Locale.US);f.setTimeZone(TimeZone.getTimeZone("Asia/Jakarta"));
        return t>0?f.format(new Date(t)):"—";
    }
    private static String level(double p){return String.format(Locale.US,"%.2f",p);}
    private static String result(String r){switch(Outcome.valueOf(r)){
        case BOTH_ORDERED:return "A lalu B teramati";
        case SECOND_BEFORE_FIRST:return "B teramati dulu";
        case INVALIDATED:return "invalidasi tersentuh";
        case FIRST_ONLY:return "hanya A teramati";
        case NEITHER:return "A dan B tidak teramati";
        case INCOMPLETE:return "tick tidak memadai";
        default:return "masih diamati";
    }}
    static final class Store extends SQLiteOpenHelper {
        Store(Context c){this(c,"xauusd_candle_paths.db");}
        Store(Context c,String name){super(c,name,null,3);}
        @Override public void onCreate(SQLiteDatabase db){
            db.execSQL("CREATE TABLE paths (frame TEXT NOT NULL, candle INTEGER NOT NULL, locked INTEGER NOT NULL, ends INTEGER NOT NULL, description TEXT NOT NULL, result TEXT NOT NULL, first_at INTEGER NOT NULL DEFAULT 0, second_at INTEGER NOT NULL DEFAULT 0, version INTEGER NOT NULL DEFAULT 1, pick INTEGER NOT NULL DEFAULT 0, nearest INTEGER NOT NULL DEFAULT 0, legacy INTEGER NOT NULL DEFAULT 0, first_verified INTEGER NOT NULL DEFAULT 0, first_verified_at INTEGER NOT NULL DEFAULT 0, settled_at INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(frame,candle))");
            opportunityTable(db);
        }
        @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
            if(oldVersion<2){
                for(String name:new String[]{"version","pick","nearest","legacy","first_verified"})
                    db.execSQL("ALTER TABLE paths ADD COLUMN "+name+" INTEGER NOT NULL DEFAULT "+("version".equals(name)?1:0));
                opportunityTable(db);
            }
            if(oldVersion<3){
                db.execSQL("ALTER TABLE paths ADD COLUMN first_verified_at INTEGER NOT NULL DEFAULT 0");
                db.execSQL("ALTER TABLE paths ADD COLUMN settled_at INTEGER NOT NULL DEFAULT 0");
            }
        }
        private static void opportunityTable(SQLiteDatabase db){
            db.execSQL("CREATE TABLE path_v2_windows (frame TEXT NOT NULL, candle INTEGER NOT NULL, PRIMARY KEY(frame,candle))");
        }
        void observeOpportunity(CandleForecastEngine.Forecast f,long now){
            if(!CandleForecastEngine.onTime(f.targetOpen,now))return;
            ContentValues values=new ContentValues();values.put("frame",f.frame.name());values.put("candle",f.targetOpen);
            SQLiteDatabase db=getWritableDatabase();
            if(db.insertWithOnConflict("path_v2_windows",null,values,SQLiteDatabase.CONFLICT_IGNORE)>=0)
                db.execSQL("DELETE FROM path_v2_windows WHERE frame=? AND candle IN (SELECT candle FROM path_v2_windows WHERE frame=? ORDER BY candle DESC LIMIT -1 OFFSET 300)",new Object[]{f.frame.name(),f.frame.name()});
        }
        boolean insert(Plan p){
            ContentValues v=new ContentValues();
            v.put("frame",p.frame.name());v.put("candle",p.open);v.put("locked",p.locked);v.put("ends",p.close);
            v.put("result",Outcome.PENDING.name());
            v.put("version",p.version);v.put("pick",p.downFirst?DOWN:UP);v.put("nearest",p.nearest);v.put("legacy",p.legacy);
            v.put("description",p.downFirst?"Turun ke A "+level(p.first.low)+"–"+level(p.first.high)+", lalu naik ke B "+level(p.second.low)+"–"+level(p.second.high)+" | Batal ≤ "+level(p.invalidation):
                "Naik ke A "+level(p.first.low)+"–"+level(p.first.high)+", lalu turun ke B "+level(p.second.low)+"–"+level(p.second.high)+" | Batal ≥ "+level(p.invalidation));
            SQLiteDatabase db=getWritableDatabase();
            long id=db.insertWithOnConflict("paths",null,v,SQLiteDatabase.CONFLICT_IGNORE);
            if(id<0)return false;
            db.execSQL("DELETE FROM paths WHERE frame=? AND candle IN (SELECT candle FROM paths WHERE frame=? ORDER BY candle DESC LIMIT -1 OFFSET 300)",new Object[]{p.frame.name(),p.frame.name()});
            return true;
        }
        void saveFirst(Tracker t){saveFirst(t,System.currentTimeMillis());}
        void saveFirst(Tracker t,long recordedAt){
            long source=t.firstAt>0?t.firstAt:t.secondAt;
            if(t.plan.version!=2||t.verifiedFirst==UNKNOWN||source<=t.plan.locked||source>=t.plan.close||recordedAt<source)return;
            ContentValues v=new ContentValues();v.put("first_verified",t.verifiedFirst);
            v.put("first_at",t.firstAt);v.put("second_at",t.secondAt);v.put("first_verified_at",recordedAt);
            getWritableDatabase().update("paths",v,"frame=? AND candle=? AND result=? AND first_verified_at=0",
                new String[]{t.plan.frame.name(),Long.toString(t.plan.open),Outcome.PENDING.name()});
        }
        void finish(Tracker t){finish(t,System.currentTimeMillis());}
        void finish(Tracker t,long recordedAt){
            if(t.outcome==Outcome.PENDING||recordedAt<t.plan.locked)return;
            SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
            try{
                // Retain the first verification receipt, including after a later gap.
                saveFirst(t,recordedAt);
                ContentValues v=new ContentValues();v.put("result",t.outcome.name());v.put("first_at",t.firstAt);v.put("second_at",t.secondAt);v.put("first_verified",t.verifiedFirst);v.put("settled_at",recordedAt);
                db.update("paths",v,"frame=? AND candle=? AND result=?",new String[]{t.plan.frame.name(),Long.toString(t.plan.open),Outcome.PENDING.name()});
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }
        LivePathCalibration calibration(long now){
            LivePathCalibration l=new LivePathCalibration(now);
            try(Cursor c=getReadableDatabase().rawQuery("SELECT frame,candle,locked,ends,version,pick,first_verified,nearest,legacy,first_at,second_at,first_verified_at,settled_at,result FROM paths WHERE version=2 AND locked<=? ORDER BY candle DESC LIMIT 1500",new String[]{Long.toString(now)})){
                while(c.moveToNext()){
                    CandleTimeframe tf=CandleTimeframe.valueOf(c.getString(0));
                    l.add(tf.name(),tf.durationMs,c.getInt(4),c.getLong(1),c.getLong(2),c.getLong(3),c.getInt(5),c.getInt(6),c.getInt(7),c.getInt(8),c.getLong(9),c.getLong(10),c.getLong(11),c.getLong(12),c.getString(13));
                }
            }
            return l;
        }
        String report(long now,Map<String,Tracker> active){
            SQLiteDatabase db=getReadableDatabase();
            LivePathCalibration calibration=calibration(now);
            Map<String,LiveOutcomeCalibration.Result> calibrated=calibration.evaluate();
            StringBuilder s=new StringBuilder("Eksperimen "+VERSION+" | bukan sinyal entry\nGerakan pertama dinilai terpisah dari arah penutupan. Prediksi dikunci sebelum tick yang dinilai. Dua zona dari supply/demand terkonfirmasi. Bila bukti kurang: MIXED / menunggu. Audit menggunakan mid BiQuote, bukan OHLC atau harga transaksi. Celah tick >10 detik, loncatan ambigu, atau proses terputus tidak dinilai.\n");
            for(CandleTimeframe tf:CandleForecastEngine.FRAMES){
                s.append("\n").append(tf).append("\n");
                try(Cursor c=db.rawQuery("SELECT candle,locked,ends,description,result,first_at,second_at,version,pick FROM paths WHERE frame=? ORDER BY candle DESC LIMIT 1",new String[]{tf.name()})){
                    if(!c.moveToFirst())s.append("MIXED / belum ada jalur terkunci.\n");
                    else{
                        Tracker t=active.get(key(tf,c.getLong(0)));
                        s.append(now<c.getLong(2)&&t!=null?"Skenario candle aktif: ":"Skenario terakhir (histori): ").append(c.getString(3))
                         .append("\nDikunci ").append(chartTime(c.getLong(1))).append(" | Tutup ").append(chartTime(c.getLong(2)))
                         .append("\n").append(c.getInt(7)==2?LivePathCalibration.label(calibrated,tf.name(),c.getInt(8)):"Prob. jalur — (model V1 historis)").append("\nHasil: ").append(result(c.getString(4))).append(" | A ").append(chartTime(t!=null?t.firstAt:c.getLong(5)))
                         .append(" | B ").append(chartTime(t!=null?t.secondAt:c.getLong(6))).append('\n');
                        long firstAt=t!=null?t.firstAt:c.getLong(5),secondAt=t!=null?t.secondAt:c.getLong(6);
                        s.append("Target A: ").append(ForecastTargetTouch.status(firstAt>0)).append(" | Target B: ").append(ForecastTargetTouch.status(secondAt>0)).append(" (berdasarkan bukti jalur yang tersedia)\n");
                    }
                }
                int analyzed=0,lockedV2=0;
                try(Cursor c=db.rawQuery("SELECT COUNT(*), COUNT(p.candle) FROM path_v2_windows w LEFT JOIN paths p ON p.frame=w.frame AND p.candle=w.candle AND p.version=2 WHERE w.frame=?",new String[]{tf.name()})){
                    if(c.moveToFirst()){analyzed=c.getInt(0);lockedV2=c.getInt(1);}
                }
                s.append("V2: ").append(lockedV2).append('/').append(analyzed).append(" analisis mengunci jalur | Tanpa jalur ").append(analyzed-lockedV2).append('\n');
                resultSummary(db,s,tf,2);
                pairedFirst(db,s,tf,"nearest","zona terdekat");
                pairedFirst(db,s,tf,"legacy","aturan lama pada titik yang sama");
                resultSummary(db,s,tf,1);
            }
            return s.append(calibration.report()).append("\nPersentase adalah hasil observasi historis, bukan jaminan. Retensi 300 jalur per timeframe. Bukti lama tanpa waktu verifikasi tidak masuk kalibrasi.").toString();
        }
        private static void resultSummary(SQLiteDatabase db,StringBuilder s,CandleTimeframe tf,int version){
            EnumMap<Outcome,Integer> counts=new EnumMap<>(Outcome.class);
            try(Cursor c=db.rawQuery("SELECT result,COUNT(*) FROM paths WHERE frame=? AND version=? GROUP BY result",new String[]{tf.name(),Integer.toString(version)})){
                while(c.moveToNext())counts.put(Outcome.valueOf(c.getString(0)),c.getInt(1));
            }
            if(version==1&&counts.isEmpty())return;
            int ordered=counts.getOrDefault(Outcome.BOTH_ORDERED,0),wrong=counts.getOrDefault(Outcome.SECOND_BEFORE_FIRST,0),
                invalid=counts.getOrDefault(Outcome.INVALIDATED,0),firstOnly=counts.getOrDefault(Outcome.FIRST_ONLY,0),
                neither=counts.getOrDefault(Outcome.NEITHER,0),eligible=ordered+wrong+invalid+firstOnly+neither;
            s.append(version==2?"V2 A→B: ":"Histori V1 A→B: ").append(eligible==0?"belum teruji":ForecastAccuracy.rate(ordered,eligible))
                .append(" | B dahulu ").append(wrong).append(" | Invalid ").append(invalid).append(" | Hanya A ").append(firstOnly)
                .append(" | Tanpa sentuhan ").append(neither).append(" | Data kurang ").append(counts.getOrDefault(Outcome.INCOMPLETE,0))
                .append(" | Menunggu ").append(counts.getOrDefault(Outcome.PENDING,0)).append('\n');
        }

        private static void pairedFirst(SQLiteDatabase db,StringBuilder s,CandleTimeframe tf,String comparator,String name){
            int seen=0,engine=0,baseline=0;
            // The only callers pass fixed schema column names, never user or provider input.
            try(Cursor c=db.rawQuery("SELECT pick, first_verified, "+comparator+" FROM paths WHERE frame=? AND version=2 AND first_verified<>0 AND "+comparator+"<>0",new String[]{tf.name()})){
                while(c.moveToNext()){seen++;if(c.getInt(0)==c.getInt(1))engine++;if(c.getInt(2)==c.getInt(1))baseline++;}
            }
            s.append("Zona pertama vs ").append(name).append(": ");
            if(seen==0)s.append("belum teruji");
            else s.append("V2 ").append(ForecastAccuracy.rate(engine,seen)).append(" | pembanding ").append(ForecastAccuracy.rate(baseline,seen));
            s.append('\n');
        }
    }
}
