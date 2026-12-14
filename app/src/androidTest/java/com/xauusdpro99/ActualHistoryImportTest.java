package com.xauusdpro99;
import android.content.Context;
import androidx.test.core.app.ActivityScenario;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.data.candle.CandleStore;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ActualHistoryImportTest {
 @Test public void importActualArchives() throws Exception {
  Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
  File dir=new File(ctx.getFilesDir(),"actual-history");
  File[] files=dir.listFiles((d,n)->n.matches("[0-9]+-[0-9]{4}\\.json\\.gz"));
  assertNotNull("Supply actual archives via ADB",files);
  assertTrue("No actual archives",files.length>0);
  Arrays.sort(files,Comparator.comparing(File::getName));
  Set<Integer> bases=new HashSet<>();
  long now=System.currentTimeMillis();
  File dbFile=new File(dir,"candidate-audit.sqlite");
  try(SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(dbFile,null)){
   for(File f:files){
    int seconds=Integer.parseInt(f.getName().split("-")[0]);
    try(InputStream in=new FileInputStream(f)){
     int count=LocalHistoryImport.importFile(db,in,"EVTradeLabs-local",seconds,now/1000);
     assertTrue("Empty archive",count>0);
     bases.add(seconds);
    }
   }
   Map<CandleTimeframe,List<Candle>> refs=new EnumMap<>(CandleTimeframe.class);
   try(ActivityScenario<MainActivity> activity=ActivityScenario.launch(MainActivity.class);
       CandleStore nativeStore=new CandleStore(ctx)){
    long deadline=android.os.SystemClock.elapsedRealtime()+180000;
    do {
     now=System.currentTimeMillis();
     for(CandleTimeframe tf:CandleTimeframe.values())if(tf.nativeSupported)
      refs.put(tf,nativeStore.loadNative(tf,10000,now));
     if(!refs.isEmpty() && refs.values().stream().allMatch(rows->!rows.isEmpty()))break;
     android.os.SystemClock.sleep(2000);
    }while(android.os.SystemClock.elapsedRealtime()<deadline);
   }
   String report=LocalHistoryResearchAudit.report(db,refs,now);
   int nativeRows=0;
   for(List<Candle> rows:refs.values())nativeRows+=rows.size();
   report+="ACTUAL_IMPORT\tnative_reference_rows\t"+nativeRows+"\t"+(nativeRows>0?"AVAILABLE_FOR_AUDIT":"NOT_AVAILABLE")+"\n";
   try(FileOutputStream out=new FileOutputStream(new File(dir,"actual-history-report.tsv"))){
    out.write(report.getBytes(java.nio.charset.StandardCharsets.UTF_8));
   }
   assertTrue("BiQuote native references unavailable",nativeRows>0);
   assertTrue("Missing native timeframe references",refs.values().stream().allMatch(rows->!rows.isEmpty()));
   assertEquals(new HashSet<>(Arrays.asList(60,300,900,3600,14400,86400)),bases);
   assertTrue(report.contains("TOTAL\tcapped_including_nominal_w1\t3600\t"));
   assertTrue(report.contains("TOTAL\tcapped_excluding_unverified_w1\t3300\t"));
  }
 }
}
