package com.xauusdpro99.data.signal;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import java.lang.reflect.Constructor;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.pattern.CandlePatternEngine;
import com.xauusdpro99.data.structure.*;
import static com.xauusdpro99.data.signal.SignalScoringEngine.Direction.*;
import static com.xauusdpro99.data.signal.SignalScoringEngine.Status.WAIT;
import static com.xauusdpro99.data.signal.SignalScoringEngine.Status.NO_TRADE;

/** Isolated module-output fixtures only. Never market data or live-feed acceptance. */
public class SignalPublicationIntegrationTest {
 private static final long NOW=1800000000000L;
 private static <T> T make(Class<T> type,Object... args) throws Exception {
  Constructor<?>[] cs=type.getDeclaredConstructors();
  for(Constructor<?> c:cs) if(c.getParameterCount()==args.length && !c.isSynthetic()){
   c.setAccessible(true);return type.cast(c.newInstance(args));
  }
  throw new AssertionError("Fixture constructor changed: "+type);
 }
 private static SignalScoringEngine.Input input(boolean buy,String fault,long timestamp) throws Exception {
  Map<CandleTimeframe,CandleEngine.Snapshot> candles=new EnumMap<>(CandleTimeframe.class);
  Map<CandleTimeframe,IndicatorEngine.Result> indicators=new EnumMap<>(CandleTimeframe.class);
  Map<CandleTimeframe,MarketStructureEngine.Result> structures=new EnumMap<>(CandleTimeframe.class);
  Map<CandleTimeframe,SupplyDemandEngine.Result> zones=new EnumMap<>(CandleTimeframe.class);
  Map<CandleTimeframe,List<CandlePatternEngine.Pattern>> patterns=new EnumMap<>(CandleTimeframe.class);
  IndicatorEngine.Bias bias=buy?IndicatorEngine.Bias.BULLISH:IndicatorEngine.Bias.BEARISH;
  for(CandleTimeframe tf:CandleTimeframe.values()){
   long end=NOW-NOW%tf.durationMs;
   List<Candle> bars=new ArrayList<>();
   for(int j=0;j<220;j++){
    double p=2000+(buy?1:-1)*(j-219)*.1;
    bars.add(new Candle("XAUUSD",tf,end-(220L-j)*tf.durationMs,p-.02,p+.2,p-.2,p,0,0,false,"unit fixture",NOW));
   }
   CandleEngine.Snapshot snap=make(CandleEngine.Snapshot.class,tf,bars,null,CandleEngine.DataKind.NATIVE,CandleEngine.SourceStatus.LIVE,"unit fixture",NOW,end-tf.durationMs,0,0);
   candles.put(tf,snap);
   indicators.put(tf,make(IndicatorEngine.Result.class,tf.name(),IndicatorEngine.Validity.LIVE,"fixture",NOW,220,
    buy?70d:30d,buy?101d:99d,30d,buy?30d:10d,buy?10d:30d,
    2000d,2000d,2000d,2000d,2000d,2000d,2000d,2000d,2000d,
    1d,1d,1d,2000d,2001d,2002d,2003d,1999d,1998d,1997d,
    Collections.emptyList(),Collections.emptyList(),bias,bias,IndicatorEngine.Strength.STRONG,IndicatorEngine.Volatility.NORMAL,
    2000d,buy?1997.4d:2002.6d,2000d,2000d));
   structures.put(tf,make(MarketStructureEngine.Result.class,tf.name(),Collections.emptyList(),Collections.emptyList(),
    fault.equals("structure")?MarketStructureEngine.Trend.UNKNOWN:buy?MarketStructureEngine.Trend.BULLISH:MarketStructureEngine.Trend.BEARISH,null,null,220,NOW,"VALID fixture"));
   List<SupplyDemandEngine.Zone> zz=new ArrayList<>();
   if(!fault.equals("location"))zz.add(make(SupplyDemandEngine.Zone.class,"loc",tf.name(),buy?SupplyDemandEngine.ZoneType.DEMAND:SupplyDemandEngine.ZoneType.SUPPLY,2001d,1999d,NOW,0,SupplyDemandEngine.ZoneStatus.FRESH,0d,NOW,"fixture"));
   if(!fault.equals("risk"))zz.add(make(SupplyDemandEngine.Zone.class,"target",tf.name(),buy?SupplyDemandEngine.ZoneType.SUPPLY:SupplyDemandEngine.ZoneType.DEMAND,buy?2011d:1990d,buy?2010d:1989d,NOW,0,SupplyDemandEngine.ZoneStatus.FRESH,10d,NOW,"fixture"));
   zones.put(tf,make(SupplyDemandEngine.Result.class,tf.name(),zz,Collections.emptyList(),NOW,"VALID fixture"));
  }
  Class<?> metrics=Class.forName(CandlePatternEngine.class.getName()+"$Metrics");
  Object m=make(metrics,1d,.5d,.5d,2d,.5d,1d,2d,fault.equals("entryRisk")?(buy?.8d:.2d):.5d);
  if(!fault.equals("pattern"))patterns.put(CandleTimeframe.M5,Collections.singletonList(make(CandlePatternEngine.Pattern.class,"fixture",buy?CandlePatternEngine.Direction.BULLISH:CandlePatternEngine.Direction.BEARISH,"M5",2000d,timestamp,"zone",100,fault.equals("entry")?CandlePatternEngine.Status.LOCATION_CONFIRMED:CandlePatternEngine.Status.ENTRY_CONFIRMED,"fixture",2001d,1999d,m)));
  if(fault.equals("candle"))candles.remove(CandleTimeframe.W1);
  if(fault.equals("indicator"))indicators.remove(CandleTimeframe.W1);
  if(fault.equals("structureMissing"))structures.remove(CandleTimeframe.H8);
  if(fault.equals("zoneMissing"))zones.remove(CandleTimeframe.H8);
  return new SignalScoringEngine.Input(candles,indicators,structures,zones,patterns,!fault.equals("connection"),!fault.equals("quote"),NOW-(fault.equals("age")?15001:0),NOW,2000d, fault.equals("spread")?2001d:2000.2,.2,.8);
 }
 @Test public void excludedEntryTimeframesCannotPublish() throws Exception {
  for(boolean buy:new boolean[]{true,false}) for(CandleTimeframe tf:new CandleTimeframe[]{CandleTimeframe.M1,CandleTimeframe.M2,CandleTimeframe.M3}){
   SignalScoringEngine.Input in=input(buy,"entryRisk",NOW-120000);
   in.patterns.clear();
   Object m=make(Class.forName(CandlePatternEngine.class.getName()+"$Metrics"),1d,.5d,.5d,2d,.5d,1d,2d,buy?.8d:.2d);
   in.patterns.put(tf,Collections.singletonList(make(CandlePatternEngine.Pattern.class,"fixture",buy?CandlePatternEngine.Direction.BULLISH:CandlePatternEngine.Direction.BEARISH,tf.name(),2000d,NOW-120000,"zone",100,CandlePatternEngine.Status.ENTRY_CONFIRMED,"fixture",2001d,1999d,m)));
   SignalScoringEngine.Result score=new SignalScoringEngine().evaluateDirection(in,buy?BUY:SELL);
   assertTrue(score.status==WAIT||score.status==NO_TRADE);
   assertFalse(plan(score,in,NOW).valid);
  }
 }
 @Test public void positivePublicationDuplicateAndNewSetup() throws Exception {
  for(boolean buy:new boolean[]{true,false}){
   SignalScoringEngine e=new SignalScoringEngine();
   SignalScoringEngine.Direction d=buy?BUY:SELL;
   SignalScoringEngine.Input in=input(buy,"",NOW-120000);
   SignalScoringEngine.Result first=e.evaluateDirection(in,d);
   assertEquals(first.rejectedReasons.toString(),100,first.totalScore);
   assertEquals(first.rejectedReasons.toString(),buy?SignalScoringEngine.Status.BUY:SignalScoringEngine.Status.SELL,first.status);
   SignalScoringEngine.Result duplicate=e.evaluateDirection(in,d);
   assertEquals(WAIT,duplicate.status);
   assertEquals(100,duplicate.totalScore);
   assertTrue(duplicate.rejectedReasons.stream().anyMatch(x->x.contains("duplikat")));
   SignalScoringEngine.Result next=e.evaluateDirection(input(buy,"",NOW-60000),d);
   assertNotEquals(first.setupKey,next.setupKey);
   assertEquals(first.status,next.status);
  }
 }
 @Test public void eachGateBlocksAndDoesNotConsumeSetup() throws Exception {
  String[] faults={"candle","indicator","structureMissing","zoneMissing","connection","quote","age","spread","pattern","location","structure","risk","entry"};
  String[] reasons={"W1: candle","W1: indikator","H8: struktur","H8: Supply/Demand","Tick/koneksi","Tick/koneksi","Tick/koneksi","Spread tidak layak","Pola kosong","Lokasi Supply/Demand","Struktur utama/setup","SL/TP tidak valid","Menunggu konfirmasi"};
  for(boolean buy:new boolean[]{true,false})for(int j=0;j<faults.length;j++){
   SignalScoringEngine e=new SignalScoringEngine();
   SignalScoringEngine.Direction d=buy?BUY:SELL;
   SignalScoringEngine.Result blocked=e.evaluateDirection(input(buy,faults[j],NOW-120000),d);
   assertTrue(faults[j],blocked.status==WAIT||blocked.status==NO_TRADE);
   final String reason=reasons[j];
   assertTrue(faults[j]+blocked.rejectedReasons,blocked.rejectedReasons.stream().anyMatch(x->x.startsWith(reason)));
   if(Arrays.asList("candle","indicator","structureMissing","zoneMissing","connection","quote","age","spread","risk","entry").contains(faults[j]))assertTrue(faults[j],blocked.totalScore>=85);
   assertEquals(buy?SignalScoringEngine.Status.BUY:SignalScoringEngine.Status.SELL,e.evaluateDirection(input(buy,"",NOW-120000),d).status);
  }
 }

