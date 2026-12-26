package com.xauusdpro99.data.prediction;
import android.content.Context;
import android.database.Cursor;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.xauusdpro99.data.candle.*;
import java.io.File;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Real device SQLite read-only entry point, temporary fixture only. */
@RunWith(AndroidJUnit4.class)
public class AdaptiveAccuracyReadbackInstrumentTest {
    @Test public void verifiesStoredHourlyIssuanceWithoutRewriting(){
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="adaptive_accuracy_"+System.nanoTime()+".db";
        File file=ctx.getDatabasePath(name);
        long h=D1HourlyForecastEngine.HOUR,slot=1_735_689_600_000L,issued=slot-1_000,settled=slot+h+100;
        assertFalse(file.exists());
        assertTrue(D1HourlyAccuracyReadback.runFile(file,Collections.emptyMap(),settled).contains("Belum ada ledger"));
        assertFalse("Audit must not create DB",file.exists());
        D1HourlyForecastStore store=new D1HourlyForecastStore(ctx,name);
        try{
            D1HourlyForecastEngine.Row row=new D1HourlyForecastEngine.Row(slot,slot-h,D1HourlyForecastEngine.Direction.BULLISH,
                100,102,98,104,.63,.71,.52,1.25,2.5,25,31,"fixture","SEDANG",2);
            store.save(Collections.singletonList(row),issued);
            Candle outcome=new Candle("XAUUSD",CandleTimeframe.H1,slot,100,103,97,102,1,1,false,"BiQuote OHLC REST",settled);
            store.observe(Collections.singletonList(outcome),settled);
            String report=D1HourlyAccuracyReadback.runFile(file,Collections.emptyMap(),settled);
            assertTrue(report,report.contains("1j | aktual valid 1/1 | arah benar 1/1"));
            assertTrue(report,report.contains("Bukti kesalahan dengan konteks receipt-locked"));
            assertTrue(report,report.contains("belum dapat dinilai=1"));
            assertTrue(report,report.contains("bukan penerbitan asli"));
            assertEquals(3,store.getReadableDatabase().getVersion());
            try(Cursor c=store.getReadableDatabase().rawQuery("SELECT COUNT(*),issued FROM forecasts",null)){
                assertTrue(c.moveToFirst());assertEquals(1,c.getInt(0));assertEquals(issued,c.getLong(1));
            }
        }finally{store.close();ctx.deleteDatabase(name);}
        android.util.Log.i("AccuracyAudit","ADAPTIVE_ACCURACY_STORED_D1_READONLY_VERIFIED");
    }
}
