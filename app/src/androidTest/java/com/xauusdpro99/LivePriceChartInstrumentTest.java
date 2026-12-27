package com.xauusdpro99;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LivePriceChartInstrumentTest {
    @Test public void quoteMovesAcrossAllTimeframesWithoutChangingClosedCandles(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
            float d=c.getResources().getDisplayMetrics().density;
            for(int[] size:new int[][]{{240,320},{640,240}}){
                int w=Math.round(size[0]*d),h=Math.round(size[1]*d);
                LiveCandleChartView view=new LiveCandleChartView(c);
                view.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
                view.layout(0,0,w,h);
                Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                try{
                    Canvas canvas=new Canvas(bitmap);
                    long now=System.currentTimeMillis();
                    for(CandleTimeframe tf:CandleTimeframe.values()){
                        now=System.currentTimeMillis();
                        Candle bar=new Candle("XAUUSD",tf,1_800_000L,3660,3680,3640,3670,0,0,false,"fixture",1_800_000L+tf.durationMs);
                        view.setData(Collections.singletonList(bar),Collections.emptyList(),tf.name(),Double.NaN,Double.NaN);
                        view.setLivePrice(3650.12,now);view.draw(canvas);
                        float low=view.chartLiveLineY();
                        assertTrue(tf+" line missing",Float.isFinite(low));
                        assertEquals("3650.12",view.chartLiveLabelText());
                        assertTrue("Label outside plot "+tf,view.chartLiveLabelOutsidePlot());
                        assertEquals(LiveCandleChartView.LIVE_PRICE_NEUTRAL,view.chartLivePriceColor());
                        view.setLivePrice(3670.34,now);view.draw(canvas);
                        assertTrue("Higher real price must move line upwards",view.chartLiveLineY()<low);
                        assertEquals("3670.34",view.chartLiveLabelText());
                        assertEquals(LiveCandleChartView.LIVE_PRICE_UP,view.chartLivePriceColor());
                        assertLinePixel(bitmap,Math.round(24*d),Math.round(view.chartLiveLineY()),d,LiveCandleChartView.LIVE_LINE_TOSCA);
                        view.setLivePrice(3660.22,now);view.draw(canvas);
                        assertEquals(LiveCandleChartView.LIVE_PRICE_DOWN,view.chartLivePriceColor());
                        assertLinePixel(bitmap,Math.round(24*d),Math.round(view.chartLiveLineY()),d,LiveCandleChartView.LIVE_LINE_TOSCA);
                        view.setLivePrice(3660.221,now);view.draw(canvas);
                        assertEquals("Same displayed price retains color",LiveCandleChartView.LIVE_PRICE_DOWN,view.chartLivePriceColor());
                        assertTrue(view.chartLiveLabelOutsidePlot());
                        assertEquals("No synthetic open bar added",1,view.chartClosedCount());
                        assertEquals(300,view.chartVisibleBars());
                        assertEquals(0,view.chartPanBars());
                        view.setLivePrice(3700.56,now);view.draw(canvas);
                        assertTrue("Newest viewport includes out-of-range live price",Float.isFinite(view.chartLiveLineY()));
                        assertEquals("3700.56",view.chartLiveLabelText());
                        view.setLivePrice(3700.56,now-16000);view.draw(canvas);
                        assertTrue("Stale price must not draw a line",Float.isNaN(view.chartLiveLineY()));
                        assertEquals("",view.chartLiveLabelText());
                    }
                    view.setLivePrice(3670.34,now+60000);view.draw(canvas);
                    assertEquals("Future receipt is invalid","",view.chartLiveLabelText());
                    view.setLivePrice(Double.NaN,0);view.draw(canvas);
                    assertTrue(Float.isNaN(view.chartLiveLineY()));
                    view.setLivePrice(3670.34,now);
                    view.setReplayMarker(0,3660);view.draw(canvas);
                    assertEquals("Replay must never display present market quote","",view.chartLiveLabelText());
                    view.setReplayMarker(-1,Double.NaN);
                    view.setData(Collections.emptyList(),Collections.emptyList(),"M1",Double.NaN,Double.NaN);
                    view.draw(canvas);
                    assertEquals("Without price scale no false live line","",view.chartLiveLabelText());
                    assertEquals(0,view.chartClosedCount());
                }finally{bitmap.recycle();}
            }
            verifyMetallicQuoteFixture(c);
            verifyIndividualCandleZoom(c);
            verifyRenderReuse(c);
            android.util.Log.i("ChartUiTest","LIVE_MID_TOSCA_LINE_ALL_12_TIMEFRAMES_PRICE_COLOR_AND_STALE_VERIFIED");
        });
    }
    @Test public void ichimokuRendersClosedCandlesAndForwardCloudOnAllTwelveTimeframes(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
            float d=ctx.getResources().getDisplayMetrics().density;
            for(int[] size:new int[][]{{260,320},{640,240}}){
                int w=Math.round(size[0]*d),h=Math.round(size[1]*d);
                for(CandleTimeframe tf:CandleTimeframe.values()){
                    LiveCandleChartView chart=new LiveCandleChartView(ctx);
                    chart.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));chart.layout(0,0,w,h);
                    java.util.List<Candle> bars=new java.util.ArrayList<>();
                    for(int i=0;i<300;i++){
                        double x=3600+Math.sin(i*.09)*4+i*.02;
                        bars.add(new Candle("XAUUSD",tf,1_800_000L+i*tf.durationMs,x,x+2,x-1,x+.5,1,1,false,"fixture",1_800_000L+(i+1)*tf.durationMs));
                    }
                    Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                    try{
                        Canvas canvas=new Canvas(b);chart.setData(bars,Collections.emptyList(),tf.name(),Double.NaN,Double.NaN);chart.setEma("20");
                        chart.draw(canvas);assertEquals(0,chart.chartIchimokuPoints());assertEquals(0,chart.chartIchimokuBuildCount());
                        chart.setIchimoku(true);chart.draw(canvas);
                        assertTrue(tf+" all series drawing",chart.chartIchimokuPoints()>1000);
                        assertTrue(tf+" cloud segments",chart.chartIchimokuCloudSegments()>200);
                        assertEquals(26,chart.chartIchimokuFutureSlots());assertTrue(chart.chartIchimokuFullCloud());
                        assertEquals(300,chart.chartClosedCount());assertEquals(281,chart.chartEmaRenderedPoints());assertEquals(600,chart.chartTipGlowCount());
                        assertEquals(1,chart.chartIchimokuBuildCount());
                        if(tf==CandleTimeframe.M15){
                            java.io.File dir=new java.io.File(ctx.getCacheDir(),"ui-screenshots");
                            assertTrue(dir.isDirectory()||dir.mkdirs());
                            try(java.io.FileOutputStream png=new java.io.FileOutputStream(new java.io.File(dir,"ichimoku_fixture_"+(w>h?"landscape":"portrait")+".png"))){
                                assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,png));
                            }catch(java.io.IOException e){throw new AssertionError(e);}
                        }
                        float before=chart.chartBodyWidth();
                        for(int i=0;i<5&&chart.chartVisibleBars()>1;i++)pinchFixture(chart,w*.27f,h*.45f,Math.max(8*d,w*.02f),w*.20f);
                        chart.draw(canvas);assertEquals(1,chart.chartVisibleBars());assertEquals(0,chart.chartIchimokuFutureSlots());
                        assertTrue(chart.chartBodyWidth()>before);assertEquals(1,chart.chartIchimokuBuildCount());
                        chart.setIchimoku(false);chart.draw(canvas);
                        assertEquals(0,chart.chartIchimokuPoints());assertEquals(0,chart.chartIchimokuCloudSegments());assertEquals("20",chart.chartEmaSelection());
                        chart.setIchimoku(true);chart.setData(bars.subList(0,8),Collections.emptyList(),tf.name(),Double.NaN,Double.NaN);chart.draw(canvas);
                        assertFalse(chart.chartIchimokuFullCloud());assertEquals(0,chart.chartIchimokuCloudSegments());assertEquals(8,chart.chartClosedCount());
                    }finally{b.recycle();}
                }
            }
            android.util.Log.i("ChartUiTest","ICHIMOKU_CLOUD_SHIFT_ALL_12_MEMO_AND_SINGLE_CANDLE_ZOOM_VERIFIED");
        });
    }
    // Run in the existing chart fixture, before any dependency on actual LIVE.
    private static void verifyRenderReuse(Context context){
        float d=context.getResources().getDisplayMetrics().density;
        int w=Math.round(640*d),h=Math.round(240*d);
        LiveCandleChartView chart=new LiveCandleChartView(context);
        chart.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        chart.layout(0,0,w,h);
        Bitmap image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        try{
            Canvas canvas=new Canvas(image);
            java.util.List<Candle> bars=new java.util.ArrayList<>();
            for(int i=0;i<300;i++)bars.add(new Candle("XAUUSD",CandleTimeframe.M1,i*60_000L,3600,3602,3599,3601,0,0,false,"fixture",(i+1)*60_000L));
            java.util.List<LiveCandleChartView.Zone> zones=Collections.singletonList(new LiveCandleChartView.Zone(3599,3600,true,"DEMAND"));
            chart.setData(bars,zones,"M1",3599,3602);chart.setEma("20");
            chart.setLivePrice(3601,System.currentTimeMillis());chart.draw(canvas);
            assertEquals(600,chart.chartTipGlowCount());
            assertEquals(281,chart.chartEmaRenderedPoints());
            assertEquals(1,chart.chartGeometryBuildCount());
            assertEquals(1,chart.chartEmaBuildCount());
            float initialLine=chart.chartLiveLineY();
            java.util.List<String> labels=chart.chartFullLabels();
            for(int i=0;i<20;i++){
                chart.setData(new java.util.ArrayList<>(bars),Collections.singletonList(
                        new LiveCandleChartView.Zone(3599,3600,true,"DEMAND")),"M1",3599,3602);
                chart.setEma("20");
                chart.setLivePrice(3600+i*.01,System.currentTimeMillis());
                chart.draw(canvas);
                assertEquals(600,chart.chartTipGlowCount());
                assertEquals(281,chart.chartEmaRenderedPoints());
                assertEquals(labels,chart.chartFullLabels());
                assertTrue(Float.isFinite(chart.chartLiveLineY()));
            }
            assertTrue("LIVE badge moves without rebuilding candle geometry",chart.chartLiveLineY()>initialLine);
            assertEquals("No repeated projected geometry",1,chart.chartGeometryBuildCount());
            assertEquals("No repeated EMA computation",1,chart.chartEmaBuildCount());
            chart.setLivePrice(3610,System.currentTimeMillis());chart.draw(canvas);
            assertEquals("Out of range quote updates projection",2,chart.chartGeometryBuildCount());
            assertEquals(1,chart.chartEmaBuildCount());
            chart.setData(bars,Collections.singletonList(new LiveCandleChartView.Zone(3599,3600,true,"UPDATED")),"M1",3599,3602);
            chart.draw(canvas);
            assertTrue(chart.chartFullLabels().toString().contains("UPDATED"));
            assertEquals("Text-only change retains projection",2,chart.chartGeometryBuildCount());
            bars.set(299,new Candle("XAUUSD",CandleTimeframe.M1,299*60_000L,3600,3602,3599,3601.8,0,0,false,"fixture",300*60_000L));
            chart.setData(bars,zones,"M1",3599,3602);chart.draw(canvas);
            assertEquals("Corrected candle rebuilds projection",3,chart.chartGeometryBuildCount());
            assertEquals("Corrected candle rebuilds EMA",2,chart.chartEmaBuildCount());
            chart.setLivePrice(3610,System.currentTimeMillis()-16001);chart.draw(canvas);
            assertEquals("",chart.chartLiveLabelText());
            assertEquals("Stale LIVE never keeps expanded price scale",4,chart.chartGeometryBuildCount());
            assertEquals(2,chart.chartEmaBuildCount());
        }finally{image.recycle();}
        android.util.Log.i("ChartUiTest","RENDER_MEMO_LIVE_TICKS_EMA_AND_GEOMETRY_INVALIDATION_VERIFIED");
    }
    private static void verifyIndividualCandleZoom(Context context){
        float d=context.getResources().getDisplayMetrics().density;
        for(int[] size:new int[][]{{240,320},{640,240}}){
            int w=Math.round(size[0]*d),h=Math.round(size[1]*d);
            LiveCandleChartView chart=new LiveCandleChartView(context);
            chart.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
            chart.layout(0,0,w,h);
            Bitmap image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            try{
                Canvas canvas=new Canvas(image);
                for(CandleTimeframe tf:CandleTimeframe.values()){
                    java.util.List<Candle> bars=new java.util.ArrayList<>();
                    for(int i=0;i<300;i++)bars.add(new Candle("XAUUSD",tf,1_800_000L+i*tf.durationMs,3600,3602,3599,3601,0,0,false,"fixture",1_800_000L+(i+1)*tf.durationMs));
                    java.util.List<LiveCandleChartView.Zone> levels=java.util.Arrays.asList(
                            new LiveCandleChartView.Zone(3300,3301,true,"DEMAND"),
                            new LiveCandleChartView.Zone(3900,3901,false,"SUPPLY"));
                    chart=new LiveCandleChartView(context);
                    chart.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
                    chart.layout(0,0,w,h);
                    chart.setData(bars,levels,tf.name(),3300,3900);
                    long now=System.currentTimeMillis();
                    chart.setLivePrice(3601.5,now);chart.draw(canvas);
                    float widthBefore=chart.chartBodyWidth(),heightBefore=chart.chartLastBodyHeight();
                    double rangeBefore=chart.chartPlottedPriceRange();
                    assertEquals(300,chart.chartVisibleBars());
                    float center=w*.27f,y=h*.45f;
                    for(int i=0;i<5&&chart.chartVisibleBars()>1;i++)pinchFixture(chart,center,y,Math.max(8*d,w*.02f),w*.20f);
                    image.eraseColor(android.graphics.Color.TRANSPARENT);chart.draw(canvas);
                    assertEquals("Single candle zoom "+tf,1,chart.chartVisibleBars());
                    assertEquals("Closed history retained "+tf,300,chart.chartClosedCount());
                    assertTrue("Candle body widens "+tf,chart.chartBodyWidth()>widthBefore*3);
                    assertTrue("Candle body grows vertically "+tf,chart.chartLastBodyHeight()>heightBefore*3);
                    assertTrue("Visible candles determine vertical range "+tf,chart.chartPlottedPriceRange()<rangeBefore/10);
                    assertEquals("All levels retained in list",4,chart.chartLabelCount());
                    assertTrue("Validated live line stays visible",Float.isFinite(chart.chartLiveLineY()));
                    int bodyPixels=0;
                    for(int py=0;py<h;py++)for(int px=0;px<w;px++)if(image.getPixel(px,py)==0xFF00DA76)bodyPixels++;
                    assertTrue("Rendered candle body genuinely enlarged",bodyPixels>Math.round(w*d));
                    long at=android.os.SystemClock.uptimeMillis();
                    android.view.MotionEvent down=android.view.MotionEvent.obtain(at,at,android.view.MotionEvent.ACTION_DOWN,center,y,0);
                    android.view.MotionEvent move=android.view.MotionEvent.obtain(at,at+10,android.view.MotionEvent.ACTION_MOVE,center+w*.23f,y,0);
                    android.view.MotionEvent up=android.view.MotionEvent.obtain(at,at+20,android.view.MotionEvent.ACTION_UP,center+w*.23f,y,0);
                    try{chart.dispatchTouchEvent(down);chart.dispatchTouchEvent(move);chart.dispatchTouchEvent(up);}finally{down.recycle();move.recycle();up.recycle();}
                    assertTrue("Single candle view can pan to older bars",chart.chartPanBars()>0);
                    pinchFixture(chart,center,y,w*.20f,Math.max(8*d,w*.02f));
                    assertTrue("Pinch close restores more bars",chart.chartVisibleBars()>1);
                }
            }finally{image.recycle();}
        }
        android.util.Log.i("ChartUiTest","INDIVIDUAL_CANDLE_ZOOM_WIDTH_HEIGHT_REAL_PIXELS_ALL_12_VERIFIED");
    }
    private static void pinchFixture(LiveCandleChartView chart,float center,float y,float from,float to){
        long time=android.os.SystemClock.uptimeMillis();
        android.view.MotionEvent.PointerProperties[] props={new android.view.MotionEvent.PointerProperties(),new android.view.MotionEvent.PointerProperties()};
        android.view.MotionEvent.PointerCoords[] coords={new android.view.MotionEvent.PointerCoords(),new android.view.MotionEvent.PointerCoords()};
        for(int i=0;i<2;i++){props[i].id=i;props[i].toolType=android.view.MotionEvent.TOOL_TYPE_FINGER;coords[i].pressure=1;coords[i].size=1;coords[i].y=y;}
        coords[0].x=center-from/2;coords[1].x=center+from/2;
        android.view.MotionEvent down=android.view.MotionEvent.obtain(time,time,android.view.MotionEvent.ACTION_DOWN,coords[0].x,y,0);
        try{chart.dispatchTouchEvent(down);}finally{down.recycle();}
        for(int[] stage:new int[][]{{android.view.MotionEvent.ACTION_POINTER_DOWN|(1<<android.view.MotionEvent.ACTION_POINTER_INDEX_SHIFT),0},{android.view.MotionEvent.ACTION_MOVE,1},{android.view.MotionEvent.ACTION_POINTER_UP|(1<<android.view.MotionEvent.ACTION_POINTER_INDEX_SHIFT),1}}){
            float span=stage[1]==0?from:to;
            coords[0].x=center-span/2;coords[1].x=center+span/2;
            android.view.MotionEvent event=android.view.MotionEvent.obtain(time,time+10+stage[1]*10,stage[0],2,props,coords,0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
            try{chart.dispatchTouchEvent(event);}finally{event.recycle();}
        }
        android.view.MotionEvent up=android.view.MotionEvent.obtain(time,time+40,android.view.MotionEvent.ACTION_UP,coords[0].x,y,0);
        try{chart.dispatchTouchEvent(up);}finally{up.recycle();}
    }
    private static void verifyMetallicQuoteFixture(Context context){
        MetallicLivePriceView quote=new MetallicLivePriceView(context);
        quote.setTextSize(30);
        quote.setTypeface(android.graphics.Typeface.create(
                android.graphics.Typeface.createFromAsset(context.getAssets(),"fonts/Orbitron.ttf"),
                android.graphics.Typeface.BOLD));
        quote.setText("3595.07");
        int w=600,h=140;
        // Detached TextView still needs layout parameters when setText triggers relayout.
        quote.setLayoutParams(new android.view.ViewGroup.LayoutParams(w,h));
        quote.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        quote.layout(0,0,w,h);
        Bitmap image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        LiveCandleChartView chart=new LiveCandleChartView(context);
        long now=System.currentTimeMillis();
        try{
            chart.setLivePrice(3595.07,now);
            quote.setDirectionColor(chart.largeLivePriceColor());
            quote.draw(new Canvas(image));
            assertEquals("First quote neutral",LiveCandleChartView.LIVE_PRICE_NEUTRAL,quote.directionColor());
            assertTrue("Gold gradient exists",quote.hasMetallicShader());
            chart.setLivePrice(3595.09,now);
            quote.setText("3595.09");quote.setDirectionColor(chart.largeLivePriceColor());
            quote.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));quote.layout(0,0,w,h);
            image.eraseColor(android.graphics.Color.TRANSPARENT);quote.draw(new Canvas(image));
            assertEquals(LiveCandleChartView.LIVE_PRICE_UP,quote.directionColor());
            assertMetallicPixels(image,true);
            chart.setLivePrice(3595.09,now);quote.setDirectionColor(chart.largeLivePriceColor());
            assertEquals("Redraw of same observation remains green",LiveCandleChartView.LIVE_PRICE_UP,quote.directionColor());
            chart.setLivePrice(3595.06,now);
            quote.setText("3595.06");quote.setDirectionColor(chart.largeLivePriceColor());
            quote.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));quote.layout(0,0,w,h);
            image.eraseColor(android.graphics.Color.TRANSPARENT);quote.draw(new Canvas(image));
            assertEquals(LiveCandleChartView.LIVE_PRICE_DOWN,quote.directionColor());
            assertMetallicPixels(image,false);
            chart.setLivePrice(3595.061,now);
            quote.setDirectionColor(chart.largeLivePriceColor());
            assertEquals("New unchanged displayed price is yellow",LiveCandleChartView.LIVE_PRICE_SIDEWAYS,quote.directionColor());
            assertEquals("Old chart badge behavior retained",LiveCandleChartView.LIVE_PRICE_DOWN,chart.chartLivePriceColor());
            image.eraseColor(android.graphics.Color.TRANSPARENT);quote.draw(new Canvas(image));
            int yellowPixels=0;java.util.HashSet<Integer> yellowShades=new java.util.HashSet<>();
            for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++){
                int pixel=image.getPixel(x,y),red=(pixel>>16)&255,green=(pixel>>8)&255,blue=pixel&255;
                if((pixel>>>24)>200&&red>150&&green>140&&red>blue+40&&green>blue+40){yellowPixels++;yellowShades.add(pixel);}
            }
            assertTrue("Visible yellow metallic glyph shades",yellowPixels>10&&yellowShades.size()>4);
            chart.setLivePrice(3595.061,now+1);
            quote.setDirectionColor(chart.largeLivePriceColor());
            assertEquals("New flat tick stays yellow",LiveCandleChartView.LIVE_PRICE_SIDEWAYS,quote.directionColor());
            chart.setLivePrice(3595.08,now+2);
            quote.setText("3595.08");
            quote.setDirectionColor(chart.largeLivePriceColor());
            assertEquals("Rise after flat changes to green",LiveCandleChartView.LIVE_PRICE_UP,quote.directionColor());
            chart.setLivePrice(Double.NaN,0);
            quote.setDirectionColor(chart.largeLivePriceColor());
            assertEquals("Unavailable quote neutral",LiveCandleChartView.LIVE_PRICE_NEUTRAL,quote.directionColor());
            assertEquals("Exact quote text retained","3595.08",quote.getText().toString());
            assertTrue(quote.hasMetallicShader());
            android.util.Log.i("ChartUiTest","METALLIC_LIVE_PRICE_ACTUAL_GREEN_RED_PIXELS_NEUTRAL_VERIFIED");
            android.util.Log.i("ChartUiTest","METALLIC_LIVE_PRICE_SIDEWAYS_YELLOW_NEW_TICK_VERIFIED");
        }finally{image.recycle();}
    }

    private static void assertMetallicPixels(Bitmap bitmap,boolean up){
        int colored=0;java.util.HashSet<Integer> shades=new java.util.HashSet<>();
        for(int y=0;y<bitmap.getHeight();y++)for(int x=0;x<bitmap.getWidth();x++){
            int color=bitmap.getPixel(x,y);
            int red=(color>>16)&255,green=(color>>8)&255;
            if((color>>>24)>200&&(up?green>red+20:red>green+20)){
                colored++;shades.add(color);
            }
        }
        assertTrue("Visible directional glyphs",colored>10);
        assertTrue("Several metallic shades rendered",shades.size()>4);
    }

    private static void assertLinePixel(Bitmap bitmap,int x,int y,float density,int expected){
        boolean visible=false;
        for(int dy=-Math.max(2,Math.round(density));dy<=Math.max(2,Math.round(density));dy++){
            int color=bitmap.getPixel(x,Math.max(0,Math.min(bitmap.getHeight()-1,y+dy)));
            int red=(color>>16)&255,green=(color>>8)&255,blue=color&255;
            int er=(expected>>16)&255,eg=(expected>>8)&255,eb=expected&255;
            if(Math.abs(red-er)<90&&Math.abs(green-eg)<90&&Math.abs(blue-eb)<90){visible=true;break;}
        }
        assertTrue("Expected visible colored LIVE quote line pixels",visible);
    }
}
