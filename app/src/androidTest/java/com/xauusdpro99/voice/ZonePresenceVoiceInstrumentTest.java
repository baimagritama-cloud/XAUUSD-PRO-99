package com.xauusdpro99.voice;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.monitoring.MarketMonitoringService;
import com.xauusdpro99.notification.NotificationSettings;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class ZonePresenceVoiceInstrumentTest{
 @Test public void independentSwitchSpeaksGroupedZoneOnceWithoutBell(){
  android.app.Instrumentation instrument=InstrumentationRegistry.getInstrumentation();
  Context c=instrument.getTargetContext();
  SharedPreferences settings=NotificationSettings.open(c);
  SharedPreferences history=c.getSharedPreferences("voice_history",Context.MODE_PRIVATE);
  String key=NotificationSettings.ZONE_PRESENCE_VOICE;
  String[] keys={key,"voice_enabled",NotificationSettings.M1_VOICE,NotificationSettings.PATH_VOICE,NotificationSettings.PRICE_MONITOR_NOTIFICATIONS,NotificationSettings.PREDICTION_NOTIFICATIONS,NotificationSettings.D1_HOURLY_VOICE};
  boolean[] had=new boolean[keys.length],old=new boolean[keys.length];
  for(int i=0;i<keys.length;i++){had[i]=settings.contains(keys[i]);old[i]=settings.getBoolean(keys[i],false);}
  String oldHistory=history.getString("entries",null);
  MarketMonitoringService.stop(c);
  long deadline=SystemClock.elapsedRealtime()+10000;
  while(MarketMonitoringService.isActive()&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(100);
  assertFalse(MarketMonitoringService.isActive());
  SharedPreferences.Editor mute=settings.edit();for(String k:keys)mute.putBoolean(k,false);assertTrue(mute.commit());
  AtomicReference<VoiceEngine> ref=new AtomicReference<>();
  try{
   instrument.runOnMainSync(()->ref.set(new VoiceEngine(c,status->android.util.Log.i("ZonePresenceVoiceTest",status))));
   VoiceEngine voice=ref.get();
   deadline=SystemClock.elapsedRealtime()+30000;
   while(!voice.isReady()&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(100);
   assertTrue(voice.isReady());
   int starts=voice.getAcceptedPassCount(),done=voice.getCompletedPassCount(),bells=voice.getAcceptedBellCount();
   int mask=(1<<CandleTimeframe.M5.ordinal())|(1<<CandleTimeframe.M15.ordinal());
   ZonePresenceSpeech message=new ZonePresenceSpeech(false,mask,1);
   AtomicInteger accepted=new AtomicInteger();
   voice.speakZonePresence(message,()->true,accepted::incrementAndGet);instrument.waitForIdleSync();
   assertEquals(starts,voice.getAcceptedPassCount());
   assertTrue(settings.edit().putBoolean(key,true).commit());
   assertTrue(NotificationSettings.zonePresenceVoiceEnabled(settings));
   assertFalse(settings.getBoolean("voice_enabled",true));
   assertFalse(NotificationSettings.m1VoiceEnabled(settings));assertFalse(NotificationSettings.pathVoiceEnabled(settings));
   assertTrue(settings.edit().putBoolean("voice_enabled",true).commit());
   assertFalse(NotificationSettings.marketVoiceEnabled(settings,false));
   assertTrue(NotificationSettings.marketVoiceEnabled(settings,true));
   voice.speakAlert("EMA_CROSS","M5",3590.25,"JANGAN DIBACA","INFO",true);
   instrument.waitForIdleSync();
   assertEquals("Price monitoring category OFF blocks actual voice",starts,voice.getAcceptedPassCount());
   assertTrue(settings.edit().putBoolean("voice_enabled",false).commit());
   voice.speakAlert("NEWS_ALERT","NEWS",Double.NaN,"JANGAN DIBACA","INFO",true);
   voice.speakZonePresence(message,()->false,accepted::incrementAndGet);
   voice.speakZonePresence(message,()->true,accepted::incrementAndGet);
   deadline=SystemClock.elapsedRealtime()+30000;
   while(voice.getCompletedPassCount()==done&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(100);
   assertEquals(starts+1,voice.getAcceptedPassCount());assertEquals(done+1,voice.getCompletedPassCount());
   assertEquals(1,accepted.get());assertEquals(bells,voice.getAcceptedBellCount());
   assertTrue(voice.getLastTtsStartLatencyMs()>=0);
   assertEquals("Sekarang harga berada di area demand M5 dan M15.",message.text());
   assertTrue(history.getString("entries","").contains(IndonesianAlertSpeech.normalize(message.text())));
   assertTrue(settings.edit().putBoolean(key,false).commit());
   voice.speakZonePresence(new ZonePresenceSpeech(true,1<<CandleTimeframe.H4.ordinal(),2),()->true,accepted::incrementAndGet);
   instrument.waitForIdleSync();assertEquals(starts+1,voice.getAcceptedPassCount());assertEquals(1,accepted.get());
   assertFalse(settings.getBoolean("voice_enabled",true));assertFalse(NotificationSettings.m1VoiceEnabled(settings));
   android.util.Log.i("ZonePresenceVoiceTest","PRICE_MONITOR_MUTE_ZONE_VOICE_INDEPENDENT_VERIFIED");
   android.util.Log.i("ZonePresenceVoiceTest","ZONE_PRESENCE_GROUPED_DIRECT_SINGLE_PASS_INDEPENDENT_SWITCH_NO_BELL_VERIFIED");
   // Synthetic voice fixture only, not a forecast presented to the real market.
   String daily="Prediksi harian pukul sembilan sampai sepuluh. Potensi naik. Volatilitas sedang.";
   assertTrue(settings.edit().putBoolean(NotificationSettings.D1_HOURLY_VOICE,true).commit());
   assertFalse(NotificationSettings.d1HourlyVoiceEnabled(settings)); // prediction master remains OFF
   voice.speakD1Hourly(daily,()->true);instrument.waitForIdleSync();
   assertEquals(starts+1,voice.getAcceptedPassCount());
   assertTrue(settings.edit().putBoolean(NotificationSettings.PREDICTION_NOTIFICATIONS,true).putBoolean(NotificationSettings.D1_HOURLY_VOICE,false).commit());
   voice.speakD1Hourly(daily,()->true);instrument.waitForIdleSync();
   assertEquals(starts+1,voice.getAcceptedPassCount());
   assertTrue(settings.edit().putBoolean(NotificationSettings.D1_HOURLY_VOICE,true).commit());
   voice.speakD1Hourly(daily,()->false);
   voice.speakD1Hourly(daily,()->true);
   deadline=SystemClock.elapsedRealtime()+30000;
   while(voice.getCompletedPassCount()<done+2&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(100);
   assertEquals(starts+2,voice.getAcceptedPassCount());assertEquals(done+2,voice.getCompletedPassCount());
   assertEquals(bells,voice.getAcceptedBellCount());
   assertTrue(history.getString("entries","").contains("Volatilitas sedang"));
   android.util.Log.i("D1HourlyForecastTest","D1_HOURLY_TTS_CATEGORY_MUTE_SINGLE_PASS_VERIFIED");
  }finally{
   if(ref.get()!=null)instrument.runOnMainSync(ref.get()::shutdown);
   SharedPreferences.Editor restore=settings.edit();
   for(int i=0;i<keys.length;i++)if(had[i])restore.putBoolean(keys[i],old[i]);else restore.remove(keys[i]);
   assertTrue(restore.commit());
   if(oldHistory==null)history.edit().remove("entries").commit();else history.edit().putString("entries",oldHistory).commit();
  }
 }
}
