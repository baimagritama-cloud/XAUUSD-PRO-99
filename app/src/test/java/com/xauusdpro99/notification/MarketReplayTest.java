package com.xauusdpro99.notification;
import com.xauusdpro99.data.candle.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class MarketReplayTest {
    final CandleTimeframe tf=CandleTimeframe.M1;
    final long at=1_800_000L+15_000L,base=1_800_000L;
    Candle bar(long timestamp,double close,boolean running,long received){return new Candle("XAUUSD",tf,timestamp,100,110,90,close,1,1,running,"BiQuote OHLC REST",received);}
    @Test public void locksKnownClosedBarsAndSkipsPartialAtEvent(){
        MarketReplay r=MarketReplay.capture(tf,at,base,102,"RSI 50","BiQuote",Arrays.asList(bar(base-60_000,101,false,base),bar(base,103,true,at),bar(base+60_000,105,false,at)));
        assertNotNull(r);assertEquals(1,r.before.size());assertEquals(101d,r.before.get(0).close,0d);
        MarketReplay updated=r.withObserved(Arrays.asList(bar(base-60_000,99,false,at+180_000),bar(base,95,false,at+180_000),bar(base+60_000,106,false,at+180_000),bar(base+120_000,104,true,at+180_000)),at+180_000);
        assertEquals(1,updated.before.size());assertEquals(101d,updated.before.get(0).close,0d);assertEquals(1,updated.after.size());assertEquals(106d,updated.after.get(0).close,0d);
        assertEquals(2,updated.chartCandles().size());
        MarketReplay duplicate=updated.withObserved(Collections.singletonList(bar(base+60_000,99,false,at+180_000)),at+180_000);
        assertSame(updated,duplicate);assertEquals(106d,duplicate.after.get(0).close,0d);
    }
    @Test public void limitsAndDoesNotInventMissingCandles(){
        List<Candle> before=new ArrayList<>(),after=new ArrayList<>();long start=6_000_000;
        for(int i=0;i<50;i++)before.add(bar(start+i*60_000L,101,false,start+(i+1)*60_000L));
        long event=start+50*60_000L;
        MarketReplay r=MarketReplay.capture(tf,event,event,102,"","",before);assertNotNull(r);assertEquals(40,r.before.size());
        for(int i=0;i<24;i++)if(i!=2)after.add(bar(event+i*60_000L,102,false,event+i*60_000L+60_000));
        MarketReplay next=r.withObserved(after,event+24*120_000L);
        assertEquals(20,next.after.size());assertEquals(1,next.gaps());assertEquals(0,r.after.size());
        assertNull(MarketReplay.capture(tf,event,event,Double.NaN,"","",before));
        assertNull(MarketReplay.capture(tf,event,event,102,"","",Collections.singletonList(bar(event,102,true,event))));
    }
}
