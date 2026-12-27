package com.xauusdpro99.data.prediction;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.xauusdpro99.data.candle.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.prediction.ProspectiveDirectionEvidence.*;

@RunWith(AndroidJUnit4.class)
public class ProspectiveDirectionLedgerInstrumentTest {
    private static final long SLOT=1_735_689_600_000L,HOUR=3_600_000L,M5=300_000L,DAY=86_400_000L;
    private static Row next(long at,int incumbent,int candidate){
        return new Row(NEXT_CLOSE,"M5","TREND_UP",NATIVE,"RULE_FIXTURE",REGIME_MODEL,0,-1,incumbent,candidate,PENDING,
            at+2000,at,at+M5,0,Double.NaN,at+1000,at,at+500,0,Double.NaN,Double.NaN,Double.NaN,"fixture","");
    }
    private static Row hourly(long at,long origin,int lead){
        int hour=(int)Math.floorMod(Math.floorDiv(at,HOUR)+7L,24L);
        return new Row(D1_HOUR,"D1","TREND_UP",NATIVE,"D1_NATIVE_H1_ANALOG_V1",REGIME_MODEL,lead,hour,1,-1,PENDING,
            at-1000,at,at+HOUR,0,Double.NaN,at-2000,origin,origin+10,0,2,Double.NaN,Double.NaN,"fixture","");
    }
    private static Candle bar(CandleTimeframe tf,long at,String source,long received,double end){
        return new Candle("XAUUSD",tf,at,100,103,97,end,1,1,false,source,received);
    }
    @Test public void persistsFirstPairSettlesExactNativeAndPreservesAsOfAcrossRestart(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="prospective_pair_"+System.nanoTime()+".db";
        ProspectiveDirectionLedger.Store st=new ProspectiveDirectionLedger.Store(c,name);
        long close=SLOT+M5,observed=close+10,persisted=observed+10;
        try{
            assertTrue(st.insert(next(SLOT,1,-1)));
            assertFalse(st.insert(next(SLOT,-1,1)));
            assertTrue(st.insert(next(SLOT+M5,0,0)));
            assertTrue(st.insert(hourly(SLOT,SLOT-HOUR,1)));
            assertFalse("First original D1 slot cannot be overwritten",st.insert(hourly(SLOT,SLOT-HOUR*2,2)));
            st.settle(CandleTimeframe.M5,List.of(bar(CandleTimeframe.M5,SLOT,"EVTRADE BID",observed,102)),observed,observed,persisted);
            assertEquals(PENDING,st.rows(persisted).get(1).actual); // D1 then next in sorted scope ordering
            st.settle(CandleTimeframe.M5,List.of(bar(CandleTimeframe.M5,SLOT,"BiQuote OHLC SQLite",observed,102)),observed,observed,persisted);
            st.settle(CandleTimeframe.M5,List.of(bar(CandleTimeframe.M5,SLOT,"BiQuote OHLC REST",observed+1,102)),observed,observed,persisted);
            assertEquals(0,st.rows(persisted).stream().filter(Row::known).count());
            st.settle(CandleTimeframe.M5,List.of(bar(CandleTimeframe.M5,SLOT,"BiQuote OHLC REST",observed,102)),observed,observed,persisted);
            assertEquals(0,st.rows(observed).stream().filter(Row::known).count());
            long hObserved=SLOT+HOUR+10,hPersisted=hObserved+10;
            st.settle(CandleTimeframe.H1,List.of(bar(CandleTimeframe.H1,SLOT,"BiQuote OHLC REST",hObserved,99)),hObserved,hObserved,hPersisted);
            st.close();st=new ProspectiveDirectionLedger.Store(c,name);
            List<Row> rows=st.rows(hPersisted);
            assertEquals(3,rows.size());
            Row n=rows.stream().filter(r->NEXT_CLOSE.equals(r.scope)&&r.targetOpen==SLOT).findFirst().get();
            assertEquals(1,n.incumbent);assertEquals(-1,n.candidate);assertEquals(1,n.actual);
            assertEquals(observed,n.actualReceipt);assertEquals(persisted,n.settledAt);
            assertEquals("BiQuote OHLC REST",n.actualSource);assertEquals(102,n.actualClose,0);
            Row h=rows.stream().filter(r->D1_HOUR.equals(r.scope)).findFirst().get();
            assertEquals(-1,h.actual);assertEquals(1,h.lead);assertEquals(hPersisted,h.settledAt);
            long later=SLOT+8*DAY;
            st.settle(CandleTimeframe.M5,Collections.emptyList(),later,later,later+1);
            Row missing=st.rows(later+1).stream().filter(r->r.targetOpen==SLOT+M5).findFirst().get();
            assertEquals(UNKNOWN,missing.actual);assertFalse(missing.known());assertEquals(0,missing.actualReceipt);
            assertNotNull(n.selectedModel);assertTrue(n.policyAt<=n.issuedAt);
            assertEquals(0,n.policyAt); // fixture has no validated shadow certificate
            String dname=name+"_d1";
            D1HourlyForecastStore dstore=new D1HourlyForecastStore(c,dname);
            try{
                long slot=SLOT+2*HOUR;
                D1HourlyForecastEngine.Row first=new D1HourlyForecastEngine.Row(slot,slot-2*HOUR,D1HourlyForecastEngine.Direction.BULLISH,
                    100,102,98,104,.63,.71,.52,1.25,2.5,25,31,"fixture","SEDANG",2);
                D1HourlyForecastEngine.Row revision=new D1HourlyForecastEngine.Row(slot,slot-HOUR,D1HourlyForecastEngine.Direction.BEARISH,
                    100,98,96,102,.63,.71,.52,1.25,2.5,25,31,"fixture","SEDANG",2);
                assertEquals(1,dstore.save(Collections.singletonList(first),slot-HOUR-1000).size());
                assertTrue(dstore.save(Collections.singletonList(first),slot-HOUR-500).isEmpty());
                assertTrue("A later origin is not a first issuance",dstore.save(Collections.singletonList(revision),slot-1000).isEmpty());
            }finally{dstore.close();c.deleteDatabase(dname);}
        }finally{st.close();c.deleteDatabase(name);}
        android.util.Log.i("AccuracyAudit","PROSPECTIVE_DIRECTION_NATIVE_PAIR_RESTART_VERIFIED");
    }
}
