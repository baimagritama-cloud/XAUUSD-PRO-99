package com.xauusdpro99.data.prediction;
import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.data.pattern.CandlePatternEngine;
import java.util.*;

/** Immutable forecast-only view; never passed to trade scoring or the market-alert ledger. */
public final class FastForecastLane {
 private FastForecastLane(){}
 private static final EnumSet<CandleTimeframe> FAST=EnumSet.of(CandleTimeframe.M1,CandleTimeframe.M2,CandleTimeframe.M3,CandleTimeframe.M5,CandleTimeframe.M15);
 private static final EnumSet<CandleTimeframe> CONTEXT=EnumSet.of(CandleTimeframe.M1,CandleTimeframe.M2,CandleTimeframe.M3,CandleTimeframe.M5,CandleTimeframe.M15,CandleTimeframe.H1,CandleTimeframe.H4);
 private static <V> Map<CandleTimeframe,V> copy(Map<CandleTimeframe,V> in,Set<CandleTimeframe> frames){
  EnumMap<CandleTimeframe,V> out=new EnumMap<>(CandleTimeframe.class);
  if(in!=null)for(CandleTimeframe tf:frames)if(in.containsKey(tf))out.put(tf,in.get(tf));
  return Collections.unmodifiableMap(out);
 }
 public static MarketAlertEngine.Input freeze(MarketAlertEngine.Input in){
  EnumMap<CandleTimeframe,List<CandlePatternEngine.Pattern>> patterns=new EnumMap<>(CandleTimeframe.class);
  if(in.patterns!=null)for(CandleTimeframe tf:FAST){List<CandlePatternEngine.Pattern> p=in.patterns.get(tf);if(p!=null)patterns.put(tf,Collections.unmodifiableList(new ArrayList<>(p)));}
  return new MarketAlertEngine.Input(copy(in.candles,CONTEXT),copy(in.indicators,CONTEXT),copy(in.structures,CONTEXT),copy(in.zones,FAST),Collections.unmodifiableMap(patterns),Collections.emptyList(),in.nowMs);
 }
}
