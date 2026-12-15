package com.xauusdpro99.data.alert;
import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;
public class MarketAlertEngineTest {
 @Test public void alertCatalogContainsEveryRequiredEvent(){
  Set<MarketAlertEngine.Type> all=EnumSet.allOf(MarketAlertEngine.Type.class);
  assertEquals(23,all.size());
  for(MarketAlertEngine.Type t:MarketAlertEngine.Type.values())assertNotNull(t.name());
 }
 @Test public void staleInputCannotProduceAlerts(){
  MarketAlertEngine e=new MarketAlertEngine();
  MarketAlertEngine.Input in=new MarketAlertEngine.Input(Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyList(),System.currentTimeMillis());
  assertTrue(e.evaluate(in).isEmpty());
 }
 @Test public void cooldownIsFiveMinutes(){assertEquals(300000L,MarketAlertEngine.COOLDOWN_MS);}
 @Test public void monitoringScopeStartsAtM5(){
  for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values()){
   boolean expected=!java.util.Arrays.asList("M1","M2","M3").contains(tf.name());
   assertEquals(tf.name(),expected,MarketAlertEngine.supportsMonitoringTimeframe(tf.name()));
  }
  org.junit.Assert.assertFalse(MarketAlertEngine.supportsMonitoringTimeframe(null));
  assertFalse(MarketAlertEngine.supportsMonitoringTimeframe("M1/M2/M3/M5"));
 }
}
