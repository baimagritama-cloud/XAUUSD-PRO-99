package com.xauusdpro99.notification;
import android.Manifest;import android.app.*;import android.content.*;import android.content.pm.PackageManager;import android.database.*;import android.database.sqlite.*;import android.os.Build;import com.xauusdpro99.MainActivity;import java.util.*;
/** Local SQLite notification history and Android channel delivery. */
public final class NotificationCenter extends SQLiteOpenHelper{
 public static final String CHANNEL_ID="xauusd_market_alerts";public static final String FALLBACK_CHANNEL_ID="xauusd_market_audio_fallback_v1";private static final String DB="xauusd_notifications.db";
 public static final class Item{public final long id,timestampMs;public final String title,message;public final boolean read;Item(long i,long t,String a,String b,boolean r){id=i;timestampMs=t;title=a;message=b;read=r;}}
 public NotificationCenter(Context c){super(c.getApplicationContext(),DB,null,1);createChannel(c.getApplicationContext());}
 @Override public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE notifications (_id INTEGER PRIMARY KEY AUTOINCREMENT,title TEXT NOT NULL,message TEXT NOT NULL,event_time INTEGER NOT NULL,is_read INTEGER NOT NULL DEFAULT 0)");db.execSQL("CREATE INDEX idx_notifications_time ON notifications(event_time DESC)");}
 @Override public void onUpgrade(SQLiteDatabase db,int oldV,int newV){}
 private static void createChannel(Context c){if(Build.VERSION.SDK_INT>=26){NotificationManager m=c.getSystemService(NotificationManager.class);if(m==null)return;
  if(m.getNotificationChannel(CHANNEL_ID)==null){NotificationChannel ch=new NotificationChannel(CHANNEL_ID,"XAUUSD Market Alerts",NotificationManager.IMPORTANCE_HIGH);ch.setDescription("Pemberitahuan peristiwa pasar XAUUSD");ch.setSound(null,null);m.createNotificationChannel(ch);}
  if(m.getNotificationChannel(FALLBACK_CHANNEL_ID)==null){NotificationChannel ch=new NotificationChannel(FALLBACK_CHANNEL_ID,"XAUUSD Bunyi Cadangan",NotificationManager.IMPORTANCE_HIGH);ch.setDescription("Bunyi popup jika suara TTS belum siap atau sedang antre");
   ch.setSound(android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION),new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build());m.createNotificationChannel(ch);}
 }}
 public long record(String title,String message,long ts){ContentValues v=new ContentValues();v.put("title",title);v.put("message",message);v.put("event_time",ts);return getWritableDatabase().insert("notifications",null,v);}
 public long recordAlert(String key,String message,long eventTs,long nowMs,long cooldownMs){
  SQLiteDatabase db=getWritableDatabase();
  db.beginTransaction();
  try{
   // A replay of an older event must not become eligible after a newer event.
   try(Cursor duplicate=db.query("notifications",new String[]{"_id"},"title=? AND event_time=?",new String[]{key,Long.toString(eventTs)},null,null,null,"1")){
    if(duplicate.moveToFirst())return -1;
   }
   try(Cursor c=db.query("notifications",new String[]{"event_time"},"title=?",new String[]{key},null,null,"event_time DESC","1")){
    if(c.moveToFirst()){long previous=c.getLong(0);if(eventTs<=previous||nowMs<previous||(cooldownMs>0&&nowMs-previous<cooldownMs))return -1;}
   }
   long id=record(key,message,eventTs);
   if(id>0)db.setTransactionSuccessful();
   return id;
  }finally{db.endTransaction();}
 }
 /** Calendar-only identity comparison, preserving the original display title and legacy history. */
 public long recordCalendarAlert(String title,String message,long eventTs,long nowMs,long cooldownMs){
  SQLiteDatabase db=getWritableDatabase();
  db.beginTransaction();
  try{
   String identity=calendarIdentity(title);
   try(Cursor c=db.query("notifications",new String[]{"title"},"event_time=? AND (title LIKE ? OR title LIKE ?)",new String[]{Long.toString(eventTs),"XAUUSD — ECONOMIC NEWS — %","Berita ekonomi — %"},null,null,null)){
    while(c.moveToNext())if(identity.equals(calendarIdentity(c.getString(0))))return -1;
   }
   long id=recordAlert(title,message,eventTs,nowMs,cooldownMs);
   if(id>0)db.setTransactionSuccessful();
   return id;
  }finally{db.endTransaction();}
 }
 private static String calendarIdentity(String title){
  return title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
 }
 private static final Object DELIVERY_LOCK=new Object();
 private static final int ACTIVE_ALERT_LIMIT=40;
 private static void reserveAlertSlot(NotificationManager m,int incomingId){
  if(Build.VERSION.SDK_INT<23)return;
  List<android.service.notification.StatusBarNotification> alerts=new ArrayList<>();
  for(android.service.notification.StatusBarNotification n:m.getActiveNotifications()){
   Notification notification=n.getNotification();
   if(n.getId()==incomingId&&n.getTag()==null)return;
   if(Build.VERSION.SDK_INT>=26&&!CHANNEL_ID.equals(notification.getChannelId())&&!FALLBACK_CHANNEL_ID.equals(notification.getChannelId()))continue;
   if((notification.flags&(Notification.FLAG_FOREGROUND_SERVICE|Notification.FLAG_ONGOING_EVENT|Notification.FLAG_NO_CLEAR))!=0)continue;
   if(Build.VERSION.SDK_INT<26)continue;
   alerts.add(n);
  }
  alerts.sort(Comparator.comparingLong(android.service.notification.StatusBarNotification::getPostTime));
  int remove=Math.max(0,alerts.size()-ACTIVE_ALERT_LIMIT+1);
  for(int j=0;j<remove;j++){android.service.notification.StatusBarNotification n=alerts.get(j);m.cancel(n.getTag(),n.getId());}
  if(remove>0)android.util.Log.i("NotificationCenter","Retired oldest tray alerts="+remove+"; SQLite history retained");
 }
 public boolean show(Context c,long id,String title,String message){return show(c,id,title,message,false);}
 public boolean show(Context c,long id,String title,String message,boolean fallbackSound){if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false;NotificationManager m=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(m==null)return false;Intent i=new Intent(c,MainActivity.class);i.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);PendingIntent p=PendingIntent.getActivity(c,(int)id,i,PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,fallbackSound?FALLBACK_CHANNEL_ID:CHANNEL_ID):new Notification.Builder(c);if(Build.VERSION.SDK_INT<26){b.setPriority(Notification.PRIORITY_HIGH);if(fallbackSound)b.setDefaults(Notification.DEFAULT_SOUND);}if(fallbackSound)android.util.Log.i("NotificationCenter","POPUP_AUDIO_FALLBACK_REQUESTED id="+id+"; OS notification settings govern playback");CharSequence display=message;
  if(title.startsWith("Prediksi D1")||title.startsWith("Pembaruan D1")){
   try(Cursor row=getReadableDatabase().query("notifications",new String[]{"event_time"},"_id=?",new String[]{Long.toString(id)},null,null,null)){
    if(row.moveToFirst()){
     int color=com.xauusdpro99.data.prediction.D1HourlyForecastEngine.color(row.getLong(0));
     android.text.SpannableString colored=new android.text.SpannableString(message);
     colored.setSpan(new android.text.style.ForegroundColorSpan(color),0,colored.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
     display=colored;b.setColor(color);
    }
   }
  }
  synchronized(DELIVERY_LOCK){reserveAlertSlot(m,(int)(id&0x7fffffff));m.notify((int)(id&0x7fffffff),b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(display).setStyle(new Notification.BigTextStyle().bigText(display)).setContentIntent(p).setAutoCancel(true).build());}return true;}
 public List<Item> recent(int limit){List<Item>x=new ArrayList<>();Cursor c=getReadableDatabase().query("notifications",new String[]{"_id","title","message","event_time","is_read"},null,null,null,null,"_id DESC",Integer.toString(Math.max(1,Math.min(200,limit))));try{while(c.moveToNext())x.add(new Item(c.getLong(0),c.getLong(3),c.getString(1),c.getString(2),c.getInt(4)!=0));}finally{c.close();}return x;}
 public boolean markRead(long id){ContentValues v=new ContentValues();v.put("is_read",1);return getWritableDatabase().update("notifications",v,"_id=?",new String[]{Long.toString(id)})==1;}
 public void markAllRead(){ContentValues v=new ContentValues();v.put("is_read",1);getWritableDatabase().update("notifications",v,"is_read=0",null);}
 public void publishNewsAlert(Context c,String headline,String summary,long ts,boolean enabled){String title="NEWS ALERT — XAUUSD";long id=record(title,headline+" | "+summary,ts);if(enabled&&id>0)show(c,id,title,headline+" | "+summary);}
}