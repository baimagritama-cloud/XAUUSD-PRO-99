package com.xauusdpro99.voice;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.xauusdpro99.monitoring.MarketMonitoringService;
import com.xauusdpro99.notification.NotificationSettings;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class M1ForecastVoiceInstrumentTest{
 @Test public void enabledM1SpeaksPreviewOnceWithoutBellOrPriceVoice(){
  android.app.Instrumentation instrument=InstrumentationRegistry.getInstrumentation();
  Context c=instrument.getTargetContext();
  SharedPreferences settings=NotificationSettings.open(c);
  SharedPreferences state=c.getSharedPreferences(VoiceEngine.M1_VOICE_HISTORY,Context.MODE_PRIVATE);
  SharedPreferences history=c.getSharedPreferences("voice_history",Context.MODE_PRIVATE);
  boolean hadM1=settings.contains(NotificationSettings.M1_VOICE),oldM1=settings.getBoolean(NotificationSettings.M1_VOICE,false);
  boolean hadPrice=settings.contains("voice_enabled"),oldPrice=settings.getBoolean("voice_enabled",true);
  boolean hadPath=settings.contains(NotificationSettings.PATH_VOICE),oldPath=settings.getBoolean(NotificationSettings.PATH_VOICE,false);
  boolean hadPrediction=settings.contains(NotificationSettings.PREDICTION_NOTIFICATIONS),oldPrediction=settings.getBoolean(NotificationSettings.PREDICTION_NOTIFICATIONS,true);
  boolean hadState=state.contains("M1");long oldState=state.getLong("M1",0);
  String oldHistory=history.getString("entries",null);
  MarketMonitoringService.stop(c);
  long stopDeadline=SystemClock.elapsedRealtime()+10000;
  while(MarketMonitoringService.isActive()&&SystemClock.elapsedRealtime()<stopDeadline)SystemClock.sleep(100);
  assertFalse(MarketMonitoringService.isActive());
  assertTrue(state.edit().remove("M1").commit());
  assertTrue(settings.edit().putBoolean("voice_enabled",false)
        .putBoolean(NotificationSettings.PATH_VOICE,false).putBoolean(NotificationSettings.M1_VOICE,false).putBoolean(NotificationSettings.PREDICTION_NOTIFICATIONS,true).commit());
  AtomicReference<VoiceEngine> ref=new AtomicReference<>();
  try{
   instrument.runOnMainSync(()->ref.set(new VoiceEngine(c,status->android.util.Log.i("M1VoiceTest",status))));
   VoiceEngine voice=ref.get();
   long deadline=SystemClock.elapsedRealtime()+30000;
   while(!voice.isReady()&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(100);
   assertTrue(voice.isReady());
   int starts=voice.getAcceptedPassCount(),done=voice.getCompletedPassCount(),bells=voice.getAcceptedBellCount();
   long now=System.currentTimeMillis(),next=now-Math.floorMod(now,60000L)+60000L;
   if(next-now<4600L)next+=60000L;
   for(long remaining=next-5000L-System.currentTimeMillis();remaining>0;remaining=next-5000L-System.currentTimeMillis())SystemClock.sleep(Math.min(250L,remaining));
   M1ForecastVoiceMessage estimate=new M1ForecastVoiceMessage(next,true,"bearish",3590.25);
   voice.speakM1Forecast(estimate,()->true);instrument.waitForIdleSync();
   assertEquals(starts,voice.getAcceptedPassCount());
   assertTrue(settings.edit().putBoolean(NotificationSettings.M1_VOICE,true).commit());
   assertTrue(settings.edit().putBoolean(NotificationSettings.PREDICTION_NOTIFICATIONS,false).commit());
   assertTrue(NotificationSettings.m1VoicePreferenceEnabled(settings));
   assertFalse(NotificationSettings.m1VoiceEnabled(settings));
   voice.speakM1Forecast(estimate,()->true);instrument.waitForIdleSync();
   assertEquals("Prediction category OFF blocks actual M1 voice",starts,voice.getAcceptedPassCount());
   assertTrue(settings.edit().putBoolean(NotificationSettings.PREDICTION_NOTIFICATIONS,true).commit());
   assertTrue(NotificationSettings.m1VoiceEnabled(settings));
   android.util.Log.i("M1VoiceTest","PREDICTION_MASTER_MUTE_RESTORE_M1_PREF_VERIFIED");
   assertFalse(NotificationSettings.pathVoiceEnabled(settings));
   voice.speakAlert("NEWS_ALERT","NEWS",Double.NaN,"JANGAN DIBACA","INFO",true);
   voice.speakM1Forecast(new M1ForecastVoiceMessage(next-60000L,true,"bullish",3600),()->true);
   voice.speakM1Forecast(new M1ForecastVoiceMessage(next,true,"bearish",Double.NaN),()->true);
   voice.speakM1Forecast(estimate,()->false);
   voice.speakM1Forecast(estimate,()->true);
   voice.speakM1Forecast(estimate,()->true);
   deadline=SystemClock.elapsedRealtime()+30000;
   while(voice.getCompletedPassCount()==done&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(100);
   assertEquals(done+1,voice.getCompletedPassCount());
   assertEquals(starts+1,voice.getAcceptedPassCount());
   assertEquals(bells,voice.getAcceptedBellCount());
   assertTrue(voice.getLastTtsStartLatencyMs()>=0);
   assertEquals(next,state.getLong("M1",0));
   assertEquals("M satu turun ke 3590,25",estimate.text());
   assertTrue(history.getString("entries","").contains(estimate.text()));
   voice.speakM1Forecast(new M1ForecastVoiceMessage(next,false,"bullish",3600),()->true);
   instrument.waitForIdleSync();
   assertEquals(starts+1,voice.getAcceptedPassCount());
   assertTrue(settings.edit().putBoolean(NotificationSettings.M1_VOICE,false).commit());
   assertFalse(NotificationSettings.m1VoiceEnabled(settings));
   assertFalse(settings.getBoolean("voice_enabled",true));
   android.util.Log.i("M1VoiceTest","M1_PREVIEW_SHORT_DIRECT_ACTUAL_TTS_SINGLE_SWITCH_NO_BELL_DEDUP_VERIFIED");
  }finally{
   if(ref.get()!=null)instrument.runOnMainSync(ref.get()::shutdown);
   SharedPreferences.Editor e=settings.edit();
   if(hadM1)e.putBoolean(NotificationSettings.M1_VOICE,oldM1);else e.remove(NotificationSettings.M1_VOICE);
   if(hadPrice)e.putBoolean("voice_enabled",oldPrice);else e.remove("voice_enabled");
   if(hadPath)e.putBoolean(NotificationSettings.PATH_VOICE,oldPath);else e.remove(NotificationSettings.PATH_VOICE);
   if(hadPrediction)e.putBoolean(NotificationSettings.PREDICTION_NOTIFICATIONS,oldPrediction);else e.remove(NotificationSettings.PREDICTION_NOTIFICATIONS);
   e.commit();
   if(hadState)state.edit().putLong("M1",oldState).commit();else state.edit().remove("M1").commit();
   if(oldHistory==null)history.edit().remove("entries").commit();else history.edit().putString("entries",oldHistory).commit();
  }
 }
}
