package com.xauusdpro99.notification;

import android.content.Context;
import android.content.SharedPreferences;

public final class NotificationSettings {
    public static final String PATH_ENABLED = "candle_path_enabled";
    public static final String PATH_AUDIT_ONLY = "candle_path_audit_only";
    private NotificationSettings() {}

    public static boolean pathEnabled(SharedPreferences settings) {
        return settings.getBoolean(PATH_ENABLED, true);
    }

    public static boolean pathAuditOnly(SharedPreferences settings) {
        return pathEnabled(settings) && settings.getBoolean(PATH_AUDIT_ONLY, false);
    }

    public static boolean automaticVoiceEnabled(SharedPreferences settings, boolean path) {
        return settings.getBoolean("voice_enabled", true)
                && (path ? pathEnabled(settings) : !pathAuditOnly(settings));
    }

    public static void setPathEnabled(SharedPreferences settings, boolean enabled) {
        SharedPreferences.Editor editor = settings.edit().putBoolean(PATH_ENABLED, enabled);
        if (!enabled) editor.putBoolean(PATH_AUDIT_ONLY, false);
        editor.apply();
    }

    public static void setPathAuditOnly(SharedPreferences settings, boolean enabled) {
        settings.edit().putBoolean(PATH_AUDIT_ONLY, enabled && pathEnabled(settings)).apply();
    }

    public static SharedPreferences open(Context context) {
        SharedPreferences settings = context.getSharedPreferences("notification_settings", Context.MODE_PRIVATE);
        if (settings.contains("quiet_enabled") || settings.contains("quiet_start") || settings.contains("quiet_end")) {
            settings.edit().remove("quiet_enabled").remove("quiet_start").remove("quiet_end").apply();
        }
        return settings;
    }
}
