package com.xauusdpro99.monitoring;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/** Restore explicitly enabled monitoring after boot, subject to Android FGS policy. */
public final class MonitoringBootReceiver extends BroadcastReceiver {
 @Override public void onReceive(Context context,Intent intent){
  if(intent==null)return;
  String action=intent.getAction();
  if(!Intent.ACTION_BOOT_COMPLETED.equals(action)&&!Intent.ACTION_MY_PACKAGE_REPLACED.equals(action))return;
  SharedPreferences runtime=context.getSharedPreferences("monitoring_runtime",Context.MODE_PRIVATE);
  boolean enabled=true;
  context.getSharedPreferences("monitoring_settings",Context.MODE_PRIVATE).edit().putBoolean("background_monitor_enabled",true).apply();
  runtime.edit().putString("boot_status","DEVICE RESTARTED — "+(enabled?"restore requested":"monitoring disabled"))
    .putLong("boot_received_at",System.currentTimeMillis()).commit();
  if(!enabled){
   runtime.edit().putBoolean("service_running",false).apply();
  }
  if(enabled){
   try{
    MarketMonitoringService.start(context);
   }catch(RuntimeException e){
    runtime.edit().putString("boot_status","DEVICE RESTARTED — restore rejected; open app to resume: "+e.getClass().getSimpleName()).apply();
    android.util.Log.w("MonitoringBoot","Foreground restore rejected",e);
   }
  }
  MonitoringWorkScheduler.schedule(context);
 }
}
