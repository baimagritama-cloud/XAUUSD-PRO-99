package com.xauusdpro99.data.alert;
import org.junit.Test;
import static org.junit.Assert.*;
public class DirectionContextTest {
 @Test public void rolePolicyPreservesEarlyCorrectionsAndRejectsConflictingMainTrend(){
  for(MarketAlertEngine.MonitoringRole role:MarketAlertEngine.MonitoringRole.values()){
   boolean slow=role==MarketAlertEngine.MonitoringRole.MAIN_TREND||role==MarketAlertEngine.MonitoringRole.LONG_TERM;
   assertTrue(DirectionContext.permits(role,5,2));
   assertEquals(!slow,DirectionContext.permits(role,2,5));
   assertEquals(!slow,DirectionContext.permits(role,0,0));
   assertEquals(!slow,DirectionContext.permits(role,3,3));
  }
 }
 @Test public void missingAndNeutralIndicatorsDoNotVote(){
  assertEquals(0,DirectionContext.compare(null,100d));
  assertEquals(0,DirectionContext.compare(Double.NaN,100d));
  assertEquals(0,DirectionContext.compare(100d,100d));
  assertEquals(1,DirectionContext.compare(101d,100d));
  assertEquals(-1,DirectionContext.compare(99d,100d));
  assertEquals(0,DirectionContext.cloud(100,99d,101d));
  assertEquals(1,DirectionContext.cloud(102,99d,101d));
  assertEquals(-1,DirectionContext.cloud(98,99d,101d));
  assertEquals(0,DirectionContext.cloud(102,null,101d));
 }
 @Test public void targetMustBeAheadAndNearest(){
  assertNull(DirectionContext.nearest(null,100d,100,true));
  assertNull(DirectionContext.nearest(null,99d,100,true));
  assertNull(DirectionContext.nearest(null,101d,100,false));
  assertEquals(102d,DirectionContext.nearest(110d,102d,100,true),0d);
  assertEquals(98d,DirectionContext.nearest(90d,98d,100,false),0d);
  assertEquals(102d,DirectionContext.nearest(102d,Double.NaN,100,true),0d);
 }
 @Test public void zoneContextIsLocalAndRejectsInvalidPrices(){
  assertEquals(-1,DirectionContext.zoneVote(99,2,100,101,true));
  assertEquals(1,DirectionContext.zoneVote(102,2,100,101,false));
  assertEquals(0,DirectionContext.zoneVote(95,2,100,101,true));
  assertEquals(0,DirectionContext.zoneVote(106,2,100,101,false));
  assertEquals(0,DirectionContext.zoneVote(100,Double.NaN,100,101,true));
 }

 @Test public void nearestNeverRetainsInvalidOrAlreadyReachedTarget(){
  for(boolean bullish:new boolean[]{true,false}){
   double ahead=bullish?105d:95d,behind=bullish?95d:105d;
   assertEquals(ahead,DirectionContext.nearest(behind,ahead,100,bullish),0d);
   assertEquals(ahead,DirectionContext.nearest(100d,ahead,100,bullish),0d);
   assertNull(DirectionContext.nearest(behind,null,100,bullish));
   assertNull(DirectionContext.nearest(Double.NaN,behind,100,bullish));
   assertNull(DirectionContext.nearest(ahead,ahead,Double.NaN,bullish));
   assertEquals(ahead,DirectionContext.nearest(ahead,behind,100,bullish),0d);
  }
 }
 @Test public void scalpingWeightsCoverAllFrames(){
  for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values()){
   assertEquals(tf.durationMs<=300000L?2:1,DirectionContext.fastWeight(tf));
   assertEquals(tf.durationMs>=900000L?2:1,DirectionContext.slowWeight(tf));
   assertEquals(tf.name().equals("M3")||tf.name().equals("M5")||tf.name().equals("M15")?2:1,DirectionContext.levelWeight(tf));
  }
 }
 @Test public void liveDirectionRejectsAdverseMovementSymmetrically(){
  assertTrue(MarketAlertEngine.liveDirectionRetained(true,100,99.5,2d));
  assertFalse(MarketAlertEngine.liveDirectionRetained(true,100,99.49,2d));
  assertTrue(MarketAlertEngine.liveDirectionRetained(false,100,100.5,2d));
  assertFalse(MarketAlertEngine.liveDirectionRetained(false,100,100.51,2d));
  assertTrue(MarketAlertEngine.liveDirectionRetained(true,100,102,2d));
  assertTrue(MarketAlertEngine.liveDirectionRetained(false,100,98,2d));
  assertFalse(MarketAlertEngine.liveDirectionRetained(true,100,101,null));
  assertFalse(MarketAlertEngine.liveDirectionRetained(false,100,Double.NaN,2d));
 }
}
