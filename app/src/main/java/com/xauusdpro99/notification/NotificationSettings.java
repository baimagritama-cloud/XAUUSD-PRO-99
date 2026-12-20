package com.xauusdpro99.notification;

import android.content.Context;
import android.content.SharedPreferences;

public final class NotificationSettings {
    public static final String PATH_VOICE = "candle_path_voice_enabled";
    public static final String PATH_POPUP = "candle_path_popup_enabled";

    public static boolean pathPopupEnabled(SharedPreferences settings) {
        return settings.getBoolean(PATH_POPUP,false);
    }

    public static boolean anyPathNotificationEnabled(SharedPreferences settings) {
        return pathVoiceEnabled(settings)||pathPopupEnabled(settings);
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
