package com.xauusdpro99.data.prediction;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.voice.VoiceEngine;
import com.xauusdpro99.notification.NotificationSettings;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.prediction.CandlePathEngine.*;

@RunWith(AndroidJUnit4.class)
public class CandlePathVoiceInstrumentTest {
    @Test public void speaksBothZonesOnceAndRejectsStaleRequest(){
        android.app.Instrumentation instrument=InstrumentationRegistry.getInstrumentation();
        Context c=instrument.getTargetContext();
        SharedPreferences settings=c.getSharedPreferences("notification_settings",Context.MODE_PRIVATE),
            history=c.getSharedPreferences("voice_history",Context.MODE_PRIVATE);
        boolean existed=settings.contains("voice_enabled"),was=settings.getBoolean("voice_enabled",true);
        boolean hadPathVoice=settings.contains(NotificationSettings.PATH_VOICE);
        boolean oldPathVoice=settings.getBoolean(NotificationSettings.PATH_VOICE,false);
        String oldHistory=history.getString("entries",null);
        SharedPreferences announced=c.getSharedPreferences(VoiceEngine.PATH_VOICE_HISTORY,Context.MODE_PRIVATE);
        boolean hadAnnounced=announced.contains("M5");
        long oldAnnounced=announced.getLong("M5",0L);
        assertTrue(announced.edit().remove("M5").commit());
        assertTrue(settings.edit().putBoolean("voice_enabled",true).putBoolean(NotificationSettings.PATH_VOICE,false).commit());
        AtomicReference<VoiceEngine> ref=new AtomicReference<>();
        try{
            instrument.runOnMainSync(()->ref.set(new VoiceEngine(c,status->android.util.Log.i("CandlePathVoiceTest",status))));
            VoiceEngine voice=ref.get();
            long deadline=SystemClock.elapsedRealtime()+30000;
            while(!voice.isReady()&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(100);
            assertTrue("Actual Indonesian TTS not ready",voice.isReady());
            long open=1_800_000L,lock=open+4000;
            java.util.List<Quote> ticks=new java.util.ArrayList<>();
            double[] quotes={99.65,99.74,99.85,99.90,100};
            for(int i=0;i<quotes.length;i++)ticks.add(new Quote(open+i*1000,open+i*1000,quotes[i]));
            // V1 would announce down first. The same live tape must make V2 say up first.
            Plan p=selectOrdered(CandleTimeframe.M5,open,lock,4,ticks.get(4),
                  Arrays.asList(new Zone(true,98,99,open),new Zone(false,101,102,open)),ticks,DOWN);
            assertNotNull(p);
            assertFalse(p.downFirst);
            CandlePathVoice message=new CandlePathVoice(p,1);
            int accepted=voice.getAcceptedPassCount(),completed=voice.getCompletedPassCount();
            assertFalse(NotificationSettings.pathVoiceEnabled(settings));
            int bells=voice.getAcceptedBellCount();
            voice.speakCandlePath(message,()->true);
            instrument.waitForIdleSync();
            assertEquals(bells,voice.getAcceptedBellCount());
            assertEquals(accepted,voice.getAcceptedPassCount());
            assertTrue(settings.edit().putBoolean("voice_enabled",false).remove(NotificationSettings.PATH_VOICE).commit());
            assertFalse(NotificationSettings.pathVoiceEnabled(settings));
            assertTrue(settings.edit().putBoolean(NotificationSettings.PATH_VOICE,true).commit());
            assertTrue(NotificationSettings.pathVoiceEnabled(settings));
            voice.speakAlert("NEWS_ALERT","NEWS",Double.NaN,"JANGAN DIBACA","INFO",true);
            instrument.waitForIdleSync();
            assertEquals(bells,voice.getAcceptedBellCount());
            voice.speakCandlePath(message,()->false);
            voice.speakCandlePath(message,()->true);
            deadline=SystemClock.elapsedRealtime()+35000;
            while(!message.message().equals(VoiceEngine.visualSpeechText())&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(50);
            assertEquals(message.message(),VoiceEngine.visualSpeechText());
            assertTrue(message.message().contains("naik dulu"));
            assertTrue(message.message().contains("lalu turun"));
            android.util.Log.i("CandlePathVoiceTest","CANDLE_PATH_V2_REVERSED_ORDER_ACTUAL_SPEECH_VERIFIED");
            deadline=SystemClock.elapsedRealtime()+70000;
            while(voice.getCompletedPassCount()==completed&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(100);
            assertEquals(completed+1,voice.getCompletedPassCount());
            voice.speakCandlePath(message,()->true);
            instrument.waitForIdleSync();
            SystemClock.sleep(3500);
            assertEquals(accepted+1,voice.getAcceptedPassCount());
            assertEquals(open,announced.getLong("M5",0L));
            assertTrue(voice.getLastTtsStartLatencyMs()>=0);
            android.util.Log.i("CandlePathVoiceTest","PATH_VOICE_SINGLE_SWITCH_ISOLATION_VERIFIED");
            // The same candle cannot produce both a spoken path and a fallback status.
            voice.speakCandlePathStatus(new CandlePathAudit.RolloverStatus(CandleTimeframe.M5,open,1),()->true);
            instrument.waitForIdleSync();
            assertEquals(accepted+1,voice.getAcceptedPassCount());
            long next=open+CandleTimeframe.M5.durationMs;
            CandlePathAudit.RolloverStatus unavailable=new CandlePathAudit.RolloverStatus(CandleTimeframe.M5,next,1);
            voice.speakCandlePathStatus(unavailable,()->true);
            voice.speakCandlePathStatus(unavailable,()->true);
            deadline=SystemClock.elapsedRealtime()+40000;
            while(voice.getCompletedPassCount()<completed+2&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(100);
            assertEquals(completed+2,voice.getCompletedPassCount());
            assertEquals(accepted+2,voice.getAcceptedPassCount());
            assertEquals(next,announced.getLong("M5",0L));
            assertTrue(history.getString("entries","").contains("Belum ada prediksi jalur dua arah yang valid untuk dibacakan."));
            android.util.Log.i("CandlePathVoiceTest","PATH_NEW_CANDLE_STATUS_AND_DEDUP_VERIFIED");
            verifyMarketPopupPolicy(settings);
            android.util.Log.i("CandlePathVoiceTest","PATH_VOICE_TWO_ZONES_SINGLE_ACTUAL_TTS_AND_STALE_SKIP_VERIFIED");
        }finally{
            if(ref.get()!=null)instrument.runOnMainSync(ref.get()::shutdown);
            if(existed)settings.edit().putBoolean("voice_enabled",was).commit();else settings.edit().remove("voice_enabled").commit();
            if(hadPathVoice)settings.edit().putBoolean(NotificationSettings.PATH_VOICE,oldPathVoice).commit();
            else settings.edit().remove(NotificationSettings.PATH_VOICE).commit();
            if(hadAnnounced)announced.edit().putLong("M5",oldAnnounced).commit();
            else announced.edit().remove("M5").commit();
            if(oldHistory==null)history.edit().remove("entries").commit();else history.edit().putString("entries",oldHistory).commit();
        }
    }
    private void verifyMarketPopupPolicy(SharedPreferences settings){
        final String monitor=NotificationSettings.PRICE_MONITOR_POPUP,visual="notifications_enabled";
        boolean hadMonitor=settings.contains(monitor),oldMonitor=settings.getBoolean(monitor,true);
        boolean hadVisual=settings.contains(visual),oldVisual=settings.getBoolean(visual,true);
        try{
            assertTrue(settings.edit().putBoolean(visual,true).remove(monitor).commit());
            assertTrue(NotificationSettings.marketPopupEnabled(settings,false));
            assertTrue(settings.edit().putBoolean(monitor,false).commit());
            assertFalse(NotificationSettings.marketPopupEnabled(settings,false));
            assertTrue(NotificationSettings.marketPopupEnabled(settings,true));
            assertTrue(NotificationSettings.pathVoiceEnabled(settings));
            assertTrue(settings.edit().putBoolean(monitor,true).commit());
            assertTrue(NotificationSettings.marketPopupEnabled(settings,false));
            assertTrue(settings.edit().putBoolean(visual,false).commit());
            assertFalse(NotificationSettings.marketPopupEnabled(settings,false));
            assertFalse(NotificationSettings.marketPopupEnabled(settings,true));
            assertTrue(NotificationSettings.pathVoiceEnabled(settings));
            android.util.Log.i("CandlePathVoiceTest","PRICE_MONITOR_POPUP_INDEPENDENT_POLICY_VERIFIED");
        }finally{
            SharedPreferences.Editor restore=settings.edit();
            if(hadMonitor)restore.putBoolean(monitor,oldMonitor);else restore.remove(monitor);
            if(hadVisual)restore.putBoolean(visual,oldVisual);else restore.remove(visual);
            restore.commit();
        }
    }
}
