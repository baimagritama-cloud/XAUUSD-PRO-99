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
  Set<String> blocked=new HashSet<>(Arrays.asList("BULLISH_ALIGNMENT","BEARISH_ALIGNMENT","EMA_RETEST_SUCCESS","EMA_RETEST_FAILED","EMA_CROSSOVER_FAILED","SUPPLY_TOUCHED","DEMAND_TOUCHED"));
  for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values())
   for(MarketAlertEngine.Type type:MarketAlertEngine.Type.values())
    for(String status:Arrays.asList("CONFIRMED","ACTIVE","INFO","FAILED")){
     boolean small=Arrays.asList("M1","M2","M3").contains(tf.name());
     boolean legacy=Arrays.asList("BULLISH_REVERSAL_CONFIRMED","BEARISH_REVERSAL_CONFIRMED","BUY_CONFIRMED","SELL_CONFIRMED","NEWS_ALERT").contains(type.name());
     boolean expected=status.equals("CONFIRMED")&&!blocked.contains(type.name())&&!(small&&legacy);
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
}
