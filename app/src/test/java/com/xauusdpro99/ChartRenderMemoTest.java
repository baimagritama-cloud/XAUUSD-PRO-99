package com.xauusdpro99;

import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import org.junit.Test;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.TimeZone;
import java.text.SimpleDateFormat;
import static org.junit.Assert.*;

public class ChartRenderMemoTest {
    private static List<Candle> bars(int count,long receipt){
        Random r=new Random(26L);
        ArrayList<Candle> values=new ArrayList<>();
        for(int i=0;i<count;i++){
            double o=3600+r.nextDouble()*20,c=3600+r.nextDouble()*20;
            values.add(new Candle("XAUUSD",CandleTimeframe.M1,1_800_000L+i*60_000L,
                    o,Math.max(o,c)+r.nextDouble(),Math.min(o,c)-r.nextDouble(),c,0,0,false,"fixture",receipt+i));
        }
        return values;
    }
    @Test public void exactProjectionAndPrefixEmaIncludingSingleCandleZoom(){
        ChartRenderMemo memo=new ChartRenderMemo();
        List<Candle> values=bars(300,100);
        assertTrue(memo.update(values));
        for(int[] window:new int[][]{{0,300},{40,290},{1,30},{200,201},{299,300}}){
            int start=window[0],end=window[1];
            ChartRenderMemo.Bounds b=memo.bounds(start,end);
            double lo=Double.MAX_VALUE,hi=-Double.MAX_VALUE;
            for(int i=start;i<end;i++){lo=Math.min(lo,values.get(i).low);hi=Math.max(hi,values.get(i).high);}
            assertEquals(lo,b.min,0d);assertEquals(hi,b.max,0d);
            double pad=Math.max((hi-lo)*.08,.01);lo-=pad;hi+=pad;
            for(float width:new float[]{144f,620.2f,819.7f}){
                float left=9.3f,step=width/(end-start),top=24.8f,bottom=311.2f;
                ChartRenderMemo.Geometry g=memo.geometry(start,end,left,step,lo,hi,top,bottom);
                for(int i=start;i<end;i++){
                    Candle x=values.get(i);int j=i-start;
                    assertEquals(left+(i-start+.5f)*step,g.x[j],0f);
                    assertEquals(legacyMap(x.high,lo,hi,top,bottom),g.high[j],0f);
                    assertEquals(legacyMap(x.low,lo,hi,top,bottom),g.low[j],0f);
                    assertEquals(legacyMap(x.open,lo,hi,top,bottom),g.open[j],0f);
                    assertEquals(legacyMap(x.close,lo,hi,top,bottom),g.close[j],0f);
                }
            }
            for(int period:new int[]{10,20,50,100,200}){
                double[] closes=new double[end];for(int i=0;i<end;i++)closes[i]=values.get(i).close;
                double[] expected=IndicatorEngine.emaSeries(closes,period),actual=memo.emaValues(period);
                for(int i=0;i<end;i++)assertEquals(Double.doubleToLongBits(expected[i]),Double.doubleToLongBits(actual[i]));
            }
        }
    }
    @Test public void animationFramesAndLiveOverlayReuseGeometryAndEma(){
        ChartRenderMemo memo=new ChartRenderMemo();memo.update(bars(300,100));
        ChartRenderMemo.Bounds bounds=memo.bounds(0,300);
        ChartRenderMemo.Geometry first=memo.geometry(0,300,6f,1f,3599,3621,20,200);
        double[] ema=memo.emaValues(20);
        SimpleDateFormat fmt=new SimpleDateFormat("MM-dd HH:mm",Locale.US);fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        String firstDate=memo.timeLabel(150);
        assertEquals(fmt.format(new Date(memo.candles().get(150).openTimeMs)),firstDate);
        for(int i=0;i<100;i++){
            assertFalse(memo.update(bars(300,200+i))); // same rendered values; fresh metadata-only input
            assertSame(bounds,memo.bounds(0,300));
            assertSame(first,memo.geometry(0,300,6f,1f,3599,3621,20,200));
            assertSame(ema,memo.emaValues(20));
            assertSame(firstDate,memo.timeLabel(150));
        }
        assertEquals("One viewport build across 101 draws",1,memo.geometryBuilds());
        assertEquals("One EMA build across 101 draws",1,memo.emaBuilds());
        assertNotSame(first,memo.geometry(0,300,6f,1f,3599,3622,20,200)); // new LIVE scale
        assertSame(ema,memo.emaValues(20)); // not a new closed candle
        assertEquals(2,memo.geometryBuilds());
        assertNotSame(first,memo.geometry(280,300,6f,15f,3600,3621,20,200)); // pinch/pan
        assertNotSame(bounds,memo.bounds(280,300));
        assertNotSame(ema,memo.emaValues(50));
    }
    @Test public void correctedCandleOrTimestampDropsCacheAndCopiesInput(){
        ChartRenderMemo memo=new ChartRenderMemo();List<Candle> values=bars(300,100);
        memo.update(values);
        ChartRenderMemo.Geometry first=memo.geometry(0,300,6f,1f,3599,3621,20,200);
        double[] ema=memo.emaValues(20);
        Candle before=values.get(299);
        Candle corrected=new Candle(before.symbol,before.timeframe,before.openTimeMs+60_000L,
                before.open,before.high+2,before.low,before.close+1,0,0,false,"fixture",500);
        values.set(299,corrected);
        assertNotSame("Input list is not retained",corrected,memo.candles().get(299));
        String oldDate=memo.timeLabel(299);
        assertTrue(memo.update(values));
        assertNotSame(first,memo.geometry(0,300,6f,1f,3599,3621,20,200));
        assertNotSame(ema,memo.emaValues(20));
        assertNotEquals(oldDate,memo.timeLabel(299));
        assertTrue(memo.update(Collections.emptyList()));
        assertFalse(memo.update(null));
        assertEquals(0,memo.candles().size());
    }
    private static float legacyMap(double v,double min,double max,float top,float bottom){
        return bottom-(float)((v-min)/(max-min))*(bottom-top);
    }
}
