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
            engine.replaceFromServer(Collections.singletonList(new Candle("XAUUSD",tf,target,100,103,94,95,1,1,false,"BiQuote OHLC REST",end+1000)),end+1000,"BiQuote OHLC REST");
            store.apply(Collections.singletonMap(tf,engine.snapshot(end+1000)),Collections.emptyList(),end+1000,end+1001);
            assertEquals("BEARISH",store.latest().get(tf).result);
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
            assertEquals(2,migrated.getReadableDatabase().getVersion());
            android.util.Log.i("CandleForecast","FORECAST_V1_MIGRATION_PRESERVED");
        }finally{migrated.close();context.deleteDatabase(name);}
    }
}
