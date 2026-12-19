package com.xauusdpro99.data.prediction;
import org.junit.Test;
import static org.junit.Assert.*;
public class ForecastAccuracyTest {
    private static final String BULL="ema bullish; H1 bullish, H4 bullish",BEAR="; H1 bearish, H4 bearish",MIX="; H1 bullish, H4 bearish; tidak memberi prediksi arah";
    @Test public void immutableContextParsing(){
        assertEquals(ForecastAccuracy.Context.BULLISH,ForecastAccuracy.context(BULL));
        assertEquals(ForecastAccuracy.Context.BEARISH,ForecastAccuracy.context(BEAR));
        assertEquals(ForecastAccuracy.Context.OPPOSED,ForecastAccuracy.context(MIX));
        assertEquals(ForecastAccuracy.Context.UNCONFIRMED,ForecastAccuracy.context("; H1 bullish, H4 belum terkonfirmasi; tidak memberi prediksi arah"));
        assertEquals(ForecastAccuracy.Context.UNKNOWN,ForecastAccuracy.context("legacy fixture"));
        assertEquals(ForecastAccuracy.Context.UNKNOWN,ForecastAccuracy.context("; H1 sideways, H4 bearish"));
    }
    @Test public void settledDirectionalAccuracyExcludesMixedAndMissing(){
        ForecastAccuracy a=new ForecastAccuracy();
        a.add("BULLISH","BULLISH",BULL,3);a.add("BULLISH","DOJI",BULL,1);
        a.add("BEARISH","BULLISH",BEAR,2);a.add("DOJI","DOJI",MIX,1);a.add("DOJI","BEARISH",MIX,1);
        a.add("MIXED","BULLISH",MIX,4);a.add("BULLISH","PENDING",BULL,5);a.add("BEARISH","MISSING",BEAR,6);a.add("INVALID","BULLISH",null,1);
        assertEquals(24,a.all.total);assertEquals(6,a.all.directionCount());assertEquals(3,a.all.directionHit());
        assertEquals(2,a.all.doji);assertEquals(1,a.all.dojiHit);assertEquals(12,a.all.closedCount());assertEquals(4,a.all.mixed);
        assertEquals(5,a.all.pending);assertEquals(6,a.all.missing);assertEquals(1,a.all.invalid);
        assertTrue(a.report().contains("arah: 50.0% (6/12)"));assertTrue(a.report().contains("arah 75.0% (3/4)"));
    }
    @Test public void zeroNeverDisplaysFakeAccuracy(){
        assertEquals("belum teruji (0 sampel)",ForecastAccuracy.rate(0,0));
        assertEquals("0.0% (0/1) [sampel kecil]",ForecastAccuracy.rate(0,1));
        assertEquals("100.0% (30/30)",ForecastAccuracy.rate(30,30));
        assertFalse(new ForecastAccuracy().report().contains("%"));
    }
}
