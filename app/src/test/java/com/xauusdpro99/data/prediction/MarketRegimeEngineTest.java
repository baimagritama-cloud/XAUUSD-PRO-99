package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.*;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class MarketRegimeEngineTest {
    private static final long START=1_800_000_000_000L;
    private static Candle bar(CandleTimeframe tf,long start,double prev,double close,double width,long received) {
        return new Candle("XAUUSD",tf,start,prev,Math.max(prev,close)+width/2,
                Math.min(prev,close)-width/2,close,1,1,false,"BiQuote OHLC REST",received);
    }
    private static CandleEngine.Snapshot snapshot(CandleTimeframe tf,int n,int style,boolean gap){
        long start=START-Math.floorMod(START,tf.durationMs);
        if(tf==CandleTimeframe.W1)start=START-Math.floorMod(START+4L*86_400_000L,tf.durationMs);
        long last=start+n*tf.durationMs+(gap?tf.durationMs:0);
        List<Candle> bars=new ArrayList<>();
        double previous=3600;
        for(int i=0;i<n;i++){
            long t=start+(i+(gap&&i>=n-10?1:0))*tf.durationMs;
            double move=style==1?1:style==-1?-1:(i%2==0?1:-1);
            double width=style==2&&i>=n-5?8:1;
            bars.add(bar(tf,t,previous,previous+move,width,last));previous+=move;
        }
        CandleEngine e=new CandleEngine(tf);
        if(tf.nativeSupported)e.replaceFromServer(bars,last,"BiQuote OHLC REST");
        else e.replaceAggregated(bars,last,"Aggregated validated");
        return e.snapshot(last);
    }
    @Test public void directionsAndRangeShockAcrossAllTimeframes(){
        for(CandleTimeframe tf:CandleTimeframe.values()){
            CandleEngine.Snapshot up=snapshot(tf,60,1,false),dn=snapshot(tf,60,-1,false),
                    sideways=snapshot(tf,60,0,false),extreme=snapshot(tf,60,2,false);
            if(tf==CandleTimeframe.W1){
                // Existing CandleEngine withholds verified LIVE W1 pending calendar validation.
                assertEquals(MarketRegimeEngine.Regime.UNAVAILABLE,MarketRegimeEngine.evaluate(up,START).regime);
                continue;
            }
            assertEquals(tf.name(),MarketRegimeEngine.Regime.TREND_UP,MarketRegimeEngine.evaluate(up,up.lastResponseAtMs).regime);
            assertEquals(tf.name(),MarketRegimeEngine.Regime.TREND_DOWN,MarketRegimeEngine.evaluate(dn,dn.lastResponseAtMs).regime);
            assertEquals(tf.name(),MarketRegimeEngine.Regime.SIDEWAYS,MarketRegimeEngine.evaluate(sideways,sideways.lastResponseAtMs).regime);
            assertEquals(tf.name(),MarketRegimeEngine.Regime.EXTREME_VOLATILITY,MarketRegimeEngine.evaluate(extreme,extreme.lastResponseAtMs).regime);
        }
    }
    @Test public void unavailableIfInsufficientStaleOrGap(){
        CandleEngine.Snapshot tiny=snapshot(CandleTimeframe.M1,35,1,false),up=snapshot(CandleTimeframe.M5,60,1,false),
                gap=snapshot(CandleTimeframe.M15,60,1,true);
        assertEquals(MarketRegimeEngine.Regime.UNAVAILABLE,MarketRegimeEngine.evaluate(tiny,tiny.lastResponseAtMs).regime);
        assertEquals(MarketRegimeEngine.Regime.UNAVAILABLE,MarketRegimeEngine.evaluate(gap,gap.lastResponseAtMs).regime);
        assertEquals(MarketRegimeEngine.Regime.UNAVAILABLE,MarketRegimeEngine.evaluate(up,up.lastResponseAtMs+1_000_000).regime);
        assertEquals(MarketRegimeEngine.Regime.UNAVAILABLE,MarketRegimeEngine.evaluate(up,up.lastResponseAtMs-1).regime);
    }
    @Test public void pairedTrendAuditMatchesBaselineOnMonotoneSeries(){
        CandleEngine.Snapshot s=snapshot(CandleTimeframe.M5,60,1,false);
        MarketRegimeEngine.Audit a=MarketRegimeEngine.audit(s,s.lastResponseAtMs,MarketRegimeEngine.Regime.TREND_UP);
        assertEquals(24,a.eligible);assertEquals(24,a.paired);assertEquals(24,a.wins);assertEquals(24,a.baselineWins);
        assertEquals(0,MarketRegimeEngine.audit(s,s.lastResponseAtMs,MarketRegimeEngine.Regime.EXTREME_VOLATILITY).paired);
    }
    @Test public void followingOutcomeCannotChangeRegimeAtPriorOrigin(){
        CandleEngine.Snapshot s=snapshot(CandleTimeframe.H1,60,1,false);
        List<Candle> b=new ArrayList<>(s.closed);
        MarketRegimeEngine.Result before=MarketRegimeEngine.evaluatePrefix(b,s.timeframe,59,s.lastResponseAtMs);
        Candle last=b.get(59);
        b.set(59,bar(s.timeframe,last.openTimeMs,last.open,last.open-100,20,s.lastResponseAtMs));
        MarketRegimeEngine.Result after=MarketRegimeEngine.evaluatePrefix(b,s.timeframe,59,s.lastResponseAtMs);
        assertEquals(before.regime,after.regime);assertEquals(before.efficiency,after.efficiency,0);assertEquals(before.rangeRatio,after.rangeRatio,0);
        assertEquals(MarketRegimeEngine.Regime.UNAVAILABLE,MarketRegimeEngine.evaluatePrefix(b,s.timeframe,59,s.lastResponseAtMs-1).regime);
    }
}
