package com.xauusdpro99.data.alert;

import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.structure.MarketStructureEngine;
import com.xauusdpro99.voice.IndonesianAlertSpeech;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class MonitoringTrendContextTest {
    private static final long NOW=1797552000000L+90000L;
    private static CandleEngine.Snapshot snapshot(CandleTimeframe tf,int direction,int count){
        long end=NOW-NOW%tf.durationMs;
        while(!tf.isAligned(end))end-=86_400_000L;
        List<Candle> bars=new ArrayList<>();
        for(int j=0;j<count;j++){
            long open=end-(count-j)*tf.durationMs;
            double center=2000+direction*j*1.4+Math.sin(j*Math.PI/4)*3;
            double close=center+direction*.2;
            bars.add(new Candle("XAUUSD",tf,open,center,Math.max(close,center)+1,Math.min(close,center)-1,close,1,1,false,"BiQuote OHLC REST",NOW));
        }
        CandleEngine engine=new CandleEngine(tf);
        if(tf.nativeSupported)engine.replaceFromServer(bars,NOW,"BiQuote OHLC REST");
        else engine.replaceAggregated(bars,NOW,"test aggregate");
        return engine.snapshot(NOW);
    }
    private static MarketAlertEngine.Input input(CandleEngine.Snapshot... snaps){
        EnumMap<CandleTimeframe,CandleEngine.Snapshot> candles=new EnumMap<>(CandleTimeframe.class);
        EnumMap<CandleTimeframe,IndicatorEngine.Result> indicators=new EnumMap<>(CandleTimeframe.class);
        EnumMap<CandleTimeframe,MarketStructureEngine.Result> structures=new EnumMap<>(CandleTimeframe.class);
        for(CandleEngine.Snapshot s:snaps){
            candles.put(s.timeframe,s);
            indicators.put(s.timeframe,new IndicatorEngine().calculate(s,null,NOW));
            structures.put(s.timeframe,new MarketStructureEngine().analyze(s,NOW));
        }
        return new MarketAlertEngine.Input(candles,indicators,structures,Collections.emptyMap(),Collections.emptyMap(),Collections.emptyList(),NOW);
    }
    @Test public void independentFramesUseRealIndicatorAndStructureEngines(){
        MarketAlertEngine.Input in=input(snapshot(CandleTimeframe.H1,-1,90),snapshot(CandleTimeframe.H4,1,90),snapshot(CandleTimeframe.D1,0,90));
        assertEquals(IndicatorEngine.Validity.NOT_ENOUGH_DATA,in.indicators.get(CandleTimeframe.H1).validity);
        assertEquals("Trend H1 bearish, H4 bullish, D1 sideways.",MonitoringTrendContext.summary(MarketAlertEngine.Type.BOS,in,NOW));
    }
    @Test public void missingAndExpiredEvidenceNeverBecomesAForcedDirection(){
        MarketAlertEngine.Input in=input(snapshot(CandleTimeframe.H1,-1,90),snapshot(CandleTimeframe.D1,1,20));
        assertEquals("Trend H1 bearish, H4 belum terkonfirmasi, D1 belum terkonfirmasi.",MonitoringTrendContext.summary(MarketAlertEngine.Type.DEMAND_TOUCHED,in,NOW));
        assertEquals("Trend H1 belum terkonfirmasi, H4 belum terkonfirmasi, D1 belum terkonfirmasi.",MonitoringTrendContext.summary(MarketAlertEngine.Type.RETEST,in,NOW+2*CandleTimeframe.H1.durationMs));
        assertEquals("belum terkonfirmasi",MonitoringTrendContext.label(in,CandleTimeframe.H1,NOW-1));
    }
    @Test public void everyTimeframeHasIndependentLabelWithoutPromotingStaleWeeklyData(){
        for(CandleTimeframe tf:CandleTimeframe.values()){
            for(int direction:new int[]{-1,0,1}){
                MarketAlertEngine.Input in=input(snapshot(tf,direction,90));
                String expected=tf==CandleTimeframe.W1?"belum terkonfirmasi":direction<0?"bearish":direction>0?"bullish":"sideways";
                assertEquals(tf.name()+" direction "+direction,expected,MonitoringTrendContext.label(in,tf,NOW));
                assertEquals("belum terkonfirmasi",MonitoringTrendContext.label(in,tf,NOW+tf.durationMs+1));
            }
            assertEquals("belum terkonfirmasi",MonitoringTrendContext.label(null,tf,NOW));
        }
    }
    @Test public void gradesUseRealEnginesForEveryFrameAndRejectExpiredOrShortData(){
        for(CandleTimeframe tf:CandleTimeframe.values()){
            for(int direction:new int[]{-1,0,1}){
                MarketAlertEngine.Input in=input(snapshot(tf,direction,90));
                MonitoringTrendContext.Grade expected=tf==CandleTimeframe.W1?MonitoringTrendContext.Grade.DATA_UNAVAILABLE:
                        direction<0?MonitoringTrendContext.Grade.BEARISH_STRONG:
                        direction>0?MonitoringTrendContext.Grade.BULLISH_STRONG:MonitoringTrendContext.Grade.SIDEWAYS;
                assertEquals(tf.name(),expected,MonitoringTrendContext.assess(in,tf,NOW));
                assertEquals(MonitoringTrendContext.Grade.DATA_UNAVAILABLE,MonitoringTrendContext.assess(in,tf,NOW+tf.durationMs+1));
            }
            assertEquals(MonitoringTrendContext.Grade.DATA_UNAVAILABLE,MonitoringTrendContext.assess(input(snapshot(tf,1,20)),tf,NOW));
        }
    }
    @Test public void potentialNeedsCorroborationAndNeverOverridesConflict(){
        for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++)for(int c=-1;c<=1;c++)for(int d=-1;d<=1;d++){
            int up=0,down=0;
            for(int v:new int[]{a,b,c,d}){if(v>0)up++;else if(v<0)down++;}
            MonitoringTrendContext.Grade g=MonitoringTrendContext.potential(a,b,c,d,false,false);
            if(up>0&&down>0)assertEquals(MonitoringTrendContext.Grade.MIXED,g);
            else if(up>=2&&(b>0||c>0))assertEquals(MonitoringTrendContext.Grade.POTENTIAL_BULLISH,g);
            else if(down>=2&&(b<0||c<0))assertEquals(MonitoringTrendContext.Grade.POTENTIAL_BEARISH,g);
            else assertEquals(MonitoringTrendContext.Grade.INSUFFICIENT_EVIDENCE,g);
        }
        assertEquals(MonitoringTrendContext.Grade.MIXED,MonitoringTrendContext.potential(1,1,1,1,true,false));
        assertEquals(MonitoringTrendContext.Grade.MIXED,MonitoringTrendContext.potential(-1,-1,-1,-1,false,true));
        assertEquals(MonitoringTrendContext.Grade.INSUFFICIENT_EVIDENCE,MonitoringTrendContext.potential(0,0,0,0,false,false));
    }
    @Test public void scopeIncludesPriceMonitoringAndExcludesTradesAndNews(){
        for(MarketAlertEngine.Type type:MarketAlertEngine.Type.values()){
            boolean excluded=type==MarketAlertEngine.Type.BUY_CONFIRMED||type==MarketAlertEngine.Type.SELL_CONFIRMED||type==MarketAlertEngine.Type.NEWS_ALERT;
            assertEquals(!excluded,MonitoringTrendContext.applies(type));
            assertEquals(excluded,MonitoringTrendContext.summary(type,null,NOW).isEmpty());
        }
    }
    @Test public void speechContextRefreshesWithoutDuplicatingTheGroup(){
        MarketAlertEngine.Input bearish=input(snapshot(CandleTimeframe.H1,-1,90));
        MarketAlertEngine.Input bullish=input(snapshot(CandleTimeframe.H1,1,90));
        java.util.concurrent.atomic.AtomicReference<MarketAlertEngine.Input> latest=new java.util.concurrent.atomic.AtomicReference<>(bearish);
        java.util.function.Supplier<String> context=()->MonitoringTrendContext.summary(MarketAlertEngine.Type.BOS,latest.get(),NOW);
        String original="Pemantauan M3 dan M5.";
        String first=IndonesianAlertSpeech.withTrendContext(original,context);
        assertTrue(first.contains("trend H satu bearish, H empat belum terkonfirmasi, D satu belum terkonfirmasi."));
        latest.set(bullish);
        String second=IndonesianAlertSpeech.withTrendContext(original,context);
        assertTrue(second.contains("trend H satu bullish"));
        assertFalse(second.contains("bearish"));
        assertEquals(second.indexOf("trend H satu"),second.lastIndexOf("trend H satu"));
        assertEquals(original,IndonesianAlertSpeech.withTrendContext(original,()->""));
        assertEquals(original,IndonesianAlertSpeech.withTrendContext(original,null));
    }
}
