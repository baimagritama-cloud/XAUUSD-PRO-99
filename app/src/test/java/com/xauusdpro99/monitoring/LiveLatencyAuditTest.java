package com.xauusdpro99.monitoring;

import org.junit.Test;
import java.util.ArrayList;
import static org.junit.Assert.*;

public class LiveLatencyAuditTest {
    @Test public void noLiveNoSampleAndRejectInvalidTime(){
        ArrayList<String> logs=new ArrayList<>();
        LiveLatencyAudit audit=new LiveLatencyAudit(logs::add);
        assertNull(audit.analysis(false,7,100,12,100,200,"OHLC_EVAL",1));
        assertNull(audit.analysis(true,7,0,12,100,200,"OHLC_EVAL",1));
        assertNull(audit.analysis(true,7,101,12,200,100,"OHLC_EVAL",1));
        assertNull(audit.analysis(true,7,101,12,102,101+LiveLatencyAudit.MAX_QUOTE_NS+1,"OHLC_EVAL",1));
        assertEquals(-1L,audit.requestVoice(null,200,"M5"));
        assertTrue(logs.isEmpty());
        assertTrue(audit.summary(200).contains("n=0 (belum ada sampel)"));
    }
    @Test public void exactStageCorrelationAndFirstCallbackOnly(){
        ArrayList<String> logs=new ArrayList<>();
        LiveLatencyAudit audit=new LiveLatencyAudit(logs::add);
        LiveLatencyAudit.Analysis a=audit.analysis(true,7,1_000_000L,12,500_000L,11_000_000L,"OHLC_EVAL",2);
        assertNotNull(a);
        audit.popup(a,13_000_000L,true);
        long x=audit.requestVoice(a,15_000_000L,"M5");
        assertTrue(x>0);
        audit.voiceStarted(x,31_000_000L,29_000_000L,7);
        audit.voiceStarted(x,33_000_000L,29_000_000L,7);
        assertEquals(4,logs.size());
        String line=logs.get(3);
        assertTrue(line.contains("request_to_start_ns=16000000"));
        assertTrue(line.contains("request_to_tts_ns=14000000"));
        assertTrue(line.contains("tts_to_start_ns=2000000"));
        assertTrue(line.contains("confirm_to_start_ns=20000000"));
        assertTrue(line.contains("receipt_to_start_ns=30000000"));
        assertTrue(audit.summary(33_000_000L).contains("Receipt → callback TTS: n=1, p95=30.00 ms"));
    }
    @Test public void missingAndWrongEpochNotZeroOrCrossAttributed(){
        ArrayList<String> logs=new ArrayList<>();
        LiveLatencyAudit audit=new LiveLatencyAudit(logs::add);
        LiveLatencyAudit.Analysis a=audit.analysis(true,7,1,12,2,3,"LIVE_ZONE",1);
        long x=audit.requestVoice(a,4,"M1"), y=audit.requestVoice(a,5,"M5");
        audit.voiceStarted(x,3,2,7); // invalid callback ordering
        audit.voiceStarted(y,6,5,8); // epoch changed
        audit.expire(4+LiveLatencyAudit.MAX_CALLBACK_NS+1);
        assertTrue(logs.stream().anyMatch(l->l.contains("NO_CALLBACK_WITHIN_60S")));
        assertTrue(logs.stream().anyMatch(l->l.contains("EPOCH_CHANGED_AT_CALLBACK")));
        assertFalse(logs.stream().anyMatch(l->l.contains("receipt_to_start_ns=")));
        audit.voiceStarted(x,8,7,7); // no late or duplicate accounting after expiration
        assertTrue(audit.summary(4+LiveLatencyAudit.MAX_CALLBACK_NS+1).contains("tidak terverifikasi: 2"));
    }
    @Test public void m1PreviewAndConfirmedRemainSeparate(){
        ArrayList<String> logs=new ArrayList<>();
        LiveLatencyAudit audit=new LiveLatencyAudit(logs::add);
        LiveLatencyAudit.Analysis preview=audit.analysis(true,9,1_000_000L,10,1_500_000L,2_000_000L,"M1_PREVIEW",1);
        LiveLatencyAudit.Analysis confirmed=audit.analysis(true,9,5_000_000L,11,5_500_000L,7_000_000L,"M1_CONFIRMED",1);
        long p=audit.requestVoice(preview,2_000_000L,"M1_PREVIEW");
        long c=audit.requestVoice(confirmed,7_000_000L,"M1_CONFIRMED");
        audit.voiceStarted(c,10_000_000L,8_000_000L,9);
        String summary=audit.summary(10_000_000L);
        String[] sections=summary.split("M1_PREVIEW • event=");
        assertEquals(2,sections.length);
        String[] m1=sections[1].split("M1_CONFIRMED • event=");
        assertEquals(2,m1.length);
        assertTrue(m1[0].contains("Callback belum ada: 1"));
        assertTrue(m1[0].contains("Receipt → callback TTS: n=0"));
        assertTrue(m1[1].contains("Callback belum ada: 0"));
        assertTrue(m1[1].contains("Receipt → callback TTS: n=1, p95=5.00 ms"));
        audit.voiceStarted(p,11_000_000L,9_000_000L,9);
        assertTrue(logs.stream().anyMatch(l->l.contains("lane=M1_PREVIEW")&&l.contains("receipt_to_start_ns=10000000")));
    }
    @Test public void boundedPendingDoesNotFabricateCallbacks(){
        ArrayList<String> logs=new ArrayList<>();
        LiveLatencyAudit audit=new LiveLatencyAudit(logs::add);
        LiveLatencyAudit.Analysis a=audit.analysis(true,9,1,2,2,3,"FAST_FORECAST",1);
        for(int i=0;i<LiveLatencyAudit.LIMIT+1;i++)assertTrue(audit.requestVoice(a,4,"M15")>0);
        assertTrue(logs.stream().anyMatch(l->l.contains("CAPACITY_NO_CALLBACK")));
        assertFalse(logs.stream().anyMatch(l->l.contains("receipt_to_start_ns=")));
        assertTrue(audit.summary(4).contains("Callback belum ada: 256 • tidak terverifikasi: 1"));
    }
}
