package com.xauusdpro99;

import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.pattern.CandlePatternEngine;
import com.xauusdpro99.data.structure.*;
import com.xauusdpro99.data.signal.*;
import java.util.*;
import static org.junit.Assert.*;

/** Instrumentation-only replay. Close-price proxy is NOT a historical executable quote. */
final class EntryRiskHistoricalReplay {
 private static String candleReference(com.xauusdpro99.data.alert.ClosedCandleReference.View v){
  if(v.candle1==null)return "INCOMPLETE";
  Candle c=v.candle1;
  return c.closeTimeMs()+","+c.open+","+c.high+","+c.low+","+c.close+","+v.midpoint+","+v.pressure+","+v.position+","+v.liveBias;
 }
 static void audit(Map<?,?> raw) throws Exception {
  EnumMap<CandleTimeframe,CandleEngine.Snapshot> originals=new EnumMap<>(CandleTimeframe.class);
  for(Object v:raw.values()) if(v instanceof CandleEngine.Snapshot){
   CandleEngine.Snapshot s=(CandleEngine.Snapshot)v; originals.put(s.timeframe,s);
  }
  CandleEngine.Snapshot minute=originals.get(CandleTimeframe.M1);
  if(minute==null){android.util.Log.i("RiskReplay","RISK_REPLAY_BLOCKED missing M1");return;}
  java.lang.reflect.Constructor<CandleEngine.Snapshot> ctor=CandleEngine.Snapshot.class.getDeclaredConstructor(CandleTimeframe.class,List.class,Candle.class,CandleEngine.DataKind.class,CandleEngine.SourceStatus.class,String.class,long.class,long.class,int.class,int.class);
  ctor.setAccessible(true);
  EnumMap<SignalScoringEngine.Direction,Integer> counts=new EnumMap<>(SignalScoringEngine.Direction.class);
  for(SignalScoringEngine.Direction d:SignalScoringEngine.Direction.values())counts.put(d,0);
  int attempts=0;
  Map<String,Integer> directionByEvent=new HashMap<>();
  Set<String> conflictingEvents=new HashSet<>();
  Map<String,Integer> alertOutcomes=new TreeMap<>();
  Map<String,Integer> scalpOutcomes=new TreeMap<>();
  Map<String,Integer> horizonOutcomes=new TreeMap<>();
  Map<String,List<Double>> horizonMoves=new TreeMap<>();
  Set<String> scalpEvents=new HashSet<>();
  Map<String,List<Double>> scalpMoves=new TreeMap<>();
  com.xauusdpro99.data.alert.MarketAlertEngine replayAlerts=new com.xauusdpro99.data.alert.MarketAlertEngine();
  Map<String,Integer> targetOutcomes=new TreeMap<>();
  Map<String,Integer> breakoutOutcomes=new TreeMap<>();
  Set<String> evaluatedBreakouts=new HashSet<>();
  Map<String,Integer> directionOutcomes=new TreeMap<>();
  Map<String,Integer> trendPathOutcomes=new TreeMap<>();
  EnumMap<CandleTimeframe,Map<Long,Candle>> outcomeBars=new EnumMap<>(CandleTimeframe.class);
  for(CandleEngine.Snapshot original:originals.values()){
   Map<Long,Candle> byOpen=new HashMap<>();
   for(Candle bar:original.closed)if(!bar.isOpen&&CandleEngine.isValid(bar,bar.closeTimeMs()))byOpen.put(bar.openTimeMs,bar);
   outcomeBars.put(original.timeframe,byOpen);
  }
  Set<String> evaluatedDirectionBars=new HashSet<>();
  int blockedGeometryChecked=0, provenanceChecked=0;
  Map<String,Integer> stopCapRejected=new TreeMap<>();
  Map<String,Integer> stopIsolation=new TreeMap<>();
  int warmupChecked=0, liveChecked=0, numericChecked=0;
  int adxChecked=0,swingChecked=0;
  Map<String,Integer> numericByTf=new TreeMap<>();
  Map<String,Integer> coverage=new TreeMap<>();
  Map<String,Integer> reasons=new TreeMap<>();
  List<Candle> chronologicalAnchors=new ArrayList<>(minute.closed);
  chronologicalAnchors.sort(Comparator.comparingLong(b->b.openTimeMs));
  for(Candle anchor:chronologicalAnchors){
   long now=anchor.closeTimeMs(); double price=anchor.close;
   if(!CandleEngine.isValid(anchor,now)||anchor.isOpen)continue;
   EnumMap<CandleTimeframe,CandleEngine.Snapshot> c=new EnumMap<>(CandleTimeframe.class);
   for(CandleEngine.Snapshot original:originals.values()){
    List<Candle> bars=new ArrayList<>();
    for(Candle b:original.closed)if(!b.isOpen&&b.closeTimeMs()<=now&&CandleEngine.isValid(b,now))bars.add(b);
    bars.sort(Comparator.comparingLong(b->b.openTimeMs));
    if(!bars.isEmpty())c.put(original.timeframe,ctor.newInstance(original.timeframe,bars,null,original.kind,CandleEngine.SourceStatus.LIVE,"TEST REPLAY ONLY",now,bars.get(bars.size()-1).openTimeMs,0,0));
   }
   EnumMap<CandleTimeframe,IndicatorEngine.Result> i=new EnumMap<>(CandleTimeframe.class);
   EnumMap<CandleTimeframe,MarketStructureEngine.Result> m=new EnumMap<>(CandleTimeframe.class);
   EnumMap<CandleTimeframe,SupplyDemandEngine.Result> z=new EnumMap<>(CandleTimeframe.class);
   EnumMap<CandleTimeframe,List<CandlePatternEngine.Pattern>> p=new EnumMap<>(CandleTimeframe.class);
   for(CandleEngine.Snapshot s:c.values()){
    i.put(s.timeframe,new IndicatorEngine().calculate(s,c.get(CandleTimeframe.D1),now));
    m.put(s.timeframe,new MarketStructureEngine().analyze(s,now));
    z.put(s.timeframe,new SupplyDemandEngine().analyze(s,price,now));
   }
   for(CandleTimeframe tf:CandleTimeframe.values()){
    CandleEngine.Snapshot snap=c.get(tf);
    IndicatorEngine.Result indicator=i.get(tf);
    int bars=snap==null?0:snap.closed.size();
    if(indicator!=null && bars<200){
     assertFalse("EMA200 warmup must not be LIVE "+tf,indicator.validity==IndicatorEngine.Validity.LIVE);
     assertNull("EMA200 must not be fabricated "+tf,indicator.ema200);
     warmupChecked++;
    }
    if(indicator!=null && indicator.validity==IndicatorEngine.Validity.LIVE){
     assertTrue("LIVE requires EMA200 warmup "+tf,bars>=200);
     assertNotNull("LIVE requires EMA200 "+tf,indicator.ema200);
     assertTrue("LIVE EMA200 finite "+tf,Double.isFinite(indicator.ema200));
     liveChecked++;
    }
    if(indicator!=null && bars>=15 && indicator.momentum14!=null){
     double last=snap.closed.get(bars-1).close;
     assertEquals("Actual OHLC momentum "+tf,last/snap.closed.get(bars-15).close*100d,indicator.momentum14,1e-8);
     if(indicator.atr14!=null)assertEquals("Actual OHLC ATR percent "+tf,indicator.atr14/last*100d,indicator.atrPercent,1e-8);
     if(indicator.rsi14!=null)assertTrue("RSI bounds "+tf,indicator.rsi14>=0&&indicator.rsi14<=100);
     if(indicator.adx14!=null)assertTrue("ADX bounds "+tf,indicator.adx14>=0&&indicator.adx14<=100.0000001);
     numericChecked++;
     numericByTf.merge(tf.name(),1,Integer::sum);
    }
    if(indicator!=null && snap!=null){
     Double[] emas={indicator.ema10,indicator.ema20,indicator.ema50,indicator.ema100,indicator.ema200};
     int[] periods={10,20,50,100,200};
     for(int k=0;k<periods.length;k++){
      int n=periods[k];
      if(bars<n){assertNull("EMA warmup "+tf+" "+n,emas[k]);continue;}
      double q=(n-1d)/(n+1d), seed=0, expected=0;
      for(int j=0;j<n;j++)seed+=snap.closed.get(j).close/n;
      expected=seed*Math.pow(q,bars-n);
      for(int j=n;j<bars;j++)expected+=(1-q)*snap.closed.get(j).close*Math.pow(q,bars-1-j);
      assertNotNull("EMA missing "+tf+" "+n,emas[k]);
      assertEquals("EMA weighted closed OHLC "+tf+" "+n,expected,emas[k],1e-7);
     }
     Double[] midpoints={indicator.tenkan9,indicator.kijun26,indicator.senkouB52};
     int[] windows={9,26,52};
     for(int k=0;k<windows.length;k++){
      int n=windows[k];
      if(bars<n){assertNull("Ichimoku warmup "+tf,midpoints[k]);continue;}
      double hi=Double.NEGATIVE_INFINITY,lo=Double.POSITIVE_INFINITY;
      for(int j=bars-n;j<bars;j++){hi=Math.max(hi,snap.closed.get(j).high);lo=Math.min(lo,snap.closed.get(j).low);}
      assertNotNull(midpoints[k]);
      assertEquals("Ichimoku closed window "+tf,(hi+lo)/2,midpoints[k],1e-8);
     }
     if(indicator.tenkan9!=null&&indicator.kijun26!=null){
      assertNotNull(indicator.senkouA);
      assertEquals("Ichimoku span A "+tf,(indicator.tenkan9+indicator.kijun26)/2,indicator.senkouA,1e-8);
     }
    }
    if(indicator!=null && snap!=null && bars>=15){
     double gain=0,loss=0,tr=0,plus=0,minus=0;
     for(int j=1;j<bars;j++){
      Candle a=snap.closed.get(j-1),b=snap.closed.get(j);
      double w=Math.pow(13d/14d,bars-1-Math.max(j,14))/14d;
      double delta=b.close-a.close,up=b.high-a.high,down=a.low-b.low;
      gain+=w*Math.max(delta,0);loss+=w*Math.max(-delta,0);
      tr+=w*Math.max(b.high-b.low,Math.max(Math.abs(b.high-a.close),Math.abs(b.low-a.close)));
      plus+=w*(up>down&&up>0?up:0);
      minus+=w*(down>up&&down>0?down:0);
     }
     assertNotNull(indicator.rsi14);assertNotNull(indicator.atr14);
     assertEquals("RSI weighted reference "+tf,gain+loss==0?50:100*gain/(gain+loss),indicator.rsi14,1e-7);
     assertEquals("ATR weighted reference "+tf,tr,indicator.atr14,1e-7);
     if(bars>=28){
      assertNotNull(indicator.plusDi14);assertNotNull(indicator.minusDi14);
      assertEquals("DI+ weighted reference "+tf,tr==0?0:100*plus/tr,indicator.plusDi14,1e-7);
      assertEquals("DI- weighted reference "+tf,tr==0?0:100*minus/tr,indicator.minusDi14,1e-7);
     }
    }
    if(indicator!=null && c.containsKey(CandleTimeframe.D1)){
     List<Candle> days=c.get(CandleTimeframe.D1).closed;
     Candle day=days.get(days.size()-1);
     double pivot=(day.high+day.low+day.close)/3d,range=day.high-day.low;
     Double[] actual={indicator.pivot,indicator.r1,indicator.r2,indicator.r3,indicator.s1,indicator.s2,indicator.s3};
     double[] expected={pivot,2*pivot-day.low,pivot+range,day.high+2*(pivot-day.low),2*pivot-day.high,pivot-range,day.low-2*(day.high-pivot)};
     for(int k=0;k<actual.length;k++){assertNotNull(actual[k]);assertEquals("Daily pivot "+tf,expected[k],actual[k],1e-8);}
    }
    if(indicator!=null && snap!=null){
     if(bars>=28){
      double pos=0,neg=0,expectedAdx=0;
      for(int j=1;j<bars;j++){
       Candle a=snap.closed.get(j-1),b=snap.closed.get(j);
       double up=b.high-a.high,down=a.low-b.low;
       double pd=up>down&&up>0?up:0,md=down>up&&down>0?down:0;
       if(j<=14){pos+=pd/14;neg+=md/14;}
       else{pos=pos*13/14+pd/14;neg=neg*13/14+md/14;}
       if(j>=14){
        double dx=pos+neg==0?0:100*Math.abs(pos-neg)/(pos+neg);
        expectedAdx+=dx*Math.pow(13d/14d,bars-1-Math.max(j,27))/14;
       }
      }
      assertNotNull(indicator.adx14);
      assertEquals("ADX weighted DX reference "+tf,expectedAdx,indicator.adx14,1e-7);
      adxChecked++;
     }else assertNull("ADX warmup "+tf,indicator.adx14);
     List<Double> support=new ArrayList<>(),resistance=new ArrayList<>();
     for(int j=bars-3;j>=2;j--){
      Candle b=snap.closed.get(j);
      boolean low=true,high=true;
      for(int k:new int[]{j-2,j-1,j+1,j+2}){
       low &= b.low<snap.closed.get(k).low;
       high &= b.high>snap.closed.get(k).high;
      }
      if(low&&support.size()<5)support.add(b.low);
      if(high&&resistance.size()<5)resistance.add(b.high);
     }
     assertEquals("Confirmed swing support "+tf,support,indicator.swingSupports);
     assertEquals("Confirmed swing resistance "+tf,resistance,indicator.swingResistances);
     swingChecked++;
    }
    coverage.merge(tf.name()+" bars="+bars+" indicator="+(indicator==null?"MISSING":indicator.validity),1,Integer::sum);
    if(snap!=null)for(Candle bar:snap.closed)assertTrue("Replay lookahead "+tf,bar.closeTimeMs()<=now);
   }
   // Evaluate only events known at the anchor close. Future bars are outcome labels.
   for(Map.Entry<CandleTimeframe,MarketStructureEngine.Result> item:m.entrySet()){
    CandleTimeframe tf=item.getKey();
    for(MarketStructureEngine.Event event:item.getValue().events){
     if(event.timestampMs!=now||!Double.isFinite(event.level)||event.level<=0)continue;
     String type=event.type.name();
     if(!evaluatedBreakouts.add(tf.name()+":"+type+":"+event.timestampMs+":"+event.level))continue;
     boolean falseBreak=type.startsWith("FALSE_BREAKOUT");
     boolean up=type.endsWith("BULLISH")||type.endsWith("_UP");
     double sign=up?1d:-1d;
     String key=tf.name()+":"+type+":";
     long at=now;boolean complete=true,returned=false,retest=false;
     double finalSide=0;
     for(int j=0;j<3;j++){
      Candle future=outcomeBars.get(tf).get(at);
      if(future==null){complete=false;break;}
      finalSide=sign*(future.close-event.level);
      returned|=finalSide<0;
      retest|=future.low<=event.level&&future.high>=event.level&&finalSide>0;
      at=future.closeTimeMs();
     }
     String result=!complete?"INCOMPLETE":falseBreak?(finalSide<0?"REJECTION_HELD":finalSide>0?"REJECTION_FAILED":"AT_LEVEL"):
       returned?"CLOSED_BACK_INSIDE":finalSide>0?(retest?"RETEST_HELD":"BREAK_HELD"):"AT_LEVEL";
     breakoutOutcomes.merge(key+result,1,Integer::sum);
    }
   }
   // Diagnostic only: predict using the closed prefix, then inspect exactly the next contiguous bar.
   for(CandleTimeframe tf:CandleTimeframe.values()){
    IndicatorEngine.Result ir=i.get(tf);
    MarketStructureEngine.Result sr=m.get(tf);
    CandleEngine.Snapshot prefix=c.get(tf);
    if(prefix==null||prefix.closed.isEmpty()||ir==null||sr==null||ir.validity!=IndicatorEngine.Validity.LIVE)continue;
    Candle last=prefix.closed.get(prefix.closed.size()-1);
    if(last.closeTimeMs()!=now)continue;
    if(!evaluatedDirectionBars.add(tf.name()+":"+last.openTimeMs))continue;
    boolean bull=ir.bias==IndicatorEngine.Bias.BULLISH&&sr.trend==MarketStructureEngine.Trend.BULLISH;
    boolean bear=ir.bias==IndicatorEngine.Bias.BEARISH&&sr.trend==MarketStructureEngine.Trend.BEARISH;
    if(!bull&&!bear){directionOutcomes.merge(tf.name()+":ABSTAIN",1,Integer::sum);continue;}
    Candle next=outcomeBars.get(tf).get(last.closeTimeMs());
    if(next==null){directionOutcomes.merge(tf.name()+":NO_CONTIGUOUS_OUTCOME",1,Integer::sum);continue;}
    int move=Double.compare(next.close,last.close);
    String outcome=move==0?"FLAT":(bull?move>0:move<0)?"CORRECT":"WRONG";
    directionOutcomes.merge(tf.name()+":"+(bull?"BULLISH":"BEARISH")+":"+outcome,1,Integer::sum);
    // Three contiguous future bars are outcomes only, never inputs to the prediction.
    Candle second=outcomeBars.get(tf).get(next.closeTimeMs());
    Candle third=second==null?null:outcomeBars.get(tf).get(second.closeTimeMs());
    String key=tf.name()+":"+(bull?"BULLISH":"BEARISH")+":";
    if(third==null){trendPathOutcomes.merge(key+"INCOMPLETE",1,Integer::sum);continue;}
    double sign=bull?1d:-1d;
    double firstMove=sign*(next.close-last.close), secondMove=sign*(second.close-last.close), finalMove=sign*(third.close-last.close);
    String path=finalMove>0?(firstMove<0||secondMove<0?"PULLBACK_RECOVERY":"CONTINUATION"):
      finalMove<0?(firstMove<0&&secondMove<0?"SUSTAINED_OPPOSITE":"OPPOSITE_AT_HORIZON"):"FLAT";
    trendPathOutcomes.merge(key+path,1,Integer::sum);
   }
   // Match production per-timeframe zone context and higher indicator, including M15 patterns.
   for(CandleTimeframe tf:CandleTimeframe.values()){
    List<CandlePatternEngine.PriceZone> zones=new ArrayList<>();
    SupplyDemandEngine.Result perFrame=z.get(tf);
    if(perFrame!=null)for(SupplyDemandEngine.Zone zone:perFrame.activeZones())
     zones.add(new CandlePatternEngine.PriceZone(zone.type==SupplyDemandEngine.ZoneType.DEMAND?CandlePatternEngine.ZoneType.DEMAND:CandlePatternEngine.ZoneType.SUPPLY,zone.lower,zone.upper,zone.label));
    CandleTimeframe higher=null;
    switch(tf){
     case M1:case M2:case M3:case M5:case M15:higher=CandleTimeframe.H1;break;
     case M30:case H1:higher=CandleTimeframe.H4;break;
     case H4:case H8:case H12:higher=CandleTimeframe.D1;break;
     default:break;
    }
    if(c.get(tf)!=null)p.put(tf,new CandlePatternEngine().detect(c.get(tf),new CandlePatternEngine.Context(i.get(tf),higher==null?null:i.get(higher),zones),now));
   }
   // Zero spread close proxy isolates arithmetic; never evidence of actual bid/ask.
   SignalScoringEngine.Input input=new SignalScoringEngine.Input(c,i,m,z,p,true,true,now,now,price,price,0,SignalScoringEngine.DEFAULT_MAX_SPREAD);
   List<SignalScoringEngine.Result> replayScores=new SignalScoringEngine().evaluate(input);
   com.xauusdpro99.data.alert.MarketAlertEngine.Input replayAlertInput=new com.xauusdpro99.data.alert.MarketAlertEngine.Input(c,i,m,z,p,replayScores,now);
   for(com.xauusdpro99.data.alert.MarketAlertEngine.Alert alert:replayAlerts.evaluate(replayAlertInput)){
    if(!com.xauusdpro99.data.alert.MarketAlertEngine.supportsPublication(alert))continue;
    String type=alert.type.name(),key=alert.timeframe+":"+type+":";
    if(!com.xauusdpro99.data.alert.MarketAlertEngine.directionStillValid(alert,replayAlertInput,price,now)||
       !com.xauusdpro99.data.alert.MarketAlertEngine.alignsWithExecutableTarget(alert,price,price,price,0d,now)){
     alertOutcomes.merge(key+"WITHHELD_CLOSE_PROXY",1,Integer::sum);continue;
    }
    int alertDirection=com.xauusdpro99.data.alert.MarketAlertEngine.alertDirection(alert);
    boolean bull=alertDirection==1,bear=alertDirection==-1;
    if(!bull&&!bear){alertOutcomes.merge(key+"NON_DIRECTIONAL_SCOPE",1,Integer::sum);continue;}
    if("M3".equals(alert.timeframe)||"M5".equals(alert.timeframe)||"M15".equals(alert.timeframe)){
     String scalpKey=alert.timeframe+":"+(bull?"BULLISH":"BEARISH")+":"+type+":";
     if(scalpEvents.add(scalpKey+alert.timestampMs)){
      scalpOutcomes.merge(scalpKey+"EMITTED_CLOSE_PROXY",1,Integer::sum);
      String higher=com.xauusdpro99.data.alert.MarketAlertEngine.higherTimeframeContext(replayAlertInput,bull,price).name();
      com.xauusdpro99.data.alert.ScalpCandleContext candle1=com.xauusdpro99.data.alert.ScalpCandleContext.evaluate(replayAlertInput,price);
      android.util.Log.i("RiskReplay","SCALP_CANDLE1_CONTEXT tf="+alert.timeframe+" direction="+(bull?"BULLISH":"BEARISH")+" anchor="+now+" H1="+candleReference(candle1.h1)+" H4="+candleReference(candle1.h4)+" M15="+candleReference(candle1.m15)+" M1="+candleReference(candle1.m1)+" scope=ACTUAL_CLOSED_OHLC_CLOSE_PROXY");
      for(int minutes:new int[]{1,2,3,60,240}){
       com.xauusdpro99.data.alert.OhlcOutcomeWindow.Result outcome=com.xauusdpro99.data.alert.OhlcOutcomeWindow.measure(outcomeBars.get(CandleTimeframe.M1),now,price,bull,minutes);
       String horizonKey=scalpKey+higher+":"+minutes+"MIN:";
       horizonOutcomes.merge(horizonKey+outcome.outcome.name(),1,Integer::sum);
       if(outcome.outcome!=com.xauusdpro99.data.alert.OhlcOutcomeWindow.Outcome.INCOMPLETE){
        horizonMoves.computeIfAbsent(horizonKey+"MFE",k->new ArrayList<>()).add(outcome.favorable);
        horizonMoves.computeIfAbsent(horizonKey+"MAE",k->new ArrayList<>()).add(outcome.adverse);
       }
      }
      java.util.regex.Matcher targetMatcher=java.util.regex.Pattern.compile("Target berikutnya: ([0-9]+(?:[.][0-9]+)?)").matcher(alert.reason==null?"":alert.reason);
      double target=targetMatcher.find()?Double.parseDouble(targetMatcher.group(1)):Double.NaN;
      boolean validTarget=Double.isFinite(target)&&(bull?target>price:target<price);
      if(!validTarget)scalpOutcomes.merge(scalpKey+"NO_AHEAD_TARGET",1,Integer::sum);
      long at=now;double sign=bull?1d:-1d;boolean hit=false;boolean complete=true;
      double favorable=0,adverse=0;
      int horizon=(int)(CandleTimeframe.valueOf(alert.timeframe).durationMs/60000L)*3;
      for(int step=0;step<horizon;step++){
       Candle next=outcomeBars.get(CandleTimeframe.M1).get(at);
       if(next==null){complete=false;break;}
       favorable=Math.max(favorable,bull?next.high-price:price-next.low);
       adverse=Math.max(adverse,bull?price-next.low:next.high-price);
       if(validTarget&&(bull?next.high>=target:next.low<=target))hit=true;
       at=next.closeTimeMs();
       if(step==horizon/3-1||step==horizon-1){
        double move=sign*(next.close-price);
        String window=step==horizon-1?"3BAR_":"1BAR_";
        scalpOutcomes.merge(scalpKey+window+(move>0?"CORRECT":move<0?"WRONG":"FLAT"),1,Integer::sum);
       }
      }
      if(validTarget)scalpOutcomes.merge(scalpKey+(hit?"TARGET_TOUCHED":complete?"TARGET_NOT_TOUCHED":"TARGET_INCOMPLETE"),1,Integer::sum);
      if(!complete)scalpOutcomes.merge(scalpKey+"HORIZON_INCOMPLETE",1,Integer::sum);
      else {scalpMoves.computeIfAbsent(scalpKey+"MFE",k->new ArrayList<>()).add(favorable);scalpMoves.computeIfAbsent(scalpKey+"MAE",k->new ArrayList<>()).add(adverse);}
     }
    }
    // Same timeframe and event close only; independent timeframe corrections are not conflicts.
    String eventKey=alert.timeframe+":"+alert.timestampMs;
    int direction=bull?1:2;
    int combined=directionByEvent.getOrDefault(eventKey,0)|direction;
    directionByEvent.put(eventKey,combined);
    if(combined==3&&conflictingEvents.add(eventKey))
     alertOutcomes.merge(alert.timeframe+":SAME_EVENT_OPPOSITE_DIRECTION",1,Integer::sum);

    CandleTimeframe tf=CandleTimeframe.valueOf(alert.timeframe);
    // Outcome starts after evaluation, not after an older event timestamp.
    Candle future=outcomeBars.get(tf).get(now);
    if(future==null){alertOutcomes.merge(key+"NO_ALIGNED_OUTCOME",1,Integer::sum);continue;}
    double delta=(bull?1d:-1d)*(future.close-price);
    alertOutcomes.merge(key+(delta>0?"CORRECT":delta<0?"WRONG":"FLAT"),1,Integer::sum);
    // Stratify by the production narrative at emission, not by future context.
    String outcome=delta>0?"CORRECT":delta<0?"WRONG":"FLAT";
    for(String label:new String[]{"tren utama","tren jangka panjang"}){
     String reason=alert.reason;
     String context=reason.contains("searah "+label)?"ALIGNED":
       reason.contains("terhadap "+label)?"CORRECTION":
       reason.contains("arah "+label+" belum terkonfirmasi")?"UNCONFIRMED":"NOT_REPORTED";
     alertOutcomes.merge(key+"CONTEXT:"+label+":"+context+":"+outcome,1,Integer::sum);
    }
   }
   for(SignalScoringEngine.Direction d:SignalScoringEngine.Direction.values()){
    SignalScoringEngine.Result score=new SignalScoringEngine().evaluateDirection(input,d);
    EntryRiskEngine.Result plan=new EntryRiskEngine().calculate(new EntryRiskEngine.Input(score,c,i,m,z,p,price,price,0,price,now,now,true,true));
    attempts++;
    // Each emitted target must match an actual eligible level in this historical prefix.
    for(EntryRiskEngine.Target target:plan.targets){
     boolean matched=false;
     for(Map.Entry<CandleTimeframe,SupplyDemandEngine.Result> item:z.entrySet()){
      SupplyDemandEngine.Result result=item.getValue();
      if(result.validity==null||!result.validity.startsWith("VALID"))continue;
      for(SupplyDemandEngine.Zone zone:result.activeZones()){
       boolean buy=d==SignalScoringEngine.Direction.BUY;
       if(zone.type==(buy?SupplyDemandEngine.ZoneType.SUPPLY:SupplyDemandEngine.ZoneType.DEMAND)
         &&zone.timeframe.equals(target.timeframe)
         &&target.source.equals((buy?"SUPPLY ":"DEMAND ")+zone.label)
         &&Double.compare(target.price,buy?zone.lower:zone.upper)==0)matched=true;
      }
     }
     for(Map.Entry<CandleTimeframe,IndicatorEngine.Result> item:i.entrySet()){
      if(item.getValue().validity!=IndicatorEngine.Validity.LIVE||!item.getKey().name().equals(target.timeframe)||!target.source.equals("SWING S/R"))continue;
      List<Double> levels=d==SignalScoringEngine.Direction.BUY?item.getValue().swingResistances:item.getValue().swingSupports;
      if(levels.contains(target.price))matched=true;
     }
     for(Map.Entry<CandleTimeframe,MarketStructureEngine.Result> item:m.entrySet()){
      MarketStructureEngine.Result result=item.getValue();
      if(result.validity==null||!result.validity.startsWith("VALID"))continue;
      MarketStructureEngine.Swing swing=d==SignalScoringEngine.Direction.BUY?result.lastSwingHigh:result.lastSwingLow;
      if(swing!=null&&item.getKey().name().equals(target.timeframe)&&target.source.equals("CONFIRMED SWING "+swing.label)&&Double.compare(target.price,swing.price)==0)matched=true;
     }
     assertTrue("Target lacks eligible historical source: "+target.label+" "+target.source,matched);
     provenanceChecked++;
    }

    // Independently verify that a blocked plan never carries a published entry status.
    if(plan.valid){
     assertEquals(d==SignalScoringEngine.Direction.BUY?SignalScoringEngine.Status.BUY:SignalScoringEngine.Status.SELL,score.status);
     assertTrue(score.totalScore>=57);
     assertTrue(plan.risk<=Math.max(plan.atr*EntryRiskEngine.MAX_STOP_ATR,plan.spread*3));
    }
    if(score.status!= (d==SignalScoringEngine.Direction.BUY?SignalScoringEngine.Status.BUY:SignalScoringEngine.Status.SELL)){
     assertFalse("Unpublished scoring must not authorize entry",plan.valid);
     android.util.Log.i("RiskReplay","RISK_REPLAY_PUBLICATION_GUARD "+d+" time="+now+" status="+score.status+" valid="+plan.valid);
    }
    for(SupplyDemandEngine.Result zr:z.values()) for(SupplyDemandEngine.Zone zone:zr.activeZones()){
     double edge=d==SignalScoringEngine.Direction.BUY?zone.lower:zone.upper;
     double stopAnchor=d==SignalScoringEngine.Direction.BUY?plan.sl+plan.buffer:plan.sl-plan.buffer;
     if(Double.isFinite(stopAnchor)&&Math.abs(edge-stopAnchor)<1e-7)
      android.util.Log.i("RiskReplay","RISK_REPLAY_STOP_ZONE "+d+" time="+now+" tf="+zone.timeframe+" type="+zone.type+" lower="+zone.lower+" upper="+zone.upper+" label="+zone.label);
    }
    double cap=Math.max(plan.atr*EntryRiskEngine.MAX_STOP_ATR,plan.spread*3);
    if(Double.isFinite(plan.risk)&&Double.isFinite(cap)&&plan.risk>cap){
     assertFalse("Stop cap must block entry",plan.valid);
     stopCapRejected.merge(d.name(),1,Integer::sum);
     // Diagnostic only: isolate the effect of zones outside the matched entry timeframe.
     // Keep the same score, quote, candles, indicators, structures and pattern.
     CandleTimeframe entryTf=null;
     try{entryTf=CandleTimeframe.valueOf(plan.timeframe);}catch(IllegalArgumentException ignored){}
     if(entryTf!=null){
      EnumMap<CandleTimeframe,SupplyDemandEngine.Result> local=new EnumMap<>(CandleTimeframe.class);
      if(z.containsKey(entryTf))local.put(entryTf,z.get(entryTf));
      EntryRiskEngine.Result localPlan=new EntryRiskEngine().calculate(new EntryRiskEngine.Input(score,c,i,m,local,p,price,price,0,price,now,now,true,true));
      EntryRiskEngine.Result patternSwing=new EntryRiskEngine().calculate(new EntryRiskEngine.Input(score,c,i,m,Collections.emptyMap(),p,price,price,0,price,now,now,true,true));
      boolean localFits=Double.isFinite(localPlan.risk)&&localPlan.risk>0&&localPlan.risk<=cap;
      boolean patternFits=Double.isFinite(patternSwing.risk)&&patternSwing.risk>0&&patternSwing.risk<=cap;
      stopIsolation.merge(d.name()+" "+entryTf+" localFits="+localFits+" patternSwingFits="+patternFits+" score="+score.status,1,Integer::sum);
      // Counterfactual plans are never counted as valid acceptance or published.
     }else stopIsolation.merge(d.name()+" NO_MATCHED_PATTERN",1,Integer::sum);
    }
    android.util.Log.i("RiskReplay","RISK_REPLAY_GEOMETRY "+d+" time="+now+" tf="+plan.timeframe+" entry="+plan.entry+" sl="+plan.sl+" risk="+plan.risk+" atr="+plan.atr+" buffer="+plan.buffer+" cap="+cap+" ratio="+(plan.risk/plan.atr)+" valid="+plan.valid);
    if(!plan.valid && plan.targets.size()==3 && Double.isFinite(plan.risk) && plan.risk>0){
     double sign=d==SignalScoringEngine.Direction.BUY?1:-1;
     assertEquals(price,plan.entry,1e-8);
     assertTrue(sign*(plan.entry-plan.sl)>0);
     assertEquals(Math.abs(plan.entry-plan.sl),plan.risk,1e-8);
     double previous=plan.entry;
     for(int k=0;k<3;k++){
      EntryRiskEngine.Target target=plan.targets.get(k);
      assertEquals("TP"+(k+1),target.label);
      assertTrue(sign*(target.price-previous)>0);
      assertEquals(Math.abs(target.price-plan.entry)/plan.risk,target.rr,1e-8);
      assertTrue(target.rr>=EntryRiskEngine.MIN_RR);
      previous=target.price;
     }
     blockedGeometryChecked++;
    }
    if(!plan.valid||plan.targets.size()!=3){
     String prefix=d.name()+" ";
     for(String reason:score.rejectedReasons) reasons.merge(prefix+"SCORING "+reason.replaceAll("(?<![A-Za-z0-9])[0-9]+(?:[.,][0-9]+)?(?![A-Za-z0-9])","#"),1,Integer::sum);
     for(String reason:plan.rejected) reasons.merge(prefix+"PLAN "+reason.replaceAll("(?<![A-Za-z0-9])[0-9]+(?:[.,][0-9]+)?(?![A-Za-z0-9])","#"),1,Integer::sum);
     reasons.merge(prefix+"STATUS "+score.status+" PLAN_VALID "+plan.valid+" TARGET_COUNT "+plan.targets.size(),1,Integer::sum);
     continue;
    }
    double sign=d==SignalScoringEngine.Direction.BUY?1:-1;
    assertEquals(price,plan.entry,1e-8);
    assertTrue(sign*(plan.entry-plan.sl)>0);
    assertEquals(Math.abs(plan.entry-plan.sl),plan.risk,1e-8);
    double previous=plan.entry;
    for(int k=0;k<3;k++){
     EntryRiskEngine.Target t=plan.targets.get(k);
     assertEquals("TP"+(k+1),t.label);
     assertTrue(sign*(t.price-previous)>0);
     assertEquals(Math.abs(t.price-plan.entry)/plan.risk,t.rr,1e-8);
     assertTrue(t.rr>=EntryRiskEngine.MIN_RR);
     previous=t.price;
    }
    // Only accepted plans enter outcome accounting; blocked candidates are excluded.
    for(EntryRiskEngine.Target target:plan.targets){
     String outcome="HORIZON_EXPIRED";
     long at=now;
     for(int step=0;step<30;step++){
      Candle future=outcomeBars.get(CandleTimeframe.M1).get(at);
      if(future==null){outcome="INCOMPLETE";break;}
      boolean buy=d==SignalScoringEngine.Direction.BUY;
      boolean stop=buy?future.low<=plan.sl:future.high>=plan.sl;
      boolean hit=buy?future.high>=target.price:future.low<=target.price;
      if(stop||hit){outcome=stop&&hit?"AMBIGUOUS_SAME_BAR":stop?"SL_FIRST":"TP_FIRST";break;}
      at=future.closeTimeMs();
     }
     targetOutcomes.merge(d.name()+":"+target.label+":"+outcome,1,Integer::sum);
    }
    counts.put(d,counts.get(d)+1);
    android.util.Log.i("RiskReplay","RISK_REPLAY_PLAN "+d+" time="+now+" entry="+plan.entry+" sl="+plan.sl+" tp1="+plan.targets.get(0).price+" tp2="+plan.targets.get(1).price+" tp3="+plan.targets.get(2).price);
   }
  }
  Map<CandleTimeframe,Map<String,Long>> distribution=replayAlerts.auditSnapshot();
  for(CandleTimeframe tf:CandleTimeframe.values()){
   Map<String,Long> countsByReason=distribution.getOrDefault(tf,Collections.emptyMap());
   android.util.Log.i("RiskReplay","ALERT_REPLAY_DISTRIBUTION tf="+tf.name()+" counts="+countsByReason+" accepted="+countsByReason.getOrDefault("ENGINE_ACCEPTED",0L)+" candidates="+countsByReason.getOrDefault("NARRATION_CANDIDATE",0L));
  }
  android.util.Log.i("RiskReplay","SCALP_REPLAY_SCOPE=ACTUAL_OHLC_CLOSE_PROXY_NOT_EXECUTABLE; horizons=1,3 timeframe bars via contiguous M1; uniqueEvents="+scalpEvents.size()+" outcomes="+scalpOutcomes);
  for(Map.Entry<String,List<Double>> item:scalpMoves.entrySet()){
   List<Double> values=item.getValue();Collections.sort(values);
   android.util.Log.i("RiskReplay","SCALP_REPLAY_EXCURSION "+item.getKey()+" n="+values.size()+" median="+values.get(values.size()/2)+" max="+values.get(values.size()-1));
  }
  android.util.Log.i("RiskReplay","SCALP_HORIZON_SCOPE=ACTUAL_CONTIGUOUS_M1_CLOSE_PROXY_NOT_EXECUTABLE; rolling minutes=1,2,3,60,240; events="+scalpEvents.size());
  for(Map.Entry<String,Integer> item:horizonOutcomes.entrySet())android.util.Log.i("RiskReplay","SCALP_HORIZON_OUTCOME "+item.getKey()+" n="+item.getValue());
  for(Map.Entry<String,List<Double>> item:horizonMoves.entrySet()){
   List<Double> values=item.getValue();Collections.sort(values);
   android.util.Log.i("RiskReplay","SCALP_HORIZON_EXCURSION "+item.getKey()+" n="+values.size()+" median="+values.get(values.size()/2)+" max="+values.get(values.size()-1));
  }
  if(scalpEvents.isEmpty())android.util.Log.i("RiskReplay","SCALP_REPLAY_EVIDENCE_INCOMPLETE no eligible events");
  android.util.Log.i("RiskReplay","RISK_REPLAY_ADX_SWING checkedADX="+adxChecked+" checkedSwing="+swingChecked);
  android.util.Log.i("RiskReplay","RISK_REPLAY_INDICATOR_NUMERIC checked="+numericChecked+" byTf="+numericByTf);
  android.util.Log.i("RiskReplay","RISK_REPLAY_WARMUP_COUNTS insufficient="+warmupChecked+" live="+liveChecked);
  android.util.Log.i("RiskReplay","RISK_REPLAY_TARGET_PROVENANCE checked="+provenanceChecked);
  android.util.Log.i("RiskReplay","RISK_REPLAY_BLOCKED_GEOMETRY checked="+blockedGeometryChecked+" NOT_ENTRY_ACCEPTANCE");
  android.util.Log.i("RiskReplay","ALERT_DIRECTION_REPLAY_CLOSE_PROXY conflictEvents="+conflictingEvents.size()+" evaluatedEventKeys="+directionByEvent.size()+" scope=explicit_direction_types ");
  android.util.Log.i("RiskReplay","ALERT_DIRECTION_REPLAY_CLOSE_PROXY "+alertOutcomes+" production_direction_and_target_filters; zero spread close proxy; not actual delivery");
  android.util.Log.i("RiskReplay","TARGET_REPLAY_30M_CLOSE_PROXY "+targetOutcomes+" acceptedPlans="+(counts.get(SignalScoringEngine.Direction.BUY)+counts.get(SignalScoringEngine.Direction.SELL))+" not executable quote or trade winrate");
  android.util.Log.i("RiskReplay","BREAKOUT_REPLAY_THREE_BAR_PROXY "+breakoutOutcomes+" diagnostic_only");
  android.util.Log.i("RiskReplay","TREND_REPLAY_THREE_BAR_PROXY "+trendPathOutcomes+" diagnostic_only; not confirmed reversal or trade winrate");
  android.util.Log.i("RiskReplay","DIRECTION_REPLAY_NEXT_BAR_PROXY "+directionOutcomes+" scope=indicator_bias_and_structure_only; not trade winrate");
  android.util.Log.i("RiskReplay","RISK_REPLAY_SUMMARY CLOSE_PROXY_ONLY attempts="+attempts+" BUY="+counts.get(SignalScoringEngine.Direction.BUY)+" SELL="+counts.get(SignalScoringEngine.Direction.SELL)+" status="+(counts.values().contains(0)?"EVIDENCE_INCOMPLETE":"NUMERIC_PASS"));
  android.util.Log.i("RiskReplay","RISK_REPLAY_STOP_CAP_COUNTS "+stopCapRejected);
  android.util.Log.i("RiskReplay","RISK_REPLAY_STOP_ISOLATION DIAGNOSTIC_ONLY "+stopIsolation);
  for(Map.Entry<String,Integer> item:coverage.entrySet()) android.util.Log.i("RiskReplay","RISK_REPLAY_COVERAGE "+item.getValue()+" "+item.getKey());
  for(Map.Entry<String,Integer> reason:reasons.entrySet()) android.util.Log.i("RiskReplay","RISK_REPLAY_REJECTION "+reason.getValue()+" "+reason.getKey());

 }
}
