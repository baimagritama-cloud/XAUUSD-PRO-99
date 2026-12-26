package com.xauusdpro99.voice;
import android.content.Context;import android.content.SharedPreferences;import android.media.AudioManager;import android.media.ToneGenerator;import android.os.Handler;import android.os.Looper;import android.speech.tts.TextToSpeech;import android.speech.tts.UtteranceProgressListener;import android.speech.tts.Voice;import java.util.*;
import com.xauusdpro99.notification.NotificationSettings;
/** Bell-first Indonesian TTS queue. Gender selection is best-effort because Android voice metadata is inconsistent. */
public final class VoiceEngine implements TextToSpeech.OnInitListener {
 private static final java.util.concurrent.ConcurrentHashMap<String,String> visualSpeech=new java.util.concurrent.ConcurrentHashMap<>();
 private static final java.util.concurrent.ConcurrentHashMap<String,String> visualRanges=new java.util.concurrent.ConcurrentHashMap<>();
 private static final java.util.concurrent.ConcurrentHashMap<String,Long> visualRangeRevisions=new java.util.concurrent.ConcurrentHashMap<>();
 private static final java.util.concurrent.atomic.AtomicLong rangeRevision=new java.util.concurrent.atomic.AtomicLong();
 public static long visualSpeechRangeRevision(){for(String id:visualSpeech.keySet()){Long revision=visualRangeRevisions.get(id);if(revision!=null)return revision;}return 0L;}
 private static final java.util.concurrent.ConcurrentHashMap<String,Float> visualLevels=new java.util.concurrent.ConcurrentHashMap<>();
 private final java.util.concurrent.ConcurrentHashMap<String,Integer> visualFormats=new java.util.concurrent.ConcurrentHashMap<>();
 public static float visualSpeechLevel(){for(String id:visualSpeech.keySet()){Float level=visualLevels.get(id);if(level!=null)return level;}return 0f;}
 public static String visualSpeechRange(){for(String id:visualSpeech.keySet()){String range=visualRanges.get(id);if(range!=null)return range;}return "";}
 private static volatile long visualTransitionMs;
 public static long visualTransitionElapsedMs(){return visualTransitionMs;}
 public static String visualSpeechText(){for(String value:visualSpeech.values())return value;return "";}
 private static final Object visualLock=new Object();
 private static final VoiceDeliveryPolicy.PlaybackLease playbackLease=new VoiceDeliveryPolicy.PlaybackLease();
 private static String visualActiveId;
 public static final class VisualFrame {
  public final String text,range; public final float level; public final long transition,revision;
  private VisualFrame(String text,String range,float level,long transition,long revision){this.text=text;this.range=range;this.level=level;this.transition=transition;this.revision=revision;}
 }
 public static VisualFrame visualFrame(){synchronized(visualLock){String id=visualActiveId;return id==null?new VisualFrame("","",0f,visualTransitionMs,0L):new VisualFrame(visualSpeech.getOrDefault(id,""),visualRanges.getOrDefault(id,""),visualLevels.getOrDefault(id,0f),visualTransitionMs,visualRangeRevisions.getOrDefault(id,0L));}}
 private void clearVisual(String id){synchronized(visualLock){visualPending.remove(id);visualSpeech.remove(id);if(id.equals(visualActiveId)){visualActiveId=null;visualTransitionMs=android.os.SystemClock.elapsedRealtime();}visualRanges.remove(id);visualRangeRevisions.remove(id);visualLevels.remove(id);visualFormats.remove(id);}}
 private final java.util.concurrent.ConcurrentHashMap<String,String> visualPending=new java.util.concurrent.ConcurrentHashMap<>();
 public interface Listener{void onVoiceStatus(String status);}
 public static final String PATH_VOICE_HISTORY="path_voice_candle_history";
 public static final String M1_VOICE_HISTORY="m1_voice_candle_history";
 private final Context context;private final Listener listener;private final Handler handler=new Handler(Looper.getMainLooper());private final Queue<VoiceRequest> queue=new ArrayDeque<>();private final ToneGenerator bell;private android.media.AudioTrack emergencyTrack;private final List<Voice> available=new ArrayList<>();
 private final java.util.concurrent.ConcurrentHashMap<String,String> ttsFrameLabels=new java.util.concurrent.ConcurrentHashMap<>();
 private final java.util.concurrent.ConcurrentHashMap<String,Long> ttsEnqueuedAt=new java.util.concurrent.ConcurrentHashMap<>();
 private final java.util.concurrent.ConcurrentHashMap<String,List<java.util.function.LongConsumer>> ttsExposureCallbacks=new java.util.concurrent.ConcurrentHashMap<>();
 private final java.util.concurrent.ConcurrentHashMap<String,SmartVoiceQueue.PendingStart> pendingForecastStarts=new java.util.concurrent.ConcurrentHashMap<>();
 private TextToSpeech tts;private volatile boolean ready,closed,initFailed,speaking;private boolean firstSpeechRequested;private volatile int queuedDepth;private final java.util.concurrent.atomic.AtomicInteger pendingPosts=new java.util.concurrent.atomic.AtomicInteger();private String activeId; private volatile long lastTtsStartLatencyMs=-1; private final java.util.concurrent.ConcurrentHashMap<String,Long> ttsRequestedAt=new java.util.concurrent.ConcurrentHashMap<>();private final java.util.concurrent.ConcurrentHashMap<String,Long> ttsActualRequestedNs=new java.util.concurrent.ConcurrentHashMap<>();private static final long REPEAT_DELAY_MS=3000L; private static final int BELL_DURATION_MS=EmergencyBell.DURATION_MS;private VoiceRequest activeRequest;private int pass;private long firstDoneElapsed;private String status="TextToSpeech sedang diinisialisasi";
 private final SharedPreferences.OnSharedPreferenceChangeListener candlePathVoiceListener=(prefs,key)->{
  if(NotificationSettings.PATH_VOICE.equals(key)&&!NotificationSettings.pathVoiceEnabled(prefs))
   handler.post(this::muteCandlePath);
  if(NotificationSettings.M1_VOICE.equals(key)&&!NotificationSettings.m1VoiceEnabled(prefs))handler.post(this::muteM1Forecast);
  if(NotificationSettings.PRICE_MONITOR_NOTIFICATIONS.equals(key)&&!NotificationSettings.priceMonitoringEnabled(prefs))handler.post(()->muteCategory(false));
  if(NotificationSettings.PREDICTION_NOTIFICATIONS.equals(key)&&!NotificationSettings.predictionEnabled(prefs))handler.post(()->muteCategory(true));
  if(NotificationSettings.D1_HOURLY_VOICE.equals(key)&&!NotificationSettings.d1HourlyVoiceEnabled(prefs))handler.post(this::muteD1Hourly);
  if(NotificationSettings.ZONE_PRESENCE_VOICE.equals(key)&&!NotificationSettings.zonePresenceVoiceEnabled(prefs))handler.post(this::muteZonePresence);
 };
 private void muteCategory(boolean prediction){
  if(closed)return;
  java.util.function.Predicate<VoiceRequest> matches=r->prediction?(r.prediction||r.path||r.m1Forecast!=null):r.priceMonitoring;
  queue.removeIf(matches);queuedDepth=queue.size();
  if(activeRequest==null||!matches.test(activeRequest))return;
  try{if(emergencyTrack!=null)emergencyTrack.stop();}catch(RuntimeException ignored){}
  try{if(bell!=null)bell.stopTone();}catch(RuntimeException ignored){}
  try{if(tts!=null)tts.stop();}catch(RuntimeException ignored){}
  finishSession();
 }
 private void muteCandlePath(){
  if(closed)return;
  queue.removeIf(r->r.path);queuedDepth=queue.size();
  if(activeRequest==null||!activeRequest.path)return;
  try{if(emergencyTrack!=null)emergencyTrack.stop();}catch(RuntimeException ignored){}
  try{if(bell!=null)bell.stopTone();}catch(RuntimeException ignored){}
  try{if(tts!=null)tts.stop();}catch(RuntimeException ignored){}
  finishSession();
 }
 private void muteD1Hourly(){
  if(closed)return;
  queue.removeIf(r->r.d1Hourly);queuedDepth=queue.size();
  if(activeRequest==null||!activeRequest.d1Hourly)return;
  try{if(tts!=null)tts.stop();}catch(RuntimeException ignored){}
  finishSession();
 }
 /** The actual callback's monotonic timestamp; only valid during exposure dispatch on that callback thread. */
 private static final ThreadLocal<Long> startCallbackNs=new ThreadLocal<>(), callbackRequestNs=new ThreadLocal<>();
 public static long currentStartCallbackNanos(){
  Long ns=startCallbackNs.get();return ns==null?-1L:ns;
 }
 public static long currentCallbackTtsRequestNanos(){
  Long ns=callbackRequestNs.get();return ns==null?-1L:ns;
 }
 public void speakD1Hourly(String message,java.util.function.BooleanSupplier freshness){
  if(closed||initFailed||message==null||message.isEmpty()||freshness==null)return;
  VoiceRequest request=new VoiceRequest(message,false,freshness,true);
  request.d1Hourly=true;request.prediction=true;request.frames.add("D1");
  request.exposureStart=started->android.util.Log.i("D1HourlyForecast","D1_HOURLY_TTS_START "+started);
  enqueuePathVoice(request);
 }
 private void muteZonePresence(){
  if(closed)return;
  queue.removeIf(r->r.zonePresence!=null);queuedDepth=queue.size();
  if(activeRequest==null||activeRequest.zonePresence==null)return;
  try{if(tts!=null)tts.stop();}catch(RuntimeException ignored){}
  finishSession();
 }
 private void muteM1Forecast(){
  if(closed)return;
  queue.removeIf(r->r.m1Forecast!=null);queuedDepth=queue.size();
  if(activeRequest==null||activeRequest.m1Forecast==null)return;
  try{if(tts!=null)tts.stop();}catch(RuntimeException ignored){}
  finishSession();
 }
 public boolean m1AlreadyAnnounced(long minute){
  return context.getSharedPreferences(M1_VOICE_HISTORY,Context.MODE_PRIVATE).getLong("M1",0L)>=minute;
 }
 public void speakM1Forecast(M1ForecastVoiceMessage message,java.util.function.BooleanSupplier freshness){
  speakM1Forecast(message,freshness,null);
 }
 public void speakM1Forecast(M1ForecastVoiceMessage message,java.util.function.BooleanSupplier freshness,java.util.function.LongConsumer exposureStart){
  if(closed||initFailed||message==null||freshness==null||message.text()==null)return;
  VoiceRequest request=new VoiceRequest(message.text(),false,freshness,true);
  request.m1Forecast=message;request.frames.add("M1");
  request.exposureStart=started->{android.util.Log.i("M1Forecast","M1_VOICE_TTS_START targetMinute="+message.targetMinute+
       " preview="+message.preview+" lead_ms="+(message.targetMinute-started));if(exposureStart!=null)exposureStart.accept(started);};
  enqueuePathVoice(request);
 }
 /** Additional opt-in zone speech; a single low-priority pass without a bell. */
 public void speakZonePresence(ZonePresenceSpeech message,java.util.function.BooleanSupplier freshness,Runnable accepted){
  if(closed||initFailed||message==null||freshness==null||message.text()==null)return;
  VoiceRequest request=new VoiceRequest(IndonesianAlertSpeech.normalize(message.text()),false,freshness,true);
  request.zonePresence=message;request.zonePresenceAccepted=accepted;
  request.frames.addAll(message.frameNames());
  enqueuePathVoice(request);
 }
 public VoiceEngine(Context c,Listener l){context=c.getApplicationContext();listener=l;ToneGenerator tone=null;try{tone=new ToneGenerator(AudioManager.STREAM_MUSIC,100);}catch(RuntimeException e){android.util.Log.e("VoiceEngine","Bell initialization failed",e);}bell=tone;tts=new TextToSpeech(context,this);voicePreferences().registerOnSharedPreferenceChangeListener(candlePathVoiceListener);}
 @Override public void onInit(int result){if(closed)return;if(result!=TextToSpeech.SUCCESS||tts==null){initFailed=true;update("TextToSpeech gagal diinisialisasi; periksa mesin TTS perangkat.");handler.post(()->{queue.clear();queuedDepth=0;robotPrayerPending=false;});return;}
  Set<Voice> voices=tts.getVoices();if(voices!=null)available.addAll(voices);android.util.Log.i("VoiceEngine","TTS inventory default="+tts.getDefaultEngine()+"; engines="+tts.getEngines()+"; voices="+available.size());for(Voice v:available)android.util.Log.i("VoiceEngine","TTS inventory voice="+v.getName()+"; language="+v.getLocale().getLanguage()+"; locale="+v.getLocale().toLanguageTag());available.sort(Comparator.comparingInt((Voice v)->isIndonesian(v.getLocale())?0:1).thenComparingInt(v->isFemale(v)?0:1).thenComparingInt(v->v.isNetworkConnectionRequired()?1:0).thenComparing(v->v.getName().toLowerCase(Locale.ROOT)));
  Voice female=null,idVoice=null;for(Voice v:available)if(isIndonesian(v.getLocale())){if(idVoice==null)idVoice=v;if(isFemale(v)){female=v;break;}}
  Voice chosen=female!=null?female:idVoice;String note;
  Voice saved=findSavedVoice();if(saved!=null)chosen=saved;
  if(chosen!=null){int r=tts.setVoice(chosen);note=isFemale(chosen)?"Suara perempuan Bahasa Indonesia terindikasi metadata: "+chosen.getName():"Suara perempuan tidak teridentifikasi; memakai suara Bahasa Indonesia tersedia: "+chosen.getName();if(r==TextToSpeech.ERROR){int fallback=tts.setLanguage(new Locale("id","ID"));note=fallback>=TextToSpeech.LANG_AVAILABLE?"Gagal memilih Voice Indonesia; bahasa Indonesia dipilih, gender belum terverifikasi.":"Gagal memilih bahasa Indonesia; memakai suara default, bahasa dan gender belum terverifikasi.";}}
  else{int r=tts.setLanguage(new Locale("id","ID"));note=(r==TextToSpeech.LANG_MISSING_DATA||r==TextToSpeech.LANG_NOT_SUPPORTED)?"Suara Bahasa Indonesia tidak tersedia; memakai suara default perangkat.":"Bahasa Indonesia dipilih melalui setLanguage; Voice dan gender belum terverifikasi.";}
  tts.setSpeechRate(.94f);update(note);logVoiceSelection();
  tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){public void onStart(String id){long callbackNs=android.os.SystemClock.elapsedRealtimeNanos();
   if(closed||!visualPending.containsKey(id))return;
   SmartVoiceQueue.PendingStart guard=pendingForecastStarts.get(id);
   if(guard!=null&&!guard.begin()){
    if(guard.cancelled())handler.post(()->cancelPendingForecast(id));
    return;
   }synchronized(visualLock){String message=visualPending.get(id);if(!closed&&message!=null){visualSpeech.put(id,message);visualActiveId=id;visualTransitionMs=android.os.SystemClock.elapsedRealtime();}}Long requested=ttsRequestedAt.remove(id),requestedNs=ttsActualRequestedNs.remove(id);long now=android.os.SystemClock.elapsedRealtime();String labels=ttsFrameLabels.remove(id);Long enqueued=ttsEnqueuedAt.remove(id);if(labels!=null&&enqueued!=null)android.util.Log.i("VoiceEngine","VOICE_FRAME_QUEUE_TO_START_MS="+(now-enqueued)+" frames="+labels+" id="+id);if(requested!=null){lastTtsStartLatencyMs=now-requested;android.util.Log.i("VoiceEngine","TTS_REQUEST_TO_START_MS="+lastTtsStartLatencyMs+" id="+id);}android.util.Log.i("VoiceEngine","TTS_START_CALLBACK id="+id+" elapsedMs="+now);List<java.util.function.LongConsumer> callbacks=ttsExposureCallbacks.remove(id);if(!closed&&callbacks!=null){long epoch=System.currentTimeMillis();startCallbackNs.set(callbackNs);if(requestedNs!=null)callbackRequestNs.set(requestedNs);try{for(java.util.function.LongConsumer callback:callbacks)try{callback.accept(epoch);}catch(RuntimeException e){android.util.Log.w("AlertOutcome","Exposure callback failed",e);}}finally{startCallbackNs.remove();callbackRequestNs.remove();}}}@Override public void onBeginSynthesis(String id,int sampleRateInHz,int audioFormat,int channelCount){synchronized(visualLock){if(!closed&&visualPending.containsKey(id))visualFormats.put(id,audioFormat);}}
  @Override public void onAudioAvailable(String id,byte[] audio){Integer format=visualFormats.get(id);if(closed||format==null||audio==null||audio.length==0||!visualPending.containsKey(id))return;double sum=0;int count=0;
   if(format==android.media.AudioFormat.ENCODING_PCM_16BIT){for(int i=0;i+1<audio.length;i+=2){double x=(short)((audio[i]&255)|(audio[i+1]<<8))/32768.0;sum+=x*x;count++;}}
   else if(format==android.media.AudioFormat.ENCODING_PCM_8BIT){for(byte sample:audio){double x=((sample&255)-128)/128.0;sum+=x*x;count++;}}
   synchronized(visualLock){if(count>0&&!closed&&visualPending.containsKey(id))visualLevels.put(id,(float)Math.min(1,Math.sqrt(sum/count)*3));}}
  @Override public void onRangeStart(String id,int start,int end,int frame){synchronized(visualLock){String message=visualPending.get(id);if(!closed&&message!=null&&start>=0&&end>start&&end<=message.length()){visualRanges.put(id,message.substring(start,end));visualRangeRevisions.put(id,rangeRevision.incrementAndGet());}}}public void onDone(String id){clearVisual(id);handler.post(()->complete(id,true));}public void onError(String id){clearVisual(id);handler.post(()->complete(id,false));}@Override public void onStop(String id,boolean interrupted){clearVisual(id);handler.post(()->complete(id,false));}});
  handler.post(()->{if(closed)return;prepareEmergencyBell();ready=true;playNext();});
 }
 private static boolean isIndonesian(Locale locale){String lang=locale.getLanguage();return "id".equalsIgnoreCase(lang)||"in".equalsIgnoreCase(lang)||"ind".equalsIgnoreCase(lang);}
 private void logVoiceSelection(){Voice v=tts.getVoice();android.util.Log.i("VoiceEngine","Selected voice="+(v==null?"unavailable":v.getName()+"; locale="+v.getLocale().toLanguageTag()+"; networkRequired="+v.isNetworkConnectionRequired()+"; femaleMetadataHint="+isFemale(v))+"; acoustic gender unverified");}
 private static boolean isFemale(Voice v){if(v==null)return false;String n=v.getName().toLowerCase(Locale.ROOT),f=String.valueOf(v.getFeatures()).toLowerCase(Locale.ROOT);return n.contains("female")||n.contains("woman")||n.contains("fem")||f.contains("female");}
 private SharedPreferences voicePreferences(){return context.getSharedPreferences("notification_settings",Context.MODE_PRIVATE);}
 private Voice findSavedVoice(){String name=voicePreferences().getString("selected_voice_name","");String locale=voicePreferences().getString("selected_voice_locale","");for(Voice v:available)if(v.getName().equals(name)&&v.getLocale().toLanguageTag().equals(locale)&&isIndonesian(v.getLocale()))return v;return null;}
 private void refreshSavedVoice(){Voice saved=findSavedVoice();if(saved!=null&&!saved.equals(tts.getVoice())){if(tts.setVoice(saved)==TextToSpeech.SUCCESS)logVoiceSelection();else update("Suara tersimpan tidak dapat diterapkan; suara aktif dipertahankan.");}}
 /** Apply the saved selection on the main thread without emitting an alert. */
 public boolean applySavedVoiceSelection(){if(!isReady()||tts==null)return false;Voice saved=findSavedVoice();if(saved==null)return false;if(!saved.equals(tts.getVoice())&&tts.setVoice(saved)!=TextToSpeech.SUCCESS)return false;Voice active=tts.getVoice();return active!=null&&saved.getName().equals(active.getName())&&saved.getLocale().equals(active.getLocale());}
 public List<String> getVoiceNames(){List<String>x=new ArrayList<>();for(Voice v:available)x.add(v.getName()+" ("+v.getLocale().toLanguageTag()+")");return x;}
 public boolean selectVoice(int index){if(!ready||tts==null||index<0||index>=available.size()){android.util.Log.w("VoiceEngine","Voice selection rejected: engine not ready or invalid index="+index);return false;}Voice v=available.get(index);if(!isIndonesian(v.getLocale())){update("Pilih suara Bahasa Indonesia (id).");return false;}int result=tts.setVoice(v);if(result!=TextToSpeech.SUCCESS){android.util.Log.w("VoiceEngine","Voice selection rejected by TTS: "+v.getName()+" result="+result);update("Tidak dapat memilih suara "+v.getName());return false;}Voice active=tts.getVoice();if(active==null||!v.getName().equals(active.getName())||!v.getLocale().equals(active.getLocale())){android.util.Log.w("VoiceEngine","Voice selection not confirmed by TTS: "+v.getName());update("Mesin TTS belum mengonfirmasi suara pilihan.");return false;}if(!voicePreferences().edit().putString("selected_voice_name",v.getName()).putString("selected_voice_locale",v.getLocale().toLanguageTag()).commit()){android.util.Log.e("VoiceEngine","Voice selection disk commit failed");update("Penyimpanan suara gagal.");return false;}update("Suara dipilih: "+v.getName()+" ("+v.getLocale().toLanguageTag()+"); gender berdasarkan metadata belum membuktikan suara aktual");logVoiceSelection();return true;}
 private volatile int acceptedBellCount, completedPassCount;
 private volatile boolean robotPrayerPending;
 private volatile long lastRepeatDelayMs;
 public long getLastTtsStartLatencyMs(){return lastTtsStartLatencyMs;}
 public int getAcceptedBellCount(){return acceptedBellCount;}
 public int getCompletedPassCount(){return completedPassCount;}
 public long getLastRepeatDelayMs(){return lastRepeatDelayMs;}
 private volatile int acceptedPassCount;
 public int getAcceptedPassCount(){return acceptedPassCount;}
 public String getStatus(){return status;}
 public String getActiveVoiceName(){Voice v=tts==null?null:tts.getVoice();return v==null?"":v.getName();}
 public String getActiveVoiceLocale(){Voice v=tts==null?null:tts.getVoice();return v==null?"":v.getLocale().toLanguageTag();}
 public boolean isReady(){return ready&&!closed; }
 /** Does not inspect the main-thread queue from the monitoring worker. */
 public static boolean needsPopupSoundFallback(boolean enabled,VoiceEngine engine){
  return VoiceDeliveryPolicy.popupFallback(enabled,engine!=null&&engine.isReady(),engine!=null&&(engine.speaking||engine.queuedDepth>0||engine.pendingPosts.get()>0||playbackLease.busyFor(engine)));
 }
 private void submit(Runnable work){
  pendingPosts.incrementAndGet();
  if(!handler.post(()->{try{work.run();}finally{pendingPosts.decrementAndGet();}}))pendingPosts.decrementAndGet();
 }
 public void testVoice(){enqueue("Tes suara XAUUSD Pro sembilan sembilan. Ini adalah uji suara notifikasi Bahasa Indonesia.",true);}
 /** Explicitly requested devotional speech is not a market notification: one pass, no alert bell. */
 public boolean isRobotPrayerPending(){return robotPrayerPending;}
 public void speakRobotPrayer(){
  submit(()->{
   if(closed||initFailed||robotPrayerPending)return;
   VoiceRequest request=new VoiceRequest(RobotPrayer.text(),true,()->true,false);
   request.prayer=true;robotPrayerPending=true;
   queue.offer(request);queuedDepth=queue.size();
   android.util.Log.i("RobotPrayer","ROBOT_PRAYER_QUEUED");
   scheduleQueuePrune();playNext();
  });
 }
 public void stopRobotPrayer(){
  submit(()->{
   queue.removeIf(r->r.prayer);queuedDepth=queue.size();
   if(activeRequest!=null&&activeRequest.prayer){
    // Stop only the dedicated prayer, never an active market alert.
    robotPrayerPending=false;
    try{if(tts!=null)tts.stop();}catch(RuntimeException e){android.util.Log.w("RobotPrayer","Prayer stop failed",e);}
    finishSession();
   }else robotPrayerPending=false;
  });
 }
 public void speakAlert(String type,String tf,double price,String reason,String confirmation,boolean fresh){speakAlert(type,tf,price,reason,confirmation,fresh,()->fresh);}
 public void speakAlert(String type,String tf,double price,String reason,String confirmation,boolean fresh,java.util.function.BooleanSupplier freshness){speakAlert(type,tf,price,reason,confirmation,fresh,freshness,()->Double.NaN);}
 public void speakAlert(String type,String tf,double price,String reason,String confirmation,boolean fresh,java.util.function.BooleanSupplier freshness,java.util.function.DoubleSupplier livePrice){speakAlert(type,tf,price,reason,confirmation,fresh,freshness,livePrice,null);}
 public void speakAlert(String type,String tf,double price,String reason,String confirmation,boolean fresh,java.util.function.BooleanSupplier freshness,java.util.function.DoubleSupplier livePrice,java.util.function.LongConsumer exposureStart){speakAlert(type,tf,price,reason,confirmation,fresh,freshness,livePrice,exposureStart,null);}
 public void speakAlert(String type,String tf,double price,String reason,String confirmation,boolean fresh,java.util.function.BooleanSupplier freshness,java.util.function.DoubleSupplier livePrice,java.util.function.LongConsumer exposureStart,java.util.function.Supplier<String> trendContext){if(!fresh||closed||freshness==null)return;if(initFailed){android.util.Log.w("VoiceEngine","VOICE_NOT_SUBMITTED init_failed");return;}String t=type==null?"":type.toUpperCase(Locale.ROOT);boolean trade=t.contains("BUY_CONFIRMED")||t.contains("SELL_CONFIRMED");boolean monitoring=!trade&&!t.contains("NEWS");if(monitoring&&!NotificationSettings.priceMonitoringEnabled(voicePreferences()))return;if(trade&&!"CONFIRMED".equalsIgnoreCase(confirmation))return;
  StringBuilder m=new StringBuilder();if(!t.contains("NEWS"))m.append(IndonesianAlertSpeech.prefix(tf));if(!trade&&!t.contains("NEWS"))m.append("Pemantauan, bukan sinyal entry. ");if(t.contains("BUY_CONFIRMED"))m.append("Sinyal BUY terkonfirmasi. ");else if(t.contains("SELL_CONFIRMED"))m.append("Sinyal SELL terkonfirmasi. ");else if(t.contains("SUPPLY_TOUCHED")||t.contains("DEMAND_TOUCHED"))m.append("Informasi posisi harga. ");else if(t.contains("BREAKOUT"))m.append("Peringatan. Breakout terdeteksi. ");else if(t.contains("RETEST"))m.append("Informasi. Retest terdeteksi. ");else if(t.contains("REJECTION"))m.append("Peringatan. Rejection terdeteksi. ");else if(t.contains("EMA"))m.append("Informasi EMA. ");else if(t.contains("BOS"))m.append("Break of Structure terdeteksi. ");else if(t.contains("CHOCH"))m.append("Change of Character terdeteksi. ");else if(t.contains("NEWS"))m.append("Peringatan berita ekonomi. ");else m.append("Peringatan pasar. ");
  if(Double.isFinite(price)&&price>0)m.append("INFO".equals(confirmation)||"EARLY".equals(confirmation)?"Harga saat terdeteksi ":"Harga saat konfirmasi ").append(String.format(Locale.US,"%.2f",price)).append(". ");if(reason!=null&&!reason.trim().isEmpty())m.append(reason).append(". ");if(!trade)m.append(t.contains("NEWS")?"Ini informasi pemantauan, bukan perintah transaksi.":"Ini informasi pemantauan, bukan perintah entry.");String message=t.contains("NEWS")?m.toString():IndonesianAlertSpeech.normalize(m.toString());
  String group=DirectionalVoiceGroup.key(t,tf,confirmation,reason);
  if(group!=null)enqueueDirectional(message,group,tf,price,reason,freshness,livePrice,exposureStart,trendContext,monitoring,false,null);else enqueue(message,false,freshness,!t.contains("NEWS"),exposureStart,trendContext,monitoring);
 }
 public void speakForecast(com.xauusdpro99.data.prediction.CandleForecastEngine.Forecast forecast,java.util.function.BooleanSupplier freshness,java.util.function.DoubleSupplier livePrice){
  speakForecast(forecast,freshness,livePrice,null);
 }
 public void speakForecast(com.xauusdpro99.data.prediction.CandleForecastEngine.Forecast forecast,java.util.function.BooleanSupplier freshness,java.util.function.DoubleSupplier livePrice,java.util.function.LongConsumer exposureStart){
  speakForecast(forecast,freshness,livePrice,exposureStart,-1L);
 }
 /** The optional sourceEpoch must come from the originating validated service forecast, not a later quote. */
 public void speakForecast(com.xauusdpro99.data.prediction.CandleForecastEngine.Forecast forecast,java.util.function.BooleanSupplier freshness,java.util.function.DoubleSupplier livePrice,java.util.function.LongConsumer exposureStart,long sourceEpoch){
  if(closed||initFailed||forecast==null||freshness==null||livePrice==null||!Double.isFinite(forecast.targetPrice))return;
  boolean bull=forecast.direction==com.xauusdpro99.data.prediction.CandleForecastEngine.Direction.BULLISH;
  if(!bull&&forecast.direction!=com.xauusdpro99.data.prediction.CandleForecastEngine.Direction.BEARISH)return;
  String frame=forecast.frame.name();
  String message=DirectionalVoiceGroup.forecastMessage(java.util.Collections.singleton(frame),bull,forecast.targetPrice);
  if(message==null)return;
  enqueueDirectional(message,bull?"FORECAST_BULLISH":"FORECAST_BEARISH",frame,Double.NaN,
          "Target berikutnya: "+String.format(Locale.US,"%.2f",forecast.targetPrice),freshness,livePrice,exposureStart,null,false,true,
          new SmartVoiceQueue.ForecastStamp(sourceEpoch,forecast.targetOpen,forecast.targetClose(),forecast.model,forecast.targetPrice));
 }
 /** Experimental ordered path is a single low-priority voice notification. */
 public void speakCandlePath(com.xauusdpro99.data.prediction.CandlePathVoice path,java.util.function.BooleanSupplier freshness){
  speakCandlePath(path,freshness,null);
 }
 public void speakCandlePath(com.xauusdpro99.data.prediction.CandlePathVoice path,java.util.function.BooleanSupplier freshness,java.util.function.LongConsumer exposureStart){
  if(closed||initFailed||path==null||freshness==null)return;
  VoiceRequest request=new VoiceRequest(path.message(),false,freshness,true);
  request.path=true;request.frames.add(path.timeframe());request.pathFrame=path.timeframe();request.pathOpen=path.candleOpen();
  request.exposureStart=started->{android.util.Log.i("CandlePathVoice","PATH_VOICE_TTS_START tf="+path.timeframe()+" at="+started);if(exposureStart!=null)exposureStart.accept(started);};
  enqueuePathVoice(request);
 }
 public void speakCandlePathStatus(com.xauusdpro99.data.prediction.CandlePathAudit.RolloverStatus status,java.util.function.BooleanSupplier freshness){
  if(closed||initFailed||status==null||freshness==null)return;
  String label=status.frame==com.xauusdpro99.data.candle.CandleTimeframe.M3?"M tiga":
          status.frame==com.xauusdpro99.data.candle.CandleTimeframe.M5?"M lima":"M lima belas";
  VoiceRequest request=new VoiceRequest("Candle baru di "+label+". Belum ada prediksi jalur dua arah yang valid untuk dibacakan.",false,freshness,false);
  request.path=true;request.pathStatus=true;request.pathFrame=status.frame.name();request.pathOpen=status.open;request.frames.add(request.pathFrame);
  request.exposureStart=started->android.util.Log.i("CandlePathVoice","PATH_STATUS_TTS_START tf="+request.pathFrame+" at="+started);
  enqueuePathVoice(request);
 }
 private void enqueuePathVoice(VoiceRequest request){
  submit(()->{
   if(closed||initFailed)return;
   pruneQueue();
   if(!expiredBeforeStart(request)&&allowed(request)){queue.offer(request);queuedDepth=queue.size();scheduleQueuePrune();playNext();}
  });
 }
 private static final class VoiceRequest implements SmartVoiceQueue.Entry { final String message; final boolean manual,technical; boolean prayer,path,pathStatus,priceMonitoring,prediction,d1Hourly; SmartVoiceQueue.ForecastStamp forecastStamp; M1ForecastVoiceMessage m1Forecast; ZonePresenceSpeech zonePresence; Runnable zonePresenceAccepted; String pathFrame; long pathOpen; boolean lowPriority(){return path||m1Forecast!=null||zonePresence!=null||d1Hourly;}
  boolean isPrediction(){return prediction||path||m1Forecast!=null||d1Hourly;}
  boolean singlePass(){return prayer||lowPriority();}
  @Override public SmartVoiceQueue.Lane lane(){
   if(zonePresence!=null)return SmartVoiceQueue.Lane.AUXILIARY;
   if(!isPrediction())return SmartVoiceQueue.Lane.STANDARD;
   for(String frame:frames)if(SmartVoiceQueue.scalpFrame(frame))return pathStatus?SmartVoiceQueue.Lane.SCALP_STATUS:SmartVoiceQueue.Lane.SCALP;
   return SmartVoiceQueue.Lane.OTHER_FORECAST;
  }
  @Override public boolean directional(){return group!=null;} final long queuedAt; String group; java.util.function.DoubleSupplier livePrice; double price,target=Double.NaN; final Set<String> frames=new LinkedHashSet<>(); String spokenFrames="UNSPECIFIED"; String directionReason; java.util.function.Supplier<String> trendContext; java.util.function.LongConsumer exposureStart; List<java.util.function.LongConsumer> spokenExposures=new ArrayList<>(); final List<VoiceRequest> spokenMembers=new ArrayList<>(); final List<VoiceRequest> members=new ArrayList<>(); final java.util.function.BooleanSupplier freshness; VoiceRequest(String m,boolean t,java.util.function.BooleanSupplier f,boolean tech){message=m;manual=t;freshness=f;technical=tech;queuedAt=android.os.SystemClock.elapsedRealtime();} }
 private void enqueueDirectional(String message,String group,String tf,double price,String reason,java.util.function.BooleanSupplier freshness,java.util.function.DoubleSupplier livePrice,java.util.function.LongConsumer exposureStart,java.util.function.Supplier<String> trendContext,boolean monitoring,boolean prediction,SmartVoiceQueue.ForecastStamp forecastStamp){
  VoiceRequest request=new VoiceRequest(message,false,freshness,true);
  request.priceMonitoring=monitoring;request.prediction=prediction;request.forecastStamp=forecastStamp;
  request.group=group;request.exposureStart=exposureStart;request.trendContext=trendContext;request.directionReason=reason;request.livePrice=livePrice;request.frames.add(tf);request.price=price;request.target=DirectionalVoiceGroup.target(reason);
  submit(()->{
   if(closed||initFailed)return;
   pruneQueue();
   if(expiredBeforeStart(request)||!allowed(request)){android.util.Log.i("VoiceEngine","VOICE_NOT_QUEUED stale_or_disabled");return;}
   VoiceRequest tail=null;
   // Do not merge a forecast across any other pending request or an already-submitted utterance.
   // Keep the established directional price-monitor grouping policy unchanged.
   for(VoiceRequest q:queue)if(prediction||!q.lowPriority())tail=q;
   if(tail==null&&speaking&&pass==1&&!firstSpeechRequested&&activeRequest!=null)tail=activeRequest;
   if(tail!=null&&tail.priceMonitoring==request.priceMonitoring&&tail.prediction==request.prediction&&
      (!prediction||(tail.forecastStamp!=null&&tail.forecastStamp.compatible(request.forecastStamp)))&&
      DirectionalVoiceGroup.canMerge(tail.group,group,tail.frames,tf,request.queuedAt-tail.queuedAt)){
    tail.frames.add(tf);tail.members.add(request);
    android.util.Log.i("VoiceEngine","VOICE_DIRECTION_GROUP frames="+tail.frames+" type="+group);
   }else queue.offer(request);
   queuedDepth=queue.size();scheduleQueuePrune();playNext();
  });
 }
 private List<VoiceRequest> validMembers(VoiceRequest request){
  List<VoiceRequest> valid=new ArrayList<>();
  if(memberFresh(request))valid.add(request);
  for(VoiceRequest member:request.members)if(memberFresh(member))valid.add(member);
  return valid;
 }
 private boolean memberFresh(VoiceRequest request){
  try{return (!request.isPrediction()||SmartVoiceQueue.queueAgeValid(request.technical,request.queuedAt,android.os.SystemClock.elapsedRealtime()))&&request.freshness.getAsBoolean();}catch(RuntimeException e){return false;}
 }
 private String speechMessage(VoiceRequest request){
  request.spokenFrames=request.frames.toString();request.spokenExposures.clear();request.spokenMembers.clear();
  if(request.prayer)return request.message;
  if(request.group==null){request.spokenMembers.add(request);if(request.exposureStart!=null)request.spokenExposures.add(request.exposureStart);return IndonesianAlertSpeech.withTrendContext(request.message,request.trendContext);}
  if(request.members.isEmpty()&&request.livePrice==null){if(request.exposureStart!=null)request.spokenExposures.add(request.exposureStart);return IndonesianAlertSpeech.withTrendContext(request.message,request.trendContext);}
  List<VoiceRequest> valid=validMembers(request);
  if(valid.isEmpty())return null;
  double price=Double.NaN;
  for(VoiceRequest member:valid){
   try{double candidate=member.livePrice==null?Double.NaN:member.livePrice.getAsDouble();if(Double.isFinite(candidate)&&candidate>0){price=candidate;break;}}catch(RuntimeException ignored){}
  }
  if(!Double.isFinite(price)||price<=0){if(DirectionalVoiceGroup.isForecast(request.group))return null;if(request.members.isEmpty()&&memberFresh(request)){if(request.exposureStart!=null)request.spokenExposures.add(request.exposureStart);return IndonesianAlertSpeech.withTrendContext(request.message,request.trendContext);}return null;}
  boolean bull=request.group.contains("BULLISH");
  Set<String> frames=new LinkedHashSet<>();
  double target=Double.NaN;
  java.util.List<String> contexts=new java.util.ArrayList<>();
  for(VoiceRequest member:valid){
   request.spokenMembers.add(member);
   if(member.exposureStart!=null)request.spokenExposures.add(member.exposureStart);
   contexts.add(member.directionReason);
   if(member==request){for(String frame:request.frames){boolean child=false;for(VoiceRequest other:request.members)if(other.frames.contains(frame))child=true;if(!child)frames.add(frame);}}
   else frames.addAll(member.frames);
   target=DirectionalVoiceGroup.nearest(target,member.target,price,bull);
  }
  if(frames.isEmpty())return null;
  request.spokenFrames=frames.toString();
  android.util.Log.i("VoiceEngine","VOICE_GROUP_VALID_FRAMES="+frames+" original="+request.frames);
  if(DirectionalVoiceGroup.isForecast(request.group))return DirectionalVoiceGroup.forecastMessage(frames,bull,target);
  java.util.function.Supplier<String> context=null;
  for(VoiceRequest member:valid)if(member.trendContext!=null){context=member.trendContext;break;}
  return IndonesianAlertSpeech.withTrendContext(DirectionalVoiceGroup.message(frames,bull,price,target)+DirectionalVoiceGroup.contextSummary(contexts),context);
 }
 private boolean allowed(VoiceRequest request){
  if(request==null)return false;if(request.manual)return true;
  if(validMembers(request).isEmpty())return false;
  return categoryAllowed(request,true);
 }
 // The history ledger denotes accepted TTS requests. A pending-start recheck must not reject
 // the same request merely because its own acceptance wrote the M1/path key.
 private boolean categoryAllowed(VoiceRequest request,boolean checkHistory){
  if(closed||request==null)return false;
  if(request.manual)return true;
  SharedPreferences prefs=voicePreferences();
  if(request.zonePresence!=null)return NotificationSettings.zonePresenceVoiceEnabled(prefs);
  if(request.priceMonitoring&&!NotificationSettings.priceMonitoringEnabled(prefs))return false;
  if(request.prediction&&!NotificationSettings.predictionEnabled(prefs))return false;
  if(request.d1Hourly)return NotificationSettings.d1HourlyVoiceEnabled(prefs);
  if(request.m1Forecast!=null)return NotificationSettings.m1VoiceEnabled(prefs)&&request.m1Forecast.fresh(System.currentTimeMillis())&&(!checkHistory||!m1AlreadyAnnounced(request.m1Forecast.targetMinute));
  return request.path?NotificationSettings.pathVoiceEnabled(prefs)
      &&(!checkHistory||context.getSharedPreferences(PATH_VOICE_HISTORY,Context.MODE_PRIVATE).getLong(request.pathFrame,0L)<request.pathOpen)
      :prefs.getBoolean("voice_enabled",true);
 }
 private void enqueue(String s,boolean manual){enqueue(s,manual,()->true);}
 private void enqueue(String s,boolean manual,java.util.function.BooleanSupplier freshness){enqueue(s,manual,freshness,false);}
 private void enqueue(String s,boolean manual,java.util.function.BooleanSupplier freshness,boolean technical){enqueue(s,manual,freshness,technical,null);}
 private void enqueue(String s,boolean manual,java.util.function.BooleanSupplier freshness,boolean technical,java.util.function.LongConsumer exposureStart){enqueue(s,manual,freshness,technical,exposureStart,null);}
 private void enqueue(String s,boolean manual,java.util.function.BooleanSupplier freshness,boolean technical,java.util.function.LongConsumer exposureStart,java.util.function.Supplier<String> trendContext){enqueue(s,manual,freshness,technical,exposureStart,trendContext,false);}
 private void enqueue(String s,boolean manual,java.util.function.BooleanSupplier freshness,boolean technical,java.util.function.LongConsumer exposureStart,java.util.function.Supplier<String> trendContext,boolean monitoring){VoiceRequest request=new VoiceRequest(s,manual,freshness,technical);request.priceMonitoring=monitoring;request.exposureStart=exposureStart;request.trendContext=trendContext;submit(()->{if(!closed&&!initFailed){pruneQueue();if(!expiredBeforeStart(request)&&allowed(request)){queue.offer(request);queuedDepth=queue.size();android.util.Log.i("VoiceEngine","VOICE_QUEUE_DEPTH="+queue.size()+" technical="+request.technical);scheduleQueuePrune();playNext();}else android.util.Log.i("VoiceEngine","VOICE_NOT_QUEUED stale_or_disabled");}});}
 private boolean pruneScheduled;
 private final Runnable queuePruner=new Runnable(){public void run(){pruneScheduled=false;if(closed)return;pruneQueue();scheduleQueuePrune();}};
 private void pruneQueue(){int before=queue.size();queue.removeIf(q->expiredBeforeStart(q)||!allowed(q));queuedDepth=queue.size();int removed=before-queue.size();if(removed>0)android.util.Log.i("VoiceEngine","VOICE_QUEUE_PRUNED="+removed+" remaining="+queue.size());}
 private void scheduleQueuePrune(){if(!pruneScheduled&&!queue.isEmpty()&&!closed){pruneScheduled=true;handler.postDelayed(queuePruner,1000L);}}
 private static boolean expiredBeforeStart(VoiceRequest q){
  long now=android.os.SystemClock.elapsedRealtime();
  if(SmartVoiceQueue.queueAgeValid(q.technical,q.queuedAt,now))return false;
  if(q.isPrediction())for(VoiceRequest member:q.members)
   if(SmartVoiceQueue.queueAgeValid(member.technical,member.queuedAt,now))return false;
  return true;
 }
 private VoiceRequest pollPrioritized(){
  VoiceRequest best=SmartVoiceQueue.pick(queue,(candidate,current)->DirectionalVoiceGroup.preferGroup(candidate.group,candidate.frames,current.group,current.frames));
  if(best!=null){queue.remove(best);android.util.Log.i("VoiceEngine","VOICE_QUEUE_SELECTED lane="+best.lane()+" frames="+best.frames);}
  return best;
 }
 private boolean playbackRetryScheduled;
 private long playbackLeaseWaitAt;
 private void retryPlayback(){
  if(playbackRetryScheduled||closed)return;
  playbackRetryScheduled=true;
  handler.postDelayed(()->{playbackRetryScheduled=false;playNext();},100L);
 }
 private void playNext(){
  if(!ready||speaking||closed)return;
  pruneQueue();
  if(queue.isEmpty()){playbackLeaseWaitAt=0;playbackLease.release(this);return;}
  if(!playbackLease.acquire(this)){
   if(playbackLeaseWaitAt==0){playbackLeaseWaitAt=android.os.SystemClock.elapsedRealtime();android.util.Log.i("VoiceEngine","VOICE_LEASE_WAITING for active session");}
   retryPlayback();return;
  }
  if(playbackLeaseWaitAt>0){android.util.Log.i("VoiceEngine","VOICE_LEASE_WAIT_MS="+(android.os.SystemClock.elapsedRealtime()-playbackLeaseWaitAt));playbackLeaseWaitAt=0;}
  do{activeRequest=pollPrioritized();}while(activeRequest!=null&&(expiredBeforeStart(activeRequest)||!allowed(activeRequest)));
  queuedDepth=queue.size();
  if(activeRequest==null){playbackLease.release(this);return;}
  speaking=true;firstSpeechRequested=false;pass=1;firstDoneElapsed=0;playPass();
 }
 private void complete(String id,boolean success){
  if(closed||!speaking||!Objects.equals(activeId,id))return;
  clearVisual(id);
  SmartVoiceQueue.PendingStart start=pendingForecastStarts.remove(id);
  if(start!=null&&!start.started()){
   android.util.Log.i("VoiceEngine","VOICE_FORECAST_DONE_WITHOUT_VALID_START id="+id);
   success=false;
  }
  ttsRequestedAt.remove(id);ttsActualRequestedNs.remove(id);ttsFrameLabels.remove(id);ttsEnqueuedAt.remove(id);ttsExposureCallbacks.remove(id);
  activeId=null;
  long completedAt=android.os.SystemClock.elapsedRealtime();
  android.util.Log.i("VoiceEngine","TTS callback; pass="+pass+(activeRequest!=null&&activeRequest.singlePass()?"/1":"/2")+"; success="+success+"; elapsedMs="+completedAt);
  if(success)completedPassCount++;
  if(activeRequest!=null&&activeRequest.singlePass()){
   if(activeRequest.prayer)android.util.Log.i("RobotPrayer","ROBOT_PRAYER_COMPLETED success="+success);
   if(!success&&activeRequest.path)update("TTS gagal membaca prediksi jalur; antrean dilanjutkan.");
   finishSession();return;
  }
  if(success&&pass==1){firstDoneElapsed=completedAt;pass=2;awaitRepeat(activeRequest,completedAt);return;}
  if(!success)update("TTS gagal membaca alert; antrean dilanjutkan.");
  finishSession();
 }
 private void awaitRepeat(VoiceRequest request,long completedAt){
  if(closed||!speaking||activeRequest!=request||pass!=2||activeId!=null)return;
  if(!allowed(request)){android.util.Log.i("VoiceEngine","VOICE_REPEAT_CANCELLED_INVALID");finishSession();return;}
  long remaining=REPEAT_DELAY_MS-(android.os.SystemClock.elapsedRealtime()-completedAt);
  if(remaining<=0){playPass();return;}
  handler.postDelayed(()->awaitRepeat(request,completedAt),Math.min(250L,remaining));
 }
 private void finishSession(){if(activeId!=null){clearVisual(activeId);ttsRequestedAt.remove(activeId);ttsActualRequestedNs.remove(activeId);ttsFrameLabels.remove(activeId);ttsEnqueuedAt.remove(activeId);ttsExposureCallbacks.remove(activeId);pendingForecastStarts.remove(activeId);}activeId=null;if(activeRequest!=null&&activeRequest.prayer)robotPrayerPending=false;activeRequest=null;speaking=false;playbackLease.release(this);playNext();}
 private void playPass(){
  if(closed||tts==null||!allowed(activeRequest)){finishSession();return;}
  if((pass==1||activeRequest.isPrediction())&&expiredBeforeStart(activeRequest)){finishSession();return;}
  android.util.Log.i("VoiceEngine","ALERT_BELL_QUEUE_LATENCY_MS="+(android.os.SystemClock.elapsedRealtime()-activeRequest.queuedAt)+"; pass="+pass+" frames="+activeRequest.frames);
  refreshSavedVoice();
  final String id="xauusd-"+System.nanoTime();activeId=id;
  if(activeRequest.prayer||activeRequest.m1Forecast!=null||activeRequest.zonePresence!=null||activeRequest.d1Hourly){requestSpeech(id);return;}
  if(pass==2&&firstDoneElapsed>0){lastRepeatDelayMs=android.os.SystemClock.elapsedRealtime()-firstDoneElapsed;android.util.Log.i("VoiceEngine","Repeat delay before bell ms="+lastRepeatDelayMs+"; required="+REPEAT_DELAY_MS);}
  final long bellRequestedAt=android.os.SystemClock.elapsedRealtime();
  final boolean[] speechRequested={false};
  final Runnable startSpeech=()->{
   if(closed||tts==null||!Objects.equals(activeId,id)||speechRequested[0])return;
   speechRequested[0]=true;
   android.util.Log.i("VoiceEngine","BELL_REQUEST_TO_SPEECH_BOUNDARY_MS="+(android.os.SystemClock.elapsedRealtime()-bellRequestedAt)+" id="+id+" pass="+pass);
   requestSpeech(id);
  };
  android.util.Log.i("VoiceEngine","VOICE_QUEUE_TO_BELL_REQUEST_MS="+(bellRequestedAt-activeRequest.queuedAt)+" id="+id+" pass="+pass+" frames="+activeRequest.frames);
  boolean emergencyAccepted=playEmergencyBell(startSpeech);
  android.util.Log.i("VoiceEngine","BELL_REQUEST_SETUP_MS="+(android.os.SystemClock.elapsedRealtime()-bellRequestedAt));
  boolean bellAccepted=emergencyAccepted;
  if(bellAccepted){acceptedBellCount++;android.util.Log.i("VoiceEngine","Emergency Bell accepted; durationMs="+BELL_DURATION_MS);}

  if(!bellAccepted&&bell!=null)try{boolean started=bell.startTone(ToneGenerator.TONE_PROP_BEEP,BELL_DURATION_MS);if(started){acceptedBellCount++;bellAccepted=true;}android.util.Log.i("VoiceEngine","Bell requested; stream=MUSIC; accepted="+started);if(!started)android.util.Log.w("VoiceEngine","Bell playback rejected");}catch(RuntimeException e){android.util.Log.e("VoiceEngine","Bell playback failed",e);}else if(!bellAccepted)android.util.Log.w("VoiceEngine","Bell generator unavailable");
  if(emergencyAccepted){
   // Watchdog only: do not strand the voice queue if the device omits its marker.
   handler.postDelayed(()->{if(!speechRequested[0]&&Objects.equals(activeId,id)){android.util.Log.w("VoiceEngine","Emergency Bell completion marker missing");if(emergencyTrack!=null)try{emergencyTrack.stop();}catch(RuntimeException ignored){}startSpeech.run();}},Math.max(0L,BELL_DURATION_MS-(android.os.SystemClock.elapsedRealtime()-bellRequestedAt)));
  }else handler.postDelayed(startSpeech,bellAccepted?BELL_DURATION_MS:0L);
 }
 private void requestSpeech(String id){
   if(closed||tts==null||!Objects.equals(activeId,id))return;
   if(!allowed(activeRequest)||((pass==1||activeRequest.isPrediction())&&expiredBeforeStart(activeRequest))){finishSession();return;}
   android.util.Log.i("VoiceEngine",(activeRequest.prayer?"TTS requested for robot prayer; id=":"TTS requested at bell duration boundary; id=")+id+" elapsedMs="+android.os.SystemClock.elapsedRealtime()+"; session pass="+pass+(activeRequest.singlePass()?"/1":"/2"));
   if(pass==1)firstSpeechRequested=true;
   String spoken=speechMessage(activeRequest);
   if(spoken==null||!allowed(activeRequest)){finishSession();return;}
   if(pass==1&&activeRequest.group!=null)android.util.Log.i("VoiceEngine","VOICE_GROUP_QUEUE_TO_SPEECH_MS="+(android.os.SystemClock.elapsedRealtime()-activeRequest.queuedAt)+" members="+(1+activeRequest.members.size())+" queue="+queue.size());
   android.util.Log.i("VoiceEngine","ALERT_QUEUE_TO_TTS_REQUEST_MS="+(android.os.SystemClock.elapsedRealtime()-activeRequest.queuedAt)+" pass="+pass);
   ttsFrameLabels.put(id,activeRequest.spokenFrames+" pass="+pass);
   ttsEnqueuedAt.put(id,activeRequest.queuedAt);
   visualPending.put(id,spoken);
   if(pass==1&&!activeRequest.spokenExposures.isEmpty())ttsExposureCallbacks.put(id,new ArrayList<>(activeRequest.spokenExposures));
   if(activeRequest.isPrediction()){
    List<java.util.function.BooleanSupplier> checks=new ArrayList<>();
    for(VoiceRequest member:activeRequest.spokenMembers)checks.add(()->memberFresh(member)&&categoryAllowed(member,false));
    SmartVoiceQueue.PendingStart guard=new SmartVoiceQueue.PendingStart(checks);
    // Close the speech-building race before submission. No history/exposure for rejected text.
    if(guard.cancelIfInvalid()){finishSession();return;}
    pendingForecastStarts.put(id,guard);
    watchPendingForecast(id,guard);
   }
   ttsRequestedAt.put(id,android.os.SystemClock.elapsedRealtime());
   ttsActualRequestedNs.put(id,android.os.SystemClock.elapsedRealtimeNanos());
   if(tts.speak(spoken,TextToSpeech.QUEUE_FLUSH,null,id)==TextToSpeech.ERROR){update("TTS menolak pesan; periksa mesin dan data suara.");finishSession();}
   else {
     // Publish the volatile acceptance count only after first-pass history is visible.
     // SharedPreferences.apply updates the in-process map synchronously.
     if(activeRequest.path)
       context.getSharedPreferences(PATH_VOICE_HISTORY,Context.MODE_PRIVATE).edit().putLong(activeRequest.pathFrame,activeRequest.pathOpen).apply();
     if(activeRequest.m1Forecast!=null)
       context.getSharedPreferences(M1_VOICE_HISTORY,Context.MODE_PRIVATE).edit().putLong("M1",activeRequest.m1Forecast.targetMinute).apply();
     if(activeRequest.zonePresence!=null){
       android.util.Log.i("ZonePresenceVoice","ZONE_PRESENCE_TTS_ACCEPTED "+activeRequest.zonePresence.text());
       if(activeRequest.zonePresenceAccepted!=null)activeRequest.zonePresenceAccepted.run();
     }
     if(pass==1&&!activeRequest.prayer)recordHistory(spoken);
     acceptedPassCount++;
     // Some OEM TTS services accept a request but omit start/done callbacks.
     handler.postDelayed(()->{if(Objects.equals(activeId,id)&&ttsRequestedAt.containsKey(id))recoverMissingCallback(id,"START");},10000L);
     handler.postDelayed(()->{if(Objects.equals(activeId,id))recoverMissingCallback(id,"DONE");},activeRequest.prayer?RobotPrayer.completionTimeoutMs(spoken.length()):VoiceDeliveryPolicy.completionTimeoutMs(spoken.length()));
    }
 }
 private void watchPendingForecast(String id,SmartVoiceQueue.PendingStart guard){
  handler.postDelayed(()->{
   if(closed||!Objects.equals(activeId,id)||pendingForecastStarts.get(id)!=guard)return;
   if(guard.cancelIfInvalid()||guard.cancelled()){cancelPendingForecast(id);return;}
   if(guard.waiting())watchPendingForecast(id,guard);
  },125L);
 }
 private void cancelPendingForecast(String id){
  if(closed||!Objects.equals(activeId,id))return;
  SmartVoiceQueue.PendingStart guard=pendingForecastStarts.get(id);
  if(guard==null||!guard.cancelled())return;
  android.util.Log.i("VoiceEngine","VOICE_FORECAST_CANCELLED_BEFORE_START id="+id);
  // No exposure/visual callback for expired text. Continue the queue even if OEM omits onStop.
  clearVisual(id);ttsExposureCallbacks.remove(id);
  try{if(tts!=null)tts.stop();}catch(RuntimeException ignored){}
  finishSession();
 }
 private void recoverMissingCallback(String id,String phase){
  if(closed||!Objects.equals(activeId,id))return;
  android.util.Log.w("VoiceEngine","VOICE_CALLBACK_TIMEOUT "+phase+" id="+id);
  try{if(tts!=null)tts.stop();}catch(RuntimeException e){android.util.Log.w("VoiceEngine","TTS stop after timeout failed",e);}
  complete(id,false);
 }
 private boolean prepareEmergencyBell(){
  if(emergencyTrack!=null)return true;
  long started=android.os.SystemClock.elapsedRealtime();
  try{
   short[] pcm=EmergencyBell.pcm();
   emergencyTrack=new android.media.AudioTrack(AudioManager.STREAM_MUSIC,EmergencyBell.RATE,android.media.AudioFormat.CHANNEL_OUT_MONO,android.media.AudioFormat.ENCODING_PCM_16BIT,pcm.length*2,android.media.AudioTrack.MODE_STATIC);
   if(emergencyTrack.getState()==android.media.AudioTrack.STATE_UNINITIALIZED||emergencyTrack.write(pcm,0,pcm.length)!=pcm.length||emergencyTrack.getState()!=android.media.AudioTrack.STATE_INITIALIZED){emergencyTrack.release();emergencyTrack=null;return false;}
   android.util.Log.i("VoiceEngine","BELL_PREPARE_MS="+(android.os.SystemClock.elapsedRealtime()-started));return true;
  }catch(RuntimeException e){if(emergencyTrack!=null){emergencyTrack.release();emergencyTrack=null;}android.util.Log.w("VoiceEngine","Bell preparation failed",e);return false;}
 }
 private boolean playEmergencyBell(Runnable completed){
  try{
   boolean prepared=emergencyTrack!=null;
   if(!prepareEmergencyBell())return false;
   if(prepared&&emergencyTrack.getPlayState()!=android.media.AudioTrack.PLAYSTATE_STOPPED)emergencyTrack.stop();
   if(prepared&&emergencyTrack.reloadStaticData()!=android.media.AudioTrack.SUCCESS)return false;
   emergencyTrack.setPlaybackPositionUpdateListener(new android.media.AudioTrack.OnPlaybackPositionUpdateListener(){
    public void onMarkerReached(android.media.AudioTrack track){completed.run();}
    public void onPeriodicNotification(android.media.AudioTrack track){}
   },handler);
   if(emergencyTrack.setNotificationMarkerPosition(EmergencyBell.RATE*BELL_DURATION_MS/1000)!=android.media.AudioTrack.SUCCESS)return false;
   emergencyTrack.play();return emergencyTrack.getPlayState()==android.media.AudioTrack.PLAYSTATE_PLAYING;
  }catch(RuntimeException e){android.util.Log.w("VoiceEngine","Emergency Bell failed; using standard fallback",e);if(emergencyTrack!=null){emergencyTrack.release();emergencyTrack=null;}return false;}
 }
 private void recordHistory(String message){
  SharedPreferences prefs=context.getSharedPreferences("voice_history",Context.MODE_PRIVATE);
  String old=prefs.getString("entries","");
  String[] rows=old.isEmpty()?new String[0]:old.split("\\n");
  StringBuilder out=new StringBuilder();
  for(int i=Math.max(0,rows.length-49);i<rows.length;i++){if(out.length()>0)out.append('\n');out.append(rows[i]);}
  if(out.length()>0)out.append('\n');
  out.append(java.text.DateFormat.getDateTimeInstance().format(new Date())).append(" | ").append(message);
  prefs.edit().putString("entries",out.toString()).apply();
 }
 private void update(String s){status=s;if(listener!=null)listener.onVoiceStatus(s);}
 public void shutdown(){closed=true;voicePreferences().unregisterOnSharedPreferenceChangeListener(candlePathVoiceListener);robotPrayerPending=false;synchronized(visualLock){for(String id:new java.util.ArrayList<>(visualPending.keySet()))clearVisual(id);}handler.removeCallbacksAndMessages(null);queue.clear();ttsRequestedAt.clear();ttsActualRequestedNs.clear();ttsFrameLabels.clear();ttsEnqueuedAt.clear();ttsExposureCallbacks.clear();pendingForecastStarts.clear();if(emergencyTrack!=null){emergencyTrack.release();emergencyTrack=null;}if(bell!=null)bell.release();try{if(tts!=null){tts.stop();tts.shutdown();tts=null;}}finally{playbackLease.release(this);}}
}
