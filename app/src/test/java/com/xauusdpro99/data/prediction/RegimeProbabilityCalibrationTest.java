package com.xauusdpro99.data.prediction;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.prediction.MarketRegimeEngine.Regime.*;

public class RegimeProbabilityCalibrationTest {
    private static final long NOW=500_000L;
    private RegimeProbabilityCalibration.Builder builder(long gap){
        return new RegimeProbabilityCalibration.Builder(NOW,gap);
    }
    private void row(RegimeProbabilityCalibration.Builder b,String scope,
            MarketRegimeEngine.Regime regime,int i,String pred,String actual,double p){
        long issue=1000L+i*1000L, end=issue+100L;
        b.add(scope,regime,end,issue,end,end+10L,pred,actual,p);
    }

    @Test public void calibrationHeldOutPairedBrierCoverageAndReliability(){
        RegimeProbabilityCalibration.Builder b=builder(0);
        for(int i=0;i<100;i++)row(b,"M15 MODEL V1",TREND_UP,i,"BULLISH",
            i%2==0?"BULLISH":"BEARISH",.8);
        RegimeProbabilityCalibration.ScopeResult s=b.evaluate().get("M15 MODEL V1");
        assertEquals(60,s.trainRows);assertEquals(60,s.trainProbabilities);
        assertEquals(40,s.overall.eligible);assertEquals(40,s.overall.paired);
        assertEquals(20,s.overall.directionalHits);assertEquals(40,s.overall.regimeFit);
        assertEquals(.34,s.overall.rawBrierPaired,1e-9);
        assertEquals(.25,s.overall.calibratedBrierPaired,1e-9);
        assertEquals(.3,s.overall.rawEcePaired,1e-9);
        assertEquals(0,s.overall.calibratedEcePaired,1e-9);
        assertEquals(40,s.overall.rawBins.get(4).n);
        assertEquals(40,s.overall.calibratedBins.get(2).n);
        assertEquals(.5,s.overall.calibratedBins.get(2).meanProbability,1e-9);
        assertEquals(40,s.byRegime.get(TREND_UP).paired);
    }
    @Test public void lateSettlementEmbargoAndSameInstantCannotLeak(){
        RegimeProbabilityCalibration.Builder b=builder(1000L);
        for(int i=0;i<100;i++){
            long issue=1000L+i*1000L;
            long end=issue+100L;
            // Training label i=58 arrives at test issuance, even though closed before.
            long received=i==58?61000L:end+10L;
            b.add("H4 V1",TREND_DOWN,end,issue,end,received,"BEARISH","BEARISH",.7);
        }
        RegimeProbabilityCalibration.ScopeResult s=b.evaluate().get("H4 V1");
        assertEquals(61000L,s.firstTestIssue);
        assertEquals(2,s.purgedRows);assertEquals(58,s.trainRows);
        assertEquals(40,s.overall.paired);

        RegimeProbabilityCalibration.Builder tied=builder(0);
        for(int i=0;i<10;i++){
            long issue=i>=5&&i<=6?6000L:1000L+i*1000L;
            long end=issue+100L+i;
            tied.add("SCOPE",SIDEWAYS,end,issue,end,end,"BULLISH","BULLISH",.6);
        }
        RegimeProbabilityCalibration.ScopeResult t=tied.evaluate().get("SCOPE");
        assertEquals(6000L,t.firstTestIssue);
        assertEquals(5,t.overall.eligible);assertEquals(5,t.trainRows);
    }
    @Test public void holdoutNeverRetrainsFromOwnOutcome(){
        RegimeProbabilityCalibration.Builder a=builder(0),b=builder(0);
        for(int i=0;i<100;i++){
            String train=i%3==0?"BEARISH":"BULLISH";
            row(a,"M3",TRANSITION,i,"BULLISH",i<60?train:"BEARISH",.8);
            row(b,"M3",TRANSITION,i,"BULLISH",i<60?train:"BULLISH",.8);
        }
        RegimeProbabilityCalibration.Metrics x=a.evaluate().get("M3").overall,y=b.evaluate().get("M3").overall;
        assertEquals(x.paired,y.paired);assertEquals(40,x.paired);
        double px=Double.NaN,py=Double.NaN;
        for(RegimeProbabilityCalibration.Reliability r:x.calibratedBins)if(r.n>0)px=r.meanProbability;
        for(RegimeProbabilityCalibration.Reliability r:y.calibratedBins)if(r.n>0)py=r.meanProbability;
        assertEquals(px,py,0);
        assertTrue(x.calibratedBrierPaired>y.calibratedBrierPaired);
    }
    @Test public void duplicateInvalidPendingAndMissingProbDoNotCountAsWrong(){
        RegimeProbabilityCalibration.Builder b=builder(0);
        row(b,"M2",SIDEWAYS,0,"BULLISH","BULLISH",.7);
        row(b,"M2",SIDEWAYS,0,"BEARISH","BEARISH",.7); // duplicate excluded both
        b.add("M2",SIDEWAYS,2000,1900,2100,1000,"BULLISH","BEARISH",.7); // before close
        b.add("M2",SIDEWAYS,2000,1900,2100,NOW+1,"BULLISH","BEARISH",.7); // future
        row(b,"M2",SIDEWAYS,1,"BULLISH","UNKNOWN",.7);
        row(b,"M2",SIDEWAYS,2,"BULLISH","BULLISH",Double.NaN);
        RegimeProbabilityCalibration.ScopeResult r=b.evaluate().get("M2");
        assertEquals(5,r.excluded);assertEquals(1,r.overall.eligible);
        assertEquals(1,r.overall.directionalHits);
        assertEquals(1,r.overall.missingRaw);
        assertEquals(0,r.overall.paired);assertTrue(Double.isNaN(r.overall.calibratedBrierPaired));
    }
    @Test public void neutralMixedAndCoverageAreDistinct(){
        RegimeProbabilityCalibration.Builder b=builder(0);
        for(int i=0;i<100;i++){
            String p=i%4==0?"MIXED":i%4==1?"SIDEWAYS":"BULLISH";
            String a=i%4==1?"DOJI":"BEARISH";
            row(b,"D1 HOURLY LEAD 1",SIDEWAYS,i,p,a,.6);
        }
        RegimeProbabilityCalibration.Metrics s=b.evaluate().get("D1 HOURLY LEAD 1").overall;
        assertEquals(40,s.eligible);assertEquals(10,s.abstained);
        assertEquals(20,s.directional);assertEquals(0,s.directionalHits);
        assertEquals(10,s.neutral);assertEquals(10,s.neutralHits);
        assertEquals(30,s.rawCount);assertEquals(20,s.paired); // neutral train n=15, sparse
    }
    @Test public void fallbacksDoNotBorrowDifferentModelTimeframeOrClass(){
        RegimeProbabilityCalibration.Builder b=builder(0);
        for(int i=0;i<100;i++){
            MarketRegimeEngine.Regime regime=i<60?TREND_UP:EXTREME_VOLATILITY;
            row(b,"M15 A",regime,i,"BULLISH","BULLISH",i<60?.7:.9);
            row(b,"H12 B",regime,i,"BULLISH","BULLISH",i<60?Double.NaN:.9);
            row(b,"M15 C",regime,i,i<60?"BEARISH":"BULLISH","BULLISH",.9);
        }
        Map<String,RegimeProbabilityCalibration.ScopeResult> r=b.evaluate();
        assertEquals(40,r.get("M15 A").overall.classFallback);
        assertEquals(0,r.get("M15 A").overall.regimeFit);
        assertEquals(60,r.get("M15 A").overall.minFitN);
        assertEquals(0,r.get("H12 B").overall.paired);
        assertEquals(0,r.get("M15 C").overall.paired);
        assertEquals(40,r.get("H12 B").overall.rawCount);
        assertTrue(Double.isNaN(r.get("H12 B").overall.calibratedEcePaired));
    }
    @Test public void missingRegimeCanOnlyUseLabelledPoolFallback(){
        RegimeProbabilityCalibration.Builder b=builder(0);
        for(int i=0;i<100;i++)row(b,"M30",i<60?TREND_UP:UNAVAILABLE,i,"BULLISH","BULLISH",1d);
        RegimeProbabilityCalibration.Metrics s=b.evaluate().get("M30").overall;
        assertEquals(40,s.binFallback);assertEquals(40,s.rawBins.get(4).n);
        assertTrue(s.calibratedBins.get(4).meanProbability<1d);
    }
    @Test public void scopesCanBeDeclaredWithNoSamples(){
        RegimeProbabilityCalibration.Builder b=builder(0);
        for(String tf:Arrays.asList("M1","M2","M3","M5","M15","M30","H1","H4","H8","H12","D1","W1","D1 HOURLY"))
            b.register(tf);
        assertEquals(13,b.evaluate().size());
        for(RegimeProbabilityCalibration.ScopeResult s:b.evaluate().values()){
            assertEquals(0,s.overall.eligible);assertTrue(Double.isNaN(s.overall.rawBrierAll));
        }
        assertTrue(b.report("AUDIT").contains("DATA UJI PROB BELUM CUKUP"));
    }
}

