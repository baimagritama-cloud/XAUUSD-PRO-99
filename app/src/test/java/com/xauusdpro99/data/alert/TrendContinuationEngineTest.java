package com.xauusdpro99.data.alert;
import org.junit.Test;
import static org.junit.Assert.*;
import com.xauusdpro99.data.structure.MarketStructureEngine.Trend;
public class TrendContinuationEngineTest {
 @Test public void corroboration(){
  assertEquals(TrendContinuationEngine.State.BULLISH,TrendContinuationEngine.classify(Trend.BULLISH,30d,25d,10d,101d,100d,102));
  assertEquals(TrendContinuationEngine.State.BEARISH,TrendContinuationEngine.classify(Trend.BEARISH,30d,10d,25d,100d,101d,99));
  assertEquals(TrendContinuationEngine.State.SIDEWAYS,TrendContinuationEngine.classify(Trend.CONSOLIDATION,15d,15d,15d,100d,100d,100));
  assertEquals(TrendContinuationEngine.State.UNKNOWN,TrendContinuationEngine.classify(Trend.BULLISH,15d,25d,10d,101d,100d,102));
  assertEquals(TrendContinuationEngine.State.UNKNOWN,TrendContinuationEngine.classify(Trend.BULLISH,Double.NaN,25d,10d,101d,100d,102));
 }

 @Test public void requiresConsecutiveRegimeWithoutDuplicateOrOldBarCorruption(){
  TrendContinuationEngine e=new TrendContinuationEngine();
  com.xauusdpro99.data.candle.CandleTimeframe tf=com.xauusdpro99.data.candle.CandleTimeframe.M5;
  long at=1800000000000L,d=tf.durationMs;
  assertEquals(TrendContinuationEngine.State.UNKNOWN,e.observeState(tf,at,TrendContinuationEngine.State.BULLISH));
  assertEquals(TrendContinuationEngine.State.UNKNOWN,e.observeState(tf,at,TrendContinuationEngine.State.BEARISH));
  assertEquals(TrendContinuationEngine.State.UNKNOWN,e.observeState(tf,at-d,TrendContinuationEngine.State.BEARISH));
  assertEquals(TrendContinuationEngine.State.BULLISH,e.observeState(tf,at+d,TrendContinuationEngine.State.BULLISH));
  assertEquals(TrendContinuationEngine.State.UNKNOWN,e.observeState(tf,at+3*d,TrendContinuationEngine.State.BULLISH));
  assertEquals(TrendContinuationEngine.State.BULLISH,e.observeState(tf,at+4*d,TrendContinuationEngine.State.BULLISH));
  assertEquals(TrendContinuationEngine.State.UNKNOWN,e.observeState(tf,at+5*d,TrendContinuationEngine.State.SIDEWAYS));
  assertEquals(TrendContinuationEngine.State.SIDEWAYS,e.observeState(tf,at+6*d,TrendContinuationEngine.State.SIDEWAYS));
 }
 @Test public void invalidDomainAndTransitionBandNeverProduceRegime(){
  assertEquals(TrendContinuationEngine.State.UNKNOWN,TrendContinuationEngine.classify(Trend.BULLISH,101d,25d,10d,101d,100d,102));
  assertEquals(TrendContinuationEngine.State.UNKNOWN,TrendContinuationEngine.classify(Trend.BULLISH,30d,101d,10d,101d,100d,102));
  assertEquals(TrendContinuationEngine.State.UNKNOWN,TrendContinuationEngine.classify(Trend.BEARISH,30d,10d,25d,0d,101d,99));
  assertEquals(TrendContinuationEngine.State.UNKNOWN,TrendContinuationEngine.classify(Trend.CONSOLIDATION,20d,15d,15d,100d,100d,100));
  assertEquals(TrendContinuationEngine.State.UNKNOWN,TrendContinuationEngine.classify(Trend.BULLISH,24.999d,25d,10d,101d,100d,102));
 }
}
