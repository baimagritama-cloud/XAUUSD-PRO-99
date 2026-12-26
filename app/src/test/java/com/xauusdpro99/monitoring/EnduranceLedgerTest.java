package com.xauusdpro99.monitoring;

import org.junit.Test;
import static org.junit.Assert.*;

public class EnduranceLedgerTest {
    @Test public void noFabricatedCoverageOnStartAndStop(){
        EnduranceLedger l=EnduranceLedger.begin(1000,100000,1,10);
        assertTrue(l.active(1000,1,10));
        l.heartbeat(31000,1,10,20,false,90,false,10000,2000,false);
        assertEquals(0,l.covered);assertEquals(1,l.heartbeats);
        l.heartbeat(61000,1,10,20,true,89,false,12000,3000,true);
        assertEquals(30000,l.covered);assertEquals(1,l.liveSamples);
        l.serviceStopped(80000,1,10,20);
        assertEquals(30000,l.covered);assertEquals(1,l.interruptions);
        l.stop(90000,1,10);assertEquals(EnduranceLedger.STOPPED,l.status);
        assertEquals(89000,l.elapsed(100000));
    }
    @Test public void observedGapsAndServiceRestartsAreNotCrashes(){
        EnduranceLedger l=EnduranceLedger.begin(1000,100000,1,10);
        l.heartbeat(31000,1,10,20,false,-1,false,-1,-1,false);
        l.heartbeat(150000,1,10,20,false,-1,false,-1,-1,false);
        assertEquals(0,l.covered);assertEquals(1,l.gaps);
        l=EnduranceLedger.decode(l.encode());
        l.heartbeat(180000,1,11,21,false,-1,false,-1,-1,false);
        assertEquals(1,l.interruptions);assertEquals(0,l.covered);assertEquals(0,l.crashCount);
        l.heartbeat(210000,1,11,21,false,-1,false,-1,-1,false);
        assertEquals(30000,l.covered);
        l.osExit(200000,1);l.osExit(200000,1);l.osExit(210000,2);
        assertEquals(1,l.crashCount);assertEquals(1,l.anrCount);
    }
    @Test public void actualTwentyFourHoursAndFinalInterval(){
        EnduranceLedger l=EnduranceLedger.begin(1000,100000,1,10);
        for(long t=1000;t<1000+EnduranceLedger.WINDOW_MS;t+=30000)
            l.heartbeat(t,1,10,20,false,80,false,10000,2000,false);
        assertEquals(EnduranceLedger.RUNNING,l.status);
        l.heartbeat(1000+EnduranceLedger.WINDOW_MS+1000,1,10,20,false,70,false,10000,2000,false);
        assertEquals(EnduranceLedger.ELAPSED,l.status);assertEquals(EnduranceLedger.WINDOW_MS,l.elapsed(Long.MAX_VALUE));
        assertEquals(EnduranceLedger.WINDOW_MS,l.covered);
    }
    @Test public void rebootOrUnknownBootProcessChangeCannotClaimCompletion(){
        EnduranceLedger l=EnduranceLedger.begin(1000,100000,1,10);
        assertFalse(l.active(EnduranceLedger.WINDOW_MS+1000,2,11));assertEquals(EnduranceLedger.INTERRUPTED,l.status);
        l=EnduranceLedger.begin(1000,100000,-1,10);
        assertFalse(l.active(100000,-1,11));assertEquals(EnduranceLedger.INTERRUPTED,l.status);
    }
    @Test public void boundedRoundTripCountersAndVettedVoice(){
        EnduranceLedger l=EnduranceLedger.begin(1000,100000,1,10);
        l.analysis(0,900,800_000_000L,2000);
        l.analysis(0,1100,501_000_000L,2000);
        l.analysis(1,1300,499_000_000L,2000);
        l.voice(0,900,2000,12_000_000);l.voice(0,1100,2000,1_000_000_000L);
        l.voice(1,1100,2000,-1);l.fault(true);l.trim(15);
        l.heartbeat(31000,1,10,20,true,90,true,1000,2000,true);
        String saved=l.encode();assertTrue(saved.length()<2000);
        EnduranceLedger restored=EnduranceLedger.decode(saved);assertEquals(saved,restored.encode());
        assertEquals(1,restored.analysisCount[0]);assertEquals(1,restored.slow[0]);assertEquals(0,restored.slow[1]);
        assertEquals(1,restored.voiceCount[0]);assertEquals(1000,restored.voiceMaxMs[0]);assertEquals(1,restored.voiceMissing[1]);
        assertEquals(1,restored.memoryFaults);assertEquals(1,restored.trimEvents);
        assertEquals(1,restored.ramSamples);assertEquals(1,restored.chargingSamples);
        assertEquals(EnduranceLedger.IDLE,EnduranceLedger.decode("broken").status);
    }
    @Test public void liveLatencyObserverSeesOnlyAcceptedCallbacksAndMissingAsUnknown(){
        final java.util.List<Long> seen=new java.util.ArrayList<>();
        LiveLatencyAudit a=new LiveLatencyAudit(null,(lane,request,latency)->seen.add(latency));
        long ns=1_000_000_000L;
        LiveLatencyAudit.Analysis x=a.analysis(true,10,ns,1000,ns,ns+100,"LIVE_ZONE",1);
        long id=a.requestVoice(x,ns+200,"label");
        a.voiceStarted(id,ns+500,ns+250,10);
        a.voiceStarted(id,ns+550,ns+250,10);
        long id2=a.requestVoice(x,ns+600,"label");
        a.voiceStarted(id2,ns+650,ns+620,11);
        assertEquals(java.util.Arrays.asList(500L,-1L),seen);
    }
}
