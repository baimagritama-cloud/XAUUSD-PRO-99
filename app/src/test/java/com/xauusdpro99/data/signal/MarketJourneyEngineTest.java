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

 @Test public void malformedLevelsCannotCreateSafetyOrDestinations()throws Exception{
  long now=1800000000000L;
  for(boolean buy:new boolean[]{true,false}){
   SupplyDemandEngine.ZoneType type=buy?SupplyDemandEngine.ZoneType.SUPPLY:SupplyDemandEngine.ZoneType.DEMAND;
   List<SupplyDemandEngine.Zone> bad=new ArrayList<>();
   for(double[] bounds:new double[][]{{2010,2020},{Double.NaN,1990},{2010,Double.POSITIVE_INFINITY},{-1,-2}}){
    bad.add(fixture(SupplyDemandEngine.Zone.class,"bad","M5",type,bounds[0],bounds[1],now-5000,0,SupplyDemandEngine.ZoneStatus.FRESH,0d,now,"fixture"));
   }
   MarketStructureEngine.Swing swing=fixture(MarketStructureEngine.Swing.class,buy?MarketStructureEngine.SwingType.SWING_HIGH:MarketStructureEngine.SwingType.SWING_LOW,MarketStructureEngine.Label.UNCLASSIFIED,buy?2010d:1990d,now-5000,now+1,1,3);
   MarketStructureEngine.Result m=fixture(MarketStructureEngine.Result.class,"M5",Collections.singletonList(swing),Collections.emptyList(),MarketStructureEngine.Trend.UNKNOWN,buy?swing:null,buy?null:swing,220,now,"VALID fixture");
   Map<CandleTimeframe,SupplyDemandEngine.Result> zones=new HashMap<>();
   zones.put(CandleTimeframe.M5,fixture(SupplyDemandEngine.Result.class,"M5",bad,Collections.emptyList(),now,"VALID fixture"));
   MarketJourneyEngine.Input in=new MarketJourneyEngine.Input(2000,1999.9,2000.1,.2,true,true,now,now,Collections.emptyMap(),Collections.emptyMap(),Collections.singletonMap(CandleTimeframe.M5,m),zones,Collections.emptyMap());
   MarketJourneyEngine engine=new MarketJourneyEngine();
   MarketJourneyEngine.Result actual=engine.analyze(in);
   assertTrue(actual.nearbyLevels.isEmpty());assertEquals(MarketJourneyEngine.Safety.UNKNOWN,actual.safety);
   SupplyDemandEngine.Zone good=fixture(SupplyDemandEngine.Zone.class,"good","M5",type,buy?2020d:1990d,buy?2010d:1980d,now-5000,0,SupplyDemandEngine.ZoneStatus.FRESH,0d,now,"fixture");
   zones.put(CandleTimeframe.M5,fixture(SupplyDemandEngine.Result.class,"M5",Collections.singletonList(good),Collections.emptyList(),now,"VALID fixture"));
   actual=engine.analyze(in);
   assertEquals(1,actual.nearbyLevels.size());assertEquals(MarketJourneyEngine.Safety.UNKNOWN,actual.safety);
   assertTrue(actual.safeArea.contains("ATR"));assertFalse(actual.safeArea.contains("N/A"));
  }
 }

 @Test public void isolatedStructureEventsRespectCausalTimestamp()throws Exception{
  long now=1800000000000L;
  for(MarketStructureEngine.EventType type:new MarketStructureEngine.EventType[]{
   MarketStructureEngine.EventType.BOS_BULLISH,MarketStructureEngine.EventType.BOS_BEARISH,
   MarketStructureEngine.EventType.CHOCH_BULLISH,MarketStructureEngine.EventType.CHOCH_BEARISH}){
   for(long ts:new long[]{0,now-1,now,now+1}){
    MarketStructureEngine.Event event=fixture(MarketStructureEngine.Event.class,type,2000d,2001d,ts,"fixture");
    MarketStructureEngine.Result m=fixture(MarketStructureEngine.Result.class,"M5",Collections.emptyList(),Collections.singletonList(event),MarketStructureEngine.Trend.CONSOLIDATION,null,null,220,now,"VALID fixture");
    MarketJourneyEngine.Result actual=new MarketJourneyEngine().analyze(new MarketJourneyEngine.Input(2000,1999.9,2000.1,.2,true,true,now,now,Collections.emptyMap(),Collections.emptyMap(),Collections.singletonMap(CandleTimeframe.M5,m),Collections.emptyMap(),Collections.emptyMap()));
    assertTrue(actual.dataValid);
    assertEquals(type+" timestamp="+ts,ts>0&&ts<=now?MarketJourneyEngine.PriceState.BREAKOUT:MarketJourneyEngine.PriceState.CONSOLIDATION,actual.state);
   }
  }
 }

 @Test public void breakoutTargetsMustBeBeyondConfirmationInBothDirections()throws Exception{
  long now=1800000000000L;
  com.xauusdpro99.data.candle.Candle candle=new com.xauusdpro99.data.candle.Candle("XAUUSD",CandleTimeframe.M5,now-300000,2000,2010,1990,2000,0,0,false,"test fixture",now);
  com.xauusdpro99.data.candle.CandleEngine.Snapshot snapshot=fixture(com.xauusdpro99.data.candle.CandleEngine.Snapshot.class,CandleTimeframe.M5,Collections.singletonList(candle),null,com.xauusdpro99.data.candle.CandleEngine.DataKind.AGGREGATED,com.xauusdpro99.data.candle.CandleEngine.SourceStatus.LIVE,"fixture",now,now-300000,0,0);
  for(boolean buy:new boolean[]{true,false}){
   SupplyDemandEngine.ZoneType type=buy?SupplyDemandEngine.ZoneType.SUPPLY:SupplyDemandEngine.ZoneType.DEMAND;
   SupplyDemandEngine.ZoneType opposite=buy?SupplyDemandEngine.ZoneType.DEMAND:SupplyDemandEngine.ZoneType.SUPPLY;
   SupplyDemandEngine.Zone origin=fixture(SupplyDemandEngine.Zone.class,"origin","M5",opposite,buy?1988d:2018d,buy?1985d:2015d,now-5000,0,SupplyDemandEngine.ZoneStatus.FRESH,0d,now,"fixture");
   SupplyDemandEngine.Zone wrong=fixture(SupplyDemandEngine.Zone.class,"wrong","M5",type,buy?2006d:1996d,buy?2004d:1994d,now-5000,0,SupplyDemandEngine.ZoneStatus.FRESH,0d,now,"fixture");
   SupplyDemandEngine.Zone equal=fixture(SupplyDemandEngine.Zone.class,"equal","M5",type,buy?2012d:1990d,buy?2010d:1988d,now-5000,0,SupplyDemandEngine.ZoneStatus.FRESH,0d,now,"fixture");
   SupplyDemandEngine.Zone good=fixture(SupplyDemandEngine.Zone.class,"good","M5",type,buy?2022d:1980d,buy?2020d:1978d,now-5000,0,SupplyDemandEngine.ZoneStatus.FRESH,0d,now,"fixture");
   Map<CandleTimeframe,SupplyDemandEngine.Result> zones=new HashMap<>();
   MarketJourneyEngine.Input in=new MarketJourneyEngine.Input(2000,1999.9,2000.1,.2,true,true,now,now,Collections.singletonMap(CandleTimeframe.M5,snapshot),Collections.emptyMap(),Collections.emptyMap(),zones,Collections.emptyMap());
   MarketJourneyEngine engine=new MarketJourneyEngine();
   zones.put(CandleTimeframe.M5,fixture(SupplyDemandEngine.Result.class,"M5",Arrays.asList(origin,wrong,equal,good),Collections.emptyList(),now,"VALID fixture"));
   MarketJourneyEngine.Result actual=engine.analyze(in);
   List<String> scenarios=buy?actual.bullishScenario:actual.bearishScenario;
   assertTrue(actual.dataValid);
   assertEquals("Expected origin and confirmation scenario",2,scenarios.size());
   String scenario=scenarios.get(1);
   assertTrue(scenario,scenario.endsWith(buy?"[2020.00–2022.00].":"[1978.00–1980.00]."));
   assertFalse(scenario,scenario.contains(buy?"[2004.00–2006.00]":"[1994.00–1996.00]"));
   assertFalse(scenario,scenario.contains(buy?"[2010.00–2012.00]":"[1988.00–1990.00]"));
   zones.put(CandleTimeframe.M5,fixture(SupplyDemandEngine.Result.class,"M5",Arrays.asList(origin,wrong,equal),Collections.emptyList(),now,"VALID fixture"));
   actual=engine.analyze(in);
   scenarios=buy?actual.bullishScenario:actual.bearishScenario;
   assertEquals("Expected scenario even without valid target",2,scenarios.size());
   scenario=scenarios.get(1);
   assertTrue(scenario,scenario.contains("Belum tersedia"));
  }
 }

}
