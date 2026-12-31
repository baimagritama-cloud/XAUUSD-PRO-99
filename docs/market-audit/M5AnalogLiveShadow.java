package com.xauusdpro99.data.prediction;
import com.xauusdpro99.data.candle.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
public class M5AnalogLiveShadow{
 public static void main(String[] args)throws Exception{
  long now=System.currentTimeMillis();String[] issue=Files.readAllLines(Path.of("incumbent.log")).get(0).split(" ");
  long src=Instant.parse(issue[3]).toEpochMilli();
  long cutoff=now/300000L*300000L;
  if(now-cutoff>30000||src>now||now-src>15000)throw new IllegalStateException("late or stale");
  List<Candle> bars=new ArrayList<>();long receipt=0;
  for(String l:Files.readAllLines(Path.of("prospective/bars.tsv"))){String[] x=l.split("\t");if(!x[0].equals("M5"))continue;long r=Long.parseLong(x[9]);if(r>now)throw new IllegalStateException("future receipt");
   Candle c=new Candle("XAUUSD",CandleTimeframe.M5,Long.parseLong(x[1]),Double.parseDouble(x[2]),Double.parseDouble(x[3]),Double.parseDouble(x[4]),Double.parseDouble(x[5]),Double.parseDouble(x[6]),Long.parseLong(x[7]),Boolean.parseBoolean(x[8]),"BiQuote OHLC REST",r);if(CandleEngine.isValid(c,now)){bars.add(c);receipt=Math.max(receipt,r);}}
  CandleEngine e=new CandleEngine(CandleTimeframe.M5);e.replaceFromServer(bars,receipt,"BiQuote OHLC REST");List<Candle> b=e.snapshot(now).closed;
  if(b.isEmpty()||b.get(b.size()-1).closeTimeMs()!=cutoff||receipt<cutoff)throw new IllegalStateException("wrong cutoff");
  List<String> rows=new ArrayList<>();
  for(String l:Files.readAllLines(Path.of("incumbent.log"))){if(!l.startsWith("M5_HORIZON "))continue;String[] a=l.split(" ");int h=Integer.parseInt(a[1])/5,d=Integer.parseInt(a[2]);if(d==0)continue;double anchor=Double.parseDouble(a[3].substring(7));
   M5HorizonForecast.Reading own=M5HorizonForecast.estimate(b,h,d),opp=M5HorizonForecast.estimate(b,h,-d);
   if(own==null||opp==null||own.cutoff!=cutoff||own.anchor!=anchor||own.cases!=opp.cases)throw new IllegalStateException("mismatch");
   int n=own.cases,alt=n>=20&&opp.hits>=.57*n&&opp.hits-own.hits>=.14*n?-d:d;
   rows.add(String.format(Locale.US,"origin=%s h=%d anchor=%.3f inc=%d alt=%d cases=%d own=%d opp=%d",Instant.ofEpochMilli(cutoff),h*5,anchor,d,alt,n,own.hits,opp.hits));
  }
  long done=System.currentTimeMillis();if(done-cutoff>30000||done-src>15000||src>done)throw new IllegalStateException("late before actual emission");
  for(String row:rows)System.out.println("SHADOW "+Instant.ofEpochMilli(done)+" "+row);
 }
}