 private static EntryRiskEngine.Result plan(SignalScoringEngine.Result score,SignalScoringEngine.Input in,long received){
  return new EntryRiskEngine().calculate(new EntryRiskEngine.Input(score,in.candles,in.indicators,in.structures,in.zones,in.patterns,in.bid,in.ask,in.spread,2000d,received,NOW,true,true));
 }
 @Test public void publishedSetupBindsRiskPlanAndRejectsReplacementOrStaleQuote() throws Exception {
  for(boolean buy:new boolean[]{true,false}){
   SignalScoringEngine.Direction dir=buy?BUY:SELL;
   SignalScoringEngine.Input in=input(buy,"entryRisk",NOW-120000);
   SignalScoringEngine.Result score=new SignalScoringEngine().evaluateDirection(in,dir);
   assertEquals(score.rejectedReasons.toString(),buy?SignalScoringEngine.Status.BUY:SignalScoringEngine.Status.SELL,score.status);
   EntryRiskEngine.Result actual=plan(score,in,NOW);
   assertTrue(actual.rejected.toString(),actual.valid);
   assertEquals(buy?2000.2:2000d,actual.entry,1e-8);
   assertEquals(.3d,actual.buffer,1e-8);
   assertEquals(buy?1998.7:2001.3,actual.sl,1e-8);
   assertEquals(1,actual.targets.size());
   assertEquals(buy?2010d:1990d,actual.targets.get(0).price,1e-8);
   assertEquals(Math.abs(actual.targets.get(0).price-actual.entry)/actual.risk,actual.rr,1e-8);
   assertTrue(actual.rr>=1.5);
   EntryRiskEngine.Result replaced=plan(score,input(buy,"entryRisk",NOW-60000),NOW);
   assertFalse(replaced.valid);
   assertTrue(replaced.rejected.stream().anyMatch(x->x.startsWith("Pola entry tidak ditemukan")));
   assertTrue(plan(score,in,NOW-15000).valid);
   EntryRiskEngine.Result stale=plan(score,in,NOW-15001);
   assertFalse(stale.valid);
   assertTrue(stale.rejected.stream().anyMatch(x->x.startsWith("Quote tidak LIVE")));
  }
 }

