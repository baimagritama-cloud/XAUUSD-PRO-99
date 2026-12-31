package com.xauusdpro99.data.prediction;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.alert.*;
import com.xauusdpro99.data.indicator.*;
import com.xauusdpro99.data.structure.*;
import com.xauusdpro99.data.pattern.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
public class PathLiveStartV2 {
 static int dir(String s){return FreshReplay.dir(s);}
 public static void main(String[]args)throws Exception{
 List<CandlePathEngine.Quote> tape=tape(args[0]);long now=System.currentTimeMillis();tape=prefix(tape,now);if(tape.isEmpty()){System.out.println("NO_RECEIPT_BEFORE_ISSUE");return;}
 CandlePathEngine.Quote anchor=tape.get(tape.size()-1);if(!anchor.valid(now)){System.out.printf("STALE_TICK_NO_PLAN now=%d source=%d received=%d age=%d%n",now,anchor.source,anchor.received,now-anchor.source);return;}double mid=anchor.mid;
 EnumMap<CandleTimeframe,CandleEngine.Snapshot> snaps=new EnumMap<>(CandleTimeframe.class);
 Map<CandleTimeframe,List<Candle>> b=new EnumMap<>(CandleTimeframe.class);Map<CandleTimeframe,Long> receipts=new EnumMap<>(CandleTimeframe.class);
 for(String l:Files.readAllLines(Path.of("prospective/bars.tsv"))){String[] x=l.split("\t");CandleTimeframe t=CandleTimeframe.valueOf(x[0]);long r=Long.parseLong(x[9]);Candle c=new Candle("XAUUSD",t,Long.parseLong(x[1]),Double.parseDouble(x[2]),Double.parseDouble(x[3]),Double.parseDouble(x[4]),Double.parseDouble(x[5]),Double.parseDouble(x[6]),Long.parseLong(x[7]),Boolean.parseBoolean(x[8]),"BiQuote OHLC REST",r);
  if(CandleEngine.isValid(c,now)&&r<=now){b.computeIfAbsent(t,k->new ArrayList<>()).add(c);receipts.put(t,r);}}
 for(CandleTimeframe t:b.keySet()){CandleEngine e=new CandleEngine(t);e.replaceFromServer(b.get(t),receipts.get(t),"BiQuote OHLC REST");snaps.put(t,e.snapshot(now));}
 for(CandleTimeframe t:List.of(CandleTimeframe.M2,CandleTimeframe.M3,CandleTimeframe.H8,CandleTimeframe.H12)){CandleTimeframe base=t.isAggregatedFromM1()?CandleTimeframe.M1:CandleTimeframe.H4; List<Candle> src=b.get(base);
  List<Candle>a=t.isAggregatedFromM1()?MultiTimeframeEngine.aggregateClosedM1(src,t,now):MultiTimeframeEngine.aggregateClosedH4(src,t,now);
  CandleEngine e=new CandleEngine(t);e.replaceAggregated(a,now,"AGGREGATED BiQuote",receipts.get(base));snaps.put(t,e.snapshot(now));}
 EnumMap<CandleTimeframe,IndicatorEngine.Result> ind=new EnumMap<>(CandleTimeframe.class);EnumMap<CandleTimeframe,MarketStructureEngine.Result> st=new EnumMap<>(CandleTimeframe.class);EnumMap<CandleTimeframe,SupplyDemandEngine.Result> zo=new EnumMap<>(CandleTimeframe.class);EnumMap<CandleTimeframe,List<CandlePatternEngine.Pattern>> pat=new EnumMap<>(CandleTimeframe.class);
 for(CandleTimeframe t:snaps.keySet()){CandleEngine.Snapshot s=snaps.get(t);ind.put(t,FreshReplay.ie.calculate(s,snaps.get(CandleTimeframe.D1),now));st.put(t,FreshReplay.se.analyze(s,now));zo.put(t,FreshReplay.ze.analyze(s,mid,now));}
 for(CandleTimeframe t:snaps.keySet()){List<CandlePatternEngine.PriceZone> pz=new ArrayList<>();for(SupplyDemandEngine.Zone z:zo.get(t).activeZones())pz.add(new CandlePatternEngine.PriceZone(z.type==SupplyDemandEngine.ZoneType.DEMAND?CandlePatternEngine.ZoneType.DEMAND:CandlePatternEngine.ZoneType.SUPPLY,z.lower,z.upper,z.label+" "+z.status));pat.put(t,FreshReplay.pe.detect(snaps.get(t),new CandlePatternEngine.Context(ind.get(t),ind.get(FreshReplay.higher(t)),pz),now));}
 MarketAlertEngine.Input in=new MarketAlertEngine.Input(snaps,ind,st,zo,pat,List.of(),now);
 System.out.println("ISSUE "+Instant.ofEpochMilli(now)+" SIGNALR QUOTE "+Instant.ofEpochMilli(anchor.source)+" MID "+mid);
 List<CandlePathEngine.Tracker> active=new ArrayList<>();
 Map<CandleTimeframe,CandleForecastEngine.Forecast> candidates=new EnumMap<>(CandleTimeframe.class);
 for(CandleTimeframe tf:List.of(CandleTimeframe.M3,CandleTimeframe.M5,CandleTimeframe.M15)){
   if(!snaps.containsKey(tf))continue;
   CandleForecastEngine.Forecast f=CandleForecastEngine.forecast(in,tf,now);
   if(f!=null)candidates.put(tf,f);
 }
 Set<CandleTimeframe> attempted=EnumSet.noneOf(CandleTimeframe.class);
 long lockLimit=now+30000;
 while(System.currentTimeMillis()<=lockLimit && attempted.size()<candidates.size()){
   tape=tape(args[0]);long at=System.currentTimeMillis();tape=prefix(tape,at);if(tape.isEmpty()){Thread.sleep(500);continue;}
   anchor=tape.get(tape.size()-1);
   for(CandleForecastEngine.Forecast f:candidates.values()){
    if(attempted.contains(f.frame))continue;
    if(!CandleForecastEngine.onTime(f.targetOpen,at)){attempted.add(f.frame);System.out.println(f.frame+" NO_PLAN_BY_DEADLINE");continue;}
    SupplyDemandEngine.Result z=zo.get(f.frame);IndicatorEngine.Result i=ind.get(f.frame);
    if(z==null||i==null||i.atr14==null||z.validity==null||!z.validity.startsWith("VALID CLOSED OHLC")){attempted.add(f.frame);continue;}
    List<CandlePathEngine.Zone> zones=new ArrayList<>();
    for(SupplyDemandEngine.Zone zz:z.activeZones())zones.add(new CandlePathEngine.Zone(zz.type==SupplyDemandEngine.ZoneType.DEMAND,zz.lower,zz.upper,zz.confirmedAtMs));
    int legacy=f.direction==CandleForecastEngine.Direction.BULLISH?CandlePathEngine.DOWN:f.direction==CandleForecastEngine.Direction.BEARISH?CandlePathEngine.UP:CandlePathEngine.UNKNOWN;
    CandlePathEngine.Plan p=CandlePathEngine.selectOrdered(f.frame,f.targetOpen,at,i.atr14,anchor,zones,tape,legacy);
    if(p!=null){active.add(new CandlePathEngine.Tracker(p));attempted.add(f.frame);
      System.out.printf(Locale.US,"LOCK %s %s issue %s end %s anchor %.3f A %.3f-%.3f B %.3f-%.3f invalidation %.3f%n",p.frame,p.downFirst?"DOWN_FIRST":"UP_FIRST",Instant.ofEpochMilli(at),Instant.ofEpochMilli(p.close),p.anchor.mid,p.first.low,p.first.high,p.second.low,p.second.high,p.invalidation);}
   }
   if(attempted.size()<candidates.size())Thread.sleep(500);
 }
 for(CandleTimeframe tf:candidates.keySet())if(active.stream().noneMatch(t->t.plan.frame==tf))System.out.println(tf+" NO_PUBLISHED_PATH");
 if(active.isEmpty())return;
 // Replay only real ticks received after each actual lock. Tracker observes at original receipt.
 long maxEnd=active.stream().mapToLong(t->t.plan.close).max().getAsLong();
 while(System.currentTimeMillis()<maxEnd+10000){Thread.sleep(5000);}
 tape=tape(args[0]);
 for(CandlePathEngine.Tracker t:active){
   for(CandlePathEngine.Quote q:tape)if(q.received>t.plan.locked)t.observe(q,q.received);
   t.expire(System.currentTimeMillis());
   System.out.println("ACTUAL "+t.plan.frame+" "+t.outcome+" verifiedFirst "+t.verifiedFirst+" A "+t.firstAt+" B "+t.secondAt);
 }
 }
 static List<CandlePathEngine.Quote> prefix(List<CandlePathEngine.Quote> rows,long cutoff){
   List<CandlePathEngine.Quote> out=new ArrayList<>();for(CandlePathEngine.Quote q:rows)if(q.received<=cutoff)out.add(q);return out;
 }
 static List<CandlePathEngine.Quote> tape(String path)throws Exception{
   List<CandlePathEngine.Quote> result=new ArrayList<>();
   for(String s:Files.readAllLines(Path.of(path))){String[] x=s.split("\t");if(x.length==3)try{result.add(new CandlePathEngine.Quote(Long.parseLong(x[0]),Long.parseLong(x[1]),Double.parseDouble(x[2])));}catch(NumberFormatException ignored){}}
   return result;
 }
}
