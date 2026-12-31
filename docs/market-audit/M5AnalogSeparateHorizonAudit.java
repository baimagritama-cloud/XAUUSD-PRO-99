package com.xauusdpro99.data.prediction;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.alert.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
/** Research only: exact M5 horizon-specific analog counts from closed prefix.
 * Preserve every issued incumbent and only flip when opposite analog support
 * reaches 57% with >=20 nonoverlapping historical cases. No trading gates. */
public final class M5AnalogSeparateHorizonAudit{
 public static void main(String[] args)throws Exception{
  for(String l:Files.readAllLines(Path.of("bars.tsv"))){String[] x=l.split("\t");CandleTimeframe t=CandleTimeframe.valueOf(x[0]);long ts=Long.parseLong(x[1]);Candle c=new Candle("XAUUSD",t,ts,Double.parseDouble(x[2]),Double.parseDouble(x[3]),Double.parseDouble(x[4]),Double.parseDouble(x[5]),Double.parseDouble(x[6]),Long.parseLong(x[7]),false,"BiQuote OHLC REST",FreshReplay.CAP);
   if(CandleEngine.isValid(c,FreshReplay.CAP))FreshReplay.all.computeIfAbsent(t,k->new ArrayList<>()).add(c);}
  for(List<Candle> b:FreshReplay.all.values())b.sort(Comparator.comparingLong(c->c.openTimeMs));
  List<Candle> b=FreshReplay.all.get(CandleTimeframe.M5);
  int[] hs={2,3,6};long[] after=new long[3];
  for(int j=49;j<b.size()-1;j++){
   Candle c=b.get(j);long now=c.closeTimeMs();
   MarketAlertEngine.Input in=FreshReplay.input(CandleTimeframe.M5,now,c.close);
   CandleForecastEngine.Forecast f=CandleForecastEngine.m5HorizonDirection(in,now);
   int d=f==null?0:FreshReplay.dir(f.direction.name());if(d==0)continue;
   List<Candle> prefix=in.candles.get(CandleTimeframe.M5).closed;
   for(int k=0;k<hs.length;k++){int h=hs[k];if(j+h>=b.size()||!FreshReplay.contiguous(b,j,h)||now<after[k])continue;
    M5HorizonForecast.Reading own=M5HorizonForecast.estimate(prefix,h,d),opp=M5HorizonForecast.estimate(prefix,h,-d);
    if(own==null||opp==null||own.cases!=opp.cases||own.cutoff!=now||opp.cutoff!=now)continue;
    after[k]=b.get(j+h).closeTimeMs();
    int n=own.cases;
    int alt=n>=20&&opp.hits>=.57*n&&opp.hits-own.hits>=.14*n?-d:d;
    int actual=FreshReplay.sign(b.get(j+h).close-c.close);
    System.out.printf(Locale.US,"CASE %s %d %d %d %d %d %d %d%n",Instant.ofEpochMilli(now),h,d,alt,actual,n,own.hits,opp.hits);
   }
  }
 }
}
