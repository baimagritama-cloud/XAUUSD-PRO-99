package com.xauusdpro99.data.prediction;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.alert.*;
import com.xauusdpro99.data.indicator.*;
import com.xauusdpro99.data.structure.*;
import com.xauusdpro99.data.pattern.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
public class FreshReplay {
 static final long PREV=Instant.parse(System.getenv().getOrDefault("AUDIT_SINCE","2026-12-30T14:55:00Z")).toEpochMilli();
 static final long CAP=Long.parseLong(System.getenv().getOrDefault("CAP",Long.toString(System.currentTimeMillis()/1000)))*1000L;
 static final EnumMap<CandleTimeframe,List<Candle>> all=new EnumMap<>(CandleTimeframe.class);
 static final IndicatorEngine ie=new IndicatorEngine(); static final MarketStructureEngine se=new MarketStructureEngine();
 static final SupplyDemandEngine ze=new SupplyDemandEngine(); static final CandlePatternEngine pe=new CandlePatternEngine();
 static Candle copy(Candle c,long receipt){return new Candle(c.symbol,c.timeframe,c.openTimeMs,c.open,c.high,c.low,c.close,c.volume,c.tickVolume,false,c.source,receipt);}
 static CandleTimeframe higher(CandleTimeframe t){switch(t){case M1:case M2:case M3:case M5:case M15:return CandleTimeframe.H1;case M30:case H1:return CandleTimeframe.H4;case H4:case H8:case H12:return CandleTimeframe.D1;default:return null;}}
 static CandleEngine.Snapshot snap(CandleTimeframe tf,long now){
  List<Candle> bars=all.getOrDefault(tf,List.of());List<Candle> prefix=new ArrayList<>();
  for(Candle c:bars)if(c.closeTimeMs()<=now)prefix.add(copy(c,now));
  CandleEngine engine=new CandleEngine(tf);if(tf.nativeSupported){
   if(tf==CandleTimeframe.D1){for(Candle c:bars)if(c.openTimeMs<=now&&c.closeTimeMs()>now){
    // actual open only, not subsequent OHLC: chart timing envelope for retrospective replay
    prefix.add(new Candle(c.symbol,tf,c.openTimeMs,c.open,c.open,c.open,c.open,0,0,true,c.source,now));break;}}
   engine.replaceFromServer(prefix,now,"BiQuote OHLC REST");
  }else engine.replaceAggregated(prefix,now,"AGGREGATED BiQuote");
  return engine.snapshot(now);
 }
 static MarketAlertEngine.Input input(CandleTimeframe tf,long now,double anchor){
  EnumMap<CandleTimeframe,CandleEngine.Snapshot> snaps=new EnumMap<>(CandleTimeframe.class);
  EnumMap<CandleTimeframe,IndicatorEngine.Result> ind=new EnumMap<>(CandleTimeframe.class);
  EnumMap<CandleTimeframe,MarketStructureEngine.Result> st=new EnumMap<>(CandleTimeframe.class);
  EnumMap<CandleTimeframe,SupplyDemandEngine.Result> zo=new EnumMap<>(CandleTimeframe.class);
  EnumMap<CandleTimeframe,List<CandlePatternEngine.Pattern>> pat=new EnumMap<>(CandleTimeframe.class);
  Set<CandleTimeframe> needed=EnumSet.of(tf,CandleTimeframe.H1,CandleTimeframe.H4,CandleTimeframe.D1);
  for(CandleTimeframe t:needed)snaps.put(t,snap(t,now));
  for(CandleTimeframe t:needed){CandleEngine.Snapshot s=snaps.get(t);ind.put(t,ie.calculate(s,snaps.get(CandleTimeframe.D1),now));st.put(t,se.analyze(s,now));zo.put(t,ze.analyze(s,anchor,now));}
  for(CandleTimeframe t:needed){List<CandlePatternEngine.PriceZone> pz=new ArrayList<>();
   for(SupplyDemandEngine.Zone z:zo.get(t).activeZones())pz.add(new CandlePatternEngine.PriceZone(z.type==SupplyDemandEngine.ZoneType.DEMAND?CandlePatternEngine.ZoneType.DEMAND:CandlePatternEngine.ZoneType.SUPPLY,z.lower,z.upper,z.label+" "+z.status));
   pat.put(t,pe.detect(snaps.get(t),new CandlePatternEngine.Context(ind.get(t),ind.get(higher(t)),pz),now));}
  return new MarketAlertEngine.Input(snaps,ind,st,zo,pat,List.of(),now);
 }
 static int sign(double x){return x>=.02?1:x<=-.02?-1:0;}
 static int dir(String s){return "bullish".equalsIgnoreCase(s)?1:"bearish".equalsIgnoreCase(s)?-1:0;}
 static boolean contiguous(List<Candle>b,int i,int h){for(int k=i+1;k<=i+h;k++)if(b.get(k).openTimeMs-b.get(k-1).openTimeMs!=b.get(i).timeframe.durationMs)return false;return true;}
 static class Count{int eligible,issued,dir,hit,body,targets,touched; int[] n=new int[4],correct=new int[4],pairN=new int[10],pairInc=new int[10],pairAlt=new int[10]; long[] last=new long[4];}
 public static void main(String[] args)throws Exception{
  for(String l:Files.readAllLines(Path.of("bars.tsv"))){String[] x=l.split("\t");CandleTimeframe t=CandleTimeframe.valueOf(x[0]);long time=Long.parseLong(x[1]);Candle c=new Candle("XAUUSD",t,time,Double.parseDouble(x[2]),Double.parseDouble(x[3]),Double.parseDouble(x[4]),Double.parseDouble(x[5]),Double.parseDouble(x[6]),Long.parseLong(x[7]),false,"BiQuote OHLC REST",CAP);
   if(CandleEngine.isValid(c,CAP))all.computeIfAbsent(t,k->new ArrayList<>()).add(c);}
  for(List<Candle>b:all.values())b.sort(Comparator.comparingLong(c->c.openTimeMs));
  for(CandleTimeframe t:List.of(CandleTimeframe.M2,CandleTimeframe.M3))all.put(t,MultiTimeframeEngine.aggregateClosedM1(all.get(CandleTimeframe.M1),t,CAP));
  for(CandleTimeframe t:List.of(CandleTimeframe.H8,CandleTimeframe.H12))all.put(t,MultiTimeframeEngine.aggregateClosedH4(all.get(CandleTimeframe.H4),t,CAP));
  System.out.println("TF|closed|freshEligible|issued|directional|bodyHit|1close|2close|3close|6close|targetTouched|m5 horizons|older candidate matched etc");
  int[] hs={1,2,3,6};
  for(CandleTimeframe tf:CandleTimeframe.values()){
   if(tf==CandleTimeframe.W1){System.out.println("W1 withheld calendar");continue;}
   List<Candle>b=all.get(tf);Count c=new Count();int min=tf==CandleTimeframe.M1?8:50;
   for(int j=min-1;j<b.size()-1;j++){
    Candle origin=b.get(j);long now=origin.closeTimeMs();
    if((args.length==0&&now<PREV)||!contiguous(b,j,1))continue;c.eligible++;
    Candle target=b.get(j+1);double anchor=tf==CandleTimeframe.M1?target.open:origin.close;
    MarketAlertEngine.Input in=input(tf,now,anchor);
    int d=0;double targetPrice=Double.NaN;String model="";
    if(tf==CandleTimeframe.M1){M1MinuteForecast.Reading r=new M1MinuteForecast().update(in.candles.get(tf),now,now,anchor,List.of(),List.of());if(r.dataStatus!=M1MinuteForecast.DataStatus.EVALUATED)continue;d=dir(r.direction);targetPrice=r.target;model=r.model;}
    else {CandleForecastEngine.Forecast f=tf==CandleTimeframe.M5?CandleForecastEngine.m5HorizonDirection(in,now):CandleForecastEngine.supports(tf)?CandleForecastEngine.forecast(in,tf,now):ChartTimeframeForecast.supports(tf)?CandleForecastEngine.chartForecast(in,tf,now):CandleForecastEngine.auditNextClose(in,tf,now);if(f==null)continue;d=dir(f.direction.name());targetPrice=f.targetPrice;model=f.model;}
    c.issued++;if(d==0)continue;c.dir++;int actual=dir(CandleForecastEngine.actual(target).name());if(actual==d)c.body++;
    int one=sign(target.close-anchor);if(one==d)c.hit++;
    for(int k=0;k<hs.length;k++){int h=hs[k];if(j+h<b.size()&&contiguous(b,j,h)&&now>=c.last[k]){c.last[k]=b.get(j+h).closeTimeMs();c.n[k]++;if(sign(b.get(j+h).close-anchor)==d)c.correct[k]++;}}
    if(Double.isFinite(targetPrice)){c.targets++;if(d>0?target.high>=targetPrice:target.low<=targetPrice)c.touched++;}
    int[] features=CausalForecastCalibration.features(b,j,tf);for(int k=0;k<features.length;k++)if(features[k]!=0){c.pairN[k]++;if(d==one)c.pairInc[k]++;if(features[k]==one)c.pairAlt[k]++;}
    System.out.printf(Locale.US,"CASE %s %s %s %d %d %s %.3f %.3f %s%n",tf,Instant.ofEpochMilli(now),model,d,one,actual,anchor,target.close,Arrays.toString(features).replace(" ",""));
   }
   System.out.printf("%s|%d|%d|%d|%d|%d/%d|%d/%d|%d/%d|%d/%d|%d/%d|%d/%d%n",tf,b.size(),c.eligible,c.issued,c.dir,c.body,c.dir,c.correct[0],c.n[0],c.correct[1],c.n[1],c.correct[2],c.n[2],c.correct[3],c.n[3],c.touched,c.targets);
   for(int k=0;k<10;k++)System.out.printf("CANDIDATE %s %d %d/%d vs %d/%d%n",tf,k,c.pairAlt[k],c.pairN[k],c.pairInc[k],c.pairN[k]);
  }
 }
}
