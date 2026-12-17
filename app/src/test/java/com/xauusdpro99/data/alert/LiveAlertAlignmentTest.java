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

 @Test public void rejectsMalformedLiveBoundsAndNonConfirmedEventsAcrossAllFrames(){
  for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values()){
   for(double[] bounds:new double[][]{{Double.NaN,110},{95,Double.POSITIVE_INFINITY},{110,95},{100,100}}){
    MarketAlertEngine.Alert a=new MarketAlertEngine.Alert(MarketAlertEngine.Type.EMA_BULLISH_CROSSOVER,tf.name(),100,1000,"CONFIRMED","arah","invalidasi",bounds[0],bounds[1]);
    assertFalse(tf.name(),MarketAlertEngine.alignsWithLive(a,100,1000));
   }
   for(String status:new String[]{"ACTIVE","INFO","FAILED"}){
    MarketAlertEngine.Alert a=new MarketAlertEngine.Alert(MarketAlertEngine.Type.EMA_BULLISH_CROSSOVER,tf.name(),100,1000,status,"arah","invalidasi",95,110);
    assertFalse(tf.name(),MarketAlertEngine.alignsWithLive(a,100,1000));
   }
   MarketAlertEngine.Alert a=new MarketAlertEngine.Alert(MarketAlertEngine.Type.EMA_BEARISH_CROSSOVER,tf.name(),100,1000,"CONFIRMED","arah","invalidasi",95,110);
   for(double mid:new double[]{0,-1,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY})assertFalse(MarketAlertEngine.alignsWithLive(a,mid,1000));
  }
  assertFalse(MarketAlertEngine.alignsWithLive(null,100,1000));
 }
 @org.junit.Test public void scalpTargetRequiresExecutableRoomAfterSpread(){
  MarketAlertEngine.Alert up=new MarketAlertEngine.Alert(MarketAlertEngine.Type.BOS,"M3",100,1000,"CONFIRMED","Potensi bullish; Target berikutnya: 102.00","x",95,102);
  MarketAlertEngine.Alert down=new MarketAlertEngine.Alert(MarketAlertEngine.Type.BOS,"M15",100,1000,"CONFIRMED","Potensi bearish; Target berikutnya: 98.00","x",98,105);
  org.junit.Assert.assertTrue(MarketAlertEngine.alignsWithExecutableTarget(up,100,99.75,100.25,.5,1000));
  org.junit.Assert.assertFalse(MarketAlertEngine.alignsWithExecutableTarget(up,101.5,101.25,101.75,.5,1000));
  org.junit.Assert.assertTrue(MarketAlertEngine.alignsWithExecutableTarget(down,100,99.75,100.25,.5,1000));
  org.junit.Assert.assertFalse(MarketAlertEngine.alignsWithExecutableTarget(down,98.5,98.25,98.75,.5,1000));
  org.junit.Assert.assertFalse(MarketAlertEngine.alignsWithExecutableTarget(up,100,101d,99d,.5,1000));
  org.junit.Assert.assertFalse(MarketAlertEngine.alignsWithExecutableTarget(up,100,null,null,null,1000));
  org.junit.Assert.assertTrue(MarketAlertEngine.alignsWithExecutableTarget(up,100,99.75,100.25,null,1000));
 }
 @org.junit.Test public void combinedQuoteAgeNeverExceedsFifteenSeconds(){
  org.junit.Assert.assertTrue(MarketAlertEngine.quoteFreshForAlert(10d,1000,6000));
  org.junit.Assert.assertFalse(MarketAlertEngine.quoteFreshForAlert(10d,1000,6001));
  org.junit.Assert.assertTrue(MarketAlertEngine.quoteFreshForAlert(null,1000,16000));
  org.junit.Assert.assertFalse(MarketAlertEngine.quoteFreshForAlert(null,1000,16001));
  org.junit.Assert.assertFalse(MarketAlertEngine.quoteFreshForAlert(Double.NaN,1000,1000));
  org.junit.Assert.assertFalse(MarketAlertEngine.quoteFreshForAlert(-1d,1000,1000));
  org.junit.Assert.assertFalse(MarketAlertEngine.quoteFreshForAlert(0d,1000,999));
  org.junit.Assert.assertFalse(MarketAlertEngine.quoteFreshForAlert(0d,0,1000));
 }
}
