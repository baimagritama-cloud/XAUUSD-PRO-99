package com.xauusdpro99.data.prediction;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.xauusdpro99.data.candle.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Device fixture of real SQLite migrations, locked issuance and prospectively settled OHLC. */
@RunWith(AndroidJUnit4.class)
public class ForecastDriftStoreTest {
    @Test public void prospectiveRowsAndLegacyMigrations(){
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        verifyVisual(context);
        verifyNext(context);
        verifyHourly(context);
        android.util.Log.i("ForecastDrift","FORECAST_DRIFT_SQLITE_CAUSAL_COHORTS_AND_MIGRATIONS_VERIFIED");
    }
    private static final long MIN=60_000L,H=60*MIN,BASE=1_735_689_600_000L;
    private static Candle actual(CandleTimeframe tf,long open,boolean up,long received){
        return new Candle("XAUUSD",tf,open,100,103,97,up?102:98,1,1,false,"BiQuote OHLC REST",received);
    }
    private void verifyVisual(Context c){
        String name="drift_visual_"+System.nanoTime()+".db";
        SQLiteDatabase old=c.openOrCreateDatabase(name,Context.MODE_PRIVATE,null);
        long legacy=BASE-MIN;
        try{
            old.execSQL("CREATE TABLE visual (kind TEXT NOT NULL,frame TEXT NOT NULL,model TEXT NOT NULL,direction TEXT NOT NULL,window INTEGER NOT NULL,issued INTEGER NOT NULL,ends INTEGER NOT NULL,anchor REAL NOT NULL,result TEXT NOT NULL DEFAULT 'PENDING',actual REAL,PRIMARY KEY(kind,frame,window))");
            old.execSQL("CREATE INDEX visual_pending ON visual(kind,result,ends)");
            old.execSQL("INSERT INTO visual(kind,frame,model,direction,window,issued,ends,anchor,result,actual) VALUES('M1_CLOSE','M1','M1_RULE_V2','BULLISH',?,?,?,100,'BULLISH',102)",new Object[]{legacy,legacy+1,legacy+MIN});
            old.setVersion(1);
        }finally{old.close();}
        VisualForecastAudit.Store s=new VisualForecastAudit.Store(c,name);
        try{
            // Visual audit was extended to v3 for immutable M5 target receipts.
            // The original v1 fixture must traverse BOTH migration steps.
            assertEquals(3,s.getReadableDatabase().getVersion());
            try(android.database.Cursor migrated=s.getReadableDatabase().rawQuery(
                    "SELECT result,actual,settled_at,evidence,issued_probability,target_price,target_touch_at,target_touch_received_at FROM visual WHERE kind='M1_CLOSE' AND frame='M1' AND window=?",
                    new String[]{Long.toString(legacy)})){
                assertTrue("v1 forecast row must survive v3 migration",migrated.moveToFirst());
                assertEquals("BULLISH",migrated.getString(0));assertEquals(102d,migrated.getDouble(1),0);
                for(int col=2;col<8;col++)assertTrue("Legacy evidence must not be invented, column "+col,migrated.isNull(col));
                assertFalse("Legacy forecast row must remain unique",migrated.moveToNext());
            }
            assertEquals("Prob. 100% (n=1)",s.allStats().get(VisualForecastAudit.key("M1_CLOSE",CandleTimeframe.M1,"M1_RULE_V2","BULLISH")).label());
            for(int i=0;i<60;i++){
                long open=BASE+i*MIN,settled=open+MIN+100;
                s.insert("M1_CLOSE",CandleTimeframe.M1,"M1_RULE_V2","BULLISH",open,open+1000,open+MIN,100,
                    "BULLISH_BREAKOUT","Prob. 65% (n=31)");
                s.settleM1(Collections.singletonList(actual(CandleTimeframe.M1,open,i<30,settled)),settled);
            }
            // New M1 rows gain true prospective evidence/timing while the
            // M5-only target columns stay NULL. No inferred market touch.
            try(android.database.Cursor fresh=s.getReadableDatabase().rawQuery(
                    "SELECT settled_at,evidence,issued_probability,target_price,target_touch_at,target_touch_received_at FROM visual WHERE kind='M1_CLOSE' AND frame='M1' AND window=?",
                    new String[]{Long.toString(BASE)})){
                assertTrue(fresh.moveToFirst());assertEquals(BASE+MIN+100,fresh.getLong(0));
                assertEquals("BULLISH_BREAKOUT",fresh.getString(1));assertEquals("Prob. 65% (n=31)",fresh.getString(2));
                for(int col=3;col<6;col++)assertTrue("M1 cannot acquire M5 target evidence",fresh.isNull(col));
                assertFalse(fresh.moveToNext());
            }
            long now=BASE+61*MIN;
            String report=s.driftReport(now);
            assertTrue(report,report.contains("lama 100.0% (30/30) → baru 0.0% (0/30)"));
            assertTrue(report,report.contains("tidak dapat dinilai=1 dari 61"));
            String evidence=s.evidenceReport(now);
            assertTrue(evidence,evidence.contains("breakout pola candle tertutup"));
            assertTrue(evidence,evidence.contains("Prob. 65% (n=31)"));
            s.close();s=new VisualForecastAudit.Store(c,name);
            assertTrue(s.driftReport(now).contains("PERINGATAN PENURUNAN"));
        }finally{s.close();c.deleteDatabase(name);}
    }
    private void verifyNext(Context c){
        String name="drift_next_"+System.nanoTime()+".db";CandleForecastStore s=new CandleForecastStore(c,name);
        CandleTimeframe tf=CandleTimeframe.M5;long step=tf.durationMs,base=BASE-BASE%step;
        try{
            CandleEngine engine=new CandleEngine(tf);
            for(int i=0;i<60;i++){
                long open=base+i*step,settled=open+step+100;
                CandleForecastEngine.Forecast f=new CandleForecastEngine.Forecast(tf,open,open+1000,
                    CandleForecastEngine.Direction.BULLISH,3,1,"OHLC 3 candle bullish; ema/ADX/DI bearish; H1 bullish, H4 bullish",102d);
                assertEquals(1,s.apply(Collections.emptyMap(),Collections.singletonList(f),open+1000,open+1001).size());
                engine.replaceFromServer(Collections.singletonList(actual(tf,open,i<30,settled)),settled,"BiQuote OHLC REST");
                s.apply(Collections.singletonMap(tf,engine.snapshot(settled)),Collections.emptyList(),settled,settled+1);
            }
            String report=s.summary(base+61*step);
            assertTrue(report,report.contains("searah: OHLC 3 candle"));
            assertTrue(report,report.contains("berlawanan: ema/ADX/DI (bearish)"));
            assertTrue(report,report.contains("PERINGATAN PENURUNAN"));
        }finally{s.close();c.deleteDatabase(name);}
    }
    private void verifyHourly(Context c){
        String name="drift_hourly_"+System.nanoTime()+".db";SQLiteDatabase old=c.openOrCreateDatabase(name,Context.MODE_PRIVATE,null);
        long first=BASE-BASE%H,legacy=first-24*H;
        try{
            old.execSQL("CREATE TABLE forecasts (slot INTEGER NOT NULL,origin INTEGER NOT NULL,issued INTEGER NOT NULL,side TEXT NOT NULL,initial REAL NOT NULL,target REAL NOT NULL,lo REAL NOT NULL,hi REAL NOT NULL,support REAL NOT NULL,hit REAL NOT NULL,base_hit REAL NOT NULL,mae REAL NOT NULL,base_mae REAL NOT NULL,analogs INTEGER NOT NULL,n INTEGER NOT NULL,volatility TEXT NOT NULL,atr_ref REAL NOT NULL,actual_open REAL,actual_close REAL,actual_side TEXT,actual_vol TEXT,target_touched INTEGER NOT NULL DEFAULT 0,touch_evidence TEXT,PRIMARY KEY(slot,origin))");
            old.execSQL("INSERT INTO forecasts(slot,origin,issued,side,initial,target,lo,hi,support,hit,base_hit,mae,base_mae,analogs,n,volatility,atr_ref,actual_open,actual_close,actual_side,actual_vol) VALUES(?,?,?,'BULLISH',100,102,98,104,.7,.7,.5,1,2,25,31,'SEDANG',2,100,102,'BULLISH','TINGGI')",new Object[]{legacy,legacy-H,legacy-1000});
            old.setVersion(2);
        }finally{old.close();}
        D1HourlyForecastStore s=new D1HourlyForecastStore(c,name);
        try{
            assertEquals(3,s.getReadableDatabase().getVersion());
            assertTrue(s.past(legacy).contains("aktual 100.00"));
            for(int i=0;i<60;i++){
                long slot=first+i*24*H,settled=slot+H+100;
                D1HourlyForecastEngine.Row f=new D1HourlyForecastEngine.Row(slot,slot-H,D1HourlyForecastEngine.Direction.BULLISH,
                    100,102,98,104,.63,.71,.52,1.25,2.5,25,31,"fixture","SEDANG",2);
                s.save(Collections.singletonList(f),slot-1000);
                s.observe(Collections.singletonList(actual(CandleTimeframe.H1,slot,i<30,settled)),settled);
            }
            String report=s.report();
            assertTrue(report,report.contains("lama 100.0% (30/30) → baru 0.0% (0/30)"));
            assertTrue(report,report.contains("PERINGATAN PENURUNAN"));
            assertTrue(report,report.contains("tidak dapat dinilai=1 dari 61"));
            String detail=s.past(first);
            assertTrue(detail,detail.contains("Prob. 71% (n=31)"));
            assertTrue(detail,detail.contains("dukungan analog 63.0% (n=25)"));
            assertTrue(detail,detail.contains("uji arah kronologis 71.0% (n=31), pembanding 52.0%"));
            assertTrue(detail,detail.contains("MAE model/pembanding = 1.250/2.500 ATR"));
            assertTrue(detail,detail.contains("Hasil uji mendukung relatif pembanding"));
        }finally{s.close();c.deleteDatabase(name);}
    }
}

