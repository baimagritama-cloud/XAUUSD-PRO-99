package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.CandleTimeframe;

/** After the prospective lock window, status can be spoken briefly for a live candle. */
final class CandlePathCadence {
    static final long STATUS_DEADLINE_MS=90_000L;

    private CandlePathCadence(){}

    static long statusOpen(CandleTimeframe frame,long sourceAt,long now){
        if(!CandleForecastEngine.supports(frame)||sourceAt<=0||sourceAt>now)return -1L;
        long open=sourceAt-Math.floorMod(sourceAt,frame.durationMs);
        return statusWindow(open,now)?open:-1L;
    }

    static boolean statusWindow(long open,long now){
        return open>0&&now-open>CandleForecastEngine.MAX_DELAY_MS&&now-open<STATUS_DEADLINE_MS;
    }
}
