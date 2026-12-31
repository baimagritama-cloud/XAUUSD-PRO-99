package com.xauusdpro99.data.prediction;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.alert.*;
import com.xauusdpro99.data.indicator.*;
import com.xauusdpro99.data.structure.*;
import com.xauusdpro99.data.pattern.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
public class LiveLock {
 static int dir(String s){return FreshReplay.dir(s);}
 public static void main(String[]args)throws Exception{
 long now=System.currentTimeMillis(),quoteAt=Long.parseLong(args[1]);double mid=Double.parseDouble(args[0]);if(now-quoteAt>15000||quoteAt>now)throw new IllegalArgumentException("stale quote");
 EnumMap<CandleTimeframe,CandleEngine.Snapshot> snaps=new EnumMap<>(CandleTimeframe.class);
 Map<CandleTimeframe,List<Candle>> b=new EnumMap<>(CandleTimeframe.class);Map<CandleTimeframe,Long> receipts=new EnumMap<>(CandleTimeframe.class);
 for(String l:Files.readAllLines(Path.of("prospective/bars.tsv"))){String[] x=l.split("\t");CandleTimeframe t=CandleTimeframe.valueOf(x[0]);long r=Long.parseLong(x[9]);Candle c=new Candle("XAUUSD",t,Long.parseLong(x[1]),Double.parseDouble(x[2]),Double.parseDouble(x[3]),Double.parseDouble(x[4]),Double.parseDouble(x[5]),Double.parseDouble(x[6]),Long.parseLong(x[7]),Boolean.parseBoolean(x[8]),"BiQuote OHLC REST",r);
  if(CandleEngine.isValid(c,now)&&r<=now){b.computeIfAbsent(t,k->new ArrayList<>()).add(c);receipts.put(t,r);}}
 for(CandleTimeframe t:b.keySet()){CandleEngine e=new CandleEngine(t);e.replaceFromServer(b.get(t),receipts.get(t),"BiQuote OHLC REST");snaps.put(t,e.snapshot(now));}
 for(CandleTimeframe t:List.of(CandleTimeframe.M2,CandleTimeframe.M3,CandleTimeframe.H8,CandleTimeframe.H12)){CandleTimeframe base=t.isAggregatedFromM1()?CandleTimeframe.M1:CandleTimeframe.H4; List<Candle> src=b.get(base);if(src==null)continue;
  List<Candle>a=t.isAggregatedFromM1()?MultiTimeframeEngine.aggregateClosedM1(src,t,now):MultiTimeframeEngine.aggregateClosedH4(src,t,now);
  CandleEngine e=new CandleEngine(t);e.replaceAggregated(a,now,"AGGREGATED BiQuote",receipts.get(base));snaps.put(t,e.snapshot(now));}
 EnumMap<CandleTimeframe,IndicatorEngine.Result> ind=new EnumMap<>(CandleTimeframe.class);EnumMap<CandleTimeframe,MarketStructureEngine.Result> st=new EnumMap<>(CandleTimeframe.class);EnumMap<CandleTimeframe,SupplyDemandEngine.Result> zo=new EnumMap<>(CandleTimeframe.class);EnumMap<CandleTimeframe,List<CandlePatternEngine.Pattern>> pat=new EnumMap<>(CandleTimeframe.class);
 for(CandleTimeframe t:snaps.keySet()){CandleEngine.Snapshot s=snaps.get(t);ind.put(t,FreshReplay.ie.calculate(s,snaps.get(CandleTimeframe.D1),now));st.put(t,FreshReplay.se.analyze(s,now));zo.put(t,FreshReplay.ze.analyze(s,mid,now));}
 for(CandleTimeframe t:snaps.keySet()){List<CandlePatternEngine.PriceZone> pz=new ArrayList<>();for(SupplyDemandEngine.Zone z:zo.get(t).activeZones())pz.add(new CandlePatternEngine.PriceZone(z.type==SupplyDemandEngine.ZoneType.DEMAND?CandlePatternEngine.ZoneType.DEMAND:CandlePatternEngine.ZoneType.SUPPLY,z.lower,z.upper,z.label+" "+z.status));pat.put(t,FreshReplay.pe.detect(snaps.get(t),new CandlePatternEngine.Context(ind.get(t),ind.get(FreshReplay.higher(t)),pz),now));}
 MarketAlertEngine.Input in=new MarketAlertEngine.Input(snaps,ind,st,zo,pat,List.of(),now);
 System.out.println("ISSUE "+Instant.ofEpochMilli(now)+" QUOTE "+Instant.ofEpochMilli(quoteAt)+" MID "+mid);
 for(CandleTimeframe t:CandleTimeframe.values()){
  if(t==CandleTimeframe.W1){System.out.println("W1 WITHHELD_CALENDAR");continue;}
  CandleEngine.Snapshot s=snaps.get(t);
  // Preserve exact host context for all direction scopes. Never substitute missing source data.
  if(s==null||!snaps.containsKey(CandleTimeframe.H1)||!snaps.containsKey(CandleTimeframe.H4)||!snaps.containsKey(CandleTimeframe.D1)){System.out.println(t+" WITHHELD_SOURCE_CONTEXT");continue;}
  if(t==CandleTimeframe.M1){M1MinuteForecast.Reading r=new M1MinuteForecast().update(s,now,quoteAt,mid,List.of(),List.of());System.out.println("M1 "+r.dataStatus+" "+r.direction+" anchor="+r.anchor+" end="+Instant.ofEpochMilli(r.minuteOpenMs+60000)+" model="+r.model);continue;}
  if(t==CandleTimeframe.M5){M5HorizonForecast.Tracker tr=new M5HorizonForecast.Tracker();for(M5HorizonForecast.Reading r:tr.update(in,now,mid,quoteAt))System.out.println("M5_HORIZON "+(r.bars*5)+" "+r.direction+" anchor="+r.anchor+" cutoff="+Instant.ofEpochMilli(r.cutoff)+" end="+Instant.ofEpochMilli(r.end)+" prob="+r.probability());}
  CandleForecastEngine.Forecast f=CandleForecastEngine.supports(t)?CandleForecastEngine.forecast(in,t,now):CandleForecastEngine.auditNextClose(in,t,now);
  if(f!=null)System.out.println((CandleForecastEngine.supports(t)?"NEXT_CLOSE ":"AUDIT_NEXT_CLOSE ")+t+" "+f.direction+" start="+Instant.ofEpochMilli(f.targetOpen)+" end="+Instant.ofEpochMilli(f.targetClose())+" model="+f.model);
  else System.out.println(t+" NEXT_CLOSE_MISSING");
  if(ChartTimeframeForecast.supports(t)){ChartTimeframeForecast.Reading cr=new ChartTimeframeForecast().update(in,t,now,mid,quoteAt);if(cr!=null)System.out.println("CHART_READING "+t+" "+cr.direction+" anchor="+cr.anchor+" target="+cr.target+" issue="+Instant.ofEpochMilli(cr.generatedAt)+" anchorAt="+Instant.ofEpochMilli(cr.anchorAt)+" expires="+Instant.ofEpochMilli(cr.expiresAt)+" model="+cr.model);else System.out.println("CHART_READING "+t+" WITHHELD");}
 }
 long emitted=System.currentTimeMillis();if(emitted-quoteAt>15000)throw new IllegalStateException("stale at emission");System.out.println("EMITTED "+Instant.ofEpochMilli(emitted));
 }
}
