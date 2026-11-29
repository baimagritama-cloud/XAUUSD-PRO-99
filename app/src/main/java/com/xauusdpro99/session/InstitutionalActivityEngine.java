package com.xauusdpro99.session;

import com.xauusdpro99.data.candle.*;
import java.util.List;

/** Price displacement proxy only: spot OHLC cannot identify institutional participants. */
public final class InstitutionalActivityEngine {
    public enum State { UNAVAILABLE, NORMAL, BULLISH_DISPLACEMENT, BEARISH_DISPLACEMENT }
    public State evaluate(CandleEngine.Snapshot snapshot, boolean freshQuote, long now) {
        if (!freshQuote || snapshot == null || snapshot.timeframe != CandleTimeframe.M5
                || snapshot.sourceStatus != CandleEngine.SourceStatus.LIVE
                || snapshot.lastResponseAtMs <= 0 || snapshot.lastResponseAtMs > now
                || now - snapshot.lastResponseAtMs > 120000L) return State.UNAVAILABLE;
        List<Candle> bars = snapshot.closed;
        if (bars.size() < 21) return State.UNAVAILABLE;
        int last = bars.size()-1;
        double sum=0;
        for(int i=last-20;i<=last;i++){
            Candle c=bars.get(i);
            if(!CandleEngine.isValid(c,now)||c.isOpen||c.timeframe!=CandleTimeframe.M5
                    || (i>last-20 && c.openTimeMs-bars.get(i-1).openTimeMs!=CandleTimeframe.M5.durationMs))
                return State.UNAVAILABLE;
            if(i<last)sum+=c.high-c.low;
        }
        Candle c=bars.get(last);
        if(now-c.closeTimeMs()>CandleTimeframe.M5.durationMs) return State.UNAVAILABLE;
        double average=sum/20.0, range=c.high-c.low, body=Math.abs(c.close-c.open);
        if(!Double.isFinite(average)||average<=0||!Double.isFinite(range))return State.UNAVAILABLE;
        if(range<2*average||body<0.7*range)return State.NORMAL;
        if(c.close>c.open && c.high-c.close<=0.2*range)return State.BULLISH_DISPLACEMENT;
        if(c.close<c.open && c.close-c.low<=0.2*range)return State.BEARISH_DISPLACEMENT;
        return State.NORMAL;
    }
}
