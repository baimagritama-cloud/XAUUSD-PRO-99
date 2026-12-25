package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.structure.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CandleForecastEngineTest {
    private static final long NOW=1797552000000L+1000;
    private static CandleEngine.Snapshot snapshot(CandleTimeframe tf,int dir,int count,boolean running){
        long end=NOW-NOW%tf.durationMs;
        List<Candle> bars=new ArrayList<>();
        for(int j=0;j<count;j++){
            double center=2000+dir*j*1.4+Math.sin(j*Math.PI/4)*3,close=center+dir*.5;
            bars.add(new Candle("XAUUSD",tf,end-(count-j)*tf.durationMs,center,Math.max(center,close)+1,Math.min(center,close)-1,close,1,1,false,"BiQuote OHLC REST",NOW));
        }
        CandleEngine eng=new CandleEngine(tf);
        if(tf.nativeSupported){
            if(running)bars.add(new Candle("XAUUSD",tf,end,1000,1001,899,900,1,1,true,"BiQuote OHLC REST",NOW));
            eng.replaceFromServer(bars,NOW,"BiQuote OHLC REST");
        }else eng.replaceAggregated(bars,NOW,"fixture aggregate");
        return eng.snapshot(NOW);
    }
    private static MarketAlertEngine.Input input(CandleEngine.Snapshot... snaps){
        EnumMap<CandleTimeframe,CandleEngine.Snapshot> c=new EnumMap<>(CandleTimeframe.class);
        EnumMap<CandleTimeframe,IndicatorEngine.Result> i=new EnumMap<>(CandleTimeframe.class);
        EnumMap<CandleTimeframe,MarketStructureEngine.Result> m=new EnumMap<>(CandleTimeframe.class);
        EnumMap<CandleTimeframe,SupplyDemandEngine.Result> z=new EnumMap<>(CandleTimeframe.class);
        for(CandleEngine.Snapshot snap:snaps){
            c.put(snap.timeframe,snap);
            i.put(snap.timeframe,new IndicatorEngine().calculate(snap,null,NOW));
            m.put(snap.timeframe,new MarketStructureEngine().analyze(snap,NOW));
            if(!snap.closed.isEmpty())z.put(snap.timeframe,new SupplyDemandEngine().analyze(snap,snap.closed.get(snap.closed.size()-1).close,NOW));
        }
        return new MarketAlertEngine.Input(c,i,m,z,Collections.emptyMap(),Collections.emptyList(),NOW);
    }
    @Test public void threeScalpingFramesForecastClosedEvidenceWithoutTradeSignal(){
        for(int direction:new int[]{1,-1}){
            MarketAlertEngine.Input in=input(snapshot(CandleTimeframe.M3,direction,90,false),snapshot(CandleTimeframe.M5,direction,90,false),
                snapshot(CandleTimeframe.M15,direction,90,false),snapshot(CandleTimeframe.H1,direction,90,false),snapshot(CandleTimeframe.H4,direction,90,false));
            List<CandleForecastEngine.Forecast> forecasts=CandleForecastEngine.evaluate(in,NOW,true);
            assertEquals(3,forecasts.size());
            for(CandleForecastEngine.Forecast f:forecasts){
                assertEquals(direction>0?CandleForecastEngine.Direction.BULLISH:CandleForecastEngine.Direction.BEARISH,f.direction);
                assertEquals(in.candles.get(f.frame).closed.get(89).closeTimeMs(),f.targetOpen);
                assertEquals(NOW,f.generatedAt);assertTrue(f.targetOpen<=NOW&&NOW<f.targetClose());
            }
        }
    }
    @Test public void runningNextCandleDoesNotInfluenceLockedPrediction(){
        MarketAlertEngine.Input without=input(snapshot(CandleTimeframe.M5,1,90,false),snapshot(CandleTimeframe.H1,1,90,false),snapshot(CandleTimeframe.H4,1,90,false));
        MarketAlertEngine.Input with=input(snapshot(CandleTimeframe.M5,1,90,true),snapshot(CandleTimeframe.H1,1,90,false),snapshot(CandleTimeframe.H4,1,90,false));
        assertNotNull(with.candles.get(CandleTimeframe.M5).running);
        CandleForecastEngine.Forecast a=CandleForecastEngine.evaluate(without,NOW,true).get(0),b=CandleForecastEngine.evaluate(with,NOW,true).get(0);
        assertEquals(a.direction,b.direction);assertEquals(a.evidence,b.evidence);assertEquals(a.bullish,b.bullish);assertEquals(a.bearish,b.bearish);
    }
    @Test public void lateOfflineAndIncompleteAnalysisAreRejected(){
        MarketAlertEngine.Input in=input(snapshot(CandleTimeframe.M5,1,90,false),snapshot(CandleTimeframe.M15,1,20,false));
        assertEquals(1,CandleForecastEngine.evaluate(in,NOW,true).size());
        assertTrue(CandleForecastEngine.evaluate(in,NOW,false).isEmpty());
        assertTrue(CandleForecastEngine.evaluate(in,NOW+31_000,true).isEmpty());
        assertTrue(CandleForecastEngine.evaluate(in,NOW-1,true).isEmpty());
        assertTrue(CandleForecastEngine.evaluate(null,NOW,true).isEmpty());
    }
    @Test public void chartCardsHaveSeparateHorizonsWithoutAddingVoiceTimeframes(){
        CandleTimeframe m=CandleTimeframe.M15,h=CandleTimeframe.H1,h4=CandleTimeframe.H4,d=CandleTimeframe.D1;
        MarketAlertEngine.Input in=input(snapshot(m,1,90,true),snapshot(h,1,90,true),
                snapshot(CandleTimeframe.H4,1,90,true),snapshot(d,1,90,true));
        ChartTimeframeForecast cards=new ChartTimeframeForecast();
        for(CandleTimeframe tf:new CandleTimeframe[]{m,h,h4,d}){
            CandleEngine.Snapshot snap=in.candles.get(tf);
            double anchor=snap.closed.get(89).close;
            ChartTimeframeForecast.Reading r=cards.update(in,tf,NOW,anchor,NOW-100);
            assertNotNull(tf.name(),r);
            assertEquals(anchor,r.anchor,0);
            assertEquals(NOW-100,r.anchorAt);
            assertNull(cards.update(in,tf,NOW,anchor,NOW-15001));
            assertEquals(tf==d?snap.running.closeTimeMs():NOW+tf.durationMs,r.expiresAt);
            assertEquals(tf==d?snap.running.openTimeMs:0,r.session);
            assertNull(cards.update(in,tf,NOW,Double.NaN));
            assertNull(cards.update(in,tf,NOW+120001,anchor));
        }
        assertFalse(CandleForecastEngine.supports(h));
        assertFalse(CandleForecastEngine.supports(d));
        assertFalse(CandleForecastEngine.supports(h4));
        assertTrue(CandleForecastEngine.chartForecast(in,h4,NOW).evidence.contains("; D1 "));
        assertEquals(1,CandleForecastEngine.evaluate(in,NOW,true).size());
        assertNull(cards.update(in,CandleTimeframe.M1,NOW,2000));
    }
    @Test public void projectedStartingLevelIsConditionalAndNotTheLiveReference(){
        assertEquals(104,ChartTimeframeForecast.conditionalStart(CandleForecastEngine.Direction.BEARISH,100,93,104,12,1),0);
        assertEquals(96,ChartTimeframeForecast.conditionalStart(CandleForecastEngine.Direction.BULLISH,100,107,96,12,1),0);
        assertTrue(Double.isNaN(ChartTimeframeForecast.conditionalStart(CandleForecastEngine.Direction.BEARISH,100,93,100,12,1)));
        assertTrue(Double.isNaN(ChartTimeframeForecast.conditionalStart(CandleForecastEngine.Direction.BEARISH,100,93,104,12,.25)));
    }
    @Test public void dailyCardWaitsForAnActualProviderSession(){
        CandleTimeframe tf=CandleTimeframe.D1;
        MarketAlertEngine.Input in=input(snapshot(tf,1,90,false));
        assertNull(new ChartTimeframeForecast().update(in,tf,NOW,2100));
    }
    @Test public void targetIsNearestObservedLevelWithinOneAtrNotFabricated(){
        List<Double> levels=Arrays.asList(95d,99d,100d,100.01d,101d,102d,105d);
        assertEquals(101d,CandleForecastEngine.nearestTechnicalTarget(CandleForecastEngine.Direction.BULLISH,100,3,levels),0);
        assertEquals(99d,CandleForecastEngine.nearestTechnicalTarget(CandleForecastEngine.Direction.BEARISH,100,3,levels),0);
        assertTrue(Double.isNaN(CandleForecastEngine.nearestTechnicalTarget(CandleForecastEngine.Direction.BULLISH,100,3,Arrays.asList(99d,105d))));
        assertTrue(Double.isNaN(CandleForecastEngine.nearestTechnicalTarget(CandleForecastEngine.Direction.MIXED,100,3,levels)));
    }
    @Test public void targetVoiceRejectsReachedCrossedMissingOrExpiredQuote(){
        CandleTimeframe tf=CandleTimeframe.M5;long start=NOW-NOW%tf.durationMs;
        CandleForecastEngine.Forecast up=new CandleForecastEngine.Forecast(tf,start,NOW,CandleForecastEngine.Direction.BULLISH,4,0,"fixture",102);
        CandleForecastEngine.Forecast down=new CandleForecastEngine.Forecast(tf,start,NOW,CandleForecastEngine.Direction.BEARISH,0,4,"fixture",98);
        assertTrue(CandleForecastEngine.voiceTargetValid(up,100d,100.2d,.2d,NOW));
        assertTrue(CandleForecastEngine.voiceTargetValid(down,100d,100.2d,.2d,NOW));
        assertFalse(CandleForecastEngine.voiceTargetValid(up,101.8d,102d,.2d,NOW));
        assertFalse(CandleForecastEngine.voiceTargetValid(down,98d,98.2d,.2d,NOW));
        assertFalse(CandleForecastEngine.voiceTargetValid(up,100.2d,100d,.2d,NOW));
        assertFalse(CandleForecastEngine.voiceTargetValid(up,null,100d,.2d,NOW));
        assertFalse(CandleForecastEngine.voiceTargetValid(up,100d,100.2d,.2d,start+31000));
    }
    @Test public void mixedIsAbstentionAndDojiHasExplicitDefinition(){
        assertEquals(CandleForecastEngine.Direction.MIXED,CandleForecastEngine.choose(2,2,1,1,-1,0,25,MarketStructureEngine.Trend.BULLISH));
        assertEquals(CandleForecastEngine.Direction.DOJI,CandleForecastEngine.choose(0,0,0,0,0,2,15,MarketStructureEngine.Trend.CONSOLIDATION));
        CandleTimeframe tf=CandleTimeframe.M5;
        long end=NOW-NOW%tf.durationMs;
        assertEquals(CandleForecastEngine.Direction.DOJI,CandleForecastEngine.actual(new Candle("XAUUSD",tf,end,100,110,90,101,1,1,false,"test",end+tf.durationMs)));
        assertEquals(CandleForecastEngine.Direction.BULLISH,CandleForecastEngine.actual(new Candle("XAUUSD",tf,end,100,110,90,108,1,1,false,"test",end+tf.durationMs)));
        assertEquals(CandleForecastEngine.Direction.BEARISH,CandleForecastEngine.actual(new Candle("XAUUSD",tf,end,100,110,90,92,1,1,false,"test",end+tf.durationMs)));
    }
    private static void assertForecastsEqual(List<CandleForecastEngine.Forecast> a,List<CandleForecastEngine.Forecast> b){
        assertEquals(a.size(),b.size());
        for(int j=0;j<a.size();j++){
            CandleForecastEngine.Forecast x=a.get(j),y=b.get(j);
            assertEquals(x.frame,y.frame);assertEquals(x.targetOpen,y.targetOpen);assertEquals(x.generatedAt,y.generatedAt);
            assertEquals(x.direction,y.direction);assertEquals(x.bullish,y.bullish);assertEquals(x.bearish,y.bearish);
            assertEquals(x.evidence,y.evidence);assertEquals(x.model,y.model);assertEquals(x.validationLabel,y.validationLabel);
            assertEquals(x.probabilityEstimate,y.probabilityEstimate);assertEquals(x.targetPrice,y.targetPrice,0);
        }
    }
    @Test public void fastLaneMatchesFullForecastAndCannotLeakPartialTradeInput(){
        for(int direction:new int[]{1,-1}){
            MarketAlertEngine.Input full=input(snapshot(CandleTimeframe.M1,direction,90,false),snapshot(CandleTimeframe.M2,direction,90,false),
                snapshot(CandleTimeframe.M3,direction,90,false),snapshot(CandleTimeframe.M5,direction,90,false),snapshot(CandleTimeframe.M15,direction,90,false),
                snapshot(CandleTimeframe.H1,direction,90,false),snapshot(CandleTimeframe.H4,direction,90,false),
                snapshot(CandleTimeframe.D1,direction,90,false),snapshot(CandleTimeframe.W1,direction,90,false));
            MarketAlertEngine.Input fast=FastForecastLane.freeze(full);
            List<CandleForecastEngine.Forecast> expected=CandleForecastEngine.evaluate(full,NOW,true);
            assertEquals(3,expected.size());
            assertForecastsEqual(expected,CandleForecastEngine.evaluate(fast,NOW,true));
            assertTrue(fast.signals.isEmpty());assertFalse(fast.candles.containsKey(CandleTimeframe.D1));
            assertFalse(fast.zones.containsKey(CandleTimeframe.H4));assertTrue(fast.structures.containsKey(CandleTimeframe.H4));
            assertSame(full.candles.get(CandleTimeframe.M1),fast.candles.get(CandleTimeframe.M1));
            full.candles.clear();full.indicators.clear();full.structures.clear();full.zones.clear();
            assertForecastsEqual(expected,CandleForecastEngine.evaluate(fast,NOW,true));
            try{fast.candles.clear();fail("mutable fast lane");}catch(UnsupportedOperationException expectedException){}
            assertTrue(CandleForecastEngine.evaluate(fast,NOW,false).isEmpty());
            assertTrue(CandleForecastEngine.evaluate(fast,NOW+31_000,true).isEmpty());
        }
    }
    @Test public void fastLaneDoesNotInventAbsentHigherContext(){
        MarketAlertEngine.Input full=input(snapshot(CandleTimeframe.M5,1,90,false));
        MarketAlertEngine.Input fast=FastForecastLane.freeze(full);
        assertForecastsEqual(CandleForecastEngine.evaluate(full,NOW,true),CandleForecastEngine.evaluate(fast,NOW,true));
        assertFalse(fast.candles.containsKey(CandleTimeframe.H1));
        assertFalse(fast.structures.containsKey(CandleTimeframe.H4));
    }
}
