package com.xauusdpro99;
import com.xauusdpro99.data.candle.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class IchimokuOverlayTest {
    static List<Candle> bars(CandleTimeframe tf,int n){
        List<Candle> out=new ArrayList<>();long origin=1_800_000_000_000L;
        for(int i=0;i<n;i++)out.add(new Candle("XAUUSD",tf,origin+i*tf.durationMs,100+i,102+i,100+i,101+i,0,0,false,"fixture",origin+(i+1)*tf.durationMs));
        return out;
    }
    @Test public void exactPeriodsAndDisplacementAllTimeframes(){
        for(CandleTimeframe tf:CandleTimeframe.values()){
            IchimokuOverlay s=new IchimokuOverlay(bars(tf,80));
            assertTrue(Double.isNaN(s.tenkan[7]));assertEquals(105,s.tenkan[8],1e-9);
            assertTrue(Double.isNaN(s.kijun[24]));assertEquals(113.5,s.kijun[25],1e-9);
            assertTrue(Double.isNaN(s.spanA[50]));assertEquals(117.75,s.spanA[51],1e-9);
            assertTrue(Double.isNaN(s.spanB[76]));assertEquals(126.5,s.spanB[77],1e-9);
            assertEquals(127,s.chikou[0],1e-9);assertEquals(180,s.chikou[53],1e-9);
            assertTrue(Double.isNaN(s.chikou[54]));assertTrue(Double.isNaN(s.tenkan[80]));
            assertEquals(154.5,s.spanB[105],1e-9);assertEquals(26,s.futureSlots(0,80));
            assertEquals(0,s.futureSlots(0,79));assertEquals(0,s.futureSlots(79,80));assertEquals(4,s.futureSlots(68,80));
        }
    }
    @Test public void insufficientAndUnclosedDataNeverFabricateCloud(){
        IchimokuOverlay shortHistory=new IchimokuOverlay(bars(CandleTimeframe.M1,51));
        assertFalse(shortHistory.fullCloudAvailable());assertEquals(0,shortHistory.futureSlots(0,51));
        for(double value:shortHistory.spanB)assertTrue(Double.isNaN(value));
        List<Candle> b=bars(CandleTimeframe.M1,80);Candle bad=b.get(79);
        b.set(79,new Candle(bad.symbol,bad.timeframe,bad.openTimeMs,bad.open,bad.high,bad.low,bad.close,0,0,true,"fixture",bad.receivedAtMs));
        IchimokuOverlay overlay=new IchimokuOverlay(b);
        assertTrue(Double.isNaN(overlay.tenkan[79]));assertTrue(Double.isNaN(overlay.spanB[105]));assertFalse(overlay.fullCloudAvailable());
    }
    @Test public void dataMemoReusesSeriesUntilClosedValuesChange(){
        ChartRenderMemo memo=new ChartRenderMemo();List<Candle> b=bars(CandleTimeframe.M15,300);
        assertTrue(memo.update(b));IchimokuOverlay first=memo.ichimoku();
        assertFalse(memo.update(new ArrayList<>(b)));assertSame(first,memo.ichimoku());assertEquals(1,memo.ichimokuBuilds());
        Candle last=b.get(299);b.set(299,new Candle(last.symbol,last.timeframe,last.openTimeMs,last.open,last.high+10,last.low,last.close,0,0,false,"fixture",last.receivedAtMs));
        assertTrue(memo.update(b));assertNotSame(first,memo.ichimoku());assertEquals(2,memo.ichimokuBuilds());
    }
}
