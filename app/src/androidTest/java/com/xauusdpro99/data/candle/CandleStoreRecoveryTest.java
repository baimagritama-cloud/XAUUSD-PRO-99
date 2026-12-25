package com.xauusdpro99.data.candle;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class CandleStoreRecoveryTest {
    private Candle bar(long start, double close, long received, boolean open) {
        return new Candle("XAUUSD", CandleTimeframe.M1, start, 2000, 2010, 1990,
                close, 1, 2, open, "BiQuote OHLC REST", received);
    }

    @Test public void restoresClosedHistoryWithoutLiveFeed() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "ohlc_recovery_test.db";
        context.deleteDatabase(name);
        long now = 1800000000000L;
        long start = now - 301 * 60000L;
        try {
            try (CandleStore store = new CandleStore(context, name)) {
                List<Candle> bars = new ArrayList<>();
                for (int i = 0; i < 301; i++) bars.add(bar(start + i * 60000L, 2001, now, false));
                store.saveNative(CandleTimeframe.M1, bars, now);
                store.saveNative(CandleTimeframe.M1, Arrays.asList(
                        bar(start + 300 * 60000L, 2005, now + 1, false),
                        bar(now, 2001, now + 1, true),
                        bar(start - 60000L, 3000, now + 1, false)), now + 1);
                store.saveNative(CandleTimeframe.M1, Arrays.asList(bar(start + 300 * 60000L, 2002, now, false)), now + 1);
            }
            try (CandleStore reopened = new CandleStore(context, name)) {
                List<Candle> history = reopened.loadNative(CandleTimeframe.M1, 1000, now + 1);
                assertEquals(301, history.size());
                assertEquals(2005, history.get(300).close, 0.0);
                assertEquals(now + 1, history.get(300).receivedAtMs);
                CandleEngine engine = new CandleEngine(CandleTimeframe.M1);
                engine.restoreNativeHistory(history, now + 1);
                assertEquals(300, engine.snapshot(now + 1).closed.size());
                assertEquals(CandleEngine.SourceStatus.STALE, engine.snapshot(now + 1).sourceStatus);
                assertEquals(0L, engine.snapshot(now + 1).lastResponseAtMs);
                engine.markUnavailable("offline");
                assertEquals(300, engine.snapshot(now + 1).closed.size());
                assertEquals(CandleEngine.SourceStatus.STALE, engine.snapshot(now + 1).sourceStatus);
            }
        } finally { context.deleteDatabase(name); }
    }
    @Test public void rollingNativeWindowsAccumulateAcrossReopen() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "ohlc_rolling_windows_test.db";
        context.deleteDatabase(name);
        long now = 1800000000000L;
        try {
            for (CandleTimeframe tf : new CandleTimeframe[]{CandleTimeframe.M1,CandleTimeframe.H1,CandleTimeframe.H4,CandleTimeframe.D1}) {
                int window = tf==CandleTimeframe.D1 ? 500 : 300;
                int total = tf==CandleTimeframe.D1 ? 1800 : 900;
                long step = tf.durationMs;
                long start = now - now%step - (total+1L)*step;
                for(int offset=0; offset<total; offset+=window/2) {
                    List<Candle> page=new ArrayList<>();
                    for(int i=offset;i<Math.min(total,offset+window);i++)
                        page.add(new Candle("XAUUSD",tf,start+i*step,2000,2010,1990,2001,1,2,false,"BiQuote OHLC REST",now));
                    try(CandleStore store=new CandleStore(context,name)) {
                        store.saveNative(tf,page,now);
                    }
                }
                try(CandleStore reopened=new CandleStore(context,name)) {
                    List<Candle> history=reopened.loadNative(tf,10000,now);
                    assertEquals(tf.name(),total,history.size());
                    for(int i=0;i<total;i++)assertEquals(start+i*step,history.get(i).openTimeMs);
                    if(tf==CandleTimeframe.H1){
                        List<Candle> liveSlice=new ArrayList<>();
                        for(Candle row:history.subList(total-300,total))
                            liveSlice.add(new Candle(row.symbol,tf,row.openTimeMs,row.open,row.high,row.low,row.close,row.volume,row.tickVolume,false,"BiQuote OHLC REST",now));
                        List<Candle> model=com.xauusdpro99.data.prediction.D1HourlyForecastEngine.extendNativeHistory(liveSlice,history,now);
                        assertEquals(900,model.size());
                        assertEquals("BiQuote OHLC SQLite",model.get(0).source);
                        assertEquals("BiQuote OHLC REST",model.get(899).source);
                        assertTrue(com.xauusdpro99.data.prediction.D1HourlyForecastEngine.extendNativeHistory(java.util.Collections.emptyList(),history,now).isEmpty());
                        android.util.Log.i("D1HourlyForecast","D1_NATIVE_H1_REOPEN_EXTENDED_HISTORY_VERIFIED");
                    }
                    CandleEngine engine=new CandleEngine(tf);
                    engine.restoreNativeHistory(history,now);
                    assertEquals(300,engine.snapshot(now).closed.size());
                    assertEquals(CandleEngine.SourceStatus.STALE,engine.snapshot(now).sourceStatus);
                }
            }
        } finally { context.deleteDatabase(name); }
    }
}
