package com.xauusdpro99.data.alert;

import java.util.*;
import java.util.function.Consumer;

/** Diagnostic only: receipt-time bid/ask proxies, never fills or signal gates. */
final class AlertOutcomeTracker {
 static final long MAX_GAP_MS=15000L;
 private static final int MAX_PENDING=256,MAX_SEEN=1024;
 private static final int[] FIXED_MINUTES={1,2,3,60,240};
 private final Consumer<String> sink;
 private final LinkedHashMap<String,Exposure> pending=new LinkedHashMap<>();
 private final LinkedHashSet<String> seen=new LinkedHashSet<>();
 private Quote latest;
 private static final class Quote {
  final long at; final double bid,ask; final Double providerAge;
  Quote(long at,double bid,double ask,Double providerAge){this.at=at;this.bid=bid;this.ask=ask;this.providerAge=providerAge;}
  boolean fresh(long now){return now>=at&&now-at<=MAX_GAP_MS&&(providerAge==null||now-at+providerAge*1000d<=MAX_GAP_MS);}
 }
 private static final class Exposure {
  final String key;final boolean bull;final long start,duration;final double entry,mid;
  boolean first,third,providerAgeUnknown;int fixedIndex;double midFavorable,midAdverse,execFavorable,execAdverse;
  Exposure(String key,boolean bull,long start,long duration,Quote q){this.key=key;this.bull=bull;this.start=start;this.duration=duration;entry=bull?q.ask:q.bid;mid=(q.ask+q.bid)/2;execAdverse=q.ask-q.bid;providerAgeUnknown=q.providerAge==null;}
 }
 AlertOutcomeTracker(Consumer<String> sink){this.sink=Objects.requireNonNull(sink);}
 private static boolean positive(Double v){return v!=null&&Double.isFinite(v)&&v>0;}
 synchronized void observe(long at,Double bid,Double ask,Double providerAge,long now){
  if(!positive(bid)||!positive(ask)||ask<bid||at<=0||now<at||now-at>MAX_GAP_MS||
    (providerAge!=null&&(!Double.isFinite(providerAge)||providerAge<0||now-at+providerAge*1000d>MAX_GAP_MS)))return;
  if(latest!=null&&at<=latest.at)return;
  if(latest!=null&&at-latest.at>MAX_GAP_MS)invalidate("QUOTE_GAP");
  latest=new Quote(at,bid,ask,providerAge);
  Iterator<Exposure> it=pending.values().iterator();
  while(it.hasNext()){
   Exposure x=it.next();
   if(at<x.start)continue;
   x.providerAgeUnknown|=providerAge==null;
   if(!x.first&&at>=x.start+x.duration){
    report(x,1,latest);x.first=true;
   }
   if(!x.third&&at>=x.start+3*x.duration){report(x,3,latest);x.third=true;}
   double mid=(bid+ask)/2,midMove=x.bull?mid-x.mid:x.mid-mid,execMove=x.bull?bid-x.entry:x.entry-ask;
   x.midFavorable=Math.max(x.midFavorable,midMove);x.midAdverse=Math.max(x.midAdverse,-midMove);
   x.execFavorable=Math.max(x.execFavorable,execMove);x.execAdverse=Math.max(x.execAdverse,-execMove);
   while(x.fixedIndex<FIXED_MINUTES.length&&at>=x.start+FIXED_MINUTES[x.fixedIndex]*60000L)reportFixed(x,FIXED_MINUTES[x.fixedIndex++],latest,midMove,execMove);
   if(x.third&&x.fixedIndex==FIXED_MINUTES.length)it.remove();
  }
 }
 synchronized void begin(String key,boolean bull,long duration,long eventAt,long now){
  if(key==null||duration<=0||eventAt<=0||now<eventAt||!seen.add(key))return;
  while(seen.size()>MAX_SEEN)seen.remove(seen.iterator().next());
  if(latest==null||!latest.fresh(now)){
   sink.accept("OUTCOME_INCOMPLETE key="+key+" horizon=1,3 reason=NO_FRESH_BID_ASK_AT_EXPOSURE fixedMinutes=1,2,3,60,240");return;
  }
  if(pending.size()>=MAX_PENDING){
   Exposure removed=pending.remove(pending.keySet().iterator().next());incomplete(removed,"CAPACITY");
  }
  Exposure x=new Exposure(key,bull,now,duration,latest);pending.put(key,x);
  sink.accept("EXPOSURE key="+key+" direction="+(bull?"BULLISH":"BEARISH")+" eventAgeMs="+(now-eventAt)+" exposureAt="+now+" quoteReceiptAt="+latest.at+" quoteAgeMs="+(now-latest.at)+" bid="+latest.bid+" ask="+latest.ask+" providerAge="+latest.providerAge+" basis=RECEIPT_TIME_PROXY");
 }
 synchronized void invalidate(String reason){for(Exposure x:pending.values())incomplete(x,reason);pending.clear();latest=null;}
 private void incomplete(Exposure x,String reason){
  if(!x.third)sink.accept("OUTCOME_INCOMPLETE key="+x.key+" horizon="+(x.first?"3":"1,3")+" reason="+reason);
  for(int next=x.fixedIndex;next<FIXED_MINUTES.length;next++)sink.accept("OUTCOME_HORIZON_INCOMPLETE key="+x.key+" minutes="+FIXED_MINUTES[next]+" reason="+reason);
 }
 private void reportFixed(Exposure x,int minutes,Quote q,double midMove,double executable){
  long deadline=x.start+minutes*60000L;
  if(q.at-deadline>MAX_GAP_MS){sink.accept("OUTCOME_HORIZON_INCOMPLETE key="+x.key+" minutes="+minutes+" reason=ENDPOINT_LATE");return;}
  sink.accept("OUTCOME_HORIZON key="+x.key+" minutes="+minutes+" endpointLagMs="+(q.at-deadline)+" midMove="+midMove+" executableMove="+executable+" midResult="+result(midMove)+" executableResult="+result(executable)+" midMFE="+x.midFavorable+" midMAE="+x.midAdverse+" executableMFE="+x.execFavorable+" executableMAE="+x.execAdverse+" providerAgeUnknown="+x.providerAgeUnknown+" basis=RECEIPT_TIME_PROXY_NOT_FILL");
 }
 private void report(Exposure x,int bars,Quote q){
  long deadline=x.start+bars*x.duration;
  if(q.at-deadline>MAX_GAP_MS){sink.accept("OUTCOME_INCOMPLETE key="+x.key+" horizon="+bars+" reason=ENDPOINT_LATE");return;}
  double mid=(q.bid+q.ask)/2,midMove=x.bull?mid-x.mid:x.mid-mid,executable=x.bull?q.bid-x.entry:x.entry-q.ask;
  sink.accept("OUTCOME key="+x.key+" horizon="+bars+" sampleReceiptAt="+q.at+" endpointLagMs="+(q.at-deadline)+" direction="+(x.bull?"BULLISH":"BEARISH")+" midMove="+midMove+" executableMove="+executable+" midResult="+result(midMove)+" executableResult="+result(executable)+" providerAgeUnknown="+x.providerAgeUnknown+" basis=RECEIPT_TIME_PROXY_NOT_FILL");
 }
 private static String result(double move){return move>0?"CORRECT":move<0?"WRONG":"FLAT";}
}
