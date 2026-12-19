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
            }
        }finally{context.deleteDatabase(name);}
    }
}
