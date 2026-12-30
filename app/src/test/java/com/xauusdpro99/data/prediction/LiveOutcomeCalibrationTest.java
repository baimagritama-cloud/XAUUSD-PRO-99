package com.xauusdpro99.data.prediction;
import org.junit.Test;
import static org.junit.Assert.*;
public class LiveOutcomeCalibrationTest {
    private static void add(LiveOutcomeCalibration.Builder b,String k,int i,boolean hit){
        long s=1000L+i*1000L;b.add(k,s,s+10,s+100,s+110,"BULLISH",hit?"BULLISH":"BEARISH");
    }
    @Test public void singleFailureIsNotCalibrated(){
        LiveOutcomeCalibration.Builder b=new LiveOutcomeCalibration.Builder(999999);
        add(b,"M1",0,false);LiveOutcomeCalibration.Result r=b.evaluate().get("M1");
        assertEquals(1,r.n);assertEquals(0,r.hits);assertFalse(r.calibrated);assertTrue(r.label().contains("belum terkalibrasi"));
    }
    @Test public void stableHeldOutCalibrationCanBeBelowSixty(){
        LiveOutcomeCalibration.Builder b=new LiveOutcomeCalibration.Builder(999999);
        for(int i=0;i<60;i++)add(b,"M5/30",i,i%2==0);
        LiveOutcomeCalibration.Result r=b.evaluate().get("M5/30");
        assertEquals(36,r.trainN);assertEquals(24,r.testN);assertTrue(r.calibrated);assertFalse(r.proved60);assertEquals(.5,r.estimated,1e-9);
    }
    @Test public void strongHoldoutCanProveSixtyButNotGuarantee(){
        LiveOutcomeCalibration.Builder b=new LiveOutcomeCalibration.Builder(999999);
        for(int i=0;i<100;i++)add(b,"H1",i,i%10!=0);
        LiveOutcomeCalibration.Result r=b.evaluate().get("H1");
        assertTrue(r.calibrated);assertTrue(r.proved60);assertTrue(r.estimated<1);
    }
    @Test public void driftRejectsCalibration(){
        LiveOutcomeCalibration.Builder b=new LiveOutcomeCalibration.Builder(999999);
        for(int i=0;i<60;i++)add(b,"M15",i,i<36);
        assertFalse(b.evaluate().get("M15").calibrated);
    }
    @Test public void overlapsUnknownDuplicateAndFutureAreNotEvidence(){
        LiveOutcomeCalibration.Builder b=new LiveOutcomeCalibration.Builder(5000);
        b.add("M5/10",100,110,1000,1001,"BULLISH","BULLISH");
        b.add("M5/10",500,510,1500,1501,"BULLISH","BULLISH");
        b.add("M5/10",2000,2010,2100,2101,"BULLISH","BEARISH");
        b.add("M5/10",2000,2010,2100,2101,"BULLISH","BULLISH");
        b.add("M5/10",3000,3010,3100,3101,"BULLISH","MISSING");
        b.add("M5/10",4500,4510,5500,5501,"BULLISH","BULLISH");
        b.add("M5/10",3500,3510,3600,3601,"MIXED","BULLISH");
        b.add("M5/15",100,110,1000,1001,"BULLISH","BEARISH");
        LiveOutcomeCalibration.Result r=b.evaluate().get("M5/10");
        assertEquals(1,r.n);assertEquals(1,r.overlap);assertEquals(3,r.excluded);assertEquals(1,r.pending);assertEquals(1,r.abstained);
        assertEquals(0,b.evaluate().get("M5/15").hits);
    }
    @Test public void delayedSettlementsCannotTrainOnFutureInformation(){
        LiveOutcomeCalibration.Builder b=new LiveOutcomeCalibration.Builder(999999);
        for(int i=0;i<60;i++){long s=1000L+i*1000L;b.add("D1",s,s+10,s+100,i<36?900000:s+110,"BEARISH","BEARISH");}
        LiveOutcomeCalibration.Result r=b.evaluate().get("D1");assertEquals(36,r.purged);assertEquals(0,r.trainN);assertFalse(r.calibrated);
    }
}
