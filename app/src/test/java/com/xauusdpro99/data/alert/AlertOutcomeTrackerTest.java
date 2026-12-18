package com.xauusdpro99.data.alert;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class AlertOutcomeTrackerTest {
 private static final long T=1_000_000L, BAR=180_000L;
 private static void tick(AlertOutcomeTracker t,long at,double bid,double ask){t.observe(at,bid,ask,0d,at);}
 @Test public void separateChannelsAndDirectionsIncludeSpreadCost(){
  List<String> out=new ArrayList<>();AlertOutcomeTracker t=new AlertOutcomeTracker(out::add);
  tick(t,T,100,100.4);
  t.begin("NOTIFY_RETURN:M3:bull",true,BAR,T-1000,T);
  t.begin("TTS_START:M3:bear",false,BAR,T-1000,T);
  t.begin("NOTIFY_RETURN:M3:bull",true,BAR,T-1000,T);
  for(long at=T+10000;at<=T+3*BAR;at+=10000)tick(t,at,100.2,100.6);
  assertEquals(2,out.stream().filter(s->s.startsWith("EXPOSURE ")).count());
  assertEquals(4,out.stream().filter(s->s.startsWith("OUTCOME ")).count());
  assertTrue(out.stream().anyMatch(s->s.contains("key=NOTIFY_RETURN:M3:bull horizon=1")&&s.contains("midResult=CORRECT")&&s.contains("executableResult=WRONG")));
  assertTrue(out.stream().anyMatch(s->s.contains("key=TTS_START:M3:bear horizon=3")&&s.contains("midResult=WRONG")&&s.contains("executableResult=WRONG")));
 }
 @Test public void trueBearishMoveMeasuredAtThreeDurations(){
  List<String> out=new ArrayList<>();AlertOutcomeTracker t=new AlertOutcomeTracker(out::add);
  tick(t,T,100,100.4);t.begin("TTS_START:M3:bear",false,BAR,T,T);
  for(long at=T+10000;at<=T+3*BAR;at+=10000)tick(t,at,99,99.4);
  assertTrue(out.stream().anyMatch(s->s.contains("horizon=1")&&s.contains("executableResult=CORRECT")));
  assertTrue(out.stream().anyMatch(s->s.contains("horizon=3")&&s.contains("executableResult=CORRECT")));
 }
 @Test public void quoteGapOrDisconnectNeverCountsAsWrongOrCorrect(){
  List<String> out=new ArrayList<>();AlertOutcomeTracker t=new AlertOutcomeTracker(out::add);
  tick(t,T,100,100.4);t.begin("gap",true,BAR,T,T);
  tick(t,T+16000,102,102.4);
  assertTrue(out.stream().anyMatch(s->s.contains("key=gap horizon=1,3 reason=QUOTE_GAP")));
  t.begin("disconnect",true,BAR,T,T+16000);t.invalidate("CONNECTION_NOT_LIVE");
  assertTrue(out.stream().anyMatch(s->s.contains("key=disconnect horizon=1,3 reason=CONNECTION_NOT_LIVE")));
  assertFalse(out.stream().anyMatch(s->s.startsWith("OUTCOME ")));
 }
 @Test public void noMissingCrossedOrStaleBidAskSubstitution(){
  List<String> out=new ArrayList<>();AlertOutcomeTracker t=new AlertOutcomeTracker(out::add);
  t.observe(T,100d,null,0d,T);t.observe(T,101d,100d,0d,T);t.observe(T,100d,100.4,20d,T);
  t.begin("invalid",true,BAR,T,T);
  tick(t,T,100,100.4);t.begin("stale",false,BAR,T,T+16000);
  assertEquals(2,out.stream().filter(s->s.contains("NO_FRESH_BID_ASK_AT_EXPOSURE")).count());
  assertFalse(out.stream().anyMatch(s->s.startsWith("EXPOSURE ")));
 }
 @Test public void afterFirstEndpointOnlyMissingThirdIsReported(){
  List<String> out=new ArrayList<>();AlertOutcomeTracker t=new AlertOutcomeTracker(out::add);
  tick(t,T,100,100.4);t.begin("partial",true,BAR,T,T);
  for(long at=T+10000;at<=T+BAR;at+=10000)tick(t,at,101,101.4);
  tick(t,T+BAR+16000,102,102.4);
  assertTrue(out.stream().anyMatch(s->s.contains("key=partial horizon=3 reason=QUOTE_GAP")));
  assertEquals(1,out.stream().filter(s->s.startsWith("OUTCOME ")).count());
 }
 @Test public void fixedHorizonSeparateFromExistingBarOutcomes(){
  List<String> out=new ArrayList<>();AlertOutcomeTracker t=new AlertOutcomeTracker(out::add);
  tick(t,T,100,100.4);t.begin("fixed",true,BAR,T,T);
  for(long at=T+10000;at<=T+240*60000L;at+=10000){
   double bid=at<T+60000?99:at<T+180000?99.5:102;
   tick(t,at,bid,bid+.4);
  }
  assertEquals(5,out.stream().filter(s->s.startsWith("OUTCOME_HORIZON ")).count());
  assertTrue(out.stream().anyMatch(s->s.contains("key=fixed minutes=1 ")&&s.contains("midResult=WRONG")));
  assertTrue(out.stream().anyMatch(s->s.contains("key=fixed minutes=60 ")&&s.contains("midResult=CORRECT")&&s.contains("midMFE=2.0")&&s.contains("midMAE=1.0")));
  assertTrue(out.stream().anyMatch(s->s.contains("key=fixed minutes=240 ")&&s.contains("midResult=CORRECT")));
 }
 @Test public void disconnectAfterThreeBarsOnlyInvalidatesRemainingFixedWindows(){
  List<String> out=new ArrayList<>();AlertOutcomeTracker t=new AlertOutcomeTracker(out::add);
  tick(t,T,100,100.4);t.begin("remaining",true,BAR,T,T);
  for(long at=T+10000;at<=T+3*BAR;at+=10000)tick(t,at,101,101.4);
  t.invalidate("CONNECTION_NOT_LIVE");
  assertTrue(out.stream().anyMatch(s->s.contains("OUTCOME_HORIZON_INCOMPLETE key=remaining minutes=60")));
  assertTrue(out.stream().anyMatch(s->s.contains("OUTCOME_HORIZON_INCOMPLETE key=remaining minutes=240")));
  assertFalse(out.stream().anyMatch(s->s.startsWith("OUTCOME_INCOMPLETE key=remaining")));
 }
}
