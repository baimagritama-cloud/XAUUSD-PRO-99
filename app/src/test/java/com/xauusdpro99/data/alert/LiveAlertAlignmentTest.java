package com.xauusdpro99.data.alert;
import org.junit.Test;
import static org.junit.Assert.*;
public class LiveAlertAlignmentTest {
 @Test public void rejectsInvalidatedExpiredAndMissingBounds(){
  MarketAlertEngine.Alert a=new MarketAlertEngine.Alert(MarketAlertEngine.Type.EMA_BULLISH_CROSSOVER,"M3",100,1000,"CONFIRMED","Potensi bullish","",95,110);
  assertTrue(MarketAlertEngine.alignsWithLive(a,101,2000));
  assertFalse(MarketAlertEngine.alignsWithLive(a,95,2000));
  assertFalse(MarketAlertEngine.alignsWithLive(a,110,2000));
  assertFalse(MarketAlertEngine.alignsWithLive(a,101,181001));
  assertFalse(MarketAlertEngine.alignsWithLive(a,Double.NaN,2000));
 }
}
