package com.xauusdpro99.data.signal;

import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.pattern.CandlePatternEngine;
import com.xauusdpro99.data.structure.*;
import java.util.*;

/** Human-readable conditional market narrative derived from actual quote, candles and structural levels. */
public final class MarketJourneyEngine {
 public enum PriceState{BREAKOUT,RETEST,REJECTION,CONSOLIDATION,UNKNOWN}
 public enum Safety{SAFE,CAUTION,UNKNOWN}
 public static final class Input{
  public final double price,bid,ask,spread;public final boolean live,valid;public final long received,now;
  public final Map<CandleTimeframe,CandleEngine.Snapshot> candles;
  public final Map<CandleTimeframe,IndicatorEngine.Result> indicators;
  public final Map<CandleTimeframe,MarketStructureEngine.Result> structures;
  public final Map<CandleTimeframe,SupplyDemandEngine.Result> zones;
  public final Map<CandleTimeframe,List<CandlePatternEngine.Pattern>> patterns;
  public Input(double p,double b,double a,double s,boolean l,boolean v,long r,long n,
   Map<CandleTimeframe,CandleEngine.Snapshot> c,Map<CandleTimeframe,IndicatorEngine.Result> i,
   Map<CandleTimeframe,MarketStructureEngine.Result> m,Map<CandleTimeframe,SupplyDemandEngine.Result> z,
   Map<CandleTimeframe,List<CandlePatternEngine.Pattern>> ps){
   price=p;bid=b;ask=a;spread=s;live=l;valid=v;received=r;now=n;candles=c;indicators=i;structures=m;zones=z;patterns=ps;
  }
 }
 public static final class Level{
  public final String label,timeframe,type;public final double lower,upper,distance;
  Level(String l,String t,String y,double lo,double hi,double p){label=l;timeframe=t;type=y;lower=lo;upper=hi;distance=p<lo?lo-p:p>hi?p-hi:0;}
 }
 public static final class Result{
  public final boolean dataValid;public final double currentPrice;public final String mainDirection,position,nearestDemand,nearestSupply,nextDestination,safeArea,cautionArea,cancelBullish,cancelBearish;
  public final PriceState state;public final Safety safety;public final List<Level> nearbyLevels;public final List<String> bullishScenario,bearishScenario,reversalNotes;
  Result(boolean v,double p,String d,String pos,PriceState st,Safety sf,String dem,String sup,String dest,String safe,String caution,String cb,String cr,List<Level> lv,List<String> bull,List<String> bear,List<String> rev){
   dataValid=v;currentPrice=p;mainDirection=d;position=pos;state=st;safety=sf;nearestDemand=dem;nearestSupply=sup;nextDestination=dest;
   safeArea=safe;cautionArea=caution;cancelBullish=cb;cancelBearish=cr;nearbyLevels=Collections.unmodifiableList(lv);
   bullishScenario=Collections.unmodifiableList(bull);bearishScenario=Collections.unmodifiableList(bear);reversalNotes=Collections.unmodifiableList(rev);
  }
 }
 public Result analyze(Input x){
  List<Level> lv=new ArrayList<>();List<String> bull=new ArrayList<>(),bear=new ArrayList<>(),rev=new ArrayList<>();
  if(x==null||!x.live||!x.valid||!pos(x.price)||!pos(x.bid)||!pos(x.ask)||x.ask<x.bid||!Double.isFinite(x.spread)||x.spread<0||Math.abs(x.ask-x.bid-x.spread)>1e-8||x.received<=0||x.now<x.received||x.now-x.received>15000)
   return new Result(false,Double.NaN,"UNKNOWN","Quote tidak valid",PriceState.UNKNOWN,Safety.UNKNOWN,"N/A","N/A","N/A","Belum dapat dinilai","Belum dapat dinilai","Tidak tersedia","Tidak tersedia",lv,bull,bear,rev);
  Level dem=zone(x,SupplyDemandEngine.ZoneType.DEMAND),sup=zone(x,SupplyDemandEngine.ZoneType.SUPPLY);
  Level support=swing(x,false),resistance=swing(x,true);
  if(dem!=null)lv.add(dem);if(sup!=null)lv.add(sup);if(support!=null)lv.add(support);if(resistance!=null)lv.add(resistance);
  lv.sort(Comparator.comparingDouble(a->a.distance));
  String dir=direction(x);PriceState state=state(x,dem,sup);
  double atr=atr(x),near=pos(atr)?Math.max(atr*.5,x.spread*2):Double.NaN;
  boolean inside=(dem!=null&&dem.distance==0)||(sup!=null&&sup.distance==0);
  Safety safety=!pos(near)||lv.isEmpty()?Safety.UNKNOWN:inside||lv.get(0).distance<=near?Safety.CAUTION:Safety.SAFE;
  String pos="Harga "+f(x.price)+"; "+(dem!=null&&dem.distance==0?"di dalam Demand "+dem.timeframe:sup!=null&&sup.distance==0?"di dalam Supply "+sup.timeframe:"di luar zona terdekat");
  String safe=lv.isEmpty()?"Belum ada level valid untuk menilai area aman":!pos(near)?"ATR valid belum tersedia untuk menilai area aman":"Relatif lebih aman bila berjarak > "+f(near)+" dari level terdekat; bukan jaminan";
  String caution=inside?"WASPADA: harga berada di dalam zona aktif":safety==Safety.CAUTION?"WASPADA: harga dekat level struktural":"Waspadai spread/volatilitas dan reaksi pada level terdekat";
  Level bullishTarget=nextOpposingZone(x,"BULLISH"),bearishTarget=nextOpposingZone(x,"BEARISH");
  if(bullishTarget==null)bullishTarget=resistance;
  if(bearishTarget==null)bearishTarget=support;
  String dest=describe(dir.equals("BULLISH")?bullishTarget:dir.equals("BEARISH")?bearishTarget:null);
  Candle m5=last(x,CandleTimeframe.M5);
  Level buyAfter=null,sellAfter=null;
  if(m5!=null&&pos(m5.high)&&pos(m5.low)&&m5.high>=m5.low){
   double buyFloor=Math.max(x.price,m5.high),sellCeiling=Math.min(x.price,m5.low);
   buyAfter=nextOpposingZone(x,"BULLISH",buyFloor);
   if(buyAfter==null)buyAfter=swing(x,true,buyFloor);
   sellAfter=nextOpposingZone(x,"BEARISH",sellCeiling);
   if(sellAfter==null)sellAfter=swing(x,false,sellCeiling);
  }
  if(dem!=null){bull.add("Demand "+dem.timeframe+" berada pada "+f(dem.lower)+"–"+f(dem.upper)+".");
   if(m5!=null&&pos(m5.high)&&pos(m5.low)&&m5.high>=m5.low)bull.add("Skenario BUY: tunggu candle M5 close di atas high candle konfirmasi aktual "+f(m5.high)+" dan retest bertahan; tujuan teknis berikutnya "+describe(buyAfter)+".");}
  if(sup!=null){bear.add("Supply "+sup.timeframe+" berada pada "+f(sup.lower)+"–"+f(sup.upper)+".");
   if(m5!=null&&pos(m5.high)&&pos(m5.low)&&m5.high>=m5.low)bear.add("Skenario SELL: tunggu candle M5 close di bawah low candle konfirmasi aktual "+f(m5.low)+" dan retest gagal; tujuan teknis berikutnya "+describe(sellAfter)+".");}
  String cb=dem==null?"Level invalidasi bullish belum tersedia":"Bullish batal jika candle tertutup menembus Demand bawah "+f(dem.lower)+" lalu retest dari bawah gagal.";
  String cr=sup==null?"Level invalidasi bearish belum tersedia":"Bearish batal jika candle tertutup menembus Supply atas "+f(sup.upper)+" lalu retest dari atas gagal.";
  if(dem!=null&&dem.distance==0)rev.add("Potensi reversal bullish: tunggu rejection dan close M5/M15 terkonfirmasi; jangan entry hanya karena harga menyentuh Demand.");
  if(sup!=null&&sup.distance==0)rev.add("Potensi reversal bearish: tunggu rejection dan close M5/M15 terkonfirmasi; jangan entry hanya karena harga menyentuh Supply.");
  if(rev.isEmpty())rev.add("Belum ada reversal pada zona aktif yang terkonfirmasi.");
  return new Result(true,x.price,dir,pos,state,safety,describe(dem),describe(sup),dest,safe,caution,cb,cr,lv,bull,bear,rev);
 }
 private static int precedence(PriceState s){return s==PriceState.REJECTION?3:s==PriceState.RETEST?2:s==PriceState.BREAKOUT?1:0;}
 private static PriceState state(Input x,Level dem,Level sup){
  MarketStructureEngine.Result m=x.structures==null?null:x.structures.get(CandleTimeframe.M5);
  PriceState best=PriceState.UNKNOWN;long latest=0;
  if(m!=null&&validSource(m.validity))for(MarketStructureEngine.Event e:m.events){
   if(e.timestampMs<=0||e.timestampMs>x.now)continue;
   PriceState candidate=PriceState.UNKNOWN;
   switch(e.type){
    case BOS_BULLISH:case BOS_BEARISH:case CHOCH_BULLISH:case CHOCH_BEARISH:candidate=PriceState.BREAKOUT;break;
    case FALSE_BREAKOUT_UP:case FALSE_BREAKOUT_DOWN:candidate=PriceState.REJECTION;break;
   }
   if(candidate!=PriceState.UNKNOWN&&(e.timestampMs>latest||e.timestampMs==latest&&precedence(candidate)>precedence(best))){best=candidate;latest=e.timestampMs;}
  }
  if(x.zones!=null)for(SupplyDemandEngine.Result z:x.zones.values())if(z!=null&&validSource(z.validity))for(SupplyDemandEngine.Breakout b:z.breakouts){
   if(b.timestampMs<=0||b.timestampMs>x.now)continue;
   PriceState candidate=PriceState.UNKNOWN;
   if(b.type==SupplyDemandEngine.BreakoutType.FALSE_UP||b.type==SupplyDemandEngine.BreakoutType.FALSE_DOWN||b.retest==SupplyDemandEngine.RetestStatus.RETESTED_REJECTED)candidate=PriceState.REJECTION;
   else if(b.retest==SupplyDemandEngine.RetestStatus.RETESTED_ACCEPTED)candidate=PriceState.RETEST;
   else if(b.type==SupplyDemandEngine.BreakoutType.VALID_UP||b.type==SupplyDemandEngine.BreakoutType.VALID_DOWN)candidate=PriceState.BREAKOUT;
   if(candidate!=PriceState.UNKNOWN&&(b.timestampMs>latest||b.timestampMs==latest&&precedence(candidate)>precedence(best))){best=candidate;latest=b.timestampMs;}
  }
  if(best!=PriceState.UNKNOWN)return best;
  return m!=null&&validSource(m.validity)&&m.trend==MarketStructureEngine.Trend.CONSOLIDATION?PriceState.CONSOLIDATION:PriceState.UNKNOWN;
 }
 private static String direction(Input x){int b=0,s=0;if(x.structures!=null)for(CandleTimeframe t:new CandleTimeframe[]{CandleTimeframe.W1,CandleTimeframe.D1,CandleTimeframe.H4}){
  MarketStructureEngine.Result r=x.structures.get(t);if(r!=null&&validSource(r.validity)){if(r.trend==MarketStructureEngine.Trend.BULLISH)b++;if(r.trend==MarketStructureEngine.Trend.BEARISH)s++;}}
  if(b>s)return "BULLISH";if(s>b)return "BEARISH";return "MIXED / UNKNOWN";}

