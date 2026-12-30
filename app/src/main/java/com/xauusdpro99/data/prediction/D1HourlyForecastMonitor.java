package com.xauusdpro99.data.prediction;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.structure.*;
import com.xauusdpro99.data.news.EconomicNewsEngine;
import com.xauusdpro99.notification.*;
import com.xauusdpro99.voice.VoiceEngine;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import static com.xauusdpro99.data.prediction.D1HourlyForecastEngine.*;

/** One bounded background worker shared by foreground and service. No signal/trade-engine effects. */
public final class D1HourlyForecastMonitor {
    private static final ExecutorService EXEC=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"D1HourlyForecast");t.setDaemon(true);return t;});
    private static final AtomicBoolean BUSY=new AtomicBoolean();
    private static long lastOffered;
    private static long cachedSession,cachedOrigin,cachedSessionVersion;
    private static long historyReadAt,historyReadElapsed,historyReadVersion,historyRecentFingerprint;
    private static List<Candle> historySnapshot=Collections.emptyList();
    private static int cachedCount;
    private static long cachedFingerprint;
    private static List<Row> cached=Collections.emptyList();
    private static volatile Plan latest;
    private static final D1SessionObservation SESSION=new D1SessionObservation();
    private static final ForecastTargetTouch.HourRanges TOUCH_RANGES=new ForecastTargetTouch.HourRanges();
    public static void observeSession(com.xauusdpro99.data.connection.BiquoteTick tick,long received,Long source,boolean fresh){
        if(tick==null||!tick.isValidFor("XAUUSD"))return;
        long now=System.currentTimeMillis();
        SESSION.tick(tick.marketState,fresh,received,source,now);
        if(fresh&&SESSION.snapshot(now).live){Long at=M1MinuteForecast.quoteTimeForChart(source,received,now,tick.quoteAgeSeconds);TOUCH_RANGES.observe(at,now,tick.mid);}
        if(!SESSION.snapshot(now).live)markStale();
    }
    public static void sessionDisconnected(){SESSION.disconnect();markStale();}
    private static D1HourlyForecastStore store;
    private static CandleStore nativeHistoryStore;
    private static void markStale(){Plan p=latest;if(p!=null&&p.updated!=0)latest=new Plan(p.session,0,p.rows,p.prior,p.audit,p.context,p.observation,p.active,p.calibration);}
    private static final String LEDGER="d1_hourly_notification_ledger";
    private D1HourlyForecastMonitor(){}
    public static final class Plan {
        public final long session,updated;
        public final D1SessionObservation.Snapshot observation;
        private final D1HourlyForecastStore.Active active;
        public final List<Row> rows;
        public final List<String> prior;
        public final String audit,context;
        private final Map<String,LiveOutcomeCalibration.Result> calibration;
        Plan(long session,long now,List<Row>r,List<String>p,String audit,String context,D1SessionObservation.Snapshot observation,D1HourlyForecastStore.Active active){
            this(session,now,r,p,audit,context,observation,active,Collections.emptyMap());
        }
        Plan(long session,long now,List<Row>r,List<String>p,String audit,String context,D1SessionObservation.Snapshot observation,D1HourlyForecastStore.Active active,Map<String,LiveOutcomeCalibration.Result> calibration){
            this.calibration=calibration;

            this.session=session;updated=now;this.observation=observation;this.active=active;rows=Collections.unmodifiableList(new ArrayList<>(r));
            prior=Collections.unmodifiableList(new ArrayList<>(p));this.audit=audit;this.context=context;
        }
        public boolean fresh(long now){D1SessionObservation.Snapshot state=SESSION.snapshot(now);return updated>0&&state.sameLiveSession(observation)&&now>=updated&&now-updated<=120_000L&&now>=session&&now<session+24*HOUR;}
        public String activeLine(long now){return active!=null&&now>=active.slot&&now<active.slot+HOUR?active.line(TOUCH_RANGES.snapshot()):null;}
        public String probability(Row row){return D1HourlyForecastStore.probabilityFor(row,calibration);}
        public String line(Row row){return row.line().replace(row.probability(),probability(row));}
        public Row next(long now){for(Row r:rows)if(r.start>now)return r;return null;}
        public Row at(long start){for(Row r:rows)if(r.start==start)return r;return null;}
    }
    public static Plan latest(){return latest;}
    public static synchronized void offer(Context c,MarketAlertEngine.Input in,EconomicNewsEngine news,VoiceEngine voice,BooleanSupplier live){
        long elapsed=SystemClock.elapsedRealtime();
        if(in==null||in.candles==null||live==null||elapsed-lastOffered<15_000L||!BUSY.compareAndSet(false,true))return;
        lastOffered=elapsed;Context app=c.getApplicationContext();
        EXEC.execute(()->{try{update(app,in,news,voice,live);}catch(RuntimeException e){
            android.util.Log.e("D1HourlyForecast","D1 forecast worker failed",e);markStale();
        }finally{BUSY.set(false);}});
    }
    private static boolean freshSnapshot(CandleEngine.Snapshot s,long now){
        return s!=null&&s.sourceStatus==CandleEngine.SourceStatus.LIVE&&s.lastResponseAtMs>0&&s.lastResponseAtMs<=now&&
            now-s.lastResponseAtMs<=Math.max(120_000L,2*s.timeframe.durationMs)&&!s.closed.isEmpty();
    }
    private static boolean liveInput(MarketAlertEngine.Input in,long now){
        return in.nowMs<=now&&now-in.nowMs<=120_000L&&in.indicators!=null&&in.structures!=null&&in.zones!=null;
    }
    private static final CandleTimeframe[] FRAMES={CandleTimeframe.M15,CandleTimeframe.H1,CandleTimeframe.H4,CandleTimeframe.D1};
    static Row technicalContext(Row r,MarketAlertEngine.Input in,long now,EconomicNewsEngine news){
        if(!r.valid())return r;
        int opposite=0,aligned=0;
        StringBuilder context=new StringBuilder();
        for(CandleTimeframe tf:FRAMES){
            CandleEngine.Snapshot snap=in.candles.get(tf);
            IndicatorEngine.Result i=in.indicators.get(tf);
            MarketStructureEngine.Result structure=in.structures.get(tf);
            if(!freshSnapshot(snap,now)||i==null||structure==null||(i.validity==IndicatorEngine.Validity.STALE||i.validity==IndicatorEngine.Validity.UNAVAILABLE)||i.atr14==null||!Double.isFinite(i.atr14)||i.atr14<=0||i.ema20==null||i.rsi14==null||structure.closedBars<20)
                return r.withheld("KONTEKS "+tf+" BELUM VALID");
            boolean bull=i.bias==IndicatorEngine.Bias.BULLISH&&structure.trend==MarketStructureEngine.Trend.BULLISH;
            boolean bear=i.bias==IndicatorEngine.Bias.BEARISH&&structure.trend==MarketStructureEngine.Trend.BEARISH;
            if((r.direction==Direction.BULLISH&&bear)||(r.direction==Direction.BEARISH&&bull))opposite++;
            if((r.direction==Direction.BULLISH&&bull)||(r.direction==Direction.BEARISH&&bear))aligned++;
            context.append(tf).append(" ").append(structure.trend).append("; ");
        }
        if(opposite>=3&&aligned==0)return r.withheld("STRUKTUR MULTI-TF BERLAWANAN");
        double invalidation=Double.NaN,barrier=Double.NaN;String boundary="",barrierFrame="";
        boolean up=r.direction==Direction.BULLISH;
        if(r.direction!=Direction.SIDEWAYS){
            for(CandleTimeframe tf:FRAMES){
                SupplyDemandEngine.Result z=in.zones.get(tf);
                if(z==null||z.validity==null||!z.validity.startsWith("VALID CLOSED OHLC"))continue;
                for(SupplyDemandEngine.Zone a:z.activeZones()){
                    if(a.confirmedAtMs<=0||a.confirmedAtMs>now||a.lower>=a.upper)continue;
                    // A projected path through a confirmed opposing zone is conditional,
                    // rather than hiding every statistically qualified estimate behind a zone.
                    double wall=up?a.upper:a.lower;
                    if((up&&a.type==SupplyDemandEngine.ZoneType.SUPPLY&&a.lower>r.initial&&wall<r.target&&(!Double.isFinite(barrier)||wall<barrier))||
                       (!up&&a.type==SupplyDemandEngine.ZoneType.DEMAND&&a.upper<r.initial&&wall>r.target&&(!Double.isFinite(barrier)||wall>barrier))){
                        barrier=wall;barrierFrame=tf.name();
                    }
                    double level=up?a.lower:a.upper;
                    if((up&&a.type==SupplyDemandEngine.ZoneType.DEMAND&&level<r.initial&&(!Double.isFinite(invalidation)||level>invalidation))||
                       (!up&&a.type==SupplyDemandEngine.ZoneType.SUPPLY&&level>r.initial&&(!Double.isFinite(invalidation)||level<invalidation))){
                        invalidation=level;boundary=tf.name();
                    }
                }
            }
        }
        if(news==null||news.getDataStatus()!=EconomicNewsEngine.DataStatus.LIVE)
            return r.withheld("KALENDER EKONOMI BELUM VALID");
        for(EconomicNewsEngine.Event e:news.getEvents()){
            if(e.impact==EconomicNewsEngine.Impact.HIGH&&e.status!=EconomicNewsEngine.EventStatus.CANCELLED&&
                e.releaseAtMs>=r.start-15*60_000L&&e.releaseAtMs<r.end+15*60_000L)
                return r.withheld("RISIKO NEWS HIGH • evaluasi ulang sesudah rilis");
        }
        context.append(Double.isFinite(invalidation)?"Invalidasi jika close "+boundary+" "+(up?"di bawah ":"di atas ")+price(invalidation):"Batas invalidasi teknis belum valid");
        return r.annotated((Double.isFinite(barrier)?"Syarat target: candle close "+barrierFrame+" "+(up?"di atas ":"di bawah ")+price(barrier)+"; ":"")+context);
    }
    private static String observedTime(long at){return java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.of("Asia/Jakarta")).format(java.time.format.DateTimeFormatter.ofPattern("dd MMM HH:mm:ss",new Locale("id","ID")));}
    private static long fingerprint(List<Candle> history,long now){
        long hash=1;
        for(Candle bar:history){
            hash=31*hash+Objects.hashCode(bar.source);
            hash=31*hash+(nativeClosed(bar,now)?1:0);
            hash=31*hash+bar.openTimeMs;
            hash=31*hash+Double.doubleToLongBits(bar.open);hash=31*hash+Double.doubleToLongBits(bar.high);
            hash=31*hash+Double.doubleToLongBits(bar.low);hash=31*hash+Double.doubleToLongBits(bar.close);
        }
        return hash;
    }
    /** Read the database on new model input/session or every minute, not each 15-second offer. */
    private static List<Candle> history(Context c,CandleEngine.Snapshot current,long version,long now){
        long elapsed=SystemClock.elapsedRealtime(),recent=fingerprint(current.closed,now);
        if(nativeHistoryStore==null)nativeHistoryStore=new CandleStore(c);
        if(historySnapshot.isEmpty()||historyReadAt>now||historyReadVersion!=version||
            historyRecentFingerprint!=recent||elapsed-historyReadElapsed>=60_000L){
            historySnapshot=extendNativeHistory(current.closed,nativeHistoryStore.loadNative(CandleTimeframe.H1,HISTORY_LIMIT,now),now);
            historyReadAt=now;historyReadElapsed=elapsed;historyReadVersion=version;historyRecentFingerprint=recent;
        }
        return historySnapshot;
    }
    private static void update(Context c,MarketAlertEngine.Input in,EconomicNewsEngine news,VoiceEngine voice,BooleanSupplier live){
        long now=System.currentTimeMillis();
        D1SessionObservation.Snapshot observation=SESSION.snapshot(now);
        CandleEngine.Snapshot h=in.candles.get(CandleTimeframe.H1),d=in.candles.get(CandleTimeframe.D1);
        if(!observation.live||!live.getAsBoolean()||!liveInput(in,now)||!freshSnapshot(h,now)||!freshSnapshot(d,now)||
           d.running==null||!d.running.isOpen||!CandleEngine.isValid(d.running,now)){
            markStale();return;
        }
        long session=observation.conditionalWindow(d.running.openTimeMs,HOUR,now);
        List<Candle> history=history(c,h,observation.version,now);
        if(history.isEmpty()){markStale();return;}
        long origin=history.get(history.size()-1).closeTimeMs();
        if(store==null)store=new D1HourlyForecastStore(c);
        store.observeLive(TOUCH_RANGES.snapshot());
        long fingerprint=fingerprint(history,now);
        boolean changed=cachedSession!=session||cachedSessionVersion!=observation.version||cachedOrigin!=origin||cachedCount!=history.size()||cachedFingerprint!=fingerprint||cached.isEmpty();
        if(changed){
            long began=SystemClock.elapsedRealtime();
            cached=build(history,session,now);cachedSession=session;cachedSessionVersion=observation.version;cachedOrigin=origin;cachedCount=history.size();cachedFingerprint=fingerprint;
            store.observe(h.closed,now);
            android.util.Log.i("D1HourlyForecast","D1_HOURLY_MODEL origin="+origin+" rows="+cached.size()+" elapsed_ms="+(SystemClock.elapsedRealtime()-began));
        }
        if(cached.isEmpty()){markStale();return;}
        if(news!=null)news.markStale(now);
        ArrayList<Row>rows=new ArrayList<>();
        ArrayList<String>past=new ArrayList<>();
        for(Row r:cached){
            if(r.start<observation.firstSlot(session,HOUR))continue;
            if(observation.observedOpening()&&r.start<=observation.source&&observation.source<r.end)rows.add(unavailable(r.start,r.origin,"JAM PEMBUKAAN TERAMATI • tidak ada prediksi sebelum slot dimulai"));
            else if(r.start<=now)rows.add(unavailable(r.start,r.origin,"JAM BERJALAN / SUDAH LEWAT"));
            else if(origin!=Math.floorDiv(now,HOUR)*HOUR)rows.add(r.withheld("MENUNGGU CLOSE H1 TERBARU"));
            else rows.add(technicalContext(r,in,now,news));
            past.add(r.start<=now?store.past(r.start):"");
        }
        D1SessionObservation.Snapshot finalState=SESSION.snapshot(System.currentTimeMillis());
        if(!finalState.sameLiveSession(observation)||!live.getAsBoolean()||System.currentTimeMillis()-now>120_000L){markStale();return;}
        now=System.currentTimeMillis();
        List<Row> inserted=store.save(rows,now);
        if(SESSION.snapshot(System.currentTimeMillis()).sameLiveSession(observation)&&live.getAsBoolean()){
            ProspectiveDirectionLedger.observeClosed(h,System.currentTimeMillis());
            ProspectiveDirectionLedger.hourly(inserted,history,now);
        }
        String opening=observation.observedOpening()?
            "Pembukaan TERAMATI: quote OPEN "+observedTime(observation.source)+" WIB; CLOSED terakhir diterima "+observedTime(observation.lower)+" WIB, OPEN diterima "+observedTime(observation.observed)+" WIB. Bukan jadwal resmi.":
            "Jam buka aktual BELUM TERAMATI. Estimasi slot H1 bersyarat, bukan jam pembukaan.";
        Plan plan=new Plan(session,now,rows,past,store.report(),opening+"\nHistori H1 native (REST + SQLite tervalidasi): "+history.size()+
            " candle • anchor close H1 "+time(origin)+" WIB • validasi retrospektif snapshot, audit forward terpisah. Horizon bersyarat hingga 24 slot; bukan jadwal atau jam tutup market resmi.",observation,
            observation.observedOpening()&&observation.source>=Math.floorDiv(now,HOUR)*HOUR?null:store.current(now),store.calibrationSnapshot());
        latest=plan;
        // Persist each valid issuance for audit even if notifications are disabled.
        NotificationCenter center=new NotificationCenter(c);
        try{deliver(c,center,voice,live,plan,now,in.indicators.get(CandleTimeframe.H1));}finally{center.close();}
    }
    public static boolean reminderWindow(long start,long now){return now>=start-15*60_000L&&now<start;}
    private static void deliver(Context c,NotificationCenter center,VoiceEngine voice,BooleanSupplier live,Plan plan,long now,IndicatorEngine.Result h1){
        SharedPreferences p=NotificationSettings.open(c);
        if(!NotificationSettings.predictionEnabled(p)||!live.getAsBoolean())return;
        SharedPreferences ledger=c.getSharedPreferences(LEDGER,Context.MODE_PRIVATE);
        // A daily opening announcement requires explicit observed CLOSED -> OPEN, not startup.
        if(plan.observation.observedOpening()&&plan.session==Math.floorDiv(plan.observation.source,HOUR)*HOUR){
            Row first=null;for(Row r:plan.rows)if(r.valid()&&r.start>now){first=r;break;}
            if(first!=null)publish(c,center,voice,live,plan,first,"Prediksi D1 harian",plan.observation.source,
                "Pembukaan market teramati pukul "+time(plan.observation.source)+" WIB. Horizon bersyarat, jam tutup belum diketahui. "+first.speech(),false);
        }
        for(Row r:plan.rows){
            if(!reminderWindow(r.start,now))continue;
            String key=Long.toString(r.start),old=ledger.getString(key,null);
            if(old==null&&r.valid()){
                if(publish(c,center,voice,live,plan,r,"Prediksi D1 • "+r.window()+" WIB",r.start,(!plan.observation.observedOpening()?"Jam buka market belum teramati. ":"")+r.speech(),false))
                    ledger.edit().putString(key,r.direction.name()+"|"+r.target).apply();
            }else if(old!=null&&!old.equals("REVISED")){
                String[] parts=old.split("\\|");double tolerance=h1==null||h1.atr14==null?.01:Math.max(.01,h1.atr14*.5);
                boolean revised=!r.valid()||!r.direction.name().equals(parts[0])||
                        (parts.length==2&&Math.abs(r.target-Double.parseDouble(parts[1]))>tolerance);
                if(revised){
                    String msg=r.valid()?"Pembaruan prediksi harian. "+r.speech():
                        "Pembaruan prediksi harian pukul "+r.window()+". Skenario terdahulu tidak lagi valid. "+r.status;
                    if(publish(c,center,voice,live,plan,r,"Pembaruan D1 • "+r.window()+" WIB",r.start,msg,!r.valid()))
                        ledger.edit().putString(key,"REVISED").apply();
                }
            }
        }
        SharedPreferences.Editor cleanup=ledger.edit();boolean dirty=false;
        for(String k:ledger.getAll().keySet())try{if(Long.parseLong(k)<now-3*24*HOUR){cleanup.remove(k);dirty=true;}}catch(NumberFormatException ignored){}
        if(dirty)cleanup.apply();
    }
    private static boolean publish(Context c,NotificationCenter center,VoiceEngine voice,BooleanSupplier live,Plan plan,Row row,String title,long keyTime,String message,boolean invalid){
        long now=System.currentTimeMillis();
        if(!live.getAsBoolean()||now>=row.start||!plan.fresh(now))return false;
        String record=message+" | Terbit "+time(now)+" WIB";
        long id=center.recordAlert(title,record,keyTime,now,0);
        if(id<=0)return false;
        SharedPreferences p=NotificationSettings.open(c);
        if(p.getBoolean("notifications_enabled",true))center.show(c,id,title,record,false);
        if(NotificationSettings.d1HourlyVoiceEnabled(p)&&voice!=null)
            voice.speakD1Hourly(message,()->{
                long t=System.currentTimeMillis();Plan current=latest;
                if(!live.getAsBoolean()||current==null||!current.fresh(t)||!current.observation.sameLiveSession(plan.observation)||t>=row.start)return false;
                Row check=current.at(row.start);
                return check!=null&&(invalid?!check.valid():check.valid()&&check.direction==row.direction&&check.origin==row.origin&&check.target==row.target);
            });
        android.util.Log.i("D1HourlyForecast","D1_HOURLY_NOTIFICATION slot="+row.start+" issued="+now+" id="+id);
        return true;
    }
}
