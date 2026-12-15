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
}
