package com.xauusdpro99.voice;
import org.junit.Test;
import static org.junit.Assert.*;
public class M1ForecastVoiceMessageTest {
    @Test public void shortSpeechAndExactTimingWithNoInventedPrice(){
        long open=1_800_000L;
        M1ForecastVoiceMessage p=new M1ForecastVoiceMessage(open,true,"bearish",3590.25);
        assertFalse(p.fresh(open-5001));assertTrue(p.fresh(open-5000));assertTrue(p.fresh(open-1));assertFalse(p.fresh(open));
        assertEquals("M satu turun ke 3590,25",p.text());
        M1ForecastVoiceMessage f=new M1ForecastVoiceMessage(open,false,"bullish",3592.50);
        assertFalse(f.fresh(open-1));assertTrue(f.fresh(open));assertTrue(f.fresh(open+10000));assertFalse(f.fresh(open+10001));
        assertEquals("M satu naik ke 3592,50",f.text());
        assertNull(new M1ForecastVoiceMessage(open,false,"belum terkonfirmasi",3592).text());
        assertNull(new M1ForecastVoiceMessage(open,false,"bullish",Double.NaN).text());
        assertFalse(new M1ForecastVoiceMessage(open+1,true,"bearish",3590).fresh(open-1000));
    }
}
