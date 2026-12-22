package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class ChartTimeframeForecastTest {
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

    @Test public void exhaustedRangeInvalidSessionAndMixedDoNotInventTargets(){
        long now=OPEN+DAY/4;
        Candle day=running(now,3696,3615);
        assertTrue(Double.isNaN(ChartTimeframeForecast.dailyLevel(DOWN,3616,60,day,now,Arrays.asList(3577.0))));
        assertTrue(Double.isNaN(ChartTimeframeForecast.dailyLevel(DOWN,3616,60,day,OPEN+DAY,Arrays.asList(3577.0))));
        assertTrue(Double.isNaN(ChartTimeframeForecast.dailyLevel(CandleForecastEngine.Direction.MIXED,3616,60,day,now,Arrays.asList(3577.0))));
    }
}
