package com.xauusdpro99.voice;
import com.xauusdpro99.data.candle.CandleTimeframe;
import org.junit.Test;
import static org.junit.Assert.*;
public class ZonePresenceVoiceTest {
    private static int bit(CandleTimeframe frame){return 1<<frame.ordinal();}
    @Test public void exactShortSpeechAndOrderedAllTimeframes(){
        ZonePresenceSpeech d=new ZonePresenceSpeech(false,bit(CandleTimeframe.M15)|bit(CandleTimeframe.M5),1);
        assertEquals("Sekarang harga berada di area demand M5 dan M15.",d.text());
        assertEquals("Sekarang harga berada di area supply H1 dan H4.",new ZonePresenceSpeech(true,bit(CandleTimeframe.H4)|bit(CandleTimeframe.H1),2).text());
        assertEquals(12,new ZonePresenceSpeech(false,(1<<12)-1,3).frameNames().size());
        assertNull(new ZonePresenceSpeech(false,0,4).text());
    }
    @Test public void stableGroupOnceRetryAfterExpiryAndIndependentSides(){
        ZonePresenceCadence c=new ZonePresenceCadence();
        int d=bit(CandleTimeframe.M5)|bit(CandleTimeframe.M15),s=bit(CandleTimeframe.H4),v=d|s;
        assertNull(c.offer(false,d,v,0));assertNull(c.offer(false,d,v,999));
        ZonePresenceSpeech first=c.offer(false,d,v,1000);assertNotNull(first);
        assertTrue(c.pending(first,1000));assertNull(c.offer(false,d,v,1500));
        ZonePresenceSpeech retry=c.offer(false,d,v,16000);assertNotNull(retry);
        assertFalse(c.pending(first,16000));c.accepted(retry,16000);
        assertNull(c.offer(false,d,v,50000));
        assertNull(c.offer(true,s,v,16000));
        ZonePresenceSpeech supply=c.offer(true,s,v,17000);assertNotNull(supply);
        assertEquals("Sekarang harga berada di area supply H4.",supply.text());
    }
    @Test public void staleIsNotExitAndVerifiedExitRearms(){
        ZonePresenceCadence c=new ZonePresenceCadence();
        int d=bit(CandleTimeframe.M5),other=bit(CandleTimeframe.H1);
        c.offer(false,d,d,0);ZonePresenceSpeech m=c.offer(false,d,d,1000);assertNotNull(m);c.accepted(m,1000);
        c.suspend();c.offer(false,0,other,20000);assertNull(c.offer(false,0,other,21000));
        c.offer(false,d,d,22000);assertNull(c.offer(false,d,d,23000));
        c.offer(false,0,d,24000);assertNull(c.offer(false,0,d,25000));
        c.offer(false,d,d,26000);assertNotNull(c.offer(false,d,d,27000));
    }
}
