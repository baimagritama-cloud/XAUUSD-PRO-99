package com.xauusdpro99;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ZoneBoundaryChartInstrumentTest {
    @Test public void togglesOnlyTouchedZoneAcrossTimeframes(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
            float density=c.getResources().getDisplayMetrics().density;
            for(int[] size:new int[][]{{360,300},{640,240},{240,105}}){
                int w=Math.round(size[0]*density),h=Math.round(size[1]*density);
                LiveCandleChartView view=new LiveCandleChartView(c);
                view.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
                view.layout(0,0,w,h);
                Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                try{
                    Canvas canvas=new Canvas(bitmap);
                    long when=SystemClock.uptimeMillis();
                    float x=40*density;
                    for(CandleTimeframe tf:CandleTimeframe.values()){
                        Candle sample=new Candle("XAUUSD",tf,1_800_000L,3660,3680,3640,3670,0,0,false,"fixture",1_800_000L+tf.durationMs);
                        LiveCandleChartView.Zone demand=new LiveCandleChartView.Zone(3649.50,3655.25,true,"DEMAND");
                        LiveCandleChartView.Zone supply=new LiveCandleChartView.Zone(3674.25,3676.75,false,"SUPPLY");
                        view.setData(Collections.singletonList(sample),Arrays.asList(demand,supply),tf.name(),Double.NaN,Double.NaN);
                        view.draw(canvas);
                        assertTrue("A new timeframe must start with hidden prices",view.chartDisplayedZonePrices().isEmpty());
                        assertTrue("No stale close condition from another timeframe",view.chartDisplayedZoneBreakout().isEmpty());
                        assertEquals(2,view.chartAllZoneBreakoutDetails().size());
                        assertTrue(view.chartAllZoneBreakoutDetails().get(0).contains("Jika candle close di bawah 3649.50, target belum valid."));
                        assertTrue(view.chartAllZoneBreakoutDetails().get(1).contains("Jika candle close di atas 3676.75, target belum valid."));
                        tap(view,x,view.chartZoneBoundaryY(0,false),when+=80L);
                        view.draw(canvas);
                        assertEquals(Arrays.asList("D 3655.25","D 3649.50"),view.chartDisplayedZonePrices());
                        assertTrue("Demand labels must stay left "+tf+" at "+size[0]+"dp",view.chartZonePricesStayOnLeft());
                        assertBreakout(view,"Jika candle close di bawah 3649.50, target belum valid.",tf);
                        tap(view,x,view.chartZoneBoundaryY(0,false),when+=80L);
                        view.draw(canvas);
                        assertTrue("Repeated boundary tap must hide both prices",view.chartDisplayedZonePrices().isEmpty());
                        assertTrue(view.chartDisplayedZoneBreakout().isEmpty());
                        tap(view,x,view.chartZoneBoundaryY(0,true),when+=80L);
                        view.draw(canvas);
                        assertEquals(Arrays.asList("D 3655.25","D 3649.50"),view.chartDisplayedZonePrices());
                        assertBreakout(view,"Jika candle close di atas 3655.25, potensi naik ke 3674.25.",tf);
                        tap(view,x,view.chartZoneBoundaryY(1,true),when+=80L);
                        view.draw(canvas);
                        assertEquals(Arrays.asList("S 3676.75","S 3674.25"),view.chartDisplayedZonePrices());
                        assertTrue("Supply labels must stay left "+tf+" at "+size[0]+"dp",view.chartZonePricesStayOnLeft());
                        assertBreakout(view,"Jika candle close di atas 3676.75, target belum valid.",tf);
                        // Opposite line of the same zone switches condition rather than hiding it.
                        tap(view,x,view.chartZoneBoundaryY(1,false),when+=80L);
                        view.draw(canvas);
                        assertEquals(Arrays.asList("S 3676.75","S 3674.25"),view.chartDisplayedZonePrices());
                        assertBreakout(view,"Jika candle close di bawah 3674.25, potensi turun ke 3655.25.",tf);
                        view.setData(Collections.singletonList(sample),Arrays.asList(demand,new LiveCandleChartView.Zone(3674.25,3676.75,false,"REFRESHED")),tf.name(),3645.00,3682.00);
                        view.draw(canvas);
                        assertEquals(Arrays.asList("S 3676.75","S 3674.25"),view.chartDisplayedZonePrices());
                        assertBreakout(view,"Jika candle close di bawah 3674.25, potensi turun ke 3655.25.",tf);
                        tap(view,x,view.chartZoneBoundaryY(1,true),when+=80L);view.draw(canvas);
                        assertBreakout(view,"Jika candle close di atas 3676.75, potensi naik ke 3682.00.",tf);
                        tap(view,x,view.chartZoneBoundaryY(0,false),when+=80L);view.draw(canvas);
                        assertBreakout(view,"Jika candle close di bawah 3649.50, potensi turun ke 3645.00.",tf);
                        assertTrue(view.chartAllZoneBreakoutDetails().get(0).contains("potensi turun ke 3645.00"));
                        assertTrue(view.chartAllZoneBreakoutDetails().get(1).contains("potensi naik ke 3682.00"));
                    }
                    Candle m5=new Candle("XAUUSD",CandleTimeframe.M5,1_800_000L,3660,3680,3640,3670,0,0,false,"fixture",2_100_000L);
                    view.setData(Collections.singletonList(m5),Collections.singletonList(new LiveCandleChartView.Zone(3674.25,3676.75,false,"SUPPLY")),"M5",Double.NaN,Double.NaN);
                    view.draw(canvas);
                    tap(view,x,view.chartZoneBoundaryY(0,true),when+=80L);
                    view.draw(canvas);
                    assertFalse(view.chartDisplayedZonePrices().isEmpty());
                    view.setData(Collections.singletonList(m5),Collections.emptyList(),"M5",Double.NaN,Double.NaN);
                    view.draw(canvas);
                    assertTrue("An expired zone may not keep its prices visible",view.chartDisplayedZonePrices().isEmpty());
                    assertTrue("Expired zone cannot retain breakout condition",view.chartDisplayedZoneBreakout().isEmpty());
                    assertTrue(view.chartAllZoneBreakoutDetails().isEmpty());
                }finally{bitmap.recycle();}
            }
            android.util.Log.i("ChartUiTest","ZONE_BOUNDARY_PRICES_TOUCH_TOGGLE_ALL_12_TIMEFRAMES_VERIFIED");
            android.util.Log.i("ChartUiTest","ZONE_BOUNDARY_PRICES_LEFT_HALF_BOTH_VIEWPORTS_VERIFIED");
            android.util.Log.i("ChartUiTest","ZONE_CLOSE_BREAKOUT_ALL_BOUNDARIES_ALL_12_TIMEFRAMES_THREE_VIEWPORTS_VERIFIED");
        });
    }

    private static void assertBreakout(LiveCandleChartView view,String expected,CandleTimeframe tf){
        assertEquals("Exact conditional text "+tf,expected,view.chartDisplayedZoneBreakout());
        assertTrue("Breakout and boundary prices must fit inside left plot "+tf+" :: "+view.chartZoneBreakoutFitDetail(),view.chartZoneBreakoutFits());
        assertTrue(view.chartZonePricesStayOnLeft());
    }

    private static void tap(View view,float x,float y,long at){
        MotionEvent down=MotionEvent.obtain(at,at,MotionEvent.ACTION_DOWN,x,y,0);
        MotionEvent up=MotionEvent.obtain(at,at+20L,MotionEvent.ACTION_UP,x,y,0);
        try{view.dispatchTouchEvent(down);view.dispatchTouchEvent(up);}
        finally{down.recycle();up.recycle();}
    }
}