 @Test public void riskPlanIgnoresInvalidZoneAndSwingAndUsesThreeDistinctTargets() throws Exception {
  for(boolean buy:new boolean[]{true,false}){
   SignalScoringEngine.Direction dir=buy?BUY:SELL;
   SignalScoringEngine.Input in=input(buy,"entryRisk",NOW-120000);
   SignalScoringEngine.Result score=new SignalScoringEngine().evaluateDirection(in,dir);
   assertEquals(buy?SignalScoringEngine.Status.BUY:SignalScoringEngine.Status.SELL,score.status);
   // Replace pattern metadata only to exercise the structural-location fallback.
   Object metrics=make(Class.forName(CandlePatternEngine.class.getName()+"$Metrics"),1d,.5d,.5d,2d,.5d,1d,2d,buy?.8d:.2d);
   in.patterns.put(CandleTimeframe.M5,Collections.singletonList(make(CandlePatternEngine.Pattern.class,"fixture",buy?CandlePatternEngine.Direction.BULLISH:CandlePatternEngine.Direction.BEARISH,"M5",2000d,NOW-120000,"NO STRUCTURAL LOCATION",100,CandlePatternEngine.Status.ENTRY_CONFIRMED,"fixture",2001d,1999d,metrics)));
   SupplyDemandEngine.ZoneType loc=buy?SupplyDemandEngine.ZoneType.DEMAND:SupplyDemandEngine.ZoneType.SUPPLY;
   SupplyDemandEngine.ZoneType opp=buy?SupplyDemandEngine.ZoneType.SUPPLY:SupplyDemandEngine.ZoneType.DEMAND;
   in.zones.clear();
   List<SupplyDemandEngine.Zone> valid=new ArrayList<>();
   for(double distance:new double[]{10,15,20}){
    double price=2000+(buy?distance:-distance);
    valid.add(make(SupplyDemandEngine.Zone.class,"tp"+distance,"M5",opp,buy?price+1:price,buy?price:price-1,NOW,0,SupplyDemandEngine.ZoneStatus.FRESH,distance,NOW,"fixture"));
   }
   in.zones.put(CandleTimeframe.M5,make(SupplyDemandEngine.Result.class,"M5",valid,Collections.emptyList(),NOW,"VALID fixture"));
   SupplyDemandEngine.Zone wide=make(SupplyDemandEngine.Zone.class,"wide","M5",loc,buy?2001d:2004d,buy?1996d:1999d,NOW,0,SupplyDemandEngine.ZoneStatus.FRESH,0d,NOW,"fixture");
   in.zones.put(CandleTimeframe.M5,make(SupplyDemandEngine.Result.class,"M5",Collections.singletonList(wide),Collections.emptyList(),NOW,"STALE HISTORICAL CHART ONLY"));
   MarketStructureEngine.Swing swing=make(MarketStructureEngine.Swing.class,buy?MarketStructureEngine.SwingType.SWING_LOW:MarketStructureEngine.SwingType.SWING_HIGH,buy?MarketStructureEngine.Label.HL:MarketStructureEngine.Label.LH,buy?1998.8d:2001.4d,NOW-600000,NOW-300000,1,3);
   in.structures.put(CandleTimeframe.M5,make(MarketStructureEngine.Result.class,"M5",Collections.singletonList(swing),Collections.emptyList(),buy?MarketStructureEngine.Trend.BULLISH:MarketStructureEngine.Trend.BEARISH,buy?null:swing,buy?swing:null,220,NOW,"DATA NOT LIVE"));
   EntryRiskEngine.Result blocked=plan(score,in,NOW);
   assertFalse(blocked.valid);
   assertTrue(blocked.rejected.stream().anyMatch(x->x.startsWith("Lokasi entry tidak valid")));
   assertEquals(buy?1998.7:2001.3,blocked.sl,1e-8);
   in.zones.put(CandleTimeframe.M5,make(SupplyDemandEngine.Result.class,"M5",valid,Collections.emptyList(),NOW,"VALID fixture"));
   SupplyDemandEngine.Zone narrow=make(SupplyDemandEngine.Zone.class,"loc","H4",loc,2001d,1999d,NOW,0,SupplyDemandEngine.ZoneStatus.FRESH,0d,NOW,"fixture");
   in.zones.put(CandleTimeframe.H4,make(SupplyDemandEngine.Result.class,"H4",Collections.singletonList(narrow),Collections.emptyList(),NOW,"VALID fixture"));
   EntryRiskEngine.Result accepted=plan(score,in,NOW);
   assertTrue(accepted.rejected.toString(),accepted.valid);
   assertEquals(buy?1998.7:2001.3,accepted.sl,1e-8);
   assertEquals(3,accepted.targets.size());
   for(int i=0;i<3;i++){
    EntryRiskEngine.Target tp=accepted.targets.get(i);
    assertEquals("TP"+(i+1),tp.label);
    assertEquals(2000+(buy?1:-1)*(10+5*i),tp.price,1e-8);
    assertEquals(Math.abs(tp.price-accepted.entry)/accepted.risk,tp.rr,1e-8);
    assertTrue(tp.rr>=1.5);
   }
  }
 }

