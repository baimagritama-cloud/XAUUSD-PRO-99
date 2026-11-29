package com.xauusdpro99.session;

import android.content.Context;
import android.content.SharedPreferences;
import com.xauusdpro99.notification.NotificationCenter;
import com.xauusdpro99.notification.NotificationPolicy;
import com.xauusdpro99.voice.VoiceEngine;
import java.time.*;
import java.util.Map;

/** Indicative session reminders; no claim of verified exchange holiday hours. */
public final class SessionAlertEngine {
    private SessionAlertEngine(){}
    public static synchronized void deliver(Context context, NotificationCenter center, VoiceEngine voice, long now){
        SharedPreferences settings=context.getSharedPreferences("notification_settings",Context.MODE_PRIVATE);
        // Explicit opt-in until a verified holiday calendar and UI controls are integrated.
        if(!settings.getBoolean("session_alerts_enabled",false))return;
        boolean visual=settings.getBoolean("notifications_enabled",true);
        boolean quiet=settings.getBoolean("quiet_enabled",false)&&NotificationPolicy.isQuietHours(
            NotificationPolicy.currentMinuteOfDay(),settings.getInt("quiet_start",1320),settings.getInt("quiet_end",420));
        boolean audio=settings.getBoolean("voice_enabled",true)&&!quiet&&voice!=null&&voice.isReady();
        if(!visual&&!audio)return;
        SharedPreferences ledger=context.getSharedPreferences("session_alert_ledger",Context.MODE_PRIVATE);
        SharedPreferences.Editor cleanup=ledger.edit();
        for(Map.Entry<String,?> entry:ledger.getAll().entrySet())
            if(entry.getValue() instanceof Long && (Long)entry.getValue()<now-8L*86400000L)cleanup.remove(entry.getKey());
        cleanup.apply();
        for(TradingSessionEngine.Alert a:new TradingSessionEngine().due(Instant.ofEpochMilli(now),Duration.ofSeconds(90))){
            String name=a.id.substring(0,a.id.indexOf(':'));
            String key;
            switch(name){
                case "Sydney": key="session_sydney"; break;
                case "Tokyo": key="session_tokyo"; break;
                case "London": key="session_london"; break;
                case "New York": key="session_new_york"; break;
                default: if(!name.contains("–"))continue; key="session_overlap";
            }
            if(!settings.getBoolean(key,false)||ledger.contains(a.id))continue;
            String title="XAUUSD — Jadwal sesi indikatif — "+a.id;
            String message=a.message+" Jadwal indikatif; hari libur pasar belum diverifikasi.";
            long id=center.recordAlert(title,message,a.time.toEpochMilli(),now,0);
            if(id<=0)continue;
            if(!ledger.edit().putLong(a.id,now).commit())continue;
            if(visual)center.show(context,id,title,message);
            if(audio)voice.speakAlert("SESSION_ALERT","SESI",Double.NaN,message,"INFO",true);
        }
    }
}
