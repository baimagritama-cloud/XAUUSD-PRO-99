package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.alert.MonitoringTrendContext;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.structure.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Explicit test candle fixtures, never production/history rows. */
public class MarketChatSourceTest {
    private static final long NOW=1797552000000L+90_000L;
    private static CandleEngine.Snapshot snapshot(CandleTimeframe tf){
        long end=NOW-NOW%tf.durationMs;
        while(!tf.isAligned(end))end-=86_400_000L;
        List<Candle> bars=new ArrayList<>();
        for(int j=0;j<300;j++){
            long open=end-(300-j)*tf.durationMs;
            double center=2000+j*1.4+Math.sin(j*Math.PI/4)*3;
            double close=center+.2;
            bars.add(new Candle("XAUUSD",tf,open,center,Math.max(close,center)+1,Math.min(close,center)-1,close,1,1,false,"BiQuote OHLC REST",NOW));
        }
        CandleEngine engine=new CandleEngine(tf);
        if(tf.nativeSupported)engine.replaceFromServer(bars,NOW,"BiQuote OHLC REST");
        else engine.replaceAggregated(bars,NOW,"test aggregate");
        return engine.snapshot(NOW);
    }
    private static MarketAlertEngine.Input input(){
        EnumMap<CandleTimeframe,CandleEngine.Snapshot> candles=new EnumMap<>(CandleTimeframe.class);
        EnumMap<CandleTimeframe,IndicatorEngine.Result> indicators=new EnumMap<>(CandleTimeframe.class);
        EnumMap<CandleTimeframe,MarketStructureEngine.Result> structures=new EnumMap<>(CandleTimeframe.class);
        EnumMap<CandleTimeframe,SupplyDemandEngine.Result> zones=new EnumMap<>(CandleTimeframe.class);
        for(CandleTimeframe tf:CandleTimeframe.values()){
            CandleEngine.Snapshot s=snapshot(tf);candles.put(tf,s);
            indicators.put(tf,new IndicatorEngine().calculate(s,null,NOW));
            structures.put(tf,new MarketStructureEngine().analyze(s,NOW));
            if(!s.closed.isEmpty())zones.put(tf,new SupplyDemandEngine().analyze(s,s.closed.get(s.closed.size()-1).close,NOW));
        }
        return new MarketAlertEngine.Input(candles,indicators,structures,zones,Collections.emptyMap(),Collections.emptyList(),NOW);
    }
    private static MarketChatEngine.Quote quote(long now){return new MarketChatEngine.Quote(now,now,now,2415.93,2416.07,2416,.14,"fixture",true);}
    @Test public void readOnlyAdapterMatchesAllTwelveExistingEnginesAndWithholdsUnvalidatedWeekly(){
        MarketAlertEngine.Input in=input();
        List<MarketChatEngine.Frame> all=new ArrayList<>();
        long t=System.nanoTime();
        for(CandleTimeframe tf:CandleTimeframe.values()){
            MarketChatEngine.Frame f=MarketChatSource.frame(in,tf,quote(NOW),null);all.add(f);
            if(tf==CandleTimeframe.W1){assertEquals(0,f.lastClose);assertTrue(f.status.contains("W1 belum tervalidasi"));continue;}
            assertTrue(tf+" "+f.status,f.lastClose>0);
            assertEquals(MonitoringTrendContext.assess(in,tf,NOW).description,f.grade);
            assertTrue(f.details.contains("RSI14 "+MarketChatEngine.price(in.indicators.get(tf).rsi14)));
            for(MarketChatEngine.Zone z:f.zones)assertTrue(in.zones.get(tf).activeZones().stream().anyMatch(x->x.lower==z.lower&&x.upper==z.upper));
            for(MarketChatEngine.Level lv:f.levels)assertTrue("No invented level "+tf+" "+lv.label+lv.price,
                in.structures.get(tf).swings.stream().anyMatch(x->x.price==lv.price)||
                in.zones.get(tf).activeZones().stream().anyMatch(x->x.lower==lv.price||x.upper==lv.price)||
                tf==CandleTimeframe.D1&&lv.label.startsWith("pivot"));
            if(f.prediction!=null)assertFalse("Alternative analysis never becomes a stored forecast",f.prediction.tracked);
        }
        String result=MarketChatEngine.answer(MarketChatEngine.parse("semua timeframe",null),quote(NOW),all,null,NOW);
        for(CandleTimeframe tf:CandleTimeframe.values())assertTrue(result.contains("━━ "+tf+" ━━"));
        double ms=(System.nanoTime()-t)/1_000_000d;
        System.out.println("MARKET_CHAT_12_FRAME_CORE_MS="+ms);
        assertTrue("Bounded local analysis must complete within 3s, measured "+ms,ms<3000);
    }
    @Test public void staleAnalysisCannotReuseLevelsOrPrediction(){
        MarketAlertEngine.Input in=input();
        MarketChatEngine.Prediction p=new MarketChatEngine.Prediction("BULLISH","m","Prob. 95%","test","chart",2800,2416,Double.NaN,NOW,NOW+86_400_000L,false);
        long later=NOW+CandleTimeframe.M5.durationMs+1;
        MarketChatEngine.Frame f=MarketChatSource.frame(in,CandleTimeframe.M5,quote(later),p);
        assertEquals(0,f.lastClose);assertTrue(f.levels.isEmpty());assertNull(f.prediction);
        String result=MarketChatEngine.answer(MarketChatEngine.parse("M5",null),quote(later),Collections.singletonList(f),null,later);
        assertFalse(result.contains("2800"));assertFalse(result.contains("95%"));
    }
    @Test public void earlyM5ScenarioIsVisibleWithoutOverwritingLockedForecast(){
        List<Candle> bars=EarlyBreakoutSetupTest.fixture(false);
        long now=bars.get(bars.size()-1).receivedAtMs;
        CandleEngine engine=new CandleEngine(CandleTimeframe.M5);
        engine.replaceFromServer(bars,now,"BiQuote OHLC REST");
        Map<CandleTimeframe,CandleEngine.Snapshot> candles=new EnumMap<>(CandleTimeframe.class);
        candles.put(CandleTimeframe.M5,engine.snapshot(now));
        MarketAlertEngine.Input in=new MarketAlertEngine.Input(candles,Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyList(),now);
        double mid=bars.get(bars.size()-1).close;
        MarketChatEngine.Quote q=new MarketChatEngine.Quote(now,now,now,mid-.07,mid+.07,mid,.14,"fixture",true);
        MarketChatEngine.Prediction locked=new MarketChatEngine.Prediction("BEARISH","test","Prob. —","fixture","M5",99,mid,Double.NaN,now,now+300_000L,false);
        MarketChatEngine.Frame f=MarketChatSource.frame(in,CandleTimeframe.M5,q,locked);
        assertSame(locked,f.prediction);
        String answer=MarketChatEngine.answer(MarketChatEngine.parse("M5",null),q,Collections.singletonList(f),null,now);
        assertTrue(answer.contains("Potensi dini M5 BULLISH"));
        assertTrue(answer.contains("jika CLOSE > 104.100"));
        assertTrue(answer.contains("106.000 → 107.000 → 109.000"));
        assertTrue(answer.contains("Audit dini M5: Prob. —"));
        assertTrue(answer.contains("Waktu dini M5:"));
        assertTrue(answer.contains("Prediksi M5: BEARISH"));
    }
}
