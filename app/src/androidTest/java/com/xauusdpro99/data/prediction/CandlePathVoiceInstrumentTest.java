package com.xauusdpro99.data.prediction;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.voice.VoiceEngine;
import com.xauusdpro99.notification.NotificationSettings;
import com.xauusdpro99.notification.CandlePathPopup;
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
            long open=1_800_000L,lock=open+500;
            Plan p=select(CandleTimeframe.M5,open,lock,true,4,new Quote(lock,lock,100),Arrays.asList(new Zone(true,98,99,open),new Zone(false,101,102,open)));
            assertNotNull(p);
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
            deadline=SystemClock.elapsedRealtime()+70000;
            while(voice.getCompletedPassCount()==completed&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(100);
            assertEquals(completed+1,voice.getCompletedPassCount());
            voice.speakCandlePath(message,()->true);
            instrument.waitForIdleSync();
            SystemClock.sleep(3500);
            assertEquals(accepted+1,voice.getAcceptedPassCount());
            assertEquals(lock-500,announced.getLong("M5",0L));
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
            verifyPopup(instrument,c,settings);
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
    private void verifyPopup(android.app.Instrumentation instrument,Context c,SharedPreferences settings){
        boolean hadPopup=settings.contains(NotificationSettings.PATH_POPUP),oldPopup=NotificationSettings.pathPopupEnabled(settings);
        SharedPreferences shown=c.getSharedPreferences(CandlePathPopup.HISTORY,Context.MODE_PRIVATE);
        String frame="M15";
        boolean hadShown=shown.contains(frame);
        long oldShown=shown.getLong(frame,0L);
        android.app.NotificationManager manager=(android.app.NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        try{
            if(android.os.Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
                instrument.getUiAutomation().grantRuntimePermission(c.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);
            long now=System.currentTimeMillis();
            long open=now-Math.floorMod(now,CandleTimeframe.M15.durationMs);
            if(now-open>=CandleTimeframe.M15.durationMs-2500)SystemClock.sleep(2600);
            now=System.currentTimeMillis();open=now-Math.floorMod(now,CandleTimeframe.M15.durationMs);
            CandlePathAudit.RolloverStatus status=new CandlePathAudit.RolloverStatus(CandleTimeframe.M15,open,1L);
            assertTrue(shown.edit().remove(frame).commit());
            assertTrue(settings.edit().putBoolean(NotificationSettings.PATH_POPUP,false).putBoolean(NotificationSettings.PATH_VOICE,false).commit());
            assertFalse(CandlePathPopup.showStatus(c,status));
            assertTrue(settings.edit().putBoolean(NotificationSettings.PATH_POPUP,true).commit());
            assertFalse(NotificationSettings.pathVoiceEnabled(settings));
            assertTrue(CandlePathPopup.showStatus(c,status));
            assertFalse(CandlePathPopup.showStatus(c,status));
            if(android.os.Build.VERSION.SDK_INT>=26){
                assertNotNull(manager.getNotificationChannel(CandlePathPopup.CHANNEL));
                assertNull(manager.getNotificationChannel(CandlePathPopup.CHANNEL).getSound());
            }
            boolean posted=false;
            long deadline=SystemClock.elapsedRealtime()+2500L;
            do{
                for(android.service.notification.StatusBarNotification notification:manager.getActiveNotifications())
                    if(CandlePathPopup.TAG.equals(notification.getTag())&&notification.getId()==CandleTimeframe.M15.ordinal()){
                        posted=true;
                        assertTrue(notification.getNotification().extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString().contains("Belum ada prediksi"));
                    }
                if(!posted)SystemClock.sleep(50);
            }while(!posted&&SystemClock.elapsedRealtime()<deadline);
            assertTrue("Path popup did not reach Android NotificationManager",posted);
            android.util.Log.i("CandlePathVoiceTest","PATH_POPUP_INDEPENDENT_SILENT_AND_DEDUP_VERIFIED");
        }finally{
            CandlePathPopup.dismiss(c);
            if(hadPopup)settings.edit().putBoolean(NotificationSettings.PATH_POPUP,oldPopup).commit();else settings.edit().remove(NotificationSettings.PATH_POPUP).commit();
            if(hadShown)shown.edit().putLong(frame,oldShown).commit();else shown.edit().remove(frame).commit();
        }
    }
}
