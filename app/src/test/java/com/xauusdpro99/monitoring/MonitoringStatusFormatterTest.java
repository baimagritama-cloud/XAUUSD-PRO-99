package com.xauusdpro99.monitoring;

import org.junit.Test;
import java.text.DateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class MonitoringStatusFormatterTest {
    @Test public void absentTimestampsAndLogAreExplicitlyUnavailable() {
        String rendered = MonitoringStatusFormatter.format(new HashMap<>());
        assertTrue(rendered.contains("\nLAST TICK: Belum tersedia\nHEARTBEAT: Belum tersedia\n"));
        assertTrue(rendered.endsWith("\n\nLOG RECONNECT:\nBelum ada log"));
        assertFalse(rendered.contains("\\n"));
    }

    @Test public void actualWriterTypesAndLogLinesArePreserved() {
        Map<String, Object> runtime = new HashMap<>();
        long tick = 1796810400123L, heartbeat = 1796810400456L;
        runtime.put("last_tick_at", Long.toString(tick)); // Service writes String.
        runtime.put("service_heartbeat_at", heartbeat); // Service writes Long.
        runtime.put("connection_status", "LIVE");
        runtime.put("reconnect_log", "first\nsecond\\nthird");
        Map<String, Object> before = new HashMap<>(runtime);
        String rendered = MonitoringStatusFormatter.format(runtime);
        assertTrue(rendered.contains("\nCONNECTION: LIVE\n"));
        assertTrue(rendered.contains("\nLAST TICK: " + DateFormat.getDateTimeInstance().format(new Date(tick)) + "\n"));
        assertTrue(rendered.contains("\nHEARTBEAT: " + DateFormat.getDateTimeInstance().format(new Date(heartbeat)) + "\n"));
        assertTrue(rendered.endsWith("\n\nLOG RECONNECT:\nfirst\nsecond\nthird"));
        assertEquals(before, runtime);
    }

    @Test public void legacyLongTickAndStringHeartbeatAreSupported() {
        Map<String, Object> runtime = new HashMap<>();
        long timestamp = 1796810400123L;
        runtime.put("last_tick_at", timestamp);
        runtime.put("service_heartbeat_at", Long.toString(timestamp));
        String expected = DateFormat.getDateTimeInstance().format(new Date(timestamp));
        assertTrue(MonitoringStatusFormatter.format(runtime).contains("\nLAST TICK: " + expected + "\nHEARTBEAT: " + expected + "\n"));
    }

    @Test public void malformedZeroNegativeAndWrongTypeNeverRenderEpochOrCrash() {
        for (Object raw : new Object[]{0L, "0", -1L, "-1", "", "invalid", "9223372036854775808", true, 1.5f}) {
            Map<String, Object> runtime = new HashMap<>();
            runtime.put("last_tick_at", raw);
            runtime.put("service_heartbeat_at", raw);
            assertTrue("Invalid value: " + raw, MonitoringStatusFormatter.format(runtime)
                    .contains("\nLAST TICK: Belum tersedia\nHEARTBEAT: Belum tersedia\n"));
        }
    }
}
