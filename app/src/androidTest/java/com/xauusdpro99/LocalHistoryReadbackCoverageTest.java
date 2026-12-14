package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class LocalHistoryReadbackCoverageTest {
 @Test public void allTimeframesAndBoundedReadback(){
  SQLiteDatabase db=SQLiteDatabase.create(null);
  try {
   for(int tf:LocalHistoryCoverage.TIMEFRAMES){
    List<LocalHistoryCandidate.Bar> bars=new ArrayList<>();
    for(int i=1;i<=301;i++) bars.add(new LocalHistoryCandidate.Bar((long)i*tf,new double[]{i,i+2,i-0.5,i+1,i+1,i+3,i+0.5,i+2}));
    LocalHistoryStaging.store(db,"fixture",tf,bars);
    List<LocalHistoryCandidate.Bar> read=LocalHistoryReadback.read(db,"fixture",tf,300);
    assertEquals(300,read.size());
    assertEquals(2L*tf,read.get(0).timestamp);
    assertEquals(301L*tf,read.get(299).timestamp);
    for(int i=0;i<300;i++) for(int p=0;p<8;p++) assertEquals(bars.get(i+1).price(p),read.get(i).price(p),0);
   }
   Map<Integer,Integer> counts=LocalHistoryCoverage.counts(db,"fixture");
   assertEquals(12,counts.size());
   for(int n:counts.values()) assertEquals(301,n);
   assertEquals(3600,LocalHistoryCoverage.cappedTotal(counts));
   assertEquals(0,LocalHistoryCoverage.cappedTotal(LocalHistoryCoverage.counts(db,"other")));
  } finally {db.close();}
 }
}
