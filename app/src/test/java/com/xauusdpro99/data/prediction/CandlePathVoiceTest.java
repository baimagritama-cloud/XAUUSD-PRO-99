package com.xauusdpro99.data.prediction;
import com.xauusdpro99.data.candle.CandleTimeframe;
import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.prediction.CandlePathEngine.*;

public class CandlePathVoiceTest {
    static final long OPEN=1_800_000, NOW=OPEN+500;
    static Plan plan(boolean rising){
        return select(CandleTimeframe.M5,OPEN,NOW,rising,4,new Quote(NOW,NOW,100),
            Arrays.asList(new Zone(true,98,99,OPEN),new Zone(false,101,102,OPEN)));
    }
    @Test public void speaksBothLockedBandsInOrderWithDisclaimer(){
        String lowFirst=new CandlePathVoice(plan(true),8).message();
        assertEquals("Prediksi jalur candle di M lima. Potensi turun dulu ke area 98,00 sampai 99,00, lalu naik ke area 101,00 sampai 102,00. Bukan sinyal entry.",lowFirst);
        String highFirst=new CandlePathVoice(plan(false),8).message();
        assertTrue(highFirst.contains("naik dulu ke area 101,00 sampai 102,00, lalu turun ke area 98,00 sampai 99,00"));
    }
    @Test public void refusesLostCoverageCrossedZoneStaleTimeAndPostTouchReentry(){
        Plan p=plan(true);Tracker tracker=new Tracker(p);CandlePathVoice voice=new CandlePathVoice(p,8);
        assertTrue(voice.fresh(8,NOW,99.99,100.01));
        assertFalse(voice.fresh(9,NOW,99.99,100.01));
        assertFalse(voice.fresh(8,NOW,99d,100.01));
        assertFalse(voice.fresh(8,NOW+5001,99.99,100.01));
        Quote touch=new Quote(NOW+1000,NOW+1000,98.5);tracker.observe(touch,NOW+1000);voice.update(tracker,touch);
        Quote back=new Quote(NOW+2000,NOW+2000,100);tracker.observe(back,NOW+2000);voice.update(tracker,back);
        assertFalse(voice.fresh(8,NOW+2000,99.99,100.01));
        CandlePathVoice lost=new CandlePathVoice(p,8);lost.cancel();assertFalse(lost.fresh(8,NOW,99.99,100.01));
    }
}
