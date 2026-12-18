package com.xauusdpro99.data.alert;

import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.pattern.CandlePatternEngine;
import java.util.*;

/** Causal candle-1 OHLC context. No open candle, synthetic bar, or signal creation. */
public final class ClosedCandleReference {
 public enum Position { UNKNOWN, ABOVE_HIGH, BELOW_LOW, INSIDE, FLAT_RANGE }
 public enum Pressure { UNKNOWN, UP, DOWN, NEUTRAL }
 public static final class View {
  public final CandleTimeframe frame;public final Candle candle1,candle2,candle3;
  public final double midpoint,body,upperWick,lowerWick,tolerance;
  public final Pressure pressure;public final Position position;
  /** +1/-1 is live context, not standalone trend confirmation; zero is neutral/unavailable. */
  public final int liveBias;
  private View(CandleTimeframe tf,Candle one,Candle two,Candle three,double mid,double body,double upper,double lower,double tol,Pressure p,Position pos,int bias){
   frame=tf;candle1=one;candle2=two;candle3=three;midpoint=mid;this.body=body;upperWick=upper;lowerWick=lower;tolerance=tol;pressure=p;position=pos;liveBias=bias;
  }
  public boolean oppositeExtreme(boolean bull){return bull?position==Position.BELOW_LOW:position==Position.ABOVE_HIGH;}
  public boolean supports(boolean bull){return liveBias==(bull?1:-1);}
  public boolean opposes(boolean bull){return liveBias==(bull?-1:1);}
  public String summary(){
   if(candle1==null)return frame+" data belum cukup";
   String shape=pressure==Pressure.UP?"tekanan naik":pressure==Pressure.DOWN?"tekanan turun":"tekanan netral";
   String side=position==Position.ABOVE_HIGH?"harga di atas high":position==Position.BELOW_LOW?"harga di bawah low":position==Position.INSIDE?"harga dalam range":position==Position.FLAT_RANGE?"range candle datar":"harga belum valid";
   return frame+" "+shape+", "+side+(liveBias==0?"":liveBias>0?", respons naik":", respons turun");
  }
 }
 private static View missing(CandleTimeframe tf){return new View(tf,null,null,null,Double.NaN,Double.NaN,Double.NaN,Double.NaN,Double.NaN,Pressure.UNKNOWN,Position.UNKNOWN,0);}
 public static View read(CandleTimeframe tf,CandleEngine.Snapshot snap,List<CandlePatternEngine.Pattern> patterns,double price,long now){
  if(snap==null||snap.timeframe!=tf||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||snap.closed==null)return missing(tf);
  return fromClosed(tf,snap.closed,patterns,price,now);
 }
 /** Also used by deterministic tests; callers must verify source status before calling. */
 static View fromClosed(CandleTimeframe tf,List<Candle> bars,List<CandlePatternEngine.Pattern> patterns,double price,long now){
  if(tf==null||bars==null||now<=0)return missing(tf);
  Candle one=null,two=null,three=null;
  for(Candle b:bars){
   if(b==null||b.timeframe!=tf||b.isOpen||!b.isClosedAt(now)||!CandleEngine.isValid(b,now))continue;
   if(one==null||b.openTimeMs>one.openTimeMs){three=two;two=one;one=b;}
   else if(b.openTimeMs==one.openTimeMs)return missing(tf);
   else if(two==null||b.openTimeMs>two.openTimeMs){three=two;two=b;}
   else if(b.openTimeMs==two.openTimeMs)return missing(tf);
   else if(three==null||b.openTimeMs>three.openTimeMs)three=b;
   else if(b.openTimeMs==three.openTimeMs)return missing(tf);
  }
  if(one==null||now-one.closeTimeMs()>=tf.durationMs)return missing(tf);
  if(two==null||two.closeTimeMs()!=one.openTimeMs){two=null;three=null;}
  else if(three==null||three.closeTimeMs()!=two.openTimeMs)three=null;
  double range=one.high-one.low,mid=one.low+range/2,body=Math.abs(one.close-one.open),upper=one.high-Math.max(one.open,one.close),lower=Math.min(one.open,one.close)-one.low;
  double tol=Math.max(Math.abs(one.close)*.000001,range*.03);
  int shape=shape(one,two,three,range,body,upper,lower);
  int pattern=patternVote(tf,one,three,patterns,now);
  // Conflicting price formations remain neutral. No multiplication of correlated patterns.
  int closed=shape!=0&&pattern!=0&&shape!=pattern?0:shape!=0?shape:pattern;
  Pressure pressure=closed>0?Pressure.UP:closed<0?Pressure.DOWN:Pressure.NEUTRAL;
  Position pos=!Double.isFinite(price)||price<=0?Position.UNKNOWN:range<=0?Position.FLAT_RANGE:price>one.high+tol?Position.ABOVE_HIGH:price<one.low-tol?Position.BELOW_LOW:Position.INSIDE;
  int bias=pos==Position.ABOVE_HIGH?1:pos==Position.BELOW_LOW?-1:pos!=Position.INSIDE?0:
   closed>0&&price>Math.max(mid,Math.min(one.open,one.close))+tol?1:
   closed<0&&price<Math.min(mid,Math.max(one.open,one.close))-tol?-1:0;
  return new View(tf,one,two,three,mid,body,upper,lower,tol,pressure,pos,bias);
 }
 private static int shape(Candle one,Candle two,Candle three,double range,double body,double upper,double lower){
  if(!(range>0))return 0;
  double closePos=(one.close-one.low)/range;
  // Symmetric body/wick criteria. They describe pressure rather than declaring a reversal.
  if(lower>=range*.55&&lower>=2*body&&closePos>=.65)return 1;
  if(upper>=range*.55&&upper>=2*body&&closePos<=.35)return -1;
  if(body>=range*.55){if(one.close>one.open&&closePos>=.65)return 1;if(one.close<one.open&&closePos<=.35)return -1;}
  if(two!=null&&body>=range*.35){
   if(one.close>one.open&&two.close<two.open&&one.open<=two.close&&one.close>=two.open&&closePos>=.60)return 1;
   if(one.close<one.open&&two.close>two.open&&one.open>=two.close&&one.close<=two.open&&closePos<=.40)return -1;
  }
  if(three!=null&&body>=range*.30){
   if(one.close>one.open&&one.close>two.close&&two.close>three.close&&closePos>=.60)return 1;
   if(one.close<one.open&&one.close<two.close&&two.close<three.close&&closePos<=.40)return -1;
  }
  return 0;
 }
 private static int patternVote(CandleTimeframe tf,Candle one,Candle three,List<CandlePatternEngine.Pattern> patterns,long now){
  if(three==null||patterns==null)return 0;
  boolean up=false,down=false;
  for(CandlePatternEngine.Pattern p:patterns){
   if(p==null||!tf.name().equals(p.timeframe)||p.status==CandlePatternEngine.Status.INVALIDATED)continue;
   boolean formed=p.timestampMs==one.closeTimeMs()&&p.status==CandlePatternEngine.Status.LOCATION_CONFIRMED;
   boolean confirmed=p.status==CandlePatternEngine.Status.ENTRY_CONFIRMED&&p.confirmationTimestampMs==one.closeTimeMs()&&p.timestampMs<=p.confirmationTimestampMs&&p.confirmationTimestampMs<=now;
   if(!formed&&!confirmed)continue;
   up|=p.direction==CandlePatternEngine.Direction.BULLISH;down|=p.direction==CandlePatternEngine.Direction.BEARISH;
  }
  return (up?1:0)-(down?1:0);
 }
 private ClosedCandleReference(){}
}
