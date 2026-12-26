package com.xauusdpro99.monitoring;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Debug;
import android.os.SystemClock;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;

/** Opt-in, bounded local-only audit carried by the existing Background Monitoring heartbeat.
 * Does not schedule wakeups, acquire wakelocks, alter forecasts, record stack/message content,
 * or send anything to a network. State is a single fixed-size preferences string. */
public final class AppEnduranceDiagnostics {
    private static final Object LOCK=new Object();
    private static final long PROCESS=java.util.UUID.randomUUID().getMostSignificantBits();
    private static volatile AppEnduranceDiagnostics instance;
    private final Context context;
    private final SharedPreferences preferences;
    private final long boot;
    private EnduranceLedger ledger;
    private long lastPersist=-1,lastSample=-1,lastStoppedService=-1;
    private AppEnduranceDiagnostics(Context c){
        context=c.getApplicationContext();
        preferences=context.getSharedPreferences("endurance_diagnostics_v1",Context.MODE_PRIVATE);
        long b=-1;
        try{b=Settings.Global.getInt(context.getContentResolver(),"boot_count",-1);}catch(RuntimeException ignored){}
        boot=b;
        ledger=EnduranceLedger.decode(preferences.getString("audit",null));
        // Query OS before transition, so process-exit reasons are not falsely assigned to a later audit.
        inspectExits();
        check();
        save(true);
    }
    private static AppEnduranceDiagnostics open(Context c){
        synchronized(LOCK){if(instance==null)instance=new AppEnduranceDiagnostics(c);return instance;}
    }
    public static void initialize(Context c){try{open(c);}catch(RuntimeException ignored){}}
    private long now(){return SystemClock.elapsedRealtime();}
    private boolean check(){
        int old=ledger.status;boolean active=ledger.active(now(),boot,PROCESS);
        if(old!=ledger.status)save(true);
        return active;
    }
    private void save(boolean force){
        long n=now();
        if(force||lastPersist<0||n-lastPersist>=60_000L){
            preferences.edit().putString("audit",ledger.encode()).apply();lastPersist=n;
        }
    }
    public static long newServiceInstance(){return SystemClock.elapsedRealtimeNanos();}
    public static void heartbeat(Context c,long service,boolean live){
        try{
            AppEnduranceDiagnostics d=open(c);
            final EnduranceLedger target;
            final long observedAt;
            final boolean sampleResources;
            synchronized(LOCK){
                observedAt=d.now();
                if(service<=d.lastStoppedService||d.ledger.status!=EnduranceLedger.RUNNING||d.lastSample>=0&&observedAt-d.lastSample<25_000L)return;
                if(d.ledger.heartbeats==0||d.ledger.process!=PROCESS)d.inspectExits();
                target=d.ledger;
                // Resource sampling may call Android services; avoid holding the audit lock while sampling.
                sampleResources=d.lastSample<0||target.heartbeats%2==0;
                d.lastSample=observedAt;
            }
            int battery=-1;boolean charging=false,low=false;
            long pss=-1,heap=-1;
            if(sampleResources){
                try{
                    Intent i=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                    if(i!=null){
                        int level=i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=i.getIntExtra(BatteryManager.EXTRA_SCALE,0);
                        if(level>=0&&scale>0&&level<=scale)battery=Math.round(level*100f/scale);
                        int s=i.getIntExtra(BatteryManager.EXTRA_STATUS,-1);
                        charging=s==BatteryManager.BATTERY_STATUS_CHARGING||s==BatteryManager.BATTERY_STATUS_FULL;
                    }
                }catch(RuntimeException ignored){}
                try{Debug.MemoryInfo m=new Debug.MemoryInfo();Debug.getMemoryInfo(m);pss=m.getTotalPss();
                    Runtime r=Runtime.getRuntime();heap=(r.totalMemory()-r.freeMemory())/1024L;
                    ActivityManager am=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);
                    if(am!=null){ActivityManager.MemoryInfo mi=new ActivityManager.MemoryInfo();am.getMemoryInfo(mi);low=mi.lowMemory;}
                }catch(RuntimeException ignored){}
            }
            synchronized(LOCK){
                // A new audit or stop while OS metrics were read must not mutate another session.
                if(service<=d.lastStoppedService||d.ledger!=target||target.status!=EnduranceLedger.RUNNING)return;
                // Use completion time for the heartbeat, not an earlier resource-read timestamp.
                // If resource reads stall for too long, coverage remains conservatively unobserved.
                long completion=d.now();
                if(completion-observedAt>15_000L)live=false;
                target.heartbeat(completion,d.boot,PROCESS,service,live,battery,charging,pss,heap,low);
                d.save(target.status!=EnduranceLedger.RUNNING);
            }
        }catch(RuntimeException|OutOfMemoryError ignored){}
    }
    public static void serviceStopped(long service){
        try{synchronized(LOCK){AppEnduranceDiagnostics d=instance;if(d!=null){
            d.lastStoppedService=Math.max(d.lastStoppedService,service);
            if(d.check()){d.ledger.serviceStopped(d.now(),d.boot,PROCESS,service);d.save(true);}
        }}}catch(RuntimeException ignored){}
    }
    public static void analysis(int lane,long startedNs,long finishedNs){
        AppEnduranceDiagnostics d=instance;if(d==null)return;
        try{synchronized(LOCK){if(d.check()){
            d.ledger.analysis(lane,startedNs/1_000_000L,finishedNs-startedNs,d.now());d.save(false);
        }}}catch(RuntimeException ignored){}
    }
    public static void trim(int level){
        AppEnduranceDiagnostics d=instance;if(d==null)return;
        try{synchronized(LOCK){if(d.check()){d.ledger.trim(level);d.save(true);}}}catch(RuntimeException ignored){}
    }
    public static void pipelineFault(Throwable t){
        AppEnduranceDiagnostics d=instance;if(d==null)return;
        try{synchronized(LOCK){if(d.check()){d.ledger.fault(t instanceof OutOfMemoryError);d.save(false);}}}catch(RuntimeException|OutOfMemoryError ignored){}
    }
    public static void voice(String lane,long requestNs,long receiptToStartNs){
        AppEnduranceDiagnostics d=instance;if(d==null)return;
        int l;switch(lane){case "OHLC_EVAL":l=0;break;case "LIVE_ZONE":l=1;break;
            case "FAST_FORECAST":l=2;break;case "M1_PREVIEW":l=3;break;case "M1_CONFIRMED":l=4;break;default:return;}
        try{synchronized(LOCK){if(d.check()){d.ledger.voice(l,requestNs/1_000_000L,d.now(),receiptToStartNs);d.save(false);}}}catch(RuntimeException ignored){}
    }
    private void inspectExits(){
        if(ledger.status!=EnduranceLedger.RUNNING||Build.VERSION.SDK_INT<30)return;
        try{
            ActivityManager am=(ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
            if(am==null)return;
            ArrayList<ApplicationExitInfo> history=new ArrayList<>(am.getHistoricalProcessExitReasons(null,0,16));
            history.sort(Comparator.comparingLong(ApplicationExitInfo::getTimestamp));
            long nowWall=System.currentTimeMillis();
            for(ApplicationExitInfo info:history){
                long timestamp=info.getTimestamp();if(timestamp>nowWall||timestamp>=ledger.startWall+EnduranceLedger.WINDOW_MS)continue;
                int reason=info.getReason();
                int kind=reason==ApplicationExitInfo.REASON_CRASH||reason==ApplicationExitInfo.REASON_CRASH_NATIVE?1:
                        reason==ApplicationExitInfo.REASON_ANR?2:0;
                ledger.osExit(timestamp,kind);
            }
        }catch(RuntimeException ignored){}
    }
    private String summary(){
        inspectExits();check();save(true);
        EnduranceLedger x=ledger;
        String[] status={"BELUM DIMULAI","BERJALAN","24 JAM BERLALU","DIHENTIKAN","TERPUTUS – waktu/boot tidak dapat dibuktikan"};
        if(x.status==EnduranceLedger.IDLE)return "Belum ada audit. Mulai hanya bila Anda ingin mencatat diagnostik lokal selama 24 jam. Background Monitoring tetap memakai pengaturan yang ada.";
        long elapsed=x.elapsed(now()),covered=Math.min(elapsed,x.covered);
        StringBuilder b=new StringBuilder(status[x.status]);
        b.append("\nDurasi sesi: ").append(duration(elapsed)).append("\nInterval heartbeat teramati: ").append(duration(covered))
            .append(" (bukan bukti uptime kontinu)\nWaktu tanpa bukti: ").append(duration(elapsed-covered))
            .append("\nHeartbeat: ").append(x.heartbeats).append(" | sample LIVE tervalidasi: ").append(x.liveSamples)
            .append("\nPutus/stop service teramati: ").append(x.interruptions).append(" | gap heartbeat: ").append(x.gaps);
        if(x.batterySamples>0)b.append("\nBaterai perangkat awal→akhir: ").append(x.batteryFirst).append("% → ").append(x.batteryLast)
            .append("% | sampel=").append(x.batterySamples).append(", charging/full=").append(x.chargingSamples)
            .append(" (perubahan seluruh perangkat, bukan konsumsi khusus APK)");
        else b.append("\nBaterai: belum terukur");
        if(x.ramSamples>0)b.append("\nPSS maksimum proses: ").append(mib(x.pssMaxKb)).append(" MiB | heap Java maksimum: ").append(mib(x.heapMaxKb))
            .append(" MiB | n=").append(x.ramSamples);
        else b.append("\nRAM: belum terukur");
        b.append("\nMemori rendah sistem: ").append(x.lowMemorySamples).append(" sampel | sinyal trim: ").append(x.trimEvents)
            .append(" | level terakhir: ").append(x.lastTrim<0?"—":Long.toString(x.lastTrim))
            .append("\nError pipeline tertangkap: ").append(x.faults).append(" | OOM tertangkap: ").append(x.memoryFaults);
        if(Build.VERSION.SDK_INT>=30)b.append("\nRiwayat keluar proses Android (maks. 16 entri terbaca/periksa): crash=").append(x.crashCount)
            .append(" ANR=").append(x.anrCount).append(" lainnya=").append(x.otherExitCount)
            .append(" (nol bukan jaminan tidak ada crash)");
        else b.append("\nRiwayat crash Android: API <30 tidak tersedia; putus service bukan otomatis crash.");
        for(int i=0;i<2;i++)b.append("\n").append(i==0?"Pipeline semua TF":"Forecast cepat").append(": n=")
            .append(x.analysisCount[i]).append(", >500 ms=").append(x.slow[i]).append(", maksimum sampel=")
            .append(x.analysisCount[i]==0?"—":x.analysisMaxMs[i]+" ms");
        String[] lanes={"OHLC_EVAL","LIVE_ZONE","FAST_FORECAST","M1_PREVIEW","M1_CONFIRMED"};
        b.append("\n\nReceipt LIVE → callback TTS (bukan bukti suara terdengar):");
        for(int i=0;i<lanes.length;i++)b.append("\n").append(lanes[i]).append(": n=").append(x.voiceCount[i])
            .append(", max=").append(x.voiceCount[i]==0?"—":x.voiceMaxMs[i]+" ms").append(", callback tidak terverifikasi=").append(x.voiceMissing[i]);
        b.append("\nOHLC/forecast memakai quote LIVE sebagai referensi. NEWS, posisi zona mandiri, D1 hourly dan fallback UI belum termasuk.")
            .append("\nTidak ada data pasar palsu, audit bukan ukuran akurasi. Hasil hanya checkpoint lokal; force-stop dapat membuat interval tidak teramati.");
        return b.toString();
    }
    private static String duration(long ms){long s=ms/1000;return String.format(Locale.US,"%02d:%02d:%02d",s/3600,(s/60)%60,s%60);}
    private static String mib(long kb){return String.format(Locale.US,"%.1f",kb/1024.0);}
    static void beginNew(Context context){
        AppEnduranceDiagnostics d=open(context);
        synchronized(LOCK){
            d.ledger=EnduranceLedger.begin(d.now(),System.currentTimeMillis(),d.boot,PROCESS);
            d.lastSample=-1;d.save(true);
        }
    }
    static void stopCurrent(Context context){
        AppEnduranceDiagnostics d=open(context);
        synchronized(LOCK){d.inspectExits();d.ledger.stop(d.now(),d.boot,PROCESS);d.save(true);}
    }
    static String readSummary(Context context){
        AppEnduranceDiagnostics d=open(context);
        synchronized(LOCK){return d.summary();}
    }
    public static void show(Activity activity){
        try{
            AppEnduranceDiagnostics d=open(activity);
            String report;boolean running;
            synchronized(LOCK){report=d.summary();running=d.ledger.status==EnduranceLedger.RUNNING;}
            AlertDialog.Builder dialog=new AlertDialog.Builder(activity).setTitle("Audit ketahanan APK 24 jam").setMessage(report)
                .setPositiveButton("TUTUP",null);
            if(running)dialog.setNeutralButton("PERBARUI",(a,b)->show(activity)).setNegativeButton("HENTIKAN",(a,b)->{
                stopCurrent(activity);show(activity);
            });
            else dialog.setNeutralButton("MULAI AUDIT 24 JAM",(a,b)->new AlertDialog.Builder(activity)
                .setTitle("Mulai audit baru?").setMessage("Audit baru mengganti hasil audit sebelumnya. Data diagnostik hanya tersimpan di perangkat. Aktifkan Background Monitoring jika ingin mengukur service.")
                .setNegativeButton("BATAL",null).setPositiveButton("MULAI",(x,y)->{
                    beginNew(activity);show(activity);
                }).show());
            dialog.show();
        }catch(RuntimeException e){new AlertDialog.Builder(activity).setMessage("Audit diagnostik tidak tersedia.").setPositiveButton("TUTUP",null).show();}
    }
}
