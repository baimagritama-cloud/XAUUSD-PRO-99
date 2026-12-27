package com.xauusdpro99.monitoring;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.net.*;
import android.os.*;
import androidx.core.app.ServiceCompat;
import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.alert.MonitoringTrendContext;
import com.xauusdpro99.data.alert.MarketAlertOutcomeAudit;
import com.xauusdpro99.data.prediction.CandleForecastAudit;
import com.xauusdpro99.data.prediction.CandlePathAudit;
import com.xauusdpro99.data.prediction.CandlePathVoice;
import com.xauusdpro99.data.prediction.CandleForecastEngine;
import com.xauusdpro99.data.prediction.FastForecastLane;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.connection.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.pattern.CandlePatternEngine;
import com.xauusdpro99.data.structure.*;
import com.xauusdpro99.data.signal.SignalScoringEngine;
import com.xauusdpro99.data.news.*;
import com.xauusdpro99.notification.*;
import com.xauusdpro99.voice.VoiceEngine;
import com.xauusdpro99.session.SessionAlertEngine;
import com.xauusdpro99.session.MarketAvailabilityPolicy;
import java.time.Instant;
import com.xauusdpro99.session.InstitutionalActivityEngine;
import java.text.DateFormat;
import java.util.*;
import java.util.concurrent.*;

/**
 * User-started foreground market monitor. It never claims to survive Force Stop.
 * Live quote uses SignalR; OHLC/calendar polling is deliberately rate-limited.
 */
