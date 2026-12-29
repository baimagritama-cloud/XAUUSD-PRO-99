package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class ChartTimeframeForecastTest {
    @Test public void mixedForecastDistinguishesConflictFromInsufficientVotesWithoutChangingDirection(){
        assertEquals("MIXED",ChartTimeframeForecast.Reading.directionLabel(CandleForecastEngine.Direction.MIXED,1,1));
        assertEquals("BUKTI ARAH BELUM CUKUP",ChartTimeframeForecast.Reading.directionLabel(CandleForecastEngine.Direction.MIXED,2,0));
        assertEquals("BUKTI ARAH BELUM CUKUP",ChartTimeframeForecast.Reading.directionLabel(CandleForecastEngine.Direction.MIXED,0,0));
        assertEquals("SIDWAY",ChartTimeframeForecast.Reading.directionLabel(CandleForecastEngine.Direction.DOJI,0,0));
        assertEquals("BULLISH",ChartTimeframeForecast.Reading.directionLabel(CandleForecastEngine.Direction.BULLISH,3,1));
    }
    private static final long DAY=86_400_000L, OPEN=20*DAY;
    private static final CandleForecastEngine.Direction DOWN=CandleForecastEngine.Direction.BEARISH;
    private static final CandleForecastEngine.Direction UP=CandleForecastEngine.Direction.BULLISH;

    private static Candle running(long now,double high,double low){
        return new Candle("XAUUSD",CandleTimeframe.D1,OPEN,3616,high,low,3616,0,0,true,
                "fixture",now);
    }

    @Test public void dailyBearishSelectsRealDailyLevelRatherThanEightDollarNearbyLevel(){
        long now=OPEN+DAY/4;
        Candle day=running(now,3625,3609);
        assertEquals(3577,ChartTimeframeForecast.dailyLevel(DOWN,3616,60,day,now,
                Arrays.asList(3607.4,3591.0,3577.0,3550.0,3655.0)),.0001);
        assertTrue(Double.isNaN(ChartTimeframeForecast.dailyLevel(DOWN,3616,60,day,now,
                Arrays.asList(3607.4,3655.0))));
    }

    @Test public void dailyBullishSelectsOnlyLevelsInsideRemainingRange(){
        long now=OPEN+DAY/4;
        Candle day=running(now,3625,3605);
        assertEquals(3655,ChartTimeframeForecast.dailyLevel(UP,3616,60,day,now,
                Arrays.asList(3620.0,3655.0,3690.0,3590.0)),.0001);
    }

    @Test public void lateSessionUsesShorterRemainingHorizon(){
        long now=OPEN+DAY*15/16;
        Candle day=running(now,3625,3609);
        assertEquals(3605,ChartTimeframeForecast.dailyLevel(DOWN,3616,60,day,now,
                Arrays.asList(3605.0,3577.0)),.0001);
        assertTrue(Double.isNaN(ChartTimeframeForecast.dailyLevel(DOWN,3616,60,day,now,
                Arrays.asList(3577.0))));
    }

    @Test public void m5VisualCardUsesExistingHorizonAndRejectsUnavailableOrStaleInputs(){
        assertTrue(ChartTimeframeForecast.supports(CandleTimeframe.M5));
        assertTrue(CandleForecastEngine.supports(CandleTimeframe.M5));
        assertFalse(ChartTimeframeForecast.supports(CandleTimeframe.M2));
        ChartTimeframeForecast cards=new ChartTimeframeForecast();
        assertNull(cards.update(null,CandleTimeframe.M5,OPEN,3600,OPEN-15001));
        assertNull(cards.update(null,CandleTimeframe.M5,OPEN,3600,OPEN));
        assertNull(cards.current(CandleTimeframe.M5,OPEN));
    }

    @Test public void rollingCardAndOneCandleTargetsScaleWithTheirOwnAtr(){
        assertTrue(ChartTimeframeForecast.supports(CandleTimeframe.H4));
        java.util.List<Double> levels=Arrays.asList(99.7,99.0,97.0,94.0,88.0,104.0);
        assertEquals(99.0,CandleForecastEngine.horizonLevel(DOWN,100,2,1,levels),0);
        assertEquals(97.0,CandleForecastEngine.horizonLevel(DOWN,100,5,1,levels),0);
        assertEquals(94.0,CandleForecastEngine.horizonLevel(DOWN,100,10,1,levels),0);
        assertEquals(88.0,CandleForecastEngine.horizonLevel(DOWN,100,20,1,levels),0);
        assertEquals(97.0,CandleForecastEngine.horizonLevel(DOWN,100,10,.25,levels),0);
        assertTrue(Double.isNaN(CandleForecastEngine.horizonLevel(DOWN,100,10,1,Arrays.asList(99.7,88.0,104.0))));
    }

    @Test public void exhaustedRangeInvalidSessionAndMixedDoNotInventTargets(){
        long now=OPEN+DAY/4;
        Candle day=running(now,3696,3615);
        assertTrue(Double.isNaN(ChartTimeframeForecast.dailyLevel(DOWN,3616,60,day,now,Arrays.asList(3577.0))));
        assertTrue(Double.isNaN(ChartTimeframeForecast.dailyLevel(DOWN,3616,60,day,OPEN+DAY,Arrays.asList(3577.0))));
        assertTrue(Double.isNaN(ChartTimeframeForecast.dailyLevel(CandleForecastEngine.Direction.MIXED,3616,60,day,now,Arrays.asList(3577.0))));
    }
}
