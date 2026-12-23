package com.xauusdpro99.notification;

import android.content.Context;
import android.content.SharedPreferences;

public final class NotificationSettings {
    public static final String PATH_VOICE = "candle_path_voice_enabled";
    public static final String M1_VOICE = "m1_forecast_voice_enabled";
    public static final String ZONE_PRESENCE_VOICE = "zone_presence_voice_enabled";
    public static boolean zonePresenceVoiceEnabled(SharedPreferences settings){return settings!=null&&settings.getBoolean(ZONE_PRESENCE_VOICE,false);}
    public static boolean m1VoiceEnabled(SharedPreferences settings){return settings!=null&&settings.getBoolean(M1_VOICE,false);}
    public static final String PRICE_MONITOR_POPUP = "price_monitor_popup_enabled";

    public static boolean priceMonitorPopupEnabled(SharedPreferences settings) {
        return settings.getBoolean(PRICE_MONITOR_POPUP,true);
    }

    public static boolean marketPopupEnabled(SharedPreferences settings,boolean tradeSignal) {
        return settings.getBoolean("notifications_enabled",true)
                &&(tradeSignal||priceMonitorPopupEnabled(settings));
    }

    private NotificationSettings() {}

    public static boolean pathVoiceEnabled(SharedPreferences settings) {
        // Preserve existing mute preferences until the user chooses an independent setting.
        return settings.getBoolean(PATH_VOICE, settings.getBoolean("voice_enabled", true));
    }

    public static SharedPreferences open(Context context) {
        SharedPreferences settings = context.getSharedPreferences("notification_settings", Context.MODE_PRIVATE);
        if (settings.contains("quiet_enabled") || settings.contains("quiet_start") || settings.contains("quiet_end")) {
            settings.edit().remove("quiet_enabled").remove("quiet_start").remove("quiet_end").apply();
        }
        return settings;
    }
}
