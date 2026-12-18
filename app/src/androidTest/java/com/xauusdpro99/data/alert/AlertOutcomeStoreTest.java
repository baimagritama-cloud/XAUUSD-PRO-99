package com.xauusdpro99.data.alert;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Isolated SQLite fixture only. Does not insert market prices or affect production alert history. */
@RunWith(AndroidJUnit4.class)
public class AlertOutcomeStoreTest {
 @Test public void persistsAndMarksInterruptedWithoutReplacingObservedResults(){
  Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
  String name="outcome-fixture-"+System.nanoTime()+".db";
  String popup="NOTIFY_RETURN:M3:EMA_BULLISH_CROSSOVER:123456:INFO";
  String voice="TTS_START:M3:EMA_BULLISH_CROSSOVER:123456:INFO";
  String fixed="OUTCOME_HORIZON key="+popup+" minutes=1 executableResult=CORRECT executableMove=0.5 executableMFE=0.9 executableMAE=0.1";
  AlertOutcomeStore store=new AlertOutcomeStore(c,name);
  try{
   assertTrue(store.summary().contains("Belum ada hasil"));
   store.record("EXPOSURE key="+popup+" direction=BULLISH");
   store.record("EXPOSURE key="+voice+" direction=BULLISH");
   store.record(fixed);store.record(fixed);
   store.record("OUTCOME key="+popup+" horizon=1 executableResult=WRONG");
   store.close();
   store=new AlertOutcomeStore(c,name);
   store.recoverInterrupted();store.recoverInterrupted();
   assertEquals(1,store.count(popup,"M1","CORRECT"));
   assertEquals(0,store.count(popup,"M1","INCOMPLETE"));
   assertEquals(1,store.count(popup,"B1","WRONG"));
   assertEquals(1,store.count(popup,"M240","INCOMPLETE"));
   assertEquals(1,store.count(voice,"M1","INCOMPLETE"));
   assertEquals(0,store.count(voice,"M1","CORRECT"));
   assertTrue(store.summary().contains("Popup M3 | 1 menit: 1 / 0 / 0 / 0"));
   assertTrue(store.summary().contains("Mulai suara M3 | 1 menit: 0 / 0 / 0 / 1"));
   android.util.Log.i("AlertOutcome","OUTCOME_SQLITE_RECOVERY_FIXTURE_PASS");
  }finally{store.close();c.deleteDatabase(name);}
 }
}