 @Test public void journeyScenariosUseDirectionalTargetsAndRejectInvalidSources() throws Exception {
  for(boolean buy:new boolean[]{true,false}){
   SignalScoringEngine.Input in=input(buy,"entryRisk",NOW-120000);
   MarketJourneyEngine engine=new MarketJourneyEngine();
   MarketJourneyEngine.Result j=engine.analyze(new MarketJourneyEngine.Input(2000d,in.bid,in.ask,in.spread,true,true,NOW,NOW,in.candles,in.indicators,in.structures,in.zones,in.patterns));
   assertTrue(j.dataValid);
   assertEquals(buy?"BULLISH":"BEARISH",j.mainDirection);
   assertTrue(j.nextDestination,j.nextDestination.contains(buy?"2010.00":"1990.00"));
   assertTrue(j.bullishScenario.stream().anyMatch(x->x.contains("Skenario BUY")));
   assertTrue(j.bearishScenario.stream().anyMatch(x->x.contains("Skenario SELL")));
   assertTrue(j.cancelBullish.contains("Demand bawah"));
   assertTrue(j.cancelBearish.contains("Supply atas"));
   assertEquals(MarketJourneyEngine.Safety.CAUTION,j.safety);
   for(double spread:new double[]{Double.NaN,-.2,.01}){
    MarketJourneyEngine.Result invalid=engine.analyze(new MarketJourneyEngine.Input(2000d,in.bid,in.ask,spread,true,true,NOW,NOW,in.candles,in.indicators,in.structures,in.zones,in.patterns));
    assertFalse(invalid.dataValid);assertTrue(invalid.nearbyLevels.isEmpty());
   }
   in.zones.put(CandleTimeframe.M1,make(SupplyDemandEngine.Result.class,"M1",in.zones.get(CandleTimeframe.M1).activeZones(),Collections.emptyList(),NOW,null));
   in.structures.put(CandleTimeframe.W1,make(MarketStructureEngine.Result.class,"W1",Collections.emptyList(),Collections.emptyList(),MarketStructureEngine.Trend.UNKNOWN,null,null,220,NOW,null));
   MarketJourneyEngine.Result remaining=engine.analyze(new MarketJourneyEngine.Input(2000d,in.bid,in.ask,in.spread,true,true,NOW,NOW,in.candles,in.indicators,in.structures,in.zones,in.patterns));
   assertTrue(remaining.dataValid);
   assertEquals(j.mainDirection,remaining.mainDirection);
   assertTrue(remaining.nearbyLevels.stream().noneMatch(x->x.timeframe.equals("M1")));
  }
 }

