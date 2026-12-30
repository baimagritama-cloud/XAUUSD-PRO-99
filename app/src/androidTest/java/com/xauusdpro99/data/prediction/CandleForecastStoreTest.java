package com.xauusdpro99.data.prediction;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.xauusdpro99.data.candle.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class CandleForecastStoreTest {
    @Test public void locksPredictionAndSettlesActualClosedCandle(){
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="forecast_instrumentation_"+System.nanoTime()+".db";
        CandleForecastStore store=new CandleForecastStore(context,db);
        CandleTimeframe tf=CandleTimeframe.M5;
        long target=1797552000000L-1797552000000L%tf.durationMs;
        long end=target+tf.durationMs;
        try{
            CandleForecastEngine.Forecast first=new CandleForecastEngine.Forecast(tf,target,target+1000,CandleForecastEngine.Direction.BULLISH,4,1,"test fixture; H1 bullish, H4 bullish",102d);
            CandleForecastEngine.Forecast duplicate=new CandleForecastEngine.Forecast(tf,target,target+2000,CandleForecastEngine.Direction.BEARISH,0,4,"contradictory fixture",98d);
            assertEquals(1,store.apply(Collections.emptyMap(),Collections.singletonList(first),target+1000,target+1001).size());
            assertTrue(store.apply(Collections.emptyMap(),Collections.singletonList(duplicate),target+2000,target+2001).isEmpty());
            assertEquals(102d,store.latest().get(tf).targetPrice,0);
            assertEquals("BULLISH",store.latest().get(tf).label);
            assertEquals("PENDING",store.latest().get(tf).result);
            store.recordTouch(tf,target,target+1000); // before persisted issuance
            assertEquals(0,store.latest().get(tf).touchAt);
            store.recordTouch(tf,target,end); // after expiration
            assertEquals(0,store.latest().get(tf).touchAt);
            store.recordTouch(tf,target,target+3000);store.recordTouch(tf,target,target+4000);
            assertEquals(target+3000,store.latest().get(tf).touchAt);
            // A late attempt cannot manufacture a historical prediction.
            CandleForecastEngine.Forecast late=new CandleForecastEngine.Forecast(CandleTimeframe.M15,target,target+31000,CandleForecastEngine.Direction.BULLISH,4,0,"late fixture");
            store.apply(Collections.emptyMap(),Collections.singletonList(late),target+31000,target+31001);
            assertFalse(store.latest().containsKey(CandleTimeframe.M15));
            CandleEngine engine=new CandleEngine(tf);
            engine.replaceFromServer(Collections.singletonList(new Candle("XAUUSD",tf,target,100,103,97,98,1,1,true,"BiQuote OHLC REST",target+5000)),target+5000,"BiQuote OHLC REST");
            store.apply(Collections.singletonMap(tf,engine.snapshot(target+5000)),Collections.emptyList(),target+5000,target+5001);
            assertEquals("PENDING",store.latest().get(tf).result);
            store.close();
            store=new CandleForecastStore(context,db);
            assertEquals("BULLISH",store.latest().get(tf).label);
            assertEquals(target+3000,store.latest().get(tf).touchAt);
            assertTrue(store.summary(target+4000).contains("SUDAH TERSENTUH"));
            engine.replaceFromServer(Collections.singletonList(new Candle("XAUUSD",tf,target,100,103,94,95,1,1,false,"BiQuote OHLC REST",end+1000)),end+1000,"BiQuote OHLC REST");
            store.apply(Collections.singletonMap(tf,engine.snapshot(end+1000)),Collections.emptyList(),end+1000,end+1001);
            assertEquals("BEARISH",store.latest().get(tf).result);
            assertEquals("Prob. —",CandleForecastStore.probability(store.getReadableDatabase(),tf,CandleForecastEngine.VERSION,"BULLISH",target+1000));
            assertEquals("Prob. 0% (n=1)",CandleForecastStore.probability(store.getReadableDatabase(),tf,CandleForecastEngine.VERSION,"BULLISH",end+1001));
            assertEquals("Prob. —",CandleForecastStore.calibratedProbability(store.getReadableDatabase(),tf,CandleForecastEngine.VERSION,"BULLISH",target+1000));
            assertEquals("Prob. 0% (LIVE n=1, belum terkalibrasi)",CandleForecastStore.calibratedProbability(store.getReadableDatabase(),tf,CandleForecastEngine.VERSION,"BULLISH",end+1001));
            assertEquals("Prob. —",CandleForecastStore.probability(store.getReadableDatabase(),tf,"OTHER_MODEL","BULLISH",end+1001));
            assertTrue(store.summary(end+1001).contains("Arah bullish/bearish: 0.0% (0/1) [sampel kecil]"));
            assertTrue(store.summary(end+1001).contains("H1/H4 BULLISH: arah 0.0% (0/1)"));
            assertTrue(store.summary(end+1001).contains("Target tersentuh dalam range candle ["+CandleForecastEngine.VERSION+"]: 1/1 (bukan bukti sesudah suara)"));
            try(android.database.Cursor row=store.getReadableDatabase().rawQuery("SELECT actual_open,actual_close FROM forecasts WHERE frame=?",new String[]{"M5"})){
                assertTrue(row.moveToFirst());assertEquals(100d,row.getDouble(0),0d);assertEquals(95d,row.getDouble(1),0d);
                assertFalse(row.moveToNext());
            }
            android.util.Log.i("CandleForecast","FORECAST_SQLITE_LOCK_AND_ACTUAL_CLOSED_OUTCOME_VERIFIED");
        }finally{store.close();context.deleteDatabase(db);}
        verifyVersionOneUpgradePreservesForecast(context);
        verifyD1TargetTouch(context);
        verifyVisualProbabilities(context);
        verifyM5HorizonSettlement(context);
        verifyGuardedFastLane(context);
        verifyAdaptiveDirectionPairs(context);
    }
    private void verifyM5HorizonSettlement(Context context){
        String db="m5_horizon_"+System.nanoTime()+".db";
        VisualForecastAudit.Store store=new VisualForecastAudit.Store(context,db);
        CandleTimeframe tf=CandleTimeframe.M5;long step=tf.durationMs,start=1797552000000L;
        start-=start%step;long now=start+6*step+1000;
        try{
            for(int h:new int[]{2,3,6})store.insert("M5_HORIZON_"+(h*5),tf,M5HorizonForecast.VERSION,"BULLISH",start,start+1000,start+h*step,100);
            store.insert("M5_HORIZON_10",tf,M5HorizonForecast.VERSION,"BEARISH",start,start+2000,start+2*step,100);
            double[] close={99,98,101,102,103,104};List<Candle> bars=new ArrayList<>();
            for(int j=0;j<close.length;j++){
                long open=start+j*step;double o=j==0?100:close[j-1],c=close[j];
                bars.add(new Candle("XAUUSD",tf,open,o,Math.max(o,c)+1,Math.min(o,c)-1,c,1,1,false,"BiQuote OHLC REST",open+step+10));
            }
            ArrayList<Candle> gap=new ArrayList<>(bars);gap.remove(1);
            store.settleM5Horizons(gap,now);assertTrue(store.allStats().isEmpty());
            store.settleM5Horizons(bars.subList(0,2),start+2*step+500);
            String k10=VisualForecastAudit.key("M5_HORIZON_10",tf,M5HorizonForecast.VERSION,"BULLISH");
            String k15=VisualForecastAudit.key("M5_HORIZON_15",tf,M5HorizonForecast.VERSION,"BULLISH");
            String k30=VisualForecastAudit.key("M5_HORIZON_30",tf,M5HorizonForecast.VERSION,"BULLISH");
            assertEquals("Prob. 0% (n=1)",store.allStats().get(k10).label());
            assertFalse(store.allStats().containsKey(k15));assertFalse(store.allStats().containsKey(k30));
            store.settleM5Horizons(bars,now);
            assertEquals("Prob. 100% (n=1)",store.allStats().get(k15).label());
            assertEquals("Prob. 100% (n=1)",store.allStats().get(k30).label());
            assertEquals("Prob. 0% (n=1)",store.allStats().get(k10).label());
            store.close();store=new VisualForecastAudit.Store(context,db);
            assertEquals("Prob. 100% (n=1)",store.allStats().get(k30).label());
            java.util.Map<String,LiveOutcomeCalibration.Result> calibrated=store.calibration(now).evaluate();
            assertEquals(3,calibrated.size());
            assertEquals(0,calibrated.get(k10+":close 10m").hits);
            assertEquals(1,calibrated.get(k15+":close 15m").hits);
            assertEquals(1,calibrated.get(k30+":close 30m").hits);
            for(LiveOutcomeCalibration.Result v:calibrated.values()){assertEquals(1,v.n);assertFalse(v.calibrated);}
            assertTrue(calibrated.get(k30+":close 30m").label().contains("belum terkalibrasi"));
            android.util.Log.i("CandleForecast","REAL_MARKET_CALIBRATION_SEPARATE_HORIZONS_VERIFIED");
            String report=store.m5SettledReport(now);
            assertTrue(report.contains("10 menit:"));assertTrue(report.contains("15 menit:"));assertTrue(report.contains("30 menit:"));
            assertTrue(report.contains("aktual BEARISH @ 98.00"));assertTrue(report.contains("aktual BULLISH @ 101.00"));assertTrue(report.contains("aktual BULLISH @ 104.00"));
            assertTrue(report.contains(MarketChatEngine.time(start+2*step)));assertTrue(report.contains(MarketChatEngine.time(start+6*step)));
            assertTrue(report.contains("SALAH"));assertTrue(report.contains("BENAR"));
            android.util.Log.i("CandleForecast","M5_HORIZON_SEPARATE_CLOSE_AND_PULLBACK_GAP_VERIFIED");
        }finally{store.close();context.deleteDatabase(db);}
    }
    private void verifyVisualProbabilities(Context context){
        String name="visual_accuracy_"+System.nanoTime()+".db";
        VisualForecastAudit.Store store=new VisualForecastAudit.Store(context,name);
        long open=1797552000000L,end=open+60_000L;
        try{
            store.insert("M1_CLOSE",CandleTimeframe.M1,"M1_RULE_V2","BULLISH",open,open+100,end,100);
            store.insert("M1_PREVIEW",CandleTimeframe.M1,"M1_PREVIEW_V1","BEARISH",open,open-1000,end,100);
            store.insert("CHART_END",CandleTimeframe.H1,"RULE_V2_HORIZON","BULLISH",open,open,open+3_600_000L,100);
            store.insert("CHART_END",CandleTimeframe.H4,"RULE_V2_HORIZON","BEARISH",open,open,open+14_400_000L,100);
            assertTrue(store.allStats().isEmpty());
            Candle actual=new Candle("XAUUSD",CandleTimeframe.M1,open,100,103,99,102,1,1,false,"BiQuote OHLC REST",end+10);
            store.settleM1(Collections.singletonList(actual),end+10);
            String confirmed=VisualForecastAudit.key("M1_CLOSE",CandleTimeframe.M1,"M1_RULE_V2","BULLISH");
            String preview=VisualForecastAudit.key("M1_PREVIEW",CandleTimeframe.M1,"M1_PREVIEW_V1","BEARISH");
            assertEquals("Prob. 100% (n=1)",store.allStats().get(confirmed).label());
            assertEquals("Prob. 0% (n=1)",store.allStats().get(preview).label());
            String h1=VisualForecastAudit.key("CHART_END",CandleTimeframe.H1,"RULE_V2_HORIZON","BULLISH");
            String h4=VisualForecastAudit.key("CHART_END",CandleTimeframe.H4,"RULE_V2_HORIZON","BEARISH");
            assertFalse(store.allStats().containsKey(h1));
            assertEquals(0,store.settleChart(open+3_600_000L-1,102,open+3_600_000L-1));
            assertEquals(1,store.settleChart(open+3_600_000L+100,102,open+3_600_000L+100));
            assertEquals("Prob. 100% (n=1)",store.allStats().get(h1).label());
            assertEquals(1,store.settleChart(open+14_400_000L+16_000,95,open+14_400_000L+16_000));
            assertFalse(store.allStats().containsKey(h4)); // missing endpoint cannot be a loss or a hit
            store.close();store=new VisualForecastAudit.Store(context,name);
            assertEquals("Prob. 100% (n=1)",store.allStats().get(h1).label());
            assertEquals("Prob. 0% (n=1)",store.allStats().get(preview).label());
            // A bullish body can be a bearish endpoint relative to the frozen issue quote.
            long open2=end,end2=end+60_000L;
            store.insert("M1_CLOSE",CandleTimeframe.M1,"M1_RULE_V2","BULLISH",open2,open2+100,end2,103);
            store.settleM1(Collections.singletonList(new Candle("XAUUSD",CandleTimeframe.M1,open2,100,104,99,102,1,1,false,"BiQuote OHLC REST",end2+10)),end2+10);
            java.util.Map<String,LiveOutcomeCalibration.Result> scoped=store.calibration(open+14_400_000L+16_000).evaluate();
            assertEquals(2,scoped.get(confirmed+":close 1m").hits);
            String anchor=VisualForecastAudit.key("M1_ANCHOR_CLOSE",CandleTimeframe.M1,"M1_RULE_V2","BULLISH")+":acuan LIVE ke close 1m";
            assertEquals(2,scoped.get(anchor).n);assertEquals(1,scoped.get(anchor).hits);assertFalse(scoped.get(anchor).calibrated);
            android.util.Log.i("CandleForecast","M1_ANCHOR_VS_BODY_CALIBRATION_VERIFIED");
            android.util.Log.i("CandleForecast","VISUAL_PROBABILITY_HORIZON_MODEL_AND_MISSING_ISOLATION_VERIFIED");
        }finally{store.close();context.deleteDatabase(name);}
    }
    private void verifyVersionOneUpgradePreservesForecast(Context context){
        String name="forecast_v1_upgrade_"+System.nanoTime()+".db";
        android.database.sqlite.SQLiteDatabase old=context.openOrCreateDatabase(name,Context.MODE_PRIVATE,null);
        try{
            old.execSQL("CREATE TABLE forecasts (frame TEXT NOT NULL,target_open INTEGER NOT NULL,target_close INTEGER NOT NULL,generated_at INTEGER NOT NULL,stored_at INTEGER NOT NULL,version TEXT NOT NULL,prediction TEXT NOT NULL,bullish INTEGER NOT NULL,bearish INTEGER NOT NULL,evidence TEXT NOT NULL,result TEXT NOT NULL DEFAULT 'PENDING',actual_open REAL,actual_close REAL,settled_at INTEGER,PRIMARY KEY(frame,target_open))");
            old.execSQL("CREATE INDEX forecast_pending ON forecasts(frame,result,target_close)");
            old.execSQL("INSERT INTO forecasts (frame,target_open,target_close,generated_at,stored_at,version,prediction,bullish,bearish,evidence) VALUES ('M5',1797552000000,1797552300000,1797552001000,1797552001001,'RULE_V1','BULLISH',4,1,'old fixture')");
            old.setVersion(1);
        }finally{old.close();}
        CandleForecastStore migrated=new CandleForecastStore(context,name);
        try{
            CandleForecastStore.Latest restored=migrated.latest().get(CandleTimeframe.M5);
            assertNotNull(restored);assertEquals("BULLISH",restored.label);assertEquals("PENDING",restored.result);
            assertTrue(Double.isNaN(restored.targetPrice));
            assertEquals(3,migrated.getReadableDatabase().getVersion());
            assertEquals(0,restored.touchAt);
            android.util.Log.i("CandleForecast","FORECAST_V1_MIGRATION_PRESERVED");
        }finally{migrated.close();context.deleteDatabase(name);}
    }
    private void verifyD1TargetTouch(Context context){
        String name="hour_touch_"+System.nanoTime()+".db";
        long h=3_600_000L,slot=1797552000000L/h*h+h,now=slot-1000;
        D1HourlyForecastStore store=new D1HourlyForecastStore(context,name);
        try{
            D1HourlyForecastEngine.Row row=new D1HourlyForecastEngine.Row(slot,slot-h,D1HourlyForecastEngine.Direction.BULLISH,100,102,98,104,.7,.7,.5,1,2,20,25,"fixture","SEDANG",2);
            store.save(Collections.singletonList(row),now);
            ForecastTargetTouch.HourRanges quotes=new ForecastTargetTouch.HourRanges();
            quotes.observe(slot-500,slot-500,105);
            quotes.observe(slot+100,slot+100,101);
            store.observeLive(quotes.snapshot());
            assertFalse(store.current(slot+100).touched);
            assertTrue(store.past(slot).contains("BELUM TERSENTUH"));
            quotes.observe(slot+200,slot+200,102);
            store.observeLive(quotes.snapshot());
            assertTrue(store.current(slot+200).touched);
            assertTrue(store.past(slot).contains("SUDAH TERSENTUH"));
            store.close();store=new D1HourlyForecastStore(context,name);
            assertTrue(store.current(slot+1000).touched);
            assertTrue(store.past(slot).contains("LIVE"));
            Candle settled=new Candle("XAUUSD",CandleTimeframe.H1,slot,100,103,99,102,1,1,false,"BiQuote OHLC REST",slot+h+100);
            store.observe(Collections.singletonList(settled),slot+h+100);
            String audit=store.report();assertTrue(audit.contains("KALIBRASI REAL MARKET D1 PER JAM"));
            String scope=D1HourlyForecastStore.calibrationKey(slot,slot-h,"D1_NATIVE_H1_ANALOG_V1","BULLISH");
            assertEquals(1,store.calibrationSnapshot().get(scope).n);assertFalse(store.calibrationSnapshot().get(scope).calibrated);
            assertTrue(D1HourlyForecastStore.probabilityFor(row,store.calibrationSnapshot()).contains("belum terkalibrasi"));
            android.util.Log.i("CandleForecast","D1_HOUR_LIVE_CALIBRATION_SCOPE_VERIFIED");
            android.util.Log.i("CandleForecast","TARGET_TOUCH_SLOT_AND_PERSISTENCE_VERIFIED");
        }finally{store.close();context.deleteDatabase(name);}
    }
    private void verifyGuardedFastLane(Context context){
        String name="forecast_epoch_"+System.nanoTime()+".db";
        CandleForecastStore store=new CandleForecastStore(context,name);
        CandleTimeframe tf=CandleTimeframe.M5;
        long target=1797552000000L;
        CandleForecastEngine.Forecast f=new CandleForecastEngine.Forecast(tf,target,target+1000,CandleForecastEngine.Direction.BULLISH,4,0,"fast fixture",102);
        List<CandleForecastEngine.Forecast> rows=Collections.singletonList(f);
        try{
            assertTrue(store.apply(Collections.emptyMap(),rows,target+1000,target+1001,()->false,()->true).isEmpty());
            assertTrue(store.latest().isEmpty());
            assertTrue(store.apply(Collections.emptyMap(),rows,target+1000,target+1001,()->true,()->false).isEmpty());
            assertTrue(store.latest().isEmpty());
            java.util.concurrent.atomic.AtomicInteger checks=new java.util.concurrent.atomic.AtomicInteger();
            assertTrue(store.apply(Collections.emptyMap(),rows,target+1000,target+1001,()->true,()->checks.incrementAndGet()==1).isEmpty());
            assertTrue(store.latest().isEmpty()); // transaction rolled back after insertion if source lost
            assertEquals(1,store.apply(Collections.emptyMap(),rows,target+1000,target+1001,()->true,()->true).size());
            assertTrue(store.apply(Collections.emptyMap(),rows,target+1000,target+1002,()->true,()->true).isEmpty());
            assertEquals("BULLISH",store.latest().get(tf).label);
            android.util.Log.i("CandleForecast","FAST_FORECAST_EPOCH_AND_DEDUP_VERIFIED");
        }finally{store.close();context.deleteDatabase(name);}
    }

    private void verifyAdaptiveDirectionPairs(Context context){
        String name="adaptive_direction_"+System.nanoTime()+".db";
        AdaptiveDirectionAudit.Store store=new AdaptiveDirectionAudit.Store(context,name);
        CandleTimeframe tf=CandleTimeframe.M5;long start=1797552000000L;
        start-=Math.floorMod(start,tf.durationMs);long issue=start+50*tf.durationMs,late=issue+10*tf.durationMs;
        try{
            List<Candle> actual=new ArrayList<>();
            // The 40 settled examples all favor reversal. Their observations
            // were unavailable at the historical issue time, so cannot pick a winner then.
            for(int i=0;i<40;i++){
                long open=start+i*tf.durationMs,end=open+tf.durationMs;
                store.insert("NEXT_CLOSE",tf,"RULE",1,open,open+100,end,0,"UDUX");
                actual.add(new Candle("XAUUSD",tf,open,100,101,97,98,1,1,false,"BiQuote OHLC REST",late));
            }
            store.settleClosed(tf,actual,late);
            store.insert("NEXT_CLOSE",tf,"RULE",1,issue,issue+100,issue+tf.durationMs,0,"UDUX");
            try(android.database.Cursor c=store.getReadableDatabase().rawQuery("SELECT chosen,shadow,actual FROM pair WHERE window=?",new String[]{Long.toString(issue)})){
                assertTrue(c.moveToFirst());assertEquals(0,c.getInt(0));assertEquals(1,c.getInt(1));assertTrue(c.isNull(2));}
            long next=late+tf.durationMs,end=next+tf.durationMs;
            store.insert("NEXT_CLOSE",tf,"RULE",1,next,next+100,end,0,"UDUX");
            store.insert("NEXT_CLOSE",tf,"CHANGED",-1,next,next+200,end,0,"DUXX");
            store.close();store=new AdaptiveDirectionAudit.Store(context,name);
            try(android.database.Cursor c=store.getReadableDatabase().rawQuery("SELECT chosen,shadow,inc,model,issued FROM pair WHERE window=?",new String[]{Long.toString(next)})){
                assertTrue(c.moveToFirst());assertEquals(1,c.getInt(0));assertEquals(-1,c.getInt(1));assertEquals(1,c.getInt(2));assertEquals("RULE",c.getString(3));assertEquals(next+100,c.getLong(4));}
            Candle candidate=new Candle("XAUUSD",tf,next,100,101,97,98,1,1,false,"candidate history",end+100);
            store.settleClosed(tf,Collections.singletonList(candidate),end+100);
            try(android.database.Cursor c=store.getReadableDatabase().rawQuery("SELECT actual FROM pair WHERE window=?",new String[]{Long.toString(next)})){assertTrue(c.moveToFirst());assertTrue(c.isNull(0));}
            Candle actualNext=new Candle("XAUUSD",tf,next,100,101,97,98,1,1,false,"BiQuote OHLC REST",end+200);
            store.settleClosed(tf,Collections.singletonList(actualNext),end+200);
            store.insert("CHART_END",CandleTimeframe.H1,"RULE",-1,next,next,end,100,"DXXX");
            store.insert("CHART_END",CandleTimeframe.H4,"RULE",1,next,next,end+60000,100,"UXXX");
            store.settleQuote(end-1,end-1,98);
            store.settleQuote(end+100,end+100,98);
            store.settleQuote(end+76000,end+76000,102); // H4 endpoint missing, not scored.
            String report=store.report();
            assertTrue(report.contains("NEXT_CLOSE M5 [RULE]"));
            assertTrue(report.contains("CHART_END H1 [RULE]"));
            assertTrue(report.contains("CHART_END H4 [RULE]"));
            assertTrue(report.contains("hilang 1"));
            try(android.database.Cursor c=store.getReadableDatabase().rawQuery("SELECT actual FROM pair WHERE kind='CHART_END' ORDER BY frame",null)){
                assertTrue(c.moveToFirst());assertEquals(-1,c.getInt(0));assertTrue(c.moveToNext());assertEquals(2,c.getInt(0));}
            android.util.Log.i("CandleForecast","ADAPTIVE_PAIR_CAUSAL_LOCK_SOURCE_HORIZON_VERIFIED");
        }finally{store.close();context.deleteDatabase(name);}
    }

}

