package com.xauusdpro99.data.alert;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.structure.MarketStructureEngine;
import java.util.EnumMap;

/** Two consecutive closed bars must corroborate the same market regime. */
public final class TrendContinuationEngine {
 public enum State { UNKNOWN,BULLISH,BEARISH,SIDEWAYS }
 private static final class Seen { long bar; State state; Seen(long b,State s){bar=b;state=s;} }
 private final EnumMap<CandleTimeframe,Seen> seen=new EnumMap<>(CandleTimeframe.class);
 public State observe(CandleTimeframe tf,long bar,IndicatorEngine.Result i,MarketStructureEngine.Result m,double close){
  State state=i==null||m==null||i.validity!=IndicatorEngine.Validity.LIVE?State.UNKNOWN:
   classify(m.trend,i.adx14,i.plusDi14,i.minusDi14,i.ema20,i.ema50,close);
  Seen previous=seen.put(tf,new Seen(bar,state));
  return previous!=null&&bar>previous.bar&&bar-previous.bar==tf.durationMs&&previous.state==state?state:State.UNKNOWN;
 }
 static State classify(MarketStructureEngine.Trend trend,Double adx,Double plus,Double minus,Double e20,Double e50,double close){
  if(!finite(adx)||!finite(plus)||!finite(minus)||!finite(e20)||!finite(e50)||!Double.isFinite(close)||close<=0)return State.UNKNOWN;
  if(trend==MarketStructureEngine.Trend.BULLISH&&adx>=25&&plus>minus&&e20>e50&&close>e20)return State.BULLISH;
  if(trend==MarketStructureEngine.Trend.BEARISH&&adx>=25&&minus>plus&&e20<e50&&close<e20)return State.BEARISH;
  if(trend==MarketStructureEngine.Trend.CONSOLIDATION&&adx<20)return State.SIDEWAYS;
  return State.UNKNOWN;
 }
 private static boolean finite(Double n){return n!=null&&Double.isFinite(n)&&n>=0;}
}
