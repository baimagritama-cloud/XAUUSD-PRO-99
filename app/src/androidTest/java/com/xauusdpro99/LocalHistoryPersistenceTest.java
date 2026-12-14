package com.xauusdpro99;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class LocalHistoryPersistenceTest {
 @Test public void reopenPreservesAllTimeframesAndPrices() throws Exception {
  File file=File.createTempFile("history-reopen-", ".db", InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir());
  double[] prices={100,103,99,102,101,104,100,103};
  try {
   try(SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(file,null)){
    for(int tf:LocalHistoryCoverage.TIMEFRAMES)
     LocalHistoryStaging.store(db,"fixture",tf,Collections.singletonList(new LocalHistoryCandidate.Bar(tf,prices)));
   }
   try(SQLiteDatabase db=SQLiteDatabase.openDatabase(file.getPath(),null,SQLiteDatabase.OPEN_READONLY)){
    assertEquals(12,LocalHistoryCoverage.cappedTotal(LocalHistoryCoverage.counts(db,"fixture")));
    for(int tf:LocalHistoryCoverage.TIMEFRAMES){
     List<LocalHistoryCandidate.Bar> bars=LocalHistoryReadback.read(db,"fixture",tf,300);
     assertEquals(1,bars.size());
     assertEquals((long)tf,bars.get(0).timestamp);
     for(int i=0;i<8;i++) assertEquals(prices[i],bars.get(0).price(i),0);
     assertTrue(LocalHistoryReadback.read(db,"other",tf,300).isEmpty());
    }
   }
  } finally {SQLiteDatabase.deleteDatabase(file);}
 }
}
