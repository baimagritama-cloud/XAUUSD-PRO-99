package com.xauusdpro99.notification;
import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.xauusdpro99.data.candle.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class MarketReplayStoreTest {
    @Test public void snapshotSurvivesReopenAndLaterClosedBar(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="test_replay_"+System.nanoTime()+".db";
        MarketReplayStore store=new MarketReplayStore(c,name);
        CandleTimeframe tf=CandleTimeframe.M1;long base=1_800_000L,at=base+15_000L,now=base+180_000L;
        Candle pre=new Candle("XAUUSD",tf,base-60_000,100,110,90,102,1,1,false,"BiQuote OHLC REST",base);
        Candle after=new Candle("XAUUSD",tf,base+60_000,100,110,90,105,1,1,false,"BiQuote OHLC REST",now);
        try{
            MarketReplay r=MarketReplay.capture(tf,at,base,102,"RSI 50","BiQuote",Collections.singletonList(pre));
            assertNotNull(r);store.save(77,r,true);
            store.save(77,MarketReplay.capture(tf,at,base,99,"changed","BiQuote",Collections.singletonList(pre)),true);
            store.close();store=new MarketReplayStore(c,name);
            assertEquals(102d,store.load(77).price,0d);assertEquals("RSI 50",store.load(77).indicator);
            CandleEngine engine=new CandleEngine(tf);engine.replaceFromServer(Collections.singletonList(after),now,"BiQuote OHLC REST");
            store.updatePending(Collections.singletonMap(tf,engine.snapshot(now)),now);
            store.close();store=new MarketReplayStore(c,name);
            MarketReplay restored=store.load(77);assertEquals(1,restored.before.size());assertEquals(1,restored.after.size());
            assertEquals(105d,restored.after.get(0).close,0d);assertNull(store.load(999));
            android.util.Log.i("MarketReplay","REPLAY_SQLITE_IMMUTABLE_SNAPSHOT_AND_FOLLOWUP_VERIFIED");
        }finally{store.close();c.deleteDatabase(name);}
    }
}
