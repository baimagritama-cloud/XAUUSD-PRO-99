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
            CandleForecastEngine.Forecast first=new CandleForecastEngine.Forecast(tf,target,target+1000,CandleForecastEngine.Direction.BULLISH,4,1,"test fixture");
            CandleForecastEngine.Forecast duplicate=new CandleForecastEngine.Forecast(tf,target,target+2000,CandleForecastEngine.Direction.BEARISH,0,4,"contradictory fixture");
            store.apply(Collections.emptyMap(),Collections.singletonList(first),target+1000,target+1001);
            store.apply(Collections.emptyMap(),Collections.singletonList(duplicate),target+2000,target+2001);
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
            assertTrue(store.summary(end+1001).contains("Teruji: 1 | tepat 0 | salah 1"));
            try(android.database.Cursor row=store.getReadableDatabase().rawQuery("SELECT actual_open,actual_close FROM forecasts WHERE frame=?",new String[]{"M5"})){
                assertTrue(row.moveToFirst());assertEquals(100d,row.getDouble(0),0d);assertEquals(95d,row.getDouble(1),0d);
                assertFalse(row.moveToNext());
            }
            android.util.Log.i("CandleForecast","FORECAST_SQLITE_LOCK_AND_ACTUAL_CLOSED_OUTCOME_VERIFIED");
        }finally{store.close();context.deleteDatabase(db);}
    }
}
