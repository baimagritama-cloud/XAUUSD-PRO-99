package com.xauusdpro99.data.alert;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AlertOutcomeRecordTest {
 private static final String KEY="TTS_START:M3:EMA_BULLISH_CROSSOVER:123456:INFO";
 @Test public void preservesChannelAndSeparatesBarAndMinuteSlots(){
  AlertOutcomeRecord exposure=AlertOutcomeRecord.parse("EXPOSURE key="+KEY+" direction=BULLISH").get(0);
  assertEquals(KEY,exposure.key);assertEquals("EXPOSURE",exposure.slot);
  AlertOutcomeRecord bar=AlertOutcomeRecord.parse("OUTCOME key="+KEY+" horizon=1 executableResult=WRONG").get(0);
  AlertOutcomeRecord fixed=AlertOutcomeRecord.parse("OUTCOME_HORIZON key="+KEY+" minutes=3 executableResult=CORRECT executableMFE=2.5").get(0);
  assertEquals("B1",bar.slot);assertEquals("WRONG",bar.result);
  assertEquals("M3",fixed.slot);assertEquals("CORRECT",fixed.result);
  assertTrue(fixed.payload.contains("executableMFE=2.5"));
 }
 @Test public void missingExposureExpandsEveryExpectedHorizon(){
  List<AlertOutcomeRecord> rows=AlertOutcomeRecord.parse("OUTCOME_INCOMPLETE key="+KEY+" horizon=1,3 reason=NO_FRESH_BID_ASK_AT_EXPOSURE fixedMinutes=1,2,3,60,240");
  Set<String> slots=new HashSet<>();for(AlertOutcomeRecord r:rows){slots.add(r.slot);assertEquals("INCOMPLETE",r.result);}
  assertEquals(new HashSet<>(AlertOutcomeRecord.SLOTS),slots);
 }
 @Test public void actualTrackerMarkersPopulateExposureAndHorizonSlots(){
  List<AlertOutcomeRecord> records=new ArrayList<>();
  AlertOutcomeTracker tracker=new AlertOutcomeTracker(s->records.addAll(AlertOutcomeRecord.parse(s)));
  long base=123456;
  tracker.observe(base,100.0,100.1,0.0,base);
  tracker.begin(KEY,true,180000L,base,base);
  for(int t=15000;t<=60000;t+=15000)tracker.observe(base+t,100.2,100.3,0.0,base+t);
  tracker.invalidate("CONNECTION_NOT_LIVE");
  assertTrue(records.stream().anyMatch(r->r.slot.equals("EXPOSURE")));
  assertTrue(records.stream().anyMatch(r->r.slot.equals("M1")&&r.result.equals("CORRECT")));
  assertTrue(records.stream().anyMatch(r->r.slot.equals("M240")&&r.result.equals("INCOMPLETE")));
 }
 @Test public void refusesInvalidMarkerKeySlotOrResult(){
  assertTrue(AlertOutcomeRecord.parse("EXPOSURE key=bad").isEmpty());
  assertTrue(AlertOutcomeRecord.parse("OUTCOME_HORIZON key="+KEY+" minutes=5 executableResult=CORRECT").isEmpty());
  assertTrue(AlertOutcomeRecord.parse("OUTCOME_HORIZON key="+KEY+" minutes=3 executableResult=WIN").isEmpty());
  assertTrue(AlertOutcomeRecord.parse("OUTCOME_INCOMPLETE key="+KEY+" horizon=1").isEmpty());
 }
}
