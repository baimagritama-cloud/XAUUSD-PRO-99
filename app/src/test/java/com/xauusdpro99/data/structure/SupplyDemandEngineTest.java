package com.xauusdpro99.data.structure;
import com.xauusdpro99.data.candle.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class SupplyDemandEngineTest {
 static final long NOW=1_800_000_000_000L;
 private CandleEngine.Snapshot snap(double[][]v){List<Candle>b=new ArrayList<>();long end=Math.floorDiv(NOW,60_000L)*60_000L,start=end-v.length*60_000L;for(int i=0;i<v.length;i++)b.add(new Candle("XAUUSD",CandleTimeframe.M1,start+i*60_000L,v[i][0],v[i][1],v[i][2],v[i][3],0,0,false,"BiQuote OHLC REST",NOW));CandleEngine e=new CandleEngine(CandleTimeframe.M1);e.replaceFromServer(b,NOW,"TEST");return e.snapshot(NOW);}
 @Test public void detectsDemandFromBaseAndBullishDisplacement(){double[][]v=new double[20][4];for(int i=0;i<20;i++)v[i]=new double[]{100,101,99,100};v[15]=new double[]{100,101,99,100};v[16]=new double[]{100,101,99,100};v[17]=new double[]{100,105,100,104};v[18]=new double[]{104,106,103,105};v[19]=new double[]{105,106,104,105};SupplyDemandEngine.Result r=new SupplyDemandEngine().analyze(snap(v),105,NOW);boolean found=false;for(SupplyDemandEngine.Zone z:r.zones)if(z.type==SupplyDemandEngine.ZoneType.DEMAND){found=true;assertTrue(z.upper>=z.lower);assertEquals("M1",z.timeframe);assertTrue(z.confirmedAtMs>z.formedAtMs);assertTrue(z.confirmedAtMs<=NOW);}assertTrue(found);}
 @Test public void timeframePaletteIsStable(){assertEquals("#8000FF",SupplyDemandEngine.timeframeColor("H4",SupplyDemandEngine.ZoneType.DEMAND));assertEquals("#1677FF",SupplyDemandEngine.timeframeColor("D1",SupplyDemandEngine.ZoneType.SUPPLY));assertEquals("#FF4FA3",SupplyDemandEngine.timeframeColor("W1",SupplyDemandEngine.ZoneType.DEMAND));}
 @Test public void closedBreakInvalidatesZoneAndLaterRetestIsTimestamped(){
  double[][]v=new double[23][4];for(int i=0;i<v.length;i++)v[i]=new double[]{100,101,99,100};
  v[17]=new double[]{100,105,100,104};v[18]=new double[]{104,106,103,105};v[19]=new double[]{105,106,104,105};
  v[20]=new double[]{100,101,98,98.5};v[21]=new double[]{98.5,100,97,98};v[22]=new double[]{98,100,97,98};
  SupplyDemandEngine.Result r=new SupplyDemandEngine().analyze(snap(v),98,NOW);
  boolean invalid=false,retest=false;
  for(SupplyDemandEngine.Zone z:r.zones)if(z.type==SupplyDemandEngine.ZoneType.DEMAND&&z.status==SupplyDemandEngine.ZoneStatus.INVALIDATED)invalid=true;
  for(SupplyDemandEngine.Breakout e:r.breakouts)if(e.type==SupplyDemandEngine.BreakoutType.RETEST_DOWN&&e.retest==SupplyDemandEngine.RetestStatus.RETESTED_REJECTED)retest=true;
  assertTrue(invalid);assertTrue(retest);
 }

 @Test public void liveZoneEntryUsesQuoteNotLastCloseAndDoesNotAssertDirection(){
  for(boolean supply:new boolean[]{false,true}){
   double[][] v=new double[20][4];for(int j=0;j<v.length;j++)v[j]=new double[]{100,101,99,100};
   v[17]=new double[]{100,105,100,104};v[18]=new double[]{104,106,103,105};v[19]=new double[]{105,106,104,105};
   if(supply)for(int j=0;j<v.length;j++){double[] c=v[j];v[j]=new double[]{200-c[0],200-c[2],200-c[1],200-c[3]};}
   CandleEngine.Snapshot snapshot=snap(v);
   double outside=supply?95:105;
   SupplyDemandEngine.Result zones=new SupplyDemandEngine().analyze(snapshot,outside,NOW);
   com.xauusdpro99.data.alert.MarketAlertEngine engine=new com.xauusdpro99.data.alert.MarketAlertEngine();
   engine.setCooldownMinutes(0);
   com.xauusdpro99.data.alert.MarketAlertEngine.Input input=new com.xauusdpro99.data.alert.MarketAlertEngine.Input(
    Collections.singletonMap(CandleTimeframe.M1,snapshot),Collections.emptyMap(),Collections.emptyMap(),Collections.singletonMap(CandleTimeframe.M1,zones),Collections.emptyMap(),Collections.emptyList(),NOW);
   engine.evaluateLiveZones(input,outside,NOW);
   java.util.List<com.xauusdpro99.data.alert.MarketAlertEngine.Alert> alerts=engine.evaluateLiveZones(input,100,NOW+1);
   com.xauusdpro99.data.alert.MarketAlertEngine.Type expected=supply?com.xauusdpro99.data.alert.MarketAlertEngine.Type.SUPPLY_TOUCHED:com.xauusdpro99.data.alert.MarketAlertEngine.Type.DEMAND_TOUCHED;
   com.xauusdpro99.data.alert.MarketAlertEngine.Alert found=null;
   for(com.xauusdpro99.data.alert.MarketAlertEngine.Alert a:alerts)if(a.type==expected)found=a;
   assertNotNull(found);assertEquals("INFO",found.status);assertEquals(100d,found.price,0d);
   assertTrue(found.reason.contains(supply?"dari bawah":"dari atas"));assertFalse(found.reason.contains("Potensi bullish"));assertFalse(found.reason.contains("Potensi bearish"));
   assertTrue(com.xauusdpro99.data.alert.MarketAlertEngine.directionStillValid(found,input,100,NOW+1));
   assertFalse(com.xauusdpro99.data.alert.MarketAlertEngine.directionStillValid(found,input,outside,NOW+2));
   assertTrue(engine.evaluateLiveZones(input,100,NOW+2).isEmpty());
   // Failed or withheld durable claim: stay eligible, keep original entry side, bound retries.
   java.util.List<com.xauusdpro99.data.alert.MarketAlertEngine.Alert> retry=engine.evaluateLiveZones(input,100,NOW+5001);
   com.xauusdpro99.data.alert.MarketAlertEngine.Alert pending=retry.stream().filter(a->a.type==expected).findFirst().orElse(null);
   assertNotNull(pending);assertTrue(pending.reason.contains(supply?"dari bawah":"dari atas"));
   engine.acknowledgeLiveZoneClaim(pending,NOW+5002);
   assertTrue(engine.evaluateLiveZones(input,100,NOW+10002).isEmpty());
   engine.evaluateLiveZones(input,outside,NOW+10003);
   assertTrue(engine.evaluateLiveZones(input,100,NOW+10004).stream().anyMatch(a->a.type==expected));
  }
 }
 @Test public void retestDeadbandRemainsWaitingUntilClearClose(){
  for(SupplyDemandEngine.ZoneType zone:SupplyDemandEngine.ZoneType.values()){
   assertEquals(SupplyDemandEngine.RetestStatus.WAITING,SupplyDemandEngine.retestOutcome(zone,100,100,.1));
   assertEquals(SupplyDemandEngine.RetestStatus.WAITING,SupplyDemandEngine.retestOutcome(zone,100,100.05,.1));
   assertEquals(SupplyDemandEngine.RetestStatus.WAITING,SupplyDemandEngine.retestOutcome(zone,100,99.95,.1));
   assertEquals(zone==SupplyDemandEngine.ZoneType.SUPPLY?SupplyDemandEngine.RetestStatus.RETESTED_REJECTED:SupplyDemandEngine.RetestStatus.RETESTED_ACCEPTED,SupplyDemandEngine.retestOutcome(zone,100,100.2,.1));
   assertEquals(zone==SupplyDemandEngine.ZoneType.DEMAND?SupplyDemandEngine.RetestStatus.RETESTED_REJECTED:SupplyDemandEngine.RetestStatus.RETESTED_ACCEPTED,SupplyDemandEngine.retestOutcome(zone,100,99.8,.1));
  }
 }
}
