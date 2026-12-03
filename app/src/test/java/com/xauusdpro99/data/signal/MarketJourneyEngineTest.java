package com.xauusdpro99.data.signal;
import org.junit.Test;import java.util.*;import static org.junit.Assert.*;
public class MarketJourneyEngineTest {
 @Test public void invalidQuoteProducesUnknownAndNoInventedLevels(){MarketJourneyEngine.Result r=new MarketJourneyEngine().analyze(new MarketJourneyEngine.Input(Double.NaN,Double.NaN,Double.NaN,Double.NaN,false,false,0,1800000000000L,Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap()));
 assertFalse(r.dataValid);assertEquals(MarketJourneyEngine.PriceState.UNKNOWN,r.state);assertEquals(MarketJourneyEngine.Safety.UNKNOWN,r.safety);assertTrue(r.nearbyLevels.isEmpty());assertTrue(Double.isNaN(r.currentPrice));}

 @Test public void zoneFalseBreakoutIsRejectionInBothDirections() throws Exception {
  for(com.xauusdpro99.data.structure.SupplyDemandEngine.BreakoutType type:
   new com.xauusdpro99.data.structure.SupplyDemandEngine.BreakoutType[]{
    com.xauusdpro99.data.structure.SupplyDemandEngine.BreakoutType.FALSE_UP,
    com.xauusdpro99.data.structure.SupplyDemandEngine.BreakoutType.FALSE_DOWN}) {
   long now=1800000000000L;
   java.lang.reflect.Constructor<com.xauusdpro99.data.structure.SupplyDemandEngine.Breakout> event=
    com.xauusdpro99.data.structure.SupplyDemandEngine.Breakout.class.getDeclaredConstructor(
     com.xauusdpro99.data.structure.SupplyDemandEngine.BreakoutType.class,double.class,double.class,long.class,
     com.xauusdpro99.data.structure.SupplyDemandEngine.RetestStatus.class,String.class);
   event.setAccessible(true);
   com.xauusdpro99.data.structure.SupplyDemandEngine.Breakout e=event.newInstance(type,2000d,2000d,now-1000,
    com.xauusdpro99.data.structure.SupplyDemandEngine.RetestStatus.NONE,"test-only module output");
   java.lang.reflect.Constructor<com.xauusdpro99.data.structure.SupplyDemandEngine.Result> result=
    com.xauusdpro99.data.structure.SupplyDemandEngine.Result.class.getDeclaredConstructor(String.class,List.class,List.class,long.class,String.class);
   result.setAccessible(true);
   com.xauusdpro99.data.structure.SupplyDemandEngine.Result z=result.newInstance("M5",Collections.emptyList(),Collections.singletonList(e),now,"VALID CLOSED OHLC");
   MarketJourneyEngine.Result actual=new MarketJourneyEngine().analyze(new MarketJourneyEngine.Input(
    2000,1999.9,2000.1,.2,true,true,now-1000,now,Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),
    Collections.singletonMap(com.xauusdpro99.data.candle.CandleTimeframe.M5,z),Collections.emptyMap()));
   assertTrue(actual.dataValid);
   assertEquals(type.name(),MarketJourneyEngine.PriceState.REJECTION,actual.state);
  }
 }
}
