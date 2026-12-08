package com.xauusdpro99.notification;

import android.content.Context;
import android.content.SharedPreferences;

public final class NotificationSettings {
    private NotificationSettings() {}

    public static SharedPreferences open(Context context) {
        SharedPreferences settings = context.getSharedPreferences("notification_settings", Context.MODE_PRIVATE);
        if (settings.contains("quiet_enabled") || settings.contains("quiet_start") || settings.contains("quiet_end")) {
            settings.edit().remove("quiet_enabled").remove("quiet_start").remove("quiet_end").apply();
        }
        return settings;
    }
}
