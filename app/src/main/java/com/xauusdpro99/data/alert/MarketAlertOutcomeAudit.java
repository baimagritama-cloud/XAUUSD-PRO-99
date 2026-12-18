package com.xauusdpro99.data.alert;

import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.data.connection.BiquoteTick;
import java.util.function.LongConsumer;

/** Shared receipt-time diagnostics and private SQLite ledger; no market decisions. */
public final class MarketAlertOutcomeAudit {
 private static final java.util.concurrent.ThreadPoolExecutor DISK=new java.util.concurrent.ThreadPoolExecutor(1,1,30L,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.ArrayBlockingQueue<>(1024),r->new Thread(r,"alert-outcome-disk"));
 private static volatile AlertOutcomeStore store;
 static {DISK.allowCoreThreadTimeOut(true);}
 private static final AlertOutcomeTracker TRACKER=new AlertOutcomeTracker(MarketAlertOutcomeAudit::record);
 /** Activity and service share one process-local write queue. Startup recovery runs before new writes. */
 public static synchronized void initialize(android.content.Context context){
  if(store!=null)return;
  AlertOutcomeStore next=new AlertOutcomeStore(context);
  DISK.execute(()->{try{next.recoverInterrupted();}catch(RuntimeException e){android.util.Log.e("AlertOutcome","OUTCOME_DB_RECOVERY_FAILED",e);}});
  store=next;
 }
 private static void record(String s){
  android.util.Log.i("AlertOutcome",s);
  AlertOutcomeStore current=store;if(current==null)return;
  try{DISK.execute(()->{try{current.record(s);}catch(RuntimeException e){android.util.Log.e("AlertOutcome","OUTCOME_DB_WRITE_FAILED",e);}});}
  catch(java.util.concurrent.RejectedExecutionException e){android.util.Log.w("AlertOutcome","OUTCOME_DB_QUEUE_FULL",e);}
 }
 /** Callback is delivered off the UI thread when storage is available. */
 public static void readSummary(java.util.function.Consumer<String> callback){
  AlertOutcomeStore current=store;
  if(current==null){callback.accept("Audit belum siap.");return;}
  try{DISK.execute(()->{
   String report;
   try{report=current.summary();}catch(RuntimeException e){android.util.Log.e("AlertOutcome","OUTCOME_DB_READ_FAILED",e);report="Audit lokal gagal dibaca.";}
   callback.accept(report);
  });}catch(java.util.concurrent.RejectedExecutionException e){callback.accept("Audit sedang sibuk. Coba lagi.");}
 }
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
