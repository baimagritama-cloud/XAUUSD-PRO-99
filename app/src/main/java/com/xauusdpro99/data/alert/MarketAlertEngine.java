package com.xauusdpro99.data.alert;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.pattern.CandlePatternEngine;
import com.xauusdpro99.data.signal.SignalScoringEngine;
import com.xauusdpro99.data.structure.*;
import java.util.*;

/** Directional events use validated closed candles; zone-position information uses fresh LIVE quotes against validated zones. */
public final class MarketAlertEngine {
 public enum Type { EMA_BULLISH_CROSSOVER,EMA_BEARISH_CROSSOVER,BULLISH_ALIGNMENT,BEARISH_ALIGNMENT,EMA_RETEST_SUCCESS,EMA_RETEST_FAILED,EMA_CROSSOVER_FAILED,BREAK_SUPPORT,BREAK_RESISTANCE,BREAKOUT_SUPPLY,BREAKOUT_DEMAND,FALSE_BREAKOUT,BOS,CHOCH,BULLISH_REVERSAL_CONFIRMED,BEARISH_REVERSAL_CONFIRMED,BUY_CONFIRMED,SELL_CONFIRMED,SUPPLY_TOUCHED,DEMAND_TOUCHED,RETEST,REJECTION,TREND_BULLISH_CONTINUATION,TREND_BEARISH_CONTINUATION,TREND_SIDEWAYS,NEWS_ALERT }
 public enum MonitoringRole {
  EARLY("Deteksi dini"), DIRECTION("Konfirmasi arah"), STRENGTH("Konfirmasi kekuatan"), MAIN_TREND("Tren utama"), LONG_TERM("Tren jangka panjang");
  public final String label;MonitoringRole(String label){this.label=label;}
 }
 public static MonitoringRole monitoringRole(CandleTimeframe tf){
  switch(tf){
   case M1:case M2:return MonitoringRole.EARLY;
   case M3:case M5:case M15:return MonitoringRole.DIRECTION;
   case M30:case H1:return MonitoringRole.STRENGTH;
   case H4:case H8:case H12:return MonitoringRole.MAIN_TREND;
   case D1:case W1:return MonitoringRole.LONG_TERM;
   default:throw new IllegalArgumentException("Timeframe tidak dikenal");
  }
 }
 public static boolean supportsMonitoringTimeframe(String name){
  if(name==null)return false;
  try{CandleTimeframe.valueOf(name);return true;}catch(IllegalArgumentException ex){return false;}
 }
 public static boolean supportsPublication(Alert a){
  if(a==null||a.type==null||!supportsMonitoringTimeframe(a.timeframe))return false;
  if(isZoneInformation(a.type))return "INFO".equals(a.status);
  if("EARLY".equals(a.status))return weightedStructureEvent(CandleTimeframe.valueOf(a.timeframe),a.type);
  if(!"CONFIRMED".equals(a.status))return false;
  // Direction monitoring is independent of the existing pattern/trade/news publication scope.
  if(CandleTimeframe.valueOf(a.timeframe).durationMs<CandleTimeframe.M5.durationMs){
   switch(a.type){
    case BULLISH_REVERSAL_CONFIRMED:case BEARISH_REVERSAL_CONFIRMED:case BUY_CONFIRMED:case SELL_CONFIRMED:case NEWS_ALERT:return false;
    default:break;
   }
  }
  switch(a.type){
   case BULLISH_ALIGNMENT:case BEARISH_ALIGNMENT:case EMA_RETEST_SUCCESS:case EMA_RETEST_FAILED:case EMA_CROSSOVER_FAILED:return false;
   default:return true;
  }
 }
 /** Provider age at receipt plus local residence time; unknown provider age retains receipt-only policy. */
 public static boolean quoteFreshForAlert(Double providerAgeSeconds,long receivedAt,long now){
  if(receivedAt<=0||now<receivedAt||now-receivedAt>15000L)return false;
  if(providerAgeSeconds==null)return true;
  return Double.isFinite(providerAgeSeconds)&&providerAgeSeconds>=0&&providerAgeSeconds<=15d&&(now-receivedAt)+providerAgeSeconds*1000d<=15000d;
 }
 public static boolean alignsWithLive(Alert a,double mid,long now){
  if(!supportsPublication(a)||!Double.isFinite(mid)||mid<=0||a.timestampMs<=0||now<a.timestampMs)return false;
  if(isZoneInformation(a.type))return now-a.timestampMs<=15000L&&insideZone(mid,a.liveLower,a.liveUpper);
  if(now-a.timestampMs>(isTradeAlert(a.type)?15000L:CandleTimeframe.valueOf(a.timeframe).durationMs))return false;
  if(a.reactionDirection!=0&&!LevelReaction.holds(a.reactionDirection,a.reactionLevel,a.reactionTolerance,mid))return false;
  return Double.isFinite(a.liveLower)&&Double.isFinite(a.liveUpper)&&mid>a.liveLower&&mid<a.liveUpper;
 }
 // Monitoring target must remain ahead of the executable quote, with room for one spread.
 public static boolean alignsWithExecutableTarget(Alert a,double mid,Double bid,Double ask,Double spread,long now){
  if(!alignsWithLive(a,mid,now))return false;
  if(isTradeAlert(a.type))return SignalScoringEngine.tradeQuoteStillValid(a.tradeSignal,bid,ask,spread,now);
  if(a.reactionDirection!=0){
   if(bid!=null&&ask!=null&&(!finitePositive(bid)||!finitePositive(ask)||ask<bid))return false;
   Double exitSide=a.reactionDirection>0?bid:ask;
   if(exitSide!=null&&(!finitePositive(exitSide)||!LevelReaction.holds(a.reactionDirection,a.reactionLevel,a.reactionTolerance,exitSide)))return false;
  }
  if(!"M3".equals(a.timeframe)&&!"M5".equals(a.timeframe)&&!"M15".equals(a.timeframe))return true;
  if(a.reason==null)return true;
  int direction=alertDirection(a);boolean bull=direction==1,bear=direction==-1;
  java.util.regex.Matcher matcher=java.util.regex.Pattern.compile("Target berikutnya: ([0-9]+(?:[.][0-9]+)?)").matcher(a.reason);
  if(bull==bear||!matcher.find())return true;
  double target=Double.parseDouble(matcher.group(1));
  if(!Double.isFinite(target)||target<=0)return false;
  if(bid!=null&&ask!=null&&(!finitePositive(bid)||!finitePositive(ask)||ask<bid))return false;
  double cost=spread!=null&&Double.isFinite(spread)&&spread>=0?spread:Double.NaN;
  if(finitePositive(bid)&&finitePositive(ask))cost=Double.isFinite(cost)?Math.max(cost,ask-bid):ask-bid;
  if(!Double.isFinite(cost))return false;
  double executable=bull?(finitePositive(ask)?ask:mid+cost/2):(finitePositive(bid)?bid:mid-cost/2);
  return finitePositive(executable)&&(bull?target-executable:executable-target)>cost;
 }
 /** First narrated local direction; zero is non-directional. */
 public static int alertDirection(Alert a){
  if(a==null||a.type==null||isZoneInformation(a.type)||a.type==Type.TREND_SIDEWAYS||a.type==Type.NEWS_ALERT)return 0;
  if(a.type==Type.BUY_CONFIRMED)return 1;
  if(a.type==Type.SELL_CONFIRMED)return -1;
  if(a.reason==null)return 0;
  int bull=a.reason.indexOf("Potensi bullish"),bear=a.reason.indexOf("Potensi bearish");
  if(bull<0&&bear<0)return 0;
  return bear<0||(bull>=0&&bull<bear)?1:-1;
 }
 public static boolean isTradeAlert(Type type){return type==Type.BUY_CONFIRMED||type==Type.SELL_CONFIRMED;}
 public static boolean isZoneInformation(Type type){return type==Type.SUPPLY_TOUCHED||type==Type.DEMAND_TOUCHED;}
 static boolean insideZone(double price,double lower,double upper){
  return finitePositive(price)&&finitePositive(lower)&&finitePositive(upper)&&lower<upper&&price>=lower&&price<=upper;
 }
 /** Read-only shared LIVE freshness gate for zone displays and notifications. */
 public static boolean zoneInputFresh(Input in,CandleTimeframe tf,long now){
  if(in==null||in.candles==null||in.zones==null||in.nowMs<=0||now<in.nowMs||now-in.nowMs>tf.durationMs)return false;
  CandleEngine.Snapshot snap=in.candles.get(tf);
  SupplyDemandEngine.Result sd=in.zones.get(tf);
  if(snap==null||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||sd==null||!tf.name().equals(sd.timeframe)||sd.validity==null||!sd.validity.startsWith("VALID CLOSED OHLC"))return false;
  long latest=0;
  for(Candle c:snap.closed)if(c!=null&&!c.isOpen&&c.timeframe==tf&&c.isClosedAt(now)&&CandleEngine.isValid(c,now))latest=Math.max(latest,c.closeTimeMs());
  return latest>0&&now>=latest&&now-latest<=tf.durationMs;
 }
 /** Read-only active geometry check; historical chart zones must not imply live membership. */
 public static boolean validZone(SupplyDemandEngine.Zone z,CandleTimeframe tf,long now){
  return z!=null&&z.active()&&tf.name().equals(z.timeframe)&&z.formedAtMs>0&&z.formedAtMs<=z.confirmedAtMs&&z.confirmedAtMs<=now&&finitePositive(z.lower)&&finitePositive(z.upper)&&z.lower<z.upper;
 }
 private final LiveZoneVisitLedger zoneVisits=new LiveZoneVisitLedger();
 static boolean zoneNoticeDue(boolean notified,Long last,long now,long cooldown){return LiveZoneVisitLedger.noticeDue(notified,last,now,cooldown);}
 /** Rolling history may renumber Z1/Z2; exact geometry and causal timestamps identify a zone. */
 private static String zoneIdentity(SupplyDemandEngine.Zone z){
  return z.formedAtMs+":"+z.confirmedAtMs+":"+Double.toHexString(z.lower)+":"+Double.toHexString(z.upper);
 }
 private double previousZoneQuote=Double.NaN;
 private long previousZoneQuoteAt;
 /** Read-only occupancy from the existing validated live-zone loop. No second analysis. */
 public static final class ZonePresence {
  public final int demandMask,supplyMask,validMask;
  private final Input analysis;
  private final double mid;
  private final long evaluatedAt;
  private ZonePresence(Input analysis,double mid,long evaluatedAt,int demandMask,int supplyMask,int validMask){
   this.analysis=analysis;this.mid=mid;this.evaluatedAt=evaluatedAt;this.demandMask=demandMask;this.supplyMask=supplyMask;this.validMask=validMask;
  }
 }
 private volatile ZonePresence lastZonePresence;
 public ZonePresence currentZonePresence(Input current,double mid,long now){
  ZonePresence value=lastZonePresence;
  return value!=null&&value.analysis==current&&Double.compare(value.mid,mid)==0&&now>=value.evaluatedAt&&now-value.evaluatedAt<=5000L?value:null;
 }
 /** Call on the quote path, not only on a new closed candle. No directional inference is made. */
 public synchronized List<Alert> evaluateLiveZones(Input in,double mid,long now){return evaluateLiveZones(in,mid,now,cooldownMs);}
 public synchronized List<Alert> evaluateLiveZones(Input in,double mid,long now,int cooldownMinutes){return evaluateLiveZones(in,mid,now,Math.max(0,Math.min(1440,cooldownMinutes))*60000L);}
 private List<Alert> evaluateLiveZones(Input in,double mid,long now,long zoneCooldown){
  if(!finitePositive(mid)||now<=0||now<previousZoneQuoteAt)return Collections.emptyList();
  if(previousZoneQuoteAt>0&&now-previousZoneQuoteAt>15000L){zoneVisits.resetVisits();previousZoneQuote=Double.NaN;}
  List<Alert> result=new ArrayList<>();
  Set<String> observed=new HashSet<>();
  int demandMask=0,supplyMask=0,validMask=0;
  for(CandleTimeframe tf:CandleTimeframe.values()){
   if(!zoneInputFresh(in,tf,now))continue;
   int frameBit=1<<tf.ordinal();validMask|=frameBit;
   for(SupplyDemandEngine.ZoneType side:SupplyDemandEngine.ZoneType.values()){
    String key=tf.name()+":"+side.name();observed.add(key);
    SupplyDemandEngine.Zone selected=null;
    String current=zoneVisits.currentIdentity(key);
    for(SupplyDemandEngine.Zone z:in.zones.get(tf).activeZones()){
     if(z.type!=side||!validZone(z,tf,now)||!insideZone(mid,z.lower,z.upper))continue;
     if(zoneIdentity(z).equals(current)){selected=z;break;}
     if(selected==null||z.upper-z.lower<selected.upper-selected.lower)selected=z;
    }
    if(selected==null){zoneVisits.leave(key);continue;}
    boolean supply=side==SupplyDemandEngine.ZoneType.SUPPLY;
    if(supply)supplyMask|=frameBit;else demandMask|=frameBit;
    String label=supply?"suplai":"demand",identity=zoneIdentity(selected);
    String approach=zoneVisits.candidate(key,identity,finitePositive(previousZoneQuote)?approach(previousZoneQuote,selected.lower,selected.upper):"arah datang belum terkonfirmasi",now,zoneCooldown);
    if(approach==null)continue;
    String reason="Harga live berada di area "+label+" "+approach+"; batas "+fmt(selected.lower)+" sampai "+fmt(selected.upper)+". Arah pantulan belum terkonfirmasi";
    result.add(new Alert(supply?Type.SUPPLY_TOUCHED:Type.DEMAND_TOUCHED,tf.name(),mid,now,"INFO",reason,"Harga live keluar dari zona atau zona tidak lagi aktif",selected.lower,selected.upper,null,Double.NaN,Double.NaN,0,identity));
    audit(tf,"LIVE_ZONE_INFO_"+side.name());
   }
  }
  zoneVisits.retain(observed);
  previousZoneQuote=mid;previousZoneQuoteAt=now;
  lastZonePresence=new ZonePresence(in,mid,now,demandMask,supplyMask,validMask);
  return Collections.unmodifiableList(result);
 }
 /** Call only after SQLite confirms the durable claim; an attempted alert is not a delivered popup. */
 public synchronized void acknowledgeLiveZoneClaim(Alert a,long now){
  if(a==null||!isZoneInformation(a.type)||a.zoneIdentity==null)return;
  SupplyDemandEngine.ZoneType side=a.type==Type.SUPPLY_TOUCHED?SupplyDemandEngine.ZoneType.SUPPLY:SupplyDemandEngine.ZoneType.DEMAND;
  if(zoneVisits.acknowledge(a.timeframe+":"+side.name(),a.zoneIdentity,a.timestampMs,now))
   audit(CandleTimeframe.valueOf(a.timeframe),"LIVE_ZONE_CLAIMED_"+side.name());
 }
 private static boolean zoneStillValid(Alert a,Input in,double price,long now){
  if(!alignsWithLive(a,price,now))return false;
  CandleTimeframe tf=CandleTimeframe.valueOf(a.timeframe);
  if(!zoneInputFresh(in,tf,now))return false;
  SupplyDemandEngine.ZoneType side=a.type==Type.SUPPLY_TOUCHED?SupplyDemandEngine.ZoneType.SUPPLY:SupplyDemandEngine.ZoneType.DEMAND;
  for(SupplyDemandEngine.Zone z:in.zones.get(tf).activeZones())if(z.type==side&&validZone(z,tf,now)&&Double.compare(z.lower,a.liveLower)==0&&Double.compare(z.upper,a.liveUpper)==0&&(a.zoneIdentity==null||a.zoneIdentity.equals(zoneIdentity(z))))return true;
  return false;
 }
 public static final long COOLDOWN_MS=300000L;
 public static final class Alert { public final Type type; public final String timeframe,status,reason,invalidation; public final double price; public final long timestampMs; public final double liveLower,liveUpper; final SignalScoringEngine.Result tradeSignal;final double reactionLevel,reactionTolerance;final int reactionDirection;final String zoneIdentity;
  Alert(Type t,String f,double p,long ts,String s,String r,String v){this(t,f,p,ts,s,r,v,Double.NaN,Double.NaN);}
  Alert(Type t,String f,double p,long ts,String s,String r,String v,double lo,double hi){this(t,f,p,ts,s,r,v,lo,hi,null);}
  private Alert(Type t,String f,double p,long ts,String s,String r,String v,double lo,double hi,SignalScoringEngine.Result trade){this(t,f,p,ts,s,r,v,lo,hi,trade,Double.NaN,Double.NaN,0);}
  Alert(Type t,String f,double p,long ts,String s,String r,String v,double lo,double hi,SignalScoringEngine.Result trade,double level,double tolerance,int direction){this(t,f,p,ts,s,r,v,lo,hi,trade,level,tolerance,direction,null);}
  private Alert(Type t,String f,double p,long ts,String s,String r,String v,double lo,double hi,SignalScoringEngine.Result trade,double level,double tolerance,int direction,String identity){type=t;timeframe=f;price=p;timestampMs=ts;status=s;reason=r;invalidation=v;liveLower=lo;liveUpper=hi;tradeSignal=trade;reactionLevel=level;reactionTolerance=tolerance;reactionDirection=direction;zoneIdentity=identity;} }
 public static final class Input {
  public final Map<CandleTimeframe,CandleEngine.Snapshot> candles; public final Map<CandleTimeframe,IndicatorEngine.Result> indicators;
  public final Map<CandleTimeframe,MarketStructureEngine.Result> structures; public final Map<CandleTimeframe,SupplyDemandEngine.Result> zones;
  public final Map<CandleTimeframe,List<CandlePatternEngine.Pattern>> patterns; public final List<SignalScoringEngine.Result> signals; public final long nowMs;
  public Input(Map<CandleTimeframe,CandleEngine.Snapshot> c,Map<CandleTimeframe,IndicatorEngine.Result> i,Map<CandleTimeframe,MarketStructureEngine.Result>s,
   Map<CandleTimeframe,SupplyDemandEngine.Result>z,Map<CandleTimeframe,List<CandlePatternEngine.Pattern>>p,List<SignalScoringEngine.Result>g,long n){
   candles=c;indicators=i;structures=s;zones=z;patterns=p;signals=g;nowMs=n;
  }
 }
 private final Map<String,Long> processed=new HashMap<>(),emitted=new HashMap<>(),confirmedCrossOrigin=new HashMap<>();
 // A crossover candidate can be confirmed on its own close or the next two consecutive closes.
 static final int CROSS_CONFIRMATION_BARS=2;
 static boolean withinConfirmationWindow(long origin,long confirmation,long duration){
  if(origin<=0||confirmation<origin||duration<=0)return false;
  long elapsed=confirmation-origin;
  return elapsed%duration==0&&elapsed/duration<=CROSS_CONFIRMATION_BARS;
 }
 static final class CrossCandidate {
  final boolean bullish;final long origin;final String approach;
  CrossCandidate(boolean bullish,long origin,String approach){this.bullish=bullish;this.origin=origin;this.approach=approach;}
 }
 static CrossCandidate recentCross(List<Candle> bars,CandleTimeframe tf){
  int n=bars.size();if(n<51)return null;
  Candle last=bars.get(n-1);
  for(int end=n;end>=Math.max(51,n-CROSS_CONFIRMATION_BARS);end--){
   Candle current=bars.get(end-1),previous=bars.get(end-2);
   if(current.openTimeMs-previous.openTimeMs!=tf.durationMs||!withinConfirmationWindow(current.closeTimeMs(),last.closeTimeMs(),tf.durationMs))break;
   double a=ema(bars,end,20),b=ema(bars,end,50),pa=ema(bars,end-1,20),pb=ema(bars,end-1,50);
   boolean bull=pa<=pb&&a>b,bear=pa>=pb&&a<b;
   if(bull||bear){
    double latest20=ema(bars,n,20),latest50=ema(bars,n,50);
    if((bull&&latest20<=latest50)||(bear&&latest20>=latest50))return null;
    return new CrossCandidate(bull,current.closeTimeMs(),approach(previous.close,pb,pb));
   }
  }
  return null;
 }
 private final EnumMap<CandleTimeframe,Map<String,Long>> auditCounts=new EnumMap<>(CandleTimeframe.class);
 private void audit(CandleTimeframe tf,String reason){Map<String,Long> counts=auditCounts.computeIfAbsent(tf,k->new TreeMap<>());counts.put(reason,counts.getOrDefault(reason,0L)+1);}
 public synchronized Map<CandleTimeframe,Map<String,Long>> auditSnapshot(){Map<CandleTimeframe,Map<String,Long>> copy=new EnumMap<>(CandleTimeframe.class);for(Map.Entry<CandleTimeframe,Map<String,Long>> e:auditCounts.entrySet())copy.put(e.getKey(),Collections.unmodifiableMap(new TreeMap<>(e.getValue())));return Collections.unmodifiableMap(copy);}
 private static boolean analysisReady(IndicatorEngine.Result i,MarketStructureEngine.Result m,int bars){return i!=null&&m!=null&&i.validity==IndicatorEngine.Validity.LIVE&&i.timeframe.equals(m.timeframe)&&i.closedBars==bars&&m.closedBars==bars;}
 private long cooldownMs=COOLDOWN_MS;
 public synchronized void setCooldownMinutes(int minutes){cooldownMs=Math.max(0,Math.min(1440,minutes))*60000L;}
 private final TrendContinuationEngine trendEngine=new TrendContinuationEngine();
 private final Map<String,Cross> pending=new HashMap<>();
 private static final class Cross {final boolean bull;final long time;Cross(boolean b,long t){bull=b;time=t;}}
 public synchronized List<Alert> evaluate(Input in){
  if(in==null||in.candles==null)return Collections.emptyList(); List<Alert> out=new ArrayList<>();
  for(CandleTimeframe tf:CandleTimeframe.values()){
   if(!supportsMonitoringTimeframe(tf.name()))continue;
   CandleEngine.Snapshot s=in.candles.get(tf); if(s==null||s.sourceStatus!=CandleEngine.SourceStatus.LIVE){audit(tf,"SOURCE_NOT_LIVE");continue;}
   List<Candle>b=new ArrayList<>();for(Candle c:s.closed)if(c!=null&&!c.isOpen&&c.timeframe==tf&&c.isClosedAt(in.nowMs)&&CandleEngine.isValid(c,in.nowMs))b.add(c);
   b.sort(Comparator.comparingLong(c->c.openTimeMs));if(b.size()<51){audit(tf,"INSUFFICIENT_CANDLES");continue;}
   boolean ordered=true;for(int j=1;j<b.size();j++)if(b.get(j).openTimeMs<=b.get(j-1).openTimeMs){ordered=false;break;}
   if(!ordered)continue;
   Candle c=b.get(b.size()-1);String tfName=tf.name(),key=tfName+":"+c.openTimeMs;
   if(processed.containsKey(tfName)&&processed.get(tfName)>=c.openTimeMs)continue;
   IndicatorEngine.Result readyIndicator=in.indicators==null?null:in.indicators.get(tf);
   MarketStructureEngine.Result readyStructure=in.structures==null?null:in.structures.get(tf);
   if(!analysisReady(readyIndicator,readyStructure,b.size())){audit(tf,"ANALYSIS_NOT_READY");continue;}
   if(in.nowMs<c.closeTimeMs()||in.nowMs-c.closeTimeMs()>tf.durationMs){audit(tf,"CANDLE_STALE");continue;}
   processed.put(tfName,c.openTimeMs);
   audit(tf,"EVALUATED");
   double e20=ema(b,b.size(),20),e50=ema(b,b.size(),50),p20=ema(b,b.size()-1,20),p50=ema(b,b.size()-1,50);
   boolean up=p20<=p50&&e20>e50,down=p20>=p50&&e20<e50;
   if(up)pending.put(tfName,new Cross(true,c.closeTimeMs()));
   if(down)pending.put(tfName,new Cross(false,c.closeTimeMs()));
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
    if(sup!=null&&b.get(b.size()-2).close>=sup-tol&&c.close<sup-tol)emitLevel(out,Type.BREAK_SUPPORT,tf,c,"Harga menembus support terdekat; "+approach(b.get(b.size()-2).close,sup,sup),sup,tol,-1,in.nowMs);
    if(res!=null&&b.get(b.size()-2).close<=res+tol&&c.close>res+tol)emitLevel(out,Type.BREAK_RESISTANCE,tf,c,"Harga menembus resistance terdekat; "+approach(b.get(b.size()-2).close,res,res),res,tol,1,in.nowMs);
   }
   MarketStructureEngine.Result ms=in.structures==null?null:in.structures.get(tf);
   CrossCandidate candidate=recentCross(b,tf);
   if(candidate!=null&&candidate.origin>confirmedCrossOrigin.getOrDefault(tfName,0L)&&confirmsDirection(ind,ms,candidate.bullish,c.close)){
    String reason="EMA20 memotong "+(candidate.bullish?"ke atas":"ke bawah")+" EMA50 pada candle tertutup; harga sebelumnya "+candidate.approach+" EMA50";
    if(candidate.origin<c.closeTimeMs())reason+="; arah terkonfirmasi pada candle berikutnya";
    emit(out,key,candidate.bullish?Type.EMA_BULLISH_CROSSOVER:Type.EMA_BEARISH_CROSSOVER,tfName,c.close,c.closeTimeMs(),"CONFIRMED",reason,candidate.bullish?"Candle ditutup kembali di bawah EMA50":"Candle ditutup kembali di atas EMA50",in.nowMs);
   }
   TrendContinuationEngine.State trend=trendEngine.observe(tf,c.openTimeMs,ind,ms,c.close,in.nowMs,b.size());
   if(trend!=TrendContinuationEngine.State.UNKNOWN){
    Type t=trend==TrendContinuationEngine.State.BULLISH?Type.TREND_BULLISH_CONTINUATION:trend==TrendContinuationEngine.State.BEARISH?Type.TREND_BEARISH_CONTINUATION:Type.TREND_SIDEWAYS;
    String reason=trend==TrendContinuationEngine.State.BULLISH?"Trend bullish masih berlanjut; Potensi bullish":trend==TrendContinuationEngine.State.BEARISH?"Trend bearish masih berlanjut; Potensi bearish":"Pasar sedang dalam kondisi sideways; arah breakout belum terkonfirmasi";
    emit(out,key,t,tfName,c.close,c.closeTimeMs(),"CONFIRMED",reason,"Struktur atau indikator tidak lagi mendukung kondisi ini",in.nowMs);
   }
   if(ms!=null)for(MarketStructureEngine.Event e:ms.events)if(e.timestampMs==c.closeTimeMs()&&Double.compare(e.close,c.close)==0){
    if((e.type==MarketStructureEngine.EventType.BOS_BULLISH||e.type==MarketStructureEngine.EventType.BOS_BEARISH)&&structureBreakConfirmed(e.type,e.level,c.close,ms.trend))
     emitLevel(out,Type.BOS,tf,c,"BOS, struktur berlanjut; "+e.detail+"; "+approach(b.get(b.size()-2).close,e.level,e.level),e.level,tol,e.type==MarketStructureEngine.EventType.BOS_BULLISH?1:-1,in.nowMs);
    if((e.type==MarketStructureEngine.EventType.CHOCH_BULLISH||e.type==MarketStructureEngine.EventType.CHOCH_BEARISH)&&structureBreakConfirmed(e.type,e.level,c.close,ms.trend))
     emitLevel(out,Type.CHOCH,tf,c,"CHOCH, perubahan struktur lokal; "+e.detail+"; "+approach(b.get(b.size()-2).close,e.level,e.level),e.level,tol,e.type==MarketStructureEngine.EventType.CHOCH_BULLISH?1:-1,in.nowMs);
    if(e.type==MarketStructureEngine.EventType.FALSE_BREAKOUT_UP||e.type==MarketStructureEngine.EventType.FALSE_BREAKOUT_DOWN)
     emitLevel(out,Type.FALSE_BREAKOUT,tf,c,e.detail+"; "+approach(b.get(b.size()-2).close,e.level,e.level),e.level,tol,e.type==MarketStructureEngine.EventType.FALSE_BREAKOUT_UP?-1:1,in.nowMs);
   }
   SupplyDemandEngine.Result sd=in.zones==null?null:in.zones.get(tf);
   if(sd!=null&&tf.name().equals(sd.timeframe)&&sd.validity!=null&&sd.validity.startsWith("VALID CLOSED OHLC")&&sd.updatedAtMs>0&&sd.updatedAtMs<=in.nowMs&&in.nowMs-sd.updatedAtMs<=tf.durationMs){
    double previous=b.get(b.size()-2).close;
    for(SupplyDemandEngine.Zone z:sd.activeZones())if(validZone(z,tf,in.nowMs)&&z.confirmedAtMs<=c.openTimeMs&&c.high>=z.lower&&c.low<=z.upper){
     boolean supply=z.type==SupplyDemandEngine.ZoneType.SUPPLY;
     if(LevelReaction.zoneRejection(supply,previous,c.open,c.high,c.low,c.close,z.lower,z.upper,tol))
      emitLevel(out,Type.REJECTION,tf,c,"Wick rijeksien pada "+(supply?"suplai":"demand")+" "+tfName+"; "+approach(previous,z.lower,z.upper),supply?z.lower:z.upper,tol,supply?-1:1,in.nowMs);
     else audit(tf,"ZONE_TOUCH_WITHOUT_CONFIRMED_REJECTION");
    }
    for(SupplyDemandEngine.Breakout e:sd.breakouts)if(e.timestampMs==c.closeTimeMs()&&Double.compare(e.close,c.close)==0){
     Type t=e.type==SupplyDemandEngine.BreakoutType.VALID_UP?Type.BREAKOUT_SUPPLY:e.type==SupplyDemandEngine.BreakoutType.VALID_DOWN?Type.BREAKOUT_DEMAND:(e.type==SupplyDemandEngine.BreakoutType.FALSE_UP||e.type==SupplyDemandEngine.BreakoutType.FALSE_DOWN)?Type.FALSE_BREAKOUT:(e.type==SupplyDemandEngine.BreakoutType.RETEST_UP||e.type==SupplyDemandEngine.BreakoutType.RETEST_DOWN)?Type.RETEST:null;
     int direction=supplyBreakDirection(e.type,e.retest,e.level,c.close,tol);
     if(t==null||direction==0){audit(tf,"LEVEL_REACTION_UNCONFIRMED");continue;}
     String detail=e.note+"; "+approach(previous,e.level,e.level);
     if(t==Type.RETEST&&e.retest==SupplyDemandEngine.RetestStatus.RETESTED_ACCEPTED)detail+="; arah breakout sebelumnya gagal bertahan";
     emitLevel(out,t,tf,c,detail,e.level,tol,direction,in.nowMs);
     if(e.retest==SupplyDemandEngine.RetestStatus.RETESTED_REJECTED)emitLevel(out,Type.REJECTION,tf,c,detail,e.level,tol,direction,in.nowMs);
    }
   }
   List<CandlePatternEngine.Pattern> ps=in.patterns==null?null:in.patterns.get(tf);
   if(tf.durationMs>=CandleTimeframe.M5.durationMs&&ps!=null)for(CandlePatternEngine.Pattern p:ps)if(p.confirmationTimestampMs==c.closeTimeMs()&&p.status==CandlePatternEngine.Status.ENTRY_CONFIRMED){
    if(p.direction==CandlePatternEngine.Direction.BULLISH)emit(out,key,Type.BULLISH_REVERSAL_CONFIRMED,tfName,c.close,p.confirmationTimestampMs,"CONFIRMED","Pola candle "+p.name+"; close konfirmasi di atas formation high",p.invalidationCondition,in.nowMs);
    if(p.direction==CandlePatternEngine.Direction.BEARISH)emit(out,key,Type.BEARISH_REVERSAL_CONFIRMED,tfName,c.close,p.confirmationTimestampMs,"CONFIRMED","Pola candle "+p.name+"; close konfirmasi di bawah formation low",p.invalidationCondition,in.nowMs);
   }
  }
  if(in.signals!=null)for(SignalScoringEngine.Result s:in.signals)if(s.status==SignalScoringEngine.Status.BUY||s.status==SignalScoringEngine.Status.SELL){
   Type t=s.status==SignalScoringEngine.Status.BUY?Type.BUY_CONFIRMED:Type.SELL_CONFIRMED;
   if(!SignalScoringEngine.samePublishedSetupStillValid(s,s,Math.max(in.nowMs,s.evaluatedAtMs)))continue;
   boolean buy=t==Type.BUY_CONFIRMED;
   String invalidation="Setup berubah, SL "+fmt(s.stopLoss)+", spread atau RR tidak lagi layak";
   String reason="Seluruh hard gate signal terpenuhi; score "+s.totalScore+"/100; arah datang belum terkonfirmasi; Potensi "+(buy?"bullish":"bearish")+"; SL "+fmt(s.stopLoss)+"; Target berikutnya: "+fmt(s.target)+". Invalidasi: "+invalidation;
   out.add(new Alert(t,"M5",s.entry,s.evaluatedAtMs,"CONFIRMED",reason,invalidation,Math.min(s.stopLoss,s.target),Math.max(s.stopLoss,s.target),s));
  }
  List<Alert> narrated=new ArrayList<>();
  for(Alert a:out){if(!supportsPublication(a)){audit(CandleTimeframe.valueOf(a.timeframe),"PUBLICATION_REJECTED");continue;}IndicatorEngine.Result ir=in.indicators==null?null:in.indicators.get(CandleTimeframe.valueOf(a.timeframe));MarketStructureEngine.Result structure=in.structures==null?null:in.structures.get(CandleTimeframe.valueOf(a.timeframe));
   boolean cross=a.type==Type.EMA_BULLISH_CROSSOVER||a.type==Type.EMA_BEARISH_CROSSOVER;
   boolean trade=a.type==Type.BUY_CONFIRMED||a.type==Type.SELL_CONFIRMED;
   CandleTimeframe frame=CandleTimeframe.valueOf(a.timeframe);
   audit(frame,"NARRATION_CANDIDATE");
   DirectionContext.Evidence evidence=null;
   ScalpCandleContext reference=null;
   String reason=trade||a.type==Type.TREND_SIDEWAYS?a.reason:narrate(a,ir);
   Double monitoringTarget=null;
   boolean earlyStructure=false;
   int weightedScore=0;
   if((frame==CandleTimeframe.M1||frame==CandleTimeframe.M2)&&(a.type==Type.TREND_SIDEWAYS||a.type==Type.FALSE_BREAKOUT)){audit(frame,"EARLY_NOISE_REJECTED");continue;}
   if(!trade&&a.type!=Type.TREND_SIDEWAYS){
    boolean bull=reason.contains("Potensi bullish"),bear=reason.contains("Potensi bearish");
    if(bull==bear){audit(frame,"DIRECTION_REJECTED");continue;}
    if(structure!=null&&MarketStructureEngine.transitionOpposes(structure.transition,bull)){audit(frame,"STRUCTURE_TRANSITION_OPPOSES");continue;}
    if(frame.durationMs<=CandleTimeframe.M30.durationMs){
     reference=ScalpCandleContext.evaluate(in,a.price);
     if(frame.durationMs<=CandleTimeframe.M15.durationMs&&!reference.permits(bull,earlyFrameDirection(in,CandleTimeframe.M15,bull))){audit(frame,"CANDLE1_PRICE_CONTRADICTION");continue;}
    }
    if(opposingPricePressure(in,frame,bull,a.price)){audit(frame,"OPPOSING_PRICE_PRESSURE");continue;}
     if(scalpCounterEvidence(in,frame,bull,a.price)){audit(frame,"SCALP_COUNTER_EVIDENCE");continue;}
    boolean weighted=weightedStructureEvent(frame,a.type);
    if(weighted){
     weightedScore=scalpingStructureScore(in,frame,a.type,bull,a.timestampMs,a.price);
     if(weightedScore<weightedThreshold(frame)){audit(frame,"WEIGHTED_STRUCTURE_REJECTED");continue;}
     boolean strict=confirmsDirection(ir,structure,bull,a.price);
     if(frame==CandleTimeframe.M3)strict=strict&&scalpConfirmation(frame,0,earlyFrameDirection(in,CandleTimeframe.M5,bull),earlyFrameDirection(in,CandleTimeframe.M15,bull))
       &&adaptiveNoiseQuality(frame,ir.ema20,ir.ema50,ir.atr14,a.price);
     earlyStructure=!strict;
    }else if(!confirmsDirection(ir,structure,bull,a.price)){audit(frame,"DIRECTION_REJECTED");continue;}
    if(frame==CandleTimeframe.M1&&!m1Quality(ir.adx14,earlyFrameDirection(in,CandleTimeframe.M2,bull),earlyFrameDirection(in,CandleTimeframe.M3,bull),earlyFrameDirection(in,CandleTimeframe.M5,bull),ir.rsi14,bull)){audit(frame,"M1_QUALITY_REJECTED");continue;}
    if(frame==CandleTimeframe.M2&&!scalpConfirmation(frame,earlyFrameDirection(in,CandleTimeframe.M3,bull),earlyFrameDirection(in,CandleTimeframe.M5,bull),earlyFrameDirection(in,CandleTimeframe.M15,bull))){audit(frame,"SCALP_CONFIRMATION_REJECTED");continue;}
    if(frame==CandleTimeframe.M3&&!earlyStructure&&!scalpConfirmation(frame,0,earlyFrameDirection(in,CandleTimeframe.M5,bull),earlyFrameDirection(in,CandleTimeframe.M15,bull))){audit(frame,"SCALP_CONFIRMATION_REJECTED");continue;}
    if(frame==CandleTimeframe.M1||frame==CandleTimeframe.M2||(frame==CandleTimeframe.M3&&!earlyStructure)){
     if(!adaptiveNoiseQuality(frame,ir.ema20,ir.ema50,ir.atr14,a.price)){audit(frame,"ATR_NOISE_REJECTED");continue;}
    }
    evidence=DirectionContext.evaluate(monitoringRole(frame),bull,ir,a.price,a.timestampMs,in.zones==null?null:in.zones.get(frame),in.patterns==null?null:in.patterns.get(frame));
    if(!evidence.accepted()){audit(frame,"CONTEXT_REJECTED");continue;}
    monitoringTarget=evidence.target;
    // Keep exactly one target in the narration and use the same numeric level for the live guard.
    int targetStart=reason.indexOf("; Target berikutnya: ");
    if(targetStart>=0)reason=reason.substring(0,targetStart)+"; Target berikutnya: "+(monitoringTarget==null?"belum terkonfirmasi":fmt(monitoringTarget))+". Invalidasi: "+a.invalidation;
   }
   CandleEngine.Snapshot snap=in.candles.get(CandleTimeframe.valueOf(a.timeframe));
   double lo=trade?a.liveLower:Double.NaN,hi=trade?a.liveUpper:Double.NaN;long crossOrigin=0;
   if(!trade&&snap!=null&&!snap.closed.isEmpty()){
    List<Candle> valid=new ArrayList<>();
    for(Candle bar:snap.closed)if(bar!=null&&!bar.isOpen&&bar.timeframe==CandleTimeframe.valueOf(a.timeframe)&&bar.isClosedAt(in.nowMs)&&CandleEngine.isValid(bar,in.nowMs))valid.add(bar);
    valid.sort(Comparator.comparingLong(bar->bar.openTimeMs));
    Candle last=valid.isEmpty()?null:valid.get(valid.size()-1);
    if(frame==CandleTimeframe.M1&&!trade&&!m1Persistence(valid,reason.contains("Potensi bullish"))){audit(frame,"M1_PERSISTENCE_REJECTED");continue;}
    if(last!=null&&(trade||last.closeTimeMs()==a.timestampMs)){
     boolean bull=reason.contains("Potensi bullish"),bear=reason.contains("Potensi bearish");
     if(a.type==Type.TREND_SIDEWAYS){double[] bounds=sidewaysBounds(valid);lo=bounds[0];hi=bounds[1];if(Double.isFinite(lo)&&Double.isFinite(hi))reason+="; Batas sideways "+fmt(lo)+" sampai "+fmt(hi);}
     else if(bull!=bear){lo=bull?last.low:0;hi=bear?last.high:Double.MAX_VALUE;
      if(cross){
       CrossCandidate candidate=recentCross(valid,CandleTimeframe.valueOf(a.timeframe));
       if(candidate==null||candidate.bullish!=bull||candidate.origin<=confirmedCrossOrigin.getOrDefault(a.timeframe,0L)){audit(frame,"CROSS_ORIGIN_REJECTED");continue;}
       crossOrigin=candidate.origin;
       double ref=ema(valid,valid.size(),50);if(bull)lo=Math.max(lo,ref);else hi=Math.min(hi,ref);
      }
      if(a.reactionDirection!=0){
       if(a.reactionDirection!=(bull?1:-1)||!LevelReaction.holds(a.reactionDirection,a.reactionLevel,a.reactionTolerance,a.price)){audit(frame,"LEVEL_REACTION_UNCONFIRMED");continue;}
       double boundary=a.reactionLevel+(bull?a.reactionTolerance:-a.reactionTolerance);
       if(bull)lo=Math.max(lo,boundary);else hi=Math.min(hi,boundary);
      }else{
       java.util.regex.Matcher level=java.util.regex.Pattern.compile("([0-9]+[.][0-9]+)$").matcher(a.invalidation);
       if(level.find()){double v=Double.parseDouble(level.group(1));if(bull)lo=Math.max(lo,v);else hi=Math.min(hi,v);}
      }
      Double target=trade?(ir==null?null:bull?above(ir.swingResistances,a.price):below(ir.swingSupports,a.price)):monitoringTarget;
      if(target!=null){if(bull)hi=Math.min(hi,target);else lo=Math.max(lo,target);}
      if(!trade&&ir!=null&&finitePositive(ir.atr14)){
       lo=Math.max(lo,a.price-ir.atr14);hi=Math.min(hi,a.price+ir.atr14);
      }
     }
    }
   }
   if(!trade){
    if(snap==null||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||in.nowMs<a.timestampMs||in.nowMs-a.timestampMs>CandleTimeframe.valueOf(a.timeframe).durationMs){audit(frame,"EVENT_STALE_REJECTED");continue;}
    if(!Double.isFinite(lo)||!Double.isFinite(hi)||lo>=hi||a.price<=lo||a.price>=hi){audit(frame,"LIVE_BOUNDS_REJECTED");continue;}
    reason+="; Peran timeframe: "+monitoringRole(CandleTimeframe.valueOf(a.timeframe)).label;
    if(a.type!=Type.TREND_SIDEWAYS){
     boolean bull=reason.contains("Potensi bullish");
     reason+=earlyStructure?"; Deteksi dini struktur, arah belum terkonfirmasi penuh":("; Arah "+(bull?"bullish":"bearish")+" didukung indikator dan struktur");
     if(weightedStructureEvent(frame,a.type))reason+="; "+scalpingStructureNarration(a.type)+"; Skor bukti struktur "+weightedScore+"/100 (bukan probabilitas hasil)";
     reason+="; "+evidence.summary();
     MonitoringRole role=monitoringRole(CandleTimeframe.valueOf(a.timeframe));
     if(frame==CandleTimeframe.M3||frame==CandleTimeframe.M5||frame==CandleTimeframe.M15){
      reason+="; Fokus scalping M3-M15";
      if(frame!=CandleTimeframe.M15){int context=earlyFrameDirection(in,CandleTimeframe.M15,bull);
       reason+="; "+(context==1?"searah tren M15":context==-1?"potensi koreksi terhadap tren M15":"arah M15 belum terkonfirmasi");}
     }
     if(frame.durationMs<=CandleTimeframe.M30.durationMs){
      HigherTimeframeContext.State higher=higherTimeframeContext(in,bull,reference);
      reason+="; Konteks H1/H4: "+higher.label;
      reason+="; Referensi candle 1: "+reference.summary();
      audit(frame,"H1_H4_"+higher.name());
      audit(frame,"CANDLE1_H1_"+reference.h1.position.name()+"_"+reference.h1.pressure.name());
      audit(frame,"CANDLE1_H4_"+reference.h4.position.name()+"_"+reference.h4.pressure.name());
     }
     if(role==MonitoringRole.STRENGTH)reason+="; "+(ir.adx14>=25?"Kekuatan tren didukung ADX kuat":"Arah terkonfirmasi, kekuatan tren belum kuat");
     if(role==MonitoringRole.EARLY||role==MonitoringRole.DIRECTION||role==MonitoringRole.STRENGTH){
      reason+="; "+relativeTrendContext(bull,groupTrend(in,MonitoringRole.MAIN_TREND),"tren utama");
     }
     if(role!=MonitoringRole.LONG_TERM){
      reason+="; "+relativeTrendContext(bull,groupTrend(in,MonitoringRole.LONG_TERM),"tren jangka panjang");
     }
    }
   }
   String id=a.type+":"+a.timeframe;
   Long lastEmission=emitted.get(id);
   if(lastEmission!=null&&(in.nowMs<=lastEmission||in.nowMs-lastEmission<cooldownMs)){audit(frame,"COOLDOWN_REJECTED");continue;}
   emitted.put(id,in.nowMs);
   if(crossOrigin>0)confirmedCrossOrigin.put(a.timeframe,crossOrigin);
   audit(frame,"ENGINE_ACCEPTED");
   audit(frame,"ACCEPTED_TYPE_"+a.type.name());
   if(earlyStructure)audit(frame,"WEIGHTED_STRUCTURE_EARLY");
   narrated.add(new Alert(a.type,a.timeframe,a.price,a.timestampMs,earlyStructure?"EARLY":a.status,reason,a.invalidation,lo,hi,a.tradeSignal,a.reactionLevel,a.reactionTolerance,a.reactionDirection));}
  return Collections.unmodifiableList(narrated);
 }
 // The weighted early route is deliberately scoped to fresh causal BOS/CHOCH on scalping frames.
 static boolean weightedStructureEvent(CandleTimeframe tf,Type type){
  return (tf==CandleTimeframe.M3||tf==CandleTimeframe.M5||tf==CandleTimeframe.M15)&&(type==Type.BOS||type==Type.CHOCH);
 }
 static String scalpingStructureNarration(Type type){
  if(type==Type.CHOCH)return "Perubahan karakter struktur lokal, potensi pembalikan, belum memastikan reversal tren besar";
  if(type==Type.BOS)return "Penembusan struktur lokal, potensi kelanjutan arah lokal";
  throw new IllegalArgumentException("Bukan peristiwa struktur scalping");
 }
 static int weightedThreshold(CandleTimeframe tf){return tf==CandleTimeframe.M3?65:60;}
 // Fixed signed group budgets: structure 30, level context 25, price reaction 20,
 // EMA/Ichimoku 10, ADX/DI 10, oscillators 5. Neutral or missing evidence contributes zero.
 static int weightedScore(int structure,int levels,int reaction,int trend,int strength,int oscillator){
  if(structure!=30||reaction!=20||levels< -25||levels>25||trend< -10||trend>10||strength< -10||strength>10||oscillator< -5||oscillator>5)return 0;
  return Math.max(0,Math.min(100,structure+levels+reaction+trend+strength+oscillator));
 }
 private static int oriented(int vote,boolean bull){return bull?vote:-vote;}
 static int scalpingStructureScore(Input in,CandleTimeframe tf,Type type,boolean bull,long timestamp,double live){
  if(!weightedStructureEvent(tf,type)||in==null||in.candles==null||in.indicators==null||in.structures==null||!finitePositive(live))return 0;
  CandleEngine.Snapshot snap=in.candles.get(tf);
  IndicatorEngine.Result i=in.indicators.get(tf);MarketStructureEngine.Result m=in.structures.get(tf);
  if(snap==null||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||i==null||m==null||!finitePositive(i.atr14)||in.nowMs<timestamp||in.nowMs-timestamp>tf.durationMs)return 0;
  List<Candle> bars=new ArrayList<>();
  for(Candle c:snap.closed)if(c!=null&&!c.isOpen&&c.timeframe==tf&&c.isClosedAt(in.nowMs)&&CandleEngine.isValid(c,in.nowMs))bars.add(c);
  bars.sort(Comparator.comparingLong(c->c.openTimeMs));
  if(bars.size()<2||!analysisReady(i,m,bars.size())||!tf.name().equals(i.timeframe))return 0;
  Candle last=bars.get(bars.size()-1),prev=bars.get(bars.size()-2);
  if(last.closeTimeMs()!=timestamp||last.openTimeMs-prev.openTimeMs!=tf.durationMs)return 0;
  double atr=i.atr14,sign=bull?1:-1,tol=atr*.05;
  MarketStructureEngine.EventType wanted=type==Type.BOS?(bull?MarketStructureEngine.EventType.BOS_BULLISH:MarketStructureEngine.EventType.BOS_BEARISH):(bull?MarketStructureEngine.EventType.CHOCH_BULLISH:MarketStructureEngine.EventType.CHOCH_BEARISH);
  boolean held=false;
  for(MarketStructureEngine.Event ev:m.events)if(ev.type==wanted&&ev.timestampMs==timestamp&&structureBreakConfirmed(ev.type,ev.level,last.close,m.trend)
    &&sign*(last.close-ev.level)>=tol&&sign*(live-ev.level)>=tol){held=true;break;}
  if(!held||sign*(live-last.close)< -atr*.25||Math.abs(live-last.close)>atr)return 0;
  if(Math.max(sign*(last.close-prev.close),sign*(last.close-last.open))<atr*(tf==CandleTimeframe.M3?.15:.10))return 0;
  int levelVotes=oriented(DirectionContext.compare(live,i.pivot),bull);
  boolean supportNear=false,resistanceNear=false;
  for(Double p:i.swingSupports)if(finitePositive(p)&&live>=p&&live-p<=atr*.5)supportNear=true;
  for(Double p:i.swingResistances)if(finitePositive(p)&&p>=live&&p-live<=atr*.5)resistanceNear=true;
  levelVotes+=oriented((supportNear?1:0)-(resistanceNear?1:0),bull);
  SupplyDemandEngine.Result zones=in.zones==null?null:in.zones.get(tf);
  if(zones!=null&&tf.name().equals(zones.timeframe)&&zones.validity!=null&&zones.validity.startsWith("VALID CLOSED OHLC")){
   boolean supply=false,demand=false;
   for(SupplyDemandEngine.Zone zone:zones.activeZones())if(validZone(zone,tf,in.nowMs)&&zone.confirmedAtMs<=timestamp){
    int vote=DirectionContext.zoneVote(live,atr*.5,zone.lower,zone.upper,zone.type==SupplyDemandEngine.ZoneType.SUPPLY);
    supply|=vote<0;demand|=vote>0;
   }
   levelVotes+=oriented((demand?1:0)-(supply?1:0),bull);
  }
  int levels=15+10*Integer.signum(levelVotes);
  int trend=2*oriented(DirectionContext.compare(i.ema10,i.ema20)+DirectionContext.compare(i.ema20,i.ema50)+DirectionContext.compare(live,i.ema200)+DirectionContext.compare(i.tenkan9,i.kijun26)+DirectionContext.cloud(live,i.cloudAtPriceA,i.cloudAtPriceB),bull);
  int strength=0;
  if(finitePositive(i.adx14)&&i.adx14<=100&&i.adx14>=(tf==CandleTimeframe.M3?20:18)&&i.plusDi14!=null&&i.minusDi14!=null&&Double.isFinite(i.plusDi14)&&Double.isFinite(i.minusDi14)&&i.plusDi14>=0&&i.minusDi14>=0&&i.plusDi14<=100&&i.minusDi14<=100&&Math.abs(i.plusDi14-i.minusDi14)>=2)
   strength=10*oriented(Double.compare(i.plusDi14,i.minusDi14),bull);
  int oscillator=0;
  if(i.rsi14!=null&&Double.isFinite(i.rsi14)&&i.rsi14>=0&&i.rsi14<=100)oscillator+=2*oriented(Double.compare(i.rsi14,50d),bull);
  if(finitePositive(i.momentum14))oscillator+=3*oriented(Double.compare(i.momentum14,100d),bull);
  return weightedScore(30,levels,20,trend,strength,oscillator);
 }
 static boolean structureBreakConfirmed(MarketStructureEngine.EventType type,double level,double close,MarketStructureEngine.Trend trend){
  if(!Double.isFinite(level)||!Double.isFinite(close)||level<=0||close<=0)return false;
  switch(type){
   case BOS_BULLISH:case CHOCH_BULLISH:return close>level&&trend==MarketStructureEngine.Trend.BULLISH;
   case BOS_BEARISH:case CHOCH_BEARISH:return close<level&&trend==MarketStructureEngine.Trend.BEARISH;
   default:return false;
  }
 }
 private static boolean finitePositive(Double n){return n!=null&&Double.isFinite(n)&&n>0;}
 static boolean directionEvidence(boolean bull,MarketStructureEngine.Trend trend,Double e20,Double e50,Double adx,Double plus,Double minus,Double rsi,Double momentum,Double atr,double close){
  if(!finitePositive(e20)||!finitePositive(e50)||!finitePositive(adx)||plus==null||minus==null||!Double.isFinite(plus)||!Double.isFinite(minus)||plus<0||minus<0||plus>100||minus>100||rsi==null||!Double.isFinite(rsi)||rsi<0||rsi>100||!finitePositive(momentum)||!finitePositive(atr)||!Double.isFinite(close)||close<=0||adx<20||adx>100)return false;
  return bull?trend==MarketStructureEngine.Trend.BULLISH&&e20>e50&&close>e20&&plus>minus&&rsi>50&&momentum>100:
   trend==MarketStructureEngine.Trend.BEARISH&&e20<e50&&close<e20&&minus>plus&&rsi<50&&momentum<100;
 }
 static boolean monitoringDirectionEvidence(MonitoringRole role,boolean bull,MarketStructureEngine.Trend trend,Double e20,Double e50,Double adx,Double plus,Double minus,Double rsi,Double momentum,Double atr,double close){
  if(role!=MonitoringRole.MAIN_TREND&&role!=MonitoringRole.LONG_TERM)
   return directionEvidence(bull,trend,e20,e50,adx,plus,minus,rsi,momentum,atr,close);
  // Slow-frame monitoring only: structure and EMA remain mandatory; one neutral momentum oscillator may be tolerated.
  if(!finitePositive(e20)||!finitePositive(e50)||!finitePositive(adx)||adx<20||adx>100||
     plus==null||minus==null||!Double.isFinite(plus)||!Double.isFinite(minus)||plus<0||minus<0||plus>100||minus>100||
     rsi==null||!Double.isFinite(rsi)||rsi<0||rsi>100||!finitePositive(momentum)||!finitePositive(atr)||!finitePositive(close))return false;
  return bull?trend==MarketStructureEngine.Trend.BULLISH&&e20>e50&&close>e20&&plus>minus&&rsi>=50&&momentum>=100&&(rsi>50||momentum>100):
   trend==MarketStructureEngine.Trend.BEARISH&&e20<e50&&close<e20&&minus>plus&&rsi<=50&&momentum<=100&&(rsi<50||momentum<100);
 }
 // A strong opposite close beyond the previous candle extreme invalidates monitoring direction,
 // independently of lagging EMA. This is a veto, not an opposite entry signal.
 static boolean oppositeImpulse(boolean bull,double open,double close,double previousHigh,double previousLow,double live,Double atr){
  if(!finitePositive(open)||!finitePositive(close)||!finitePositive(previousHigh)||!finitePositive(previousLow)||previousHigh<previousLow||!finitePositive(live)||!finitePositive(atr))return false;
  return bull?open-close>=atr*.5&&close<previousLow&&live<previousLow:
   close-open>=atr*.5&&close>previousHigh&&live>previousHigh;
 }
 private static boolean opposingPricePressure(Input in,CandleTimeframe tf,boolean bull,double live){
  if(in==null||in.candles==null||in.indicators==null)return false;
  CandleEngine.Snapshot snap=in.candles.get(tf);IndicatorEngine.Result ir=in.indicators.get(tf);
  if(snap==null||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||ir==null||ir.validity!=IndicatorEngine.Validity.LIVE)return false;
  List<Candle> bars=new ArrayList<>();
  for(Candle c:snap.closed)if(c!=null&&!c.isOpen&&c.timeframe==tf&&c.isClosedAt(in.nowMs)&&CandleEngine.isValid(c,in.nowMs))bars.add(c);
  bars.sort(Comparator.comparingLong(c->c.openTimeMs));
  if(bars.size()<2)return false;
  Candle last=bars.get(bars.size()-1),prev=bars.get(bars.size()-2);
  if(last.openTimeMs-prev.openTimeMs!=tf.durationMs||in.nowMs-last.closeTimeMs()>tf.durationMs)return false;
  return oppositeImpulse(bull,last.open,last.close,prev.high,prev.low,live,ir.atr14);
 }
 // Known opposing M15 direction defeats M3/M5 monitoring; a fresh strong
 // opposing M1 impulse vetoes M3/M5/M15 while price holds beyond the broken level.
 // Missing M15/M1 evidence alone is not a new rejection. Zone information is independent.
 static boolean scalpCounterEvidence(CandleTimeframe tf,int m15,boolean oppositeM1){
  return (tf==CandleTimeframe.M3||tf==CandleTimeframe.M5)?m15==-1||oppositeM1:tf==CandleTimeframe.M15&&oppositeM1;
 }
 private static boolean scalpCounterEvidence(Input in,CandleTimeframe tf,boolean bull,double live){
  if(tf!=CandleTimeframe.M3&&tf!=CandleTimeframe.M5&&tf!=CandleTimeframe.M15)return false;
  int m15=tf==CandleTimeframe.M15?0:earlyFrameDirection(in,CandleTimeframe.M15,bull);
  return scalpCounterEvidence(tf,m15,opposingPricePressure(in,CandleTimeframe.M1,bull,live));
 }
 // Monitoring only: reject a materially adverse live move before speaking a stale direction.
 static boolean liveDirectionRetained(boolean bull,double origin,double live,Double atr){
  if(!finitePositive(origin)||!finitePositive(live)||!finitePositive(atr))return false;
  return (bull?live-origin:origin-live)>=-atr*.25;
 }
 /** Recheck directional monitoring against the latest completed analysis, without recalculating on the audio thread. */
 public static boolean directionStillValid(Alert a,Input latest,double price,long now){
  if(a==null)return false;
  if(isZoneInformation(a.type))return zoneStillValid(a,latest,price,now);
  if(isTradeAlert(a.type))return tradeDirectionStillValid(a,latest,price,now);
  if(a.type==Type.TREND_SIDEWAYS)return trendRegimeStillValid(a,latest,price,now);
  if((a.type==Type.TREND_BULLISH_CONTINUATION||a.type==Type.TREND_BEARISH_CONTINUATION)&&!trendRegimeStillValid(a,latest,price,now))return false;
  if(!supportsMonitoringTimeframe(a.timeframe)||a.reason==null)return false;
  CandleTimeframe tf=CandleTimeframe.valueOf(a.timeframe);
  int direction=alertDirection(a);if(direction==0)return false;
  boolean bull=direction==1;
  if(latest==null||latest.indicators==null||latest.structures==null||latest.candles==null||!alignsWithLive(a,price,now))return false;
  IndicatorEngine.Result currentIndicator=latest.indicators.get(tf);
  if(currentIndicator==null||!liveDirectionRetained(bull,a.price,price,currentIndicator.atr14))return false;
  Input current=new Input(latest.candles,latest.indicators,latest.structures,latest.zones,latest.patterns,latest.signals,now);
  if(tf.durationMs<=CandleTimeframe.M30.durationMs){
   ScalpCandleContext reference=ScalpCandleContext.evaluate(current,price);
   if(tf.durationMs<=CandleTimeframe.M15.durationMs&&!reference.permits(bull,earlyFrameDirection(current,CandleTimeframe.M15,bull)))return false;
   if(a.reason.contains("Konteks H1/H4: ")){
    HigherTimeframeContext.State higher=higherTimeframeContext(current,bull,reference);
    if(!a.reason.contains("Konteks H1/H4: "+higher.label))return false;
   }
   // Do not narrate a candle-1 location/pressure that no longer matches the executable market context.
   if(a.reason.contains("Referensi candle 1: ")&&!a.reason.contains("Referensi candle 1: "+reference.summary()+";"))return false;
  }
  MarketStructureEngine.Result currentStructure=current.structures.get(tf);
  if(currentStructure==null||MarketStructureEngine.transitionOpposes(currentStructure.transition,bull))return false;
  if(opposingPricePressure(current,tf,bull,price)||scalpCounterEvidence(current,tf,bull,price))return false;
  if(weightedStructureEvent(tf,a.type)){
   if(scalpingStructureScore(current,tf,a.type,bull,a.timestampMs,price)<weightedThreshold(tf))return false;
   if("EARLY".equals(a.status))return alignsWithLive(a,price,now);
  }
  if(earlyFrameDirection(current,tf,bull)!=1||!confirmsDirection(current.indicators.get(tf),current.structures.get(tf),bull,price))return false;
  if(tf==CandleTimeframe.M2||tf==CandleTimeframe.M3)return scalpConfirmation(tf,earlyFrameDirection(current,CandleTimeframe.M3,bull),earlyFrameDirection(current,CandleTimeframe.M5,bull),earlyFrameDirection(current,CandleTimeframe.M15,bull));
  if(tf==CandleTimeframe.M1){IndicatorEngine.Result ir=current.indicators.get(tf);return m1Quality(ir.adx14,earlyFrameDirection(current,CandleTimeframe.M2,bull),earlyFrameDirection(current,CandleTimeframe.M3,bull),earlyFrameDirection(current,CandleTimeframe.M5,bull),ir.rsi14,bull);}
  return true;
 }
 /** Uses the same 20 closed bars for display and delivery, never an open candle. */
 static double[] sidewaysBounds(List<Candle> bars){
  if(bars==null||bars.size()<20)return new double[]{Double.NaN,Double.NaN};
  double lo=Double.POSITIVE_INFINITY,hi=Double.NEGATIVE_INFINITY;
  for(int j=bars.size()-20;j<bars.size();j++){
   Candle bar=bars.get(j);if(bar==null||bar.isOpen||!finitePositive(bar.low)||!finitePositive(bar.high)||bar.low>bar.high)return new double[]{Double.NaN,Double.NaN};
   lo=Math.min(lo,bar.low);hi=Math.max(hi,bar.high);
  }
  return lo<hi?new double[]{lo,hi}:new double[]{Double.NaN,Double.NaN};
 }
 static TrendContinuationEngine.State expectedRegime(Type type){
  if(type==Type.TREND_BULLISH_CONTINUATION)return TrendContinuationEngine.State.BULLISH;
  if(type==Type.TREND_BEARISH_CONTINUATION)return TrendContinuationEngine.State.BEARISH;
  if(type==Type.TREND_SIDEWAYS)return TrendContinuationEngine.State.SIDEWAYS;
  return TrendContinuationEngine.State.UNKNOWN;
 }
 /** A confirmed regime is tied to its closing candle and current valid analysis. */
 static boolean trendRegimeStillValid(Alert a,Input latest,double price,long now){
  if(a==null||latest==null||latest.candles==null||latest.indicators==null||latest.structures==null||!alignsWithLive(a,price,now))return false;
  TrendContinuationEngine.State expected=expectedRegime(a.type);if(expected==TrendContinuationEngine.State.UNKNOWN)return false;
  CandleTimeframe tf=CandleTimeframe.valueOf(a.timeframe);
  if(latest.nowMs<=0||now<latest.nowMs||now-latest.nowMs>tf.durationMs)return false;
  CandleEngine.Snapshot snap=latest.candles.get(tf);
  if(snap==null||snap.timeframe!=tf||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE)return false;
  List<Candle> valid=new ArrayList<>();
  for(Candle bar:snap.closed)if(bar!=null&&!bar.isOpen&&bar.timeframe==tf&&bar.isClosedAt(now)&&CandleEngine.isValid(bar,now))valid.add(bar);
  valid.sort(Comparator.comparingLong(bar->bar.openTimeMs));
  int n=valid.size();if(n<2)return false;
  for(int j=1;j<n;j++)if(valid.get(j).openTimeMs<=valid.get(j-1).openTimeMs)return false;
  Candle last=valid.get(n-1),previous=valid.get(n-2);
  if(last.closeTimeMs()!=a.timestampMs||last.openTimeMs-previous.openTimeMs!=tf.durationMs)return false;
  IndicatorEngine.Result i=latest.indicators.get(tf);MarketStructureEngine.Result m=latest.structures.get(tf);
  if(i==null||m==null||i.updatedAtMs<last.closeTimeMs()||m.updatedAtMs<last.closeTimeMs())return false;
  if(TrendContinuationEngine.currentRegime(tf,i,m,last.close,now,n)!=expected||TrendContinuationEngine.currentRegime(tf,i,m,price,now,n)!=expected)return false;
  if(expected==TrendContinuationEngine.State.SIDEWAYS){
   double[] bounds=sidewaysBounds(valid);
   return Double.compare(bounds[0],a.liveLower)==0&&Double.compare(bounds[1],a.liveUpper)==0&&price>bounds[0]&&price<bounds[1];
  }
  return true;
 }
 private static boolean tradeDirectionStillValid(Alert a,Input latest,double price,long now){
  if(a.tradeSignal==null||latest==null||latest.signals==null||latest.candles==null||latest.indicators==null||latest.structures==null||!alignsWithLive(a,price,now))return false;
  boolean matching=false;for(SignalScoringEngine.Result current:latest.signals)if(SignalScoringEngine.samePublishedSetupStillValid(a.tradeSignal,current,now)){matching=true;break;}
  if(!matching)return false;
  boolean bull=a.type==Type.BUY_CONFIRMED;
  IndicatorEngine.Result ir=latest.indicators.get(CandleTimeframe.M5);
  MarketStructureEngine.Result ms=latest.structures.get(CandleTimeframe.M5);
  double originalMid=a.tradeSignal.entry+(bull?-1:1)*a.tradeSignal.spread/2;
  if(ir==null||ms==null||!liveDirectionRetained(bull,originalMid,price,ir.atr14)||MarketStructureEngine.transitionOpposes(ms.transition,bull))return false;
  Input current=new Input(latest.candles,latest.indicators,latest.structures,latest.zones,latest.patterns,latest.signals,now);
  return !opposingPricePressure(current,CandleTimeframe.M5,bull,price)&&!scalpCounterEvidence(current,CandleTimeframe.M5,bull,price);
 }
 private static boolean confirmsDirection(IndicatorEngine.Result i,MarketStructureEngine.Result m,boolean bull,double close){
  return i!=null&&m!=null&&i.validity==IndicatorEngine.Validity.LIVE&&i.timeframe.equals(m.timeframe)&&i.closedBars==m.closedBars&&
   monitoringDirectionEvidence(monitoringRole(CandleTimeframe.valueOf(i.timeframe)),bull,m.trend,i.ema20,i.ema50,i.adx14,i.plusDi14,i.minusDi14,i.rsi14,i.momentum14,i.atr14,close);
 }
 // Dimensionless EMA separation and price displacement; monitoring only.
 static boolean adaptiveNoiseQuality(CandleTimeframe frame,Double e20,Double e50,Double atr,double price){
  if(!finitePositive(e20)||!finitePositive(e50)||!finitePositive(atr)||!finitePositive(price))return false;
  double separation,displacement;
  switch(frame){
   case M1:separation=.15;displacement=.10;break;
   case M2:separation=.10;displacement=.075;break;
   case M3:separation=.05;displacement=.05;break;
   default:return true;
  }
  return Math.abs(e20-e50)/atr>=separation&&Math.abs(price-e20)/atr>=displacement;
 }
 static boolean scalpConfirmation(CandleTimeframe frame,int m3,int m5,int m15){
  if(frame==CandleTimeframe.M2)return m3==1&&m5==1;
  if(frame==CandleTimeframe.M3)return m5==1||(m5==0&&m15==1);
  return true;
 }
 // M1 publication only: missing higher-frame evidence is not confirmation.
 static boolean m1Quality(Double adx,int m2,int m3,int m5,Double rsi,boolean bull){
  return adx!=null&&Double.isFinite(adx)&&adx>=25&&adx<=100&&m2==1&&m3==1&&m5==1&&rsi!=null&&Double.isFinite(rsi)&&rsi>=0&&rsi<=100&&(bull?rsi>=55:rsi<=45);
 }
 static boolean m1Persistence(List<Candle> bars,boolean bull){
  int n=bars.size();if(n<52)return false;
  Candle a=bars.get(n-2),b=bars.get(n-1);
  if(b.openTimeMs-a.openTimeMs!=CandleTimeframe.M1.durationMs)return false;
  double e20=ema(bars,n,20),p20=ema(bars,n-1,20),e50=ema(bars,n,50),p50=ema(bars,n-1,50);
  return bull?e20>p20&&e50>p50&&e20>e50&&p20>p50&&a.close>p20&&b.close>e20&&a.close>a.open&&b.close>b.open:
   e20<p20&&e50<p50&&e20<e50&&p20<p50&&a.close<p20&&b.close<e20&&a.close<a.open&&b.close<b.open;
 }
 public static HigherTimeframeContext.State higherTimeframeContext(Input in,boolean bull,double live){
  return higherTimeframeContext(in,bull,ScalpCandleContext.evaluate(in,live));
 }
 private static HigherTimeframeContext.State higherTimeframeContext(Input in,boolean bull,ScalpCandleContext reference){
  if(in==null||in.candles==null||in.indicators==null||in.structures==null||reference==null)return HigherTimeframeContext.State.PARTIAL;
  MarketStructureEngine.Result h1=in.structures.get(CandleTimeframe.H1),h4=in.structures.get(CandleTimeframe.H4);
  int one=ScalpCandleContext.reconcile(closedHigherDirection(in,CandleTimeframe.H1,bull),bull,reference.h1);
  int four=ScalpCandleContext.reconcile(closedHigherDirection(in,CandleTimeframe.H4,bull),bull,reference.h4);
  return HigherTimeframeContext.classify(bull,one,four,recentHigherTransition(in,CandleTimeframe.H1,h1),recentHigherTransition(in,CandleTimeframe.H4,h4));
 }
 private static MarketStructureEngine.Transition recentHigherTransition(Input in,CandleTimeframe tf,MarketStructureEngine.Result result){
  if(result==null)return null;
  if(result.transition!=MarketStructureEngine.Transition.CONFIRMED_BULLISH&&result.transition!=MarketStructureEngine.Transition.CONFIRMED_BEARISH)return result.transition;
  // The state may persist for many bars; only the most recent two closed-bar windows are a new reversal.
  return HigherTimeframeContext.recentReversal(result.transitionConfirmedAtMs,in.nowMs,tf.durationMs)?result.transition:MarketStructureEngine.Transition.NONE;
 }
 private static int closedHigherDirection(Input in,CandleTimeframe tf,boolean bull){
  int d=earlyFrameDirection(in,tf,bull);
  MarketStructureEngine.Result s=in.structures.get(tf);
  if(d==0||s==null||s.validity==null||!s.validity.startsWith("VALID CLOSED OHLC")||MarketStructureEngine.transitionOpposes(s.transition,d==1?bull:!bull))return 0;
  return d;
 }
 private static int earlyFrameDirection(Input in,CandleTimeframe tf,boolean bull){
  CandleEngine.Snapshot snap=in.candles.get(tf);
  if(snap==null||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE)return 0;
  Candle last=null;
  for(Candle bar:snap.closed)if(bar!=null&&!bar.isOpen&&bar.timeframe==tf&&bar.isClosedAt(in.nowMs)&&CandleEngine.isValid(bar,in.nowMs)&&(last==null||bar.openTimeMs>last.openTimeMs))last=bar;
  if(last==null||in.nowMs<last.closeTimeMs()||in.nowMs-last.closeTimeMs()>tf.durationMs)return 0;
  IndicatorEngine.Result ir=in.indicators==null?null:in.indicators.get(tf);
  MarketStructureEngine.Result ms=in.structures==null?null:in.structures.get(tf);
  if(confirmsDirection(ir,ms,!bull,last.close))return -1;
  return confirmsDirection(ir,ms,bull,last.close)?1:0;
 }
 static MarketStructureEngine.Trend trendConsensus(int bull,int bear){
  return bull>=2&&bear==0?MarketStructureEngine.Trend.BULLISH:bear>=2&&bull==0?MarketStructureEngine.Trend.BEARISH:MarketStructureEngine.Trend.UNKNOWN;
 }
 static String relativeTrendContext(boolean bullish,MarketStructureEngine.Trend trend,String label){
  if(trend==MarketStructureEngine.Trend.BULLISH)return bullish?"searah "+label+" bullish":"Potensi koreksi bearish terhadap "+label+" bullish";
  if(trend==MarketStructureEngine.Trend.BEARISH)return bullish?"Potensi koreksi bullish terhadap "+label+" bearish":"searah "+label+" bearish";
  return "arah "+label+" belum terkonfirmasi";
 }
 private static MarketStructureEngine.Trend groupTrend(Input in,MonitoringRole role){
  int bull=0,bear=0;
  for(CandleTimeframe tf:CandleTimeframe.values()){
   if(monitoringRole(tf)!=role)continue;
   CandleEngine.Snapshot snap=in.candles.get(tf);
   IndicatorEngine.Result ir=in.indicators==null?null:in.indicators.get(tf);
   MarketStructureEngine.Result ms=in.structures==null?null:in.structures.get(tf);
   if(snap==null||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE)continue;
   Candle last=null;
   for(Candle bar:snap.closed)if(bar!=null&&!bar.isOpen&&bar.timeframe==tf&&bar.isClosedAt(in.nowMs)&&CandleEngine.isValid(bar,in.nowMs)&&(last==null||bar.openTimeMs>last.openTimeMs))last=bar;
   if(last==null||in.nowMs-last.closeTimeMs()>tf.durationMs)continue;
   if(confirmsDirection(ir,ms,true,last.close)&&DirectionContext.evaluate(role,true,ir,last.close,last.closeTimeMs(),in.zones==null?null:in.zones.get(tf),in.patterns==null?null:in.patterns.get(tf)).accepted())bull++;
   if(confirmsDirection(ir,ms,false,last.close)&&DirectionContext.evaluate(role,false,ir,last.close,last.closeTimeMs(),in.zones==null?null:in.zones.get(tf),in.patterns==null?null:in.patterns.get(tf)).accepted())bear++;
  }
  return trendConsensus(bull,bear);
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
 static int supplyBreakDirection(SupplyDemandEngine.BreakoutType type,SupplyDemandEngine.RetestStatus retest,double level,double close,double tol){
  if(type==null)return 0;
  int expected;
  switch(type){
   case VALID_UP:case FALSE_DOWN:expected=1;break;
   case VALID_DOWN:case FALSE_UP:expected=-1;break;
   case RETEST_UP:case RETEST_DOWN:
    if(retest!=SupplyDemandEngine.RetestStatus.RETESTED_REJECTED&&retest!=SupplyDemandEngine.RetestStatus.RETESTED_ACCEPTED)return 0;
    expected=type==SupplyDemandEngine.BreakoutType.RETEST_UP?1:-1;
    if(retest==SupplyDemandEngine.RetestStatus.RETESTED_ACCEPTED)expected=-expected;
    break;
   default:return 0;
  }
  return LevelReaction.holds(expected,level,tol,close)?expected:0;
 }
 private void emitLevel(List<Alert> out,Type type,CandleTimeframe tf,Candle c,String note,double level,double tol,int direction,long now){
  if(!LevelReaction.holds(direction,level,tol,c.close)){audit(tf,"LEVEL_REACTION_UNCONFIRMED");return;}
  Long last=emitted.get(type+":"+tf.name());if(last!=null&&(now<last||now-last<cooldownMs))return;
  String reason=note+"; Potensi "+(direction>0?"bullish":"bearish")+"; level "+fmt(level);
  String invalidation="Harga kembali ke area toleransi level "+fmt(level);
  out.add(new Alert(type,tf.name(),c.close,c.closeTimeMs(),"CONFIRMED",reason,invalidation,Double.NaN,Double.NaN,null,level,tol,direction));
 }
 private void emit(List<Alert>o,String k,Type t,String tf,double p,long ts,String st,String r,String v,long now){String id=t+":"+tf;Long last=emitted.get(id);if(last!=null&&(now<last||now-last<cooldownMs))return;o.add(new Alert(t,tf,p,ts,st,r,v));}
 private static double ema(List<Candle>b,int end,int n){if(end<n)return Double.NaN;double v=0;for(int i=0;i<n;i++)v+=b.get(i).close;v/=n;double a=2d/(n+1);for(int i=n;i<end;i++)v=a*b.get(i).close+(1-a)*v;return v;}
 private static double atr(List<Candle>b){double v=0;for(int i=b.size()-14;i<b.size();i++){Candle c=b.get(i),p=b.get(i-1);v+=Math.max(c.high-c.low,Math.max(Math.abs(c.high-p.close),Math.abs(c.low-p.close)));}return v/14;}
 private static double body(Candle c){return Math.abs(c.close-c.open);}private static double lower(Candle c){return Math.min(c.open,c.close)-c.low;}private static double upper(Candle c){return c.high-Math.max(c.open,c.close);}
 private static Double below(List<Double>x,double p){Double v=null;for(Double n:x)if(n!=null&&n<p&&(v==null||n>v))v=n;return v;}private static Double above(List<Double>x,double p){Double v=null;for(Double n:x)if(n!=null&&n>p&&(v==null||n<v))v=n;return v;}
 private static String fmt(double x){return String.format(Locale.US,"%.2f",x);}
}
