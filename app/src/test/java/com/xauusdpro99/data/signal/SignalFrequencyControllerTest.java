package com.xauusdpro99.data.signal;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class SignalFrequencyControllerTest {
    private SignalScoringEngine.Result result(SignalScoringEngine.Direction d, int score,
            SignalScoringEngine.Status status, String key, long time) {
        return new SignalScoringEngine.Result(d,score,SignalScoringEngine.Quality.EARLY_LOWER_QUALITY,
                status,new ArrayList<>(),new ArrayList<>(),new ArrayList<>(),new ArrayList<>(),
                "Bullish Engulfing",key,2000,1998,2005,2.5,.2,time);
    }

    @Test public void scoreBelow57NeverPublished() {
        SignalFrequencyController c=new SignalFrequencyController();
        SignalFrequencyController.Decision d=c.process(Collections.singletonList(
                result(SignalScoringEngine.Direction.BUY,56,SignalScoringEngine.Status.NO_TRADE,
                        "BUY|M1|Bullish Engulfing|1800000000000",1800000000000L)),1800000000000L).get(0);
        assertFalse(d.published);
        assertTrue(d.reason.contains("di bawah 57"));
    }

    @Test public void samePatternAcrossTimeframesIsDeduplicated() {
        SignalFrequencyController c=new SignalFrequencyController();
        long t=1800000000000L;
        c.process(Collections.singletonList(result(SignalScoringEngine.Direction.BUY,80,
                SignalScoringEngine.Status.BUY,"BUY|M1|Bullish Engulfing|"+t,t)),t);
        SignalFrequencyController.Decision second=c.process(Collections.singletonList(
                result(SignalScoringEngine.Direction.BUY,80,SignalScoringEngine.Status.BUY,
                        "BUY|M5|Bullish Engulfing|"+(t+60000),t+60000)),t+60000).get(0);
        assertFalse(second.published);
        assertTrue(second.reason.contains("Deduplikasi"));
    }

    @Test public void cooldownBlocksRepeatedDirection() {
        SignalFrequencyController c=new SignalFrequencyController();
        long t=1800000000000L;
        c.process(Collections.singletonList(result(SignalScoringEngine.Direction.BUY,80,
                SignalScoringEngine.Status.BUY,"BUY|M1|Hammer|"+t,t)),t);
        long later=t+6L*60L*60L*1000L;
        SignalFrequencyController.Decision second=c.process(Collections.singletonList(
                result(SignalScoringEngine.Direction.BUY,80,SignalScoringEngine.Status.BUY,
                        "BUY|M3|Shooting Star|"+later,later)),later).get(0);
        assertTrue(second.published);
        long shortly=later+5L*60L*1000L;
        SignalFrequencyController.Decision third=c.process(Collections.singletonList(
                result(SignalScoringEngine.Direction.BUY,80,SignalScoringEngine.Status.BUY,
                        "BUY|M2|Piercing Line|"+shortly,shortly)),shortly).get(0);
        assertFalse(third.published);
        assertTrue(third.reason.contains("Cooldown"));
    }

    @Test public void waitCannotBeUpgradedToEntry() {
        SignalFrequencyController c=new SignalFrequencyController();
        long t=1800000000000L;
        SignalFrequencyController.Decision d=c.process(Collections.singletonList(
                result(SignalScoringEngine.Direction.SELL,75,SignalScoringEngine.Status.WAIT,
                        "SELL|M1|Bearish Engulfing|"+t,t)),t).get(0);
        assertFalse(d.published);
    }
    @Test public void distinctPublishedSetupsOfSamePatternAreCounted() {
        for(SignalScoringEngine.Direction dir:SignalScoringEngine.Direction.values()){
            SignalFrequencyController c=new SignalFrequencyController();
            long t=1800000000000L;
            SignalScoringEngine.Status status=dir==SignalScoringEngine.Direction.BUY
                    ?SignalScoringEngine.Status.BUY:SignalScoringEngine.Status.SELL;
            for(int i=0;i<3;i++){
                long now=t+i*SignalFrequencyController.COOLDOWN_MS;
                SignalScoringEngine.Result r=result(dir,80,status,dir+"|M5|Hammer|"+now,now);
                assertTrue(c.process(Collections.singletonList(r),now).get(0).published);
                assertFalse(c.process(Collections.singletonList(r),now).get(0).published);
            }
            assertTrue(c.report(t+2*SignalFrequencyController.COOLDOWN_MS).contains("Keputusan publikasi: 3 |"));
        }
    }

    @Test public void auditEvictionAlsoReleasesCandidateIdentity() throws Exception {
        SignalFrequencyController c=new SignalFrequencyController();
        long t=1800000000000L;
        for(int i=0;i<SignalFrequencyController.MAX_AUDIT_RECORDS+1;i++){
            long now=t+i*60000L;
            c.process(Collections.singletonList(result(SignalScoringEngine.Direction.BUY,56,
                SignalScoringEngine.Status.NO_TRADE,"BUY|M5|Hammer|"+now,now)),now);
        }
        java.lang.reflect.Field field=SignalFrequencyController.class.getDeclaredField("auditedCandidateStates");
        field.setAccessible(true);
        assertEquals(SignalFrequencyController.MAX_AUDIT_RECORDS,((Set<?>)field.get(c)).size());
        assertTrue(c.report(t).contains("Kandidat ditolak: "+SignalFrequencyController.MAX_AUDIT_RECORDS));
        assertTrue(c.report(t).contains("terbuang: 1;"));
    }
    @Test public void cooldownExactBoundaryAndClockRollback() {
        for(SignalScoringEngine.Direction dir:SignalScoringEngine.Direction.values()){
            SignalFrequencyController c=new SignalFrequencyController();
            long t=1800000000000L;
            SignalScoringEngine.Status status=dir==SignalScoringEngine.Direction.BUY
                    ?SignalScoringEngine.Status.BUY:SignalScoringEngine.Status.SELL;
            assertTrue(c.process(Collections.singletonList(result(dir,80,status,dir+"|M5|Hammer|"+t,t)),t).get(0).published);
            for(long now:new long[]{t-1,t+SignalFrequencyController.COOLDOWN_MS-1,t+SignalFrequencyController.COOLDOWN_MS}){
                SignalFrequencyController.Decision decision=c.process(Collections.singletonList(result(dir,80,status,dir+"|M5|Other|"+now,now)),now).get(0);
                assertEquals(now==t+SignalFrequencyController.COOLDOWN_MS,decision.published);
            }
        }
    }

    @Test public void invalidPatternTimestampCannotPublishOrConsumeCooldown() {
        long t=1800000000000L;
        SignalFrequencyController c=new SignalFrequencyController();
        for(String stamp:new String[]{"bad","0","-1",Long.toString(t+1)}){
            SignalFrequencyController.Decision decision=c.process(Collections.singletonList(result(SignalScoringEngine.Direction.BUY,80,SignalScoringEngine.Status.BUY,"BUY|M5|Hammer|"+stamp,t)),t).get(0);
            assertFalse(decision.published);
            assertTrue(decision.reason.contains("Timestamp"));
        }
        assertTrue(c.process(Collections.singletonList(result(SignalScoringEngine.Direction.BUY,80,SignalScoringEngine.Status.BUY,"BUY|M5|Hammer|"+t,t)),t).get(0).published);
    }
    @Test public void dedupExactBoundaryIndependentOfCooldown() {
        long t=1800000000000L;
        for(SignalScoringEngine.Direction dir:SignalScoringEngine.Direction.values()){
            SignalScoringEngine.Status status=dir==SignalScoringEngine.Direction.BUY
                    ?SignalScoringEngine.Status.BUY:SignalScoringEngine.Status.SELL;
            for(long delta:new long[]{-300001,-300000,-299999,299999,300000,300001}){
                SignalFrequencyController c=new SignalFrequencyController();
                assertTrue(c.process(Collections.singletonList(result(dir,80,status,dir+"|M1|Hammer|"+t,t)),t).get(0).published);
                long now=t+SignalFrequencyController.COOLDOWN_MS;
                SignalFrequencyController.Decision next=c.process(Collections.singletonList(
                    result(dir,80,status,dir+"|M5|Hammer|"+(t+delta),now)),now).get(0);
                assertEquals("delta="+delta,Math.abs(delta)>SignalFrequencyController.DEDUP_WINDOW_MS,next.published);
                if(!next.published) assertTrue(next.reason.contains("Deduplikasi"));
            }
        }
    }
    @Test public void invalidatedCandidateNeverPublishesOrConsumesCooldown() {
        long t=1800000000000L;
        for(SignalScoringEngine.Direction dir:SignalScoringEngine.Direction.values()){
            SignalFrequencyController c=new SignalFrequencyController();
            SignalScoringEngine.Status status=dir==SignalScoringEngine.Direction.BUY
                    ?SignalScoringEngine.Status.BUY:SignalScoringEngine.Status.SELL;
            String key=dir+"|M5|Hammer|"+t;
            for(String reason:new String[]{"INVALIDATED","Pola kosong atau INVALIDATED","invalidated"}){
                SignalScoringEngine.Result invalid=new SignalScoringEngine.Result(dir,90,
                    SignalScoringEngine.Quality.HIGH_QUALITY,status,new ArrayList<>(),new ArrayList<>(),
                    new ArrayList<>(),Collections.singletonList(reason),"Hammer",key,2000,1998,2005,2.5,.2,t);
                SignalFrequencyController.Decision decision=c.process(Collections.singletonList(invalid),t).get(0);
                assertFalse(decision.published);
                assertTrue(decision.reason.contains("terinvalidasi"));
            }
            assertTrue(c.process(Collections.singletonList(result(dir,90,status,key,t)),t).get(0).published);
        }
    }
    @Test public void contradictoryDirectionCannotPublishOrConsumeCooldown() {
        long t=1800000000000L;
        for(SignalScoringEngine.Direction dir:SignalScoringEngine.Direction.values()){
            SignalFrequencyController c=new SignalFrequencyController();
            boolean buy=dir==SignalScoringEngine.Direction.BUY;
            SignalScoringEngine.Status correct=buy?SignalScoringEngine.Status.BUY:SignalScoringEngine.Status.SELL;
            SignalScoringEngine.Status wrong=buy?SignalScoringEngine.Status.SELL:SignalScoringEngine.Status.BUY;
            String key=dir+"|M5|Hammer|"+t;
            assertFalse(c.process(Collections.singletonList(result(dir,90,wrong,key,t)),t).get(0).published);
            assertFalse(c.process(Collections.singletonList(result(dir,90,correct,(buy?"SELL":"BUY")+"|M5|Hammer|"+t,t)),t).get(0).published);
            assertTrue(c.process(Collections.singletonList(result(dir,90,correct,key,t)),t).get(0).published);
        }
    }

    @Test public void reportCountsBothDirectionsAndWibDayBoundary() {
        SignalFrequencyController c=new SignalFrequencyController();
        Calendar cal=Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"));
        cal.clear(); cal.set(2026,Calendar.DECEMBER,4,23,59,0);
        long t=cal.getTimeInMillis();
        assertTrue(c.process(Collections.singletonList(result(SignalScoringEngine.Direction.BUY,80,SignalScoringEngine.Status.BUY,"BUY|M5|Hammer|"+t,t)),t).get(0).published);
        long next=t+60000;
        assertTrue(c.process(Collections.singletonList(result(SignalScoringEngine.Direction.SELL,80,SignalScoringEngine.Status.SELL,"SELL|M5|Hammer|"+next,next)),next).get(0).published);
        String report=c.report(next);
        assertTrue(report.contains("Keputusan publikasi: 2 | BUY: 1 | SELL: 1"));
        assertTrue(report.contains("Rata-rata/hari aktif: 1.00 | Median/hari aktif: 1.00"));
        assertTrue(report.contains("Hari tanpa sinyal: belum dapat dihitung"));
        assertTrue(report.contains("Sinyal per timeframe (catatan tersimpan): {M5=2}"));
        assertTrue(report.contains("terbuang: 0;"));
    }
    @Test public void reportUsesPublicationDecisionTimeAcrossWibMidnight() {
        Calendar cal=Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"));
        cal.clear(); cal.set(2026,Calendar.DECEMBER,4,23,59,0);
        long t=cal.getTimeInMillis(), next=t+60000;
        SignalFrequencyController c=new SignalFrequencyController();
        assertTrue(c.process(Collections.singletonList(result(SignalScoringEngine.Direction.BUY,80,SignalScoringEngine.Status.BUY,"BUY|M5|Hammer|"+t,t)),t).get(0).published);
        assertTrue(c.process(Collections.singletonList(result(SignalScoringEngine.Direction.SELL,80,SignalScoringEngine.Status.SELL,"SELL|M5|Hammer|"+t,t)),next).get(0).published);
        assertTrue(c.report(next).contains("Rata-rata/hari aktif: 1.00 | Median/hari aktif: 1.00"));
    }
    @Test public void reportDisclosesInstanceScopeAndDoesNotClaimDelivery() {
        long t=1800000000000L;
        SignalFrequencyController c=new SignalFrequencyController();
        assertTrue(c.process(Collections.singletonList(result(SignalScoringEngine.Direction.BUY,80,SignalScoringEngine.Status.BUY,"BUY|M5|Hammer|"+t,t)),t).get(0).published);
        assertTrue(c.report(t).contains("Keputusan publikasi: 1"));
        assertTrue(c.report(t).contains("bukan bukti notifikasi terkirim atau transaksi"));
        assertTrue(new SignalFrequencyController().report(t).contains("Keputusan publikasi: 0"));
    }
}
