package com.xauusdpro99.data.prediction;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.xauusdpro99.data.candle.CandleTimeframe;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.*;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.prediction.CandlePathEngine.*;

@RunWith(AndroidJUnit4.class)
public class CandlePathStoreTest {
    @Test public void locksZonesAndPersistsObservedOrderAfterReopen(){
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="test_path_"+System.nanoTime()+".db";
        long open=1_800_000L,locked=open+1000;
        Plan p=select(CandleTimeframe.M3,open,locked,true,4,new Quote(locked-1,locked-1,100),
            Arrays.asList(new Zone(true,98,99,open),new Zone(false,101,102,open)));
        assertNotNull(p);
        try{
            try(CandlePathAudit.Store db=new CandlePathAudit.Store(context,name)){
                assertTrue(db.insert(p));assertFalse(db.insert(p));
                assertTrue(db.report(locked,Collections.emptyMap()).contains("Turun ke A 98.00–99.00"));
                assertTrue(db.report(locked,Collections.emptyMap()).contains("belum teruji"));
                Tracker a=new Tracker(p);
                a.observe(new Quote(locked+1000,locked+1000,98.5),locked+1000);
                a.observe(new Quote(locked+2000,locked+2000,101.5),locked+2000);
                assertEquals(Outcome.BOTH_ORDERED,a.outcome);db.finish(a);
            }
            try(CandlePathAudit.Store db=new CandlePathAudit.Store(context,name)){
                String report=db.report(p.close+1,Collections.emptyMap());
                assertTrue(report.contains("A lalu B teramati"));assertTrue(report.contains("100.0% (1/1) [sampel kecil]"));
                android.util.Log.i("CandlePathAudit","CANDLE_PATH_SQLITE_PROSPECTIVE_ORDER_VERIFIED");
                verifyV2PairedEvidence(context);
            }
        }finally{context.deleteDatabase(name);}
    }
    private static void verifyV2PairedEvidence(Context context){
        String name="test_path_v2_"+System.nanoTime()+".db";
        long open=1_800_000L,lock=open+4_000L;
        // Upgrade a real legacy schema, not just a fresh v2 database.
        try{
            try(android.database.sqlite.SQLiteDatabase legacy=context.openOrCreateDatabase(name,Context.MODE_PRIVATE,null)){
                legacy.execSQL("CREATE TABLE paths (frame TEXT NOT NULL, candle INTEGER NOT NULL, locked INTEGER NOT NULL, ends INTEGER NOT NULL, description TEXT NOT NULL, result TEXT NOT NULL, first_at INTEGER NOT NULL DEFAULT 0, second_at INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(frame,candle))");
                legacy.execSQL("INSERT INTO paths(frame,candle,locked,ends,description,result) VALUES ('M5',1500000,1501000,1800000,'fixture lama','FIRST_ONLY')");
                legacy.setVersion(1);
            }
            java.util.List<Quote> tape=new java.util.ArrayList<>();
            double[] prices={100.35,100.28,100.15,100.10,100.02};
            for(int i=0;i<prices.length;i++)tape.add(new Quote(open+i*1000,open+i*1000,prices[i]));
            Plan v2=selectOrdered(CandleTimeframe.M5,open,lock,4,tape.get(4),
                  Arrays.asList(new Zone(true,98,99,open),new Zone(false,101,102,open)),tape,UP);
            assertNotNull(v2);assertTrue(v2.downFirst);assertEquals(UP,v2.nearest);
            try(CandlePathAudit.Store db=new CandlePathAudit.Store(context,name)){
                CandleForecastEngine.Forecast f=new CandleForecastEngine.Forecast(CandleTimeframe.M5,open,lock,CandleForecastEngine.Direction.BEARISH,0,4,"fixture");
                db.observeOpportunity(f,lock);db.observeOpportunity(f,lock);
                assertTrue(db.insert(v2));
                Tracker t=new Tracker(v2);
                t.observe(new Quote(lock+500,lock+500,99),lock+500);
                t.observe(new Quote(lock+600,lock+600,99.1),lock+600);
                assertEquals(DOWN,t.verifiedFirst);
                db.saveFirst(t,lock+700);
                t.breakCoverage();db.finish(t,lock+900);
                String report=db.report(lock+900,Collections.emptyMap());
                assertTrue(report.contains("V2: 1/1 analisis mengunci jalur"));
                assertTrue(report.contains("zona terdekat: V2 100.0% (1/1) [sampel kecil] | pembanding 0.0% (0/1)"));
                assertTrue(report.contains("Histori V1 A→B:"));
                assertEquals(3,db.getReadableDatabase().getVersion());
                java.util.Map<String,LiveOutcomeCalibration.Result> calibrated=db.calibration(v2.close+1).evaluate();
                LiveOutcomeCalibration.Result first=calibrated.get(LivePathCalibration.key("M5",DOWN,"FIRST_MODEL"));
                LiveOutcomeCalibration.Result full=calibrated.get(LivePathCalibration.key("M5",DOWN,"A_TO_B"));
                assertEquals(1,first.n);assertEquals(1,first.hits);assertFalse(first.calibrated);
                assertEquals(0,full.n);
                assertEquals(0,calibrated.get(LivePathCalibration.key("M5",DOWN,"FIRST_NEAREST")).hits);
                try(android.database.Cursor proof=db.getReadableDatabase().rawQuery("SELECT first_verified_at,settled_at FROM paths WHERE frame='M5' AND candle=?",new String[]{Long.toString(open)})){
                    assertTrue(proof.moveToFirst());assertEquals(lock+700,proof.getLong(0));assertEquals(lock+900,proof.getLong(1));
                }
                assertTrue(db.report(v2.close+1,Collections.emptyMap()).contains("KALIBRASI JALUR DUA ARAH"));
                android.util.Log.i("CandlePathAudit","PATH_REAL_MARKET_CALIBRATION_MIGRATION_VERIFIED");
            }
            android.util.Log.i("CandlePathAudit","CANDLE_PATH_V2_PAIRED_FIRST_AND_LEGACY_MIGRATION_VERIFIED");
        }finally{context.deleteDatabase(name);}
    }
}