 private static Level nextOpposingZone(Input x,String dir){return nextOpposingZone(x,dir,x.price);}
 private static Level nextOpposingZone(Input x,String dir,double threshold){
  if(x.zones==null)return null;Level best=null;
  for(SupplyDemandEngine.Result r:x.zones.values())if(r!=null&&validSource(r.validity))
   for(SupplyDemandEngine.Zone z:r.activeZones()){
    boolean valid=dir.equals("BULLISH")?z.type==SupplyDemandEngine.ZoneType.SUPPLY&&z.lower>threshold&& !f(z.lower).equals(f(threshold)):
      dir.equals("BEARISH")&&z.type==SupplyDemandEngine.ZoneType.DEMAND&&z.upper<threshold&& !f(z.upper).equals(f(threshold));
    if(!valid||!validZone(z))continue;Level n=new Level(z.label,z.timeframe,z.type.name(),z.lower,z.upper,x.price);
    if(best==null||n.distance<best.distance)best=n;
   }
  return best;
 }
 private static Level zone(Input x,SupplyDemandEngine.ZoneType type){Level best=null;if(x.zones!=null)for(SupplyDemandEngine.Result r:x.zones.values())if(r!=null&&validSource(r.validity))
  for(SupplyDemandEngine.Zone z:r.activeZones())if(z.type==type&&validZone(z)){Level n=new Level(z.label,z.timeframe,type.name(),z.lower,z.upper,x.price);if(best==null||n.distance<best.distance)best=n;}return best;}
 private static Level swing(Input x,boolean high){return swing(x,high,x.price);}
 private static Level swing(Input x,boolean high,double threshold){Level best=null;if(x.structures!=null)for(Map.Entry<CandleTimeframe,MarketStructureEngine.Result> it:x.structures.entrySet()){
  MarketStructureEngine.Result r=it.getValue();if(r==null||!validSource(r.validity))continue;MarketStructureEngine.Swing s=high?r.lastSwingHigh:r.lastSwingLow;
  if(s==null||!pos(s.price)||s.type!=(high?MarketStructureEngine.SwingType.SWING_HIGH:MarketStructureEngine.SwingType.SWING_LOW)||s.pivotTimeMs<=0||s.confirmedAtMs<=s.pivotTimeMs||s.confirmedAtMs>x.now||high&&s.price<=threshold||!high&&s.price>=threshold||f(s.price).equals(f(threshold)))continue;Level n=new Level((high?"Swing High ":"Swing Low ")+s.label,it.getKey().name(),high?"RESISTANCE":"SUPPORT",s.price,s.price,x.price);if(best==null||n.distance<best.distance)best=n;}return best;}
 private static Candle last(Input x,CandleTimeframe tf){CandleEngine.Snapshot s=x.candles==null?null:x.candles.get(tf);return s==null||s.sourceStatus!=CandleEngine.SourceStatus.LIVE||s.closed.isEmpty()?null:s.closed.get(s.closed.size()-1);}
 private static double atr(Input x){IndicatorEngine.Result r=x.indicators==null?null:x.indicators.get(CandleTimeframe.M5);return r==null||r.validity!=IndicatorEngine.Validity.LIVE||r.atr14==null?Double.NaN:r.atr14;}
 private static String describe(Level l){return l==null?"Belum tersedia":l.label+" "+l.timeframe+" ["+f(l.lower)+"–"+f(l.upper)+"]";}
 private static String f(double d){return Double.isFinite(d)?String.format(Locale.US,"%.2f",d):"N/A";}
 private static boolean validSource(String v){return v!=null&&v.startsWith("VALID");}
 private static boolean validZone(SupplyDemandEngine.Zone z){return pos(z.lower)&&pos(z.upper)&&z.upper>=z.lower;}
 private static boolean pos(double d){return Double.isFinite(d)&&d>0;}
}