public final class MarketMonitoringService extends Service
        implements BiquoteConnectionEngine.Listener, MultiTimeframeEngine.Listener {
    public static final String ACTION_START="com.xauusdpro99.monitor.START";
    public static final String ACTION_STOP="com.xauusdpro99.monitor.STOP";
    public static final String CHANNEL="xauusd_background_monitor";
    private static final int NOTIFICATION_ID=9901;
    private static final String RUNTIME="monitoring_runtime";
    private final ScheduledExecutorService scheduler=Executors.newSingleThreadScheduledExecutor();
    private final ExecutorService calendarExecutor=Executors.newSingleThreadExecutor();
    private final MarketAlertEngine alertEngine=new MarketAlertEngine();
    private final SupplyDemandEngine zoneEngine=new SupplyDemandEngine();
    private final IndicatorEngine indicatorEngine=new IndicatorEngine();
    private final MarketStructureEngine structureEngine=new MarketStructureEngine();
    private final CandlePatternEngine patternEngine=new CandlePatternEngine();
    private final SignalScoringEngine signalEngine=new SignalScoringEngine();
    private com.xauusdpro99.data.signal.SignalDecisionStore signalDecisionStore;
    private final NotificationPolicy policy=new NotificationPolicy();
    private BiquoteConnectionEngine quoteEngine;
    private MultiTimeframeEngine candleEngine;
    private NotificationCenter notifications;
    private VoiceEngine voice;
    private com.xauusdpro99.voice.M1VoiceMonitor m1VoiceMonitor;
    private com.xauusdpro99.voice.ZonePresenceVoiceMonitor zonePresenceVoiceMonitor;
    private SharedPreferences voiceSettings;
    private EconomicNewsEngine news;
    private ConnectivityManager connectivity;
    private ConnectivityManager.NetworkCallback networkCallback;
    private static volatile MarketMonitoringService activeInstance;
    private final long diagnosticServiceInstance=AppEnduranceDiagnostics.newServiceInstance();
    private final LiveLatencyAudit latencyAudit=new LiveLatencyAudit(line->android.util.Log.i("AlertTiming",line),AppEnduranceDiagnostics::voice);
    public static String currentLatencySummary(){
        MarketMonitoringService service=activeInstance;
        if(service==null||service.stopping)return "AUDIT LATENSI LIVE — service tidak aktif; belum ada sampel sesi aktif.";
        return service.latencyAudit.summary(SystemClock.elapsedRealtimeNanos());
    }
    public static void renderQuoteTo(BiquoteConnectionEngine.Listener listener) {
        MarketMonitoringService service=activeInstance;
        if(service==null || service.stopping){listener.onStatus(BiquoteConnectionEngine.Status.RECONNECTING,"Menunggu Background Monitoring");return;}
        synchronized(service){
            BiquoteConnectionEngine.Status state=service.connection;
            long age=System.currentTimeMillis()-service.latestTickAt;
            if(state==BiquoteConnectionEngine.Status.LIVE && (service.latestTick==null || age<0 || age>15000L)) state=BiquoteConnectionEngine.Status.STALE;
            listener.onStatus(state,"Background Monitoring — BiQuote");
            if(service.latestTick!=null) listener.onTick(service.latestTick,service.latestTickAt,service.latestSourceAt);
        }
    }
    /** Immutable engine snapshots; UI reads only, service retains ownership. */
    public static Map<CandleTimeframe,CandleEngine.Snapshot> currentCandleSnapshots() {
        MarketMonitoringService service=activeInstance;
        return service==null || service.stopping ? Collections.emptyMap() : service.snapshots;
    }
    /** The UI reads the last completed analysis from the actual monitoring owner; never recomputes signals. */
    public static MarketAlertEngine.Input currentTrendAnalysis(){
        MarketMonitoringService service=activeInstance;
        if(service==null||service.stopping||!service.networkAvailable||service.connection!=BiquoteConnectionEngine.Status.LIVE)return null;
        return service.latestAlertAnalysis;
    }
    private volatile Long latestSourceAt;
    private volatile BiquoteTick latestTick;
    private volatile long latestTickAt;
    private volatile MarketObservation marketObservation;
    private static final class MarketObservation {
        final String state; final Boolean stale; final Double age; final long received,liveReceiptNs; final BiquoteTick tick;
        MarketObservation(BiquoteTick t,long received,long liveReceiptNs){this.tick=t;this.state=t.marketState;this.stale=t.stale;this.age=t.quoteAgeSeconds;this.received=received;this.liveReceiptNs=liveReceiptNs;}
    }
    private MarketAvailabilityPolicy.State marketAvailability(long now){
        MarketObservation o=marketObservation;
        if(!networkAvailable||connection==BiquoteConnectionEngine.Status.ERROR||connection==BiquoteConnectionEngine.Status.DISCONNECTED||connection==BiquoteConnectionEngine.Status.RECONNECTING)
            return MarketAvailabilityPolicy.State.CONNECTION_ERROR;
        if(o==null)return MarketAvailabilityPolicy.State.UNKNOWN;
        return MarketAvailabilityPolicy.classify(true,o.state,o.stale,o.age,Instant.ofEpochMilli(o.received),Instant.ofEpochMilli(now));
    }
    private volatile BiquoteConnectionEngine.Status connection=BiquoteConnectionEngine.Status.DISCONNECTED;
    private volatile String connectionDetail="Menunggu koneksi BiQuote";
    public static String currentConnectionDetail(){
        MarketMonitoringService service=activeInstance;
        return service==null?"Menunggu Background Monitoring":service.connectionDetail;
    }
    private volatile boolean networkAvailable=true;
    private volatile Map<CandleTimeframe,CandleEngine.Snapshot> snapshots=Collections.emptyMap();
    private volatile boolean stopping;
    private volatile long marketEpoch;
    private synchronized long currentMarketEpoch(){return marketEpoch;}
    private synchronized boolean forecastEpochCurrent(long epoch){return activeInstance==this&&!stopping&&marketEpoch==epoch;}
    private synchronized boolean forecastLiveCurrent(long epoch){return forecastEpochCurrent(epoch)&&voiceMarketFresh();}
    private static final class FastForecastSample {
        final long epoch; final MarketAlertEngine.Input input;
        FastForecastSample(long epoch,MarketAlertEngine.Input input){this.epoch=epoch;this.input=input;}
    }
    private volatile FastForecastSample latestFastForecast;
    // Separate forecast-only network sample; never replaces full scoring/zone inputs.
    private volatile FastForecastSample earlyNetworkForecast;
    private volatile long lastCalendarPoll;
    private final SharedPreferences.OnSharedPreferenceChangeListener voiceSelectionListener=(prefs,key)->{
        if("selected_voice_name".equals(key)||"selected_voice_locale".equals(key)){
            if(!stopping&&voice!=null&&voice.applySavedVoiceSelection()){
                getSharedPreferences(RUNTIME,MODE_PRIVATE).edit()
                    .putString("active_voice_name",voice.getActiveVoiceName())
                    .putString("active_voice_locale",voice.getActiveVoiceLocale())
                    .putLong("voice_selection_applied_at",SystemClock.elapsedRealtime()).apply();
            }
        }
    };


    public static int activeSubscriptionCount(){
        MarketMonitoringService service=activeInstance;
        return service==null||service.quoteEngine==null?0:service.quoteEngine.getSubscriptionCount();
    }
    public static long activeFreshStreamAtElapsedMs(){
        MarketMonitoringService service=activeInstance;
        return service==null||service.quoteEngine==null?0:service.quoteEngine.getLastFreshStreamAtElapsedMs();
    }
    public static boolean isActive(){
        MarketMonitoringService service=activeInstance;
        return service!=null && !service.stopping;
    }
    public static void start(Context c) {
        Intent i=new Intent(c,MarketMonitoringService.class).setAction(ACTION_START);
        if(Build.VERSION.SDK_INT>=26)c.startForegroundService(i);else c.startService(i);
    }
    private static final String ACTION_REFRESH_QUOTE="com.xauusdpro99.monitor.REFRESH_QUOTE";
    private static final String ACTION_REFRESH_OHLC="com.xauusdpro99.monitor.REFRESH_OHLC";
    public static void requestManualRefresh(Context c,boolean ohlc){
        if(!c.getSharedPreferences("monitoring_settings",Context.MODE_PRIVATE).getBoolean("background_monitor_enabled",false))return;
        Intent i=new Intent(c,MarketMonitoringService.class).setAction(ohlc?ACTION_REFRESH_OHLC:ACTION_REFRESH_QUOTE);
        if(Build.VERSION.SDK_INT>=26)c.startForegroundService(i);else c.startService(i);
    }
    public static void stop(Context c) {
        c.stopService(new Intent(c,MarketMonitoringService.class));
    }
    @Override public void onCreate(){
        super.onCreate();
        AppEnduranceDiagnostics.initialize(this);
        activeInstance=this;
        createChannel();
        notifications=new NotificationCenter(this);
        MarketAlertOutcomeAudit.initialize(this);
        CandleForecastAudit.initialize(this);
        CandlePathAudit.initialize(this);
        signalDecisionStore=new com.xauusdpro99.data.signal.SignalDecisionStore(this);
        news=new EconomicNewsEngine();
        voice=new VoiceEngine(this,status->write("voice_status",status));
        voiceSettings=NotificationSettings.open(this);
        voiceSettings.registerOnSharedPreferenceChangeListener(voiceSelectionListener);
        m1VoiceMonitor=new com.xauusdpro99.voice.M1VoiceMonitor(this,this::m1VoiceSample,()->voice,(sample,start,confirm,preview)->{
            LiveLatencyAudit.Analysis timing=latencyAudit.analysis(forecastLiveCurrent(sample.epoch),sample.epoch,sample.liveReceiptNs,
                sample.receivedWallMs,start,confirm,preview?"M1_PREVIEW":"M1_CONFIRMED",1);
            return latencyVoiceCallback(timing,preview?"M1_PREVIEW":"M1_CONFIRMED",null);
        });
        zonePresenceVoiceMonitor=new com.xauusdpro99.voice.ZonePresenceVoiceMonitor(this,this::zonePresenceVoiceSample,()->voice);
        quoteEngine=new BiquoteConnectionEngine(this);
        candleEngine=new MultiTimeframeEngine(this, this);
        registerNetworkCallback();
        getSharedPreferences(RUNTIME,MODE_PRIVATE).edit().putBoolean("service_running",true)
            .putString("service_status","STARTING").putLong("service_started_at",System.currentTimeMillis()).apply();
        updateForeground("Memulai pemantauan XAUUSD…");
        quoteEngine.connect();
        candleEngine.refreshAll();
        scheduler.scheduleAtFixedRate(()->{
            if(!stopping){
                long now=System.currentTimeMillis();
                write("service_heartbeat_at",now);
                latencyAudit.expire(SystemClock.elapsedRealtimeNanos());
                AppEnduranceDiagnostics.heartbeat(this,diagnosticServiceInstance,voiceMarketFresh());
                dispatchCalendarAlerts(now);
                try {
                    MarketAvailabilityPolicy.State state=marketAvailability(now);
                    write("session_market_availability",state.name());
                    SessionAlertEngine.deliver(this, notifications, voice, now);
                }
                catch (RuntimeException e) { log("SESSION ALERT ERROR: "+e.getMessage()); }
            }
        },0,30,TimeUnit.SECONDS);
        scheduler.scheduleAtFixedRate(()->{
            if(stopping)return;
            candleEngine.refreshAll();
            refreshFreshness();
        },2,2,TimeUnit.MINUTES);
        scheduler.scheduleAtFixedRate(this::pollCalendar,0,15,TimeUnit.MINUTES);
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent!=null&&ACTION_STOP.equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        String action=intent==null?null:intent.getAction();
        if(ACTION_REFRESH_QUOTE.equals(action)||ACTION_REFRESH_OHLC.equals(action)){
            if(!stopping && getSharedPreferences("monitoring_settings",MODE_PRIVATE).getBoolean("background_monitor_enabled",false)){
                if(ACTION_REFRESH_QUOTE.equals(action)){
                    long requested=System.currentTimeMillis();
                    quoteEngine.refresh(outcome->{
                        if(!stopping)write("manual_quote_refresh_result",requested+":"+outcome);
                    });
                    write("manual_quote_refresh_at",requested);
                }else{
                    long requested=System.currentTimeMillis();
                    candleEngine.refreshAll(outcome->{
                        if(!stopping)write("manual_ohlc_refresh_result",requested+":"+outcome);
                    });
                    write("manual_ohlc_refresh_at",requested);
                }
            }
            return START_STICKY;
        }
        updateForeground("Pemantauan aktif — menunggu data BiQuote");
        return START_STICKY;
    }
    @Override public android.os.IBinder onBind(Intent intent){return null;}
    @Override public void onTaskRemoved(Intent rootIntent){
        write("service_status","TASK REMOVED — foreground service may continue under Android policy");
        super.onTaskRemoved(rootIntent);
    }
    @Override public void onTrimMemory(int level){
        super.onTrimMemory(level);
        AppEnduranceDiagnostics.trim(level);
    }
    @Override public void onDestroy(){
        synchronized(this){
            stopping=true;marketEpoch++;
            if(activeInstance==this)activeInstance=null;
            if(signalDecisionStore!=null){signalDecisionStore.close();signalDecisionStore=null;}
        }
        latencyAudit.close(SystemClock.elapsedRealtimeNanos());
        AppEnduranceDiagnostics.serviceStopped(diagnosticServiceInstance);
        if(m1VoiceMonitor!=null)m1VoiceMonitor.close();
        if(zonePresenceVoiceMonitor!=null)zonePresenceVoiceMonitor.close();
        scheduler.shutdownNow();calendarExecutor.shutdownNow();
        unregisterNetworkCallback();
        if(quoteEngine!=null)quoteEngine.disconnect();
        if(candleEngine!=null)candleEngine.close();
        if(voiceSettings!=null)voiceSettings.unregisterOnSharedPreferenceChangeListener(voiceSelectionListener);
        if(voice!=null)voice.shutdown();
        if(notifications!=null)notifications.close();
        getSharedPreferences(RUNTIME,MODE_PRIVATE).edit().putBoolean("service_running",false)
            .putString("service_status","STOPPED").putLong("service_stopped_at",System.currentTimeMillis()).apply();
        super.onDestroy();
    }

    private void createChannel(){
        if(Build.VERSION.SDK_INT>=26){
            NotificationManager nm=getSystemService(NotificationManager.class);
            if(nm!=null&&nm.getNotificationChannel(CHANNEL)==null){
                NotificationChannel ch=new NotificationChannel(CHANNEL,"XAUUSD Background Monitoring",NotificationManager.IMPORTANCE_LOW);
                ch.setDescription("Notifikasi permanen selama pemantauan pasar aktif");
                ch.setShowBadge(false);nm.createNotificationChannel(ch);
            }
        }
    }
    private Notification buildNotification(String text){
        Intent open=new Intent(this,com.xauusdpro99.MainActivity.class);
        PendingIntent pi=PendingIntent.getActivity(this,9901,open,PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_menu_info_details).setContentTitle("XAUUSD PRO 99 — Monitoring")
            .setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
            .setContentIntent(pi).setOngoing(true).setOnlyAlertOnce(true).build();
    }
    private void updateForeground(String text){
        if(Build.VERSION.SDK_INT>=34){
            ServiceCompat.startForeground(this,NOTIFICATION_ID,buildNotification(text),ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        }else if(Build.VERSION.SDK_INT>=29){
            ServiceCompat.startForeground(this,NOTIFICATION_ID,buildNotification(text),0);
        }else startForeground(NOTIFICATION_ID,buildNotification(text));
        write("service_status","RUNNING");
        write("persistent_notification",text);
    }
    private void updateNotification(String text){
        NotificationManager nm=getSystemService(NotificationManager.class);
        if(nm!=null)nm.notify(NOTIFICATION_ID,buildNotification(text));
        write("persistent_notification",text);
    }
    private void registerNetworkCallback(){
        try{
            connectivity=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
            if(connectivity==null)return;
            networkCallback=new ConnectivityManager.NetworkCallback(){
                @Override public void onAvailable(Network n){
                    boolean wasUnavailable;
                    synchronized(MarketMonitoringService.this){wasUnavailable=!networkAvailable;networkAvailable=true;}log("NETWORK AVAILABLE — koneksi internet terdeteksi");
                    if(wasUnavailable&&quoteEngine!=null)quoteEngine.reconnectNow("network restored");
                }
                @Override public void onLost(Network n){
                    synchronized(MarketMonitoringService.this){
                    networkAvailable=false;com.xauusdpro99.data.prediction.D1HourlyForecastMonitor.sessionDisconnected();connection=BiquoteConnectionEngine.Status.STALE;
                    connectionDetail="Jaringan terputus";
                    latestTick=null;latestTickAt=0;marketObservation=null;marketEpoch++;
                    }
                    write("connection_status","STALE");
                    log("NETWORK LOST — menunggu jaringan; quote tidak dianggap LIVE");
                    updateNotification("JARINGAN TERPUTUS — menunggu koneksi kembali");
                }
                @Override public void onCapabilitiesChanged(Network n,NetworkCapabilities c){
                    synchronized(MarketMonitoringService.this){
                    networkAvailable=c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
                    if(!networkAvailable){com.xauusdpro99.data.prediction.D1HourlyForecastMonitor.sessionDisconnected();marketEpoch++;connection=BiquoteConnectionEngine.Status.STALE;latestTick=null;latestTickAt=0;marketObservation=null;}
                    }
                }
            };
            Network active=connectivity.getActiveNetwork();
            networkAvailable=active!=null;
            connectivity.registerDefaultNetworkCallback(networkCallback);
        }catch(Exception e){log("NETWORK CALLBACK gagal: "+e.getClass().getSimpleName());}
    }
    private void unregisterNetworkCallback(){
        try{if(connectivity!=null&&networkCallback!=null)connectivity.unregisterNetworkCallback(networkCallback);}catch(Exception ignored){}
    }
    private synchronized void refreshFreshness(){
        if(latestTickAt>0&&System.currentTimeMillis()-latestTickAt>15000L&&connection==BiquoteConnectionEngine.Status.LIVE){
            connection=BiquoteConnectionEngine.Status.STALE;marketEpoch++;
            connectionDetail="Tidak ada harga baru selama lebih dari 15 detik";
            write("connection_status","STALE");
            updateNotification("QUOTE STALE — tidak ada tick >15 detik; menunggu reconnect");
        }
    }
    @Override public synchronized void onStatus(BiquoteConnectionEngine.Status s,String detail){
        if(!networkAvailable && s==BiquoteConnectionEngine.Status.LIVE){s=BiquoteConnectionEngine.Status.STALE;detail="Jaringan terputus";}
        // A normal fresh tick already updates the foreground notification in onTick.
        if(s==BiquoteConnectionEngine.Status.LIVE && connection==s && java.util.Objects.equals(connectionDetail,detail))return;
        connectionDetail=detail;
        if(s!=BiquoteConnectionEngine.Status.LIVE){MarketAlertOutcomeAudit.invalidate("CONNECTION_NOT_LIVE");CandlePathAudit.invalidate();marketEpoch++;latestTick=null;latestTickAt=0;marketObservation=null;}
        if(s==BiquoteConnectionEngine.Status.ERROR||s==BiquoteConnectionEngine.Status.DISCONNECTED||s==BiquoteConnectionEngine.Status.RECONNECTING)com.xauusdpro99.data.prediction.D1HourlyForecastMonitor.sessionDisconnected();
        connection=s;write("connection_status",s.name());log("CONNECTION "+s+": "+detail);
        updateNotification("Service RUNNING | BiQuote "+s+" | "+(networkAvailable?"Network tersedia":"Network terputus"));
    }
    @Override public synchronized void onTick(BiquoteTick tick,long received,Long sourceTime){
        onReceivedTick(tick,received,sourceTime,0L);
    }
    @Override public synchronized void onReceivedTick(BiquoteTick tick,long received,Long sourceTime,long liveReceiptNs){
        if(!networkAvailable){com.xauusdpro99.data.prediction.D1HourlyForecastMonitor.sessionDisconnected();return;}
        latestTick=tick;latestTickAt=received;latestSourceAt=sourceTime;
        marketObservation=tick!=null&&tick.isValidFor("XAUUSD")?new MarketObservation(tick,received,liveReceiptNs):null;
        long receiveAge=System.currentTimeMillis()-received;
        boolean valid=connection==BiquoteConnectionEngine.Status.LIVE&&receiveAge>=0&&receiveAge<=15000L
            &&tick!=null&&tick.isValidFor("XAUUSD")&&!Boolean.TRUE.equals(tick.stale)
            &&!"closed".equalsIgnoreCase(tick.marketState)&&(tick.quoteAgeSeconds==null||(Double.isFinite(tick.quoteAgeSeconds)&&tick.quoteAgeSeconds>=0&&tick.quoteAgeSeconds<=15));
        com.xauusdpro99.data.prediction.D1HourlyForecastMonitor.observeSession(tick,received,sourceTime,valid&&voiceMarketFresh());
        if(valid&&voiceMarketFresh()){long touchNow=System.currentTimeMillis();Long touchAt=com.xauusdpro99.data.candle.M1MinuteForecast.quoteTimeForChart(sourceTime,received,touchNow,tick.quoteAgeSeconds);CandleForecastAudit.observeQuote(touchAt,touchNow,tick.mid);}
        updateNotification("BiQuote "+(valid?"LIVE":"STALE")+" | XAUUSD "+String.format(Locale.US,"%.2f",tick==null?0:tick.mid)
            +" | diterima "+DateFormat.getTimeInstance().format(new Date(received)));
        write("last_tick_at",Long.toString(received));
        CandlePathAudit.tick(tick,received,sourceTime,valid&&voiceMarketFresh(),
                voiceSettings!=null&&NotificationSettings.pathVoiceEnabled(voiceSettings)?this::speakCandlePathStatus:null);
        if(valid){if(candleEngine!=null)candleEngine.onLiveQuote(received);pollCalendarIfDue();
            if(voiceMarketFresh()){
                com.xauusdpro99.data.prediction.D1HourlyForecastMonitor.offer(this,latestAlertAnalysis,news,voice,this::voiceMarketFresh);
                MarketAlertOutcomeAudit.observe(tick,received,System.currentTimeMillis());
                long zoneStart=SystemClock.elapsedRealtimeNanos();
                List<MarketAlertEngine.Alert> zoneEvents=alertEngine.evaluateLiveZones(latestAlertAnalysis,tick.mid,System.currentTimeMillis(),voiceSettings.getInt("cooldown_minutes",5));
                long zoneConfirmed=SystemClock.elapsedRealtimeNanos();
                LiveLatencyAudit.Analysis zoneAudit=zoneEvents.isEmpty()?null:auditAnalysis(marketObservation,marketEpoch,zoneStart,zoneConfirmed,"LIVE_ZONE",zoneEvents.size(),true);
                deliverMarketEvents(zoneEvents,true,marketEpoch,zoneConfirmed,zoneAudit);
            }
        }
    }
    @Override public void onLog(String message){log(message);}
    @Override public void onFastUpdated(Map<CandleTimeframe,CandleEngine.Snapshot> data){
        final long epoch=currentMarketEpoch();
        final long now=System.currentTimeMillis();
        synchronized(this){if(!forecastEpochCurrent(epoch))return; earlyNetworkForecast=null;}
        // Higher context is already observed from an earlier round. If a new H1/H4
        // boundary has closed without its actual candle, defer to full evaluation.
        if(!MultiTimeframeEngine.fastHigherContextReady(data,now))return;
        try{
            final long started=SystemClock.elapsedRealtimeNanos();
            Map<CandleTimeframe,IndicatorEngine.Result> inds=new EnumMap<>(CandleTimeframe.class);
            Map<CandleTimeframe,MarketStructureEngine.Result> structs=new EnumMap<>(CandleTimeframe.class);
            Map<CandleTimeframe,SupplyDemandEngine.Result> zones=new EnumMap<>(CandleTimeframe.class);
            Map<CandleTimeframe,List<CandlePatternEngine.Pattern>> patterns=new EnumMap<>(CandleTimeframe.class);
            IndicatorEngine indicators=indicatorEngine;
            MarketStructureEngine structures=structureEngine;
            CandlePatternEngine detector=patternEngine;
            CandleEngine.Snapshot daily=data.get(CandleTimeframe.D1);
            for(CandleTimeframe tf:new CandleTimeframe[]{CandleTimeframe.M1,CandleTimeframe.M2,CandleTimeframe.M3,
                    CandleTimeframe.M5,CandleTimeframe.M15,CandleTimeframe.H1,CandleTimeframe.H4}){
                CandleEngine.Snapshot snap=data.get(tf);
                inds.put(tf,indicators.calculate(snap,daily,now));
                structs.put(tf,structures.analyze(snap,now));
            }
            for(CandleTimeframe tf:new CandleTimeframe[]{CandleTimeframe.M1,CandleTimeframe.M2,CandleTimeframe.M3,
                    CandleTimeframe.M5,CandleTimeframe.M15}){
                CandleEngine.Snapshot snap=data.get(tf);
                SupplyDemandEngine.Result zone=zoneEngine.analyze(snap,lastClose(snap),now);
                zones.put(tf,zone);
                List<CandlePatternEngine.PriceZone> pz=new ArrayList<>();
                for(SupplyDemandEngine.Zone z:zone.activeZones()) pz.add(new CandlePatternEngine.PriceZone(
                    z.type==SupplyDemandEngine.ZoneType.DEMAND?CandlePatternEngine.ZoneType.DEMAND:CandlePatternEngine.ZoneType.SUPPLY,
                    z.lower,z.upper,z.label));
                patterns.put(tf,detector.detect(snap,new CandlePatternEngine.Context(inds.get(tf),inds.get(higher(tf)),pz),now));
            }
            MarketAlertEngine.Input fast=FastForecastLane.freeze(new MarketAlertEngine.Input(
                data,inds,structs,zones,patterns,Collections.emptyList(),now));
            final FastForecastSample sample=new FastForecastSample(epoch,fast);
            synchronized(this){
                if(!forecastEpochCurrent(epoch))return;
                earlyNetworkForecast=sample;
            }
            CandleForecastAudit.observeGuarded(fast,forecastLiveCurrent(epoch),System.currentTimeMillis(),
                    (f,path)->speakCandleForecast(epoch,f,path,started),()->forecastEpochCurrent(epoch),
                    ()->earlyNetworkForecast==sample&&forecastLiveCurrent(epoch));
            com.xauusdpro99.data.prediction.ProspectiveFullFrameAudit.offerFast(fast,forecastLiveCurrent(epoch),
                    ()->earlyNetworkForecast==sample&&forecastLiveCurrent(epoch));
            long diagnosticFastDone=SystemClock.elapsedRealtimeNanos();
            AppEnduranceDiagnostics.analysis(1,started,diagnosticFastDone);
            android.util.Log.i("AlertTiming","FAST_NETWORK_ANALYSIS_NS="+(diagnosticFastDone-started)+" owner=service");
        }catch(Throwable error){AppEnduranceDiagnostics.pipelineFault(error);log("FAST NETWORK FORECAST ERROR: "+error.getClass().getSimpleName()+" "+error.getMessage());}
    }
    @Override public void onUpdated(Map<CandleTimeframe,CandleEngine.Snapshot> data){
        synchronized(this){earlyNetworkForecast=null; snapshots=data;}
        try{
            long epoch=currentMarketEpoch();
            long now=System.currentTimeMillis();
            final long analysisPipelineStart=android.os.SystemClock.elapsedRealtimeNanos();
            Map<CandleTimeframe,IndicatorEngine.Result> inds=new EnumMap<>(CandleTimeframe.class);
            Map<CandleTimeframe,MarketStructureEngine.Result> structs=new EnumMap<>(CandleTimeframe.class);
            Map<CandleTimeframe,SupplyDemandEngine.Result> zones=new EnumMap<>(CandleTimeframe.class);
            Map<CandleTimeframe,List<CandlePatternEngine.Pattern>> patterns=new EnumMap<>(CandleTimeframe.class);
            CandleEngine.Snapshot daily=data.get(CandleTimeframe.D1);
            for(CandleTimeframe tf:CandleTimeframe.values())inds.put(tf,indicatorEngine.calculate(data.get(tf),daily,now));
            final long indicatorsDone=SystemClock.elapsedRealtimeNanos();
            // Forecasts need H1/H4 structure, not their zones, or the heavy D1 zone scan.
            // Same immutable candle snapshot and analysis time; never publish partial trade inputs.
            EnumMap<CandleTimeframe,Long> earlyStructureNs=new EnumMap<>(CandleTimeframe.class);
            for(CandleTimeframe ht:new CandleTimeframe[]{CandleTimeframe.H1,CandleTimeframe.H4}){
                long start=SystemClock.elapsedRealtimeNanos();
                structs.put(ht,structureEngine.analyze(data.get(ht),now));
                earlyStructureNs.put(ht,SystemClock.elapsedRealtimeNanos()-start);
            }
            long fastForecastNs=0;
            for(CandleTimeframe tf:CandleTimeframe.values()){
                CandleEngine.Snapshot snap=data.get(tf);
                IndicatorEngine.Result ir=inds.get(tf);
                long structureStart=SystemClock.elapsedRealtimeNanos();
                MarketStructureEngine.Result sr=structs.get(tf);
                if(sr==null){sr=structureEngine.analyze(snap,now);structs.put(tf,sr);}
                long structureElapsed=earlyStructureNs.getOrDefault(tf,SystemClock.elapsedRealtimeNanos()-structureStart);
                double price=lastClose(snap);
                long zoneStartNs=SystemClock.elapsedRealtimeNanos();
                SupplyDemandEngine.Result zr=zoneEngine.analyze(snap,price,now);zones.put(tf,zr);
                long zoneDoneNs=SystemClock.elapsedRealtimeNanos();
                List<CandlePatternEngine.PriceZone> pz=new ArrayList<>();
                for(SupplyDemandEngine.Zone z:zr.activeZones())pz.add(new CandlePatternEngine.PriceZone(
                    z.type==SupplyDemandEngine.ZoneType.DEMAND?CandlePatternEngine.ZoneType.DEMAND:CandlePatternEngine.ZoneType.SUPPLY,
                    z.lower,z.upper,z.label));
                CandleTimeframe higher=higher(tf);
                IndicatorEngine.Result hi=higher==null?null:inds.get(higher);
                long patternStart=SystemClock.elapsedRealtimeNanos();
                patterns.put(tf,patternEngine.detect(snap,new CandlePatternEngine.Context(ir,hi,pz),now));
                long patternDone=SystemClock.elapsedRealtimeNanos();
                android.util.Log.i("AlertTiming","TECHNICAL_TF_NS owner=service tf="+tf+" structure="+structureElapsed+" zones="+(zoneDoneNs-zoneStartNs)+" context="+(patternStart-zoneDoneNs)+" patterns="+(patternDone-patternStart));
                if(tf==CandleTimeframe.M1||tf==CandleTimeframe.M15){
                    long fastStart=SystemClock.elapsedRealtimeNanos();
                    MarketAlertEngine.Input fast=FastForecastLane.freeze(new MarketAlertEngine.Input(data,inds,structs,zones,patterns,Collections.emptyList(),now));
                    if(forecastEpochCurrent(epoch)){
                        latestFastForecast=new FastForecastSample(epoch,fast);
                        if(tf==CandleTimeframe.M15){
                            CandleForecastAudit.observeGuarded(fast,forecastLiveCurrent(epoch),System.currentTimeMillis(),
                                (f,path)->speakCandleForecast(epoch,f,path,analysisPipelineStart),()->forecastEpochCurrent(epoch),()->forecastLiveCurrent(epoch));
                            com.xauusdpro99.data.prediction.ProspectiveFullFrameAudit.offerFast(fast,forecastLiveCurrent(epoch),()->forecastLiveCurrent(epoch));
                        }
                    }
                    fastForecastNs+=SystemClock.elapsedRealtimeNanos()-fastStart;
                    if(tf==CandleTimeframe.M15)android.util.Log.i("AlertTiming","FAST_FORECAST_PHASE_NS="+fastForecastNs+" owner=service before=D1");
                }
            }
            final long technicalDone=SystemClock.elapsedRealtimeNanos();
            MarketObservation observation=marketObservation;
            BiquoteTick t=observation==null?null:observation.tick;
            long quoteAt=observation==null?0:observation.received;
            long quoteNow=System.currentTimeMillis();
            boolean quoteValid=t!=null&&t.isValidFor("XAUUSD")&&!Boolean.TRUE.equals(t.stale)
                &&!"closed".equalsIgnoreCase(t.marketState)&&(t.quoteAgeSeconds==null||(Double.isFinite(t.quoteAgeSeconds)&&t.quoteAgeSeconds>=0&&t.quoteAgeSeconds<=15));
            double bid=t==null||t.bid==null?Double.NaN:t.bid,ask=t==null||t.ask==null?Double.NaN:t.ask;
            double spread=t==null?Double.NaN:(t.spread!=null?t.spread:(t.ask!=null&&t.bid!=null?t.ask-t.bid:Double.NaN));
            List<SignalScoringEngine.Result> signals=signalEngine.evaluate(new SignalScoringEngine.Input(
                data,inds,structs,zones,patterns,connection==BiquoteConnectionEngine.Status.LIVE&&networkAvailable,
                quoteValid,quoteAt,quoteNow,bid,ask,spread,SignalScoringEngine.DEFAULT_MAX_SPREAD));
            final long scoringDone=SystemClock.elapsedRealtimeNanos();
            recordSignalDecisions(signals,epoch);
            long alertEvalStart=SystemClock.elapsedRealtimeNanos();
            latestAlertAnalysis=new MarketAlertEngine.Input(data,inds,structs,zones,patterns,signals,now);
            List<MarketAlertEngine.Alert> events=alertEngine.evaluate(latestAlertAnalysis);
            long alertConfirmedAt=SystemClock.elapsedRealtimeNanos();
            android.util.Log.i("AlertTiming","ANALYSIS_PHASES_NS owner=service indicators="+(indicatorsDone-analysisPipelineStart)+" technical="+(technicalDone-indicatorsDone-fastForecastNs)+" scoring="+(scoringDone-technicalDone)+" ledger="+(alertEvalStart-scoringDone)+" alerts="+(alertConfirmedAt-alertEvalStart)+" fast_forecast="+fastForecastNs);
            AppEnduranceDiagnostics.analysis(0,analysisPipelineStart,alertConfirmedAt);
            android.util.Log.i("AlertTiming","ALERT_ANALYSIS_PIPELINE_NS="+(alertConfirmedAt-analysisPipelineStart)+" owner=service events="+events.size());
            android.util.Log.i("AlertTiming","ALERT_EVALUATION_NS="+(alertConfirmedAt-alertEvalStart)+" owner=service events="+events.size());
            boolean fresh=quoteValid&&connection==BiquoteConnectionEngine.Status.LIVE&&networkAvailable
                &&quoteAt>0&&quoteNow>=quoteAt&&quoteNow-quoteAt<=15000L;
            if(fresh&&!events.isEmpty()){
                long confirmedWallMs=System.currentTimeMillis();
                if(confirmedWallMs>=quoteAt)android.util.Log.i("AlertTiming","LIVE_QUOTE_RECEIPT_AGE_AT_CONFIRM_MS="+(confirmedWallMs-quoteAt)+" owner=service events="+events.size()+" quote_received_ms="+quoteAt);
            }
            LiveLatencyAudit.Analysis marketAudit=auditAnalysis(observation,epoch,analysisPipelineStart,alertConfirmedAt,"OHLC_EVAL",events.size(),fresh);
            deliverMarketEvents(events,fresh,epoch,alertConfirmedAt,marketAudit);
            com.xauusdpro99.data.prediction.ProspectiveFullFrameAudit.offer(latestAlertAnalysis,fresh,()->forecastLiveCurrent(epoch));
            if(epoch==currentMarketEpoch()){
                com.xauusdpro99.notification.MarketReplayStore.observe(this,data,System.currentTimeMillis());
            }
            deliverInstitutionalActivity(data.get(CandleTimeframe.M5),fresh,now,epoch);
            write("monitoring_status","CANDLES_UPDATED "+data.size()+" TF | alerts="+events.size());
        }catch(Throwable ex){AppEnduranceDiagnostics.pipelineFault(ex);log("MONITOR PIPELINE ERROR: "+ex.getClass().getSimpleName()+" "+ex.getMessage());}
    }
    // Shared eligibility ledger; notification delivery remains independently audited.
    private synchronized void recordSignalDecisions(List<SignalScoringEngine.Result> signals,long epoch){
        if(stopping||epoch!=marketEpoch||signalDecisionStore==null)return;
        try{
            signalDecisionStore.processAtomically(signals,System.currentTimeMillis());
            write("signal_ledger_status","COMMITTED");
        }catch(android.database.sqlite.SQLiteException failure){
            log("SIGNAL LEDGER ERROR: "+failure.getMessage());
            write("signal_ledger_status","WRITE FAILED — CONTROLLER BLOCKED");
        }
    }
    private synchronized void deliverInstitutionalActivity(CandleEngine.Snapshot snapshot,boolean fresh,long now,long epoch){
        if(epoch!=marketEpoch||!fresh||!voiceMarketFresh()){
            write("institutional_activity_status","STALE");
            return;
        }
        InstitutionalActivityEngine.State state=new InstitutionalActivityEngine().evaluate(snapshot,fresh,now);
        write("institutional_activity_status",state.name());
        if(state!=InstitutionalActivityEngine.State.BULLISH_DISPLACEMENT
                &&state!=InstitutionalActivityEngine.State.BEARISH_DISPLACEMENT)return;
        SharedPreferences p=getSharedPreferences("notification_settings",MODE_PRIVATE);
        if(!p.getBoolean("institutional_alerts_enabled",false))return;
        boolean visual=p.getBoolean("notifications_enabled",true);
        boolean audio=NotificationSettings.marketVoiceEnabled(p,false);
        if(!visual&&!audio)return;
        Candle bar=snapshot.closed.get(snapshot.closed.size()-1);
        SharedPreferences ledger=getSharedPreferences("institutional_alert_ledger",MODE_PRIVATE);
        if(bar.openTimeMs<=ledger.getLong("last_candle",0))return;
        String direction=state==InstitutionalActivityEngine.State.BULLISH_DISPLACEMENT?"bullish":"bearish";
        String title="XAUUSD — Indikasi aktivitas besar M5";
        String message="Displacement "+direction+" pada candle M5 tertutup. Indikasi pergerakan harga besar, bukan bukti transaksi institusi.";
        if(!voiceMarketFresh())return;
        long id=notifications.recordAlert(title,message,bar.closeTimeMs(),System.currentTimeMillis(),0);
        if(id<=0||!ledger.edit().putLong("last_candle",bar.openTimeMs).commit())return;
        if(NotificationSettings.marketPopupEnabled(p,false))notifications.show(this,id,title,message,VoiceEngine.needsPopupSoundFallback(audio,voice));
        if(audio&&voice!=null)voice.speakAlert("INSTITUTIONAL_ACTIVITY","M5",bar.close,message,"INFO",fresh,this::voiceMarketFresh);
    }
    private synchronized boolean voiceMarketFresh(){BiquoteTick t=latestTick;long at=latestTickAt,now=System.currentTimeMillis();return connection==BiquoteConnectionEngine.Status.LIVE&&networkAvailable&&!stopping&&t!=null&&t.isValidFor("XAUUSD")&&!Boolean.TRUE.equals(t.stale)&&!"closed".equalsIgnoreCase(t.marketState)&&MarketAlertEngine.quoteFreshForAlert(t.quoteAgeSeconds,at,now);}
    private void deliverMarketEvents(List<MarketAlertEngine.Alert> events,boolean fresh){deliverMarketEvents(events,fresh,currentMarketEpoch(),0L,null);}
    private synchronized double livePriceForAlert(MarketAlertEngine.Alert a){return alertLive(a)?latestTick.mid:Double.NaN;}
    private synchronized MarketAlertEngine.ZonePresence zonePresenceVoiceSample(){
        if(!isActive()||!voiceMarketFresh())return null;
        return alertEngine.currentZonePresence(latestAlertAnalysis,latestTick.mid,System.currentTimeMillis());
    }
    private synchronized com.xauusdpro99.voice.M1VoiceMonitor.Sample m1VoiceSample(){
        if(!voiceMarketFresh())return null;
        long now=System.currentTimeMillis();
        Long at=M1MinuteForecast.quoteTimeForChart(latestSourceAt,latestTickAt,now,latestTick.quoteAgeSeconds);
        CandleEngine.Snapshot m1=snapshots.get(CandleTimeframe.M1);
        FastForecastSample early=earlyNetworkForecast;
        FastForecastSample fast=latestFastForecast;
        MarketAlertEngine.Input analysis;
        if(early!=null&&early.epoch==marketEpoch){
            m1=early.input.candles.get(CandleTimeframe.M1);
            analysis=early.input;
        }else analysis=fast!=null&&fast.epoch==marketEpoch&&fast.input.candles.get(CandleTimeframe.M1)==m1?fast.input:null;
        MarketObservation receipt=marketObservation;
        return at==null?null:new com.xauusdpro99.voice.M1VoiceMonitor.Sample(marketEpoch,at,latestTick.mid,m1,analysis,
                receipt==null?0L:receipt.received,receipt==null?0L:receipt.liveReceiptNs);
    }
    private synchronized double forecastVoicePrice(CandleForecastEngine.Forecast f){
        BiquoteTick t=latestTick;
        if(!voiceMarketFresh()||t==null||voiceSettings==null||!voiceSettings.getBoolean("voice_enabled",true)||!NotificationSettings.predictionEnabled(voiceSettings))return Double.NaN;
        return CandleForecastEngine.voiceTargetValid(f,t.bid,t.ask,t.spread,System.currentTimeMillis())?t.mid:Double.NaN;
    }
    private synchronized boolean pathVoiceFresh(CandlePathVoice path){
        BiquoteTick t=latestTick;
        return voiceMarketFresh()&&t!=null&&voiceSettings!=null&&NotificationSettings.pathVoiceEnabled(voiceSettings)
            &&CandlePathAudit.voiceFresh(path,System.currentTimeMillis(),t.bid,t.ask);
    }
    private synchronized boolean candlePathStatusFresh(CandlePathAudit.RolloverStatus status){
        return !stopping&&isActive()&&voiceMarketFresh()
                &&CandlePathAudit.statusFresh(status,System.currentTimeMillis());
    }
    private synchronized void speakCandlePathStatus(CandlePathAudit.RolloverStatus status){
        if(voice!=null&&candlePathStatusFresh(status))
            voice.speakCandlePathStatus(status,()->candlePathStatusFresh(status));
    }
    private LiveLatencyAudit.Analysis auditAnalysis(MarketObservation observation,long epoch,long startNs,long confirmNs,String lane,int events,boolean fresh){
        return observation==null?null:latencyAudit.analysis(fresh&&forecastLiveCurrent(epoch),epoch,observation.liveReceiptNs,observation.received,startNs,confirmNs,lane,events);
    }
    private java.util.function.LongConsumer latencyVoiceCallback(LiveLatencyAudit.Analysis sample,String label,java.util.function.LongConsumer exposure){
        final long id=latencyAudit.requestVoice(sample,SystemClock.elapsedRealtimeNanos(),label);
        if(id<=0)return exposure;
        return started->{
            latencyAudit.voiceStarted(id,VoiceEngine.currentStartCallbackNanos(),VoiceEngine.currentCallbackTtsRequestNanos(),marketEpoch);
            if(exposure!=null)exposure.accept(started);
        };
    }
    private synchronized void speakCandleForecast(long epoch,CandleForecastEngine.Forecast f,CandlePathVoice path,long pipelineStartedNs){
        if(!forecastLiveCurrent(epoch))return;
        if(path!=null){
            if(voice!=null&&pathVoiceFresh(path)){
                LiveLatencyAudit.Analysis sample=auditAnalysis(marketObservation,epoch,pipelineStartedNs,SystemClock.elapsedRealtimeNanos(),"FAST_FORECAST",1,true);
                voice.speakCandlePath(path,()->forecastLiveCurrent(epoch)&&pathVoiceFresh(path),latencyVoiceCallback(sample,path.timeframe()+"_PATH",null));
            }
            return;
        }
        if(voice!=null&&Double.isFinite(forecastVoicePrice(f))){
            LiveLatencyAudit.Analysis sample=auditAnalysis(marketObservation,epoch,pipelineStartedNs,SystemClock.elapsedRealtimeNanos(),"FAST_FORECAST",1,true);
            voice.speakForecast(f,()->forecastLiveCurrent(epoch)&&Double.isFinite(forecastVoicePrice(f)),
                ()->forecastLiveCurrent(epoch)?forecastVoicePrice(f):Double.NaN,
                latencyVoiceCallback(sample,f.frame.name()+"_FORECAST",null),epoch);
        }
    }
    private volatile MarketAlertEngine.Input latestAlertAnalysis;
    private synchronized boolean alertLive(MarketAlertEngine.Alert a){BiquoteTick t=latestTick;return voiceMarketFresh()&&t!=null&&MarketAlertEngine.directionStillValid(a,latestAlertAnalysis,t.mid,System.currentTimeMillis())&&MarketAlertEngine.alignsWithExecutableTarget(a,t.mid,t.bid,t.ask,t.spread,System.currentTimeMillis());}
    private synchronized void deliverMarketEvents(List<MarketAlertEngine.Alert> events,boolean fresh,long epoch,long confirmedAtNs,LiveLatencyAudit.Analysis latencySample){
        if(epoch!=marketEpoch)return;
        SharedPreferences p=getSharedPreferences("notification_settings",MODE_PRIVATE);
        int cooldown=Math.max(0,Math.min(1440,p.getInt("cooldown_minutes",5)));
        Set<String> types=p.getStringSet("alert_types",null);
        for(MarketAlertEngine.Alert a:events){
            if(!MarketAlertEngine.supportsPublication(a))continue;
            boolean typeOn=types==null||types.contains(a.type.name())||(!p.getBoolean("trend_alert_defaults_v1",false)&&a.type.name().startsWith("TREND_"));
            if(!fresh||!alertLive(a))continue;
            if(MarketAlertEngine.isZoneInformation(a.type)){if(!typeOn)continue;}else if(!policy.accept(a.type.name(),a.timeframe,System.currentTimeMillis(),fresh,typeOn,cooldown))continue;
            String title="XAUUSD — "+a.type.name()+" ("+a.timeframe+")";
            String msg=(MarketAlertEngine.isTradeAlert(a.type)?"":"Pemantauan, bukan sinyal entry. ")+(MarketAlertEngine.isZoneInformation(a.type)?"Harga live saat terdeteksi ":"Harga saat konfirmasi ")+String.format(Locale.US,"%.2f",a.price)+". "+a.reason;
            long now=System.currentTimeMillis();
            msg=MonitoringTrendContext.append(msg,MonitoringTrendContext.summary(a.type,latestAlertAnalysis,now));
            if(!alertLive(a))continue;
            long id=notifications.recordAlert(title,msg,a.timestampMs,now,cooldown*60000L);
            if(id<=0)continue;
            com.xauusdpro99.notification.MarketReplayStore.record(this,id,a,latestAlertAnalysis,now);
            alertEngine.acknowledgeLiveZoneClaim(a,System.currentTimeMillis());
            if(!alertLive(a)){android.util.Log.w("AlertTiming","ALERT_CLAIM_WITHHELD owner=service id="+id+" tf="+a.timeframe+" type="+a.type.name());continue;}
            boolean voiceOn=NotificationSettings.marketVoiceEnabled(p,MarketAlertEngine.isTradeAlert(a.type));
            if(NotificationSettings.marketPopupEnabled(p,MarketAlertEngine.isTradeAlert(a.type))&&alertLive(a)){
                double preDispatchMid=latestTick.mid;
                boolean posted=notifications.show(this,id,title,msg,VoiceEngine.needsPopupSoundFallback(voiceOn,voice));
                latencyAudit.popup(latencySample,SystemClock.elapsedRealtimeNanos(),posted);
                if(posted){
                    MarketAlertOutcomeAudit.notificationReturn(a,System.currentTimeMillis());
                    if(MarketAlertEngine.isZoneInformation(a.type))android.util.Log.i("AlertTiming","LIVE_ZONE_POPUP_POSTED owner=service tf="+a.timeframe+" type="+a.type.name()+" detectedMid="+a.price+" preDispatchMid="+preDispatchMid+" lower="+a.liveLower+" upper="+a.liveUpper);
                }
                if(confirmedAtNs>0)android.util.Log.i("AlertTiming","ALERT_CONFIRM_TO_NOTIFY_RETURN_NS="+(SystemClock.elapsedRealtimeNanos()-confirmedAtNs)+" owner=service tf="+a.timeframe+" type="+a.type.name());
            }
            if(voiceOn&&voice!=null&&alertLive(a)){
                if(confirmedAtNs>0)android.util.Log.i("AlertTiming","ALERT_CONFIRM_TO_VOICE_REQUEST_NS="+(SystemClock.elapsedRealtimeNanos()-confirmedAtNs)+" owner=service tf="+a.timeframe+" type="+a.type.name());
                voice.speakAlert(a.type.name(),a.timeframe,a.price,a.reason,a.status,fresh,()->alertLive(a),()->livePriceForAlert(a),
                    latencyVoiceCallback(latencySample,a.timeframe+"_"+a.type.name(),MarketAlertOutcomeAudit.exposure(a,"TTS_START")),
                    ()->MonitoringTrendContext.summary(a.type,latestAlertAnalysis,System.currentTimeMillis()));
            }
        }
    }
    private void pollCalendarIfDue(){if(System.currentTimeMillis()-lastCalendarPoll>15*60_000L)pollCalendar();}
    private synchronized void pollCalendar(){
        if(stopping||!networkAvailable)return;
        long now=System.currentTimeMillis();if(now-lastCalendarPoll<60_000L)return;lastCalendarPoll=now;
        SharedPreferences prefs=getSharedPreferences("economic_news_settings",MODE_PRIVATE);
        String endpoint=prefs.getString("calendar_endpoint",EconomicCalendarClient.PRIMARY);
        String key=CalendarCredentialStore.load(this);
        calendarExecutor.execute(()->{
            try{
                if(EconomicCalendarClient.refresh(news,endpoint,key)){
                    log("ECONOMIC CALENDAR LIVE — "+news.getEvents().size()+" event");
                    dispatchCalendarAlerts(System.currentTimeMillis());
                }
            }catch(Exception e){news.markUnavailable("calendar fetch gagal: "+e.getClass().getSimpleName(),System.currentTimeMillis());log("CALENDAR FETCH ERROR: "+e.getMessage());}
        });
    }
    private synchronized void dispatchCalendarAlerts(long nowMs){
        if(stopping||!networkAvailable)return;
        deliverCalendarAlerts(this,news,notifications,voice,nowMs);
    }
    /** Shared production delivery path, also exercised by Android instrumentation. */
    public static void deliverCalendarAlerts(Context context,EconomicNewsEngine news,NotificationCenter notifications,VoiceEngine voice,long nowMs){
        news.markStale(nowMs);
        for(EconomicNewsEngine.Alert a:news.evaluateAlerts(nowMs)){
            SharedPreferences np=context.getSharedPreferences("notification_settings",Context.MODE_PRIVATE);
            Set<String> types=np.getStringSet("alert_types",null);
            if(types!=null&&!types.contains("NEWS_ALERT"))continue;
            String title=com.xauusdpro99.data.news.IndonesianEconomicNews.title(a);
            String msg=com.xauusdpro99.data.news.IndonesianEconomicNews.message(a);
            long now=System.currentTimeMillis();
            int cooldown=Math.max(0,Math.min(1440,np.getInt("cooldown_minutes",5)));
            long id=notifications.recordCalendarAlert(title,msg,a.event.releaseAtMs,now,cooldown*60000L);
            if(id>0&&np.getBoolean("notifications_enabled",true))notifications.show(context,id,title,msg,VoiceEngine.needsPopupSoundFallback(np.getBoolean("voice_enabled",true),voice));
            if(id>0&&np.getBoolean("voice_enabled",true)&&voice!=null)
                voice.speakAlert("NEWS_ALERT","NEWS",Double.NaN,msg,"INFO",news.getDataStatus()==EconomicNewsEngine.DataStatus.LIVE,()->{news.markStale(System.currentTimeMillis());return news.getDataStatus()==EconomicNewsEngine.DataStatus.LIVE;});
        }
    }
    private static double lastClose(CandleEngine.Snapshot s){return s==null||s.closed.isEmpty()?Double.NaN:s.closed.get(s.closed.size()-1).close;}
    private static CandleTimeframe higher(CandleTimeframe t){
        switch(t){case M1:case M2:case M3:case M5:case M15:return CandleTimeframe.H1;
        case M30:case H1:return CandleTimeframe.H4;case H4:case H8:case H12:return CandleTimeframe.D1;default:return null;}
    }
    private void log(String message){
        String old=getSharedPreferences(RUNTIME,MODE_PRIVATE).getString("reconnect_log","");
        String line=DateFormat.getDateTimeInstance().format(new Date())+" "+message;
        String combined=(old.isEmpty()?line:old+"\n"+line);
        String[] lines=combined.split("\n");StringBuilder keep=new StringBuilder();
        for(int i=Math.max(0,lines.length-40);i<lines.length;i++){if(keep.length()>0)keep.append("\n");keep.append(lines[i]);}
        getSharedPreferences(RUNTIME,MODE_PRIVATE).edit().putString("reconnect_log",keep.toString()).apply();
    }
    private void write(String key,String value){getSharedPreferences(RUNTIME,MODE_PRIVATE).edit().putString(key,value).apply();}
    private void write(String key,long value){getSharedPreferences(RUNTIME,MODE_PRIVATE).edit().putLong(key,value).apply();}
}

