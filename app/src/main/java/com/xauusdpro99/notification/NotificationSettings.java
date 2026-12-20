package com.xauusdpro99.notification;

import android.content.Context;
import android.content.SharedPreferences;

public final class NotificationSettings {
    public static final String PATH_ENABLED = "candle_path_enabled";
    public static final String PATH_VOICE = "candle_path_voice_enabled";
    public static final String MONITORING_VOICE = "monitoring_voice_enabled";
    private NotificationSettings() {}

    public static boolean pathEnabled(SharedPreferences settings) {
        return settings.getBoolean(PATH_ENABLED, true);
    }

    public static boolean categoryVoiceEnabled(SharedPreferences settings, boolean path) {
        return settings.getBoolean(path ? PATH_VOICE : MONITORING_VOICE, true);
    }

    public static boolean automaticVoiceEnabled(SharedPreferences settings, boolean path) {
        return settings.getBoolean("voice_enabled", true)
                && categoryVoiceEnabled(settings,path) && (!path || pathEnabled(settings));
    }

    public static void setPathEnabled(SharedPreferences settings, boolean enabled) {
        settings.edit().putBoolean(PATH_ENABLED, enabled).apply();
    }

    public static void setCategoryVoiceEnabled(SharedPreferences settings, boolean path, boolean enabled) {
        settings.edit().putBoolean(path ? PATH_VOICE : MONITORING_VOICE, enabled).apply();
    }

    public static SharedPreferences open(Context context) {
        SharedPreferences settings = context.getSharedPreferences("notification_settings", Context.MODE_PRIVATE);
        if (settings.contains("quiet_enabled") || settings.contains("quiet_start") || settings.contains("quiet_end")) {
            settings.edit().remove("quiet_enabled").remove("quiet_start").remove("quiet_end").apply();
        }
        return settings;
    }
}
