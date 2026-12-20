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
        boolean hadPath=settings.contains(NotificationSettings.PATH_ENABLED);
        boolean hadMode=settings.contains(NotificationSettings.PATH_AUDIT_ONLY);
        boolean oldPath=NotificationSettings.pathEnabled(settings);
        boolean oldMode=settings.getBoolean(NotificationSettings.PATH_AUDIT_ONLY,false);
        String oldHistory=history.getString("entries",null);
        assertTrue(settings.edit().putBoolean("voice_enabled",true).commit());
        AtomicReference<VoiceEngine> ref=new AtomicReference<>();
        try{
            instrument.runOnMainSync(()->ref.set(new VoiceEngine(c,status->android.util.Log.i("CandlePathVoiceTest",status))));
            VoiceEngine voice=ref.get();
            long deadline=SystemClock.elapsedRealtime()+30000;
            while(!voice.isReady()&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(100);
            assertTrue("Actual Indonesian TTS not ready",voice.isReady());
            long open=1_800_000L,lock=open+500;
            Plan p=select(CandleTimeframe.M5,open,lock,true,4,new Quote(lock,lock,100),Arrays.asList(new Zone(true,98,99,open),new Zone(false,101,102,open)));
            assertNotNull(p);
            CandlePathVoice message=new CandlePathVoice(p,1);
            int accepted=voice.getAcceptedPassCount(),completed=voice.getCompletedPassCount();
            int bells=voice.getAcceptedBellCount();
            NotificationSettings.setPathEnabled(settings,false);
            assertFalse(NotificationSettings.pathEnabled(settings));
            assertFalse(NotificationSettings.pathAuditOnly(settings));
            assertTrue(NotificationSettings.automaticVoiceEnabled(settings,false));
            voice.speakCandlePath(message,()->true);
            instrument.waitForIdleSync();
            assertEquals(accepted,voice.getAcceptedPassCount());
            assertEquals(bells,voice.getAcceptedBellCount());
            NotificationSettings.setPathEnabled(settings,true);
            NotificationSettings.setPathAuditOnly(settings,true);
            assertTrue(NotificationSettings.pathAuditOnly(settings));
            assertFalse(NotificationSettings.automaticVoiceEnabled(settings,false));
            voice.speakAlert("NEWS_ALERT","NEWS",Double.NaN,"JANGAN DIBACA","INFO",true);
            instrument.waitForIdleSync();
            assertEquals(accepted,voice.getAcceptedPassCount());
            assertEquals(bells,voice.getAcceptedBellCount());
            voice.speakCandlePath(message,()->false);
            voice.speakCandlePath(message,()->true);
            deadline=SystemClock.elapsedRealtime()+35000;
            while(!message.message().equals(VoiceEngine.visualSpeechText())&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(50);
            assertEquals(message.message(),VoiceEngine.visualSpeechText());
            deadline=SystemClock.elapsedRealtime()+70000;
            while(voice.getCompletedPassCount()==completed&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(100);
            assertEquals(completed+1,voice.getCompletedPassCount());
            SystemClock.sleep(3500);
            assertEquals(accepted+1,voice.getAcceptedPassCount());
            assertTrue(voice.getLastTtsStartLatencyMs()>=0);
            NotificationSettings.setPathAuditOnly(settings,false);
            assertTrue(NotificationSettings.automaticVoiceEnabled(settings,false));
            assertTrue(NotificationSettings.automaticVoiceEnabled(settings,true));
            android.util.Log.i("CandlePathVoiceTest","PATH_AUDIT_ONLY_ISOLATION_VERIFIED");
            android.util.Log.i("CandlePathVoiceTest","PATH_VOICE_TWO_ZONES_SINGLE_ACTUAL_TTS_AND_STALE_SKIP_VERIFIED");
        }finally{
            if(ref.get()!=null)instrument.runOnMainSync(ref.get()::shutdown);
            if(existed)settings.edit().putBoolean("voice_enabled",was).commit();else settings.edit().remove("voice_enabled").commit();
            SharedPreferences.Editor restore=settings.edit();
            if(hadPath)restore.putBoolean(NotificationSettings.PATH_ENABLED,oldPath);else restore.remove(NotificationSettings.PATH_ENABLED);
            if(hadMode)restore.putBoolean(NotificationSettings.PATH_AUDIT_ONLY,oldMode);else restore.remove(NotificationSettings.PATH_AUDIT_ONLY);
            restore.commit();
            if(oldHistory==null)history.edit().remove("entries").commit();else history.edit().putString("entries",oldHistory).commit();
        }
    }
}
