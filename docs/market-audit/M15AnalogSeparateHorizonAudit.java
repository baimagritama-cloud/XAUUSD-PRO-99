package com.xauusdpro99.data.prediction;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.alert.*;
import java.nio.file.*;import java.time.*;import java.util.*;
/** Research: separate M15 endpoint horizons. No production or entry changes. */
public class M15AnalogSeparateHorizonAudit {
 public static void main(String[] args)throws Exception{
  for(String l:Files.readAllLines(Path.of("bars.tsv"))){String[] x=l.split("\t");CandleTimeframe t=CandleTimeframe.valueOf(x[0]);long ts=Long.parseLong(x[1]);Candle c=new Candle("XAUUSD",t,ts,Double.parseDouble(x[2]),Double.parseDouble(x[3]),Double.parseDouble(x[4]),Double.parseDouble(x[5]),Double.parseDouble(x[6]),Long.parseLong(x[7]),false,"BiQuote OHLC REST",FreshReplay.CAP);if(CandleEngine.isValid(c,FreshReplay.CAP))FreshReplay.all.computeIfAbsent(t,k->new ArrayList<>()).add(c);}
  for(List<Candle>b:FreshReplay.all.values())b.sort(Comparator.comparingLong(c->c.openTimeMs));
  List<Candle>b=FreshReplay.all.get(CandleTimeframe.M15);int[]hs={1,2,3,6};long[]after=new long[4];
  for(int j=49;j<b.size()-1;j++){
   Candle c=b.get(j);long now=c.closeTimeMs();MarketAlertEngine.Input in=FreshReplay.input(CandleTimeframe.M15,now,c.close);
   CandleForecastEngine.Forecast f=CandleForecastEngine.forecast(in,CandleTimeframe.M15,now);int d=f==null?0:FreshReplay.dir(f.direction.name());if(d==0)continue;
   List<Candle> p=in.candles.get(CandleTimeframe.M15).closed;int last=p.size()-1;if(last<17||p.get(last).closeTimeMs()!=now)continue;
   int[]cur=CausalForecastCalibration.features(p,last,CandleTimeframe.M15);if(!M5HorizonForecast.any(cur))continue;
   for(int k=0;k<hs.length;k++){int h=hs[k];if(j+h>=b.size()||!FreshReplay.contiguous(b,j,h)||now<after[k])continue;
    int[]dist=new int[p.size()];Arrays.fill(dist,99);for(int a=last-h;a>=12;a--){if(!FreshReplay.contiguous(p,a-12,12+h))continue;int[]z=CausalForecastCalibration.features(p,a,CandleTimeframe.M15);if(M5HorizonForecast.any(z))dist[a]=M5HorizonForecast.distance(cur,z);}
    List<Integer> chosen=new ArrayList<>();int own=0,opp=0;
    for(int r=0;r<=2;r++)for(int a=last-h;a>=12&&chosen.size()<50;a--){if(dist[a]!=r)continue;boolean overlap=false;for(int u:chosen)if(Math.abs(u-a)<h){overlap=true;break;}if(overlap)continue;chosen.add(a);int y=FreshReplay.sign(p.get(a+h).close-p.get(a).close);if(y==d)own++;else if(y==-d)opp++;}
    int n=chosen.size(),alt=n>=20&&opp>=.57*n&&opp-own>=.14*n?-d:d;after[k]=b.get(j+h).closeTimeMs();int actual=FreshReplay.sign(b.get(j+h).close-c.close);
    System.out.printf(Locale.US,"CASE %s %d %d %d %d %d %d %d%n",Instant.ofEpochMilli(now),h,d,alt,actual,n,own,opp);
   }
  }
 }
}
