package com.xauusdpro99.data.candle;

import com.xauusdpro99.data.structure.SupplyDemandEngine;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import java.nio.file.*;
import java.util.*;

/** Research only: actual historical M1 OHLC, no tick reconstruction or production lock.
 * Uses original engine chart-only zone geometry and ATR, but tests an opening-price proxy,
 * not the 30 second tick-based live predictor. Unknown is a distinct outcome. */
public class PathBoundaryStripReplay {
 static final double EPS=1e-10;
 static final int UNKNOWN=9,NONE=0,DOWN=-1,UP=1;
 static final int STRIDE=1;
 static final boolean WIDE=true; // research-only boundary strip
 static class B {long ts;double o,h,l,c;B(long ts,double o,double h,double l,double c){this.ts=ts;this.o=o;this.h=h;this.l=l;this.c=c;}}
 static class Z {double l,h;long confirmed;int tests;Z(){} Z(SupplyDemandEngine.Zone z){l=z.lower;h=z.upper;confirmed=z.confirmedAtMs/1000;tests=z.tests;}}
 static boolean printIn(B b,Z z){return in(b.o,z)||in(b.h,z)||in(b.l,z)||in(b.c,z);}
 static boolean in(double p,Z z){return p>=z.l-EPS&&p<=z.h+EPS;}
 static boolean possible(B b,Z z){return b.h>=z.l-EPS&&b.l<=z.h+EPS;}
 static boolean skipped(double prev,double open,Z z){return (prev<z.l&&open>z.h)||(prev>z.h&&open<z.l);}
 static int first(B[] a,Z d,Z u,double anchor){
  double prev=anchor;
  for(B b:a){boolean pd=possible(b,d),pu=possible(b,u);
   if(skipped(prev,b.o,d)||skipped(prev,b.o,u)||(pd&&pu)) return UNKNOWN;
   if(pd||pu)return pd?(printIn(b,d)?DOWN:UNKNOWN):(printIn(b,u)?UP:UNKNOWN);
   prev=b.c;
  }return NONE;
 }
 // -1=unknown, 0=known incomplete/wrong/invalidated, 1=known ordered A->B.
 static int full(B[] a,Z d,Z u,double anchor,double atr,int direction){return fullOuter(a,d,u,d.l,u.h,anchor,atr,direction);}
 static int fullOuter(B[] a,Z d,Z u,double originalDemandLow,double originalSupplyHigh,double anchor,double atr,int direction){
  Z first=direction==DOWN?d:u,second=direction==DOWN?u:d;
  double buffer=Math.max(.02,.05*atr);
  double inv=direction==DOWN?Math.floor((originalDemandLow-buffer)*100)/100:Math.ceil((originalSupplyHigh+buffer)*100)/100;
  boolean reached=false;double prev=anchor;
  for(B b:a){
   boolean pa=possible(b,first),pb=possible(b,second),ia=direction==DOWN?b.l<=inv:b.h>=inv;
   // Any gap over still-relevant band, or ambiguous competing events in same minute, cannot be scored.
   if((!reached&&skipped(prev,b.o,first))||skipped(prev,b.o,second))return -1;
   if(!reached&&pa&&pb)return -1;
   if(ia&&(pb||(!reached&&pa)))return -1;
   if(ia)return 0;
   if(pb){if(!printIn(b,second))return -1;return reached?1:0;}
   if(!reached&&pa){if(!printIn(b,first))return -1;reached=true;}
   prev=b.c;
  }
  return 0;
 }
 static void verifyFixtures(){
  Z d=zone(98,99),u=zone(101,102);
  B dn=new B(0,100,100.2,98.9,99.2),up=new B(60,99.2,101.2,99.1,101.1);
  if(first(new B[]{dn,up},d,u,100)!=DOWN||full(new B[]{dn,up},d,u,100,2,DOWN)!=1)throw new AssertionError("ordered");
  B same=new B(0,100,101.5,98.6,100.1);
  if(first(new B[]{same},d,u,100)!=UNKNOWN||full(new B[]{same},d,u,100,2,DOWN)!=-1)throw new AssertionError("same minute");
  B jumped=new B(0,97,97.2,96.9,97.1);
  if(first(new B[]{jumped},d,u,100)!=UNKNOWN)throw new AssertionError("jump");
  B range=new B(0,100,100.1,97.9,100);
  if(first(new B[]{range},d,u,100)!=UNKNOWN)throw new AssertionError("unprinted zone");
  if(first(new B[]{new B(0,100,100.5,99.5,100.1)},d,u,100)!=NONE)throw new AssertionError("none");
  B wrong=new B(0,100,101.3,99.9,101.1);
  if(first(new B[]{wrong},d,u,100)!=UP||full(new B[]{wrong},d,u,100,2,DOWN)!=0)throw new AssertionError("wrong");
 }
 static Z zone(double l,double h){Z z=new Z();z.l=l;z.h=h;return z;}
  static List<B> load(String name)throws Exception {List<B> b=new ArrayList<>();for(String line:Files.readAllLines(Path.of(name))){String[] s=line.split("\\t");b.add(new B(Long.parseLong(s[0]),Double.parseDouble(s[1]),Double.parseDouble(s[2]),Double.parseDouble(s[3]),Double.parseDouble(s[4])));}return b;}
 static List<Candle> aggregate(List<B> fine,int minutes,CandleTimeframe tf,String source){
  long step=minutes*60;List<Candle> out=new ArrayList<>();
  for(int i=0;i<fine.size();i++){
   B b=fine.get(i);if(b.ts%step!=0||i+minutes>fine.size())continue;
   double hi=b.h,lo=b.l;boolean ok=true;
   for(int k=1;k<minutes;k++){B q=fine.get(i+k);if(q.ts!=b.ts+k*60){ok=false;break;}hi=Math.max(hi,q.h);lo=Math.min(lo,q.l);}
   if(ok)out.add(new Candle("XAUUSD",tf,b.ts*1000,b.o,hi,lo,fine.get(i+minutes-1).c,0,0,false,source,(b.ts+step)*1000));
  }return out;
 }
 static double ratio(double a,double b){return b==0?0:a/b;}
 static double body(Candle c){return ratio(c.close-c.open,c.high-c.low);}
 static double eff(List<B>b,int i,int steps){double net=b.get(i-1).c-b.get(i-steps).o,total=0;for(int j=i-steps;j<i;j++)total+=Math.abs(b.get(j).c-b.get(j).o);return ratio(net,total+Math.abs(net));}
 static void run(String file,String source,CandleTimeframe tf,int minutes,String nativeContext)throws Exception{
  List<B>b=load(file);Map<Long,Integer> ix=new HashMap<>();for(int i=0;i<b.size();i++)ix.put(b.get(i).ts,i);
  List<Candle> tfb=aggregate(b,minutes,tf,source);
  if(nativeContext!=null){
    tfb=new ArrayList<>();for(B a:load(nativeContext))if(a.ts%(minutes*60)==0)tfb.add(new Candle("XAUUSD",tf,a.ts*1000,a.o,a.h,a.l,a.c,0,0,false,source,(a.ts+minutes*60)*1000));
  }
  SupplyDemandEngine zoneEngine=new SupplyDemandEngine();IndicatorEngine indicator=new IndicatorEngine();
  int eligible=0,selected=0,atrMissing=0,anyPair=0,budgetRejected=0,noDemand=0,noSupply=0,strictBoth=0;
  for(int j=50;j<tfb.size();j++){
   Candle target=tfb.get(j);long ts=target.openTimeMs/1000,now=target.openTimeMs;
   // Final census checks every aligned origin (stride=1).
   if(source.equals("EV-BID")&&(ts/(minutes*60))%STRIDE!=0)continue;
   if(tfb.get(j-1).closeTimeMs()!=now)continue;
   Integer pos=ix.get(ts);if(pos==null||pos<12||pos+minutes>b.size())continue;
   boolean contiguous=true;for(int k=-12;k<minutes;k++)if(b.get(pos+k).ts!=ts+k*60){contiguous=false;break;}
   if(!contiguous)continue;
   eligible++;
   B[] fut=new B[minutes];for(int k=0;k<minutes;k++)fut[k]=b.get(pos+k);
   double anchor=b.get(pos).o; // hypothetical first archived opening print, known at start
   // STALE historical chart snapshot deliberately not LIVE; never synthesize receipt provenance.
   List<Candle> prefix=new ArrayList<>(tfb.subList(Math.max(0,j-300),j));
   CandleEngine.Snapshot s=new CandleEngine.Snapshot(tf,prefix,null,CandleEngine.DataKind.AGGREGATED,CandleEngine.SourceStatus.STALE,source,0,prefix.get(prefix.size()-1).openTimeMs,0,0);
   IndicatorEngine.Result ir=indicator.calculateForChart(s,null,now);
   if(ir.atr14==null||!Double.isFinite(ir.atr14)||ir.atr14<=0){atrMissing++;continue;}
   double atr=ir.atr14,min=Math.max(.02,.05*atr);
   SupplyDemandEngine.Result r=zoneEngine.analyzeForChart(s,anchor,now);
   Z d=null,u=null;boolean wideD=false,wideU=false;
   for(SupplyDemandEngine.Zone z:r.activeZones()){
    if(z.confirmedAtMs>now||z.lower>=z.upper)continue;
    if(z.type==SupplyDemandEngine.ZoneType.DEMAND&&anchor-z.upper>=min&&anchor-z.upper<=atr)wideD=true;
    if(z.type==SupplyDemandEngine.ZoneType.SUPPLY&&z.lower-anchor>=min&&z.lower-anchor<=atr)wideU=true;
    if(!WIDE&&z.upper-z.lower>atr*.5)continue;
    if(z.type==SupplyDemandEngine.ZoneType.DEMAND&&anchor-z.upper>=min&&anchor-z.upper<=atr&&(d==null||z.upper>d.h||(z.upper==d.h&&z.lower>d.l)))d=new Z(z);
    if(z.type==SupplyDemandEngine.ZoneType.SUPPLY&&z.lower-anchor>=min&&z.lower-anchor<=atr&&(u==null||z.lower<u.l||(z.lower==u.l&&z.upper<u.h)))u=new Z(z);
   }
   if(wideD&&wideU)anyPair++;if(d==null)noDemand++;if(u==null)noSupply++;if(d==null||u==null)continue;strictBoth++;
   double gd=anchor-d.h,gu=u.l-anchor,dist=u.l-d.h;
   // Full-path budget proxy at exact open versus actual 30s tick lock: conservative candidate eligibility.
   boolean allowD=gd+dist<=1.35*atr,allowU=gu+dist<=1.35*atr;
   if(!allowD&&!allowU)budgetRejected++;
   if(allowD||allowU)selected++;
   int nearest=Math.abs(gd-gu)<.005?NONE:gd<gu?DOWN:UP;
   
   // Nearest existing confirmed full zone determines entry price. The shadow
   // band is an interior strip at that actual edge, never a new price level.
   double originalDemandLow=d.l,originalSupplyHigh=u.h;
   Z sd=zone(Math.max(d.l,d.h-.5*atr),d.h),su=zone(u.l,Math.min(u.h,u.l+.5*atr));
   int first=first(fut,sd,su,anchor),fd=allowD?fullOuter(fut,sd,su,originalDemandLow,originalSupplyHigh,anchor,atr,DOWN):-2,fu=allowU?fullOuter(fut,sd,su,originalDemandLow,originalSupplyHigh,anchor,atr,UP):-2;
   Candle prev=tfb.get(j-1),p2=tfb.get(j-2),p3=tfb.get(j-3),p5=tfb.get(j-5),p12=tfb.get(j-12);
   double sum=0;for(int k=j-5;k<j;k++){Candle c=tfb.get(k);sum+=c.high-c.low;}
   double[] f={gd/atr,gu/atr,(gd-gu)/(gd+gu),(d.h-d.l)/atr,(u.h-u.l)/atr,
     Math.log1p((ts-d.confirmed)/(minutes*60d)),Math.log1p((ts-u.confirmed)/(minutes*60d)),Math.min(5,d.tests),Math.min(5,u.tests),
     (prev.close-p2.close)/atr,(prev.close-p3.close)/atr,(prev.close-p5.close)/atr,(prev.close-p12.close)/atr,
     body(prev),body(p2),body(p3),(prev.high-prev.low)/atr,sum/(5*atr),
     (anchor-prev.close)/atr,(b.get(pos-1).c-b.get(pos-3).o)/atr,(b.get(pos-1).c-b.get(pos-6).o)/atr,
     eff(b,pos,3),eff(b,pos,6),eff(b,pos,12),Math.sin(2*Math.PI*(ts%86400)/86400d),Math.cos(2*Math.PI*(ts%86400)/86400d)};
   StringBuilder line=new StringBuilder(tf.name()+","+ts+","+nearest+","+first+","+fd+","+fu+","+(allowD?1:0)+","+(allowU?1:0));
   for(double x:f)line.append(',').append(x);
   System.out.println(line);
  }
  System.err.println("ENTRY_STRIP_EXPLORATORY "+source+" "+tf+" aggregated "+tfb.size()+" eligible "+eligible+" atrMissing "+atrMissing+" bothAnyWidth "+anyPair+" noDemandAtTestedWidth "+noDemand+" noSupplyAtTestedWidth "+noSupply+" bothAtTestedWidth "+strictBoth+" budgetRejected "+budgetRejected+" zones_budget "+selected);
 }
 public static void main(String[] args)throws Exception{
  verifyFixtures();
  Z d=zone(98.5,99),u=zone(101,101.5);B dn=new B(0,100,100.1,98.49,98.7),up=new B(60,98.7,101.1,98.6,101.0);
  // original demand extends to 97; touching outside strip alone cannot imply
  // original invalidation. Here close prints inside strip; subsequent ordered touch valid.
  if(fullOuter(new B[]{dn,up},d,u,97,103,100,2,DOWN)!=1)throw new AssertionError("original outer boundary");
  B bad=new B(0,100,100.1,96.8,98.7);
  if(fullOuter(new B[]{bad,up},d,u,97,103,100,2,DOWN)!=-1)throw new AssertionError("same-minute actual invalidation ambiguous");
  if(args.length==0){System.err.println("8 conservative boundary fixtures PASS");return;}
  String file=args[0],source=args[1];String tf=args[2];CandleTimeframe t=CandleTimeframe.valueOf(tf);
  run(file,source,t,(int)(t.durationMs/60000),args.length>3?args[3]:null);
 }
}
