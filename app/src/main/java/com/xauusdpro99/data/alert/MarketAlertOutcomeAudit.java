package com.xauusdpro99.data.alert;

import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.data.connection.BiquoteTick;
import java.util.function.LongConsumer;

/** Shared process-local diagnostics across Activity/Service handoff; no market decisions. */
public final class MarketAlertOutcomeAudit {
 private static final AlertOutcomeTracker TRACKER=new AlertOutcomeTracker(s->android.util.Log.i("AlertOutcome",s));
 private MarketAlertOutcomeAudit(){}
 public static void observe(BiquoteTick t,long at,long now){
  if(t==null||!t.isValidFor("XAUUSD")||Boolean.TRUE.equals(t.stale)||"closed".equalsIgnoreCase(t.marketState))return;
  TRACKER.observe(at,t.bid,t.ask,t.quoteAgeSeconds,now);
 }
 public static void invalidate(String reason){TRACKER.invalidate(reason);}
 public static LongConsumer exposure(MarketAlertEngine.Alert a,String channel){
  int direction=MarketAlertEngine.alertDirection(a);
  if(direction==0||a==null||!("M3".equals(a.timeframe)||"M5".equals(a.timeframe)||"M15".equals(a.timeframe)))return null;
  String key=channel+":"+a.timeframe+":"+a.type.name()+":"+a.timestampMs+":"+a.status;
  long duration=CandleTimeframe.valueOf(a.timeframe).durationMs;
  return now->TRACKER.begin(key,direction>0,duration,a.timestampMs,now);
 }
 public static void notificationReturn(MarketAlertEngine.Alert a,long now){
  LongConsumer callback=exposure(a,"NOTIFY_RETURN");if(callback!=null)callback.accept(now);
 }
}
