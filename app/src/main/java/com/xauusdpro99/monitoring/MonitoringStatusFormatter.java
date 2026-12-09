package com.xauusdpro99.monitoring;

import java.text.DateFormat;
import java.util.Date;
import java.util.Map;

/** Read-only presentation of a runtime preference snapshot; does not change monitoring state. */
public final class MonitoringStatusFormatter {
    private MonitoringStatusFormatter() {}

    public static String format(Map<String, ?> runtime) {
        return "SERVICE: " + value(runtime, "service_status", "UNKNOWN")
                + "\nCONNECTION: " + value(runtime, "connection_status", "UNKNOWN")
                + "\nMONITOR: " + value(runtime, "monitoring_status", "Belum ada update")
                + "\nLAST TICK: " + timestamp(runtime.get("last_tick_at"))
                + "\nHEARTBEAT: " + timestamp(runtime.get("service_heartbeat_at"))
                + "\nWORKMANAGER: " + value(runtime, "workmanager_status", "Belum berjalan")
                + "\nBOOT: " + value(runtime, "boot_status", "Belum ada event restart")
                + "\n\nLOG RECONNECT:\n" + value(runtime, "reconnect_log", "Belum ada log");
    }

    private static String value(Map<String, ?> runtime, String key, String fallback) {
        Object raw = runtime.get(key);
        if (!(raw instanceof String) || ((String) raw).trim().isEmpty()) return fallback;
        // Old display/log strings may contain escaped separators. Normalize only for display.
        return ((String) raw).replace("\\n", "\n");
    }

    private static String timestamp(Object raw) {
        long millis;
        if (raw instanceof Long || raw instanceof Integer) {
            millis = ((Number) raw).longValue();
        } else if (raw instanceof String) {
            try {
                millis = Long.parseLong(((String) raw).trim());
            } catch (NumberFormatException invalid) {
                return "Belum tersedia";
            }
        } else {
            return "Belum tersedia";
        }
        return millis > 0 ? DateFormat.getDateTimeInstance().format(new Date(millis)) : "Belum tersedia";
    }
}
