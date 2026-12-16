package com.xauusdpro99.data.signal;
import org.junit.Test;import java.util.*;import static org.junit.Assert.*;
public class EntryRiskEngineTest {
 @Test public void waitOrNoTradeCannotProduceValidPlan(){long n=1800000000000L;
  SignalScoringEngine.Input empty=new SignalScoringEngine.Input(Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),true,true,n,n,2000,2000.2,.2,.8);
  SignalScoringEngine.Result s=new SignalScoringEngine().evaluateDirection(empty,SignalScoringEngine.Direction.BUY);
  EntryRiskEngine.Input in=new EntryRiskEngine.Input(s,Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),2000,2000.2,.2,2000.1,n,n,true,true);
  EntryRiskEngine.Result r=new EntryRiskEngine().calculate(in);assertFalse(r.valid);assertFalse(r.rejected.isEmpty());
 }
 @Test public void noRiskPlanCanBeCreatedFromMissingData(){assertTrue(Double.isNaN(new SignalScoringEngine().evaluateDirection(new SignalScoringEngine.Input(Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),false,false,0,0,Double.NaN,Double.NaN,Double.NaN,.8),SignalScoringEngine.Direction.SELL).entry));}

 @Test public void missingTechnicalLevelsNeverFabricateTargetsForEitherDirection(){
  long n=1800000000000L;
  for(SignalScoringEngine.Direction d:SignalScoringEngine.Direction.values()){
   SignalScoringEngine.Input empty=new SignalScoringEngine.Input(Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),true,true,n,n,2000,2000.2,.2,.8);
   SignalScoringEngine.Result s=new SignalScoringEngine().evaluateDirection(empty,d);
   EntryRiskEngine.Result result=new EntryRiskEngine().calculate(new EntryRiskEngine.Input(s,Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),2000,2000.2,.2,2000.1,n,n,true,true));
   assertFalse(result.valid);
   assertEquals(d==SignalScoringEngine.Direction.BUY?2000.2:2000,result.entry,1e-8);
   assertTrue(result.targets.isEmpty());
   assertTrue(Double.isNaN(result.sl));
   assertTrue(Double.isNaN(result.rr));
   assertTrue(Double.isNaN(result.atr));
  }
 }

 @Test public void technicalTargetsAreOrderedDistinctAndMeetMinimumRR(){
  for(SignalScoringEngine.Direction d:SignalScoringEngine.Direction.values()){
   double sign=d==SignalScoringEngine.Direction.BUY?1:-1;
   List<EntryRiskEngine.Level> levels=new ArrayList<>();
   for(double distance:new double[]{8,1,3,3.01,5,10})
    levels.add(new EntryRiskEngine.Level(2000+sign*distance,"M5","fixture swing"));
   List<EntryRiskEngine.Target> targets=EntryRiskEngine.selectTargets(levels,d,2000,2,.2);
   assertEquals(3,targets.size());
   double[] expected={3,5,8};
   for(int i=0;i<3;i++){
    assertEquals("TP"+(i+1),targets.get(i).label);
    assertEquals(2000+sign*expected[i],targets.get(i).price,1e-8);
    assertEquals(expected[i]/2,targets.get(i).rr,1e-8);
   }
  }
 }
 @Test public void insufficientTechnicalTargetsAreNotInvented(){
  List<EntryRiskEngine.Level> levels=Arrays.asList(new EntryRiskEngine.Level(2001,"M5","fixture"),new EntryRiskEngine.Level(2003,"M5","fixture"));
  List<EntryRiskEngine.Target> targets=EntryRiskEngine.selectTargets(levels,SignalScoringEngine.Direction.BUY,2000,2,.2);
  assertEquals(1,targets.size());
  assertEquals(1.5,targets.get(0).rr,1e-8);
 }
 @Test public void invalidAndWrongSideTargetsNeverPublish(){
  for(SignalScoringEngine.Direction d:SignalScoringEngine.Direction.values()){
   double sign=d==SignalScoringEngine.Direction.BUY?1:-1;
   List<EntryRiskEngine.Level> levels=Arrays.asList(new EntryRiskEngine.Level(Double.NaN,"M5","invalid"),new EntryRiskEngine.Level(Double.POSITIVE_INFINITY,"M5","invalid"),new EntryRiskEngine.Level(2000-sign*10,"M5","wrong side"),new EntryRiskEngine.Level(2000+sign*3,"M5","valid"));
   List<EntryRiskEngine.Target> targets=EntryRiskEngine.selectTargets(levels,d,2000,2,.2);
   assertEquals(1,targets.size());assertEquals(2000+sign*3,targets.get(0).price,1e-8);
   assertTrue(EntryRiskEngine.selectTargets(levels,d,2000,0,.2).isEmpty());
   assertTrue(EntryRiskEngine.selectTargets(levels,d,2000,Double.NaN,.2).isEmpty());
  }
 }
 @Test public void spreadMustMatchExecutableQuote(){
  assertTrue(EntryRiskEngine.spreadMatches(2000,2000.2,.2));
  assertTrue(EntryRiskEngine.spreadMatches(2000,2000,0));
  assertFalse(EntryRiskEngine.spreadMatches(2000,2000.2,.01));
  assertFalse(EntryRiskEngine.spreadMatches(2000,1999.9,.1));
  assertFalse(EntryRiskEngine.spreadMatches(2000,2000.2,Double.NaN));
  assertFalse(EntryRiskEngine.spreadMatches(2000,2010,10));
 }

 @Test public void invalidZoneSourcesCannotSupplyTargets() throws Exception {
  Class<com.xauusdpro99.data.structure.SupplyDemandEngine.Zone> zc=com.xauusdpro99.data.structure.SupplyDemandEngine.Zone.class;
  java.lang.reflect.Constructor<?> zctor=zc.getDeclaredConstructors()[0];zctor.setAccessible(true);
  Class<com.xauusdpro99.data.structure.SupplyDemandEngine.Result> rc=com.xauusdpro99.data.structure.SupplyDemandEngine.Result.class;
  java.lang.reflect.Constructor<?> rctor=rc.getDeclaredConstructors()[0];rctor.setAccessible(true);
  java.lang.reflect.Method targets=EntryRiskEngine.class.getDeclaredMethod("targets",EntryRiskEngine.Input.class,SignalScoringEngine.Direction.class,double.class,double.class);targets.setAccessible(true);
  long now=1800000000000L;
  for(SignalScoringEngine.Direction dir:SignalScoringEngine.Direction.values()){
   boolean buy=dir==SignalScoringEngine.Direction.BUY;
   Object zone=zctor.newInstance("fixture","M5",buy?com.xauusdpro99.data.structure.SupplyDemandEngine.ZoneType.SUPPLY:com.xauusdpro99.data.structure.SupplyDemandEngine.ZoneType.DEMAND,buy?2005d:1997d,buy?2003d:1995d,now-1000,0,com.xauusdpro99.data.structure.SupplyDemandEngine.ZoneStatus.FRESH,3d,now,"fixture");
   for(String validity:new String[]{"VALID CLOSED OHLC","STALE HISTORICAL CHART ONLY; VALID CLOSED OHLC","DATA NOT LIVE",null}){
    com.xauusdpro99.data.structure.SupplyDemandEngine.Result source=rc.cast(rctor.newInstance("M5",Collections.singletonList(zone),Collections.emptyList(),now,validity));
    EntryRiskEngine.Input input=new EntryRiskEngine.Input(null,Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.singletonMap(com.xauusdpro99.data.candle.CandleTimeframe.M5,source),Collections.emptyMap(),1999.9,2000.1,.2,2000,now,now,true,true);
    List<?> actual=(List<?>)targets.invoke(null,input,dir,2000d,2d);
    assertEquals(String.valueOf(validity), "VALID CLOSED OHLC".equals(validity)?1:0,actual.size());
   }
  }
 }
 @Test public void crossedOrInvalidRiskStopIsNeverExposed(){
  for(SignalScoringEngine.Direction d:SignalScoringEngine.Direction.values()){
   double sign=d==SignalScoringEngine.Direction.BUY?1:-1;
   assertEquals(2000-sign*2,EntryRiskEngine.directionalStop(d,2000,2000-sign*2),0);
   for(double stop:new double[]{2000,2000+sign*2,0,-1,Double.NaN,Double.POSITIVE_INFINITY})
    assertTrue(Double.isNaN(EntryRiskEngine.directionalStop(d,2000,stop)));
   assertTrue(Double.isNaN(EntryRiskEngine.directionalStop(d,Double.NaN,1998)));
  }
 }

 @Test public void targetSelectionFailsClosedForMissingDirectionOrInvalidSpread(){
  List<EntryRiskEngine.Level> levels=Arrays.asList(new EntryRiskEngine.Level(2003,"M5","fixture"),new EntryRiskEngine.Level(1997,"M5","fixture"));
  assertTrue(EntryRiskEngine.selectTargets(levels,null,2000,2,.2).isEmpty());
  for(SignalScoringEngine.Direction d:SignalScoringEngine.Direction.values()){
   assertTrue(EntryRiskEngine.selectTargets(null,d,2000,2,.2).isEmpty());
   for(double spread:new double[]{-1,Double.NaN,Double.POSITIVE_INFINITY,SignalScoringEngine.DEFAULT_MAX_SPREAD+1})
    assertTrue(EntryRiskEngine.selectTargets(levels,d,2000,2,spread).isEmpty());
   assertEquals(1,EntryRiskEngine.selectTargets(levels,d,2000,2,.2).size());
  }
 }
}
