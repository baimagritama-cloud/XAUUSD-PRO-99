package com.xauusdpro99.data.alert;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.structure.MarketStructureEngine;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Closed-candle fixtures only; never live market evidence. */
public class TrendRegimeDeliveryTest {
 private static final long NOW=1800000000000L;
 private static final CandleTimeframe TF=CandleTimeframe.M5;
 private static CandleEngine.Snapshot snapshot(CandleTimeframe tf,long now,int count,boolean rising){
  long end=Math.floorDiv(now,tf.durationMs)*tf.durationMs;
  List<Candle> bars=new ArrayList<>();
  for(int j=0;j<count;j++){
   double price=rising?100-(count-1-j)*0.20:100;
   bars.add(new Candle("XAUUSD",tf,end-(count-j)*tf.durationMs,price,price+1,price-1,price,0,0,false,"BiQuote OHLC REST",now));
  }
  CandleEngine engine=new CandleEngine(tf);engine.replaceFromServer(bars,now,"TEST");return engine.snapshot(now);
 }
 private static MarketAlertEngine.Input fixture(long now,boolean rising){
  CandleEngine.Snapshot snap=snapshot(TF,now,220,rising),daily=snapshot(CandleTimeframe.D1,now,2,false);
  IndicatorEngine.Result i=new IndicatorEngine().calculate(snap,daily,now);
  MarketStructureEngine.Result m=new MarketStructureEngine().analyze(snap,now);
  assertEquals(IndicatorEngine.Validity.LIVE,i.validity);
  if(!rising){assertEquals(MarketStructureEngine.Trend.CONSOLIDATION,m.trend);assertTrue(i.adx14<20);}
  return new MarketAlertEngine.Input(Collections.singletonMap(TF,snap),Collections.singletonMap(TF,i),Collections.singletonMap(TF,m),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyList(),now);
 }
 private static MarketAlertEngine.Alert sideways(){
  return new MarketAlertEngine.Alert(MarketAlertEngine.Type.TREND_SIDEWAYS,TF.name(),100,NOW,"CONFIRMED","Pasar sideways","Regime berubah",99,101);
 }
 @Test public void sidewaysRequiresFreshSameClosedCandleAndLiveInsideRange(){
  MarketAlertEngine.Input in=fixture(NOW,false);
  MarketAlertEngine.Alert a=sideways();
  assertTrue(MarketAlertEngine.directionStillValid(a,in,100,NOW+1));
  assertFalse(MarketAlertEngine.directionStillValid(a,in,101,NOW+1));
  assertFalse(MarketAlertEngine.directionStillValid(a,in,98,NOW+1));
  assertFalse(MarketAlertEngine.directionStillValid(a,null,100,NOW+1));
  assertFalse(MarketAlertEngine.directionStillValid(a,fixture(NOW+TF.durationMs,false),100,NOW+TF.durationMs));
  assertFalse(MarketAlertEngine.directionStillValid(a,in,100,NOW+TF.durationMs+1));
 }
 @Test public void changedRegimeOrUnavailableAnalysisWithholdsInsideOldRange(){
  MarketAlertEngine.Input old=fixture(NOW,false),changed=fixture(NOW,true);
  assertTrue(MarketAlertEngine.directionStillValid(sideways(),old,100,NOW+1));
  assertFalse(MarketAlertEngine.directionStillValid(sideways(),changed,100,NOW+1));
  MarketAlertEngine.Input missing=new MarketAlertEngine.Input(old.candles,Collections.emptyMap(),old.structures,old.zones,old.patterns,old.signals,NOW);
  assertFalse(MarketAlertEngine.directionStillValid(sideways(),missing,100,NOW+1));
  long next=NOW+TF.durationMs;
  MarketAlertEngine.Input fresh=fixture(next,false);
  MarketAlertEngine.Alert newSideways=new MarketAlertEngine.Alert(MarketAlertEngine.Type.TREND_SIDEWAYS,TF.name(),100,next,"CONFIRMED","Pasar sideways","Regime berubah",99,101);
  MarketAlertEngine.Input mixed=new MarketAlertEngine.Input(fresh.candles,old.indicators,old.structures,fresh.zones,fresh.patterns,fresh.signals,next);
  assertTrue(MarketAlertEngine.directionStillValid(newSideways,fresh,100,next));
  assertFalse(MarketAlertEngine.directionStillValid(newSideways,mixed,100,next));
  MarketAlertEngine.Alert bullish=new MarketAlertEngine.Alert(MarketAlertEngine.Type.TREND_BULLISH_CONTINUATION,TF.name(),100,NOW,"CONFIRMED","Potensi bullish","Regime berubah",99,101);
  assertFalse(MarketAlertEngine.trendRegimeStillValid(bullish,old,100,NOW+1));
 }
}
