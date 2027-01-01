package com.xauusdpro99.data.prediction;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.xauusdpro99.data.candle.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class M5TargetReceiptStoreTest {
    @Test public void persistsOlderTargetsThroughRolloverRestartAndUpgrade(){
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="visual_m5_target_"+System.nanoTime()+".db";
        long a=1798729200000L, step=300_000L, end=a+6*step;
        // v2 on-device history must survive upgrade without manufacturing a target.
        SQLiteDatabase old=context.openOrCreateDatabase(name,Context.MODE_PRIVATE,null);
        old.execSQL("CREATE TABLE visual (kind TEXT NOT NULL,frame TEXT NOT NULL,model TEXT NOT NULL,direction TEXT NOT NULL,window INTEGER NOT NULL,issued INTEGER NOT NULL,ends INTEGER NOT NULL,anchor REAL NOT NULL,result TEXT NOT NULL DEFAULT 'PENDING',actual REAL,settled_at INTEGER,evidence TEXT,issued_probability TEXT,PRIMARY KEY(kind,frame,window))");
        old.execSQL("CREATE INDEX visual_pending ON visual(kind,result,ends)");
        old.execSQL("INSERT INTO visual(kind,frame,model,direction,window,issued,ends,anchor,result,actual,settled_at) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                new Object[]{"M5_HORIZON_10","M5",M5HorizonForecast.VERSION,"BULLISH",a-3*step,a-3*step+1000,a-step,100d,"BULLISH",101d,a-step+1000});
        old.setVersion(2);old.close();
        VisualForecastAudit.Store store=new VisualForecastAudit.Store(context,name);
        try{
            assertEquals(3,store.getWritableDatabase().getVersion());
            assertTrue(store.m5SettledReport(a).contains("Target teknis: tidak tercatat"));
            assertTrue(store.m5SettledReport(a).contains("BENAR"));
            // First issuance stays fixed even if a duplicate proposes a different target.
            for(int m:new int[]{10,15,30})store.insert("M5_HORIZON_"+m,CandleTimeframe.M5,M5HorizonForecast.VERSION,"BULLISH",a,a+1000,a+m*60_000L,100d,"fixture","Prob. —",102d);
            store.insert("M5_HORIZON_30",CandleTimeframe.M5,M5HorizonForecast.VERSION,"BEARISH",a,a+2000,end,100d,"duplicate","Prob. —",90d);
            store.insert("M5_HORIZON_30",CandleTimeframe.M5,M5HorizonForecast.VERSION,"BULLISH",a+step,a+step+1000,end+step,100d,"new origin","Prob. —",110d);
            store.close();store=new VisualForecastAudit.Store(context,name);
            long at=a+11*60_000L; // within 15/30, but old 10 expired; later origin active.
            M5TargetReceiptBook book=new M5TargetReceiptBook();
            for(M5TargetReceiptBook.Entry e:store.activeM5Targets(at))book.restore(e,at);
            List<M5TargetReceiptBook.Entry> hits=book.reserveHits(at,at+100,103d);
            assertEquals(2,hits.size());
            for(M5TargetReceiptBook.Entry h:hits){
                assertEquals(a,h.window);assertEquals(102d,h.target,0);
                assertFalse(store.recordM5TargetTouch(h,h.issued-1,h.issued,103d)); // before issuance
                assertFalse(store.recordM5TargetTouch(h,at-16000,at,103d)); // stale
                assertTrue(store.recordM5TargetTouch(h,at,at+100,103d));
                assertFalse(store.recordM5TargetTouch(h,at+1000,at+1001,104d)); // first receipt immutable
                book.completed(h,true);
            }
            store.close();store=new VisualForecastAudit.Store(context,name);
            assertEquals(1,store.activeM5Targets(at+2000).size()); // only later unhit target survives
            try(Cursor c=store.getReadableDatabase().rawQuery("SELECT target_price,target_touch_at,target_touch_received_at FROM visual WHERE kind='M5_HORIZON_30' AND window=?",new String[]{Long.toString(a)})){
                assertTrue(c.moveToFirst());assertEquals(102d,c.getDouble(0),0);assertEquals(at,c.getLong(1));assertEquals(at+100,c.getLong(2));
            }
            // A true intrahorizon target hit can coexist with a wrong endpoint direction.
            List<Candle> actual=new ArrayList<>();
            for(int i=0;i<6;i++)actual.add(new Candle("XAUUSD",CandleTimeframe.M5,a+i*step,100,104,98,99,0,0,false,"BiQuote OHLC REST",end+1000));
            store.settleM5Horizons(actual,end+1000);
            String report=store.m5SettledReport(end+1000);
            assertTrue(report.contains("SUDAH TERSENTUH"));assertTrue(report.contains("SALAH"));
            assertTrue(report.contains("BELUM ADA BUKTI TERSENTUH LIVE (cakupan tick tidak dijamin)"));
            assertTrue(report.contains("Target teknis: tidak tercatat"));
            android.util.Log.i("VisualForecastAudit","M5_TARGET_ROLLOVER_RESTART_MIGRATION_VERIFIED");
            verifyIndependentReceiptAndInteriorRepair(context);
        }finally{store.close();context.deleteDatabase(name);}
    }
    private void verifyIndependentReceiptAndInteriorRepair(Context context){
        String name="visual_m5_receipt_gap_"+System.nanoTime()+".db";
        long a=1798729200000L,step=300_000L,end=a+6*step,hit=a+14*60_000L,now=end+1000;
        VisualForecastAudit.Store store=new VisualForecastAudit.Store(context,name);
        try{
            store.insert("M5_HORIZON_30",CandleTimeframe.M5,M5HorizonForecast.VERSION,"BULLISH",a,a+1000,end,100d,"gap fixture","Prob. —",102d);
            M5TargetReceiptBook.Entry target=store.activeM5Target("M5_HORIZON_30",a,hit);
            assertNotNull(target);assertTrue(store.recordM5TargetTouch(target,hit,hit+100,103d));
            assertFalse(store.m5TargetEvidenceReport(hit+99).contains("SUDAH TERSENTUH")); // receipt not yet available
            String before=store.m5TargetEvidenceReport(hit+100);
            assertTrue(before.contains("SUDAH TERSENTUH"));assertTrue(before.contains("MENUNGGU CLOSE"));assertFalse(before.contains(" • BENAR"));assertFalse(before.contains(" • SALAH"));
            assertFalse(store.m5SettledReport(now).contains("SUDAH TERSENTUH"));
            store.close();store=new VisualForecastAudit.Store(context,name);
            assertEquals(before,store.m5TargetEvidenceReport(hit+100));
            List<Candle> complete=new ArrayList<>();
            for(int i=0;i<6;i++)complete.add(new Candle("XAUUSD",CandleTimeframe.M5,a+i*step,100,104,98,99,0,0,false,"BiQuote OHLC REST",now));
            List<Candle> gap=new ArrayList<>(complete);gap.remove(2);
            VisualForecastAudit.M5SettlementOffer offer=new VisualForecastAudit.M5SettlementOffer();
            List<Candle> first=offer.reserve(gap);assertNotNull(first);assertNull(offer.reserve(new ArrayList<>(gap)));
            store.settleM5Horizons(first,now);
            assertTrue(store.m5TargetEvidenceReport(now).contains("MENUNGGU CLOSE"));
            for(LiveOutcomeCalibration.Result r:store.calibration(now).evaluate().values())assertEquals(0,r.n);
            // Same newest candle and receipt, repaired interior must trigger re-settlement.
            assertSame(gap.get(gap.size()-1),complete.get(complete.size()-1));
            List<Candle> repaired=offer.reserve(complete);assertNotNull(repaired);
            offer.retry(first);assertNull(offer.reserve(complete)); // older failure cannot clear newer claim
            offer.retry(repaired);repaired=offer.reserve(complete);assertNotNull(repaired);
            store.settleM5Horizons(repaired,now);
            String after=store.m5TargetEvidenceReport(now);
            assertTrue(after.contains("SUDAH TERSENTUH"));assertTrue(after.contains("ARAH AKHIR BEARISH"));assertFalse(after.contains("MENUNGGU CLOSE"));
            assertTrue(store.m5SettledReport(now).contains("SALAH"));
            for(LiveOutcomeCalibration.Result r:store.calibration(now).evaluate().values()){assertEquals(1,r.n);assertEquals(0,r.hits);}
            // More recent settled results limit the direction report, not the receipt ledger.
            for(int i=1;i<=4;i++){
                long b=a+i*6*step,z=b+6*step;
                store.insert("M5_HORIZON_30",CandleTimeframe.M5,M5HorizonForecast.VERSION,"BEARISH",b,b+1000,z,100d,"new fixture","Prob. —",90d);
                List<Candle> bars=new ArrayList<>();
                for(int j=0;j<6;j++)bars.add(new Candle("XAUUSD",CandleTimeframe.M5,b+j*step,100,104,98,99,0,0,false,"BiQuote OHLC REST",z+1000));
                store.settleM5Horizons(bars,z+1000);
            }
            long later=a+30*step+1000;
            assertFalse(store.m5SettledReport(later).contains("SUDAH TERSENTUH"));
            assertTrue(store.m5TargetEvidenceReport(later).contains("SUDAH TERSENTUH"));
            // Permanently missing close: keep the second receipt but do not score a direction.
            long b=a+31*step,z=b+6*step,t=b+14*60_000L;
            store.insert("M5_HORIZON_30",CandleTimeframe.M5,M5HorizonForecast.VERSION,"BULLISH",b,b+1000,z,100d,"missing fixture","Prob. —",102d);
            M5TargetReceiptBook.Entry pending=store.activeM5Target("M5_HORIZON_30",b,t);
            assertNotNull(pending);assertTrue(store.recordM5TargetTouch(pending,t,t+100,103d));
            long expired=z+7L*86_400_000L+1;
            store.settleM5Horizons(Collections.emptyList(),expired);store.close();
            store=new VisualForecastAudit.Store(context,name);
            String missing=store.m5TargetEvidenceReport(expired);
            assertTrue(missing.contains("CLOSE TIDAK TERVERIFIKASI"));
            assertEquals(2,missing.split("SUDAH TERSENTUH",-1).length-1);
            int scored=0;for(LiveOutcomeCalibration.Result r:store.calibration(expired).evaluate().values())scored+=r.n;
            assertEquals(5,scored);
            android.util.Log.i("VisualForecastAudit","M5_TARGET_UNRESOLVED_RECEIPT_AND_SAME_TAIL_REPAIR_VERIFIED");
        }finally{store.close();context.deleteDatabase(name);}
    }

}
