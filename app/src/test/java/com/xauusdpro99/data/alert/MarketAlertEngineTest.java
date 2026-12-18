package com.xauusdpro99.data.alert;
import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;
public class MarketAlertEngineTest {
 @Test public void alertCatalogContainsEveryRequiredEvent(){
  Set<MarketAlertEngine.Type> all=EnumSet.allOf(MarketAlertEngine.Type.class);
  assertEquals(new HashSet<>(Arrays.asList("EMA_BULLISH_CROSSOVER","EMA_BEARISH_CROSSOVER","BULLISH_ALIGNMENT","BEARISH_ALIGNMENT","EMA_RETEST_SUCCESS","EMA_RETEST_FAILED","EMA_CROSSOVER_FAILED","BREAK_SUPPORT","BREAK_RESISTANCE","BREAKOUT_SUPPLY","BREAKOUT_DEMAND","FALSE_BREAKOUT","BOS","CHOCH","BULLISH_REVERSAL_CONFIRMED","BEARISH_REVERSAL_CONFIRMED","BUY_CONFIRMED","SELL_CONFIRMED","SUPPLY_TOUCHED","DEMAND_TOUCHED","RETEST","REJECTION","TREND_BULLISH_CONTINUATION","TREND_BEARISH_CONTINUATION","TREND_SIDEWAYS","NEWS_ALERT")), new HashSet<String>() {{ for(MarketAlertEngine.Type t:all)add(t.name()); }});
  for(MarketAlertEngine.Type t:MarketAlertEngine.Type.values())assertNotNull(t.name());
 }
 @Test public void publicationScopeAndConfirmationMatrix(){
  Set<String> blocked=new HashSet<>(Arrays.asList("BULLISH_ALIGNMENT","BEARISH_ALIGNMENT","EMA_RETEST_SUCCESS","EMA_RETEST_FAILED","EMA_CROSSOVER_FAILED"));
  for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values())
   for(MarketAlertEngine.Type type:MarketAlertEngine.Type.values())
    for(String status:Arrays.asList("CONFIRMED","ACTIVE","INFO","FAILED")){
     boolean small=Arrays.asList("M1","M2","M3").contains(tf.name());
     boolean legacy=Arrays.asList("BULLISH_REVERSAL_CONFIRMED","BEARISH_REVERSAL_CONFIRMED","BUY_CONFIRMED","SELL_CONFIRMED","NEWS_ALERT").contains(type.name());
     boolean expected=MarketAlertEngine.isZoneInformation(type)?status.equals("INFO"):status.equals("CONFIRMED")&&!blocked.contains(type.name())&&!(small&&legacy);
     assertEquals(tf+" "+type+" "+status,expected,MarketAlertEngine.supportsPublication(new MarketAlertEngine.Alert(type,tf.name(),100,1,status,"reason","invalid")));
    }
 }
 @Test public void staleInputCannotProduceAlerts(){
  MarketAlertEngine e=new MarketAlertEngine();
  MarketAlertEngine.Input in=new MarketAlertEngine.Input(Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyList(),System.currentTimeMillis());
  assertTrue(e.evaluate(in).isEmpty());
 }
 @Test public void cooldownIsFiveMinutes(){assertEquals(300000L,MarketAlertEngine.COOLDOWN_MS);}
 @Test public void monitoringScopeCoversAllTwelveTimeframes(){
  for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values()){
   boolean expected=true;
   assertEquals(tf.name(),expected,MarketAlertEngine.supportsMonitoringTimeframe(tf.name()));
  }
  org.junit.Assert.assertFalse(MarketAlertEngine.supportsMonitoringTimeframe(null));
  assertFalse(MarketAlertEngine.supportsMonitoringTimeframe("M1/M2/M3/M5"));
 }
 @Test public void monitoringRoleMatchesAllTwelveTimeframes(){
  String[] expected={"EARLY","EARLY","DIRECTION","DIRECTION","DIRECTION","STRENGTH","STRENGTH","MAIN_TREND","MAIN_TREND","MAIN_TREND","LONG_TERM","LONG_TERM"};
  com.xauusdpro99.data.candle.CandleTimeframe[] frames=com.xauusdpro99.data.candle.CandleTimeframe.values();
  assertEquals(expected.length,frames.length);
  for(int i=0;i<frames.length;i++)assertEquals(frames[i].name(),expected[i],MarketAlertEngine.monitoringRole(frames[i]).name());
 }
 @Test public void trendConsensusNeverTreatsOneOrConflictingFramesAsConfirmed(){
  com.xauusdpro99.data.structure.MarketStructureEngine.Trend up=com.xauusdpro99.data.structure.MarketStructureEngine.Trend.BULLISH,down=com.xauusdpro99.data.structure.MarketStructureEngine.Trend.BEARISH,unknown=com.xauusdpro99.data.structure.MarketStructureEngine.Trend.UNKNOWN;
  assertEquals(up,MarketAlertEngine.trendConsensus(2,0));
  assertEquals(down,MarketAlertEngine.trendConsensus(0,2));
  assertEquals(unknown,MarketAlertEngine.trendConsensus(1,0));
  assertEquals(unknown,MarketAlertEngine.trendConsensus(0,1));
  assertEquals(unknown,MarketAlertEngine.trendConsensus(0,0));
  assertEquals(unknown,MarketAlertEngine.trendConsensus(2,1));
  assertEquals(unknown,MarketAlertEngine.trendConsensus(1,2));
  assertTrue(MarketAlertEngine.relativeTrendContext(true,down,"tren utama").contains("koreksi bullish"));
  assertTrue(MarketAlertEngine.relativeTrendContext(false,up,"tren utama").contains("koreksi bearish"));
  assertTrue(MarketAlertEngine.relativeTrendContext(true,unknown,"tren jangka panjang").contains("belum terkonfirmasi"));
  assertTrue(MarketAlertEngine.relativeTrendContext(false,down,"tren jangka panjang").contains("searah"));
 }
 @Test public void crossConfirmationWindowIsBoundedForAllTimeframes(){
  for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values()){
   long o=1800000000000L,d=tf.durationMs;
   assertTrue(MarketAlertEngine.withinConfirmationWindow(o,o,d));
   assertTrue(MarketAlertEngine.withinConfirmationWindow(o,o+d,d));
   assertTrue(MarketAlertEngine.withinConfirmationWindow(o,o+2*d,d));
   assertFalse(MarketAlertEngine.withinConfirmationWindow(o,o+3*d,d));
   assertFalse(MarketAlertEngine.withinConfirmationWindow(o,o+d+1,d));
   assertFalse(MarketAlertEngine.withinConfirmationWindow(o,o-1,d));
  }
 }
 @Test public void structureBreakRequiresCloseBeyondLevelAndMatchingTrend(){
  for(com.xauusdpro99.data.structure.MarketStructureEngine.EventType type:com.xauusdpro99.data.structure.MarketStructureEngine.EventType.values()){
   boolean bull=type.name().equals("BOS_BULLISH")||type.name().equals("CHOCH_BULLISH");
   boolean bear=type.name().equals("BOS_BEARISH")||type.name().equals("CHOCH_BEARISH");
   com.xauusdpro99.data.structure.MarketStructureEngine.Trend up=com.xauusdpro99.data.structure.MarketStructureEngine.Trend.BULLISH,down=com.xauusdpro99.data.structure.MarketStructureEngine.Trend.BEARISH;
   assertEquals(bull,MarketAlertEngine.structureBreakConfirmed(type,100,101,up));
   assertEquals(bear,MarketAlertEngine.structureBreakConfirmed(type,100,99,down));
   assertFalse(MarketAlertEngine.structureBreakConfirmed(type,100,100,up));
   assertFalse(MarketAlertEngine.structureBreakConfirmed(type,100,101,down));
   assertFalse(MarketAlertEngine.structureBreakConfirmed(type,100,99,up));
   assertFalse(MarketAlertEngine.structureBreakConfirmed(type,Double.NaN,101,up));
  }
 }
 @Test public void multiIndicatorDirectionRejectsContradictions(){
  com.xauusdpro99.data.structure.MarketStructureEngine.Trend bull=com.xauusdpro99.data.structure.MarketStructureEngine.Trend.BULLISH;
  com.xauusdpro99.data.structure.MarketStructureEngine.Trend bear=com.xauusdpro99.data.structure.MarketStructureEngine.Trend.BEARISH;
  assertTrue(MarketAlertEngine.directionEvidence(true,bull,101d,100d,25d,30d,10d,60d,101d,2d,102d));
  assertTrue(MarketAlertEngine.directionEvidence(false,bear,99d,100d,25d,10d,30d,40d,99d,2d,98d));
  assertFalse(MarketAlertEngine.directionEvidence(true,bear,101d,100d,25d,30d,10d,60d,101d,2d,102d));
  assertFalse(MarketAlertEngine.directionEvidence(true,bull,101d,100d,19d,30d,10d,60d,101d,2d,102d));
  assertFalse(MarketAlertEngine.directionEvidence(true,bull,101d,100d,25d,10d,30d,60d,101d,2d,102d));
  assertFalse(MarketAlertEngine.directionEvidence(true,bull,101d,100d,25d,30d,10d,49d,101d,2d,102d));
  assertFalse(MarketAlertEngine.directionEvidence(true,bull,101d,100d,25d,30d,10d,60d,99d,2d,102d));
  assertFalse(MarketAlertEngine.directionEvidence(true,bull,101d,100d,25d,30d,10d,60d,101d,Double.NaN,102d));
  assertFalse(MarketAlertEngine.directionEvidence(true,bull,101d,100d,25d,30d,10d,60d,101d,0d,102d));
  assertFalse(MarketAlertEngine.directionEvidence(true,bull,101d,100d,25d,30d,10d,60d,101d,2d,100d));
 }
 @Test public void narrativeDoesNotInventApproachOrTarget(){
  assertEquals("dari atas",MarketAlertEngine.approach(12,10,11));
  assertEquals("dari bawah",MarketAlertEngine.approach(9,10,11));
  assertTrue(MarketAlertEngine.approach(10.5,10,11).contains("belum terkonfirmasi"));
  for(MarketAlertEngine.Type type:MarketAlertEngine.Type.values()){
   String r=MarketAlertEngine.narrate(new MarketAlertEngine.Alert(type,"M5",100,1,"INFO","kejadian","level invalidasi"),null);
   assertTrue(r.contains("arah datang belum terkonfirmasi"));assertTrue(r.contains("Potensi "));assertTrue(r.contains("Target berikutnya: belum terkonfirmasi"));assertTrue(r.contains("Invalidasi: level invalidasi"));
  }
 }
 @org.junit.Test public void m1QualityRequiresStrongAdxAndAlignedFrames(){
  org.junit.Assert.assertTrue(MarketAlertEngine.m1Quality(25.0,1,1,1,55.0,true));
  org.junit.Assert.assertTrue(MarketAlertEngine.m1Quality(25.0,1,1,1,45.0,false));
  org.junit.Assert.assertFalse(MarketAlertEngine.m1Quality(24.99,1,1,1,60.0,true));
  org.junit.Assert.assertFalse(MarketAlertEngine.m1Quality(30.0,1,0,1,60.0,true));
  org.junit.Assert.assertFalse(MarketAlertEngine.m1Quality(30.0,1,1,-1,60.0,true));
  org.junit.Assert.assertFalse(MarketAlertEngine.m1Quality(30.0,1,1,0,60.0,true));
  org.junit.Assert.assertFalse(MarketAlertEngine.m1Quality(30.0,1,1,1,54.99,true));
  org.junit.Assert.assertFalse(MarketAlertEngine.m1Quality(30.0,1,1,1,45.01,false));
  org.junit.Assert.assertFalse(MarketAlertEngine.m1Quality(Double.NaN,1,1,1,60.0,true));
 }
 @Test public void scalpConfirmationPrioritizesM3M5AndAllowsLocalCorrection(){
  com.xauusdpro99.data.candle.CandleTimeframe m2=com.xauusdpro99.data.candle.CandleTimeframe.M2,m3=com.xauusdpro99.data.candle.CandleTimeframe.M3;
  assertTrue(MarketAlertEngine.scalpConfirmation(m2,1,1,-1));
  assertFalse(MarketAlertEngine.scalpConfirmation(m2,0,1,1));
  assertFalse(MarketAlertEngine.scalpConfirmation(m2,1,-1,1));
  assertTrue(MarketAlertEngine.scalpConfirmation(m3,0,1,-1));
  assertTrue(MarketAlertEngine.scalpConfirmation(m3,0,0,1));
  assertFalse(MarketAlertEngine.scalpConfirmation(m3,0,-1,1));
  assertFalse(MarketAlertEngine.scalpConfirmation(m3,0,0,0));
 }
 @Test public void slowMonitoringToleratesNeutralButNotContraryMomentum(){
  com.xauusdpro99.data.structure.MarketStructureEngine.Trend up=com.xauusdpro99.data.structure.MarketStructureEngine.Trend.BULLISH,down=com.xauusdpro99.data.structure.MarketStructureEngine.Trend.BEARISH;
  for(MarketAlertEngine.MonitoringRole role:MarketAlertEngine.MonitoringRole.values()){
   boolean slow=role==MarketAlertEngine.MonitoringRole.MAIN_TREND||role==MarketAlertEngine.MonitoringRole.LONG_TERM;
   assertEquals(slow,MarketAlertEngine.monitoringDirectionEvidence(role,true,up,101d,100d,25d,30d,10d,50d,101d,2d,102d));
   assertEquals(slow,MarketAlertEngine.monitoringDirectionEvidence(role,false,down,99d,100d,25d,10d,30d,40d,100d,2d,98d));
   assertFalse(MarketAlertEngine.monitoringDirectionEvidence(role,true,up,101d,100d,25d,30d,10d,49d,101d,2d,102d));
   assertFalse(MarketAlertEngine.monitoringDirectionEvidence(role,true,up,101d,100d,25d,30d,10d,50d,100d,2d,102d));
   assertFalse(MarketAlertEngine.monitoringDirectionEvidence(role,true,up,101d,100d,25d,30d,10d,60d,101d,Double.NaN,102d));
  }
 }
 @Test public void adaptiveNoiseUsesAtrAndPreservesM3Responsiveness(){
  com.xauusdpro99.data.candle.CandleTimeframe m1=com.xauusdpro99.data.candle.CandleTimeframe.M1,m2=com.xauusdpro99.data.candle.CandleTimeframe.M2,m3=com.xauusdpro99.data.candle.CandleTimeframe.M3;
  assertFalse(MarketAlertEngine.adaptiveNoiseQuality(m1,100.125,100d,1d,100.25));
  assertTrue(MarketAlertEngine.adaptiveNoiseQuality(m2,100.125,100d,1d,100.25));
  assertTrue(MarketAlertEngine.adaptiveNoiseQuality(m3,100.0625,100d,1d,100.125));
  assertFalse(MarketAlertEngine.adaptiveNoiseQuality(m2,100.0625,100d,1d,100.125));
  assertFalse(MarketAlertEngine.adaptiveNoiseQuality(m3,100.0625,100d,2d,100.125));
  assertTrue(MarketAlertEngine.adaptiveNoiseQuality(m3,99.9375,100d,1d,99.875));
  assertFalse(MarketAlertEngine.adaptiveNoiseQuality(m3,100d,100d,1d,101d));
  assertFalse(MarketAlertEngine.adaptiveNoiseQuality(m3,101d,100d,1d,101d));
  assertFalse(MarketAlertEngine.adaptiveNoiseQuality(m3,101d,100d,Double.NaN,102d));
  assertFalse(MarketAlertEngine.adaptiveNoiseQuality(m3,101d,100d,0d,102d));
 }

 @Test public void liveZoneInformationHasInclusiveBoundsAndShortExpiry(){
  long now=1800000000000L;
  for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values()){
   for(MarketAlertEngine.Type type:Arrays.asList(MarketAlertEngine.Type.SUPPLY_TOUCHED,MarketAlertEngine.Type.DEMAND_TOUCHED)){
    MarketAlertEngine.Alert a=new MarketAlertEngine.Alert(type,tf.name(),100,now,"INFO","Arah pantulan belum terkonfirmasi","keluar zona",99,101);
    assertTrue(MarketAlertEngine.supportsPublication(a));
    assertTrue(MarketAlertEngine.alignsWithLive(a,99,now));
    assertTrue(MarketAlertEngine.alignsWithLive(a,101,now+15000));
    assertFalse(MarketAlertEngine.alignsWithLive(a,101.01,now));
    assertFalse(MarketAlertEngine.alignsWithLive(a,100,now+15001));
    assertFalse(MarketAlertEngine.alignsWithLive(a,Double.NaN,now));
    assertFalse(MarketAlertEngine.directionStillValid(a,null,100,now));
   }
  }
  assertFalse(MarketAlertEngine.insideZone(100,100,100));
  assertFalse(MarketAlertEngine.insideZone(100,101,99));
  assertFalse(MarketAlertEngine.insideZone(100,Double.NaN,101));
 }
 @Test public void missingZoneSnapshotNeverEmitsLivePosition(){
  MarketAlertEngine engine=new MarketAlertEngine();
  assertTrue(engine.evaluateLiveZones(null,100,1800000000000L).isEmpty());
  assertTrue(engine.evaluateLiveZones(null,Double.NaN,1800000000000L).isEmpty());
 }

 @Test public void earlyStructureIsScalpOnlyAndNeverConfirmedTrade(){
  for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values()){
   for(MarketAlertEngine.Type type:MarketAlertEngine.Type.values()){
    boolean expected=(tf.name().equals("M3")||tf.name().equals("M5")||tf.name().equals("M15"))&&(type==MarketAlertEngine.Type.BOS||type==MarketAlertEngine.Type.CHOCH);
    assertEquals(expected,MarketAlertEngine.supportsPublication(new MarketAlertEngine.Alert(type,tf.name(),100,1,"EARLY","Potensi bullish","invalid")));
   }
  }
 }
 @Test public void weightedStructureRequiresRealReactionAndHandlesContraryIndicators(){
  assertEquals(100,MarketAlertEngine.weightedScore(30,25,20,10,10,5));
  assertEquals(65,MarketAlertEngine.weightedScore(30,15,20,0,0,0));
  assertEquals(75,MarketAlertEngine.weightedScore(30,25,20,0,0,0));
  assertEquals(40,MarketAlertEngine.weightedScore(30,15,20,-10,-10,-5));
  assertEquals(0,MarketAlertEngine.weightedScore(0,25,20,10,10,5));
  assertEquals(0,MarketAlertEngine.weightedScore(30,25,0,10,10,5));
  assertEquals(0,MarketAlertEngine.weightedScore(30,26,20,10,10,5));
  assertEquals(65,MarketAlertEngine.weightedThreshold(com.xauusdpro99.data.candle.CandleTimeframe.M3));
  assertEquals(60,MarketAlertEngine.weightedThreshold(com.xauusdpro99.data.candle.CandleTimeframe.M5));
  assertEquals(60,MarketAlertEngine.weightedThreshold(com.xauusdpro99.data.candle.CandleTimeframe.M15));
 }
 @org.junit.Test public void zoneVisitSuppressedByCooldownRemainsEligible(){
  org.junit.Assert.assertFalse(MarketAlertEngine.zoneNoticeDue(false,1000L,1500L,1000L));
  org.junit.Assert.assertTrue(MarketAlertEngine.zoneNoticeDue(false,1000L,2000L,1000L));
  org.junit.Assert.assertFalse(MarketAlertEngine.zoneNoticeDue(true,1000L,3000L,1000L));
  org.junit.Assert.assertTrue(MarketAlertEngine.zoneNoticeDue(false,null,1000L,1000L));
  org.junit.Assert.assertFalse(MarketAlertEngine.zoneNoticeDue(false,1000L,999L,1000L));
 }
 @org.junit.Test public void scalpingNarrationDistinguishesLocalBreakAndPotentialReversal(){
  String bos=MarketAlertEngine.scalpingStructureNarration(MarketAlertEngine.Type.BOS);
  String choch=MarketAlertEngine.scalpingStructureNarration(MarketAlertEngine.Type.CHOCH);
  org.junit.Assert.assertTrue(bos.contains("kelanjutan arah lokal"));
  org.junit.Assert.assertTrue(choch.contains("potensi pembalikan"));
  org.junit.Assert.assertTrue(choch.contains("belum memastikan reversal tren besar"));
  org.junit.Assert.assertNotEquals(bos,choch);
 }
 @org.junit.Test public void opposingImpulseVetoIsSymmetricAndRequiresHeldBreak(){
  org.junit.Assert.assertTrue(MarketAlertEngine.oppositeImpulse(false,3667,3674,3671,3664,3675,6d));
  org.junit.Assert.assertFalse(MarketAlertEngine.oppositeImpulse(true,3667,3674,3671,3664,3675,6d));
  org.junit.Assert.assertFalse(MarketAlertEngine.oppositeImpulse(false,3667,3674,3671,3664,3670,6d));
  org.junit.Assert.assertTrue(MarketAlertEngine.oppositeImpulse(true,3674,3667,3676,3670,3666,6d));
  org.junit.Assert.assertFalse(MarketAlertEngine.oppositeImpulse(true,3674,3667,3676,3670,3671,6d));
  org.junit.Assert.assertFalse(MarketAlertEngine.oppositeImpulse(false,3670,3672,3671,3664,3673,6d));
  org.junit.Assert.assertFalse(MarketAlertEngine.oppositeImpulse(false,3667,3674,3671,3664,3675,null));
 }
 @Test public void scalpCounterEvidenceRejectsKnownOppositionNotMissingEvidence(){
  com.xauusdpro99.data.candle.CandleTimeframe[] core={com.xauusdpro99.data.candle.CandleTimeframe.M3,com.xauusdpro99.data.candle.CandleTimeframe.M5,com.xauusdpro99.data.candle.CandleTimeframe.M15};
  for(com.xauusdpro99.data.candle.CandleTimeframe tf:core){
   assertTrue(MarketAlertEngine.scalpCounterEvidence(tf,1,true));
   assertFalse(MarketAlertEngine.scalpCounterEvidence(tf,0,false));
   assertFalse(MarketAlertEngine.scalpCounterEvidence(tf,1,false));
  }
  assertTrue(MarketAlertEngine.scalpCounterEvidence(core[0],-1,false));
  assertTrue(MarketAlertEngine.scalpCounterEvidence(core[1],-1,false));
  assertFalse(MarketAlertEngine.scalpCounterEvidence(core[2],-1,false));
  assertFalse(MarketAlertEngine.scalpCounterEvidence(com.xauusdpro99.data.candle.CandleTimeframe.H1,-1,true));
 }
 @Test public void replayDirectionUsesFirstNarratedDirectionAndExcludesZoneInformation(){
  assertEquals(-1,MarketAlertEngine.alertDirection(new MarketAlertEngine.Alert(MarketAlertEngine.Type.BOS,"M5",100,1,"CONFIRMED","Potensi bearish; Potensi bullish","invalid")));
  assertEquals(1,MarketAlertEngine.alertDirection(new MarketAlertEngine.Alert(MarketAlertEngine.Type.CHOCH,"M3",100,1,"EARLY","Potensi bullish","invalid")));
  assertEquals(0,MarketAlertEngine.alertDirection(new MarketAlertEngine.Alert(MarketAlertEngine.Type.DEMAND_TOUCHED,"M5",100,1,"INFO","Potensi bullish","invalid")));
  assertEquals(-1,MarketAlertEngine.alertDirection(new MarketAlertEngine.Alert(MarketAlertEngine.Type.SELL_CONFIRMED,"M5",100,1,"CONFIRMED","score","invalid")));
 }
}
