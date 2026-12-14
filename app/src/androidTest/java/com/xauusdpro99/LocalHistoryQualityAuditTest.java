package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class LocalHistoryQualityAuditTest{
    private static LocalHistoryCandidate.Bar bar(long ts,double n){
        return new LocalHistoryCandidate.Bar(ts,new double[]{n,n+2,n-1,n+1,n+1,n+3,n,n+2});
    }
    // Test-only simulation of legacy/corrupted persisted data, never an import path.
    private static void insertLegacy(SQLiteDatabase db,int seconds,LocalHistoryCandidate.Bar bar){
        Object[] args=new Object[11];args[0]="fixture";args[1]=seconds;args[2]=bar.timestamp;
        for(int i=0;i<8;i++)args[i+3]=bar.price(i);
        db.execSQL("INSERT INTO local_history_candidate(source,seconds,ts,o,h,l,c,ao,ah,al,ac) VALUES(?,?,?,?,?,?,?,?,?,?,?)",args);
    }
    private static void metric(String report,String scope,String key,String value){
        for(String line:report.split("\n")){
            String[] p=line.split("\t",-1);
            if(p.length==5 && p[0].equals("fixture") && p[1].equals(scope)&&p[2].equals(key)){
                assertEquals(scope+" "+key,value,p[3]);return;
            }
        }
        fail("Missing metric "+scope+" "+key);
    }
    @Test public void gapsStayUnclassifiedAndCrossedRowsAreReported(){
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            LocalHistoryStaging.store(db,"fixture",60,Arrays.asList(bar(360,10),bar(420,10)));
            LocalHistoryCandidate.Bar crossed=new LocalHistoryCandidate.Bar(600,new double[]{11,13,10,12,10,12,9,11});
            assertThrows(IllegalArgumentException.class,()->LocalHistoryStaging.store(db,"fixture",60,Collections.singletonList(crossed)));
            insertLegacy(db,60,crossed);
            LocalHistoryStaging.store(db,"other",60,Arrays.asList(bar(480,10),bar(540,10)));
            String report=LocalHistoryQualityAudit.report(db,"fixture");
            metric(report,"M1","stored_rows","3");metric(report,"M1","gap_intervals","1");
            metric(report,"M1","missing_nominal_slots","2");metric(report,"M1","max_nominal_gap_slots","2");
            metric(report,"M1","crossed_bid_ask_rows","1");
            assertTrue(report.contains("UNCLASSIFIED_NOMINAL_GAPS"));
            assertFalse(report.contains("other\t"));
        }
    }
    @Test public void comparesAllEightFieldsAndSeparatesPartialOrMissingTargets(){
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            List<LocalHistoryCandidate.Bar> input=new ArrayList<>();
            for(int i=0;i<11;i++)input.add(bar(600+i*60L,10+i));
            LocalHistoryStaging.store(db,"fixture",60,input);
            List<LocalHistoryCandidate.Bar> expected=LocalHistoryAggregation.completeBuckets(input,60,300);
            assertEquals(2,expected.size());
            double[] p=new double[8];for(int i=0;i<8;i++)p[i]=expected.get(1).price(i);
            p[7]+=.25;
            LocalHistoryStaging.store(db,"fixture",300,Arrays.asList(expected.get(0),new LocalHistoryCandidate.Bar(expected.get(1).timestamp,p),bar(1200,20)));
            String report=LocalHistoryQualityAudit.report(db,"fixture");
            metric(report,"M1_TO_M5","complete_base_buckets","2");
            metric(report,"M1_TO_M5","paired_buckets","2");
            metric(report,"M1_TO_M5","exact_8_field_matches","1");
            metric(report,"M1_TO_M5","mismatched_buckets","1");
            metric(report,"M1_TO_M5","max_absolute_ohlc_delta","0.25");
            metric(report,"M1_TO_M5","partial_base_buckets","1");
            metric(report,"M1_TO_M5","target_without_complete_base","1");
            metric(report,"M1_TO_M15","missing_target_buckets","0");
        }
    }
    @Test public void emptyOrOtherSourceNeverClaimsPriceParity(){
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            String report=LocalHistoryQualityAudit.report(db,"fixture");
            metric(report,"W1","stored_rows","0");
            metric(report,"M1_TO_M5","max_absolute_ohlc_delta","NOT_AVAILABLE");
            List<LocalHistoryCandidate.Bar> bars=new ArrayList<>();
            for(int i=0;i<5;i++)bars.add(bar(600+i*60L,10+i));
            LocalHistoryStaging.store(db,"fixture",60,bars);
            LocalHistoryStaging.store(db,"other",300,LocalHistoryAggregation.completeBuckets(bars,60,300));
            report=LocalHistoryQualityAudit.report(db,"fixture");
            metric(report,"M1_TO_M5","paired_buckets","0");
            metric(report,"M1_TO_M5","missing_target_buckets","1");
            metric(report,"M1_TO_M5","max_absolute_ohlc_delta","NOT_AVAILABLE");
        }
    }

    @Test public void invalidGeometryOrMisalignmentDoesNotAbortAuditOrClaimParity(){
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            List<LocalHistoryCandidate.Bar> base=new ArrayList<>();
            for(int i=0;i<10;i++)base.add(bar(600+i*60L,10+i));
            base.remove(1);
            LocalHistoryStaging.store(db,"fixture",60,base);
            LocalHistoryCandidate.Bar misaligned=bar(661,11);
            assertThrows(IllegalArgumentException.class,()->LocalHistoryStaging.store(db,"fixture",60,Collections.singletonList(misaligned)));
            insertLegacy(db,60,misaligned);
            LocalHistoryStaging.store(db,"fixture",300,Collections.singletonList(bar(600,10)));
            LocalHistoryCandidate.Bar invalid=new LocalHistoryCandidate.Bar(900,new double[]{10,8,9,12,11,14,10,13});
            assertThrows(IllegalArgumentException.class,()->LocalHistoryStaging.store(db,"fixture",300,Collections.singletonList(invalid)));
            insertLegacy(db,300,invalid);
            String report=LocalHistoryQualityAudit.report(db,"fixture");
            metric(report,"M1","invalid_geometry_rows","1");
            metric(report,"M1","irregular_steps","2");
            metric(report,"M5","invalid_geometry_rows","1");
            metric(report,"M1_TO_M5","invalid_base_buckets","1");
            metric(report,"M1_TO_M5","invalid_target_buckets","1");
            metric(report,"M1_TO_M5","paired_buckets","0");
            metric(report,"M1_TO_M5","exact_8_field_matches","0");
            metric(report,"M1_TO_M5","max_absolute_ohlc_delta","NOT_AVAILABLE");
        }
    }
}
