package com.xauusdpro99.data.prediction;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ForecastAccuracyDriftTest {
    private static final long STEP=60_000L, BASE=1_800_000_000_000L;
    private static void row(ForecastAccuracyDrift.Builder b,String key,int i,String result,long settlement){
        long open=BASE+i*STEP;
        b.add(key,open,open+10,open+STEP,settlement,"BULLISH",result);
    }
    @Test public void severeDeteriorationAcrossComparableProspectiveBlocks(){
        ForecastAccuracyDrift.Builder b=new ForecastAccuracyDrift.Builder(BASE+100*STEP);
        for(int i=0;i<60;i++)row(b,"NEXT_CLOSE M5 [RULE]",i,i<30?"BULLISH":"BEARISH",BASE+(i+1)*STEP);
        String report=b.report("Audit");
        assertTrue(report,report.contains("lama 100.0% (30/30) → baru 0.0% (0/30)"));
        assertTrue(report,report.contains("PERINGATAN PENURUNAN"));
        assertTrue(ForecastAccuracyDrift.warningLines(report).contains("NEXT_CLOSE M5"));
    }
    @Test public void noCrossModelHorizonOrDirectionMixing(){
        ForecastAccuracyDrift.Builder b=new ForecastAccuracyDrift.Builder(BASE+100*STEP);
        for(int i=0;i<30;i++){
            row(b,"NEXT_CLOSE M5 [OLD]",i,"BULLISH",BASE+(i+1)*STEP);
            row(b,"CHART_END M5 [OLD]",i+30,"BEARISH",BASE+(i+31)*STEP);
            row(b,"NEXT_CLOSE M5 [NEW]",i+30,"BEARISH",BASE+(i+31)*STEP);
            long target=BASE+i*STEP;
            b.add("NEXT_CLOSE M5 [OLD]",target,target+1,target+STEP,target+STEP,"BEARISH","BULLISH");
        }
        String report=b.report("Audit");
        assertTrue(report,report.contains("Kohort cukup=0, belum cukup=4"));
        assertFalse(report,report.contains("PERINGATAN PENURUNAN"));
    }
    @Test public void lateSettlementCannotEnterEarlierBaseline(){
        ForecastAccuracyDrift.Builder b=new ForecastAccuracyDrift.Builder(BASE+100*STEP);
        for(int i=0;i<60;i++)row(b,"NEXT_CLOSE M5",i,i<30?"BULLISH":"BEARISH",i<30?BASE+61*STEP:BASE+(i+1)*STEP);
        String report=b.report("Audit");
        assertTrue(report,report.contains("lama — (n=0) → baru 0.0% (0/30)"));
        assertTrue(report,report.contains("BELUM CUKUP SAMPEL"));
    }
    @Test public void futurePendingMissingDuplicateDoNotCountAsMisses(){
        ForecastAccuracyDrift.Builder b=new ForecastAccuracyDrift.Builder(BASE+100*STEP);
        row(b,"M1_CLOSE",0,"DOJI",BASE+STEP);
        row(b,"M1_CLOSE",1,"MISSING",BASE+2*STEP);
        row(b,"M1_CLOSE",2,"PENDING",0);
        row(b,"M1_CLOSE",3,"BULLISH",BASE+101*STEP);
        row(b,"M1_CLOSE",4,"BULLISH",BASE+5*STEP);
        row(b,"M1_CLOSE",4,"BEARISH",BASE+5*STEP);
        String report=b.report("Audit");
        assertTrue(report,report.contains("baru 0.0% (0/1)"));
        assertTrue(report,report.contains("tidak dapat dinilai=5 dari 6"));
    }
    @Test public void stableAndModerateDriftAreNotFalseWarnings(){
        ForecastAccuracyDrift.Builder b=new ForecastAccuracyDrift.Builder(BASE+100*STEP);
        for(int i=0;i<60;i++)row(b,"M15",i,(i<30?i<20:i<46)?"BULLISH":"BEARISH",BASE+(i+1)*STEP);
        String report=b.report("Audit");
        assertTrue(report,report.contains("INDIKASI PENURUNAN (belum kuat)"));
        assertFalse(report,report.contains("PERINGATAN PENURUNAN"));
    }
    @Test public void horizonsAreNotPooled(){
        assertNotEquals(ForecastAccuracyDrift.visualHorizon("CHART_END",BASE,BASE,BASE+STEP),
            ForecastAccuracyDrift.visualHorizon("CHART_END",BASE,BASE,BASE+5*STEP));
        assertNotEquals(ForecastAccuracyDrift.visualHorizon("M1_LATE",BASE,BASE+30_000,BASE+STEP),
            ForecastAccuracyDrift.visualHorizon("M1_LATE",BASE,BASE+55_000,BASE+STEP));
        long h=3_600_000L;
        assertNotEquals(ForecastAccuracyDrift.hourlyHorizon(10*h,9*h),ForecastAccuracyDrift.hourlyHorizon(10*h,8*h));
        assertNotEquals(ForecastAccuracyDrift.hourlyHorizon(10*h,9*h),ForecastAccuracyDrift.hourlyHorizon(11*h,10*h));
        assertNull(ForecastAccuracyDrift.hourlyHorizon(10*h+1,9*h));
    }
    @Test public void explainActualRecordedRuleVotesNotMissingAttribution(){
        String report=ForecastEvidenceReview.rules("BULLISH","RULE_V2_HORIZON",
            "OHLC 3 candle bullish; ema/ADX/DI bearish; H1/H4 bullish; H1 bullish, H4 bullish; model RULE_V2_HORIZON; Prob. 61% (n=32)",
            "Prob. 61% (n=32)");
        assertTrue(report,report.contains("searah: OHLC 3 candle"));
        assertTrue(report,report.contains("berlawanan: ema/ADX/DI (bearish)"));
        assertTrue(report,report.contains("Tidak ada vote arah yang tercatat: RSI/momentum"));
        assertTrue(report,report.contains("Prob. 61% (n=32)"));
        assertTrue(ForecastEvidenceReview.rules("BEARISH","CAL_V1_WALK_FORWARD","OHLC 3 candle bullish","Prob. —").contains("bukan atribusi penyebab model analog"));
    }
    @Test public void unknownAndHourlyDataHonest(){
        assertTrue(ForecastEvidenceReview.rules("MIXED",null,null,null).contains("tidak ada arah naik/turun"));
        assertTrue(ForecastEvidenceReview.m1("CONFLICT","Prob. —").contains("arah ditahan"));
        assertTrue(ForecastEvidenceReview.m1(null,null).contains("tidak tersimpan"));
        String h=ForecastEvidenceReview.hourly(.7,20,.65,.45,24,1,2);
        assertTrue(h,h.contains("65.0% (n=24)"));
        assertTrue(h,h.contains("Sampel uji <30"));
        assertTrue(ForecastEvidenceReview.hourly(Double.NaN,0,Double.NaN,Double.NaN,0,Double.NaN,Double.NaN).contains("— (n=0)"));
    }
}
