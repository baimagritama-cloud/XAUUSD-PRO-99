package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.xauusdpro99.data.candle.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class LocalHistoryResearchAuditTest {
    private static final long START=1767484800L,DAY=86400L,WEEK=604800L,NOW=(START+310*WEEK)*1000L;
    private LocalHistoryCandidate.Bar bar(long ts,double n){return new LocalHistoryCandidate.Bar(ts,new double[]{n,n+2,n-1,n+1,n+1,n+3,n,n+2});}
    @Test public void allTwelveCandidateTimeframesRemainStaleWithNumericWarmup(){
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            for(CandleTimeframe tf:CandleTimeframe.values()){
                if(tf==CandleTimeframe.W1)continue;
                List<LocalHistoryCandidate.Bar> bars=new ArrayList<>();
                if(tf==CandleTimeframe.D1){
                    for(int w=0;w<305;w++)for(int d=0;d<6;d++)bars.add(bar(START+w*WEEK+d*DAY,100+w*.02+d*.1));
                }else{
                    long sec=tf.durationMs/1000, start=(START/sec)*sec;
                    for(int i=0;i<300;i++)bars.add(bar(start+i*sec,100+i*.1));
                }
                LocalHistoryStaging.store(db,"EVTradeLabs-local",(int)(tf.durationMs/1000),bars);
            }
            String report=LocalHistoryResearchAudit.report(db,Collections.emptyMap(),NOW);
            assertTrue(report.contains("TOTAL\tcapped_excluding_unverified_w1\t3300\t"));
            assertTrue(report.contains("TOTAL\tcapped_including_nominal_w1\t3600\t"));
            for(CandleTimeframe tf:CandleTimeframe.values()){
                assertTrue(tf.name(),report.contains(tf.name()+"\ttrading_validity\tSTALE\t"));
                assertTrue(tf.name(),report.contains(tf.name()+"\tfinite_indicators\t17\t"));
                assertTrue(tf.name(),report.contains(tf.name()+"\tunavailable_indicators\t0\t"));
                assertTrue(tf.name(),report.contains(tf.name()+"\tmissing_to_300\t0\t"));
                assertTrue(tf.name(),report.contains(tf.name()+"\tcandidate_capacity_percent\t100.0\t"));
                assertTrue(tf.name(),report.contains(tf.name()+"\tproduction_eligible\tNO\t"));
            }
            assertTrue(report.contains("production_pivots\tWITHHELD\tNO_LIVE_D1"));
            assertTrue(report.contains("W1\tnominal_complete_weeks\t305\tCALENDAR_UNVERIFIED"));
            assertTrue(LocalHistoryReadback.read(db,"EVTradeLabs-local",604800,300).isEmpty());
        }
    }
    @Test public void exactUtcComparisonNeverApprovesDifferentFeedOrMissingOverlap(){
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            LocalHistoryStaging.store(db,"EVTradeLabs-local",60,Arrays.asList(bar(START,100),bar(START+60,100)));
            List<Candle> refs=Arrays.asList(
                new Candle("XAUUSD",CandleTimeframe.M1,START*1000L,100.5,102.5,99.5,101.5,0,0,false,"BiQuote OHLC SQLite",NOW),
                new Candle("XAUUSD",CandleTimeframe.M1,(START+60)*1000L,110,112,109,111,0,0,false,"BiQuote OHLC SQLite",NOW),
                new Candle("XAUUSD",CandleTimeframe.M1,(START+120)*1000L,100,102,99,101,0,0,false,"BiQuote OHLC SQLite",NOW));
            String report=LocalHistoryResearchAudit.report(db,Collections.singletonMap(CandleTimeframe.M1,refs),NOW);
            assertTrue(report.contains("M1_CROSS_FEED\texact_utc_overlap\t2\t"));
            assertTrue(report.contains("M1_CROSS_FEED\toutside_bid_ask_envelope_bars\t1\t"));
            assertTrue(report.contains("M1_CROSS_FEED\tmax_outside_envelope_delta\t9.0\t"));
            assertTrue(report.contains("M1_CROSS_FEED\toutside_envelope_percent\t50.0\t"));
            assertTrue(report.contains("M1_CROSS_FEED\topen_max_outside_delta\t9.0\t"));
            assertTrue(report.contains("M1_CROSS_FEED\topen_mean_outside_delta\t4.5\t"));
            assertTrue(report.contains("M1_CROSS_FEED\tworst_outside_open_utc_seconds\t"+(START+60)+"\t"));
            assertTrue(report.contains("D1_CROSS_FEED\tnative_overlap_percent\tNOT_AVAILABLE\t"));
            assertTrue(report.contains("M1_CROSS_FEED\tequivalence\tNOT_ESTABLISHED\t"));
            assertTrue(report.contains("D1_CROSS_FEED\tmax_outside_envelope_delta\tNOT_AVAILABLE\t"));
        }
    }
    @Test public void bridgeGapIsNominalAndMissingEvidenceIsNotZero(){
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            LocalHistoryStaging.store(db,"EVTradeLabs-local",60,Arrays.asList(bar(START,100),bar(START+60,100)));
            Candle ref=new Candle("XAUUSD",CandleTimeframe.M1,(START+300)*1000L,100,102,99,101,0,0,false,"BiQuote OHLC SQLite",NOW);
            String report=LocalHistoryResearchAudit.report(db,Collections.singletonMap(CandleTimeframe.M1,Collections.singletonList(ref)),NOW);
            assertTrue(report.contains("M1_CROSS_FEED\tnominal_bridge_missing_slots\t3\tNOMINAL_SLOTS_UNCLASSIFIED"));
            assertTrue(report.contains("M1_CROSS_FEED\tcandidate_internal_missing_slots\t0\t"));
            LocalHistoryStaging.store(db,"EVTradeLabs-local",60,Collections.singletonList(bar(START+240,100)));
            String withGap=LocalHistoryResearchAudit.report(db,Collections.singletonMap(CandleTimeframe.M1,Collections.singletonList(ref)),NOW);
            assertTrue(withGap.contains("M1_CROSS_FEED\tcandidate_internal_gap_intervals\t1\t"));
            assertTrue(withGap.contains("M1_CROSS_FEED\tcandidate_internal_missing_slots\t2\t"));
            assertTrue(withGap.contains("M1_CROSS_FEED\tcandidate_largest_gap_after_utc_seconds\t"+(START+60)+"\t"));
            assertTrue(withGap.contains("M1_CROSS_FEED\tnominal_bridge_missing_slots\t0\t"));
            assertTrue(withGap.contains("D1_CROSS_FEED\tcandidate_internal_missing_slots\tNOT_AVAILABLE\t"));
            try {
                LocalHistoryStaging.store(db,"EVTradeLabs-local",60,Arrays.asList(bar(START+360,100),bar(START+421,100)));
                fail("Invalid timestamp accepted");
            } catch(IllegalArgumentException expected) {}
            try {
                LocalHistoryStaging.store(db,"EVTradeLabs-local",60,Arrays.asList(bar(START+360,100),
                    new LocalHistoryCandidate.Bar(START+420,new double[]{100,99,98,101,101,103,99,102})));
                fail("Invalid geometry accepted");
            } catch(IllegalArgumentException expected) {}
            assertEquals(3,LocalHistoryReadback.read(db,"EVTradeLabs-local",60,300).size());
            LocalHistoryStaging.store(db,"EVTradeLabs-local",60,Collections.singletonList(bar(START+300,100)));
            List<LocalHistoryCandidate.Bar> closed=LocalHistoryReadback.readClosed(db,"EVTradeLabs-local",60,2,START+300);
            assertEquals(2,closed.size());
            assertEquals(START+60,closed.get(0).timestamp);
            assertEquals(START+240,closed.get(1).timestamp);
            assertTrue(LocalHistoryReadback.readClosed(db,"EVTradeLabs-local",60,2,START).isEmpty());
            assertTrue(report.contains("D1_CROSS_FEED\tnominal_bridge_missing_slots\tNOT_AVAILABLE\t"));
            assertTrue(report.contains("M1_CROSS_FEED\tequivalence\tNOT_ESTABLISHED\t"));
        }
    }
    @Test public void nominalWeeklyRefusesMissingOrExtraDaysAndOpenWeek(){
        List<LocalHistoryCandidate.Bar> daily=new ArrayList<>();
        for(int d=0;d<6;d++)daily.add(bar(START+d*DAY,100+d));
        assertEquals(1,LocalHistoryResearchAudit.nominalWeeks(daily,START+WEEK).size());
        assertTrue(LocalHistoryResearchAudit.nominalWeeks(daily,START+WEEK-1).isEmpty());
        daily.add(bar(START+6*DAY,110));
        assertTrue(LocalHistoryResearchAudit.nominalWeeks(daily,START+WEEK).isEmpty());
        StringBuilder extra=new StringBuilder();
        LocalHistoryResearchAudit.nominalWeekDiagnostics(daily,START+WEEK,extra);
        assertTrue(extra.toString().contains("groups_with_unexpected_days\t1\t"));
        daily.remove(6);daily.remove(2);
        StringBuilder missing=new StringBuilder();
        LocalHistoryResearchAudit.nominalWeekDiagnostics(daily,START+WEEK,missing);
        assertTrue(missing.toString().contains("groups_missing_expected_days\t1\t"));
        assertTrue(missing.toString().contains("missing_nominal_daily_slots\t1\t"));
        List<LocalHistoryCandidate.Bar> separated=new ArrayList<>(daily);
        for(int i=0;i<6;i++)separated.add(bar(START+2*WEEK+i*DAY,100+i));
        StringBuilder absent=new StringBuilder();
        LocalHistoryResearchAudit.nominalWeekDiagnostics(separated,START+3*WEEK,absent);
        assertTrue(absent.toString().contains("entirely_absent_internal_weeks\t1\t"));
        assertTrue(absent.toString().contains("missing_daily_slots_including_absent_weeks\t7\t"));
        StringBuilder empty=new StringBuilder();
        LocalHistoryResearchAudit.nominalWeekDiagnostics(Collections.emptyList(),START+3*WEEK,empty);
        assertTrue(empty.toString().contains("entirely_absent_internal_weeks\tNOT_AVAILABLE\t"));
        assertTrue(LocalHistoryResearchAudit.nominalWeeks(daily,START+WEEK).isEmpty());
    }
}
