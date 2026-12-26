package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

/** Synthetic, deterministic fixtures only; no assertion of live accuracy. */
public class CausalMarketReplayTest {
    static final CandleTimeframe TF=CandleTimeframe.M5;
    static final long START=1_800_000_000_000L, NOW=START+1000*TF.durationMs;
    static List<Candle> fixture(int size){
        List<Candle> out=new ArrayList<>();
        for(int i=0;i<size;i++){
            double o=2000,c=o+(i%2==0?2:-2),h=Math.max(o,c)+.2,l=Math.min(o,c)-.2;
            out.add(new Candle("XAUUSD",TF,START+i*TF.durationMs,o,h,l,c,0,0,false,"EVTradeLabs candidate BID",0));
        }
        return out;
    }
    @Test public void chronologicalDirectionCoverageAndSeparateTargetDenominators(){
        CausalMarketReplay.Report a=CausalMarketReplay.evaluate(CausalMarketReplay.Source.CANDIDATE_BID,TF,fixture(480),NOW);
        assertEquals(180,a.overall.eligible);
        assertTrue(a.overall.directional>0);
        assertTrue(a.overall.hits>a.overall.baselineHits);
        assertTrue(a.overall.directional<=a.overall.eligible);
        assertEquals(a.overall.eligible,a.shadow.eligible);
        assertTrue(a.shadow.directional>=a.overall.directional);
        assertTrue(a.priorDirectional<=a.overall.eligible);
        assertTrue(a.priorHits<=a.priorDirectional);
        assertTrue(a.overall.targets<=a.overall.directional);
        assertTrue(a.overall.touched<=a.overall.targets);
        int n=0;for(CausalMarketReplay.Counts c:a.volatility.values())n+=c.eligible;
        assertEquals(a.overall.eligible,n);
        assertTrue(a.sideways.eligible<=a.overall.eligible);
        assertTrue(a.p95Nanos<=a.maxNanos);
    }
    @Test public void laterOutcomesCannotAffectAlreadyFrozenPrefix(){
        List<Candle> a=fixture(340),b=new ArrayList<>(a);
        Candle x=b.get(300);b.set(300,new Candle("XAUUSD",TF,x.openTimeMs,2000,2040,1900,1910,0,0,false,x.source,0));
        CausalMarketReplay.Decision before=CausalMarketReplay.predict(CausalMarketReplay.Source.CANDIDATE_BID,TF,a.subList(0,300),NOW);
        CausalMarketReplay.Decision after=CausalMarketReplay.predict(CausalMarketReplay.Source.CANDIDATE_BID,TF,b.subList(0,300),NOW);
        assertEquals(before.issuedAt,after.issuedAt);assertEquals(before.direction,after.direction);
        assertEquals(before.candidateDirection,after.candidateDirection);
        assertEquals(before.target,after.target,0d);
        assertEquals(before.candidateTarget,after.candidateTarget,0d);assertEquals(before.volatility,after.volatility);
    }
    @Test public void gapsAreExcludedNotSettled(){
        List<Candle> rows=fixture(480);rows.remove(420);
        CausalMarketReplay.Report a=CausalMarketReplay.evaluate(CausalMarketReplay.Source.CANDIDATE_BID,TF,rows,NOW);
        assertEquals(1,a.gapSkipped);assertEquals(179,a.overall.eligible);
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsMixedCandidateAndNative(){
        List<Candle> rows=fixture(80);Candle x=rows.get(0);
        rows.set(0,new Candle(x.symbol,x.timeframe,x.openTimeMs,x.open,x.high,x.low,x.close,0,0,false,"BiQuote OHLC SQLite",NOW));
        CausalMarketReplay.evaluate(CausalMarketReplay.Source.CANDIDATE_BID,TF,rows,NOW);
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsUnclosedOrFuture(){
        CausalMarketReplay.evaluate(CausalMarketReplay.Source.CANDIDATE_BID,TF,fixture(80),START+50*TF.durationMs);
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsUnverifiedWeeklyCalendar(){
        CausalMarketReplay.evaluate(CausalMarketReplay.Source.CANDIDATE_BID,CandleTimeframe.W1,Collections.emptyList(),NOW);
    }
    @Test public void nativeReceiptDoesNotBecomeFreshness(){
        List<Candle> nativeRows=new ArrayList<>();
        for(Candle x:fixture(80))nativeRows.add(new Candle(x.symbol,x.timeframe,x.openTimeMs,x.open,x.high,x.low,x.close,
            0,0,false,"BiQuote OHLC SQLite",NOW));
        CandleEngine.Snapshot snap=OfflineReplaySnapshot.nativePrefix(TF,nativeRows,nativeRows.get(79).closeTimeMs());
        assertEquals(CandleEngine.SourceStatus.STALE,snap.sourceStatus);assertEquals(0,snap.lastResponseAtMs);assertNull(snap.running);
        assertEquals(IndicatorEngine.Validity.STALE,new IndicatorEngine().calculate(snap,null,NOW).validity);
        CausalMarketReplay.Report r=CausalMarketReplay.evaluate(CausalMarketReplay.Source.NATIVE,TF,nativeRows,NOW);
        assertEquals(r.overall.eligible,r.lateReceiptOrigins);
    }
    @Test public void zeroCasesNeverPretendToHaveProbability(){
        CausalMarketReplay.Report r=CausalMarketReplay.evaluate(CausalMarketReplay.Source.CANDIDATE_BID,TF,fixture(10),NOW);
        assertEquals(0,r.overall.eligible);assertTrue(r.overall.summary().contains("— (0/0)"));
    }

    @Test public void targetTouchUsesExtremeNotClosingDirection(){
        Candle next=new Candle("XAUUSD",TF,START,2000,2002,1997,1999,
            0,0,false,"EVTradeLabs candidate BID",0);
        assertTrue(CausalMarketReplay.touched(1,2001.50,next)); // bearish close can touch bullish target
        assertTrue(CausalMarketReplay.touched(-1,1998,next));
        assertFalse(CausalMarketReplay.touched(1,2002.01,next));
        assertFalse(CausalMarketReplay.touched(-1,1996.99,next));
        assertFalse(CausalMarketReplay.touched(0,2000,next));
    }
    @Test public void sharedTargetGeometryMatchesOriginalFormula(){
        Random random=new Random(126);
        for(int i=0;i<1500;i++){
            int side=i%2==0?1:-1;double close=2000,atr=.03+random.nextDouble()*8;
            double fraction=.01+random.nextDouble()*.99;
            List<Double> levels=new ArrayList<>();
            for(int n=0;n<50;n++)levels.add(close+(random.nextDouble()-.5)*20);
            levels.add(Double.NaN);levels.add(null);
            double scale=atr*Math.sqrt(fraction),min=Math.max(.02,.20*scale),ideal=.65*scale;
            double best=Double.NaN,error=Double.POSITIVE_INFINITY;
            for(Double level:levels){
                if(level==null||!Double.isFinite(level)||level<=0)continue;
                double rounded=Math.round(level*100d)/100d;
                double distance=side==1?rounded-close:close-rounded;
                if(distance<min||distance>scale)continue;
                double delta=Math.abs(distance-ideal);
                if(delta<error||(delta==error&&(side==1?rounded<best:rounded>best))){best=rounded;error=delta;}
            }
            assertEquals(best,ForecastHorizonLevel.select(side,close,atr,fraction,levels),0d);
        }
    }
}
