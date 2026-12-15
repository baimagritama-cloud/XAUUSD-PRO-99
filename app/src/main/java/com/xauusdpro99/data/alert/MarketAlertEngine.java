package com.xauusdpro99.data.alert;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.pattern.CandlePatternEngine;
import com.xauusdpro99.data.signal.SignalScoringEngine;
import com.xauusdpro99.data.structure.*;
import java.util.*;

/** Detects market events exclusively from validated closed candles. */
public final class MarketAlertEngine {
 public enum Type { EMA_BULLISH_CROSSOVER,EMA_BEARISH_CROSSOVER,BULLISH_ALIGNMENT,BEARISH_ALIGNMENT,EMA_RETEST_SUCCESS,EMA_RETEST_FAILED,EMA_CROSSOVER_FAILED,BREAK_SUPPORT,BREAK_RESISTANCE,BREAKOUT_SUPPLY,BREAKOUT_DEMAND,FALSE_BREAKOUT,BOS,CHOCH,BULLISH_REVERSAL_CONFIRMED,BEARISH_REVERSAL_CONFIRMED,BUY_CONFIRMED,SELL_CONFIRMED,SUPPLY_TOUCHED,DEMAND_TOUCHED,RETEST,REJECTION,TREND_BULLISH_CONTINUATION,TREND_BEARISH_CONTINUATION,TREND_SIDEWAYS,NEWS_ALERT }
 public static boolean supportsMonitoringTimeframe(String name){
  if(name==null)return false;
  try{return CandleTimeframe.valueOf(name).durationMs>=CandleTimeframe.M5.durationMs;}catch(IllegalArgumentException ex){return false;}
 }
 public static boolean supportsPublication(Alert a){
  if(a==null||!"CONFIRMED".equals(a.status))return false;
  boolean cross=a.type==Type.EMA_BULLISH_CROSSOVER||a.type==Type.EMA_BEARISH_CROSSOVER;
  if(cross)return "M3".equals(a.timeframe)||supportsMonitoringTimeframe(a.timeframe);
  if(!supportsMonitoringTimeframe(a.timeframe))return false;
  switch(a.type){
   case BULLISH_ALIGNMENT:case BEARISH_ALIGNMENT:case EMA_RETEST_SUCCESS:case EMA_RETEST_FAILED:case EMA_CROSSOVER_FAILED:case SUPPLY_TOUCHED:case DEMAND_TOUCHED:return false;
   default:return true;
  }
 }
 public static boolean alignsWithLive(Alert a,double mid,long now){
  if(!supportsPublication(a)||!Double.isFinite(mid)||mid<=0||now<a.timestampMs)return false;
  if(now-a.timestampMs>CandleTimeframe.valueOf(a.timeframe).durationMs)return false;
  return Double.isFinite(a.liveLower)&&Double.isFinite(a.liveUpper)&&mid>a.liveLower&&mid<a.liveUpper;
 }
 public static final long COOLDOWN_MS=300000L;
 public static final class Alert { public final Type type; public final String timeframe,status,reason,invalidation; public final double price; public final long timestampMs; public final double liveLower,liveUpper;
  Alert(Type t,String f,double p,long ts,String s,String r,String v){this(t,f,p,ts,s,r,v,Double.NaN,Double.NaN);}
  Alert(Type t,String f,double p,long ts,String s,String r,String v,double lo,double hi){type=t;timeframe=f;price=p;timestampMs=ts;status=s;reason=r;invalidation=v;liveLower=lo;liveUpper=hi;} }
 public static final class Input {
  public final Map<CandleTimeframe,CandleEngine.Snapshot> candles; public final Map<CandleTimeframe,IndicatorEngine.Result> indicators;
  public final Map<CandleTimeframe,MarketStructureEngine.Result> structures; public final Map<CandleTimeframe,SupplyDemandEngine.Result> zones;
  public final Map<CandleTimeframe,List<CandlePatternEngine.Pattern>> patterns; public final List<SignalScoringEngine.Result> signals; public final long nowMs;
  public Input(Map<CandleTimeframe,CandleEngine.Snapshot> c,Map<CandleTimeframe,IndicatorEngine.Result> i,Map<CandleTimeframe,MarketStructureEngine.Result>s,
   Map<CandleTimeframe,SupplyDemandEngine.Result>z,Map<CandleTimeframe,List<CandlePatternEngine.Pattern>>p,List<SignalScoringEngine.Result>g,long n){
   candles=c;indicators=i;structures=s;zones=z;patterns=p;signals=g;nowMs=n;
  }
 }
 private final Map<String,Long> processed=new HashMap<>(),emitted=new HashMap<>();
 private long cooldownMs=COOLDOWN_MS;
 public synchronized void setCooldownMinutes(int minutes){cooldownMs=Math.max(0,Math.min(1440,minutes))*60000L;}
 private final TrendContinuationEngine trendEngine=new TrendContinuationEngine();
 private final Map<String,Cross> pending=new HashMap<>();
 private static final class Cross {final boolean bull;final long time;Cross(boolean b,long t){bull=b;time=t;}}
 public synchronized List<Alert> evaluate(Input in){
  if(in==null||in.candles==null)return Collections.emptyList(); List<Alert> out=new ArrayList<>();
  for(CandleTimeframe tf:CandleTimeframe.values()){
   if(tf!=CandleTimeframe.M3&&!supportsMonitoringTimeframe(tf.name()))continue;
   CandleEngine.Snapshot s=in.candles.get(tf); if(s==null||s.sourceStatus!=CandleEngine.SourceStatus.LIVE)continue;
   List<Candle>b=new ArrayList<>();for(Candle c:s.closed)if(c!=null&&!c.isOpen&&c.timeframe==tf&&c.isClosedAt(in.nowMs)&&CandleEngine.isValid(c,in.nowMs))b.add(c);
   b.sort(Comparator.comparingLong(c->c.openTimeMs));if(b.size()<51)continue;
   Candle c=b.get(b.size()-1);String tfName=tf.name(),key=tfName+":"+c.openTimeMs;
   if(processed.containsKey(tfName)&&processed.get(tfName)>=c.openTimeMs)continue;processed.put(tfName,c.openTimeMs);
   double e20=ema(b,b.size(),20),e50=ema(b,b.size(),50),p20=ema(b,b.size()-1,20),p50=ema(b,b.size()-1,50);
   boolean up=p20<=p50&&e20>e50,down=p20>=p50&&e20<e50;
   if(up){emit(out,key,Type.EMA_BULLISH_CROSSOVER,tfName,c.close,c.closeTimeMs(),"CONFIRMED","Garis EMA 20 cross ke atas EMA 50 pada candle tertutup","Close kembali di bawah EMA50",in.nowMs);pending.put(tfName,new Cross(true,c.closeTimeMs()));}
   if(down){emit(out,key,Type.EMA_BEARISH_CROSSOVER,tfName,c.close,c.closeTimeMs(),"CONFIRMED","Garis EMA 20 cross ke bawah EMA 50 pada candle tertutup","Close kembali di atas EMA50",in.nowMs);pending.put(tfName,new Cross(false,c.closeTimeMs()));}
   if(tf==CandleTimeframe.M3)continue;
   if(e20>e50&&c.close>e20)emit(out,key,Type.BULLISH_ALIGNMENT,tfName,c.close,c.closeTimeMs(),"ACTIVE","EMA20 > EMA50 dan close > EMA20","EMA20 cross kembali ke bawah EMA50",in.nowMs);
   if(e20<e50&&c.close<e20)emit(out,key,Type.BEARISH_ALIGNMENT,tfName,c.close,c.closeTimeMs(),"ACTIVE","EMA20 < EMA50 dan close < EMA20","EMA20 cross kembali ke atas EMA50",in.nowMs);
   Cross x=pending.get(tfName);if(x!=null){long age=c.closeTimeMs()-x.time;
    if(age>0&&age<=3*tf.durationMs&&((x.bull&&e20<e50)||(!x.bull&&e20>e50))){emit(out,key,Type.EMA_CROSSOVER_FAILED,tfName,c.close,c.closeTimeMs(),"FAILED","Urutan EMA berbalik dalam tiga candle tertutup","EMA ordering kembali searah crossover awal",in.nowMs);pending.remove(tfName);}
    else if(age>3*tf.durationMs)pending.remove(tfName);}
   double atr=atr(b),tol=Math.max(atr*.05,c.close*.000001);boolean t20=c.low<=e20+tol&&c.high>=e20-tol,t50=c.low<=e50+tol&&c.high>=e50-tol;
   if(t20||t50){double ref=t20?e20:e50;boolean bullish=e20>e50; String approach=approach(b.get(b.size()-2).close,t20?p20:p50,t20?p20:p50);
    boolean reject=bullish?c.close>ref+tol&&lower(c)>=body(c)*.8:c.close<ref-tol&&upper(c)>=body(c)*.8;
    boolean fail=bullish?c.close<ref-tol:c.close>ref+tol;
    if(reject)emit(out,key,Type.EMA_RETEST_SUCCESS,tfName,c.close,c.closeTimeMs(),"CONFIRMED","Sentuh EMA"+(t20?"20":"50")+", "+approach+", wick rejection dan close kembali searah alignment; Potensi "+(bullish?"bullish":"bearish"),bullish?"Close di bawah EMA50":"Close di atas EMA50",in.nowMs);
    else if(fail)emit(out,key,Type.EMA_RETEST_FAILED,tfName,c.close,c.closeTimeMs(),"CONFIRMED","Close candle menembus EMA retest ke sisi berlawanan; "+approach+"; Potensi arah belum terkonfirmasi",bullish?"Close di bawah EMA50":"Close di atas EMA50",in.nowMs);
   }
   IndicatorEngine.Result ind=in.indicators==null?null:in.indicators.get(tf);
   if(ind!=null&&ind.validity==IndicatorEngine.Validity.LIVE){Double sup=below(ind.swingSupports,b.get(b.size()-2).close+tol),res=above(ind.swingResistances,b.get(b.size()-2).close-tol);
    if(sup!=null&&b.get(b.size()-2).close>=sup-tol&&c.close<sup-tol)emit(out,key,Type.BREAK_SUPPORT,tfName,c.close,c.closeTimeMs(),"CONFIRMED","Close menembus swing support terdekat","Close kembali di atas "+fmt(sup),in.nowMs);
    if(res!=null&&b.get(b.size()-2).close<=res+tol&&c.close>res+tol)emit(out,key,Type.BREAK_RESISTANCE,tfName,c.close,c.closeTimeMs(),"CONFIRMED","Close menembus swing resistance terdekat","Close kembali di bawah "+fmt(res),in.nowMs);
   }
   MarketStructureEngine.Result ms=in.structures==null?null:in.structures.get(tf);
   TrendContinuationEngine.State trend=trendEngine.observe(tf,c.openTimeMs,ind,ms,c.close);
   if(trend!=TrendContinuationEngine.State.UNKNOWN){
    Type t=trend==TrendContinuationEngine.State.BULLISH?Type.TREND_BULLISH_CONTINUATION:trend==TrendContinuationEngine.State.BEARISH?Type.TREND_BEARISH_CONTINUATION:Type.TREND_SIDEWAYS;
    String reason=trend==TrendContinuationEngine.State.BULLISH?"Trend bullish masih berlanjut; Potensi bullish":trend==TrendContinuationEngine.State.BEARISH?"Trend bearish masih berlanjut; Potensi bearish":"Market sedang dalam kondisi sideways; arah breakout belum terkonfirmasi";
    emit(out,key,t,tfName,c.close,c.closeTimeMs(),"CONFIRMED",reason,"Struktur atau indikator tidak lagi mendukung kondisi ini",in.nowMs);
   }
   if(ms!=null)for(MarketStructureEngine.Event e:ms.events)if(e.timestampMs==c.closeTimeMs()){
    if(e.type==MarketStructureEngine.EventType.BOS_BULLISH||e.type==MarketStructureEngine.EventType.BOS_BEARISH)emit(out,key,Type.BOS,tfName,e.close,e.timestampMs,"CONFIRMED",e.detail+"; "+approach(b.get(b.size()-2).close,e.level,e.level)+"; Potensi "+(e.type==MarketStructureEngine.EventType.BOS_BULLISH?"bullish":"bearish"),"Close kembali melewati "+fmt(e.level),in.nowMs);
    if(e.type==MarketStructureEngine.EventType.CHOCH_BULLISH||e.type==MarketStructureEngine.EventType.CHOCH_BEARISH)emit(out,key,Type.CHOCH,tfName,e.close,e.timestampMs,"CONFIRMED",e.detail+"; "+approach(b.get(b.size()-2).close,e.level,e.level)+"; Potensi "+(e.type==MarketStructureEngine.EventType.CHOCH_BULLISH?"bullish":"bearish"),"Close kembali melewati "+fmt(e.level),in.nowMs);
    if(e.type==MarketStructureEngine.EventType.FALSE_BREAKOUT_UP||e.type==MarketStructureEngine.EventType.FALSE_BREAKOUT_DOWN)emit(out,key,Type.FALSE_BREAKOUT,tfName,e.close,e.timestampMs,"CONFIRMED",e.detail+"; "+approach(b.get(b.size()-2).close,e.level,e.level)+"; Potensi "+(e.type==MarketStructureEngine.EventType.FALSE_BREAKOUT_UP?"bearish":"bullish"),"Close valid di luar "+fmt(e.level),in.nowMs);
   }
   SupplyDemandEngine.Result sd=in.zones==null?null:in.zones.get(tf);
   if(sd!=null){
    for(SupplyDemandEngine.Zone z:sd.activeZones())if(c.high>=z.lower&&c.low<=z.upper){
     Type touch=z.type==SupplyDemandEngine.ZoneType.SUPPLY?Type.SUPPLY_TOUCHED:Type.DEMAND_TOUCHED;
     emit(out,key,touch,tfName,c.close,c.closeTimeMs(),"INFO","Harga menyentuh "+approach(b.get(b.size()-2).close,z.lower,z.upper)+" "+z.type+" "+z.label+" ["+fmt(z.lower)+"-"+fmt(z.upper)+"]","Close keluar zona atau zona invalidated",in.nowMs);
     boolean reject=z.type==SupplyDemandEngine.ZoneType.SUPPLY?upper(c)>=Math.max(body(c)*1.5,0.00001)&&c.close<z.upper:lower(c)>=Math.max(body(c)*1.5,0.00001)&&c.close>z.lower;
     if(reject)emit(out,key,Type.REJECTION,tfName,c.close,c.closeTimeMs(),"CONFIRMED","Wick rejection pada "+z.type+" "+z.label+"; "+approach(b.get(b.size()-2).close,z.lower,z.upper)+"; Potensi "+(z.type==SupplyDemandEngine.ZoneType.SUPPLY?"bearish":"bullish"),"Close "+(z.type==SupplyDemandEngine.ZoneType.SUPPLY?"di atas "+fmt(z.upper):"di bawah "+fmt(z.lower)),in.nowMs);
    }
    for(SupplyDemandEngine.Breakout e:sd.breakouts)if(e.timestampMs==c.closeTimeMs()){
     Type t=e.type==SupplyDemandEngine.BreakoutType.VALID_UP?Type.BREAKOUT_SUPPLY:e.type==SupplyDemandEngine.BreakoutType.VALID_DOWN?Type.BREAKOUT_DEMAND:(e.type==SupplyDemandEngine.BreakoutType.FALSE_UP||e.type==SupplyDemandEngine.BreakoutType.FALSE_DOWN)?Type.FALSE_BREAKOUT:(e.type==SupplyDemandEngine.BreakoutType.RETEST_UP||e.type==SupplyDemandEngine.BreakoutType.RETEST_DOWN)?Type.RETEST:null;
     if(t!=null)emit(out,key,t,tfName,e.close,e.timestampMs,"CONFIRMED",e.note+"; "+approach(b.get(b.size()-2).close,e.level,e.level)+"; Potensi "+(e.close>e.level?"bullish":e.close<e.level?"bearish":"arah belum terkonfirmasi"),"Close kembali ke dalam level "+fmt(e.level),in.nowMs);
     if(e.retest==SupplyDemandEngine.RetestStatus.RETESTED_REJECTED)emit(out,key,Type.REJECTION,tfName,e.close,e.timestampMs,"CONFIRMED",e.note+"; "+approach(b.get(b.size()-2).close,e.level,e.level)+"; Potensi "+(e.close>e.level?"bullish":e.close<e.level?"bearish":"arah belum terkonfirmasi"),"Close melewati level retest "+fmt(e.level),in.nowMs);
    }
   }
   List<CandlePatternEngine.Pattern> ps=in.patterns==null?null:in.patterns.get(tf);
   if(ps!=null)for(CandlePatternEngine.Pattern p:ps)if(p.confirmationTimestampMs==c.closeTimeMs()&&p.status==CandlePatternEngine.Status.ENTRY_CONFIRMED){
    if(p.direction==CandlePatternEngine.Direction.BULLISH)emit(out,key,Type.BULLISH_REVERSAL_CONFIRMED,tfName,c.close,p.confirmationTimestampMs,"CONFIRMED","Pola candle "+p.name+"; close konfirmasi di atas formation high",p.invalidationCondition,in.nowMs);
    if(p.direction==CandlePatternEngine.Direction.BEARISH)emit(out,key,Type.BEARISH_REVERSAL_CONFIRMED,tfName,c.close,p.confirmationTimestampMs,"CONFIRMED","Pola candle "+p.name+"; close konfirmasi di bawah formation low",p.invalidationCondition,in.nowMs);
   }
  }
  if(in.signals!=null)for(SignalScoringEngine.Result s:in.signals)if(s.status==SignalScoringEngine.Status.BUY||s.status==SignalScoringEngine.Status.SELL){
   Type t=s.status==SignalScoringEngine.Status.BUY?Type.BUY_CONFIRMED:Type.SELL_CONFIRMED;
   emit(out,"TRADE:"+s.setupKey+":"+s.evaluatedAtMs,t,"M5",s.entry,s.evaluatedAtMs,"CONFIRMED","Seluruh hard gate signal terpenuhi; score "+s.totalScore+"/100","Setup dibatalkan oleh engine sinyal",in.nowMs);
  }
  List<Alert> narrated=new ArrayList<>();
  for(Alert a:out){if(!supportsPublication(a))continue;IndicatorEngine.Result ir=in.indicators==null?null:in.indicators.get(CandleTimeframe.valueOf(a.timeframe));MarketStructureEngine.Result structure=in.structures==null?null:in.structures.get(CandleTimeframe.valueOf(a.timeframe));
   boolean cross=a.type==Type.EMA_BULLISH_CROSSOVER||a.type==Type.EMA_BEARISH_CROSSOVER;
   boolean trade=a.type==Type.BUY_CONFIRMED||a.type==Type.SELL_CONFIRMED;
   String reason=a.type==Type.TREND_SIDEWAYS?a.reason:narrate(a,ir);
   if(!cross&&!trade&&a.type!=Type.TREND_SIDEWAYS){
    if(structure==null||ir==null||ir.validity!=IndicatorEngine.Validity.LIVE)continue;
    boolean bull=reason.contains("Potensi bullish"),bear=reason.contains("Potensi bearish");
    if(bull==bear|| (bull&&structure.trend!=MarketStructureEngine.Trend.BULLISH)||(bear&&structure.trend!=MarketStructureEngine.Trend.BEARISH))continue;
   }
   CandleEngine.Snapshot snap=in.candles.get(CandleTimeframe.valueOf(a.timeframe));
   double lo=Double.NaN,hi=Double.NaN;
   if(snap!=null&&!snap.closed.isEmpty()){
    Candle last=snap.closed.get(snap.closed.size()-1);
    if(last!=null&&!last.isOpen){
     boolean bull=reason.contains("Potensi bullish"),bear=reason.contains("Potensi bearish");
     if(a.type==Type.TREND_SIDEWAYS){lo=Double.POSITIVE_INFINITY;hi=Double.NEGATIVE_INFINITY;for(int j=Math.max(0,snap.closed.size()-20);j<snap.closed.size();j++){Candle bar=snap.closed.get(j);lo=Math.min(lo,bar.low);hi=Math.max(hi,bar.high);}}
     else if(bull!=bear){lo=bull?last.low:0;hi=bear?last.high:Double.MAX_VALUE;
      if(cross){double ref=ema(snap.closed,snap.closed.size(),50);if(bull)lo=Math.max(lo,ref);else hi=Math.min(hi,ref);}
      java.util.regex.Matcher level=java.util.regex.Pattern.compile("([0-9]+\\\\.[0-9]+)$").matcher(a.invalidation);
      if(level.find()){double v=Double.parseDouble(level.group(1));if(bull)lo=Math.max(lo,v);else hi=Math.min(hi,v);}
      Double target=ir==null?null:bull?above(ir.swingResistances,a.price):below(ir.swingSupports,a.price);
      if(target!=null){if(bull)hi=Math.min(hi,target);else lo=Math.max(lo,target);}
     }
    }
   }
   narrated.add(new Alert(a.type,a.timeframe,a.price,a.timestampMs,a.status,reason,a.invalidation,lo,hi));}
  return Collections.unmodifiableList(narrated);
 }
 static String approach(double previous,double lower,double upper){return previous>upper?"dari atas":previous<lower?"dari bawah":"arah datang belum terkonfirmasi (harga sebelumnya di dalam level)";}
 static String narrate(Alert a,IndicatorEngine.Result ir){
  String r=a.reason;String direction="";
  switch(a.type){
   case EMA_BULLISH_CROSSOVER:case BULLISH_ALIGNMENT:case BREAK_RESISTANCE:case BREAKOUT_SUPPLY:case BULLISH_REVERSAL_CONFIRMED:case BUY_CONFIRMED:direction="bullish";break;
   case EMA_BEARISH_CROSSOVER:case BEARISH_ALIGNMENT:case BREAK_SUPPORT:case BREAKOUT_DEMAND:case BEARISH_REVERSAL_CONFIRMED:case SELL_CONFIRMED:direction="bearish";break;
   default:if(r.contains("Potensi bullish"))direction="bullish";else if(r.contains("Potensi bearish"))direction="bearish";
  }
  if(!r.contains("dari atas")&&!r.contains("dari bawah")&&!r.contains("arah datang"))r+="; arah datang belum terkonfirmasi";
  if(!r.contains("Potensi "))r+="; Potensi "+(direction.isEmpty()?"arah belum terkonfirmasi":direction);
  Double target=null;
  if(ir!=null&&ir.validity==IndicatorEngine.Validity.LIVE){if("bullish".equals(direction))target=above(ir.swingResistances,a.price);else if("bearish".equals(direction))target=below(ir.swingSupports,a.price);}
  return r+"; Target berikutnya: "+(target==null?"belum terkonfirmasi":fmt(target))+". Invalidasi: "+a.invalidation;
 }
 private void emit(List<Alert>o,String k,Type t,String tf,double p,long ts,String st,String r,String v,long now){String id=t+":"+tf;Long last=emitted.get(id);if(last!=null&&(now<last||now-last<cooldownMs))return;emitted.put(id,now);o.add(new Alert(t,tf,p,ts,st,r,v));}
 private static double ema(List<Candle>b,int end,int n){if(end<n)return Double.NaN;double v=0;for(int i=0;i<n;i++)v+=b.get(i).close;v/=n;double a=2d/(n+1);for(int i=n;i<end;i++)v=a*b.get(i).close+(1-a)*v;return v;}
 private static double atr(List<Candle>b){double v=0;for(int i=b.size()-14;i<b.size();i++){Candle c=b.get(i),p=b.get(i-1);v+=Math.max(c.high-c.low,Math.max(Math.abs(c.high-p.close),Math.abs(c.low-p.close)));}return v/14;}
 private static double body(Candle c){return Math.abs(c.close-c.open);}private static double lower(Candle c){return Math.min(c.open,c.close)-c.low;}private static double upper(Candle c){return c.high-Math.max(c.open,c.close);}
 private static Double below(List<Double>x,double p){Double v=null;for(Double n:x)if(n!=null&&n<p&&(v==null||n>v))v=n;return v;}private static Double above(List<Double>x,double p){Double v=null;for(Double n:x)if(n!=null&&n>p&&(v==null||n<v))v=n;return v;}
 private static String fmt(double x){return String.format(Locale.US,"%.2f",x);}
}