 @Test public void journeySafetyUsesAtrAndSpreadBoundariesInBothDirections() throws Exception {
  for(boolean buy:new boolean[]{true,false}){
   SignalScoringEngine.Input in=input(buy,"entryRisk",NOW-120000);
   in.zones.clear();
   in.structures.clear();
   MarketJourneyEngine engine=new MarketJourneyEngine();
   assertEquals(1d,in.indicators.get(CandleTimeframe.M5).atr14,1e-8);
   for(double spread:new double[]{.125,.5}){
    double threshold=Math.max(.5,2*spread);
    for(double distance:new double[]{0,threshold-.125,threshold,threshold+.125}){
     double edge=2000+(buy?distance:-distance);
     SupplyDemandEngine.Zone zone=make(SupplyDemandEngine.Zone.class,"safety","M5",buy?SupplyDemandEngine.ZoneType.SUPPLY:SupplyDemandEngine.ZoneType.DEMAND,buy?edge+1:edge,buy?edge:edge-1,NOW-5000,0,SupplyDemandEngine.ZoneStatus.FRESH,distance,NOW,"fixture");
     in.zones.put(CandleTimeframe.M5,make(SupplyDemandEngine.Result.class,"M5",Collections.singletonList(zone),Collections.emptyList(),NOW,"VALID fixture"));
     MarketJourneyEngine.Result j=engine.analyze(new MarketJourneyEngine.Input(2000,2000-spread/2,2000+spread/2,spread,true,true,NOW,NOW,in.candles,in.indicators,in.structures,in.zones,in.patterns));
     assertTrue(j.dataValid);
     assertEquals(distance,j.nearbyLevels.get(0).distance,1e-8);
     assertEquals("spread="+spread+" distance="+distance,distance<=threshold?MarketJourneyEngine.Safety.CAUTION:MarketJourneyEngine.Safety.SAFE,j.safety);
     assertTrue(j.safeArea.contains("bukan jaminan"));
    }
   }
   in.zones.clear();
   MarketJourneyEngine.Result noLevels=engine.analyze(new MarketJourneyEngine.Input(2000,1999.75,2000.25,.5,true,true,NOW,NOW,in.candles,in.indicators,in.structures,in.zones,in.patterns));
   assertTrue(noLevels.dataValid);assertEquals(MarketJourneyEngine.Safety.UNKNOWN,noLevels.safety);
  }
 }
 @Test public void journeyReusesClosedAnalysisButTracksNewQuoteAndRejectsExpiredQuote() throws Exception {
  for(boolean buy:new boolean[]{true,false}){
   SignalScoringEngine.Input in=input(buy,"entryRisk",NOW-120000);
   MarketJourneyEngine engine=new MarketJourneyEngine();
   for(double mid:new double[]{2000d,2000.5d,1999.5d}){
    MarketJourneyEngine.Result j=engine.analyze(new MarketJourneyEngine.Input(mid,mid-.125,mid+.125,.25,true,true,NOW,NOW,in.candles,in.indicators,in.structures,in.zones,in.patterns));
    assertTrue(j.dataValid);
    assertEquals(mid,j.currentPrice,1e-8);
   }
   MarketJourneyEngine.Result expired=engine.analyze(new MarketJourneyEngine.Input(2000d,1999.875,2000.125,.25,true,true,NOW-15001,NOW,in.candles,in.indicators,in.structures,in.zones,in.patterns));
   assertFalse(expired.dataValid);
  }
 }

