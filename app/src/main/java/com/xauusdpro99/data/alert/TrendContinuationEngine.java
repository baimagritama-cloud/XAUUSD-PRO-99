package com.xauusdpro99.data.alert;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.structure.MarketStructureEngine;
import java.util.EnumMap;

/** Two consecutive closed bars must corroborate the same market regime. */
public final class TrendContinuationEngine {
 public enum State { UNKNOWN,BULLISH,BEARISH,SIDEWAYS }
 private static final class Seen { final long bar;final State state; Seen(long b,State s){bar=b;state=s;} }
 private final EnumMap<CandleTimeframe,Seen> seen=new EnumMap<>(CandleTimeframe.class);
 public State observe(CandleTimeframe tf,long bar,IndicatorEngine.Result i,MarketStructureEngine.Result m,double close){
  long now=i==null||m==null?0:Math.max(i.updatedAtMs,m.updatedAtMs);
  return observe(tf,bar,i,m,close,now,i==null?0:i.closedBars);
 }
 public State observe(CandleTimeframe tf,long bar,IndicatorEngine.Result i,MarketStructureEngine.Result m,double close,long now,int closedBars){
  if(tf==null||bar<=0||bar>Long.MAX_VALUE-tf.durationMs)return State.UNKNOWN;
  long closedAt=bar+tf.durationMs;
  State state=i==null||m==null||i.updatedAtMs<closedAt||m.updatedAtMs<closedAt||now<closedAt?State.UNKNOWN:currentRegime(tf,i,m,close,now,closedBars);
  return observeState(tf,bar,state);
 }
 State observeState(CandleTimeframe tf,long bar,State state){
  if(tf==null||bar<=0||state==null)return State.UNKNOWN;
  Seen previous=seen.get(tf);
  // A duplicate or delayed bar must not erase the latest observation.
  if(previous!=null&&bar<=previous.bar)return State.UNKNOWN;
  seen.put(tf,new Seen(bar,state));
  return previous!=null&&bar-previous.bar==tf.durationMs&&previous.state==state?state:State.UNKNOWN;
 }
 static State currentRegime(CandleTimeframe tf,IndicatorEngine.Result i,MarketStructureEngine.Result m,double price,long now,int closedBars){
  if(tf==null||i==null||m==null||i.validity!=IndicatorEngine.Validity.LIVE||!tf.name().equals(i.timeframe)||!tf.name().equals(m.timeframe)||
   m.validity==null||!m.validity.startsWith("VALID CLOSED OHLC")||closedBars<=0||i.closedBars!=closedBars||m.closedBars!=closedBars||
   !fresh(i.updatedAtMs,now,tf.durationMs)||!fresh(m.updatedAtMs,now,tf.durationMs))return State.UNKNOWN;
  return classify(m.trend,i.adx14,i.plusDi14,i.minusDi14,i.ema20,i.ema50,price);
 }
 private static boolean fresh(long at,long now,long duration){return at>0&&now>=at&&now-at<=duration;}
 static State classify(MarketStructureEngine.Trend trend,Double adx,Double plus,Double minus,Double e20,Double e50,double close){
  if(!percent(adx)||!percent(plus)||!percent(minus)||!positive(e20)||!positive(e50)||!Double.isFinite(close)||close<=0)return State.UNKNOWN;
  if(trend==MarketStructureEngine.Trend.BULLISH&&adx>=25&&plus>minus&&e20>e50&&close>e20)return State.BULLISH;
  if(trend==MarketStructureEngine.Trend.BEARISH&&adx>=25&&minus>plus&&e20<e50&&close<e20)return State.BEARISH;
  if(trend==MarketStructureEngine.Trend.CONSOLIDATION&&adx<20)return State.SIDEWAYS;
  return State.UNKNOWN;
 }
 private static boolean percent(Double n){return n!=null&&Double.isFinite(n)&&n>=0&&n<=100;}
 private static boolean positive(Double n){return n!=null&&Double.isFinite(n)&&n>0;}
}
