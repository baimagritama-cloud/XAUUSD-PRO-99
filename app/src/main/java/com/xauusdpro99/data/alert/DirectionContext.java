package com.xauusdpro99.data.alert;

import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.structure.SupplyDemandEngine;
import com.xauusdpro99.data.pattern.CandlePatternEngine;
import java.util.List;
import com.xauusdpro99.data.candle.CandleTimeframe;

/** Additional causal context for monitoring only; never creates a BUY/SELL or substitutes for the core direction gate. */
final class DirectionContext {
 static final class Evidence {
  final MarketAlertEngine.MonitoringRole role;
  final int support,conflict;
  final Double target;
  Evidence(MarketAlertEngine.MonitoringRole r,int s,int c,Double t){role=r;support=s;conflict=c;target=t;}
  boolean accepted(){return permits(role,support,conflict);}
  String summary(){return "Bukti tambahan mendukung "+support+", berlawanan "+conflict+(conflict>0?"; terdapat konflik indikator":"");}
 }
 static boolean permits(MarketAlertEngine.MonitoringRole role,int support,int conflict){
  // Local corrections may contradict slow indicators; main and long-term labels need positive net context.
  return role==MarketAlertEngine.MonitoringRole.MAIN_TREND||role==MarketAlertEngine.MonitoringRole.LONG_TERM
    ?support>conflict:true;
 }
 private static boolean valid(Double p){return p!=null&&Double.isFinite(p)&&p>0;}
 static int compare(Double left,Double right){return valid(left)&&valid(right)?Double.compare(left,right):0;}
 static int cloud(double price,Double a,Double b){
  if(!valid(price)||!valid(a)||!valid(b))return 0;
  return price>Math.max(a,b)?1:price<Math.min(a,b)?-1:0;
 }
 static Double nearest(Double current,Double candidate,double price,boolean bullish){
  if(!valid(price))return null;
  if(!valid(current)||(bullish?current<=price:current>=price))current=null;
  if(!valid(candidate)||(bullish?candidate<=price:candidate>=price))return current;
  if(current==null)return candidate;
  return bullish?Math.min(current,candidate):Math.max(current,candidate);
 }
 static int zoneVote(double price,double atr,double lower,double upper,boolean supply){
  if(!valid(price)||!valid(atr)||!valid(lower)||!valid(upper)||lower>upper)return 0;
  // Only a nearby zone matters. A supply zone above/around price is resistance and vice versa.
  if(supply&&price<=upper&&price>=lower-atr)return -1;
  if(!supply&&price>=lower&&price<=upper+atr)return 1;
  return 0;
 }
 // Supplemental monitoring weights only, independent of trade score.
 static int fastWeight(CandleTimeframe tf){return tf==CandleTimeframe.M1||tf==CandleTimeframe.M2||tf==CandleTimeframe.M3||tf==CandleTimeframe.M5?2:1;}
 static int slowWeight(CandleTimeframe tf){return tf.durationMs>=CandleTimeframe.M15.durationMs?2:1;}
 static int levelWeight(CandleTimeframe tf){return tf==CandleTimeframe.M3||tf==CandleTimeframe.M5||tf==CandleTimeframe.M15?2:1;}
 private static final class Votes {
  int support,conflict;final int direction;
  Votes(boolean bull){direction=bull?1:-1;}
  void add(int vote,int weight){if(vote==direction)support+=weight;else if(vote==-direction)conflict+=weight;}
 }
 static Evidence evaluate(MarketAlertEngine.MonitoringRole role,boolean bullish,IndicatorEngine.Result i,double price,long barClose,
                          SupplyDemandEngine.Result zones,List<CandlePatternEngine.Pattern> patterns){
  if(i==null||i.validity!=IndicatorEngine.Validity.LIVE||!valid(price))return new Evidence(role,0,0,null);
  Votes v=new Votes(bullish);
  CandleTimeframe tf=CandleTimeframe.valueOf(i.timeframe);
  int fastWeight=fastWeight(tf),slowWeight=slowWeight(tf),levelWeight=levelWeight(tf);
  v.add(compare(i.ema10,i.ema20),fastWeight);
  // Correlated long EMA conditions contribute one bounded group, not independent full votes.
  int slowTrend=compare(i.ema50,i.ema100)+compare(i.ema100,i.ema200)+compare(price,i.ema200);
  v.add(Integer.signum(slowTrend),slowWeight);
  v.add(compare(i.tenkan9,i.kijun26),fastWeight);
  v.add(cloud(price,i.cloudAtPriceA,i.cloudAtPriceB),slowWeight);
  v.add(compare(i.senkouA,i.senkouB52),1);
  v.add(compare(i.chikouSpan,i.chikouReferenceClose),slowWeight);
  v.add(compare(price,i.pivot),levelWeight);
  Double target=null;
  for(Double level:bullish?i.swingResistances:i.swingSupports)target=nearest(target,level,price,bullish);
  for(Double level:new Double[]{i.pivot,i.r1,i.r2,i.r3,i.s1,i.s2,i.s3})target=nearest(target,level,price,bullish);
  double atr=valid(i.atr14)?i.atr14:Double.NaN;
  boolean supportNear=false,resistanceNear=false;
  for(Double level:i.swingSupports)if(valid(level)&&level<=price&&price-level<=atr)supportNear=true;
  for(Double level:i.swingResistances)if(valid(level)&&level>=price&&level-price<=atr)resistanceNear=true;
  v.add((supportNear?1:0)-(resistanceNear?1:0),levelWeight);
  if(zones!=null&&i.timeframe.equals(zones.timeframe)&&zones.validity!=null&&zones.validity.startsWith("VALID CLOSED OHLC")){
   boolean supply=false,demand=false;
   for(SupplyDemandEngine.Zone z:zones.activeZones()){
    if(z.confirmedAtMs<=0||z.confirmedAtMs>barClose||!valid(z.lower)||!valid(z.upper)||z.lower>=z.upper)continue;
    boolean isSupply=z.type==SupplyDemandEngine.ZoneType.SUPPLY;
    int vote=zoneVote(price,atr,z.lower,z.upper,isSupply);
    supply|=vote<0;demand|=vote>0;
    if(bullish&&isSupply&&z.lower>price)target=nearest(target,z.lower,price,true);
    if(!bullish&&!isSupply&&z.upper<price)target=nearest(target,z.upper,price,false);
   }
   v.add((demand?1:0)-(supply?1:0),levelWeight);
  }
  if(role!=MarketAlertEngine.MonitoringRole.EARLY&&patterns!=null){
   boolean up=false,down=false;
   for(CandlePatternEngine.Pattern p:patterns)if(i.timeframe.equals(p.timeframe)&&p.status==CandlePatternEngine.Status.ENTRY_CONFIRMED&&p.confirmationTimestampMs==barClose){
    up|=p.direction==CandlePatternEngine.Direction.BULLISH;down|=p.direction==CandlePatternEngine.Direction.BEARISH;
   }
   v.add((up?1:0)-(down?1:0),levelWeight);
  }
  return new Evidence(role,v.support,v.conflict,target);
 }
}
