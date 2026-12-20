package com.xauusdpro99.notification;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import com.xauusdpro99.MainActivity;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.data.prediction.CandlePathAudit;
import com.xauusdpro99.data.prediction.CandlePathVoice;

/** Separate silent Android channel and dedup history; does not affect market alert pop-ups. */
public final class CandlePathPopup {
    public static final String CHANNEL="xauusd_candle_path_popup_v1";
    public static final String TAG="xauusd.candle_path";
    public static final String HISTORY="path_popup_candle_history";

    private CandlePathPopup(){}

    public static boolean showPath(Context context,CandlePathVoice path){
        if(path==null)return false;
        return post(context,CandleTimeframe.valueOf(path.timeframe()),path.candleOpen(),path.popupMessage());
    }

    public static boolean showStatus(Context context,CandlePathAudit.RolloverStatus status){
        return status!=null&&post(context,status.frame,status.open,"Belum ada prediksi jalur dua arah yang valid.");
    }

    private static synchronized boolean post(Context context,CandleTimeframe frame,long open,String message){
        if(!NotificationSettings.pathPopupEnabled(NotificationSettings.open(context)))return false;
        if(Build.VERSION.SDK_INT>=33&&context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false;
        NotificationManager manager=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        if(manager==null||(Build.VERSION.SDK_INT>=24&&!manager.areNotificationsEnabled()))return false;
        long remaining=open+frame.durationMs-System.currentTimeMillis();
        if(remaining<=0)return false;
        SharedPreferences displayed=context.getSharedPreferences(HISTORY,Context.MODE_PRIVATE);
        if(displayed.getLong(frame.name(),0L)>=open)return false;
        try{
            if(Build.VERSION.SDK_INT>=26){
                NotificationChannel channel=manager.getNotificationChannel(CHANNEL);
                if(channel==null){
                    channel=new NotificationChannel(CHANNEL,"Prediksi Candle Dua Arah",NotificationManager.IMPORTANCE_HIGH);
                    channel.setSound(null,null);
                    channel.enableVibration(false);
                    manager.createNotificationChannel(channel);
                }
                if(channel.getImportance()==NotificationManager.IMPORTANCE_NONE)return false;
            }
            Intent intent=new Intent(context,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent tap=PendingIntent.getActivity(context,20200+frame.ordinal(),intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(context,CHANNEL).setTimeoutAfter(remaining):new Notification.Builder(context).setPriority(Notification.PRIORITY_HIGH);
            manager.notify(TAG,frame.ordinal(),b.setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("Prediksi Candle Dua Arah • "+frame.name()).setContentText(message)
                    .setStyle(new Notification.BigTextStyle().bigText(message)).setContentIntent(tap)
                    .setAutoCancel(true).build());
            displayed.edit().putLong(frame.name(),open).apply();
            return true;
        }catch(RuntimeException failure){
            android.util.Log.w("CandlePathPopup","PATH_POPUP_NOT_POSTED frame="+frame.name(),failure);
            return false;
        }
    }

    public static synchronized void dismiss(Context context){
        NotificationManager manager=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        if(manager!=null)for(CandleTimeframe frame:new CandleTimeframe[]{CandleTimeframe.M3,CandleTimeframe.M5,CandleTimeframe.M15})
            manager.cancel(TAG,frame.ordinal());
    }
}
