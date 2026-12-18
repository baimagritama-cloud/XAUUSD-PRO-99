package com.xauusdpro99.data.alert;
import com.xauusdpro99.data.candle.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.alert.ClosedCandleReferenceTest.view;
public class ScalpCandleContextTest{
 private ClosedCandleReference.View missing(CandleTimeframe tf){return ClosedCandleReference.read(tf,null,null,110,1800000001000L);}
 @Test public void contradictoryH1AndM1VetoLaggingBearishMonitoring(){
  ClosedCandleReference.View h1=view(CandleTimeframe.H1,113,103,112,100,102);
  ClosedCandleReference.View m1=view(CandleTimeframe.M1,113,110,114,109,113);
  assertFalse(ScalpCandleContext.permits(false,missing(CandleTimeframe.H4),h1,missing(CandleTimeframe.M15),m1,0));
  assertTrue(ScalpCandleContext.permits(true,missing(CandleTimeframe.H4),h1,missing(CandleTimeframe.M15),m1,0));
  assertEquals(0,ScalpCandleContext.reconcile(1,false,h1));
  assertEquals(1,ScalpCandleContext.reconcile(1,true,h1));
 }
 @Test public void correctionsOnlyNeedExtraEvidenceWhenBothHigherExtremesOppose(){
  ClosedCandleReference.View h4=view(CandleTimeframe.H4,90,108,111,99,109),h1=view(CandleTimeframe.H1,90,104,110,98,107);
  ClosedCandleReference.View m15=view(CandleTimeframe.M15,90,87,92,86,91),m1=view(CandleTimeframe.M1,90,87,92,86,91);
  assertFalse(ScalpCandleContext.permits(true,h4,h1,m15,m1,0));
  assertTrue(ScalpCandleContext.permits(true,h4,h1,m15,m1,1));
  assertTrue(ScalpCandleContext.permits(true,missing(CandleTimeframe.H4),h1,missing(CandleTimeframe.M15),missing(CandleTimeframe.M1),0));
 }
 @Test public void missingReferenceDoesNotInventConfirmationOrBlockOrdinaryLocalAlerts(){
  assertEquals(0,ScalpCandleContext.reconcile(1,true,missing(CandleTimeframe.H1)));
  assertTrue(ScalpCandleContext.permits(false,missing(CandleTimeframe.H4),missing(CandleTimeframe.H1),missing(CandleTimeframe.M15),missing(CandleTimeframe.M1),0));
 }
 @Test public void actualSnapshotReferenceChangesWithPriceWithoutWaitingForNewCandle(){
  long closeAt=1800000000000L,now=closeAt+1000;
  CandleEngine engine=new CandleEngine(CandleTimeframe.H1);
  Candle one=new Candle("XAUUSD",CandleTimeframe.H1,closeAt-CandleTimeframe.H1.durationMs,103,112,100,102,0,0,false,"BiQuote OHLC REST",closeAt);
  engine.replaceFromServer(java.util.Collections.singletonList(one),now,"BiQuote OHLC REST");
  CandleEngine.Snapshot snap=engine.snapshot(now);
  assertEquals(CandleEngine.SourceStatus.LIVE,snap.sourceStatus);
  java.util.Map<CandleTimeframe,CandleEngine.Snapshot> snapshots=new java.util.EnumMap<>(CandleTimeframe.class);
  snapshots.put(CandleTimeframe.H1,snap);
  MarketAlertEngine.Input input=new MarketAlertEngine.Input(snapshots,java.util.Collections.emptyMap(),java.util.Collections.emptyMap(),null,null,null,now);
  ScalpCandleContext before=ScalpCandleContext.evaluate(input,101),after=ScalpCandleContext.evaluate(input,113);
  assertEquals(before.h1.candle1,after.h1.candle1);
  assertEquals(-1,before.h1.liveBias);assertEquals(1,after.h1.liveBias);
  assertEquals(HigherTimeframeContext.State.PARTIAL,MarketAlertEngine.higherTimeframeContext(input,false,113));
  assertTrue(after.summary().contains("harga di atas high"));
 }
}
