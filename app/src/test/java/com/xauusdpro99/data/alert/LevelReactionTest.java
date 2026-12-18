package com.xauusdpro99.data.alert;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.structure.SupplyDemandEngine.BreakoutType.*;
import static com.xauusdpro99.data.structure.SupplyDemandEngine.RetestStatus.*;

public class LevelReactionTest {
 @Test public void toleranceBandIsNeutralNotBreakoutOrReversal(){
  assertEquals(0,LevelReaction.side(100,.1,100.1));
  assertEquals(0,LevelReaction.side(100,.1,99.9));
  assertEquals(0,LevelReaction.side(100,.1,100.05));
  assertEquals(1,LevelReaction.side(100,.1,100.11));
  assertEquals(-1,LevelReaction.side(100,.1,99.89));
  assertEquals(0,LevelReaction.side(100,Double.NaN,101));
 }
 @Test public void sourceBreakoutTypeMustAgreeWithActualClose(){
  assertEquals(1,MarketAlertEngine.supplyBreakDirection(VALID_UP,WAITING,100,100.2,.1));
  assertEquals(-1,MarketAlertEngine.supplyBreakDirection(VALID_DOWN,WAITING,100,99.8,.1));
  assertEquals(-1,MarketAlertEngine.supplyBreakDirection(FALSE_UP,NONE,100,99.8,.1));
  assertEquals(1,MarketAlertEngine.supplyBreakDirection(FALSE_DOWN,NONE,100,100.2,.1));
  assertEquals(0,MarketAlertEngine.supplyBreakDirection(FALSE_UP,NONE,100,100.05,.1));
  assertEquals(0,MarketAlertEngine.supplyBreakDirection(FALSE_UP,NONE,100,100.2,.1));
  assertEquals(0,MarketAlertEngine.supplyBreakDirection(FALSE_DOWN,NONE,100,99.95,.1));
 }
 @Test public void retestRejectionAndFailureHaveDifferentDirections(){
  assertEquals(1,MarketAlertEngine.supplyBreakDirection(RETEST_UP,RETESTED_REJECTED,100,100.2,.1));
  assertEquals(-1,MarketAlertEngine.supplyBreakDirection(RETEST_DOWN,RETESTED_REJECTED,100,99.8,.1));
  assertEquals(-1,MarketAlertEngine.supplyBreakDirection(RETEST_UP,RETESTED_ACCEPTED,100,99.8,.1));
  assertEquals(1,MarketAlertEngine.supplyBreakDirection(RETEST_DOWN,RETESTED_ACCEPTED,100,100.2,.1));
  assertEquals(0,MarketAlertEngine.supplyBreakDirection(RETEST_UP,RETESTED_ACCEPTED,100,100.02,.1));
  assertEquals(0,MarketAlertEngine.supplyBreakDirection(RETEST_DOWN,WAITING,100,99.8,.1));
 }
 @Test public void zoneRejectionRequiresActualExitAndWickResponse(){
  assertTrue(LevelReaction.zoneRejection(true,99,99.8,101.5,98.9,99.6,100,101,.1));
  assertTrue(LevelReaction.zoneRejection(false,102,101.2,102.1,99.5,101.4,100,101,.1));
  assertFalse(LevelReaction.zoneRejection(true,99,100.2,101.5,99.8,100.1,100,101,.1));
  assertFalse(LevelReaction.zoneRejection(false,102,100.8,101.2,99.5,100.9,100,101,.1));
  assertFalse(LevelReaction.zoneRejection(true,102,99.8,101.5,98.9,99.6,100,101,.1));
  assertFalse(LevelReaction.zoneRejection(true,99,99.8,99.9,98.9,99.6,100,101,.1));
 }
 @Test public void liveBoundaryUsesExactLevelRatherThanRoundedNarration(){
  long now=1000000L;
  MarketAlertEngine.Alert bull=new MarketAlertEngine.Alert(MarketAlertEngine.Type.BREAK_RESISTANCE,"M5",101,now,"CONFIRMED","Potensi bullish","level 100.00",98,110,null,100.004,.01,1);
  assertTrue(MarketAlertEngine.alignsWithLive(bull,100.02,now));
  assertFalse(MarketAlertEngine.alignsWithLive(bull,100.012,now));
  assertFalse(MarketAlertEngine.alignsWithExecutableTarget(bull,100.03,100.01,100.05,.04,now));
  assertTrue(MarketAlertEngine.alignsWithExecutableTarget(bull,100.04,100.03,100.05,.02,now));
  MarketAlertEngine.Alert bear=new MarketAlertEngine.Alert(MarketAlertEngine.Type.REJECTION,"M5",99,now,"CONFIRMED","Potensi bearish","level 100.00",90,102,null,100.004,.01,-1);
  assertTrue(MarketAlertEngine.alignsWithLive(bear,99.98,now));
  assertFalse(MarketAlertEngine.alignsWithLive(bear,99.997,now));
  assertFalse(MarketAlertEngine.alignsWithExecutableTarget(bear,99.98,99.96,100.,.04,now));
 }
}
