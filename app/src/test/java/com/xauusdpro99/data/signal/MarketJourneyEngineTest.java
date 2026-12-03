package com.xauusdpro99.data.signal;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.data.structure.*;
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

 private static <T>T fixture(Class<T> type,Object... args)throws Exception{
  for(java.lang.reflect.Constructor<?> c:type.getDeclaredConstructors())if(!c.isSynthetic()&&c.getParameterCount()==args.length){c.setAccessible(true);return type.cast(c.newInstance(args));}
  throw new AssertionError(type);
 }
 @Test public void newestConfirmedEventWinsRegardlessOfSourceOrder()throws Exception{
  long now=1800000000000L;
  for(boolean buy:new boolean[]{true,false}){
   MarketStructureEngine.Event bos=fixture(MarketStructureEngine.Event.class,buy?MarketStructureEngine.EventType.BOS_BULLISH:MarketStructureEngine.EventType.BOS_BEARISH,2000d,2001d,now-3000,"fixture");
   MarketStructureEngine.Event choch=fixture(MarketStructureEngine.Event.class,buy?MarketStructureEngine.EventType.CHOCH_BULLISH:MarketStructureEngine.EventType.CHOCH_BEARISH,2000d,2001d,now-2000,"fixture");
   MarketStructureEngine.Result m=fixture(MarketStructureEngine.Result.class,"M5",Collections.emptyList(),Arrays.asList(choch,bos),MarketStructureEngine.Trend.CONSOLIDATION,null,null,220,now,"VALID fixture");
   Map<CandleTimeframe,SupplyDemandEngine.Result> zones=new LinkedHashMap<>();
   MarketJourneyEngine engine=new MarketJourneyEngine();
   MarketJourneyEngine.Input in=new MarketJourneyEngine.Input(2000,1999.9,2000.1,.2,true,true,now,now,Collections.emptyMap(),Collections.emptyMap(),Collections.singletonMap(CandleTimeframe.M5,m),zones,Collections.emptyMap());
   assertEquals(MarketJourneyEngine.PriceState.BREAKOUT,engine.analyze(in).state);
   SupplyDemandEngine.Breakout retest=fixture(SupplyDemandEngine.Breakout.class,buy?SupplyDemandEngine.BreakoutType.RETEST_UP:SupplyDemandEngine.BreakoutType.RETEST_DOWN,2000d,2001d,now-1000,SupplyDemandEngine.RetestStatus.RETESTED_ACCEPTED,"fixture");
   SupplyDemandEngine.Breakout old=fixture(SupplyDemandEngine.Breakout.class,buy?SupplyDemandEngine.BreakoutType.VALID_UP:SupplyDemandEngine.BreakoutType.VALID_DOWN,2000d,2001d,now-4000,SupplyDemandEngine.RetestStatus.NONE,"fixture");
   zones.put(CandleTimeframe.M1,fixture(SupplyDemandEngine.Result.class,"M1",Collections.emptyList(),Collections.singletonList(old),now,"VALID fixture"));
   zones.put(CandleTimeframe.M5,fixture(SupplyDemandEngine.Result.class,"M5",Collections.emptyList(),Arrays.asList(retest,old),now,"VALID fixture"));
   assertEquals(MarketJourneyEngine.PriceState.RETEST,engine.analyze(in).state);
   SupplyDemandEngine.Breakout rejected=fixture(SupplyDemandEngine.Breakout.class,buy?SupplyDemandEngine.BreakoutType.RETEST_UP:SupplyDemandEngine.BreakoutType.RETEST_DOWN,2000d,2001d,now-1000,SupplyDemandEngine.RetestStatus.RETESTED_REJECTED,"fixture");
   zones.put(CandleTimeframe.M1,fixture(SupplyDemandEngine.Result.class,"M1",Collections.emptyList(),Collections.singletonList(rejected),now,"VALID fixture"));
   assertEquals(MarketJourneyEngine.PriceState.REJECTION,engine.analyze(in).state);
   zones.put(CandleTimeframe.M1,fixture(SupplyDemandEngine.Result.class,"M1",Collections.emptyList(),Collections.singletonList(rejected),now,"STALE"));
   assertEquals(MarketJourneyEngine.PriceState.RETEST,engine.analyze(in).state);
  }
 }
}
