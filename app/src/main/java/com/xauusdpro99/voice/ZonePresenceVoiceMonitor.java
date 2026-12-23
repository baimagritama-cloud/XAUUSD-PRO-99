package com.xauusdpro99.voice;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.notification.NotificationSettings;
import java.util.function.Supplier;
/** Independent opt-in monitor using only existing validated zone membership. */
public final class ZonePresenceVoiceMonitor implements AutoCloseable {
    private static final ZonePresenceCadence cadence=new ZonePresenceCadence();
    private final SharedPreferences settings;
    private final Supplier<MarketAlertEngine.ZonePresence> source;
    private final Supplier<VoiceEngine> voice;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private volatile boolean closed;
    private boolean ownedLastSample;
    private final Runnable pulse=this::poll;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener=(prefs,key)->{
        if(NotificationSettings.ZONE_PRESENCE_VOICE.equals(key)){
            if(!NotificationSettings.zonePresenceVoiceEnabled(prefs))cadence.reset();
            wake();
        }
    };
    public ZonePresenceVoiceMonitor(Context context,Supplier<MarketAlertEngine.ZonePresence> source,Supplier<VoiceEngine> voice){
        this.settings=NotificationSettings.open(context);this.source=source;this.voice=voice;
        settings.registerOnSharedPreferenceChangeListener(listener);wake();
    }
    private void wake(){if(!closed){handler.removeCallbacks(pulse);handler.post(pulse);}}
    private boolean stillFresh(ZonePresenceSpeech message){
        if(closed||!NotificationSettings.zonePresenceVoiceEnabled(settings)||!cadence.pending(message,SystemClock.elapsedRealtime()))return false;
        MarketAlertEngine.ZonePresence latest=source.get();
        return latest!=null&&(message.supply?latest.supplyMask:latest.demandMask)==message.mask;
    }
    private void poll(){
        if(closed||!NotificationSettings.zonePresenceVoiceEnabled(settings)){ownedLastSample=false;return;}
        MarketAlertEngine.ZonePresence sample=source.get();
        VoiceEngine engine=voice.get();
        if(sample==null||sample.validMask==0){
            if(ownedLastSample)cadence.suspend();
            ownedLastSample=false;
        }else{
            ownedLastSample=true;
            if(engine!=null&&engine.isReady()){
                long elapsed=SystemClock.elapsedRealtime();
                offer(engine,cadence.offer(false,sample.demandMask,sample.validMask,elapsed));
                offer(engine,cadence.offer(true,sample.supplyMask,sample.validMask,elapsed));
            }
        }
        handler.postDelayed(pulse,1000L);
    }
    private void offer(VoiceEngine engine,ZonePresenceSpeech message){
        if(message==null||!stillFresh(message))return;
        engine.speakZonePresence(message,()->stillFresh(message),()->cadence.accepted(message,SystemClock.elapsedRealtime()));
    }
    @Override public void close(){
        closed=true;settings.unregisterOnSharedPreferenceChangeListener(listener);
        handler.removeCallbacksAndMessages(null);
    }
}
