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

import static com.xauusdpro99.data.prediction.CandlePathEngine.*;

/** Observes actual BiQuote source timestamps. Does not write into the trade or notification ledgers. */
public final class CandlePathAudit {
    private static final String TAG="CandlePathAudit", VERSION="PATH_V1";
    private static final ThreadPoolExecutor DISK=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(256),r->new Thread(r,"candle-path-audit"));
    private static final AtomicLong STREAM_EPOCH=new AtomicLong();
    static {DISK.allowCoreThreadTimeOut(true);}
    private static volatile CandlePathAudit shared;
    private final Store store;
    private final Map<String,Tracker> pending=new LinkedHashMap<>();
    private final Map<String,CandlePathVoice> voices=new HashMap<>();
    private static String key(CandleTimeframe frame,long open){return frame.name()+":"+open;}
    private volatile Quote last;
    private final EnumMap<CandleTimeframe,Long> statusOffered=new EnumMap<>(CandleTimeframe.class);
    private long epoch;
    private CandlePathAudit(Context c){store=new Store(c);}
    public static synchronized void initialize(Context c){
        if(shared!=null)return;
        CandlePathAudit a=new CandlePathAudit(c.getApplicationContext());
        submit(()->{
            ContentValues discarded=new ContentValues();discarded.put("result",Outcome.INCOMPLETE.name());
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
            last=null;
            for(Tracker t:pending.values())t.breakCoverage();
        }else{
            if(last==null||q.source>last.source)last=q;
            else if(q.source==last.source&&q.mid!=last.mid)last=null;
            for(Tracker t:pending.values())t.observe(q,now);
        }
        for(Map.Entry<String,CandlePathVoice> entry:voices.entrySet())entry.getValue().update(pending.get(entry.getKey()),last);
        flush();
    }
    static void onInserted(MarketAlertEngine.Input input,List<CandleForecastEngine.Forecast> inserted,
                           BiConsumer<CandleForecastEngine.Forecast,CandlePathVoice> speech){
        if(inserted.isEmpty())return;
        CandlePathAudit a=shared;
        long queuedEpoch=STREAM_EPOCH.get();
        if(a==null||input.zones==null||!submit(()->{
            for(CandleForecastEngine.Forecast f:inserted){
                CandlePathVoice voice=null;
                try{
                    a.reconcile();long now=System.currentTimeMillis();a.expire(now);a.flush();
                    if(queuedEpoch==a.epoch)voice=a.lock(input,f,now,speech!=null);
                }catch(RuntimeException e){Log.w(TAG,"PATH_LOCK_FAILED",e);}
                dispatchSpeech(speech,f,voice);
            }
        }))for(CandleForecastEngine.Forecast f:inserted)dispatchSpeech(speech,f,null);
    }
    private static void dispatchSpeech(BiConsumer<CandleForecastEngine.Forecast,CandlePathVoice> hook,CandleForecastEngine.Forecast f,CandlePathVoice voice){
        if(hook!=null)try{hook.accept(f,voice);}catch(RuntimeException e){Log.w(TAG,"PATH_VOICE_DISPATCH_FAILED",e);}
    }
    private CandlePathVoice lock(MarketAlertEngine.Input input,CandleForecastEngine.Forecast f,long now,boolean narrate){
        boolean bullish=f.direction==CandleForecastEngine.Direction.BULLISH;
        if(!bullish&&f.direction!=CandleForecastEngine.Direction.BEARISH)return null;
        String id=key(f.frame,f.targetOpen);
        if(pending.containsKey(id))return null;
        IndicatorEngine.Result indicator=input.indicators.get(f.frame);
        SupplyDemandEngine.Result source=input.zones.get(f.frame);
        if(indicator==null||indicator.atr14==null||source==null||!f.frame.name().equals(source.timeframe)||
            source.validity==null||!source.validity.startsWith("VALID CLOSED OHLC")||
            source.updatedAtMs<f.targetOpen||source.updatedAtMs>f.generatedAt)return null;
        List<Zone> zones=new ArrayList<>();
        for(SupplyDemandEngine.Zone z:source.activeZones())
            zones.add(new Zone(z.type==SupplyDemandEngine.ZoneType.DEMAND,z.lower,z.upper,z.confirmedAtMs));
        Plan plan=select(f.frame,f.targetOpen,now,bullish,indicator.atr14,last,zones);
        if(plan==null||!store.insert(plan))return null;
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
            if(t.outcome!=Outcome.PENDING){
                CandlePathVoice voice=voices.remove(key(t.plan.frame,t.plan.open));if(voice!=null)voice.cancel();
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
        Store(Context c,String name){super(c,name,null,1);}
        @Override public void onCreate(SQLiteDatabase db){
            db.execSQL("CREATE TABLE paths (frame TEXT NOT NULL, candle INTEGER NOT NULL, locked INTEGER NOT NULL, ends INTEGER NOT NULL, description TEXT NOT NULL, result TEXT NOT NULL, first_at INTEGER NOT NULL DEFAULT 0, second_at INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(frame,candle))");
        }
        @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){}
        boolean insert(Plan p){
            ContentValues v=new ContentValues();
            v.put("frame",p.frame.name());v.put("candle",p.open);v.put("locked",p.locked);v.put("ends",p.close);
            v.put("result",Outcome.PENDING.name());
            v.put("description",p.downFirst?"Turun ke A "+level(p.first.low)+"–"+level(p.first.high)+", lalu naik ke B "+level(p.second.low)+"–"+level(p.second.high)+" | Batal ≤ "+level(p.invalidation):
                "Naik ke A "+level(p.first.low)+"–"+level(p.first.high)+", lalu turun ke B "+level(p.second.low)+"–"+level(p.second.high)+" | Batal ≥ "+level(p.invalidation));
            SQLiteDatabase db=getWritableDatabase();
            long id=db.insertWithOnConflict("paths",null,v,SQLiteDatabase.CONFLICT_IGNORE);
            if(id<0)return false;
            db.execSQL("DELETE FROM paths WHERE frame=? AND candle IN (SELECT candle FROM paths WHERE frame=? ORDER BY candle DESC LIMIT -1 OFFSET 300)",new Object[]{p.frame.name(),p.frame.name()});
            return true;
        }
        void finish(Tracker t){
            ContentValues v=new ContentValues();v.put("result",t.outcome.name());v.put("first_at",t.firstAt);v.put("second_at",t.secondAt);
            getWritableDatabase().update("paths",v,"frame=? AND candle=? AND result=?",new String[]{t.plan.frame.name(),Long.toString(t.plan.open),Outcome.PENDING.name()});
        }
        String report(long now,Map<String,Tracker> active){
            SQLiteDatabase db=getReadableDatabase();
            StringBuilder s=new StringBuilder("Eksperimen "+VERSION+" | bukan sinyal entry\nPrediksi dikunci sebelum tick yang dinilai. Dua zona dari supply/demand terkonfirmasi. Bila bukti kurang: MIXED / menunggu. Audit menggunakan mid BiQuote, bukan OHLC atau harga transaksi. Celah tick >10 detik, loncatan ambigu, atau proses terputus tidak dinilai.\n");
            for(CandleTimeframe tf:CandleForecastEngine.FRAMES){
                s.append("\n").append(tf).append("\n");
                try(Cursor c=db.rawQuery("SELECT candle,locked,ends,description,result,first_at,second_at FROM paths WHERE frame=? ORDER BY candle DESC LIMIT 1",new String[]{tf.name()})){
                    if(!c.moveToFirst())s.append("MIXED / belum ada jalur terkunci.\n");
                    else{
                        Tracker t=active.get(key(tf,c.getLong(0)));
                        s.append(now<c.getLong(2)&&t!=null?"Skenario candle aktif: ":"Skenario terakhir (histori): ").append(c.getString(3))
                         .append("\nDikunci ").append(chartTime(c.getLong(1))).append(" | Tutup ").append(chartTime(c.getLong(2)))
                         .append("\nHasil: ").append(result(c.getString(4))).append(" | A ").append(chartTime(t!=null?t.firstAt:c.getLong(5)))
                         .append(" | B ").append(chartTime(t!=null?t.secondAt:c.getLong(6))).append('\n');
                    }
                }
                EnumMap<Outcome,Integer> counts=new EnumMap<>(Outcome.class);
                try(Cursor c=db.rawQuery("SELECT result,COUNT(*) FROM paths WHERE frame=? GROUP BY result",new String[]{tf.name()})){
                    while(c.moveToNext())counts.put(Outcome.valueOf(c.getString(0)),c.getInt(1));
                }
                int ordered=counts.getOrDefault(Outcome.BOTH_ORDERED,0),wrong=counts.getOrDefault(Outcome.SECOND_BEFORE_FIRST,0),
                    invalid=counts.getOrDefault(Outcome.INVALIDATED,0),firstOnly=counts.getOrDefault(Outcome.FIRST_ONLY,0),neither=counts.getOrDefault(Outcome.NEITHER,0),eligible=ordered+wrong+invalid+firstOnly+neither;
                s.append("A→B: ").append(eligible==0?"belum teruji":ForecastAccuracy.rate(ordered,eligible))
                 .append(" | B dahulu ").append(wrong).append(" | Invalid ").append(invalid).append(" | Hanya A ").append(firstOnly)
                 .append(" | Tanpa sentuhan ").append(neither).append(" | Data kurang ").append(counts.getOrDefault(Outcome.INCOMPLETE,0))
                 .append(" | Menunggu ").append(counts.getOrDefault(Outcome.PENDING,0)).append('\n');
            }
            return s.append("\nPersentase adalah hasil observasi historis, bukan jaminan. Retensi 300 jalur per timeframe.").toString();
        }
    }
}