 @Test public void alreadyPublishedTradeRechecksWithoutAllowingDuplicatePublication() throws Exception {
  for(boolean buy:new boolean[]{true,false}){
   SignalScoringEngine e=new SignalScoringEngine();
   SignalScoringEngine.Direction d=buy?BUY:SELL;
   SignalScoringEngine.Input in=input(buy,"",NOW-120000);
   SignalScoringEngine.Result first=e.evaluateDirection(in,d);
   SignalScoringEngine.Result duplicate=e.evaluateDirection(in,d);
   assertEquals(WAIT,duplicate.status);
   assertTrue(SignalScoringEngine.samePublishedSetupStillValid(first,duplicate,NOW));
   assertFalse(SignalScoringEngine.samePublishedSetupStillValid(duplicate,duplicate,NOW));
   assertFalse(SignalScoringEngine.samePublishedSetupStillValid(first,duplicate,NOW+15001));
   SignalScoringEngine.Result blocked=e.evaluateDirection(input(buy,"indicator",NOW-120000),d);
   assertFalse(SignalScoringEngine.samePublishedSetupStillValid(first,blocked,NOW));
   SignalScoringEngine.Result replacement=e.evaluateDirection(input(buy,"",NOW-60000),d);
   assertFalse(SignalScoringEngine.samePublishedSetupStillValid(first,replacement,NOW));
  }
 }
 @Test public void actualExecutableSideMustRetainOriginalTradeRiskGeometry() throws Exception {
  for(boolean buy:new boolean[]{true,false}){
   SignalScoringEngine.Input in=input(buy,"",NOW-120000);
   SignalScoringEngine.Result first=new SignalScoringEngine().evaluateDirection(in,buy?BUY:SELL);
   assertTrue(first.rejectedReasons.toString(),SignalScoringEngine.tradeQuoteStillValid(first,in.bid,in.ask,in.spread,NOW));
   assertFalse(SignalScoringEngine.tradeQuoteStillValid(first,null,in.ask,in.spread,NOW));
   assertFalse(SignalScoringEngine.tradeQuoteStillValid(first,in.ask,in.bid,in.spread,NOW));
   assertFalse(SignalScoringEngine.tradeQuoteStillValid(first,in.bid,in.ask,.81,NOW));
   assertFalse(SignalScoringEngine.tradeQuoteStillValid(first,in.bid,in.ask,Double.NaN,NOW));
   assertFalse(SignalScoringEngine.tradeQuoteStillValid(first,in.bid,in.ask,in.spread,NOW+15001));
   double middle=(first.stopLoss+first.target)/2;
   assertFalse(SignalScoringEngine.tradeQuoteStillValid(first,middle-.1,middle+.1,.2,NOW));
   assertFalse(SignalScoringEngine.tradeQuoteStillValid(first,first.target-.1,first.target+.1,.2,NOW));
   assertFalse(SignalScoringEngine.tradeQuoteStillValid(first,first.stopLoss-.1,first.stopLoss+.1,.2,NOW));
  }
 }
 @Test public void tradeAlertUsesScoredLevelsAndWithholdsAdverseOrInvalidatedSetup() throws Exception {
  for(boolean buy:new boolean[]{true,false}){
   SignalScoringEngine.Input in=input(buy,"",NOW-120000);
   SignalScoringEngine e=new SignalScoringEngine();
   SignalScoringEngine.Result original=e.evaluateDirection(in,buy?BUY:SELL);
   com.xauusdpro99.data.alert.MarketAlertEngine engine=new com.xauusdpro99.data.alert.MarketAlertEngine();
   com.xauusdpro99.data.alert.MarketAlertEngine.Input alertInput=new com.xauusdpro99.data.alert.MarketAlertEngine.Input(in.candles,in.indicators,in.structures,in.zones,in.patterns,Collections.singletonList(original),NOW);
   com.xauusdpro99.data.alert.MarketAlertEngine.Alert alert=null;
   for(com.xauusdpro99.data.alert.MarketAlertEngine.Alert a:engine.evaluate(alertInput))if(com.xauusdpro99.data.alert.MarketAlertEngine.isTradeAlert(a.type))alert=a;
   assertNotNull("Published scoring fixture must generate a bound trade alert",alert);
   assertEquals(Math.min(original.stopLoss,original.target),alert.liveLower,0);
   assertEquals(Math.max(original.stopLoss,original.target),alert.liveUpper,0);
   double mid=(in.bid+in.ask)/2;
   assertTrue(com.xauusdpro99.data.alert.MarketAlertEngine.alignsWithExecutableTarget(alert,mid,in.bid,in.ask,in.spread,NOW));
   assertTrue(com.xauusdpro99.data.alert.MarketAlertEngine.directionStillValid(alert,alertInput,mid,NOW));
   assertFalse(com.xauusdpro99.data.alert.MarketAlertEngine.directionStillValid(alert,alertInput,mid+(buy?-.5:.5),NOW));
   assertFalse(com.xauusdpro99.data.alert.MarketAlertEngine.directionStillValid(alert,alertInput,mid,NOW+15001));
   SignalScoringEngine.Result invalid=e.evaluateDirection(input(buy,"indicator",NOW-120000),buy?BUY:SELL);
   com.xauusdpro99.data.alert.MarketAlertEngine.Input invalidInput=new com.xauusdpro99.data.alert.MarketAlertEngine.Input(in.candles,in.indicators,in.structures,in.zones,in.patterns,Collections.singletonList(invalid),NOW);
   assertFalse(com.xauusdpro99.data.alert.MarketAlertEngine.directionStillValid(alert,invalidInput,mid,NOW));
  }
 }
}
