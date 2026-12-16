package com.xauusdpro99.data.alert;
import org.junit.Test;
import static org.junit.Assert.*;
public class LiveAlertAlignmentTest {
 @Test public void everyTimeframeRejectsExpiredFutureInvalidatedAndReachedTarget(){
  for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values()){
   for(MarketAlertEngine.Type type:new MarketAlertEngine.Type[]{MarketAlertEngine.Type.EMA_BULLISH_CROSSOVER,MarketAlertEngine.Type.EMA_BEARISH_CROSSOVER,MarketAlertEngine.Type.TREND_BULLISH_CONTINUATION,MarketAlertEngine.Type.TREND_BEARISH_CONTINUATION,MarketAlertEngine.Type.TREND_SIDEWAYS}){
    MarketAlertEngine.Alert a=new MarketAlertEngine.Alert(type,tf.name(),100,1000,"CONFIRMED","arah","invalidasi",95,110);
    assertTrue(tf+" "+type,MarketAlertEngine.alignsWithLive(a,100,1000+tf.durationMs));
    assertFalse(MarketAlertEngine.alignsWithLive(a,100,1001+tf.durationMs));
    assertFalse(MarketAlertEngine.alignsWithLive(a,100,999));
    assertFalse(MarketAlertEngine.alignsWithLive(a,95,1000));
    assertFalse(MarketAlertEngine.alignsWithLive(a,110,1000));
    assertFalse(MarketAlertEngine.alignsWithLive(a,Double.NaN,1000));
   }
  }
 }
 @Test public void rejectsInvalidatedExpiredAndMissingBounds(){
  MarketAlertEngine.Alert a=new MarketAlertEngine.Alert(MarketAlertEngine.Type.EMA_BULLISH_CROSSOVER,"M3",100,1000,"CONFIRMED","Potensi bullish","",95,110);
  assertTrue(MarketAlertEngine.alignsWithLive(a,101,2000));
  assertFalse(MarketAlertEngine.alignsWithLive(a,95,2000));
  assertFalse(MarketAlertEngine.alignsWithLive(a,110,2000));
  assertFalse(MarketAlertEngine.alignsWithLive(a,101,181001));
  assertFalse(MarketAlertEngine.alignsWithLive(a,Double.NaN,2000));
 }
}
