package com.xauusdpro99;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.app.Activity;
import android.content.Context;
import android.view.View;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.BySelector;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;

import com.xauusdpro99.monitoring.MarketMonitoringService;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;

@RunWith(AndroidJUnit4.class)
public final class SixPageUiTest {
    private static final String PACKAGE = "com.xauusdpro99";
    private static final String[] PAGES = {
        "LIVE CHART", "MARKET JOURNEY", "INDICATOR CENTER",
        "SIGNAL CENTER", "NEWS", "NOTIFICATIONS"
    };

    @Test public void ichimokuIndependentToggleAndSymmetricLayout() throws Exception {
        UiDevice d=device();
        try(HeadsUpIsolation isolation=new HeadsUpIsolation(d)){
            launchApp(d,false);click(d,"LIVE CHART");
            selectEmaOffForEvidence(d);
            if(d.hasObject(By.text("ICHIMOKU: ON")))click(d,"ICHIMOKU: ON");
            assertTrue(d.wait(Until.hasObject(By.text("ICHIMOKU: OFF")),10000L));
            String[] labels={"EMA: OFF","ICHIMOKU: OFF","INDICATOR: RSI14","DETAIL OHLC"};
            android.graphics.Rect[] bounds=new android.graphics.Rect[4];
            for(int i=0;i<labels.length;i++){
                UiObject2 control=d.wait(Until.findObject(By.text(labels[i])),10000L);
                if(control==null&&i==2)control=d.wait(Until.findObject(By.textStartsWith("INDICATOR: ")),10000L);
                assertNotNull(labels[i],control);bounds[i]=control.getVisibleBounds();
            }
            for(int i=1;i<4;i++){
                assertTrue("All four landscape controls must share one row",Math.abs(bounds[i].centerY()-bounds[0].centerY())<=2);
                assertTrue("Equal landscape card width",Math.abs(bounds[i].width()-bounds[0].width())<=2);
                assertTrue("Control order",bounds[i].left>=bounds[i-1].right-1);
            }
            click(d,"ICHIMOKU: OFF");
            assertTrue(d.wait(Until.hasObject(By.text("ICHIMOKU: ON")),10000L));
            click(d,"EMA: OFF");
            assertTrue(d.wait(Until.hasObject(By.text("EMA: 10")),10000L));
            assertIchimokuView(true,"10");
            launchApp(d,true);click(d,"LIVE CHART");
            assertTrue("Toggle must persist across rotation",d.wait(Until.hasObject(By.text("ICHIMOKU: ON")),10000L));
            selectEmaOffForEvidence(d);assertIchimokuView(true,"OFF");
            click(d,"ICHIMOKU: ON");
            assertTrue(d.wait(Until.hasObject(By.text("ICHIMOKU: OFF")),10000L));
            assertIchimokuView(false,"OFF");
            android.util.Log.i("ChartUiTest","ICHIMOKU_INDEPENDENT_TOGGLE_SYMMETRIC_LAYOUT_ROTATION_VERIFIED");
        }finally{d.unfreezeRotation();}
    }
    private static void assertIchimokuView(boolean on,String ema){
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                View view=findChart(activity.getWindow().getDecorView());
                if(view instanceof LiveCandleChartView){
                    LiveCandleChartView chart=(LiveCandleChartView)view;
                    assertEquals(on,chart.chartIchimokuEnabled());assertEquals(ema,chart.chartEmaSelection());
                    if(activity.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE){
                        try{
                            java.lang.reflect.Field field=MainActivity.class.getDeclaredField("primaryPageButtons");field.setAccessible(true);
                            android.widget.Button[] menus=(android.widget.Button[])field.get(activity);
                            assertEquals(6,menus.length);int width=menus[0].getWidth();assertTrue(width>0);
                            for(int i=0;i<menus.length;i++){
                                assertEquals("Equal docked navigation width",width,menus[i].getWidth());
                                assertEquals("Only active tab highlighted",i==0,menus[i].isSelected());
                            }
                            View inline=activity.getWindow().getDecorView().findViewWithTag("WIDE_QUOTE_INLINE");
                            if(activity.getResources().getConfiguration().screenWidthDp>=1000)
                                assertTrue("Wide layout actual inline quote panel",inline!=null&&inline.getWidth()>0);
                        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                    }
                    return;
                }
            }
            throw new AssertionError("Native chart unavailable for Ichimoku switch");
        });
    }
    private static boolean hasRaisedFrame(android.graphics.drawable.Drawable d){
        if(d instanceof RoboticFrameDrawable)return true;
        if(d instanceof android.graphics.drawable.RippleDrawable){
            android.graphics.drawable.RippleDrawable ripple=(android.graphics.drawable.RippleDrawable)d;
            for(int i=0;i<ripple.getNumberOfLayers();i++)if(hasRaisedFrame(ripple.getDrawable(i)))return true;
        }else if(d instanceof android.graphics.drawable.StateListDrawable){
            android.graphics.drawable.Drawable active=d.getCurrent();
            return active!=d&&hasRaisedFrame(active);
        }
        return false;
    }
    private static int verifyRaisedPage(View view){
        int count=hasRaisedFrame(view.getBackground())?1:0;
        if(view instanceof android.widget.Button)
            assertTrue("Native button has raised gold chassis: "+((android.widget.Button)view).getText(),
                    hasRaisedFrame(view.getBackground()));
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)count+=verifyRaisedPage(group.getChildAt(i));
        }
        return count;
    }

    private static boolean isNativePageSelected(int index){
        final boolean[] result={false};
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(a instanceof MainActivity))continue;
                try{
                    java.lang.reflect.Field nav=MainActivity.class.getDeclaredField("primaryPageButtons");
                    nav.setAccessible(true);
                    android.widget.Button[] controls=(android.widget.Button[])nav.get(a);
                    result[0]=controls[index].isSelected();
                }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
            }
        });
        return result[0];
    }

    /** Native screenshots of every actual page; no invented quote or fixture is
     * injected into this activity. Existing full acceptance still exercises taps. */
    @Test public void raisedGoldPanelsAcrossSixPages() throws Exception {
        verifyRaisedGoldPages(false);
        verifyRaisedGoldPages(true);
        android.util.Log.i("ChartUiTest","RAISED_GOLD_CHASSIS_ALL_SIX_PAGES_BOTH_ORIENTATIONS_VERIFIED");
    }
    @Test public void raisedGoldPanelsLandscape() throws Exception { verifyRaisedGoldPages(false); }
    @Test public void raisedGoldPanelsPortrait() throws Exception { verifyRaisedGoldPages(true); }
    private void verifyRaisedGoldPages(boolean portrait) throws Exception {
        UiDevice d=device();
        File out=new File(outputDirectory(),"robotic-4d");
        assertTrue(out.isDirectory()||out.mkdirs());
        verifyRoboticFramePixels();
        try(HeadsUpIsolation isolation=new HeadsUpIsolation(d)){
            {
                launchApp(d,portrait);
                for(int index=0;index<PAGES.length;index++){
                    android.util.Log.i("ChartUiTest","RAISED_GOLD_PAGE_BEGIN "+(portrait?"portrait":"landscape")+" "+PAGES[index]);
                    final int page=index;
                    UiObject2 tab=null;
                    for(int swipe=0;swipe<8;swipe++){
                        UiObject2 strip=d.wait(Until.findObject(By.desc("MAIN_PAGE_NAVIGATION")),5000L);
                        assertNotNull("Primary navigation strip",strip);
                        tab=strip.findObject(By.text(PAGES[index]));
                        if(tab!=null&&tab.getVisibleBounds().width()>0)break;
                        android.graphics.Rect bounds=strip.getVisibleBounds();
                        assertTrue("Scrollable native menu",d.swipe(bounds.right-bounds.width()/8,
                                bounds.centerY(),bounds.left+bounds.width()/8,bounds.centerY(),20));
                        android.os.SystemClock.sleep(200L);
                    }
                    assertNotNull("Reachable native page "+PAGES[index],tab);
                    android.graphics.Rect target=tab.getVisibleBounds();
                    assertTrue("Actual coordinate tap on "+PAGES[index],d.click(target.centerX(),target.centerY()));
                    long deadline=android.os.SystemClock.elapsedRealtime()+20000L;
                    while(!isNativePageSelected(page)&&android.os.SystemClock.elapsedRealtime()<deadline)
                        android.os.SystemClock.sleep(150L);
                    InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                        MainActivity owner=null;
                        for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
                            if(a instanceof MainActivity){owner=(MainActivity)a;break;}
                        assertNotNull("Native MainActivity",owner);
                        try{
                            java.lang.reflect.Field nav=MainActivity.class.getDeclaredField("primaryPageButtons");
                            java.lang.reflect.Field pages=MainActivity.class.getDeclaredField("appPages");
                            nav.setAccessible(true);pages.setAccessible(true);
                            android.widget.Button[] controls=(android.widget.Button[])nav.get(owner);
                            java.util.List<?> panels=(java.util.List<?>)pages.get(owner);
                            assertEquals(6,controls.length);assertEquals(6,panels.size());
                            for(android.widget.Button control:controls)assertTrue("Navigation relief",hasRaisedFrame(control.getBackground()));
                            assertTrue("Actual navigation tap selected page",controls[page].isSelected());
                            View panel=(View)panels.get(page);
                            assertTrue("Selected page remains visible",panel.getVisibility()==View.VISIBLE);
                            assertTrue("Each analytical page has raised frames: "+PAGES[page],verifyRaisedPage(panel)>0);
                            if(page==0){
                                LiveCandleChartView chart=(LiveCandleChartView)findChart(panel);
                                assertNotNull(chart);assertTrue("Raised chart chassis",hasRaisedFrame(chart.getBackground()));
                                if(!portrait&&owner.getResources().getConfiguration().screenWidthDp>=600){
                                    View quote=owner.getWindow().getDecorView().findViewWithTag("WIDE_QUOTE_INLINE");
                                    assertNotNull("Unified mockup quote bar",quote);
                                    verifyFixedPredictionRow(owner);
                                    java.lang.reflect.Field timeframe=MainActivity.class.getDeclaredField("timeframeButtons");
                                    timeframe.setAccessible(true);
                                    java.util.Map<?,?> tf=(java.util.Map<?,?>)timeframe.get(owner);
                                    assertEquals(12,tf.size());
                                    int width=-1;
                                    for(Object entry:tf.values()){
                                        View button=(View)entry;
                                        if(width<0)width=button.getWidth();
                                        assertEquals("Uniform mockup timeframe cards",width,button.getWidth());
                                        assertTrue("Timeframe cards remain actionable",button.isShown()&&button.isClickable());
                                        if(owner.getResources().getConfiguration().screenWidthDp>=720){
                                            android.graphics.Rect visible=new android.graphics.Rect();
                                            assertTrue("All 12 timeframes visible at wide resolution",button.getGlobalVisibleRect(visible));
                                            assertTrue("Timeframe not cropped: "+button.getContentDescription()+" visible="+visible+" measured="+button.getWidth(),visible.width()>=button.getWidth()-2);
                                        }
                                    }
                                    assertTrue("Chart is dominant in landscape mockup: chart="+chart.getHeight()+" decor="+owner.getWindow().getDecorView().getHeight()+" heightDp="+owner.getResources().getConfiguration().screenHeightDp,chart.getHeight()>=owner.getWindow().getDecorView().getHeight()/4);
                                    android.util.Log.i("ChartUiTest","MOCKUP_UNIFIED_QUOTE_EQUAL_12_TIMEFRAMES_LARGE_CHART_VERIFIED");
                                }
                            }
                        }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
                    });
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    android.os.SystemClock.sleep(250);
                    String name=(portrait?"portrait_":"landscape_")+PAGES[index].toLowerCase(java.util.Locale.ROOT).replace(' ','_');
                    // Use actual display capture with verified dimensions/foreground and no synthetic image.
                    capturePremiumScreen(d,new File(out,name+".png"),d.getDisplayWidth(),d.getDisplayHeight(),name);
                    android.util.Log.i("ChartUiTest","RAISED_GOLD_PAGE_CAPTURED "+name);
                }
            }
            android.util.Log.i("ChartUiTest","RAISED_GOLD_CHASSIS_ALL_SIX_PAGES_"+(portrait?"PORTRAIT":"LANDSCAPE")+"_VERIFIED");
        }finally{d.unfreezeRotation();}
    }

    @Test public void premiumResolutionHd() throws Exception { premiumResolutionEvidence("720x1280"); }
    @Test public void premiumResolutionFhd() throws Exception { premiumResolutionEvidence("1080x1920"); }
    @Test public void premiumResolutionQhd() throws Exception { premiumResolutionEvidence("1440x2560"); }
    @Test public void premiumResolution4k() throws Exception { premiumResolutionEvidence("2160x3840"); }
    // UiAutomation capture may time out while the emulator GPU is still
    // presenting a high-resolution frame. Retain the real screen-pixel
    // evidence contract; retry capture only, never skip layout assertions.
    private static boolean captureActualDisplay(UiDevice device,File target) throws Exception {
        if(target.exists()&&!target.delete())throw new AssertionError("Cannot clear stale display probe "+target.getName());
        if(device.takeScreenshot(target))return true;
        // UiAutomation times out at 4K on some TCG frames even with the
        // correct real rotation. A separate genuine display capture proves it.
        try(java.io.InputStream in=new android.os.ParcelFileDescriptor.AutoCloseInputStream(
                    InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand("screencap -p"));
            java.io.FileOutputStream out=new java.io.FileOutputStream(target)){
            byte[] buffer=new byte[32768];int n;long total=0;
            while((n=in.read(buffer))!=-1){
                total+=n;
                if(total>48L*1024*1024)throw new java.io.IOException("Screenshot exceeds evidence limit");
                out.write(buffer,0,n);
            }
            return total>0;
        }catch(java.io.IOException failure){
            android.util.Log.w("ChartUiTest","DISPLAY_CAPTURE_FALLBACK_FAILED "+failure);
            return false;
        }
    }
    private static void capturePremiumScreen(UiDevice d,File png,int width,int height,String name) throws Exception{
        long deadline=android.os.SystemClock.elapsedRealtime()+30000L;
        String last="not attempted";
        for(int attempt=1;attempt<=5&&android.os.SystemClock.elapsedRealtime()<deadline;attempt++){
            if(png.exists()&&!png.delete())throw new AssertionError("Cannot clear stale screenshot "+name);
            boolean captured=captureActualDisplay(d,png);
            android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds=true;
            if(captured)android.graphics.BitmapFactory.decodeFile(png.getAbsolutePath(),bounds);
            boolean correct=captured&&bounds.outWidth==width&&bounds.outHeight==height
                    &&(width>height?d.getDisplayWidth()>d.getDisplayHeight():d.getDisplayHeight()>d.getDisplayWidth())
                    &&PACKAGE.equals(d.getCurrentPackageName());
            if(correct){
                android.util.Log.i("PremiumResolution","RESOLUTION_CAPTURE_VERIFIED "+name+" attempt="+attempt);
                return;
            }
            last="attempt="+attempt+" captured="+captured+" image="+bounds.outWidth+"x"+bounds.outHeight
                    +" display="+d.getDisplayWidth()+"x"+d.getDisplayHeight()+" package="+d.getCurrentPackageName();
            android.util.Log.w("PremiumResolution","RESOLUTION_CAPTURE_RETRY "+name+" "+last);
            android.os.SystemClock.sleep(1200L);
        }
        throw new AssertionError("Screenshot failed "+name+" "+last);
    }

    private void premiumResolutionEvidence(String resolution) throws Exception {
        UiDevice d=device();
        File out=new File(outputDirectory(),"premium-resolution");
        assertTrue(out.isDirectory()||out.mkdirs());
        String[] sizes={resolution};
        String originalSize=d.executeShellCommand("wm size");
        String originalDensity=d.executeShellCommand("wm density");
        try {
            for(String size:sizes){
                android.util.Log.i("PremiumResolution","RESOLUTION_BEGIN "+size);
                d.executeShellCommand("wm size "+size);
                d.executeShellCommand("wm density "+(size.startsWith("720")?160:size.startsWith("1080")?240:size.startsWith("1440")?320:480));
                String[] dimensions=size.split("x");
                for(boolean portrait:new boolean[]{true,false}){
                    launchApp(d,portrait);
                    UiObject2 chart=d.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),15000L);
                    assertNotNull("Chart missing "+size,chart);
                    assertTrue("Chart bounds empty "+size,chart.getVisibleBounds().height()>0&&chart.getVisibleBounds().width()>0);
                    String name=size+"_"+(portrait?"portrait":"landscape");
                    File png=new File(out,name+".png");
                    int expectedWidth=Integer.parseInt(dimensions[portrait?0:1]);
                    int expectedHeight=Integer.parseInt(dimensions[portrait?1:0]);
                    capturePremiumScreen(d,png,expectedWidth,expectedHeight,name);
                    android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();
                    opts.inJustDecodeBounds=true;
                    android.graphics.BitmapFactory.decodeFile(png.getAbsolutePath(),opts);
                    assertEquals(name,Integer.parseInt(dimensions[portrait?0:1]),opts.outWidth);
                    assertEquals(name,Integer.parseInt(dimensions[portrait?1:0]),opts.outHeight);
                    d.dumpWindowHierarchy(new File(out,name+".xml"));
                    verifyPremiumTextLayout(name);
                    android.util.Log.i("PremiumResolution","RESOLUTION_LAYOUT_VERIFIED "+name+" pixels="+opts.outWidth+"x"+opts.outHeight);
                    d.executeShellCommand("dumpsys gfxinfo "+PACKAGE+" reset");
                    long perfStart=android.os.SystemClock.elapsedRealtime();
                    android.os.SystemClock.sleep(5000L);
                    long perfDuration=android.os.SystemClock.elapsedRealtime()-perfStart;
                    String gfx=d.executeShellCommand("dumpsys gfxinfo "+PACKAGE);
                    writePremiumEvidence(out,name+"-gfxinfo.txt",gfx);
                    java.util.regex.Matcher frames=java.util.regex.Pattern.compile("Total frames rendered:\\s*(\\d+)").matcher(gfx);
                    java.util.regex.Matcher jank=java.util.regex.Pattern.compile("Janky frames:\\s*(\\d+)").matcher(gfx);
                    String summary="window_ms="+perfDuration+"\\nrendered_frames="+(frames.find()?frames.group(1):"UNAVAILABLE")+"\\njanky_frames="+(jank.find()?jank.group(1):"UNAVAILABLE");
                    writePremiumEvidence(out,name+"-frame-summary.txt",summary);
                    android.util.Log.i("PremiumPerformance",name+" "+summary.replace("\\n"," "));
                    writePremiumEvidence(out,name+"-memory.txt",d.executeShellCommand("dumpsys meminfo "+PACKAGE));
                    writePremiumEvidence(out,name+"-cpu.txt",d.executeShellCommand("dumpsys cpuinfo"));
                    writePremiumEvidence(out,name+"-battery.txt",d.executeShellCommand("dumpsys battery"));
                    writePremiumEvidence(out,name+"-power.txt",d.executeShellCommand("dumpsys power"));
                }
            }
        } finally {
            restoreDisplayOverride(d,"size",originalSize,"Override size:");
            restoreDisplayOverride(d,"density",originalDensity,"Override density:");
            d.unfreezeRotation();
        }
    }
    private static void writePremiumEvidence(File out,String name,String content) throws Exception {
        assertTrue("Empty diagnostic "+name,content!=null&&!content.trim().isEmpty());
        try(java.io.FileOutputStream stream=new java.io.FileOutputStream(new File(out,name))){
            stream.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }
    private static void verifyPremiumTextLayout(String name){
        long deadline=android.os.SystemClock.elapsedRealtime()+45000;
        boolean[] ready={false};
        do {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                Activity activity=null;
                for(Activity candidate:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                    if(candidate instanceof MainActivity){activity=candidate;break;}
                }
                if(activity==null)return;
                try{
                    for(String field:new String[]{"digitalClock","price","liveChartNav"}){
                        java.lang.reflect.Field f=MainActivity.class.getDeclaredField(field);
                        f.setAccessible(true);
                        android.widget.TextView v=(android.widget.TextView)f.get(activity);
                        if(v==null||v.getLayout()==null||v.isLayoutRequested()||v.getWidth()<=0||v.getHeight()<=0)return;
                    }
                }catch(ReflectiveOperationException e){throw new AssertionError(name,e);}
            for(String field:new String[]{"digitalClock","price","liveChartNav"}){
                try{
                    java.lang.reflect.Field f=MainActivity.class.getDeclaredField(field);
                    f.setAccessible(true);
                    android.widget.TextView v=(android.widget.TextView)f.get(activity);
                    assertNotNull(name+" "+field,v);
                    android.text.Layout layout=v.getLayout();
                    assertNotNull(name+" layout "+field,layout);
                    assertTrue(name+" empty bounds "+field,v.getWidth()>0&&v.getHeight()>0);
                    assertTrue(name+" antialias "+field,v.getPaint().isAntiAlias());
                    assertTrue(name+" text height "+field,layout.getHeight()<=v.getHeight()-v.getCompoundPaddingTop()-v.getCompoundPaddingBottom()+1);
                    for(int line=0;line<layout.getLineCount();line++){
                        assertEquals(name+" ellipsis "+field,0,layout.getEllipsisCount(line));
                        assertTrue(name+" horizontal clipping "+field,layout.getLineWidth(line)<=layout.getWidth()+1);
                    }
                    assertEquals(name+" incomplete text "+field,v.getText().length(),layout.getLineEnd(layout.getLineCount()-1));
                }catch(ReflectiveOperationException e){throw new AssertionError(name+" "+field,e);}
            }

                ready[0]=true;
            });
            if(!ready[0])android.os.SystemClock.sleep(50);
        }while(!ready[0]&&android.os.SystemClock.elapsedRealtime()<deadline);
        assertTrue(name+" premium text layout did not settle",ready[0]);
    }
    private static void restoreDisplayOverride(UiDevice d,String kind,String output,String prefix) throws Exception {
        String value="reset";
        for(String line:output.split("\\n"))if(line.trim().startsWith(prefix))value=line.trim().substring(prefix.length()).trim();
        d.executeShellCommand("wm "+kind+" "+value);
    }

    @Test
    public void atomicNotificationClaimAcrossHelpers() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String key="TEST ONLY — atomic notification "+java.util.UUID.randomUUID();
        long now=System.currentTimeMillis();
        java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.CountDownLatch ready=new java.util.concurrent.CountDownLatch(2);
        java.util.concurrent.CountDownLatch start=new java.util.concurrent.CountDownLatch(1);
        try {
            java.util.concurrent.Callable<Long> claim=()->{
                try(com.xauusdpro99.notification.NotificationCenter center=new com.xauusdpro99.notification.NotificationCenter(c)){
                    center.getWritableDatabase();
                    ready.countDown();
                    if(!start.await(15,java.util.concurrent.TimeUnit.SECONDS))throw new AssertionError("Start timeout");
                    return center.recordAlert(key,"TEST ONLY",now,now,0);
                }
            };
            java.util.concurrent.Future<Long> a=pool.submit(claim), b=pool.submit(claim);
            assertTrue(ready.await(15,java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();
            long x=a.get(30,java.util.concurrent.TimeUnit.SECONDS), y=b.get(30,java.util.concurrent.TimeUnit.SECONDS);
            assertTrue("Exactly one claim must win",(x>0&&y<0)||(y>0&&x<0));
            try(com.xauusdpro99.notification.NotificationCenter reopened=new com.xauusdpro99.notification.NotificationCenter(c)){
                assertTrue("Duplicate after reopen",reopened.recordAlert(key,"TEST ONLY",now,now,0)<0);
                assertTrue("Cooldown bypass",reopened.recordAlert(key,"TEST ONLY",now+1,now+1,300000)<0);
                assertTrue("Boundary blocked",reopened.recordAlert(key,"TEST ONLY",now+300000,now+300000,300000)>0);
            }
        } finally {
            start.countDown();
            pool.shutdownNow();
            pool.awaitTermination(30,java.util.concurrent.TimeUnit.SECONDS);
            try(com.xauusdpro99.notification.NotificationCenter cleanup=new com.xauusdpro99.notification.NotificationCenter(c)){
                cleanup.getWritableDatabase().delete("notifications","title=?",new String[]{key});
            }
        }
    }

    @Test
    public void notificationHandoffClaimsAcrossAllTimeframes() {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String prefix="TEST ONLY — handoff "+java.util.UUID.randomUUID();
        long now=System.currentTimeMillis();
        String[] frames={"M1","M2","M3","M5","M15","M30","H1","H4","H8","H12","D1","W1"};
        try(com.xauusdpro99.notification.NotificationCenter foreground=new com.xauusdpro99.notification.NotificationCenter(c);
            com.xauusdpro99.notification.NotificationCenter background=new com.xauusdpro99.notification.NotificationCenter(c)){
            for(String tf:frames){
                String key=prefix+" ("+tf+")";
                assertTrue(tf+" initial foreground claim",foreground.recordAlert(key,"TEST ONLY",now-2,now-2,0)>0);
                assertTrue(tf+" duplicate background claim",background.recordAlert(key,"TEST ONLY",now-2,now-1,0)<0);
                assertTrue(tf+" new background event",background.recordAlert(key,"TEST ONLY",now-1,now-1,0)>0);
                assertTrue(tf+" duplicate foreground claim",foreground.recordAlert(key,"TEST ONLY",now-1,now,0)<0);
                assertTrue(tf+" new foreground event",foreground.recordAlert(key,"TEST ONLY",now,now,0)>0);
                try(android.database.Cursor rows=foreground.getReadableDatabase().query("notifications",new String[]{"_id"},"title=?",new String[]{key},null,null,null)){
                    org.junit.Assert.assertEquals(tf,3,rows.getCount());
                }
            }
        } finally {
            try(com.xauusdpro99.notification.NotificationCenter cleanup=new com.xauusdpro99.notification.NotificationCenter(c)){
                cleanup.getWritableDatabase().delete("notifications","title LIKE ?",new String[]{prefix+"%"});
            }
        }
    }

    @Test
    public void notificationReplayAfterNewerEventAndReopen() {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String key="TEST ONLY — replay "+java.util.UUID.randomUUID();
        long now=System.currentTimeMillis(), first=now-600000L, second=now-300000L;
        try {
            try(com.xauusdpro99.notification.NotificationCenter center=new com.xauusdpro99.notification.NotificationCenter(c)){
                assertTrue(center.recordAlert(key,"TEST ONLY",first,first,0)>0);
                assertTrue(center.recordAlert(key,"TEST ONLY",second,second,0)>0);
            }
            try(com.xauusdpro99.notification.NotificationCenter reopened=new com.xauusdpro99.notification.NotificationCenter(c)){
                assertTrue("Older event replay accepted",reopened.recordAlert(key,"TEST ONLY",first,now,0)<0);
                assertTrue("Latest event replay accepted",reopened.recordAlert(key,"TEST ONLY",second,now,0)<0);
                assertTrue("Previously unseen older event accepted",reopened.recordAlert(key,"TEST ONLY",second-1,now,0)<0);
                assertTrue("New event suppressed",reopened.recordAlert(key,"TEST ONLY",now,now,0)>0);
                try(android.database.Cursor rows=reopened.getReadableDatabase().query("notifications",new String[]{"_id"},"title=?",new String[]{key},null,null,null)){
                    org.junit.Assert.assertEquals(3,rows.getCount());
                }
            }
        } finally {
            try(com.xauusdpro99.notification.NotificationCenter cleanup=new com.xauusdpro99.notification.NotificationCenter(c)){
                cleanup.getWritableDatabase().delete("notifications","title=?",new String[]{key});
            }
        }
    }

    @Test
    public void seedNotificationClaimsForProcessRestart() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String key="TEST ONLY — cold restart "+java.util.UUID.randomUUID();
        long now=System.currentTimeMillis();
        try(com.xauusdpro99.notification.NotificationCenter center=new com.xauusdpro99.notification.NotificationCenter(c)){
            assertTrue(center.recordAlert(key,"TEST ONLY",now-600000L,now-600000L,0)>0);
            assertTrue(center.recordAlert(key,"TEST ONLY",now-300000L,now-300000L,0)>0);
        }
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(new File(c.getFilesDir(),"notification-claim-restart.txt"))){
            out.write((android.os.Process.myPid()+"\n"+now+"\n"+key+"\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.getFD().sync();
        }
    }

    @Test
    public void recoverNotificationClaimsAfterProcessRestart() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File marker=new File(c.getFilesDir(),"notification-claim-restart.txt");
        String key;
        long now;
        try(java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.FileReader(marker))){
            int oldPid=Integer.parseInt(reader.readLine());
            assertTrue("Process was not replaced",oldPid!=android.os.Process.myPid());
            now=Long.parseLong(reader.readLine());
            key=reader.readLine();
        }
        assertTrue(key.startsWith("TEST ONLY — cold restart "));
        try(com.xauusdpro99.notification.NotificationCenter center=new com.xauusdpro99.notification.NotificationCenter(c)){
            try {
                assertTrue("Old claim replay",center.recordAlert(key,"TEST ONLY",now-600000L,now,0)<0);
                assertTrue("Latest claim replay",center.recordAlert(key,"TEST ONLY",now-300000L,now,0)<0);
                assertTrue("New claim rejected",center.recordAlert(key,"TEST ONLY",now,now,0)>0);
                try(android.database.Cursor rows=center.getReadableDatabase().query("notifications",new String[]{"_id"},"title=?",new String[]{key},null,null,null)){
                    org.junit.Assert.assertEquals(3,rows.getCount());
                }
            } finally {
                center.getWritableDatabase().delete("notifications","title=?",new String[]{key});
                assertTrue(marker.delete());
            }
        }
    }

    @Test
    public void concurrentNotificationClaimPostsSingleTrayAlert() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        if(android.os.Build.VERSION.SDK_INT>=33)
            InstrumentationRegistry.getInstrumentation().getUiAutomation().grantRuntimePermission(c.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);
        android.app.NotificationManager nm=c.getSystemService(android.app.NotificationManager.class);
        assertTrue(nm.areNotificationsEnabled());
        String key="TEST ONLY — tray claim "+java.util.UUID.randomUUID();
        long now=System.currentTimeMillis();
        java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.CountDownLatch ready=new java.util.concurrent.CountDownLatch(2),start=new java.util.concurrent.CountDownLatch(1);
        try {
            java.util.concurrent.Callable<Long> claim=()->{
                try(com.xauusdpro99.notification.NotificationCenter center=new com.xauusdpro99.notification.NotificationCenter(c)){
                    center.getWritableDatabase();
                    ready.countDown();
                    if(!start.await(15,java.util.concurrent.TimeUnit.SECONDS))throw new AssertionError("Start timeout");
                    long id=center.recordAlert(key,"TEST ONLY — not market data",now,now,0);
                    if(id>0)center.show(c,id,key,"TEST ONLY — not market data");
                    return id;
                }
            };
            java.util.concurrent.Future<Long> a=pool.submit(claim),b=pool.submit(claim);
            assertTrue(ready.await(15,java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();
            long x=a.get(30,java.util.concurrent.TimeUnit.SECONDS),y=b.get(30,java.util.concurrent.TimeUnit.SECONDS);
            assertTrue((x>0&&y<0)||(y>0&&x<0));
            int expected=(int)(Math.max(x,y)&0x7fffffff);
            long deadline=android.os.SystemClock.elapsedRealtime()+15000;
            int count=0;
            do {
                count=0;
                for(android.service.notification.StatusBarNotification n:nm.getActiveNotifications()){
                    if(key.contentEquals(n.getNotification().extras.getCharSequence(android.app.Notification.EXTRA_TITLE,""))){
                        count++;
                        org.junit.Assert.assertEquals(expected,n.getId());
                    }
                }
                if(count>0)break;
                android.os.SystemClock.sleep(200);
            }while(android.os.SystemClock.elapsedRealtime()<deadline);
            org.junit.Assert.assertEquals("Exactly one Android tray alert",1,count);
        } finally {
            start.countDown();
            pool.shutdownNow();
            pool.awaitTermination(30,java.util.concurrent.TimeUnit.SECONDS);
            for(android.service.notification.StatusBarNotification n:nm.getActiveNotifications())
                if(key.contentEquals(n.getNotification().extras.getCharSequence(android.app.Notification.EXTRA_TITLE,"")))nm.cancel(n.getTag(),n.getId());
            try(com.xauusdpro99.notification.NotificationCenter cleanup=new com.xauusdpro99.notification.NotificationCenter(c)){
                cleanup.getWritableDatabase().delete("notifications","title=?",new String[]{key});
            }
        }
    }

    @Test public void nextCandleForecastAuditDialog() throws Exception{
        UiDevice device=device();
        try(HeadsUpIsolation isolation=new HeadsUpIsolation(device)){
            launchApp(device,false);
            clickRobotNavigation(device,"SIGNAL CENTER");
            assertRobotPageSelected("SIGNAL CENTER");
            UiObject2 summary=device.wait(Until.findObject(By.desc("NEXT_CANDLE_FORECAST_SUMMARY")),10000L);
            assertNotNull("Forecast summary missing",summary);
            assertTrue("Forecast M3/M5/M15 rows missing",summary.getText().contains("M3:")&&summary.getText().contains("M5:")&&summary.getText().contains("M15:"));
            tapFreshSettingsControl(device,By.desc("NEXT_CANDLE_FORECAST_AUDIT"),"NEXT_CANDLE_FORECAST_AUDIT");
            assertTrue("Forecast audit dialog missing",device.wait(Until.hasObject(By.text("Audit prediksi candle")),10000L));
            File debug=new File(outputDirectory(),"debug");assertTrue(debug.isDirectory()||debug.mkdirs());
            try{
                // The probability feature intentionally changed this heading.
                // Verify the new complete SQLite report and the stronger meaning
                // of the disclaimer; never accept the title alone.
                UiObject2 report=device.wait(Until.findObject(By.textContains("Prob. adalah frekuensi hasil historis model dan arah yang sama")),10000L);
                assertNotNull("Observed SQLite forecast audit missing",report);
                String text=report.getText();
                assertTrue("Forecast audit must distinguish analog support from measured model accuracy",
                        text.contains("label analog berarti frekuensi candle historis serupa, bukan akurasi model"));
                assertTrue("Forecast audit must not claim entry or guaranteed probability",
                        text.contains("jaminan peluang transaksi")&&text.contains("bukan sinyal entry")&&text.contains("Persentase historis bukan peluang profit"));
                assertTrue("Forecast audit must describe calibration and limited samples",
                        text.contains("Sampel n kecil bersifat indikatif")&&text.contains("Model baru dipakai hanya jika lolos evaluasi kausal")&&text.contains("fallback aturan awal tetap estimasi"));
                assertTrue("Historical accuracy missing",text.contains("Akurasi historis")||text.contains("AKURASI HISTORIS"));
                for(String frame:new String[]{"M3","M5","M15"})assertTrue("Forecast frame missing "+frame,text.contains(frame+":"));
                assertTrue("Candle settlement and MIXED disclaimer missing",text.contains("MIXED = tidak memprediksi arah")&&text.contains("data terlambat/kurang tidak dihitung"));
                assertTrue(device.takeScreenshot(new File(debug,"next-candle-forecast-audit.png")));
            }catch(Exception | AssertionError failure){
                device.takeScreenshot(new File(debug,"next-candle-forecast-audit-failed.png"));
                try{device.dumpWindowHierarchy(new File(debug,"next-candle-forecast-audit-failed.xml"));}
                catch(Exception diagnostic){failure.addSuppressed(diagnostic);}
                throw failure;
            }
            click(device,"OK");
            assertTrue("Forecast audit did not dismiss",device.wait(Until.gone(By.text("Audit prediksi candle")),10000L));
            android.util.Log.i("CandleForecast","NEXT_CANDLE_FORECAST_AUDIT_DIALOG_VERIFIED");
        }
    }

    @Test public void marketReplayDialog() throws Exception{
        UiDevice d=device();
        try(HeadsUpIsolation isolation=new HeadsUpIsolation(d)){
            launchApp(d,true);
            Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
            try(com.xauusdpro99.notification.NotificationCenter history=new com.xauusdpro99.notification.NotificationCenter(context)){
                long base=1_800_000L,at=base+15_000L,now=base+180_000L;
                com.xauusdpro99.data.candle.CandleTimeframe tf=com.xauusdpro99.data.candle.CandleTimeframe.M1;
                com.xauusdpro99.data.candle.Candle pre=new com.xauusdpro99.data.candle.Candle("XAUUSD",tf,base-60_000,100,110,90,102,1,1,false,"BiQuote OHLC REST",base);
                com.xauusdpro99.data.candle.Candle after=new com.xauusdpro99.data.candle.Candle("XAUUSD",tf,base+60_000,100,110,90,105,1,1,false,"BiQuote OHLC REST",now);
                com.xauusdpro99.notification.MarketReplay replay=com.xauusdpro99.notification.MarketReplay.capture(tf,at,base,102,"RSI 50","BiQuote",java.util.Collections.singletonList(pre)).withObserved(java.util.Collections.singletonList(after),now);
                long id=history.record("REPLAY TEST FIXTURE","Fixture notifikasi untuk uji UI",base);
                try{
                    com.xauusdpro99.notification.NotificationCenter.Item item=null;
                    for(com.xauusdpro99.notification.NotificationCenter.Item row:history.recent(200))if(row.id==id){item=row;break;}
                    assertNotNull(item);final com.xauusdpro99.notification.NotificationCenter.Item picked=item;
                    InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                        for(Activity candidate:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))if(candidate instanceof MainActivity){((MainActivity)candidate).renderReplay(picked,replay);return;}
                        throw new AssertionError("MainActivity not resumed");
                    });
                    assertTrue(d.wait(Until.hasObject(By.text("Market Replay — M1")),10000L));
                    assertNotNull(d.wait(Until.findObject(By.desc("MARKET_REPLAY_CHART")),10000L));
                    File debug=new File(outputDirectory(),"debug");assertTrue(debug.isDirectory()||debug.mkdirs());
                    assertTrue(d.takeScreenshot(new File(debug,"market-replay.png")));
                    click(d,"TUTUP");assertTrue(d.wait(Until.gone(By.text("Market Replay — M1")),10000L));
                    android.util.Log.i("MarketReplay","MARKET_REPLAY_CHART_DIALOG_VERIFIED");
                }finally{history.getWritableDatabase().delete("notifications","_id=?",new String[]{Long.toString(id)});}
            }
        }
    }

    @Test public void liveAlertOutcomeAuditDialog() throws Exception {
        UiDevice d=device();
        String headsUp=d.executeShellCommand("settings get global heads_up_notifications_enabled").trim();
        assertTrue(headsUp.matches("null|[01]"));
        try {
            d.executeShellCommand("settings put global heads_up_notifications_enabled 0");
            d.executeShellCommand("cmd statusbar collapse");
            launchApp(d,true);
            openNotificationPage(d);
            findSettingsControl(d,By.desc("LIVE_ALERT_OUTCOME_AUDIT"),"LIVE_ALERT_OUTCOME_AUDIT").click();
            assertTrue("Outcome audit dialog missing",d.wait(Until.hasObject(By.text("Audit hasil notifikasi")),15000L));
            assertTrue("No actual local report",d.wait(Until.hasObject(By.textContains("Audit lokal notifikasi")),10000L));
            assertTrue(d.takeScreenshot(new File(outputDirectory(),"live-alert-outcome-audit.png")));
            click(d,"OK");
            assertTrue("Audit dialog did not close",d.wait(Until.gone(By.text("Audit hasil notifikasi")),5000L));
            android.util.Log.i("AlertOutcome","OUTCOME_AUDIT_DIALOG_VERIFIED; live result count not asserted");
        } finally {
            if("null".equals(headsUp))d.executeShellCommand("settings delete global heads_up_notifications_enabled");
            else d.executeShellCommand("settings put global heads_up_notifications_enabled "+headsUp);
        }
    }

    private void auditZonePresenceVoiceSwitch(UiDevice device) throws Exception {
        android.content.SharedPreferences settings=com.xauusdpro99.notification.NotificationSettings.open(InstrumentationRegistry.getInstrumentation().getTargetContext());
        String key=com.xauusdpro99.notification.NotificationSettings.ZONE_PRESENCE_VOICE;
        boolean existed=settings.contains(key),before=settings.getBoolean(key,false);
        boolean price=settings.getBoolean("voice_enabled",true);
        boolean m1=com.xauusdpro99.notification.NotificationSettings.m1VoiceEnabled(settings);
        boolean path=com.xauusdpro99.notification.NotificationSettings.pathVoiceEnabled(settings);
        BySelector control=By.desc("ZONE_PRESENCE_VOICE_SWITCH");
        try {
            assertEquals("SUARA POSISI ZONA: "+(before?"ON":"OFF"),findSettingsControl(device,control,"ZONE_PRESENCE_VOICE_SWITCH").getText());
            tapFreshSettingsControl(device,control,"ZONE_PRESENCE_VOICE_SWITCH");
            long deadline=android.os.SystemClock.elapsedRealtime()+5000L;
            while(settings.getBoolean(key,false)==before&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(100L);
            assertEquals(!before,settings.getBoolean(key,false));
            assertEquals("SUARA POSISI ZONA: "+(!before?"ON":"OFF"),findSettingsControl(device,control,"ZONE_PRESENCE_VOICE_SWITCH").getText());
            tapFreshSettingsControl(device,control,"ZONE_PRESENCE_VOICE_SWITCH");
            deadline=android.os.SystemClock.elapsedRealtime()+5000L;
            while(settings.getBoolean(key,false)!=before&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(100L);
            assertEquals(before,settings.getBoolean(key,false));
            assertEquals(price,settings.getBoolean("voice_enabled",true));
            assertEquals(m1,com.xauusdpro99.notification.NotificationSettings.m1VoiceEnabled(settings));
            assertEquals(path,com.xauusdpro99.notification.NotificationSettings.pathVoiceEnabled(settings));
            android.util.Log.i("ZonePresenceVoiceTest","ZONE_PRESENCE_NATIVE_SWITCH_ON_OFF_ISOLATED_VERIFIED");
        }finally{
            android.content.SharedPreferences.Editor restore=settings.edit();
            if(existed)restore.putBoolean(key,before);else restore.remove(key);
            assertTrue(restore.commit());
        }
    }

    @Test
    public void signalHistoryDialogLifecycle() throws Exception {
        UiDevice device=device();
        BySelector title=By.text("Riwayat & statistik keputusan");
        BySelector report=By.textContains("STATISTIK KEPUTUSAN SQLITE");
        // Keep notification delivery active while isolating these coordinate taps
        // from the emulator's heads-up overlay. Tray interaction has separate coverage.
        String headsUp=device.executeShellCommand("settings get global heads_up_notifications_enabled").trim();
        assertTrue("Unexpected heads-up setting: "+headsUp,headsUp.matches("null|[01]"));
        try {
            device.executeShellCommand("settings put global heads_up_notifications_enabled 0");
            assertTrue("Could not isolate history dialog taps",
                    "0".equals(device.executeShellCommand("settings get global heads_up_notifications_enabled").trim()));
            device.executeShellCommand("cmd statusbar collapse");
            for(boolean portrait:new boolean[]{false,true}){
                launchApp(device,portrait);
                click(device,"SIGNAL CENTER");
                auditZonePresenceVoiceSwitch(device);
                findSettingsControl(device,By.desc("SIGNAL_DECISION_HISTORY"),"SIGNAL_DECISION_HISTORY").click();
                if(!device.wait(Until.hasObject(title),1000L)){
                    device.executeShellCommand("cmd statusbar collapse");
                    if(!device.hasObject(title))findSettingsControl(device,By.desc("SIGNAL_DECISION_HISTORY"),"SIGNAL_DECISION_HISTORY").click();
                }
                assertTrue("History dialog missing",device.wait(Until.hasObject(title),10000L));
                closeSignalHistoryDialog(device,title,"initial_"+portrait);
                findSettingsControl(device,By.desc("SIGNAL_DECISION_HISTORY"),"SIGNAL_DECISION_HISTORY").click();
                assertTrue("History report missing",device.wait(Until.hasObject(report),30000L));
                assertTrue("History read failed",!device.hasObject(By.textContains("RIWAYAT SQLITE: READ FAILED")));
                File debug=new File(outputDirectory(),"debug");
                assertTrue(debug.isDirectory()||debug.mkdirs());
                assertTrue(device.takeScreenshot(new File(debug,"signal-history-"+portrait+".png")));
                closeSignalHistoryDialog(device,title,"report_"+portrait);
            }
            findSettingsControl(device,By.desc("SIGNAL_DECISION_HISTORY"),"SIGNAL_DECISION_HISTORY").click();
            assertTrue(device.wait(Until.hasObject(title),10000L));
            device.setOrientationLandscape();
            awaitOrientation(device,false);
            if(device.hasObject(title))closeSignalHistoryDialog(device,title,"rotation");
            assertTrue(device.wait(Until.gone(title),10000L));
            click(device,"SIGNAL CENTER");
            revealAndTapSignalHistoryAfterRotation(device);
            assertTrue("Report missing after rotation",device.wait(Until.hasObject(report),30000L));
            closeSignalHistoryDialog(device,title,"reopened_after_rotation");
            click(device,"LIVE CHART");
            clickTimeframe(device,"D1");
            File d1Debug=new File(outputDirectory(),"debug");
            assertTrue(d1Debug.isDirectory()||d1Debug.mkdirs());
            java.lang.reflect.Field d1Selected=MainActivity.class.getDeclaredField("selectedTimeframe");
            d1Selected.setAccessible(true);
            BySelector dailyTitle=By.text("Prediksi D1 per jam • WIB");
            try{
                clickStableTimeframe(device,"D1",d1Selected,d1Debug,true);
                assertTrue("D1 hourly detail not opened",device.wait(Until.hasObject(dailyTitle),10000L));
            }catch(Exception | AssertionError failure){
                device.takeScreenshot(new File(d1Debug,"d1-hourly-long-press-failed.png"));
                try{device.dumpWindowHierarchy(new File(d1Debug,"d1-hourly-long-press-failed.xml"));}
                catch(Exception diagnostic){failure.addSuppressed(diagnostic);}
                throw failure;
            }
            android.content.SharedPreferences dailyPrefs=com.xauusdpro99.notification.NotificationSettings.open(InstrumentationRegistry.getInstrumentation().getTargetContext());
            String dailyKey=com.xauusdpro99.notification.NotificationSettings.D1_HOURLY_VOICE;
            boolean dailyHad=dailyPrefs.contains(dailyKey),dailyBefore=dailyPrefs.getBoolean(dailyKey,false);
            boolean categoryBefore=com.xauusdpro99.notification.NotificationSettings.predictionEnabled(dailyPrefs);
            boolean m1Before=com.xauusdpro99.notification.NotificationSettings.m1VoicePreferenceEnabled(dailyPrefs);
            boolean zoneBefore=com.xauusdpro99.notification.NotificationSettings.zonePresenceVoiceEnabled(dailyPrefs);
            try{
                BySelector dailySwitch=By.desc("D1_HOURLY_VOICE_SWITCH");
                assertTrue(device.wait(Until.hasObject(dailySwitch),5000L));
                device.findObject(dailySwitch).click();
                awaitCategoryNotificationState(device,dailyPrefs,dailyKey,"D1_HOURLY_VOICE_SWITCH","SUARA PREDIKSI D1",!dailyBefore);
                assertEquals(categoryBefore,com.xauusdpro99.notification.NotificationSettings.predictionEnabled(dailyPrefs));
                assertEquals(m1Before,com.xauusdpro99.notification.NotificationSettings.m1VoicePreferenceEnabled(dailyPrefs));
                assertEquals(zoneBefore,com.xauusdpro99.notification.NotificationSettings.zonePresenceVoiceEnabled(dailyPrefs));
                device.findObject(dailySwitch).click();
                awaitCategoryNotificationState(device,dailyPrefs,dailyKey,"D1_HOURLY_VOICE_SWITCH","SUARA PREDIKSI D1",dailyBefore);
                File debug=new File(outputDirectory(),"debug");assertTrue(debug.isDirectory()||debug.mkdirs());
                assertTrue(device.takeScreenshot(new File(debug,"d1-hourly-detail.png")));
                android.util.Log.i("D1HourlyForecastTest","D1_HOURLY_NATIVE_DETAIL_AND_VOICE_SWITCH_VERIFIED");
            }finally{
                android.content.SharedPreferences.Editor restoreDaily=dailyPrefs.edit();
                if(dailyHad)restoreDaily.putBoolean(dailyKey,dailyBefore);else restoreDaily.remove(dailyKey);
                assertTrue(restoreDaily.commit());
                if(device.hasObject(dailyTitle))device.pressBack();
            }
        }finally{
            String restore=headsUp.equals("null")?"settings delete global heads_up_notifications_enabled"
                    :"settings put global heads_up_notifications_enabled "+headsUp;
            device.executeShellCommand(restore);
            assertTrue("Heads-up setting was not restored",headsUp.equals(
                    device.executeShellCommand("settings get global heads_up_notifications_enabled").trim()));
            if(device.hasObject(title))device.pressBack();
            device.setOrientationLandscape();
        }
    }

    private static void closeSignalHistoryDialog(UiDevice device,BySelector title,String phase){
        // Capture the actual positive button and its bounds in the same poll.
        // UiAutomator may replace its active root while the SQLite report expands;
        // a separate hasObject(TUTUP) followed by findObject(TUTUP) lost that node.
        BySelector positive=By.res("android","button1").pkg(PACKAGE).text("TUTUP");
        androidx.test.uiautomator.Configurator config=androidx.test.uiautomator.Configurator.getInstance();
        long oldIdle=config.getWaitForIdleTimeout();
        android.graphics.Rect prior=null;
        try{
            config.setWaitForIdleTimeout(0L);
            long deadline=android.os.SystemClock.elapsedRealtime()+15000L;
            do{
                android.graphics.Rect bounds=null;
                try{
                    UiObject2 control=device.findObject(positive);
                    if(control!=null&&control.isEnabled()&&control.isClickable()
                            &&PACKAGE.equals(device.getCurrentPackageName())&&device.hasObject(title)){
                        bounds=control.getVisibleBounds();
                    }
                }catch(androidx.test.uiautomator.StaleObjectException transientRoot){
                    android.util.Log.i("SignalHistoryUi","CLOSE_NODE_REACQUIRE "+phase);
                }
                if(bounds!=null&&!bounds.isEmpty()&&bounds.equals(prior)){
                    android.util.Log.i("SignalHistoryUi","CLOSE_TAP "+phase+" "+bounds);
                    assertTrue("Riwayat Sinyal close touch failed: "+phase,device.click(bounds.centerX(),bounds.centerY()));
                    if(!device.wait(Until.gone(title),10000L)){
                        captureSettingsFailure(device,"signal_history_close_did_not_dismiss_"+phase);
                        throw new AssertionError("Riwayat Sinyal did not dismiss: "+phase);
                    }
                    android.util.Log.i("SignalHistoryUi","CLOSE_VERIFIED "+phase);
                    return;
                }
                prior=bounds;
                android.os.SystemClock.sleep(150L);
            }while(android.os.SystemClock.elapsedRealtime()<deadline);
            captureSettingsFailure(device,"signal_history_close_not_visible_"+phase);
            throw new AssertionError("Visible Riwayat Sinyal TUTUP button not found: "+phase);
        }finally{
            config.setWaitForIdleTimeout(oldIdle);
        }
    }

    @Test
    public void emptyNotificationHistoryOnFreshInstall() throws Exception {
        UiDevice device = device();
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        com.xauusdpro99.notification.NotificationCenter history =
            new com.xauusdpro99.notification.NotificationCenter(context);
        String headsUp=device.executeShellCommand("settings get global heads_up_notifications_enabled").trim();
        try {
            device.executeShellCommand("settings put global heads_up_notifications_enabled 0");
            assertTrue("Cannot isolate heads-up overlay", "0".equals(device.executeShellCommand("settings get global heads_up_notifications_enabled").trim()));
            assertTrue("Fresh emulator history must be empty before launch", history.recent(1).isEmpty());
            launchApp(device, false);
            openNotificationPage(device);
            // Exercise the real production renderer with an isolated empty snapshot.
            // Live alerts remain enabled and their database is never cleared.
            File debug = new File(outputDirectory(), "debug");
            assertTrue("Cannot create evidence directory", debug.isDirectory() || debug.mkdirs());
            for (int i=0;i<2;i++){
                InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                    MainActivity activity=null;
                    for(android.app.Activity candidate:androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)){
                        if(candidate instanceof MainActivity){activity=(MainActivity)candidate;break;}
                    }
                    assertTrue("MainActivity not resumed",activity!=null);
                    activity.renderNotificationHistory(java.util.Collections.emptyList());
                });
                assertTrue("Empty history message missing",device.wait(Until.hasObject(By.text("Belum ada riwayat notifikasi.")),10000L));
                assertTrue("Mark-all must not appear for empty history",!device.hasObject(By.text("TANDAI SEMUA DIBACA")));
                assertTrue("Empty history screenshot failed",device.takeScreenshot(new File(debug,"empty-history-"+i+".png")));
                device.dumpWindowHierarchy(new File(debug,"empty-history-"+i+".xml"));
                click(device,"OK");
                assertTrue("Empty history dialog did not close",device.wait(Until.gone(By.text("Belum ada riwayat notifikasi.")),10000L));
            }
            // Independently exercise the real button and accept only a valid snapshot state.
            for(int i=0;i<2;i++){
                tapFreshSettingsControl(device,By.pkg(PACKAGE).text("RIWAYAT NOTIFIKASI"),"RIWAYAT NOTIFIKASI");
                BySelector empty=By.text("Belum ada riwayat notifikasi.");
                BySelector populated=By.text("Pilih item untuk tandai dibaca");
                long deadline=android.os.SystemClock.elapsedRealtime()+10000L;
                while(!device.hasObject(empty)&&!device.hasObject(populated)&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(200);
                if(!device.hasObject(empty)&&!device.hasObject(populated)){
                    device.takeScreenshot(new File(debug,"real-history-missing-"+i+".png"));
                    device.dumpWindowHierarchy(new File(debug,"real-history-missing-"+i+".xml"));
                }
                if(device.hasObject(empty)){
                    assertTrue("Empty history has mark-all",!device.hasObject(By.text("TANDAI SEMUA DIBACA")));
                    click(device,"OK");
                }else{
                    assertTrue("Real history dialog missing",device.hasObject(populated));
                    assertTrue("Populated dialog without persisted history",!history.recent(1).isEmpty());
                    assertTrue("Populated history missing mark-all",device.hasObject(By.text("TANDAI SEMUA DIBACA")));
                    click(device,"TUTUP");
                }
                assertTrue("History dialog did not close",device.wait(Until.gone(empty),10000L)&&device.wait(Until.gone(populated),10000L));
            }
            android.util.Log.i("SettingsUiAudit","Empty renderer and real history open/close/reopen verified");
        } finally {
            try {
                device.executeShellCommand("null".equals(headsUp)?"settings delete global heads_up_notifications_enabled":"settings put global heads_up_notifications_enabled "+headsUp);
                assertTrue("Heads-up setting not restored",headsUp.equals(device.executeShellCommand("settings get global heads_up_notifications_enabled").trim()));
            } finally {history.close();}
        }
    }

    @Test
    public void allSixPagesRenderInPortrait() throws Exception {
        UiDevice device = device();
        File output = outputDirectory();
        launchApp(device, true);
        exerciseChartControls(device);
        captureAllPages(device, output, "portrait");
        assertScreenshots(output, "portrait");
    }

    // Split the original portrait composite into independently bounded
    // native acceptance groups. The composite remains available for local
    // use; the CI pipeline requires each equivalent subgroup, in order.
    @Test
    public void standardPortraitChartSelectors() throws Exception {
        UiDevice device=device();
        launchApp(device,true);
        exerciseChartSelectors(device);
        android.util.Log.i("ChartUiTest","STANDARD_PORTRAIT_SELECTORS_VERIFIED");
    }

    @Test
    public void standardPortraitMarketChat() throws Exception {
        UiDevice device=device();
        launchApp(device,true);
        verifyMarketChat(device,true);
        android.util.Log.i("MarketChatAudit","STANDARD_PORTRAIT_CHAT_VERIFIED");
    }

    private static void verifyMarketChat(UiDevice d,boolean portrait) throws Exception {
        try(HeadsUpIsolation isolation=new HeadsUpIsolation(d)){
            click(d,"LIVE CHART");
            UiObject2 chart=d.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),10000L);
            assertNotNull("Chart before chat",chart);
            android.graphics.Rect before=chart.getVisibleBounds();
            UiObject2 robot=d.wait(Until.findObject(By.desc(com.xauusdpro99.voice.RobotPrayer.ROBOT_DESCRIPTION)),10000L);
            assertNotNull("Robot chat access",robot);robot.click();
            assertTrue("Chat opened via actual robot tap",d.wait(Until.hasObject(By.text("CHAT ASSISTANT")),10000L));
            UiObject2 panel=d.wait(Until.findObject(By.desc("MARKET_CHAT_PANEL")),10000L);
            assertNotNull("Native chat panel",panel);
            if(!portrait&&before.width()>=d.getDisplayWidth()/2){
                chart=d.findObject(By.desc("LIVE_CANDLE_CHART"));
                assertNotNull("Landscape chart remains visible while chat is open",chart);
                {
                    android.graphics.Rect splitChart=chart.getVisibleBounds(),splitPanel=panel.getVisibleBounds();
                    assertTrue("Chat and chart must be side by side",splitChart.right<=splitPanel.left&&splitChart.width()>before.width()/3);
                    assertTrue("Chart shrinks only while chat open",splitChart.width()<before.width());
                }
            }
            UiObject2 input=d.wait(Until.findObject(By.desc("MARKET_CHAT_INPUT")),5000L);
            assertNotNull("Chat composer",input);
            input.setText("Analisis M99");
            UiObject2 send=d.wait(Until.findObject(By.desc("MARKET_CHAT_SEND")),5000L);
            assertNotNull("Send control",send);send.click();
            assertTrue("Unsupported timeframe must be answered precisely",d.wait(Until.hasObject(By.textStartsWith("Timeframe M99 tidak tersedia")),10000L));
            UiObject2 m15=d.wait(Until.findObject(By.text("Analisis M15")),5000L);
            assertNotNull("Quick analysis control",m15);
            long sent=android.os.SystemClock.elapsedRealtime();
            m15.click();
            boolean replied=false;
            long deadline=sent+10000L;
            do {
                replied=d.hasObject(By.textStartsWith("XAUUSD • SNAPSHOT"))||d.hasObject(By.textStartsWith("DATA LIVE"));
                if(!replied)android.os.SystemClock.sleep(100L);
            }while(!replied&&android.os.SystemClock.elapsedRealtime()<deadline);
            if(!replied){
                File debug=outputDirectory();
                String name="market-chat-reply-failed-"+(portrait?"portrait":"landscape");
                d.takeScreenshot(new File(debug,name+".png"));
                try{d.dumpWindowHierarchy(new File(debug,name+".xml"));}
                catch(Exception ex){android.util.Log.w("MarketChatAudit","CHAT_FAILURE_HIERARCHY",ex);}
            }
            assertTrue("Real M15 question must answer from LIVE snapshot or explicitly withhold",replied);
            android.util.Log.i("MarketChatAudit","MARKET_CHAT_UI_REPLY_OBSERVED_MS="+(android.os.SystemClock.elapsedRealtime()-sent)+" portrait="+portrait);
            // Verify the native span renderer, including semantic direction colors,
            // without requiring a particular market direction or sample count.
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                String report="XAUUSD • SNAPSHOT 13:01:00 WIB\nMid 1.00\n━━ M15 ━━\nStruktur: BULLISH / BEARISH / MIXED\nRSI14 47\nEMA10/20/50/100/200: 1 / 2\nSupply terdekat: 2–3\nDemand terdekat: 0.5–0.9\nPrediksi M15: bearish → 1.00 | Prob. 26%\nNAIK: jika close di atas 2\nWaktu breakout: referensi historis\nTURUN: jika close di bawah 1";
                CharSequence formatted=MarketChatPanel.styledAnswer(report);
                assertTrue("Native answer must retain styled spans",formatted instanceof android.text.Spanned);
                android.text.Spanned spans=(android.text.Spanned)formatted;
                String rendered=formatted.toString();
                for(String line:report.split("\\n"))assertTrue("Missing evidence line: "+line,rendered.contains(line));
                assertTrue("Answer has readable paragraph spacing",rendered.contains("\n\nINDIKATOR TEKNIKAL\n"));
                java.util.HashSet<Integer> colors=new java.util.HashSet<>();
                for(android.text.style.ForegroundColorSpan color:spans.getSpans(0,spans.length(),android.text.style.ForegroundColorSpan.class))colors.add(color.getForegroundColor());
                assertTrue("Distinct readable section colors",colors.size()>=7);
                assertTrue("Headings bold",spans.getSpans(0,spans.length(),android.text.style.StyleSpan.class).length>=7);
                for(String keyword:new String[]{"13:01:00","1.00","bearish","26%"}){
                    int at=rendered.indexOf(keyword);assertTrue("Key value retained",at>=0);
                    boolean bold=false;
                    for(android.text.style.StyleSpan span:spans.getSpans(at,at+keyword.length(),android.text.style.StyleSpan.class))
                        if(span.getStyle()==android.graphics.Typeface.BOLD&&spans.getSpanStart(span)<=at&&spans.getSpanEnd(span)>=at+keyword.length())bold=true;
                    assertTrue("Important value bold: "+keyword,bold);
                }
                String[] directions={"BULLISH","BEARISH","MIXED"};
                int[] directionColors={MarketChatPresentation.Tone.BULL.color,MarketChatPresentation.Tone.BEAR.color,MarketChatPresentation.Tone.PREDICTION.color};
                for(int k=0;k<directions.length;k++){
                    int at=rendered.indexOf(directions[k]);assertTrue("Direction retained",at>=0);
                    boolean colored=false;
                    for(android.text.style.ForegroundColorSpan span:spans.getSpans(at,at+directions[k].length(),android.text.style.ForegroundColorSpan.class))
                        if(span.getForegroundColor()==directionColors[k]&&spans.getSpanStart(span)==at&&spans.getSpanEnd(span)==at+directions[k].length())colored=true;
                    assertTrue("Directional word individually colored",colored);
                }
                int rise=rendered.indexOf("NAIK:"),fall=rendered.indexOf("TURUN:");
                assertEquals(MarketChatPresentation.Tone.RISE.color,spans.getSpans(rise,rise+1,android.text.style.ForegroundColorSpan.class)[0].getForegroundColor());
                assertEquals(MarketChatPresentation.Tone.FALL.color,spans.getSpans(fall,fall+1,android.text.style.ForegroundColorSpan.class)[0].getForegroundColor());
            });
            android.util.Log.i("MarketChatAudit","MARKET_CHAT_PARAGRAPH_SPANS_VERIFIED portrait="+portrait);
            // The default answer is the compact projection; full evidence remains available.
            boolean liveAnswer=d.hasObject(By.textStartsWith("XAUUSD • SNAPSHOT"));
            if(liveAnswer){
                UiObject2 detail=d.wait(Until.findObject(By.desc("MARKET_CHAT_DETAIL")),5000L);
                assertNotNull("Native full-detail toggle",detail);detail.click();
                assertTrue("Full answer retains the original source evidence",d.wait(Until.hasObject(By.textContains("Sumber BiQuote")),5000L));
                UiObject2 collapse=d.wait(Until.findObject(By.desc("MARKET_CHAT_DETAIL")),5000L);
                assertNotNull("Return to summary",collapse);collapse.click();
                assertTrue("Compact answer hides optional source details",d.wait(Until.gone(By.textContains("Sumber BiQuote")),5000L));
                android.util.Log.i("MarketChatAudit","MARKET_CHAT_DETAIL_TOGGLE_VERIFIED portrait="+portrait);
            }
            File output=new File(outputDirectory(),portrait?"chat-portrait.png":"chat-landscape.png");
            assertTrue("Actual market chat screenshot",captureActualDisplay(d,output));
            UiObject2 clear=d.wait(Until.findObject(By.desc("MARKET_CHAT_CLEAR")),5000L);
            assertNotNull("Native clear conversation control",clear);clear.click();
            assertTrue("Clear confirmation",d.wait(Until.hasObject(By.text("Hapus percakapan?")),5000L));
            UiObject2 confirm=d.wait(Until.findObject(By.res("android","button1")),5000L);
            assertNotNull("Confirm deletion",confirm);confirm.click();
            assertTrue("Conversation reset to welcome",d.wait(Until.hasObject(By.textStartsWith("Tanyakan arah, breakout")),5000L));
            assertFalse("Previous chat response cleared",d.hasObject(By.textStartsWith("XAUUSD • SNAPSHOT"))||d.hasObject(By.textStartsWith("DATA LIVE"))||d.hasObject(By.textStartsWith("Timeframe M99 tidak tersedia")));
            assertNotNull("Composer remains available",d.findObject(By.desc("MARKET_CHAT_INPUT")));
            android.util.Log.i("MarketChatAudit","MARKET_CHAT_CLEAR_VERIFIED portrait="+portrait);
            UiObject2 close=d.wait(Until.findObject(By.desc("MARKET_CHAT_CLOSE")),5000L);
            assertNotNull("Chat close",close);close.click();
            assertTrue("Chat closes",d.wait(Until.gone(By.text("CHAT ASSISTANT")),10000L));
            chart=d.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),10000L);
            assertNotNull("Chart restored after chat",chart);
            assertTrue("Chart full width restored",Math.abs(chart.getVisibleBounds().width()-before.width())<=2);
            android.util.Log.i("MarketChatAudit","MARKET_CHAT_NATIVE_INPUT_CLOSE_VERIFIED portrait="+portrait);
        }
    }

    @Test
    public void standardPortraitChartGestures() throws Exception {
        UiDevice device=device();
        launchApp(device,true);
        clickTimeframe(device,"M1");
        selectEmaOffForEvidence(device);
        click(device,"EMA: OFF");
        assertTrue("EMA10 selection before portrait gesture audit",device.wait(Until.hasObject(By.text("EMA: 10")),10000L));
        exerciseChartGestures(device);
        android.util.Log.i("ChartUiTest","STANDARD_PORTRAIT_GESTURES_VERIFIED");
    }

    private static void auditJourneyEndAnchorReflow(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
            EndAnchoredScrollView scroll=new EndAnchoredScrollView(context);
            scroll.setPadding(0,0,0,0);scroll.setFillViewport(false);
            View content=new View(context);content.setMinimumHeight(600);
            scroll.addView(content,new android.widget.FrameLayout.LayoutParams(300,600));
            int width=View.MeasureSpec.makeMeasureSpec(300,View.MeasureSpec.EXACTLY);
            int height=View.MeasureSpec.makeMeasureSpec(200,View.MeasureSpec.EXACTLY);
            scroll.measure(width,height);scroll.layout(0,0,300,200);
            scroll.scrollTo(0,600);
            assertEquals("Fixture at original end",400,scroll.getScrollY());
            content.getLayoutParams().height=674;content.setMinimumHeight(674);content.requestLayout();
            scroll.measure(width,height);scroll.layout(0,0,300,200);
            assertEquals("Report grows while reading its end",474,scroll.getScrollY());
            assertFalse("New terminal content clipped",scroll.canScrollVertically(1));
            scroll.scrollTo(0,100);
            content.getLayoutParams().height=748;content.setMinimumHeight(748);content.requestLayout();
            scroll.measure(width,height);scroll.layout(0,0,300,200);
            assertEquals("Interior reading position not pulled to end",100,scroll.getScrollY());
            scroll.scrollTo(0,748);
            content.getLayoutParams().height=620;content.setMinimumHeight(620);content.requestLayout();
            scroll.measure(width,height);scroll.layout(0,0,300,200);
            assertEquals("Shrinking report remains at end",420,scroll.getScrollY());
            android.util.Log.i("PageScrollAudit","JOURNEY_END_ANCHOR_REFLOW_VERIFIED");
        });
    }

    @Test
    public void standardPortraitSixPagesEvidence() throws Exception {
        UiDevice device=device();
        File output=outputDirectory();
        launchApp(device,true);
        auditJourneyEndAnchorReflow();
        captureAllPages(device,output,"portrait");
        assertScreenshots(output,"portrait");
        android.util.Log.i("ChartUiTest","STANDARD_PORTRAIT_SIX_PAGES_VERIFIED");
    }

    @Test
    public void fullHdLandscapeChartControls() throws Exception {
        UiDevice device = device();
        launchApp(device, false);
        android.util.Log.i("ChartUiTest", "FULL_HD_CHART_CHECKS_BEGIN");
        verifyCompactChartRendering();
        verifyCandleTipGlowPixels();
        verifyTimeframeTrendButtons();
        verifyCandleBorderIsStatic();
        verifyLandscapeNavigationReorder(device);
        verifyM1ForecastPanelBounds(device);
        verifyMarketChat(device,false);
        android.util.Log.i("ChartUiTest", "FULL_HD_CHART_LAYOUT_VERIFIED");
    }

    @Test
    public void fullHdLandscapeChartSelectors() throws Exception {
        UiDevice device = device();
        launchApp(device, false);
        android.util.Log.i("ChartUiTest", "FULL_HD_CHART_SELECTORS_BEGIN");
        exerciseChartSelectors(device);
        android.util.Log.i("ChartUiTest", "FULL_HD_CHART_SELECTORS_VERIFIED");
    }

    @Test
    public void fullHdLandscapeChartGestures() throws Exception {
        UiDevice device = device();
        launchApp(device, false);
        clickTimeframe(device, "M1");
        selectEmaOffForEvidence(device);
        click(device, "EMA: OFF");
        assertTrue("EMA10 selection before gesture audit",device.wait(Until.hasObject(By.text("EMA: 10")),10000L));
        android.util.Log.i("ChartUiTest", "FULL_HD_CHART_GESTURES_BEGIN");
        exerciseChartGestures(device);
        android.util.Log.i("ChartUiTest", "FULL_HD_CHART_CONTROLS_VERIFIED");
    }

    @Test
    public void allSixPagesRenderInLandscape() throws Exception {
        UiDevice device = device();
        File output = outputDirectory();
        launchApp(device, false);
        captureAllPages(device, output, "landscape");
        assertScreenshots(output, "landscape");
        android.util.Log.i("ChartUiTest","STANDARD_LANDSCAPE_VERIFIED");
    }

    @Test public void landscapeAlertSettingsAudit() throws Exception {
        UiDevice device=device();
        // Live heads-up banners must not intercept real touch events during this dialog audit.
        // Keep the application's notifications enabled and restore the emulator setting on exit.
        try(HeadsUpIsolation isolation=new HeadsUpIsolation(device)){
        launchApp(device,false);
        openNotificationPage(device);
        android.util.Log.i("SettingsUiAudit","ALERT_SETTINGS_BEGIN");
                auditDialog(device,"PILIH JENIS ALERT","Jenis alert aktif","BATAL");
                click(device,"PILIH JENIS ALERT");
                String first=com.xauusdpro99.data.alert.MarketAlertEngine.Type.values()[0].name();
                UiObject2 option=waitForText(device,first,10000L);
                assertTrue("Alert option missing",option!=null);
                boolean original=option.isChecked();
                android.graphics.Rect bounds=option.getVisibleBounds();
                assertTrue("Alert option not enabled/checkable",option.isEnabled()&&option.isCheckable());
                assertTrue("Alert option has no visible hit target",!bounds.isEmpty());
                android.util.Log.i("SettingsUiAudit","ALERT_TAP "+first+" original="+original+" bounds="+bounds);
                tapFreshSettingsControl(device,By.pkg(PACKAGE).text(first).checkable(true),first);
                boolean changed=false;
                String last="missing";
                long deadline=android.os.SystemClock.elapsedRealtime()+10000L;
                while(android.os.SystemClock.elapsedRealtime()<deadline){
                    option=device.findObject(By.pkg(PACKAGE).text(first).checkable(true));
                    if(option!=null){
                        boolean checked=option.isChecked();
                        last="checked="+checked+" bounds="+option.getVisibleBounds();
                        if(checked!=original){changed=true;break;}
                    }
                    android.os.SystemClock.sleep(150L);
                }
                if(!changed){
                    File debug=new File(outputDirectory(),"debug");
                    debug.mkdirs();
                    device.takeScreenshot(new File(debug,"alert-toggle-failed.png"));
                    device.dumpWindowHierarchy(new File(debug,"alert-toggle-failed.xml"));
                }
                assertTrue("Alert option did not toggle: "+first+" original="+original+" "+last,changed);
                click(device,"BATAL");
                click(device,"PILIH JENIS ALERT");
                option=waitForText(device,first,10000L);
                assertTrue("Canceled alert change leaked into active settings",option!=null&&option.isChecked()==original);
                click(device,"BATAL");
                android.util.Log.i("SettingsUiAudit","Alert type cancel rollback verified");
        }

    }

    @Test public void localHistoryPickerOpensAndCancels() throws Exception {
        UiDevice device=device();
        try(CandidateHistoryUiIsolation isolation=new CandidateHistoryUiIsolation(device)){
            launchApp(device,false);
            openNotificationPage(device);
            BySelector button=By.desc("LOCAL_HISTORY_IMPORT");
            findSettingsControl(device,button,"LOCAL_HISTORY_IMPORT");
            File debug=new File(outputDirectory(),"debug");
            assertTrue(debug.isDirectory()||debug.mkdirs());
            assertTrue(device.takeScreenshot(new File(debug,"local-history-import-button.png")));
            tapFreshSettingsControl(device,button,"LOCAL_HISTORY_IMPORT");
            try {
                long deadline=android.os.SystemClock.elapsedRealtime()+15000L;
                String foreground="";
                do {
                    foreground=device.getCurrentPackageName();
                    if(foreground!=null && foreground.toLowerCase(java.util.Locale.ROOT).contains("documentsui")) break;
                    android.os.SystemClock.sleep(200);
                } while(android.os.SystemClock.elapsedRealtime()<deadline);
                assertTrue("System document picker not opened: "+foreground,
                        foreground!=null && foreground.toLowerCase(java.util.Locale.ROOT).contains("documentsui"));
                assertTrue(device.takeScreenshot(new File(debug,"local-history-document-picker.png")));
                device.dumpWindowHierarchy(new File(debug,"local-history-document-picker.xml"));
            } finally {
                if(!PACKAGE.equals(device.getCurrentPackageName())) device.pressBack();
            }
            assertTrue("Picker cancellation did not return to app",device.wait(Until.hasObject(By.pkg(PACKAGE)),15000L));
            assertTrue("Canceled picker opened timeframe dialog",!device.hasObject(By.text("Pilih timeframe file histori kandidat")));
            findSettingsControl(device,button,"LOCAL_HISTORY_IMPORT");
            android.util.Log.i("LocalHistoryUi","LOCAL_HISTORY_PICKER_CANCEL_VERIFIED");
        }
        android.util.Log.i("LocalHistoryUi","CANDIDATE_HISTORY_UI_ISOLATION_RESTORED localHistoryPickerOpensAndCancels");
    }

    @Test public void localHistoryExportPickerCanCancel() throws Exception {
        UiDevice device=device();
        try(CandidateHistoryUiIsolation isolation=new CandidateHistoryUiIsolation(device)){
            launchApp(device,true);
            openNotificationPage(device);
            BySelector button=By.desc("LOCAL_HISTORY_EXPORT_TSV");
            findSettingsControl(device,button,"LOCAL_HISTORY_EXPORT_TSV");
            tapFreshSettingsControl(device,button,"LOCAL_HISTORY_EXPORT_TSV");
            try {
                long deadline=android.os.SystemClock.elapsedRealtime()+15000L;
                String foreground="";
                do {
                    foreground=device.getCurrentPackageName();
                    if(foreground!=null && foreground.toLowerCase(java.util.Locale.ROOT).contains("documentsui"))break;
                    android.os.SystemClock.sleep(200);
                }while(android.os.SystemClock.elapsedRealtime()<deadline);
                assertTrue("Create document picker not opened: "+foreground,foreground!=null && foreground.toLowerCase(java.util.Locale.ROOT).contains("documentsui"));
                File debug=new File(outputDirectory(),"debug");
                assertTrue(debug.isDirectory()||debug.mkdirs());
                assertTrue(device.takeScreenshot(new File(debug,"local-history-export-picker.png")));
            }finally{
                if(!PACKAGE.equals(device.getCurrentPackageName()))device.pressBack();
            }
            assertTrue("Export cancellation did not return to app",device.wait(Until.hasObject(By.pkg(PACKAGE)),15000L));
            findSettingsControl(device,button,"LOCAL_HISTORY_EXPORT_TSV");
        }
        android.util.Log.i("LocalHistoryUi","CANDIDATE_HISTORY_UI_ISOLATION_RESTORED localHistoryExportPickerCanCancel");
    }

    @Test public void localHistoryQualityExportPickerCanCancel() throws Exception {
        UiDevice device=device();
        try(CandidateHistoryUiIsolation isolation=new CandidateHistoryUiIsolation(device)){
            launchApp(device,true);
            openNotificationPage(device);
            BySelector button=By.desc("LOCAL_HISTORY_QUALITY_TSV");
            findSettingsControl(device,button,"LOCAL_HISTORY_QUALITY_TSV");
            tapFreshSettingsControl(device,button,"LOCAL_HISTORY_QUALITY_TSV");
            try {
                long deadline=android.os.SystemClock.elapsedRealtime()+15000L;
                String foreground="";
                do {
                    foreground=device.getCurrentPackageName();
                    if(foreground!=null && foreground.toLowerCase(java.util.Locale.ROOT).contains("documentsui"))break;
                    android.os.SystemClock.sleep(200);
                }while(android.os.SystemClock.elapsedRealtime()<deadline);
                assertTrue("Create document picker not opened: "+foreground,foreground!=null && foreground.toLowerCase(java.util.Locale.ROOT).contains("documentsui"));
                File debug=new File(outputDirectory(),"debug");
                assertTrue(debug.isDirectory()||debug.mkdirs());
                assertTrue(device.takeScreenshot(new File(debug,"local-history-quality-export-picker.png")));
            }finally{
                if(!PACKAGE.equals(device.getCurrentPackageName()))device.pressBack();
            }
            assertTrue("Quality export cancellation did not return to app",device.wait(Until.hasObject(By.pkg(PACKAGE)),15000L));
            findSettingsControl(device,button,"LOCAL_HISTORY_QUALITY_TSV");
        }
        android.util.Log.i("LocalHistoryUi","CANDIDATE_HISTORY_UI_ISOLATION_RESTORED localHistoryQualityExportPickerCanCancel");
    }

    @Test public void localHistoryCoverageDialogListsAllTimeframes() throws Exception {
        UiDevice device=device();
        try(CandidateHistoryUiIsolation isolation=new CandidateHistoryUiIsolation(device)){
            launchApp(device,true);
            openNotificationPage(device);
            BySelector button=By.desc("LOCAL_HISTORY_COVERAGE");
            findSettingsControl(device,button,"LOCAL_HISTORY_COVERAGE");
            File debug=new File(outputDirectory(),"debug");
            assertTrue(debug.isDirectory()||debug.mkdirs());
            assertTrue(device.takeScreenshot(new File(debug,"local-history-coverage-button.png")));
            tapFreshSettingsControl(device,button,"LOCAL_HISTORY_COVERAGE");
            BySelector title=By.text("Kapasitas histori kandidat");
            try {
                assertTrue("Coverage dialog missing",device.wait(Until.hasObject(title),20000L));
                UiObject2 report=device.wait(Until.findObject(By.textContains("KANDIDAT LOKAL")),15000L);
                assertNotNull("Coverage report missing",report);
                String value=report.getText();
                assertNotNull(value);
                assertTrue("Candidate must not claim LIVE",value.contains("bukan data LIVE"));
                for(String tf:new String[]{"M1","M2","M3","M5","M15","M30","H1","H4","H8","H12","D1","W1"})
                    assertTrue("Missing coverage row "+tf,java.util.regex.Pattern.compile("(?m)^"+tf+": \\d+ candle; kurang \\d+$").matcher(value).find());
                assertTrue("Missing capped total",value.matches("(?s).*Kapasitas kandidat: \\d+/3600.*"));
                assertTrue(device.takeScreenshot(new File(debug,"local-history-coverage-dialog.png")));
                device.dumpWindowHierarchy(new File(debug,"local-history-coverage-dialog.xml"));
            } finally {
                if(device.hasObject(title))device.pressBack();
            }
            assertTrue("Coverage dialog did not dismiss",device.wait(Until.gone(title),10000L));
            android.util.Log.i("LocalHistoryUi","LOCAL_HISTORY_COVERAGE_DIALOG_VERIFIED");
        }
        android.util.Log.i("LocalHistoryUi","CANDIDATE_HISTORY_UI_ISOLATION_RESTORED localHistoryCoverageDialogListsAllTimeframes");
    }

    // Input injection reports dispatch, not completion of Android's onClick.
    // Require the same control's updated visible text AND persisted value without
    // issuing another tap, so a real missed touch cannot be silently retried.
    private static void awaitCategoryNotificationState(UiDevice device,android.content.SharedPreferences p,
            String key,String id,String label,boolean expected){
        String text=label+": "+(expected?"ON":"OFF");
        BySelector exact=By.pkg(PACKAGE).desc(id).text(text);
        long started=android.os.SystemClock.elapsedRealtime();
        long deadline=started+10000L;
        boolean visible=false;
        do{
            visible=device.hasObject(exact);
            if(visible&&p.getBoolean(key,true)==expected){
                android.util.Log.i("SettingsUiAudit","CATEGORY_POST_TOUCH_VERIFIED "+id+" expected="+expected
                        +" elapsed_ms="+(android.os.SystemClock.elapsedRealtime()-started));
                return;
            }
            android.os.SystemClock.sleep(100L);
        }while(android.os.SystemClock.elapsedRealtime()<deadline);
        captureSettingsFailure(device,"category_post_touch_"+id+"_"+expected);
        assertTrue("Category toggle changed label: "+id+" expected="+text,visible);
        assertEquals("Category toggle changed preference: "+id,expected,p.getBoolean(key,true));
    }

    private static void auditNotificationCategorySwitches(UiDevice device,android.content.SharedPreferences p) throws Exception {
        String price=com.xauusdpro99.notification.NotificationSettings.PRICE_MONITOR_NOTIFICATIONS;
        String prediction=com.xauusdpro99.notification.NotificationSettings.PREDICTION_NOTIFICATIONS;
        String[] keys={price,prediction};
        String[] labels={"NOTIF PEMANTAUAN HARGA","NOTIF PREDIKSI"};
        String[] ids={"PRICE_MONITOR_NOTIFICATIONS_SWITCH","PREDICTION_NOTIFICATIONS_SWITCH"};
        boolean[] before={p.getBoolean(price,true),p.getBoolean(prediction,true)};
        boolean[] had={p.contains(price),p.contains(prediction)};
        boolean voice=p.getBoolean("voice_enabled",true),popup=p.getBoolean("notifications_enabled",true);
        boolean popupPrice=com.xauusdpro99.notification.NotificationSettings.priceMonitorPopupEnabled(p);
        boolean m1=com.xauusdpro99.notification.NotificationSettings.m1VoicePreferenceEnabled(p);
        boolean path=com.xauusdpro99.notification.NotificationSettings.pathVoicePreferenceEnabled(p);
        boolean zone=com.xauusdpro99.notification.NotificationSettings.zonePresenceVoiceEnabled(p);
        try {
            for(int i=0;i<keys.length;i++){
                BySelector selector=By.desc(ids[i]);
                assertEquals(labels[i]+": "+(before[i]?"ON":"OFF"),findSettingsControl(device,selector,ids[i]).getText());
                tapFreshSettingsControl(device,selector,ids[i]);
                awaitCategoryNotificationState(device,p,keys[i],ids[i],labels[i],!before[i]);
                assertEquals(before[1-i],p.getBoolean(keys[1-i],true));
                assertEquals(popup&&p.getBoolean(price,true)&&popupPrice,com.xauusdpro99.notification.NotificationSettings.marketPopupEnabled(p,false));
                assertEquals(popup,com.xauusdpro99.notification.NotificationSettings.marketPopupEnabled(p,true));
                assertEquals(voice&&p.getBoolean(price,true),com.xauusdpro99.notification.NotificationSettings.marketVoiceEnabled(p,false));
                assertEquals(voice,com.xauusdpro99.notification.NotificationSettings.marketVoiceEnabled(p,true));
                assertEquals(p.getBoolean(prediction,true)&&m1,com.xauusdpro99.notification.NotificationSettings.m1VoiceEnabled(p));
                assertEquals(p.getBoolean(prediction,true)&&path,com.xauusdpro99.notification.NotificationSettings.pathVoiceEnabled(p));
                assertEquals(zone,com.xauusdpro99.notification.NotificationSettings.zonePresenceVoiceEnabled(p));
                tapFreshSettingsControl(device,selector,ids[i]);
                awaitCategoryNotificationState(device,p,keys[i],ids[i],labels[i],before[i]);
            }
            assertEquals(voice,p.getBoolean("voice_enabled",true));
            assertEquals(popup,p.getBoolean("notifications_enabled",true));
            assertEquals(popupPrice,com.xauusdpro99.notification.NotificationSettings.priceMonitorPopupEnabled(p));
            assertEquals(m1,com.xauusdpro99.notification.NotificationSettings.m1VoicePreferenceEnabled(p));
            assertEquals(path,com.xauusdpro99.notification.NotificationSettings.pathVoicePreferenceEnabled(p));
            assertEquals(zone,com.xauusdpro99.notification.NotificationSettings.zonePresenceVoiceEnabled(p));
            android.util.Log.i("SettingsUiAudit","INDEPENDENT_PRICE_PREDICTION_NOTIFICATION_CATEGORY_SWITCHES_VERIFIED");
        }finally{
            android.content.SharedPreferences.Editor restore=p.edit();
            for(int i=0;i<keys.length;i++)if(had[i])restore.putBoolean(keys[i],before[i]);else restore.remove(keys[i]);
            assertTrue(restore.commit());
        }
    }

    private static void auditMasterAndCategorySwitches(UiDevice device) throws Exception {
        android.content.SharedPreferences notificationPrefs=InstrumentationRegistry.getInstrumentation().getTargetContext().getSharedPreferences("notification_settings",Context.MODE_PRIVATE);
        boolean initial=notificationPrefs.getBoolean("notifications_enabled",true);
        String original="NOTIFIKASI: "+(initial?"AKTIF":"NONAKTIF");
        String changed="NOTIFIKASI: "+(initial?"NONAKTIF":"AKTIF");
        try{
            tapFreshSettingsControl(device,By.pkg(PACKAGE).text(original),original);
            assertTrue("Notification toggle label",device.wait(Until.hasObject(By.text(changed)),10000L));
            assertTrue("Notification toggle preference",notificationPrefs.getBoolean("notifications_enabled",true)!=initial);
        }finally{
            if(notificationPrefs.getBoolean("notifications_enabled",true)!=initial)
                tapFreshSettingsControl(device,By.pkg(PACKAGE).text(changed),changed);
        }
        assertTrue("Notification toggle restore label",device.wait(Until.hasObject(By.text(original)),10000L));
        assertTrue("Notification toggle restore preference",notificationPrefs.getBoolean("notifications_enabled",true)==initial);
        android.util.Log.i("SettingsUiAudit","NOTIFICATION_MASTER_TOGGLE_RESTORE_VERIFIED");
        auditNotificationCategorySwitches(device,notificationPrefs);
    }

    private static void auditCooldownSection(UiDevice device) throws Exception {
        android.util.Log.i("SettingsUiAudit","BEGIN auditCooldownSettings");
        auditCooldownSettings(device);
    }

    private static void auditHistoryVoiceChoicesSection(UiDevice device) throws Exception {
        android.util.Log.i("SettingsUiAudit","BEGIN auditNotificationHistory");
        auditNotificationHistory(device);
        android.util.Log.i("SettingsUiAudit","BEGIN auditVoiceChoices");
        auditVoiceChoices(device);
    }

    private static void auditSessionCancelSection(UiDevice device) throws Exception {
        android.util.Log.i("SettingsUiAudit","BEGIN auditSessionSettingsCancel");
        auditSessionSettingsCancel(device);
    }

    private static void auditRecoveryVoiceHistorySection(UiDevice device) throws Exception {
        android.util.Log.i("SettingsUiAudit","BEGIN auditBatterySettings");
        auditBatterySettings(device);
        android.util.Log.i("SettingsUiAudit","BEGIN auditMonitoringLog");
        auditMonitoringLog(device);
        android.util.Log.i("SettingsUiAudit","BEGIN auditDialog");
        auditDialog(device,"RIWAYAT SUARA","Riwayat Suara (50 terakhir)","TUTUP");
    }

    @Test public void landscapeNotificationSettingsAudit() throws Exception {
        UiDevice device=device();
        // Isolate only the emulator heads-up overlay; restore it on exit.
        try(HeadsUpIsolation isolation=new HeadsUpIsolation(device)){
            launchApp(device,false);
            openNotificationPage(device);
            auditMasterAndCategorySwitches(device);
            auditCooldownSection(device);
            auditHistoryVoiceChoicesSection(device);
            auditSessionCancelSection(device);
            auditRecoveryVoiceHistorySection(device);
        }
        android.util.Log.i("SettingsUiAudit","LANDSCAPE_SETTINGS_OVERLAY_ISOLATION_RESTORED");
    }

    @Test public void landscapeNotificationMasterCategoryAudit() throws Exception {
        UiDevice device=device();
        // Isolate only the emulator heads-up overlay; restore it on exit.
        try(HeadsUpIsolation isolation=new HeadsUpIsolation(device)){
            launchApp(device,false);
            openNotificationPage(device);
            auditMasterAndCategorySwitches(device);
        }
        android.util.Log.i("SettingsUiAudit","LANDSCAPE_SETTINGS_OVERLAY_ISOLATION_RESTORED");
    }

    @Test public void landscapeNotificationCooldownAudit() throws Exception {
        UiDevice device=device();
        // Isolate only the emulator heads-up overlay; restore it on exit.
        try(HeadsUpIsolation isolation=new HeadsUpIsolation(device)){
            launchApp(device,false);
            openNotificationPage(device);
            auditCooldownSection(device);
        }
        android.util.Log.i("SettingsUiAudit","LANDSCAPE_SETTINGS_OVERLAY_ISOLATION_RESTORED");
    }

    @Test public void landscapeNotificationHistoryVoiceChoicesAudit() throws Exception {
        UiDevice device=device();
        // Isolate only the emulator heads-up overlay; restore it on exit.
        try(HeadsUpIsolation isolation=new HeadsUpIsolation(device)){
            launchApp(device,false);
            openNotificationPage(device);
            auditHistoryVoiceChoicesSection(device);
        }
        android.util.Log.i("SettingsUiAudit","LANDSCAPE_SETTINGS_OVERLAY_ISOLATION_RESTORED");
    }

    @Test public void landscapeNotificationSessionCancelAudit() throws Exception {
        UiDevice device=device();
        // Isolate only the emulator heads-up overlay; restore it on exit.
        try(HeadsUpIsolation isolation=new HeadsUpIsolation(device)){
            launchApp(device,false);
            openNotificationPage(device);
            auditSessionCancelSection(device);
        }
        android.util.Log.i("SettingsUiAudit","LANDSCAPE_SETTINGS_OVERLAY_ISOLATION_RESTORED");
    }

    @Test public void landscapeNotificationRecoveryVoiceHistoryAudit() throws Exception {
        UiDevice device=device();
        // Isolate only the emulator heads-up overlay; restore it on exit.
        try(HeadsUpIsolation isolation=new HeadsUpIsolation(device)){
            launchApp(device,false);
            openNotificationPage(device);
            auditRecoveryVoiceHistorySection(device);
        }
        android.util.Log.i("SettingsUiAudit","LANDSCAPE_SETTINGS_OVERLAY_ISOLATION_RESTORED");
    }

    @Test
    public void allSixPagesRenderInCompactLandscape() throws Exception {
        UiDevice device=device();
        File output=outputDirectory();
        android.util.Log.i("ChartUiTest","COMPACT_NAVIGATION_BEGIN");
        verifyCompactSixPageNavigation(device,output,PAGES,true);
        android.util.Log.i("ChartUiTest","COMPACT_NAVIGATION_VERIFIED");
    }

    @Test
    public void compactChartAndAnalysisPages() throws Exception {
        verifyCompactSixPageNavigation(device(),outputDirectory(),java.util.Arrays.copyOfRange(PAGES,0,3),true);
        android.util.Log.i("ChartUiTest","COMPACT_CHART_ANALYSIS_PAGES_VERIFIED");
    }

    @Test
    public void compactSignalNewsNotificationPages() throws Exception {
        verifyCompactSixPageNavigation(device(),outputDirectory(),java.util.Arrays.copyOfRange(PAGES,3,6),false);
        android.util.Log.i("ChartUiTest","COMPACT_SIGNAL_NEWS_NOTIFICATION_PAGES_VERIFIED");
    }

    @Test
    public void liveMarketAndBackgroundMonitoringRemainActiveAfterLeavingApp() throws Exception {
        UiDevice device = device();
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        // Keep the complete integration test in the same landscape-only CI orientation.
        launchApp(device, false);

        // Exercise both orientations within the same running task.
        awaitOrientation(device, true);
        assertTrue("Portrait rotation did not complete", device.wait(Until.hasObject(By.text("LIVE CHART")), 30000L));
        assertTrue("Portrait dimensions incorrect", device.getDisplayHeight() > device.getDisplayWidth());
        awaitOrientation(device, false);
        assertTrue("Landscape rotation did not complete", device.wait(Until.hasObject(By.text("LIVE CHART")), 30000L));
        assertTrue("Landscape dimensions incorrect", device.getDisplayWidth() > device.getDisplayHeight());

        // Start the real production foreground service; no fake feed or disabled feature flags.
        MarketMonitoringService.start(context);
        Context app = context.getApplicationContext();
        long deadline = System.currentTimeMillis() + 45_000L;
        boolean running = false;
        String connection = "";
        while (System.currentTimeMillis() < deadline) {
            android.content.SharedPreferences runtime =
                app.getSharedPreferences("monitoring_runtime", Context.MODE_PRIVATE);
            running = runtime.getBoolean("service_running", false);
            connection = runtime.getString("connection_status", "");
            if (running && !connection.isEmpty()) break;
            Thread.sleep(500);
        }

        assertTrue("Foreground Background Monitoring service did not report RUNNING",
            app.getSharedPreferences("monitoring_runtime", Context.MODE_PRIVATE)
                .getBoolean("service_running", false));
        assertTrue("SignalR connection lifecycle did not publish a status (LIVE/STALE/RECONNECTING/ERROR)",
            !connection.isEmpty());

        // Verify the foreground service survives moving the UI task to the background.
        device.pressHome();
        Thread.sleep(3_000L);
        assertTrue("Background Monitoring stopped after leaving the app",
            app.getSharedPreferences("monitoring_runtime", Context.MODE_PRIVATE)
                .getBoolean("service_running", false));
        assertTrue("SignalR status was lost while the app was backgrounded",
            !app.getSharedPreferences("monitoring_runtime", Context.MODE_PRIVATE)
                .getString("connection_status", "").isEmpty());
    }

    @Test
    public void disableMonitoringBeforeReboot() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences settings=context.getSharedPreferences("monitoring_settings",Context.MODE_PRIVATE);
        android.content.SharedPreferences runtime=context.getSharedPreferences("monitoring_runtime",Context.MODE_PRIVATE);
        assertTrue(settings.edit().putBoolean("background_monitor_enabled",false).commit());
        MarketMonitoringService.stop(context);
        // Orchestrator may kill the old process without onDestroy; the persisted
        // runtime flag is not authoritative evidence of an Android service.
        android.app.ActivityManager manager=(android.app.ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
        assertNotNull(manager);
        long deadline=android.os.SystemClock.elapsedRealtime()+15000;
        boolean active=true;
        do {
            active=false;
            for(android.app.ActivityManager.RunningServiceInfo info:manager.getRunningServices(Integer.MAX_VALUE)){
                if(MarketMonitoringService.class.getName().equals(info.service.getClassName())){active=true;break;}
            }
            if(!active)break;
            Thread.sleep(250);
        }while(android.os.SystemClock.elapsedRealtime()<deadline);
        android.util.Log.i("RebootAudit","DISABLE_BEFORE_BOOT actualService="+active+" persistedRunning="+runtime.getBoolean("service_running",false));
        assertTrue("Android service did not stop",!active);
        assertTrue("Disabled preference not persisted",!settings.getBoolean("background_monitor_enabled",true));
        device().pressHome();
    }

    @Test
    public void postRebootFreshLiveRecovery() throws Exception {
        UiDevice device=device();
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences runtime=context.getSharedPreferences("monitoring_runtime",Context.MODE_PRIVATE);
        android.content.SharedPreferences settings=context.getSharedPreferences("monitoring_settings",Context.MODE_PRIVATE);
        assertTrue("Boot receiver evidence missing",runtime.getString("boot_status","").contains("DEVICE RESTARTED"));
        assertTrue("Cannot establish monitoring ownership",settings.edit().putBoolean("background_monitor_enabled",true).commit());
        long baseline=System.currentTimeMillis();
        launchApp(device,false);
        MarketMonitoringService.start(context);
        device.pressHome();
        long deadline=android.os.SystemClock.elapsedRealtime()+120000L;
        boolean ready=false;
        while(android.os.SystemClock.elapsedRealtime()<deadline){
            long now=System.currentTimeMillis();
            long tick=Long.parseLong(runtime.getString("last_tick_at","0"));
            long heartbeat=runtime.getLong("service_heartbeat_at",0);
            long started=runtime.getLong("service_started_at",0);
            ready=settings.getBoolean("background_monitor_enabled",false)&&runtime.getBoolean("service_running",false)&&
                started>=baseline&&started<=now&&heartbeat>=started&&heartbeat<=now&&
                "LIVE".equals(runtime.getString("connection_status",""))&&tick>=started&&tick<=now&&now-tick<=15000L;
            if(ready)break;
            Thread.sleep(500);
        }
        android.util.Log.i("RebootAudit","POSTBOOT_BASELINE baseline="+baseline+" start="+runtime.getLong("service_started_at",0)+" heartbeat="+runtime.getLong("service_heartbeat_at",0)+" tick="+runtime.getString("last_tick_at","0")+" status="+runtime.getString("connection_status",""));
        assertTrue("Fresh post-reboot service heartbeat and live tick unavailable",ready);
        android.util.Log.i("RebootAudit","POSTBOOT_FRESH_LIVE_VERIFIED");
    }

    @Test
    public void forcedDozeMonitoringRecovery() throws Exception {
        UiDevice device=device();
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences settings=context.getSharedPreferences("monitoring_settings",Context.MODE_PRIVATE);
        android.util.Log.i("DozeAudit","DOZE_INITIAL_OWNERSHIP enabled="+settings.getBoolean("background_monitor_enabled",false));
        assertTrue("Cannot persist monitoring ownership",settings.edit().putBoolean("background_monitor_enabled",true).commit());
        launchApp(device,false);
        MarketMonitoringService.start(context);
        android.content.SharedPreferences runtime=context.getSharedPreferences("monitoring_runtime",Context.MODE_PRIVATE);
        android.os.PowerManager power=(android.os.PowerManager)context.getSystemService(Context.POWER_SERVICE);
        assertTrue("PowerManager unavailable",power!=null);
        device.pressHome();
        long baseline=System.currentTimeMillis();
        long deadline=android.os.SystemClock.elapsedRealtime()+120000L;
        while(android.os.SystemClock.elapsedRealtime()<deadline &&
            (!runtime.getBoolean("service_running",false)||runtime.getLong("service_heartbeat_at",0)<baseline||
             !"LIVE".equals(runtime.getString("connection_status",""))||
             Long.parseLong(runtime.getString("last_tick_at","0"))<baseline)) Thread.sleep(500);
        android.util.Log.i("DozeAudit","DOZE_BASELINE enabled="+settings.getBoolean("background_monitor_enabled",false)+" running="+runtime.getBoolean("service_running",false)+" heartbeat="+runtime.getLong("service_heartbeat_at",0)+" tick="+runtime.getString("last_tick_at","0")+" connection="+runtime.getString("connection_status","")+" baseline="+baseline);
        assertTrue("Fresh live baseline unavailable",settings.getBoolean("background_monitor_enabled",false)&&runtime.getBoolean("service_running",false)&&
            runtime.getLong("service_heartbeat_at",0)>=baseline&&"LIVE".equals(runtime.getString("connection_status",""))&&
            Long.parseLong(runtime.getString("last_tick_at","0"))>=baseline&&
            System.currentTimeMillis()-Long.parseLong(runtime.getString("last_tick_at","0"))<=15000L);
        long started=runtime.getLong("service_started_at",0);
        assertTrue("Service identity missing",started>0);
        assertTrue("Unexpected initial idle state",!power.isDeviceIdleMode());
        try {
            device.executeShellCommand("dumpsys battery unplug");
            String forced=device.executeShellCommand("dumpsys deviceidle force-idle");
            android.util.Log.i("DozeAudit","Force result: "+forced);
            deadline=android.os.SystemClock.elapsedRealtime()+15000L;
            while(!power.isDeviceIdleMode()&&android.os.SystemClock.elapsedRealtime()<deadline) Thread.sleep(250);
            assertTrue("Android did not enter deep Doze",power.isDeviceIdleMode());
            android.util.Log.i("DozeAudit","DOZE_ENTERED start="+started+" exempt="+power.isIgnoringBatteryOptimizations(context.getPackageName()));
            long idleStart=android.os.SystemClock.elapsedRealtime();
            for(int sample=1;sample<=10;sample++){
                Thread.sleep(30000L);
                assertTrue("Deep Doze ended at sample "+sample,power.isDeviceIdleMode());
                android.util.Log.i("DozeAudit","DOZE_LONG_SAMPLE "+sample+" elapsed="+(android.os.SystemClock.elapsedRealtime()-idleStart)+" heartbeat="+runtime.getLong("service_heartbeat_at",0)+" connection="+runtime.getString("connection_status",""));
            }
            assertTrue("Idle duration below five minutes",android.os.SystemClock.elapsedRealtime()-idleStart>=300000L);
            android.util.Log.i("DozeAudit","DOZE_OBSERVED heartbeat="+runtime.getLong("service_heartbeat_at",0)+" connection="+runtime.getString("connection_status",""));
        } finally {
            try {device.executeShellCommand("dumpsys deviceidle unforce");}
            finally {device.executeShellCommand("dumpsys battery reset");}
        }
        long resumed=System.currentTimeMillis();
        deadline=android.os.SystemClock.elapsedRealtime()+120000L;
        while(android.os.SystemClock.elapsedRealtime()<deadline &&
            (power.isDeviceIdleMode()||!runtime.getBoolean("service_running",false)||
             runtime.getLong("service_heartbeat_at",0)<resumed||
             !"LIVE".equals(runtime.getString("connection_status",""))||
             Long.parseLong(runtime.getString("last_tick_at","0"))<resumed)) Thread.sleep(500);
        assertTrue("Doze exit not verified",!power.isDeviceIdleMode());
        assertTrue("No fresh heartbeat after Doze",runtime.getBoolean("service_running",false)&&runtime.getLong("service_heartbeat_at",0)>=resumed);
        long tick=Long.parseLong(runtime.getString("last_tick_at","0"));
        android.util.Log.i("DozeAudit","DOZE_EXIT_STATE idle="+power.isDeviceIdleMode()+" running="+runtime.getBoolean("service_running",false)+" startBefore="+started+" startAfter="+runtime.getLong("service_started_at",0)+" resumed="+resumed+" heartbeat="+runtime.getLong("service_heartbeat_at",0)+" tick="+tick+" tickAgeMs="+(System.currentTimeMillis()-tick)+" connection="+runtime.getString("connection_status",""));
        assertTrue("No fresh live tick after Doze","LIVE".equals(runtime.getString("connection_status",""))&&tick>=resumed&&System.currentTimeMillis()-tick<=15000L);
        android.util.Log.i("DozeAudit","DOZE_RECOVERY_VERIFIED startBefore="+started+" startAfter="+runtime.getLong("service_started_at",0)+" tick="+tick);
    }

    @Test
    public void foregroundDispatchRejectsStaleAndExpiredQuotes() throws Exception {
        // Detached activity, no lifecycle or feed; exercise actual early dispatch guard.
        java.util.concurrent.atomic.AtomicReference<Throwable> failure=new java.util.concurrent.atomic.AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            try {
                MainActivity activity=new MainActivity();
                java.lang.reflect.Field tick=MainActivity.class.getDeclaredField("latestTick");
                java.lang.reflect.Field at=MainActivity.class.getDeclaredField("latestQuoteReceivedAtMs");
                java.lang.reflect.Field status=MainActivity.class.getDeclaredField("connectionStatus");
                tick.setAccessible(true);at.setAccessible(true);status.setAccessible(true);
                java.lang.reflect.Field observation=MainActivity.class.getDeclaredField("quoteObservation");
                observation.setAccessible(true);
                java.lang.reflect.Constructor<?> observationConstructor=observation.getType().getDeclaredConstructor(
                        com.xauusdpro99.data.connection.BiquoteTick.class,long.class,Long.class);
                observationConstructor.setAccessible(true);
                java.lang.reflect.Method fresh=MainActivity.class.getDeclaredMethod("voiceMarketFresh");
                fresh.setAccessible(true);
                java.lang.reflect.Method deliver=MainActivity.class.getDeclaredMethod("deliverAlert",com.xauusdpro99.data.alert.MarketAlertEngine.Alert.class,boolean.class,long.class);
                deliver.setAccessible(true);
                com.xauusdpro99.data.connection.BiquoteTick fixture=new com.xauusdpro99.data.connection.BiquoteTick();
                fixture.symbol="XAUUSD";fixture.mid=2000.0;fixture.bid=1999.9;fixture.ask=2000.1;fixture.stale=false;fixture.marketState="open";fixture.quoteAgeSeconds=0.0;
                tick.set(activity,fixture);
                at.setLong(activity,System.currentTimeMillis());
                observation.set(activity,observationConstructor.newInstance(fixture,at.getLong(activity),null));
                status.set(activity,com.xauusdpro99.data.connection.BiquoteConnectionEngine.Status.LIVE);
                assertTrue("Fixture must pass freshness",(Boolean)fresh.invoke(activity));
                // Null alert is deliberate: any fall-through past the guard fails immediately.
                deliver.invoke(activity,null,false,android.os.SystemClock.elapsedRealtimeNanos());
                status.set(activity,com.xauusdpro99.data.connection.BiquoteConnectionEngine.Status.STALE);
                assertTrue("STALE status must fail freshness",!(Boolean)fresh.invoke(activity));
                deliver.invoke(activity,null,true,android.os.SystemClock.elapsedRealtimeNanos());
                status.set(activity,com.xauusdpro99.data.connection.BiquoteConnectionEngine.Status.LIVE);
                at.setLong(activity,System.currentTimeMillis()-16000L);
                observation.set(activity,observationConstructor.newInstance(fixture,at.getLong(activity),null));
                assertTrue("Expired tick must fail freshness",!(Boolean)fresh.invoke(activity));
                deliver.invoke(activity,null,true,android.os.SystemClock.elapsedRealtimeNanos());
                at.setLong(activity,System.currentTimeMillis()+60000L);
                observation.set(activity,observationConstructor.newInstance(fixture,at.getLong(activity),null));
                assertTrue("Future receipt must fail freshness",!(Boolean)fresh.invoke(activity));
                deliver.invoke(activity,null,true,android.os.SystemClock.elapsedRealtimeNanos());
            } catch(Throwable t){failure.set(t);}
        });
        if(failure.get()!=null)throw new AssertionError("Foreground dispatch guard failed",failure.get());
    }

    @Test
    public void institutionalDispatchRejectsExpiredAndOldEpoch() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        // Isolated service; no synthetic quotes are published to the market feed.
        MarketMonitoringService service=new MarketMonitoringService();
        java.lang.reflect.Method attach=android.content.ContextWrapper.class.getDeclaredMethod("attachBaseContext",Context.class);
        attach.setAccessible(true);attach.invoke(service,context);
        java.lang.reflect.Method epoch=MarketMonitoringService.class.getDeclaredMethod("currentMarketEpoch");
        epoch.setAccessible(true);
        java.lang.reflect.Method deliver=MarketMonitoringService.class.getDeclaredMethod("deliverInstitutionalActivity",com.xauusdpro99.data.candle.CandleEngine.Snapshot.class,boolean.class,long.class,long.class);
        deliver.setAccessible(true);
        java.lang.reflect.Field tick=MarketMonitoringService.class.getDeclaredField("latestTick");
        java.lang.reflect.Field at=MarketMonitoringService.class.getDeclaredField("latestTickAt");
        java.lang.reflect.Field connection=MarketMonitoringService.class.getDeclaredField("connection");
        tick.setAccessible(true);at.setAccessible(true);connection.setAccessible(true);
        android.content.SharedPreferences runtime=context.getSharedPreferences("monitoring_runtime",Context.MODE_PRIVATE);
        String previous=runtime.getString("institutional_activity_status",null);
        long old=(Long)epoch.invoke(service);
        service.onStatus(com.xauusdpro99.data.connection.BiquoteConnectionEngine.Status.RECONNECTING,"isolated institutional epoch test");
        long current=(Long)epoch.invoke(service);
        assertTrue(current>old);
        com.xauusdpro99.data.connection.BiquoteTick fixture=new com.xauusdpro99.data.connection.BiquoteTick();
        fixture.symbol="XAUUSD";fixture.mid=2000.0;fixture.bid=1999.9;fixture.ask=2000.1;fixture.stale=false;fixture.marketState="open";fixture.quoteAgeSeconds=0.0;
        tick.set(service,fixture);
        connection.set(service,com.xauusdpro99.data.connection.BiquoteConnectionEngine.Status.LIVE);
        try {
            at.setLong(service,System.currentTimeMillis());
            runtime.edit().putString("institutional_activity_status","TEST_PENDING").commit();
            deliver.invoke(service,null,true,System.currentTimeMillis(),old);
            org.junit.Assert.assertEquals("Old epoch must fail before analysis","STALE",runtime.getString("institutional_activity_status",""));
            at.setLong(service,System.currentTimeMillis()-16000L);
            runtime.edit().putString("institutional_activity_status","TEST_PENDING").commit();
            deliver.invoke(service,null,true,System.currentTimeMillis(),current);
            org.junit.Assert.assertEquals("Expired quote must fail before analysis","STALE",runtime.getString("institutional_activity_status",""));
            at.setLong(service,System.currentTimeMillis());
            runtime.edit().putString("institutional_activity_status","TEST_PENDING").commit();
            deliver.invoke(service,null,false,System.currentTimeMillis(),current);
            org.junit.Assert.assertEquals("Stale analysis must fail even with fresh quote","STALE",runtime.getString("institutional_activity_status",""));
        } finally {
            android.content.SharedPreferences.Editor editor=runtime.edit();
            if(previous==null)editor.remove("institutional_activity_status");else editor.putString("institutional_activity_status",previous);
            editor.commit();
        }
    }

    @Test
    public void recoveredConnectionRejectsOldPublicationEpoch() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        MarketMonitoringService service=new MarketMonitoringService();
        java.lang.reflect.Method attach=android.content.ContextWrapper.class.getDeclaredMethod("attachBaseContext",Context.class);
        attach.setAccessible(true);attach.invoke(service,context);
        java.lang.reflect.Method epoch=MarketMonitoringService.class.getDeclaredMethod("currentMarketEpoch");
        epoch.setAccessible(true);
        java.lang.reflect.Method fresh=MarketMonitoringService.class.getDeclaredMethod("voiceMarketFresh");
        fresh.setAccessible(true);
        java.lang.reflect.Method deliver=MarketMonitoringService.class.getDeclaredMethod("deliverMarketEvents",java.util.List.class,boolean.class,long.class,long.class,com.xauusdpro99.monitoring.LiveLatencyAudit.Analysis.class);
        deliver.setAccessible(true);
        java.lang.reflect.Field tickField=MarketMonitoringService.class.getDeclaredField("latestTick");
        java.lang.reflect.Field atField=MarketMonitoringService.class.getDeclaredField("latestTickAt");
        java.lang.reflect.Field connection=MarketMonitoringService.class.getDeclaredField("connection");
        tickField.setAccessible(true);atField.setAccessible(true);connection.setAccessible(true);
        com.xauusdpro99.notification.NotificationCenter history=new com.xauusdpro99.notification.NotificationCenter(context);
        java.lang.reflect.Field nf=MarketMonitoringService.class.getDeclaredField("notifications");
        nf.setAccessible(true);nf.set(service,history);
        java.lang.reflect.Constructor<com.xauusdpro99.data.alert.MarketAlertEngine.Alert> ctor=com.xauusdpro99.data.alert.MarketAlertEngine.Alert.class.getDeclaredConstructor(com.xauusdpro99.data.alert.MarketAlertEngine.Type.class,String.class,double.class,long.class,String.class,String.class,String.class);
        ctor.setAccessible(true);
        // Isolated callback-state fixture, not a live feed or a running service.
        long old=(Long)epoch.invoke(service);
        service.onStatus(com.xauusdpro99.data.connection.BiquoteConnectionEngine.Status.RECONNECTING,"isolated epoch test");
        long current=(Long)epoch.invoke(service);
        assertTrue("Reconnect must invalidate epoch",current>old);
        com.xauusdpro99.data.connection.BiquoteTick tick=new com.xauusdpro99.data.connection.BiquoteTick();
        tick.symbol="XAUUSD";tick.mid=2000.0;tick.bid=1999.9;tick.ask=2000.1;tick.stale=false;tick.marketState="open";tick.quoteAgeSeconds=0.0;
        synchronized(service){tickField.set(service,tick);atField.setLong(service,System.currentTimeMillis());connection.set(service,com.xauusdpro99.data.connection.BiquoteConnectionEngine.Status.LIVE);}
        assertTrue("Recovered fixture must pass current freshness",(Boolean)fresh.invoke(service));
        String token="EPOCH_AUDIT_"+java.util.UUID.randomUUID();
        java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newFixedThreadPool(4);
        try {
            java.util.List<java.util.concurrent.Future<?>> tasks=new java.util.ArrayList<>();
            for(com.xauusdpro99.data.alert.MarketAlertEngine.Type type:new com.xauusdpro99.data.alert.MarketAlertEngine.Type[]{com.xauusdpro99.data.alert.MarketAlertEngine.Type.BUY_CONFIRMED,com.xauusdpro99.data.alert.MarketAlertEngine.Type.SELL_CONFIRMED}){
                com.xauusdpro99.data.alert.MarketAlertEngine.Alert candidate=ctor.newInstance(type,"M5",2000.0,System.currentTimeMillis(),"CONFIRMED",token,"fixture");
                for(int i=0;i<16;i++)tasks.add(pool.submit(()->{deliver.invoke(service,java.util.Collections.singletonList(candidate),true,old,0L,null);return null;}));
            }
            for(java.util.concurrent.Future<?> task:tasks)task.get(5,java.util.concurrent.TimeUnit.SECONDS);
            assertTrue("Freshness must remain valid after rejected calls",(Boolean)fresh.invoke(service));
            android.database.Cursor cursor=history.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM notifications WHERE message LIKE ?",new String[]{"%"+token+"%"});
            try{assertTrue("Old epoch candidate persisted",cursor.moveToFirst()&&cursor.getInt(0)==0);}finally{cursor.close();}
            android.util.Log.i("NetworkRecoveryAudit","RECOVERED_OLD_EPOCH_BUY_SELL_BLOCKED_32_CALLS");
        }finally{pool.shutdownNow();history.close();}
    }

    @Test
    public void offlinePublicationRejectsBothDirections() throws Exception {
        UiDevice device=device();
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.net.ConnectivityManager cm=(android.net.ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
        assertTrue("Network baseline unavailable",cm.getActiveNetwork()!=null);
        // Isolated service object: exercise the actual delivery method, not a running
        // service's feed. Candidate alerts are test fixtures, never market data.
        MarketMonitoringService service=new MarketMonitoringService();
        java.lang.reflect.Method attach=android.content.ContextWrapper.class.getDeclaredMethod("attachBaseContext",Context.class);
        attach.setAccessible(true);attach.invoke(service,context);
        com.xauusdpro99.notification.NotificationCenter history=new com.xauusdpro99.notification.NotificationCenter(context);
        java.lang.reflect.Field nf=MarketMonitoringService.class.getDeclaredField("notifications");
        nf.setAccessible(true);nf.set(service,history);
        java.lang.reflect.Field network=MarketMonitoringService.class.getDeclaredField("networkAvailable");
        network.setAccessible(true);
        java.lang.reflect.Method deliver=MarketMonitoringService.class.getDeclaredMethod("deliverMarketEvents",java.util.List.class,boolean.class);
        deliver.setAccessible(true);
        java.lang.reflect.Constructor<com.xauusdpro99.data.alert.MarketAlertEngine.Alert> ctor=com.xauusdpro99.data.alert.MarketAlertEngine.Alert.class.getDeclaredConstructor(com.xauusdpro99.data.alert.MarketAlertEngine.Type.class,String.class,double.class,long.class,String.class,String.class,String.class);
        ctor.setAccessible(true);
        String token="OFFLINE_AUDIT_"+java.util.UUID.randomUUID();
        try {
            device.executeShellCommand("svc wifi disable");
            device.executeShellCommand("svc data disable");
            long deadline=android.os.SystemClock.elapsedRealtime()+45000;
            while(cm.getActiveNetwork()!=null&&android.os.SystemClock.elapsedRealtime()<deadline)Thread.sleep(250);
            assertTrue("Actual default network not disconnected",cm.getActiveNetwork()==null);
            network.setBoolean(service,false);
            for(com.xauusdpro99.data.alert.MarketAlertEngine.Type type:new com.xauusdpro99.data.alert.MarketAlertEngine.Type[]{com.xauusdpro99.data.alert.MarketAlertEngine.Type.BUY_CONFIRMED,com.xauusdpro99.data.alert.MarketAlertEngine.Type.SELL_CONFIRMED}){
                com.xauusdpro99.data.alert.MarketAlertEngine.Alert candidate=ctor.newInstance(type,"M5",2000.0,System.currentTimeMillis(),"CONFIRMED",token,"fixture");
                // true represents freshness captured before the outage.
                deliver.invoke(service,java.util.Collections.singletonList(candidate),true);
                deliver.invoke(service,java.util.Collections.singletonList(candidate),false);
                android.database.Cursor cursor=history.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM notifications WHERE message LIKE ?",new String[]{"%"+token+"%"});
                try{assertTrue("Offline candidate persisted: "+type,cursor.moveToFirst()&&cursor.getInt(0)==0);}finally{cursor.close();}
                android.util.Log.i("NetworkRecoveryAudit","OFFLINE_PUBLICATION_BLOCKED_"+type.name());
            }
        } finally {
            try {device.executeShellCommand("svc wifi enable");device.executeShellCommand("svc data enable");}
            finally {history.close();}
        }
    }



    // Observe the actual ticker and open dialog on the UI thread; never inject quotes.
    private static String[] zoneLiveSample() {
        String[] out={"","","",""};
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(a instanceof MainActivity))continue;
                try {
                    java.lang.reflect.Field dialog=MainActivity.class.getDeclaredField("zoneDialogDetail");
                    java.lang.reflect.Field detail=MainActivity.class.getDeclaredField("zoneDetail");
                    java.lang.reflect.Field tick=MainActivity.class.getDeclaredField("latestTick");
                    java.lang.reflect.Method fresh=MainActivity.class.getDeclaredMethod("voiceMarketFresh");
                    dialog.setAccessible(true);detail.setAccessible(true);tick.setAccessible(true);fresh.setAccessible(true);
                    android.widget.TextView v=(android.widget.TextView)dialog.get(a);
                    if(v==null)return;
                    out[0]=v.getText().toString();
                    out[1]=((android.widget.TextView)detail.get(a)).getText().toString();
                    com.xauusdpro99.data.connection.BiquoteTick t=(com.xauusdpro99.data.connection.BiquoteTick)tick.get(a);
                    if(t!=null&&(Boolean)fresh.invoke(a))out[2]=String.format(java.util.Locale.US,"%.2f",t.mid);
                    out[3]=Integer.toString(System.identityHashCode(v));
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
            }
        });
        return out;
    }

    private static String[] awaitZoneSample(String identity,String different,boolean live,long timeout) throws Exception {
        long end=android.os.SystemClock.elapsedRealtime()+timeout;
        String[] sample=null;
        while(android.os.SystemClock.elapsedRealtime()<end){
            sample=zoneLiveSample();
            if(!identity.isEmpty())assertTrue("Open zone dialog replaced",identity.equals(sample[3]));
            boolean matched=live?!sample[2].isEmpty()&&!sample[2].equals(different)&&sample[0].startsWith("POSISI HARGA LIVE: "+sample[2]+" |"):
                sample[0].equals("POSISI HARGA LIVE — DATA TIDAK LIVE")&&sample[2].isEmpty();
            if(matched&&sample[0].equals(sample[1]))return sample;
            Thread.sleep(200);
        }
        throw new AssertionError("Zone state timeout live="+live+" sample="+java.util.Arrays.toString(sample));
    }

    // Require matching counts from the actual LIVE owner when a completed,
    // temporally stable service analysis is available. No fixture enters the UI.
    private static void auditServiceZoneFooter() throws Exception {
        long deadline=android.os.SystemClock.elapsedRealtime()+20_000L;
        final java.util.concurrent.atomic.AtomicBoolean verified=new java.util.concurrent.atomic.AtomicBoolean();
        while(!verified.get()&&android.os.SystemClock.elapsedRealtime()<deadline){
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                    if(!(activity instanceof MainActivity))continue;
                    try{
                        java.lang.reflect.Method fresh=MainActivity.class.getDeclaredMethod("voiceMarketFresh");
                        java.lang.reflect.Method render=MainActivity.class.getDeclaredMethod("renderZonePosition");
                        java.lang.reflect.Field detail=MainActivity.class.getDeclaredField("zoneDetail");
                        java.lang.reflect.Field compact=MainActivity.class.getDeclaredField("zoneCompact");
                        fresh.setAccessible(true);render.setAccessible(true);detail.setAccessible(true);compact.setAccessible(true);
                        com.xauusdpro99.data.alert.MarketAlertEngine.Input source=MarketMonitoringService.currentTrendAnalysis();
                        if(source==null||!(Boolean)fresh.invoke(activity))return;
                        int before=0,after=0;long start=System.currentTimeMillis();
                        for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values())
                            if(com.xauusdpro99.data.alert.MarketAlertEngine.zoneInputFresh(source,tf,start))before++;
                        if(before==0)return;
                        render.invoke(activity);
                        long end=System.currentTimeMillis();
                        for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values())
                            if(com.xauusdpro99.data.alert.MarketAlertEngine.zoneInputFresh(source,tf,end))after++;
                        if(before!=after||source!=MarketMonitoringService.currentTrendAnalysis()||!(Boolean)fresh.invoke(activity))return;
                        String shown=((android.widget.TextView)detail.get(activity)).getText().toString();
                        String footer=((android.widget.TextView)compact.get(activity)).getText().toString();
                        assertTrue("Zone detail must use current service coverage "+before+": "+shown,shown.contains("TF valid "+before+"/12"));
                        assertFalse("Valid service data must not show DATA BELUM TERSEDIA",footer.contains("DATA BELUM TERSEDIA"));
                        android.util.Log.i("ZoneLiveAudit","ZONE_FOOTER_SERVICE_COVERAGE_VERIFIED "+before+"/12 "+footer);
                        verified.set(true);return;
                    }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                }
            });
            if(!verified.get())Thread.sleep(400L);
        }
        if(!verified.get())android.util.Log.w("ZoneLiveAudit","ZONE_FOOTER_SERVICE_COVERAGE_NOT_MEASURED no stable eligible service input");
    }

    private static android.graphics.Rect zoneCloseBounds(UiDevice device) {
        UiObject2 action=device.wait(Until.findObject(By.res("android","button1").text("TUTUP")),10000L);
        assertNotNull("Zone close action missing",action);
        android.graphics.Rect bounds=action.getVisibleBounds();
        assertTrue("Zone close action not visible",!bounds.isEmpty());
        return bounds;
    }

    private static void auditZoneLiveRecovery(UiDevice device,File debug) throws Exception {
        // Isolated synchronous status-path check on the actual open dialog.
        // Retain the real tick; never publish a fabricated quote or status.
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                try{
                    java.lang.reflect.Field status=MainActivity.class.getDeclaredField("connectionStatus");
                    java.lang.reflect.Field dialog=MainActivity.class.getDeclaredField("zoneDialogDetail");
                    java.lang.reflect.Field detail=MainActivity.class.getDeclaredField("zoneDetail");
                    java.lang.reflect.Method render=MainActivity.class.getDeclaredMethod("renderZonePosition");
                    status.setAccessible(true);dialog.setAccessible(true);detail.setAccessible(true);render.setAccessible(true);
                    Object original=status.get(activity);
                    android.widget.TextView view=(android.widget.TextView)dialog.get(activity);
                    assertNotNull(view);
                    try{
                        status.set(activity,com.xauusdpro99.data.connection.BiquoteConnectionEngine.Status.STALE);
                        render.invoke(activity);
                        org.junit.Assert.assertEquals("POSISI HARGA LIVE — DATA TIDAK LIVE",view.getText().toString());
                        org.junit.Assert.assertEquals(view.getText().toString(),((android.widget.TextView)detail.get(activity)).getText().toString());
                        org.junit.Assert.assertSame(view,dialog.get(activity));
                    }finally{status.set(activity,original);render.invoke(activity);}
                    android.util.Log.i("ZoneLiveAudit","ZONE_DIALOG_EXPLICIT_STALE_RENDER_VERIFIED");
                    return;
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
            }
            throw new AssertionError("No resumed activity for STALE audit");
        });
        // UI safety is independent of provider availability. Only defer the live portion
        // when the real dialog consistently reports non-LIVE; never fabricate a tick.
        String[] first;
        try {
            first=awaitZoneSample("","",true,90000);
        } catch (AssertionError unavailable) {
            if (!unavailable.getMessage().startsWith("Zone state timeout live=true")) throw unavailable;
            String[] nonLive=awaitZoneSample("","",false,5000);
            org.junit.Assert.assertFalse("Zone dialog missing",nonLive[3].isEmpty());
            assertTrue("Non-LIVE screenshot",device.takeScreenshot(new File(debug,"zone_live_unavailable.png")));
            device.dumpWindowHierarchy(new File(debug,"zone_live_unavailable.xml"));
            android.util.Log.w("ZoneLiveAudit","ZONE_DIALOG_LIVE_ACCEPTANCE_DEFERRED_PROVIDER_UNAVAILABLE");
            return;
        }
        auditServiceZoneFooter();
        android.graphics.Rect closeBounds=zoneCloseBounds(device);
        String[] moved=awaitZoneSample(first[3],first[2],true,90000);
        android.util.Log.i("ZoneLiveAudit","ZONE_DIALOG_LIVE_PRICE_CHANGED "+first[2]+" -> "+moved[2]);
        device.takeScreenshot(new File(debug,"zone_live_changed.png"));
        device.dumpWindowHierarchy(new File(debug,"zone_live_changed.xml"));
        assertEquals("Zone close button moved after live report change",closeBounds,zoneCloseBounds(device));
        try{
            device.executeShellCommand("svc wifi disable");
            device.executeShellCommand("svc data disable");
            String[] stale=awaitZoneSample(first[3],"",false,60000);
            android.util.Log.i("ZoneLiveAudit","ZONE_DIALOG_NOT_LIVE_VERIFIED "+stale[0]);
            device.takeScreenshot(new File(debug,"zone_not_live.png"));
            device.dumpWindowHierarchy(new File(debug,"zone_not_live.xml"));
            assertEquals("Zone close button moved in non-LIVE state",closeBounds,zoneCloseBounds(device));
        }finally{
            device.executeShellCommand("svc wifi enable");
            device.executeShellCommand("svc data enable");
        }
        String[] recovered=awaitZoneSample(first[3],"",true,120000);
        android.util.Log.i("ZoneLiveAudit","ZONE_DIALOG_RECOVERED_LIVE "+recovered[2]);
        device.takeScreenshot(new File(debug,"zone_recovered_live.png"));
        device.dumpWindowHierarchy(new File(debug,"zone_recovered_live.xml"));
        assertEquals("Zone close button moved after LIVE recovery",closeBounds,zoneCloseBounds(device));
        android.util.Log.i("ZoneLiveAudit","ZONE_DIALOG_FIXED_ACTION_BOUNDS_VERIFIED "+closeBounds);
    }

    private static boolean activityLiveAfter(long after) throws Exception {
        java.util.concurrent.atomic.AtomicBoolean ok=new java.util.concurrent.atomic.AtomicBoolean();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(android.app.Activity candidate:androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)){
                if(!(candidate instanceof MainActivity))continue;
                try {
                    java.lang.reflect.Field e=MainActivity.class.getDeclaredField("engine");
                    java.lang.reflect.Field t=MainActivity.class.getDeclaredField("latestQuoteReceivedAtMs");
                    e.setAccessible(true);t.setAccessible(true);
                    com.xauusdpro99.data.connection.BiquoteConnectionEngine engine=(com.xauusdpro99.data.connection.BiquoteConnectionEngine)e.get(candidate);
                    long at=t.getLong(candidate);
                    ok.set(engine!=null&&engine.getSubscriptionCount()==1&&engine.getStatus()==com.xauusdpro99.data.connection.BiquoteConnectionEngine.Status.LIVE&&at>=after&&System.currentTimeMillis()-at<=15000);
                } catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
            }
        });
        return ok.get();
    }

    @Test
    public void monitoringButtonTransfersLiveOwnership() throws Exception {
        UiDevice device=device();
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences settings=context.getSharedPreferences("monitoring_settings",Context.MODE_PRIVATE);
        android.content.SharedPreferences runtime=context.getSharedPreferences("monitoring_runtime",Context.MODE_PRIVATE);
        assertTrue(settings.edit().putBoolean("background_monitor_enabled",false).commit());
        long after=System.currentTimeMillis();
        launchApp(device,false);
        for(int cycle=0;cycle<2;cycle++){
            long deadline=android.os.SystemClock.elapsedRealtime()+90000;
            boolean ready=false;
            while(android.os.SystemClock.elapsedRealtime()<deadline){
                long at=Long.parseLong(runtime.getString("last_tick_at","0"));
                ready=settings.getBoolean("background_monitor_enabled",false)&&runtime.getBoolean("service_running",false)&&"LIVE".equals(runtime.getString("connection_status",""))&&at>=after&&System.currentTimeMillis()-at<=15000;
                if(ready)break;
                Thread.sleep(250);
            }
            assertTrue("Always-on service fresh live owner missing",ready);
            assertFalse("Activity still owns live engine",activityLiveAfter(after));
            long serviceStart=runtime.getLong("service_started_at",0);
            openNotificationPage(device);
            UiObject2 control=findSettingsControl(device,By.pkg(PACKAGE).clazz("android.widget.Button").textStartsWith("BACKGROUND MONITORING: "),"BACKGROUND MONITORING");
            assertFalse("Monitoring must not be clickable",control.isClickable());
            assertFalse("Monitoring must not be enabled as a toggle",control.isEnabled());
            assertTrue("Monitoring status must have visible bounds",!control.getVisibleBounds().isEmpty());
            click(device,"LIVE CHART");
            long requested=System.currentTimeMillis();
            click(device,"REFRESH");
            click(device,"REFRESH OHLC");
            long refreshDeadline=android.os.SystemClock.elapsedRealtime()+15000;
            while(android.os.SystemClock.elapsedRealtime()<refreshDeadline &&
                (runtime.getLong("manual_quote_refresh_at",0)<requested || runtime.getLong("manual_ohlc_refresh_at",0)<requested))Thread.sleep(250);
            assertTrue("Service quote refresh not dispatched",runtime.getLong("manual_quote_refresh_at",0)>=requested);
            assertTrue("Service OHLC refresh not dispatched",runtime.getLong("manual_ohlc_refresh_at",0)>=requested);
            assertEquals("Manual refresh restarted service",serviceStart,runtime.getLong("service_started_at",0));
            after=System.currentTimeMillis();
            device.pressHome();
            Thread.sleep(3000);
            assertTrue("Monitoring stopped in background",runtime.getBoolean("service_running",false));
            launchApp(device,false);
        }
        android.util.Log.i("NetworkRecoveryAudit","MONITORING_BUTTON_LIVE_HANDOFF_VERIFIED_TWO_CYCLES");
        android.util.Log.i("NetworkRecoveryAudit","ALWAYS_ON_SERVICE_LIVE_TWO_CYCLES_VERIFIED");
        actualMarketPatternAudit();
    }

    private void actualMarketPatternAudit() throws Exception {
        com.xauusdpro99.data.candle.MultiTimeframeEngine engine=new com.xauusdpro99.data.candle.MultiTimeframeEngine(new com.xauusdpro99.data.candle.MultiTimeframeEngine.Listener(){
            public void onUpdated(java.util.Map<com.xauusdpro99.data.candle.CandleTimeframe,com.xauusdpro99.data.candle.CandleEngine.Snapshot> s){}
            public void onLog(String message){android.util.Log.i("MarketPatternAudit",message);}
        });
        try {
            java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);
            engine.refreshAll(result->{android.util.Log.i("MarketPatternAudit","REST_RESULT "+result);done.countDown();});
            assertTrue("BiQuote REST refresh timeout",done.await(180,java.util.concurrent.TimeUnit.SECONDS));
            long now=System.currentTimeMillis();
            com.xauusdpro99.data.pattern.CandlePatternEngine detector=new com.xauusdpro99.data.pattern.CandlePatternEngine();
            int eligible=0,observed=0;
            for(com.xauusdpro99.data.candle.CandleEngine.Snapshot s:engine.snapshotAll(now).values()){
                java.util.List<com.xauusdpro99.data.pattern.CandlePatternEngine.Pattern> patterns=detector.detect(s,com.xauusdpro99.data.pattern.CandlePatternEngine.Context.empty(),now);
                boolean supported=com.xauusdpro99.data.pattern.CandlePatternEngine.supportsTimeframe(s.timeframe);
                boolean live=s.sourceStatus==com.xauusdpro99.data.candle.CandleEngine.SourceStatus.LIVE;
                if(supported&&live&&s.closed.size()>=15)eligible++;
                if(!supported||!live)assertTrue("Excluded or stale timeframe published pattern "+s.timeframe,patterns.isEmpty());
                android.util.Log.i("MarketPatternAudit","TF="+s.timeframe+" STATUS="+s.sourceStatus+" SOURCE="+s.source+" CLOSED="+s.closed.size()+" PATTERNS="+patterns.size());
                for(com.xauusdpro99.data.pattern.CandlePatternEngine.Pattern p:patterns){
                    assertTrue("Invalid pattern price",Double.isFinite(p.formationPrice)&&p.formationPrice>0);
                    assertTrue("Invalid pattern bounds",p.patternHigh>=p.patternLow);
                    assertTrue("Future pattern",p.timestampMs<=now);
                    boolean closed=false;
                    for(com.xauusdpro99.data.candle.Candle bar:s.closed)if(bar.closeTimeMs()==p.timestampMs&&bar.isClosedAt(now))closed=true;
                    assertTrue("Pattern not backed by closed market candle",closed);
                    observed++;
                    android.util.Log.i("MarketPatternAudit","PATTERN "+s.timeframe+" "+p.name+" "+p.status+" "+p.timestampMs+" PRICE="+p.formationPrice);
                }
            }
            assertTrue("No eligible live BiQuote timeframe",eligible>0);
            android.util.Log.i("MarketPatternAudit","ACTUAL_MARKET_PATTERN_AUDIT eligible="+eligible+" observed="+observed+"; zero observations are inconclusive, not full pattern coverage");
        } finally {engine.close();}
    }

    @Test
    public void exclusiveSignalROwnerHandoff() throws Exception {
        java.util.concurrent.atomic.AtomicLong[] fresh={new java.util.concurrent.atomic.AtomicLong(),new java.util.concurrent.atomic.AtomicLong(),new java.util.concurrent.atomic.AtomicLong()};
        com.xauusdpro99.data.connection.BiquoteConnectionEngine[] engines=new com.xauusdpro99.data.connection.BiquoteConnectionEngine[3];
        for(int i=0;i<3;i++){
            final java.util.concurrent.atomic.AtomicLong tickAt=fresh[i];
            engines[i]=new com.xauusdpro99.data.connection.BiquoteConnectionEngine(new com.xauusdpro99.data.connection.BiquoteConnectionEngine.Listener(){
                public void onStatus(com.xauusdpro99.data.connection.BiquoteConnectionEngine.Status s,String detail){}
                public void onTick(com.xauusdpro99.data.connection.BiquoteTick tick,long received,Long source){
                    if(source!=null && source<=received && received-source<=15000)tickAt.set(source);
                }
                public void onLog(String message){}
            });
        }
        try {
            engines[0].connect();
            for(int i=0;i<3;i++){
                long deadline=android.os.SystemClock.elapsedRealtime()+90000;
                while(android.os.SystemClock.elapsedRealtime()<deadline &&
                    (engines[i].getStatus()!=com.xauusdpro99.data.connection.BiquoteConnectionEngine.Status.LIVE ||
                    fresh[i].get()==0 || System.currentTimeMillis()-fresh[i].get()>15000))Thread.sleep(250);
                assertTrue("Owner "+i+" did not receive fresh live tick",engines[i].getStatus()==com.xauusdpro99.data.connection.BiquoteConnectionEngine.Status.LIVE && fresh[i].get()>0 && System.currentTimeMillis()-fresh[i].get()<=15000);
                assertTrue("Owner subscription count",engines[i].getSubscriptionCount()==1);
                if(i<2){
                    engines[i+1].connect();
                    Thread.sleep(3500);
                    assertTrue("Successor subscribed before predecessor released lease",engines[i+1].getSubscriptionCount()==0);
                    engines[i].disconnect();
                }
            }
            android.util.Log.i("NetworkRecoveryAudit","EXCLUSIVE_SIGNALR_OWNER_HANDOFF_VERIFIED");
        } finally {for(com.xauusdpro99.data.connection.BiquoteConnectionEngine engine:engines)engine.disconnect();}
    }

    private static void verifyActiveTimeframeBlink() throws Exception {
        java.lang.reflect.Field field=MainActivity.class.getDeclaredField("timeframeButtons");
        field.setAccessible(true);
        long deadline=android.os.SystemClock.elapsedRealtime()+6500L;
        int previous=0, transitions=0;
        long lastChange=0;
        final android.graphics.drawable.Drawable[] attachedMarker={null};
        while(android.os.SystemClock.elapsedRealtime()<deadline && transitions<4){
            final int[] color={0};
            final long[] observedAt={0};
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                    if(!(activity instanceof MainActivity))continue;
                    try{
                        java.util.Map<?,?> buttons=(java.util.Map<?,?>)field.get(activity);
                        int markers=0;
                        for(Object value:buttons.values()){
                            android.widget.Button button=(android.widget.Button)value;
                            android.graphics.drawable.Drawable marker=button.getCompoundDrawables()[0];
                            if(marker==null)continue;
                            markers++;
                            org.junit.Assert.assertEquals("Blink marker owner","M1",button.getText().toString());
                            assertTrue("Blink marker drawable",marker instanceof android.graphics.drawable.GradientDrawable);
                            if(attachedMarker[0]==null)attachedMarker[0]=marker;
                            else org.junit.Assert.assertSame("Blink must reuse the active marker drawable",attachedMarker[0],marker);
                            color[0]=((android.graphics.drawable.GradientDrawable)marker).getColor().getDefaultColor();
                            observedAt[0]=android.os.SystemClock.elapsedRealtime();
                        }
                        org.junit.Assert.assertEquals("Blink marker count",1,markers);
                    }catch(IllegalAccessException e){throw new AssertionError(e);}
                }
            });
            long now=observedAt[0];
            assertTrue("Blink marker observation must come from the UI thread",now>0L);
            assertTrue("Unexpected marker color "+Integer.toHexString(color[0]),color[0]==0xFFFFD166||color[0]==0xFF756438);
            if(previous!=0 && previous!=color[0]){
                if(lastChange!=0){
                    long interval=now-lastChange;
                    assertTrue("Blink interval outside emulator tolerance: "+interval,interval>=350L&&interval<=1000L);
                    android.util.Log.i("ChartUiTest","TIMEFRAME_BLINK_INTERVAL_MS "+interval);
                }
                lastChange=now;
                transitions++;
            }
            previous=color[0];
            android.os.SystemClock.sleep(60L);
        }
        org.junit.Assert.assertEquals("Four actual marker color transitions",4,transitions);
        android.util.Log.i("ChartUiTest","TIMEFRAME_BLINK_VERIFIED");
    }

    @Test
    public void repeatedConnectDoesNotResubscribe() throws Exception {
        java.util.concurrent.atomic.AtomicBoolean live=new java.util.concurrent.atomic.AtomicBoolean();
        com.xauusdpro99.data.connection.BiquoteConnectionEngine engine=new com.xauusdpro99.data.connection.BiquoteConnectionEngine(new com.xauusdpro99.data.connection.BiquoteConnectionEngine.Listener(){
            public void onStatus(com.xauusdpro99.data.connection.BiquoteConnectionEngine.Status s,String detail){live.set(s==com.xauusdpro99.data.connection.BiquoteConnectionEngine.Status.LIVE);}
            public void onTick(com.xauusdpro99.data.connection.BiquoteTick tick,long received,Long source){}
            public void onLog(String message){}
        });
        try {
            engine.connect();
            long deadline=android.os.SystemClock.elapsedRealtime()+90000;
            while(android.os.SystemClock.elapsedRealtime()<deadline && (!live.get()||engine.getSubscriptionCount()==0)) Thread.sleep(250);
            assertTrue("Real subscription baseline unavailable",live.get()&&engine.getSubscriptionCount()==1);
            java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newFixedThreadPool(4);
            try {
                java.util.List<java.util.concurrent.Future<?>> calls=new java.util.ArrayList<>();
                for(int i=0;i<32;i++)calls.add(pool.submit(engine::connect));
                for(java.util.concurrent.Future<?> call:calls)call.get(5,java.util.concurrent.TimeUnit.SECONDS);
            } finally {pool.shutdownNow();}
            Thread.sleep(3000);
            org.junit.Assert.assertEquals("Repeated connect created extra subscription; status="+engine.getStatus(),1,engine.getSubscriptionCount());
            // A provider tick can become STALE independently of subscription idempotency.
            // Require real LIVE recovery separately, without refresh or forced reconnect.
            long recoveryDeadline=android.os.SystemClock.elapsedRealtime()+30000L;
            while(!live.get() && android.os.SystemClock.elapsedRealtime()<recoveryDeadline){
                org.junit.Assert.assertEquals("Subscription count changed while awaiting fresh tick",1,engine.getSubscriptionCount());
                Thread.sleep(250L);
            }
            org.junit.Assert.assertEquals("Subscription count after observation",1,engine.getSubscriptionCount());
            assertTrue("Fresh LIVE tick unavailable after repeated connect; status="+engine.getStatus(),live.get() && engine.getStatus()==com.xauusdpro99.data.connection.BiquoteConnectionEngine.Status.LIVE);
            android.util.Log.i("NetworkRecoveryAudit","REPEATED_CONNECT_SINGLE_SUBSCRIPTION_VERIFIED");
        } finally {engine.disconnect();}
    }

    @Test
    public void actualNetworkLossAndRecovery() throws Exception {
        UiDevice device=device();
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences runtime=context.getSharedPreferences("monitoring_runtime",Context.MODE_PRIVATE);
        android.net.ConnectivityManager cm=(android.net.ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
        // Start through the production ownership preference before Activity creation.
        assertTrue("Cannot persist monitoring ownership", context.getSharedPreferences("monitoring_settings",Context.MODE_PRIVATE).edit().putBoolean("background_monitor_enabled",true).commit());
        launchApp(device,false);
        MarketMonitoringService.start(context);
        long deadline=android.os.SystemClock.elapsedRealtime()+90000;
        while(android.os.SystemClock.elapsedRealtime()<deadline && (!runtime.getBoolean("service_running",false)||!"LIVE".equals(runtime.getString("connection_status",""))||System.currentTimeMillis()-Long.parseLong(runtime.getString("last_tick_at","0"))>15000)) Thread.sleep(500);
        assertTrue("Actual live baseline unavailable", "LIVE".equals(runtime.getString("connection_status","")) && System.currentTimeMillis()-Long.parseLong(runtime.getString("last_tick_at","0"))<=15000);
        long serviceStart=runtime.getLong("service_started_at",0);
        assertTrue("Service not running",serviceStart>0&&runtime.getBoolean("service_running",false));
        int initialSubscriptions=MarketMonitoringService.activeSubscriptionCount();
        assertTrue("No initial SignalR subscription",initialSubscriptions>0);
        for(int cycle=0;cycle<2;cycle++){
        try {
            device.executeShellCommand("svc wifi disable");
            device.executeShellCommand("svc data disable");
            deadline=android.os.SystemClock.elapsedRealtime()+45000;
            // Android can momentarily publish a null default during Wi-Fi/cellular
            // handoff before the other transport is removed. Require stable absence.
            int offlineSamples=0;
            android.net.Network observed=null;
            String offlineStatus="";
            while(android.os.SystemClock.elapsedRealtime()<deadline){
                observed=cm.getActiveNetwork();
                offlineStatus=runtime.getString("connection_status","");
                offlineSamples=observed==null&&!"LIVE".equals(offlineStatus)?offlineSamples+1:0;
                if(offlineSamples>=4)break;
                Thread.sleep(500);
            }
            android.util.Log.i("NetworkRecoveryAudit","OFFLINE_SETTLED cycle="+cycle+" samples="+offlineSamples+" active="+observed+" status="+offlineStatus);
            assertTrue("Actual default network still available: cycle="+cycle+" active="+observed+" stableOfflineSamples="+offlineSamples,offlineSamples>=4&&cm.getActiveNetwork()==null);
            assertTrue("Offline status remains LIVE",!"LIVE".equals(runtime.getString("connection_status","")));
            // Verify actual loss throughout the existing 16-second freshness window.
            long offlineUntil=android.os.SystemClock.elapsedRealtime()+16000;
            do{
                assertTrue("Default network returned during offline hold",cm.getActiveNetwork()==null);
                assertTrue("Offline status returned LIVE",!"LIVE".equals(runtime.getString("connection_status","")));
                assertTrue("Service stopped offline",runtime.getBoolean("service_running",false)&&serviceStart==runtime.getLong("service_started_at",0));
                Thread.sleep(500);
            }while(android.os.SystemClock.elapsedRealtime()<offlineUntil);
            assertTrue("Default network returned at end of offline hold",cm.getActiveNetwork()==null);
            assertTrue("Offline status returned LIVE",!"LIVE".equals(runtime.getString("connection_status","")));
            assertTrue("Service stopped offline",runtime.getBoolean("service_running",false)&&serviceStart==runtime.getLong("service_started_at",0));
            android.util.Log.i("NetworkRecoveryAudit","ACTUAL_NETWORK_LOST_VERIFIED");
        } finally {
            device.executeShellCommand("svc wifi enable");
            device.executeShellCommand("svc data enable");
        }
        long restored=System.currentTimeMillis();
        long restoredElapsed=android.os.SystemClock.elapsedRealtime();
        deadline=android.os.SystemClock.elapsedRealtime()+120000;
        // Do not launch the next loss cycle during the cellular-to-Wi-Fi handoff.
        int restoredSamples=0;
        android.net.Network previousNetwork=null;
        while(android.os.SystemClock.elapsedRealtime()<deadline){
            android.net.Network current=cm.getActiveNetwork();
            boolean ready=current!=null&&"LIVE".equals(runtime.getString("connection_status",""))&&
                    Long.parseLong(runtime.getString("last_tick_at","0"))>=restored&&
                    MarketMonitoringService.activeSubscriptionCount()>initialSubscriptions&&
                    MarketMonitoringService.activeFreshStreamAtElapsedMs()>=restoredElapsed;
            restoredSamples=ready?(current.equals(previousNetwork)?restoredSamples+1:1):0;
            previousNetwork=current;
            if(restoredSamples>=4)break;
            Thread.sleep(500);
        }
        android.util.Log.i("NetworkRecoveryAudit","RECOVERY_SETTLED cycle="+cycle+" samples="+restoredSamples+" network="+previousNetwork);
        assertTrue("Network recovery or fresh tick unavailable",restoredSamples>=4&&cm.getActiveNetwork()!=null&&"LIVE".equals(runtime.getString("connection_status",""))&&Long.parseLong(runtime.getString("last_tick_at","0"))>=restored);
        assertTrue("Service restarted during recovery",runtime.getBoolean("service_running",false)&&serviceStart==runtime.getLong("service_started_at",0));
        assertTrue("Automatic Subscribe not observed",MarketMonitoringService.activeSubscriptionCount()>initialSubscriptions);
        assertTrue("Fresh ReceiveTick not observed after network restoration",MarketMonitoringService.activeFreshStreamAtElapsedMs()>=restoredElapsed);
        initialSubscriptions=MarketMonitoringService.activeSubscriptionCount();
        android.util.Log.i("NetworkRecoveryAudit","AUTOMATIC_RESUBSCRIBE_VERIFIED cycle="+cycle+" subscriptions="+initialSubscriptions);
        }
        android.util.Log.i("NetworkRecoveryAudit","ACTUAL_NETWORK_RECOVERY_VERIFIED");
    }

    // Isolated chart layout fixture; never injected into market feed or trading engine.
    private static void verifyCompactChartRendering(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
            float density=context.getResources().getDisplayMetrics().density;
            java.util.List<com.xauusdpro99.data.candle.Candle> bars=new java.util.ArrayList<>();
            long start=1790000040000L;
            for(int i=0;i<300;i++){
                double close=2000+i*.01;
                bars.add(new com.xauusdpro99.data.candle.Candle("XAUUSD",com.xauusdpro99.data.candle.CandleTimeframe.M1,start+i*60000L,close-.1,close+.2,close-.2,close,0,0,false,"layout fixture",start+300*60000L));
            }
            java.util.List<LiveCandleChartView.Zone> zones=new java.util.ArrayList<>();
            for(int i=0;i<8;i++)zones.add(new LiveCandleChartView.Zone(2001+i*.1,2001.2+i*.1,i%2==0,"H4 "+(i%2==0?"DEMAND":"SUPPLY")));
            for(int[] size:new int[][]{{320,240},{480,360},{240,320}}){
                int w=Math.round(size[0]*density),h=Math.round(size[1]*density);
                LiveCandleChartView chart=new LiveCandleChartView(context);
                chart.setData(bars,zones,"M1",2000,2003);
                chart.setEma("200");
                chart.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(h,android.view.View.MeasureSpec.EXACTLY));
                chart.layout(0,0,w,h);
                android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
                try{chart.draw(new android.graphics.Canvas(bitmap));
                    org.junit.Assert.assertEquals(300,chart.chartClosedCount());
                    org.junit.Assert.assertEquals(300,chart.chartVisibleBars());
                    org.junit.Assert.assertEquals("All 300 candles need two glowing tips even below 5 pixels spacing",600,chart.chartTipGlowCount());
                    org.junit.Assert.assertEquals(10,chart.chartLabelCount());
                    assertTrue("No rendered labels",chart.chartRenderedLabelCount()>0);
                    assertTrue("Label column too narrow",chart.chartLabelColumnWidth()>20*density);
                    assertTrue("Overlapping label rows",chart.chartLabelRowsSeparated());
                    assertLevelCounts(chart);
                    assertTrue("Fixture must retain all full zone ranges",chart.chartFullLabels().stream().filter(v->v.contains("–")).count()==8);
                    android.util.Log.i("ChartUiTest","LEVEL_FOOTER_FIXTURE_VERIFIED "+chart.chartLevelFooter());
                    android.util.Log.i("ChartUiTest","Compact chart fixture verified "+size[0]+"x"+size[1]+"dp; labels="+chart.chartRenderedLabelCount()+"/"+chart.chartLabelCount());
                }finally{bitmap.recycle();}
            }
        });
    }

    // The actual chart draws an isolated bitmap; fixture bars are never used by the live engine.
    private static String nativeNavigationOrder(boolean landscape){
        final String[] result={null};
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(a instanceof MainActivity))continue;
                if((a.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE)!=landscape)return;
                try{
                    java.lang.reflect.Field f=MainActivity.class.getDeclaredField("mainNavigationRow");
                    f.setAccessible(true);
                    android.widget.LinearLayout row=(android.widget.LinearLayout)f.get(a);
                    if(row==null||row.getChildCount()!=PAGES.length)return;
                    int[] order=new int[PAGES.length];
                    for(int i=0;i<order.length;i++){
                        android.widget.Button button=(android.widget.Button)row.getChildAt(i);
                        order[i]=java.util.Arrays.asList(PAGES).indexOf(button.getText().toString());
                        assertTrue("Page identity missing from navigation",order[i]>=0);
                        assertEquals("Long-press available only in landscape",landscape,button.isLongClickable());
                    }
                    result[0]=NavigationOrder.encode(order);
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                return;
            }
        });
        return result[0];
    }
    private static void awaitNavigationOrder(boolean landscape,String expected){
        long deadline=android.os.SystemClock.elapsedRealtime()+20000L;
        String actual;
        do{
            actual=nativeNavigationOrder(landscape);
            if(expected.equals(actual))return;
            android.os.SystemClock.sleep(150L);
        }while(android.os.SystemClock.elapsedRealtime()<deadline);
        assertEquals("Native navigation order",expected,actual);
    }
    private static UiObject2 awaitFloatingMenu(UiDevice device,String page){
        long deadline=android.os.SystemClock.elapsedRealtime()+15000L;
        do{
            UiObject2 layer=device.findObject(By.desc("MAIN_PAGE_FLOATING_NAVIGATION"));
            UiObject2 button=layer==null?null:layer.findObject(By.text(page));
            if(button!=null)return button;
            android.os.SystemClock.sleep(150L);
        }while(android.os.SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Floating menu unavailable: "+page);
    }
    private static void verifyLandscapeNavigationReorder(UiDevice device) throws Exception{
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences prefs=context.getSharedPreferences(LandscapeNavigationController.PREFS,Context.MODE_PRIVATE);
        String saved=prefs.getString(LandscapeNavigationController.ORDER,null);
        String[] savedFloating=new String[PAGES.length];
        boolean hadFloating=false;
        android.content.SharedPreferences.Editor clear=prefs.edit();
        for(int i=0;i<PAGES.length;i++){
            String key=LandscapeNavigationController.FLOAT_PREFIX+i;
            savedFloating[i]=prefs.getString(key,null);hadFloating|=savedFloating[i]!=null;clear.remove(key);
        }
        assertTrue("Isolate floating layout fixture",clear.commit());
        int[] initial=NavigationOrder.decode(saved);
        String initialOrder=NavigationOrder.encode(initial);
        String changed=NavigationOrder.encode(NavigationOrder.move(initial,0,1));
        String headsUp=device.executeShellCommand("settings get global heads_up_notifications_enabled").trim();
        try{
            device.executeShellCommand("settings put global heads_up_notifications_enabled 0");
            assertEquals("0",device.executeShellCommand("settings get global heads_up_notifications_enabled").trim());
            if(hadFloating){awaitOrientation(device,true);awaitOrientation(device,false);}
            awaitNavigationOrder(true,initialOrder);
            UiObject2 strip=device.wait(Until.findObject(By.desc("MAIN_PAGE_NAVIGATION")),10000L);
            assertNotNull("Landscape navigation missing",strip);
            UiObject2 a=strip.findObject(By.text(PAGES[initial[0]])),b=strip.findObject(By.text(PAGES[initial[1]]));
            assertNotNull("First movable tab missing",a);assertNotNull("Destination tab missing",b);
            android.graphics.Rect from=a.getVisibleBounds(),to=b.getVisibleBounds();
            assertTrue("Actual source and destination must be distinguishable",from.centerX()<to.centerX());
            assertTrue("Real long-press drag failed",device.drag(from.centerX(),from.centerY(),to.centerX(),to.centerY(),40));
            try{awaitNavigationOrder(true,changed);}
            catch(AssertionError e){
                File debug=outputDirectory();
                device.takeScreenshot(new File(debug,"dock-reorder-failure.png"));
                device.dumpWindowHierarchy(new File(debug,"dock-reorder-failure.xml"));
                android.util.Log.i("ChartUiTest","DOCK_REORDER_EXPECTED "+changed+" source="+from+" destination="+to);
                throw e;
            }
            assertEquals("Landscape order persisted to settings",changed,prefs.getString(LandscapeNavigationController.ORDER,null));
            // Free placement is a real two-axis touch gesture, including outside the navigation bar.
            UiObject2 edit=device.wait(Until.findObject(By.desc("ATUR NAVIGASI")),5000L);
            assertNotNull("Navigation settings gear",edit);
            assertTrue("Gear is icon-only when inactive",edit.getText()==null||edit.getText().isEmpty());
            assertNotNull(edit);edit.click();
            assertNotNull(device.wait(Until.findObject(By.desc("SELESAI ATUR NAVIGASI")),5000L));
            String first=PAGES[initial[0]],second=PAGES[initial[1]];
            int screenW=device.getDisplayWidth(),screenH=device.getDisplayHeight();
            strip=device.wait(Until.findObject(By.desc("MAIN_PAGE_NAVIGATION")),5000L);
            a=strip.findObject(By.text(first));assertNotNull(a);from=a.getVisibleBounds();
            int originalY=from.centerY();
            assertTrue("Move menu from strip into screen",device.swipe(from.centerX(),from.centerY(),screenW/4,screenH*3/5,25));
            UiObject2 floatingFirst=awaitFloatingMenu(device,first);
            android.graphics.Rect firstBounds=floatingFirst.getVisibleBounds();
            assertTrue("Must move vertically out of dock",firstBounds.centerY()>originalY+from.height());
            String firstKey=LandscapeNavigationController.FLOAT_PREFIX+initial[0];
            String secondKey=LandscapeNavigationController.FLOAT_PREFIX+initial[1];
            String firstPosition=prefs.getString(firstKey,null);assertNotNull("Floating position persisted",firstPosition);
            strip=device.wait(Until.findObject(By.desc("MAIN_PAGE_NAVIGATION")),5000L);
            b=strip.findObject(By.text(second));assertNotNull(b);from=b.getVisibleBounds();
            assertTrue("Move second menu independently",device.swipe(from.centerX(),from.centerY(),screenW*3/4,screenH*3/4,25));
            UiObject2 floatingSecond=awaitFloatingMenu(device,second);
            assertTrue("Menus must have distinct positions",floatingSecond.getVisibleBounds().centerX()>firstBounds.centerX());
            String secondPosition=prefs.getString(secondKey,null);assertNotNull(secondPosition);
            // Move the already floating first menu to a distinct second location.
            from=awaitFloatingMenu(device,first).getVisibleBounds();
            assertTrue("Move a floating menu again",device.swipe(from.centerX(),from.centerY(),screenW/2,screenH*2/5,25));
            android.graphics.Rect movedBounds=awaitFloatingMenu(device,first).getVisibleBounds();
            assertTrue("Both axes must change",Math.abs(movedBounds.centerX()-from.centerX())>from.width()/3
                    &&Math.abs(movedBounds.centerY()-from.centerY())>from.height()/2);
            String updated=prefs.getString(firstKey,null);
            assertNotNull(updated);assertFalse("Changed coordinate not persisted",firstPosition.equals(updated));
            assertEquals("Other menu must remain independent",secondPosition,prefs.getString(secondKey,null));
            UiObject2 done=device.wait(Until.findObject(By.desc("SELESAI ATUR NAVIGASI")),5000L);
            assertNotNull(done);done.click();
            awaitFloatingMenu(device,first).click();assertRobotPageSelected(first);
            awaitFloatingMenu(device,second).click();assertRobotPageSelected(second);
            awaitOrientation(device,true);
            awaitNavigationOrder(false,NavigationOrder.encode(NavigationOrder.defaults()));
            org.junit.Assert.assertNull("Portrait must not expose edit mode",device.findObject(By.desc("ATUR NAVIGASI")));
            org.junit.Assert.assertNull("Portrait must not expose floating overlay",device.findObject(By.desc("MAIN_PAGE_FLOATING_NAVIGATION")));
            awaitOrientation(device,false);
            awaitFloatingMenu(device,first);awaitFloatingMenu(device,second);
            assertEquals("First position restored across rotation",updated,prefs.getString(firstKey,null));
            assertEquals("Second position restored across rotation",secondPosition,prefs.getString(secondKey,null));
            android.graphics.Rect restored=awaitFloatingMenu(device,first).getVisibleBounds();
            assertTrue("Restored screen position",Math.abs(restored.centerX()-movedBounds.centerX())<=from.width()/2
                    &&Math.abs(restored.centerY()-movedBounds.centerY())<=from.height());
            edit=device.wait(Until.findObject(By.desc("ATUR NAVIGASI")),5000L);assertNotNull(edit);edit.click();
            UiObject2 reset=device.wait(Until.findObject(By.desc("RESET POSISI NAVIGASI")),5000L);
            assertNotNull("Reset control accessible even with floating buttons",reset);reset.click();
            awaitNavigationOrder(true,changed);
            org.junit.Assert.assertNull(prefs.getString(firstKey,null));org.junit.Assert.assertNull(prefs.getString(secondKey,null));
            done=device.wait(Until.findObject(By.desc("SELESAI ATUR NAVIGASI")),5000L);assertNotNull(done);done.click();
            clickRobotNavigation(device,first);assertRobotPageSelected(first);
            android.util.Log.i("ChartUiTest","LANDSCAPE_NAV_FREE_POSITION_2D_PERSISTENCE_AND_RESET_VERIFIED");
            android.util.Log.i("ChartUiTest","LANDSCAPE_NAV_DRAG_PERSISTENCE_AND_PORTRAIT_DEFAULT_VERIFIED");
        }finally{
            android.content.SharedPreferences.Editor editor=prefs.edit();
            if(saved==null)editor.remove(LandscapeNavigationController.ORDER);else editor.putString(LandscapeNavigationController.ORDER,saved);
            for(int i=0;i<PAGES.length;i++){
                String key=LandscapeNavigationController.FLOAT_PREFIX+i;
                if(savedFloating[i]==null)editor.remove(key);else editor.putString(key,savedFloating[i]);
            }
            assertTrue("Restore navigation preferences",editor.commit());
            try{
                awaitOrientation(device,true);awaitOrientation(device,false);
                if(!hadFloating)awaitNavigationOrder(true,initialOrder);
                if(!hadFloating){clickRobotNavigation(device,"LIVE CHART");assertRobotPageSelected("LIVE CHART");}
            }finally{
                device.executeShellCommand("null".equals(headsUp)?"settings delete global heads_up_notifications_enabled":"settings put global heads_up_notifications_enabled "+headsUp);
                assertEquals("Heads-up restore",headsUp,device.executeShellCommand("settings get global heads_up_notifications_enabled").trim());
            }
        }
    }

    private static void verifyCandleBorderIsStatic(){
        final LiveCandleChartView[] view=new LiveCandleChartView[1];
        final android.graphics.Bitmap[] first=new android.graphics.Bitmap[1],second=new android.graphics.Bitmap[1];
        try{
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
                float density=context.getResources().getDisplayMetrics().density;
                int w=Math.round(360*density),h=Math.round(240*density);
                view[0]=new LiveCandleChartView(context);
                view[0].setData(java.util.Collections.emptyList(),java.util.Collections.emptyList(),"M1",Double.NaN,Double.NaN);
                view[0].measure(android.view.View.MeasureSpec.makeMeasureSpec(w,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(h,android.view.View.MeasureSpec.EXACTLY));
                view[0].layout(0,0,w,h);
                first[0]=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
                view[0].draw(new android.graphics.Canvas(first[0]));
                // A fixed gold outline still exists at the midpoint of the upper plot border.
                int x=Math.round((6*density+w-Math.min(156*density,w*.4f))/2f);
                int top=Math.round(20*density);
                boolean gold=false;
                for(int y=Math.max(0,top-2);y<=Math.min(h-1,top+2);y++){
                    int pixel=first[0].getPixel(x,y);
                    int r=android.graphics.Color.red(pixel),g=android.graphics.Color.green(pixel),b=android.graphics.Color.blue(pixel);
                    if(r>70&&r>g&&g>b)gold=true;
                }
                assertTrue("Static gold chart border missing",gold);
            });
            // The old highlight traversed the border every four seconds; compare two actual draws.
            android.os.SystemClock.sleep(700L);
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                second[0]=android.graphics.Bitmap.createBitmap(first[0].getWidth(),first[0].getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
                view[0].draw(new android.graphics.Canvas(second[0]));
                assertTrue("Empty chart border changed with elapsed time",first[0].sameAs(second[0]));
            });
            android.util.Log.i("ChartUiTest","STATIC_CANDLE_BORDER_VERIFIED");
        }finally{
            if(first[0]!=null)first[0].recycle();
            if(second[0]!=null)second[0].recycle();
        }
    }

    private static void verifyTimeframeTrendButtons(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            MainActivity owner=null;
            for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))if(a instanceof MainActivity){owner=(MainActivity)a;break;}
            assertNotNull("Main activity missing",owner);
            try{
                java.lang.reflect.Field field=MainActivity.class.getDeclaredField("timeframeButtons");
                field.setAccessible(true);
                java.util.Map<?,?> buttons=(java.util.Map<?,?>)field.get(owner);
                assertEquals("All 12 timeframe controls",12,buttons.size());
                for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values()){
                    Object control=buttons.get(tf);
                    assertTrue("Missing trend row "+tf,control instanceof TimeframeTrendButton);
                    TimeframeTrendButton button=(TimeframeTrendButton)control;
                    assertEquals("Exact tap label preserved",tf.name(),button.getText().toString());
                    assertTrue("Invalid trend label "+tf,java.util.Arrays.asList("bullish","bearish","sideways","belum terkonfirmasi","potensi bullish","potensi bearish","mixed","bukti kurang","data belum cukup").contains(button.trendLabel()));
                    assertTrue("Button must remain clickable "+tf,button.isEnabled()&&button.isClickable());
                }
            }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
            // Isolated native row fixture: all four states and exact label, no fake market injection.
            Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
            float density=context.getResources().getDisplayMetrics().density;
            TimeframeTrendButton sample=new TimeframeTrendButton(context,"M5");
            sample.setTextSize(11);sample.setIncludeFontPadding(false);sample.setGravity(android.view.Gravity.CENTER);
            sample.setPadding(Math.round(5*density),0,Math.round(5*density),Math.round(18*density));
            int w=Math.round(74*density),h=Math.round(40*density);
            sample.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(h,android.view.View.MeasureSpec.EXACTLY));
            sample.layout(0,0,w,h);
            android.graphics.Bitmap img=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
            try{
                java.util.Set<Integer> colors=new java.util.HashSet<>();
                for(String state:new String[]{"bullish","bearish","sideways","belum terkonfirmasi"}){
                    sample.setTrend(state);
                    sample.draw(new android.graphics.Canvas(img));
                    assertEquals("M5",sample.getText().toString());
                    assertEquals(state.equals("belum terkonfirmasi")?"MIXED":state.toUpperCase(java.util.Locale.ROOT),sample.badgeText());
                    assertTrue("Status overlaps timeframe text or is clipped "+state,sample.badgeFits());
                    assertEquals("Exact visible trend indicator",state.equals("bullish")?"▲":state.equals("bearish")?"▼":state.equals("sideways")?"SIDWAY":"MIXED",sample.displayBadge());
                    assertEquals("Visible semantic color",state.equals("bullish")?0xFF56EF72:state.equals("bearish")?0xFFFF657B:0xFFFFD166,sample.badgeColor());
                    colors.add(sample.badgeColor());
                    // Sample the interior fill (away from the text/border) for active and inactive states.
                    for(boolean selected:new boolean[]{false,true}){
                        sample.setSelected(selected);
                        img.eraseColor(android.graphics.Color.TRANSPARENT);
                        sample.draw(new android.graphics.Canvas(img));
                        int pixel=img.getPixel(Math.round(12*density),Math.round(20*density));
                        int red=android.graphics.Color.red(pixel),green=android.graphics.Color.green(pixel),blue=android.graphics.Color.blue(pixel);
                        if(state.equals("bullish"))assertTrue("Bullish button fill not green, selected="+selected,green>red&&green>blue);
                        else if(state.equals("bearish"))assertTrue("Bearish button fill not red, selected="+selected,red>green&&red>blue);
                        else if(state.equals("sideways"))assertTrue("Sideways button not amber",red>blue&&green>blue);
                        else assertTrue("Unknown state not blue",blue>red&&blue>green);
                    }
                }
                assertEquals("Three display colors: mixed and sidway both yellow",3,colors.size());
                if(android.os.Build.VERSION.SDK_INT>=30)assertEquals("Trend MIXED, belum terkonfirmasi",String.valueOf(sample.getStateDescription()));
                TimeframeTrendButton m1=new TimeframeTrendButton(context,"M1");
                m1.setTextSize(11);m1.setIncludeFontPadding(false);m1.setGravity(android.view.Gravity.CENTER);
                m1.setPadding(Math.round(5*density),0,Math.round(5*density),Math.round(18*density));
                m1.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,android.view.View.MeasureSpec.EXACTLY),
                        android.view.View.MeasureSpec.makeMeasureSpec(h,android.view.View.MeasureSpec.EXACTLY));
                m1.layout(0,0,w,h);
                m1.setMinuteForecast("bearish");
                m1.draw(new android.graphics.Canvas(img));
                assertEquals("M1",m1.getText().toString());
                assertEquals("PRED. BEARISH",m1.badgeText());
                assertEquals("M1 directional badge is triangle only","▼",m1.displayBadge());
                assertTrue("M1 forecast badge must fit",m1.badgeFits());
                m1.setMinuteForecast("belum terkonfirmasi");
                assertEquals("PRED. MIXED",m1.badgeText());
                android.util.Log.i("ChartUiTest","M1_MINUTE_FORECAST_BADGE_ISOLATED_VERIFIED");
            }finally{img.recycle();}
            int wide=Math.round(181*density), tall=Math.round(54*density);
            android.graphics.Bitmap cardImage=android.graphics.Bitmap.createBitmap(wide,tall,android.graphics.Bitmap.Config.ARGB_8888);
            try{
                for(String tf:new String[]{"M15","H1","H4","D1"}){
                    TimeframeTrendButton card=new TimeframeTrendButton(context,tf);
                    card.setTextSize(11);card.setIncludeFontPadding(false);card.setGravity(android.view.Gravity.CENTER);
                    card.setPadding(Math.round(5*density),0,Math.round(5*density),Math.round(32*density));
                    card.measure(android.view.View.MeasureSpec.makeMeasureSpec(wide,android.view.View.MeasureSpec.EXACTLY),
                            android.view.View.MeasureSpec.makeMeasureSpec(tall,android.view.View.MeasureSpec.EXACTLY));
                    card.layout(0,0,wide,tall);
                    card.setTrend("bearish");
                    card.setCardOutlook("Tren BEARISH ke 3.668,00","Pred. BULLISH jika 3.674,00→3.681,00",0xFFB9FFCD);
                    card.draw(new android.graphics.Canvas(cardImage));
                    assertEquals(tf,card.getText().toString());
                    assertTrue("Two lines must fit on "+tf,card.badgeFits());
                    if(android.os.Build.VERSION.SDK_INT>=30){
                        String desc=String.valueOf(card.getStateDescription());
                        assertTrue(desc.contains("Tren BEARISH ke 3.668,00"));
                        assertTrue(desc.contains("Pred. BULLISH jika 3.674,00→3.681,00"));
                    }
                }
            }finally{cardImage.recycle();}
            verifyBlinkingTrianglesAndMarquee(context,density);
            android.util.Log.i("ChartUiTest","M15_H1_H4_D1_OUTLOOK_ROWS_VERIFIED");
            android.util.Log.i("ChartUiTest","ALL_12_TIMEFRAME_TREND_BADGES_VERIFIED");
            android.util.Log.i("ChartUiTest","TIMEFRAME_TREND_BACKGROUND_COLORS_VERIFIED");
        });
    }

    private static void verifyCandleTipGlowPixels(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
            float density=context.getResources().getDisplayMetrics().density;
            for(int count:new int[]{20,300}){
                java.util.List<com.xauusdpro99.data.candle.Candle> bars=new java.util.ArrayList<>();
                for(int i=0;i<count;i++){
                    double base=2000+(i%4)*2;
                    boolean bull=i%2==0;
                    bars.add(new com.xauusdpro99.data.candle.Candle("XAUUSD",com.xauusdpro99.data.candle.CandleTimeframe.M1,1790000040000L+i*60000L,base+(bull?0:1),base+2,base-1,base+(bull?1:0),0,0,false,"tip-render fixture",1790000040000L+count*60000L));
                }
                int w=Math.round(480*density),h=Math.round(320*density);
                LiveCandleChartView chart=new LiveCandleChartView(context);
                chart.setData(bars,java.util.Collections.emptyList(),"M1",Double.NaN,Double.NaN);
                chart.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(h,android.view.View.MeasureSpec.EXACTLY));
                chart.layout(0,0,w,h);
                android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
                try{
                    chart.draw(new android.graphics.Canvas(bitmap));
                    org.junit.Assert.assertEquals("Two high/low tip glows per visible bar",count*2,chart.chartTipGlowCount());
                    float left=6*density,right=w-Math.min(156*density,w*.4f),top=20*density,bottom=h-30*density; // 4D chassis footer reserves 30dp; test exact independent plot geometry.
                    float step=(right-left)/count;
                    double lo=1999-9*.08,hi=2008+9*.08;
                    for(int j:new int[]{count/2,count/2+1}){
                        com.xauusdpro99.data.candle.Candle bar=bars.get(j);
                        float x=left+(j+.5f)*step;
                        for(double extreme:new double[]{bar.high,bar.low}){
                            float y=bottom-(float)((extreme-lo)/(hi-lo))*(bottom-top);
                            boolean bright=false;
                            // Check the neutral-white center, allowing antialias blending with the wick in dense views.
                            for(int yy=Math.max(0,(int)y-1);yy<=Math.min(h-1,(int)y+1);yy++)
                                for(int xx=Math.max(0,(int)x-1);xx<=Math.min(w-1,(int)x+1);xx++){
                                    int pixel=bitmap.getPixel(xx,yy);
                                    int r=android.graphics.Color.red(pixel),g=android.graphics.Color.green(pixel),b=android.graphics.Color.blue(pixel);
                                    int min=Math.min(r,Math.min(g,b)),max=Math.max(r,Math.max(g,b));
                                    if(count==20?min>=230&&max-min<=15:min>=150&&max-min<=65)bright=true;
                                }
                            assertTrue("Missing white light on "+(j%2==0?"bullish":"bearish")+" candle tip at "+count+" bars y="+y,bright);
                        }
                    }
                    File debug=new File(outputDirectory(),"debug");
                    assertTrue(debug.isDirectory()||debug.mkdirs());
                    try(java.io.FileOutputStream file=new java.io.FileOutputStream(new File(debug,"candle-tip-glow-"+count+".png"))){
                        assertTrue("Glow evidence capture failed",bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,file));
                    }catch(java.io.IOException ex){throw new AssertionError(ex);}
                    android.util.Log.i("ChartUiTest","CANDLE_TIP_GLOW_PIXELS_VERIFIED bars="+count+" step="+step+" tips="+chart.chartTipGlowCount());
                }finally{bitmap.recycle();}
            }
        });
    }

    private static void assertLevelCounts(LiveCandleChartView chart){
        int total=chart.chartLabelCount(),shown=chart.chartRenderedLabelCount(),hidden=chart.chartOmittedLabelCount();
        org.junit.Assert.assertEquals("Every chart level must be rendered or counted as hidden",total,shown+hidden);
        assertTrue("Chart label row overlap",chart.chartLabelRowsSeparated());
        if(total>0){
            String footer=chart.chartLevelFooter();
            assertTrue("Missing or inaccurate level footer: "+footer,footer.contains(shown+"/"+total)&&footer.contains("TAP"));
        }
    }

    // Use the actual live compact chart and the real label-gutter touch.
    // The dialog captures its own immutable label list when opened, so ongoing
    // live candles cannot invalidate the comparison with the displayed dialog.
    private static void auditCompactLevelDetails(UiDevice device,File debug) throws Exception {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                View view=findChart(a.getWindow().getDecorView());
                if(view instanceof LiveCandleChartView){assertLevelCounts((LiveCandleChartView)view);return;}
            }
            throw new AssertionError("Compact live chart missing");
        });
        int count=chartState()[3];
        if(count==0){
            android.util.Log.i("ChartUiTest","COMPACT_LEVEL_DETAILS_NOT_VERIFIED_NO_ACTUAL_LEVELS");
            return;
        }
        android.graphics.Rect bounds=awaitNativeChartBounds(device);
        assertTrue("Compact level details touch failed",device.click(safeLabelGestureX(bounds),bounds.centerY()));
        assertTrue("Compact level details dialog missing",device.wait(Until.hasObject(By.text("Chart levels")),10000L));
        UiObject2 message=device.wait(Until.findObject(By.res("android","message")),10000L);
        assertTrue("Compact level details text missing",message!=null);
        final java.util.List<String> opened=new java.util.ArrayList<>();
        final String[] openedMessage={""};
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                View view=findChart(a.getWindow().getDecorView());
                if(view instanceof LiveCandleChartView){opened.addAll(((LiveCandleChartView)view).chartOpenedLevelLabels());openedMessage[0]=((LiveCandleChartView)view).chartOpenedLevelMessage();return;}
            }
        });
        assertTrue("Compact opened level snapshot missing",!opened.isEmpty());
        assertTrue("Original level list missing from snapshot",openedMessage[0].startsWith(android.text.TextUtils.join("\n",opened)+"\n\nKeterangan close setiap batas ("));
        org.junit.Assert.assertEquals("Full level and boundary text missing or truncated in dialog",openedMessage[0],message.getText());
        assertTrue("Compact level detail screenshot failed",device.takeScreenshot(new File(debug,"compact_chart_levels.png")));
        device.dumpWindowHierarchy(new File(debug,"compact_chart_levels.xml"));
        // The full text assertion above does not establish that the final line
        // can actually be reached through the platform dialog's scroll view.
        // The snapshot may contain dozens of real zones with two wrapped conditions
        // each. Size the bounded gesture budget from the measured native content,
        // not a fixed number of swipes (43 labels / 208 explicit lines failed #991).
        int[] metrics=levelDialogScrollMetrics();
        assertNotNull("Native chart level dialog metrics unavailable",metrics);
        int budget=Math.min(160,Math.max(24,(int)Math.ceil(metrics[3]/Math.max(1d,metrics[1]*.45d))+8));
        int steps=0,stalled=0;
        android.util.Log.i("ChartUiTest","COMPACT_LEVEL_SCROLL_START labels="+opened.size()+" lines="+metrics[4]+" viewport="+metrics[1]+" remaining="+metrics[3]+" budget="+budget);
        while(metrics[2]!=0&&steps<budget&&stalled<3){
            UiObject2 dialogScroll=device.findObject(By.res("android","scrollView").clazz("android.widget.ScrollView"));
            assertNotNull("Chart level dialog scroll view disappeared",dialogScroll);
            dialogScroll.scroll(androidx.test.uiautomator.Direction.DOWN,.95f);
            android.os.SystemClock.sleep(120);
            int[] next=levelDialogScrollMetrics();
            assertNotNull("Native scroll metrics disappeared",next);
            stalled=next[0]>metrics[0]?0:stalled+1;
            metrics=next;steps++;
            android.util.Log.i("ChartUiTest","COMPACT_LEVEL_SCROLL_PROGRESS step="+steps+" offset="+metrics[0]+" remaining="+metrics[3]+" canDown="+metrics[2]);
        }
        if(metrics[2]!=0||metrics[3]>2){
            device.takeScreenshot(new File(debug,"compact_chart_levels_scroll_failure.png"));
            device.dumpWindowHierarchy(new File(debug,"compact_chart_levels_scroll_failure.xml"));
        }
        assertTrue("Chart level dialog did not reach the end: steps="+steps+" budget="+budget+" remaining="+metrics[3]+" stalled="+stalled,
            metrics[2]==0&&metrics[3]<=2);
        android.util.Log.i("ChartUiTest","COMPACT_LEVEL_SCROLL_END steps="+steps+" lines="+metrics[4]+" remaining="+metrics[3]+" last="+opened.get(opened.size()-1));
        assertTrue("Compact level end screenshot failed",device.takeScreenshot(new File(debug,"compact_chart_levels_end.png")));
        device.dumpWindowHierarchy(new File(debug,"compact_chart_levels_end.xml"));
        click(device,"OK");
        assertTrue("Compact level dialog did not close",device.wait(Until.gone(By.text("Chart levels")),10000L));
        android.util.Log.i("ChartUiTest","COMPACT_LEVEL_DETAILS_VERIFIED count="+opened.size());
    }

    private static int[] levelDialogScrollMetrics(){
        final int[][] out={null};
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                View view=findChart(a.getWindow().getDecorView());
                if(view instanceof LiveCandleChartView){out[0]=((LiveCandleChartView)view).chartOpenedLevelScrollMetrics();return;}
            }
        });
        return out[0];
    }

    private static void verifyNewsParagraphColors(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                try{
                    java.lang.reflect.Field field=MainActivity.class.getDeclaredField("economicNewsSummary");
                    field.setAccessible(true);
                    android.widget.TextView news=(android.widget.TextView)field.get(activity);
                    assertTrue("News summary visible",news.isShown());
                    CharSequence value=news.getText();
                    assertTrue("News paragraph colors are native spans",value instanceof android.text.Spanned);
                    android.text.Spanned styled=(android.text.Spanned)value;
                    java.util.List<Integer> starts=NewsParagraphPalette.paragraphStarts(value.toString());
                    assertTrue("News dashboard text available",!starts.isEmpty());
                    for(int i=0;i<starts.size();i++){
                        int start=starts.get(i),end=i+1<starts.size()?starts.get(i+1):value.length();
                        android.text.style.ForegroundColorSpan[] spans=styled.getSpans(start,end,android.text.style.ForegroundColorSpan.class);
                        assertEquals("One color for entire paragraph "+i,1,spans.length);
                        assertEquals(NewsParagraphPalette.colorForParagraph(i),spans[0].getForegroundColor());
                        assertEquals(start,styled.getSpanStart(spans[0]));
                        assertEquals(end,styled.getSpanEnd(spans[0]));
                    }
                    android.util.Log.i("NewsUiTest","NEWS_PARAGRAPH_COLORS_VERIFIED paragraphs="+starts.size());
                    return;
                }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
            }
            throw new AssertionError("News activity was not resumed");
        });
    }

    private static void verifyIndicatorRowColors(UiDevice device){
        assertTrue("Indicator rows not loaded",device.wait(Until.hasObject(By.pkg(PACKAGE).clazz("android.widget.TextView").textContains("RSI14=")),20000L));
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                try{
                    java.lang.reflect.Field field=MainActivity.class.getDeclaredField("indicatorSummary");
                    field.setAccessible(true);
                    android.widget.TextView indicator=(android.widget.TextView)field.get(activity);
                    assertTrue("Indicator text visible",indicator.isShown());
                    CharSequence value=indicator.getText();
                    assertTrue("Indicator text retains native color spans",value instanceof android.text.Spanned);
                    android.text.Spanned styled=(android.text.Spanned)value;
                    int start=0,rows=0;
                    int section=0;
                    java.util.List<String> expected=new java.util.ArrayList<>();
                    for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values())expected.add(tf.name());
                    java.util.List<java.util.List<String>> summaries=java.util.Arrays.asList(new java.util.ArrayList<>(),new java.util.ArrayList<>(),new java.util.ArrayList<>());
                    while(start<styled.length()){
                        int newline=styled.toString().indexOf('\n',start);
                        int end=newline<0?styled.length():newline;
                        if(end>start){
                            String row=styled.subSequence(start,end).toString();
                            android.text.style.ForegroundColorSpan[] spans=styled.getSpans(start,end,android.text.style.ForegroundColorSpan.class);
                            assertEquals("Exactly one color for row "+row,1,spans.length);
                            assertEquals(IndicatorRowPalette.colorForLine(row),spans[0].getForegroundColor());
                            assertEquals(start,styled.getSpanStart(spans[0]));
                            assertEquals(end,styled.getSpanEnd(spans[0]));
                            rows++;
                            if(row.startsWith("AUDIT KUALITAS OHLC"))section=1;
                            if(row.startsWith("MATRIKS KESELARASAN 12 TIMEFRAME"))section=2;
                            if(row.matches("^(M1|M2|M3|M5|M15|M30|H1|H4|H8|H12|D1|W1) \\|.*"))summaries.get(section).add(row.substring(0,row.indexOf(" |")));
                        }
                        start=end+1;
                    }
                    assertEquals("All 12 indicator summaries",expected,summaries.get(0));
                    assertEquals("All 12 OHLC quality summaries",expected,summaries.get(1));
                    assertEquals("All 12 alignment summaries",expected,summaries.get(2));
                    assertTrue("All eight rows per timeframe",rows>=12*8+2);
                    android.util.Log.i("IndicatorUiTest","INDICATOR_ROW_COLORS_12_TIMEFRAMES_VERIFIED rows="+rows);
                    return;
                }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
            }
            throw new AssertionError("Indicator activity was not resumed");
        });
    }

    private static void verifyBaimHeaderAndQuotePrivacy(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            boolean found=false;
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                BaimHeaderView header=(BaimHeaderView)activity.getWindow().getDecorView().findViewWithTag("BAIM_BRAND_HEADER");
                assertNotNull("BAIM PRO animated header",header);
                assertTrue("Header visible",header.isShown()&&header.getWidth()>0&&header.getHeight()>0);
                try{
                    java.lang.reflect.Field priceField=MainActivity.class.getDeclaredField("price");
                    priceField.setAccessible(true);
                    MetallicLivePriceView price=(MetallicLivePriceView)priceField.get(activity);
                    java.lang.reflect.Field chartField=MainActivity.class.getDeclaredField("chartView");
                    chartField.setAccessible(true);
                    LiveCandleChartView chart=(LiveCandleChartView)chartField.get(activity);
                    java.lang.reflect.Field fontField=MainActivity.class.getDeclaredField("orbitronFont");
                    fontField.setAccessible(true);
                    assertTrue("Robotic actual price display visible",price.isShown()&&price.getWidth()>0);
                    org.junit.Assert.assertSame("Original Orbitron display font",fontField.get(activity),price.getTypeface());
                    assertEquals("Large quote and validated large-price direction stay synchronized",chart.largeLivePriceColor(),price.directionColor());
                    android.util.Log.i("ChartUiTest","ACTUAL_METALLIC_LIVE_PRICE_ROBOTIC_DIRECTION_VERIFIED");
                }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
                assertEquals("Exact accessible branding and Arabic",BaimHeaderView.BRAND+" • "+BaimHeaderView.SUBTITLE+" • "+BaimHeaderView.SHOLAWAT,header.getContentDescription().toString());
                assertTrue("Approved mixed-color robotic logo resource loaded",header.hasApprovedArtwork());
                assertTrue("Approved titanium and gold Arabic resource loaded",header.hasApprovedSholawatArtwork());
                assertTrue("Header uses static robotic frame",((android.view.View)header.getParent()).getBackground() instanceof RoboticFrameDrawable);
                android.graphics.RectF logo=header.brandArtworkBounds(),o=header.starGlyphBounds(),track=header.runningTextTrack();
                assertTrue("Logo and full-width subtitle fit header",logo.width()>0&&logo.height()>0&&logo.left>=0&&logo.top>=0&&logo.right<=header.getWidth()&&logo.bottom<=header.getHeight());
                assertTrue("O counter inside approved artwork",logo.contains(o));
                assertTrue("Star fitted within O glyph",o.width()>0&&o.height()>0&&header.starRadius()>0&&2*header.starRadius()<Math.min(o.width(),o.height()));
                assertTrue("Reserved gap after BAIM PRO",!track.isEmpty()&&track.left>logo.right);
                assertTrue("Sholawat enters at right border and fully exits at left border",header.runningTextWidth()>0
                        &&Math.abs(header.runningStartX()-track.right)<=1
                        &&Math.abs(header.runningEndX()+header.runningTextWidth()-track.left)<=1);
                assertTrue("Logo is smaller and raised with subtitle clearance",logo.height()<=header.getHeight()*.66f+1&&logo.bottom<header.getHeight()*.85f+1);
                assertTrue("Arabic artwork is raised and fully inside its panel",header.runningTextTop()>=track.top-1&&header.runningTextBottom()<=track.bottom+1&&header.runningTextBottom()<header.getHeight()-2);
                try{
                    android.widget.TextView automatic=(android.widget.TextView)activity.getWindow().getDecorView().findViewWithTag("HEADER_AUTOMATIC_BADGE");
                    assertNotNull("AUTOMATIC robotic badge",automatic);
                    assertEquals("AUTOMATIC",automatic.getText().toString());
                    assertTrue("Badge is a visible static robotic card",automatic.isShown()&&automatic.getWidth()>0&&automatic.getHeight()>0&&automatic.getBackground() instanceof RoboticFrameDrawable);
                    java.lang.reflect.Field clockField=MainActivity.class.getDeclaredField("digitalClock");
                    clockField.setAccessible(true);
                    android.widget.TextView clock=(android.widget.TextView)clockField.get(activity);
                    org.junit.Assert.assertSame("Badge remains within the date/time panel",clock.getParent(),automatic.getParent());
                    int[] badgeAt=new int[2],clockAt=new int[2];
                    automatic.getLocationOnScreen(badgeAt);clock.getLocationOnScreen(clockAt);
                    assertTrue("Badge does not overlap the date/time",badgeAt[0]+automatic.getWidth()<=clockAt[0]);
                    assertTrue("Clock retains visible date/time area",clock.isShown()&&clock.getWidth()>0&&clock.getHeight()>0);
                    assertEquals("Centered date/time in its own card",android.view.Gravity.CENTER_HORIZONTAL,clock.getGravity()&android.view.Gravity.HORIZONTAL_GRAVITY_MASK);
                    assertEquals("Vertically centered date/time",android.view.Gravity.CENTER_VERTICAL,clock.getGravity()&android.view.Gravity.VERTICAL_GRAVITY_MASK);
                    assertEquals("Symmetric clock vertical inset",clock.getPaddingTop(),clock.getPaddingBottom());
                    java.lang.reflect.Field zoneField=MainActivity.class.getDeclaredField("zoneCompact");
                    zoneField.setAccessible(true);
                    android.widget.TextView zone=(android.widget.TextView)zoneField.get(activity);
                    assertNotNull("Native zone footer retained",zone);
                    assertEquals("Zone footer retains native detail tap","ZONE_POSITION_DETAILS",zone.getContentDescription().toString());
                    if(zone.getText().toString().contains("TIDAK LIVE")){
                        assertEquals("Unavailable quote never implies a direction",0xFFFFD166,zone.getCurrentTextColor());
                        android.util.Log.i("ChartUiTest","ZONE_FOOTER_STALE_NEUTRAL_VERIFIED");
                    }
                    assertTrue("Badge fits inside existing clock panel height",automatic.getHeight()<clock.getHeight());
                    assertTrue("Header date and time use styled native text",clock.getText() instanceof android.text.Spanned);
                    android.text.Spanned clockText=(android.text.Spanned)clock.getText();
                    int lineBreak=clockText.toString().indexOf('\n');
                    assertTrue("WIB time is above date",lineBreak>0&&clockText.subSequence(0,lineBreak).toString().matches("\\d{2}:\\d{2}:\\d{2} WIB")&&clockText.subSequence(lineBreak+1,clockText.length()).toString().matches("\\d{2} .+ \\d{4}"));
                    android.text.style.ForegroundColorSpan[] timeColors=clockText.getSpans(0,lineBreak,android.text.style.ForegroundColorSpan.class);
                    android.text.style.ForegroundColorSpan[] dateColors=clockText.getSpans(lineBreak+1,clockText.length(),android.text.style.ForegroundColorSpan.class);
                    assertEquals("Date has one color",1,dateColors.length);
                    assertEquals("Date is neon blue",0xFF36BFFF,dateColors[0].getForegroundColor());
                    assertEquals("WIB time has one color",1,timeColors.length);
                    assertEquals("WIB time is pure white",0xFFFFFFFF,timeColors[0].getForegroundColor());
                    MainActivity.HeaderTimeWeightSpan[] weight=clockText.getSpans(0,clockText.length(),MainActivity.HeaderTimeWeightSpan.class);
                    assertEquals("Only one extra bold span",1,weight.length);
                    assertEquals("Extra weight starts at time, not date",0,clockText.getSpanStart(weight[0]));
                    assertEquals("Extra weight covers full time line",lineBreak,clockText.getSpanEnd(weight[0]));
                    android.text.TextPaint measure=new android.text.TextPaint(clock.getPaint());
                    android.text.TextPaint draw=new android.text.TextPaint(clock.getPaint());
                    measure.setFakeBoldText(false);draw.setFakeBoldText(false);
                    weight[0].updateMeasureState(measure);weight[0].updateDrawState(draw);
                    assertTrue("Time weight affects both measurement and drawing",measure.isFakeBoldText()&&draw.isFakeBoldText());
                    android.util.Log.i("ChartUiTest","HEADER_BLUE_DATE_WHITE_BOLD_TIME_VERIFIED");
                    for(String name:new String[]{"source","timestamp"}){
                        java.lang.reflect.Field f=MainActivity.class.getDeclaredField(name);
                        f.setAccessible(true);
                        android.widget.TextView hidden=(android.widget.TextView)f.get(activity);
                        assertNotNull("Quote diagnostic retained "+name,hidden);
                        assertTrue("Quote diagnostic must not be shown on the live header "+name,hidden.getParent()==null&&!hidden.isShown());
                    }
                    java.lang.reflect.Field tickerField=MainActivity.class.getDeclaredField("timestampTicker");
                    tickerField.setAccessible(true);
                    TimestampTickerView ticker=(TimestampTickerView)tickerField.get(activity);
                    java.lang.reflect.Field receivedField=MainActivity.class.getDeclaredField("latestQuoteReceivedAtMs");
                    receivedField.setAccessible(true);
                    long receivedAt=receivedField.getLong(activity);
                    boolean fixedPredictions=activity.getWindow().getDecorView().findViewWithTag("FIXED_PREDICTION_ROW")!=null;
                    if(fixedPredictions)assertTrue("Removed running date only from replaced landscape row",ticker.getParent()==null&&!ticker.isShown());
                    else{
                        assertTrue("Fixed one-line timestamp ticker remains in other layouts",ticker.isShown()&&ticker.getWidth()>0&&ticker.getHeight()>0);
                        assertTrue("Metallic gold date ticker paint",ticker.hasMetallicGoldPaint());
                    }
                    assertEquals("Actual received WIB date, weton, lunar date and Hijri year still retained",
                            JavaneseDate.formatTickerReceivedAt(receivedAt),ticker.dateLine());
                    assertTrue("No slash in date ticker",!ticker.dateLine().contains("/"));
                    if(!"—".equals(ticker.dateLine()))assertTrue("Weton in parentheses",ticker.dateLine().contains(" (")&&ticker.dateLine().contains(") - "));
                    android.util.Log.i("ChartUiTest","GOLD_METALLIC_WETON_TIMESTAMP_TICKER_VERIFIED");
                    java.lang.reflect.Field statusField=MainActivity.class.getDeclaredField("status");
                    statusField.setAccessible(true);
                    android.widget.TextView status=(android.widget.TextView)statusField.get(activity);
                    java.lang.reflect.Field pulsingField=MainActivity.class.getDeclaredField("liveStatusPulsing");
                    pulsingField.setAccessible(true);
                    boolean pulse=pulsingField.getBoolean(activity);
                    if(pulse){
                        assertEquals("Exactly four spaces after LIVE, no separators or ellipses","LIVE    Background Monitoring",status.getText().toString());
                        assertTrue("Live label uses styled text",status.getText() instanceof android.text.Spanned);
                        android.text.Spanned styled=(android.text.Spanned)status.getText();
                        MainActivity.LivePulseSpan[] spans=styled.getSpans(0,styled.length(),MainActivity.LivePulseSpan.class);
                        assertEquals("Exactly one blinking span",1,spans.length);
                        assertEquals("Only LIVE blinking start",0,styled.getSpanStart(spans[0]));
                        assertEquals("Only LIVE blinking end",4,styled.getSpanEnd(spans[0]));
                    }
                    for(String name:new String[]{"bidAsk","status"}){
                        java.lang.reflect.Field f=MainActivity.class.getDeclaredField(name);
                        f.setAccessible(true);
                        android.widget.TextView visible=(android.widget.TextView)f.get(activity);
                        assertTrue("Live quote remains visible and opens detail "+name,visible.isShown()&&visible.isClickable());
                        assertEquals("Quote text centered horizontally "+name,
                                android.view.Gravity.CENTER_HORIZONTAL,
                                visible.getGravity()&android.view.Gravity.HORIZONTAL_GRAVITY_MASK);
                    }
                    if(activity.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE){
                        java.lang.reflect.Field buttonsField=MainActivity.class.getDeclaredField("timeframeButtons");
                        buttonsField.setAccessible(true);
                        java.util.Map<?,?> buttons=(java.util.Map<?,?>)buttonsField.get(activity);
                        View normal=(View)buttons.get(com.xauusdpro99.data.candle.CandleTimeframe.M1);
                        assertNotNull("Regular M1 timeframe card",normal);
                        int[] tfLocation=new int[2];normal.getLocationOnScreen(tfLocation);
                        for(String tag:new String[]{"CHART_REFRESH_QUOTE","CHART_REFRESH_OHLC"}){
                            View refresh=activity.getWindow().getDecorView().findViewWithTag(tag);
                            assertNotNull("Refresh control "+tag,refresh);
                            assertTrue("Refresh control still visible and clickable "+tag,refresh.isShown()&&refresh.isClickable());
                            int[] refreshLocation=new int[2];refresh.getLocationOnScreen(refreshLocation);
                            assertTrue("Refresh top aligned with normal timeframe "+tag+" refreshY="+refreshLocation[1]+" tfY="+tfLocation[1],
                                    Math.abs(refreshLocation[1]-tfLocation[1])<=1);
                            assertEquals("Equal refresh/timeframe card heights "+tag,normal.getHeight(),refresh.getHeight());
                        }
                    }
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                found=true;
            }
            assertTrue("MainActivity resumed for BAIM header audit",found);
        });
        verifyRoboticFramePixels();
        android.util.Log.i("ChartUiTest","BAIM_HEADER_O_STAR_SEPARATE_ARABIC_TRACK_PRIVATE_QUOTE_DETAILS_VERIFIED");
        android.util.Log.i("ChartUiTest","QUOTE_TEXT_CENTERED_REFRESH_TIMEFRAME_AXIS_VERIFIED");
        android.util.Log.i("ChartUiTest","HEADER_AUTOMATIC_ROBOTIC_BADGE_WITHIN_CLOCK_PANEL_VERIFIED");
    }

    private static void verifyRoboticFramePixels(){
        android.graphics.Bitmap a=android.graphics.Bitmap.createBitmap(120,48,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(120,48,android.graphics.Bitmap.Config.ARGB_8888);
        try{
            RoboticFrameDrawable frame=new RoboticFrameDrawable(1f,0xFF28A9FF,0xFF123D70,0xFF071D42);
            frame.setBounds(0,0,120,48);
            frame.draw(new android.graphics.Canvas(a));
            frame.draw(new android.graphics.Canvas(b));
            assertEquals("Chamfer leaves corner unpainted",0,android.graphics.Color.alpha(a.getPixel(0,0)));
            // The outer metallic chassis is now gold for every panel; the
            // interior still carries the original blue/green/red semantic color.
            int gold=a.getPixel(60,1),sidewall=a.getPixel(60,45),glass=a.getPixel(60,24);
            assertTrue("Thick gold highlight visible",android.graphics.Color.red(gold)>190
                    &&android.graphics.Color.green(gold)>120
                    &&android.graphics.Color.red(gold)>android.graphics.Color.blue(gold));
            assertTrue("Separate darker bottom extrusion",android.graphics.Color.red(gold)
                    -android.graphics.Color.red(sidewall)>35);
            assertTrue("Colored glass face remains blue",android.graphics.Color.blue(glass)
                    >android.graphics.Color.red(glass)&&android.graphics.Color.blue(glass)>android.graphics.Color.green(glass));
            assertTrue("Native frame is static across draws",a.sameAs(b));
            android.graphics.Rect p=new android.graphics.Rect();
            assertFalse("Frame must not add layout padding",frame.getPadding(p));
            int untouched=0xFF772288;
            b.eraseColor(untouched);
            RoboticFrameDrawable.outline(new android.graphics.Canvas(b),
                    new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),new android.graphics.Path(),
                    0f,0f,120f,48f,1f,0xFFFFC107,255);
            assertEquals("Chart outline cannot paint over plot center",untouched,b.getPixel(60,24));
        }finally{a.recycle();b.recycle();}
        android.util.Log.i("ChartUiTest","ROBOTIC_FRAME_CHAMFER_STATIC_NO_LAYOUT_PADDING_NO_CHART_FILL_VERIFIED");
    }

    private static void verifyFixedPredictionRow(MainActivity owner){
        View decor=owner.getWindow().getDecorView();
        android.widget.LinearLayout row=(android.widget.LinearLayout)decor.findViewWithTag("FIXED_PREDICTION_ROW");
        assertNotNull("Five-panel prediction row",row);
        assertEquals("Exactly five prediction cards",5,row.getChildCount());
        String[] frames={"M1","M5","M15","H1","H4"};
        int width=-1,height=-1,total=0;
        for(int i=0;i<frames.length;i++){
            String frame=frames[i];
            View card=row.getChildAt(i);
            assertEquals("Fixed frame order","PRED_PANEL_"+frame,card.getTag());
            assertTrue("Every forecast card remains native and clickable",card.isShown()&&card.isClickable());
            assertTrue("Retained raised robotic frame",hasRaisedFrame(card.getBackground()));
            assertTrue("Prediction card width is positive",card.getWidth()>0);
            if(width<0){width=card.getWidth();height=card.getHeight();}
            assertTrue("Equal prediction card widths, pixel rounding only",Math.abs(width-card.getWidth())<=1);
            assertEquals("Equal card height",height,card.getHeight());
            total+=card.getWidth();
            android.widget.TextView title=(android.widget.TextView)card.findViewWithTag("PRED_TITLE_"+frame);
            ForecastMarqueeView body=(ForecastMarqueeView)card.findViewWithTag("PRED_BODY_"+frame);
            assertNotNull(title);assertNotNull(body);
            assertEquals("Exact static title","PRED."+frame,title.getText().toString());
            float density=owner.getResources().getDisplayMetrics().density;
            assertTrue("Static title and scrolling track are inset inside both gold bevels",title.getTop()>=Math.round(3*density)&&
                    body.getLeft()>=Math.round(8*density)&&body.getRight()<=card.getWidth()-Math.round(8*density)&&
                    body.getBottom()<=card.getHeight()-Math.round(6*density)+1);
            boolean shortRow=owner.getResources().getConfiguration().screenHeightDp<=420;
            float expectedSize=android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,shortRow?11:12,owner.getResources().getDisplayMetrics());
            assertEquals("Larger forecast track font",expectedSize,body.getTextSize(),.1f);
            assertTrue("Bold running forecast text",body.getTypeface().isBold());
            assertTrue("Fixed full text track is readable and contained",body.isShown()&&body.getWidth()>0&&body.getHeight()>0&&
                    body.getTop()>=title.getBottom()&&body.getBottom()<=card.getHeight()-card.getPaddingBottom()+1);
            assertEquals(1,body.getMaxLines());assertEquals(1,body.getMinLines());
        }
        assertEquals("Five panels occupy original full row",row.getWidth(),total);
        android.util.Log.i("ChartUiTest","FIVE_EQUAL_FIXED_NATIVE_PREDICTION_CARDS_VERIFIED");
    }

    private static void verifyBlinkingTrianglesAndMarquee(Context context,float density){
        int w=Math.round(74*density),h=Math.round(40*density);
        android.graphics.Bitmap pixels=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
        try{
            for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values()){
                TimeframeTrendButton button=new TimeframeTrendButton(context,tf.name());
                button.setCompactDashboard(true);
                button.setTextSize(10);button.setIncludeFontPadding(false);button.setGravity(android.view.Gravity.CENTER);
                button.setPadding(Math.round(3*density),0,Math.round(3*density),Math.round(17*density));
                button.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
                button.layout(0,0,w,h);
                int cx=w/2,baseline=Math.round(30*density),top=Math.round(baseline-8*density);
                int outerX=cx+Math.round(3*density);
                for(boolean up:new boolean[]{true,false}){
                    if(tf==com.xauusdpro99.data.candle.CandleTimeframe.M1)button.setMinuteForecast(up?"bullish":"bearish");
                    else button.setTrend(up?"bullish":"bearish");
                    pixels.eraseColor(0);
                    button.drawStatusAt(new android.graphics.Canvas(pixels),baseline,0);
                    int bright=pixels.getPixel(cx,(baseline+top)/2);
                    assertEquals("Filled triangle actual bright pixel "+tf,up?0xFF56EF72:0xFFFF657B,bright);
                    int broad=pixels.getPixel(outerX,up?baseline-Math.max(1,Math.round(density)):top+Math.max(1,Math.round(density)));
                    int narrow=pixels.getPixel(outerX,up?top+Math.max(1,Math.round(density)):baseline-Math.max(1,Math.round(density)));
                    assertTrue("Triangle geometry points in correct direction "+tf,android.graphics.Color.alpha(broad)>180&&android.graphics.Color.alpha(narrow)<90);
                    pixels.eraseColor(0);button.drawStatusAt(new android.graphics.Canvas(pixels),baseline,600);
                    int dim=android.graphics.Color.alpha(pixels.getPixel(cx,(baseline+top)/2));
                    assertTrue("Real blink dims the filled triangle "+tf,dim>0&&dim<100);
                }
                button.setTrend("sideways");assertEquals("SIDWAY",button.displayBadge());assertEquals(0xFFFFD166,button.badgeColor());
                button.setTrend("belum terkonfirmasi");assertEquals("MIXED",button.displayBadge());assertEquals(0xFFFFD166,button.badgeColor());
                String[] grades={"potensi bullish","potensi bearish","mixed","bukti kurang","data belum cukup"};
                String[] badges={"POT. ▲","POT. ▼","MIXED","BUKTI KRG","DATA KRG"};
                int[] gradeColors={0xFF56EF72,0xFFFF657B,0xFFFFD166,0xFFFFD166,0xFFFFD166};
                for(int j=0;j<grades.length;j++){
                    button.setTrend(grades[j]);
                    pixels.eraseColor(0);
                    button.draw(new android.graphics.Canvas(pixels));
                    assertEquals(tf+" distinct grade",badges[j],button.displayBadge());
                    assertEquals(tf+" grade color",gradeColors[j],button.badgeColor());
                    assertEquals(tf+" original tap label",tf.name(),button.getText().toString());
                    assertFalse("Potential never uses the confirmed direction triangle",button.directional());
                    assertTrue(tf+" grade badge must fit",button.badgeFits());
                }
            }
        }finally{pixels.recycle();}
        ForecastMarqueeView body=new ForecastMarqueeView(context);
        body.setTextSize(10);body.setTextColor(0xFF56EF72);
        String sample="TEST ONLY • scrolling forecast sample";
        body.setText(sample);
        int bw=Math.round(100*density),bh=Math.round(16*density);
        body.measure(View.MeasureSpec.makeMeasureSpec(bw,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(bh,View.MeasureSpec.EXACTLY));
        body.layout(0,0,bw,bh);
        android.graphics.Bitmap first=android.graphics.Bitmap.createBitmap(bw+4,bh,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Bitmap second=android.graphics.Bitmap.createBitmap(bw+4,bh,android.graphics.Bitmap.Config.ARGB_8888);
        try{
            body.drawTrack(new android.graphics.Canvas(first),sample,0);
            body.drawTrack(new android.graphics.Canvas(second),sample,500);
            assertTrue("Actual native forecast pixels move over time",!first.sameAs(second));
            assertTrue("Marquee moves leftward",ForecastMarqueeView.offsetAt(500,25,100)<ForecastMarqueeView.offsetAt(0,25,100));
            assertEquals("Short or long phrases never crowd the same panel with duplicates",205f,ForecastMarqueeView.trackPeriod(100f,81f,24f),0f);
            for(int y=0;y<bh;y++)assertEquals("Marquee never paints outside card",0,second.getPixel(bw+1,y));
            assertEquals("Full text remains accessible",sample,body.getText().toString());
        }finally{first.recycle();second.recycle();}
        android.util.Log.i("ChartUiTest","BLINKING_TRIANGLES_ALL_12_SIDWAY_MIXED_YELLOW_AND_FORECAST_MARQUEE_VERIFIED");
        android.util.Log.i("ChartUiTest","GRADED_TREND_BADGES_ALL_12_VERIFIED");
    }

    private static void verifyM1ForecastPanelBounds(UiDevice device){
        verifyBaimHeaderAndQuotePrivacy();
        UiObject2 box=device.wait(Until.findObject(By.desc("LIVE_M1_FORECAST_PANEL")),10000L);
        UiObject2 strip=device.wait(Until.findObject(By.desc("CHART_TIMEFRAME_NAVIGATION")),10000L);
        assertNotNull("M1 landscape panel missing",box);
        assertNotNull("Timeframe controls missing",strip);
        android.graphics.Rect panel=box.getVisibleBounds(),controls=strip.getVisibleBounds();
        // Fixed wide landscape row uses five equal native cards. Legacy narrow
        // landscape retains its previous single M1 panel and width requirement.
        java.util.concurrent.atomic.AtomicBoolean fixedRow=new java.util.concurrent.atomic.AtomicBoolean();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(a instanceof MainActivity&&a.getWindow().getDecorView().findViewWithTag("FIXED_PREDICTION_ROW")!=null){
                    verifyFixedPredictionRow((MainActivity)a);fixedRow.set(true);
                }
            }
        });
        assertTrue("Forecast panel too narrow",panel.width()>=device.getDisplayWidth()/(fixedRow.get()?6:4));
        assertTrue("Forecast panel must remain above timeframe buttons",panel.bottom<=controls.top);
        UiObject2 chart=device.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),10000L);
        assertNotNull("Candle chart missing below forecast header",chart);
        android.graphics.Rect chartBounds=chart.getVisibleBounds();
        assertTrue("Forecast header must leave a usable chart below timeframe buttons",
            chartBounds.top>=controls.bottom&&chartBounds.height()>=device.getDisplayHeight()/8);
        // Verify the production layout contract, not just a chance screenshot:
        // live forecast/quote text may change from one line to two at minute rollover.
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            boolean found=false;
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                try{
                    java.lang.reflect.Field field=MainActivity.class.getDeclaredField("m1ForecastPanelText");
                    field.setAccessible(true);
                    android.widget.TextView forecast=(android.widget.TextView)field.get(activity);
                    assertNotNull("Forecast body",forecast);
                    int lines=forecast instanceof ForecastMarqueeView?1:2;
                    assertEquals("Fixed forecast body minimum lines",lines,forecast.getMinLines());
                    assertEquals("Fixed forecast body maximum lines",lines,forecast.getMaxLines());
                    android.view.View forecastBox=(android.view.View)forecast.getParent();
                    float density=activity.getResources().getDisplayMetrics().density;
                    int shift=Math.round(2*density),oldInset=Math.round(4*density);
                    if(forecast instanceof ForecastMarqueeView){
                        boolean shortRow=activity.getResources().getConfiguration().screenHeightDp<=420;
                        assertEquals("M1 text inside upper glass bevel",Math.round((shortRow?3:4)*density),forecastBox.getPaddingTop());
                        assertEquals("M1 text raised by 2dp inside lower glass bevel",Math.round((shortRow?6:7)*density),forecastBox.getPaddingBottom());
                    }else{
                        assertTrue("M1 text lowered 2dp without adding vertical space",forecastBox.getPaddingTop()==shift||forecastBox.getPaddingTop()==oldInset+shift);
                        assertEquals("M1 lower inset preserves total panel space",oldInset-shift,forecastBox.getPaddingBottom());
                    }
                    assertTrue("Forecast body remains within panel content",forecast.getTop()>=forecastBox.getPaddingTop()&&forecast.getBottom()<=forecastBox.getHeight()-forecastBox.getPaddingBottom()+1);
                    android.util.Log.i("ChartUiTest","M1_FORECAST_TEXT_LOWERED_WITHOUT_PANEL_RESIZE_VERIFIED");
                    int expected=activity.getResources().getConfiguration().screenWidthDp<=720?2:1;
                    for(String name:new String[]{"bidAsk","source","timestamp"}){
                        java.lang.reflect.Field meta=MainActivity.class.getDeclaredField(name);
                        meta.setAccessible(true);
                        android.widget.TextView detail=(android.widget.TextView)meta.get(activity);
                        assertEquals("Fixed metadata minimum lines "+name,expected,detail.getMinLines());
                        assertEquals("Fixed metadata maximum lines "+name,expected,detail.getMaxLines());
                    }
                    java.lang.reflect.Field statusField=MainActivity.class.getDeclaredField("status");
                    statusField.setAccessible(true);
                    android.widget.TextView fixedStatus=(android.widget.TextView)statusField.get(activity);
                    assertEquals("Status line count fixed",1,fixedStatus.getMinLines());
                    assertEquals("Status line count fixed",1,fixedStatus.getMaxLines());
                    found=true;
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
            }
            assertTrue("Resumed MainActivity for stable quote row",found);
        });
        android.util.Log.i("ChartUiTest","M1_QUOTE_ROW_LINE_COUNTS_FIXED");
        android.util.Log.i("ChartUiTest","M1_PRICE_FORECAST_PANEL_LAYOUT_VERIFIED width="+device.getDisplayWidth());
    }

    private static boolean compactNotificationLabelFullyVisible() {
        final boolean[] visible={false};
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                try{
                    java.lang.reflect.Field field=MainActivity.class.getDeclaredField("primaryPageButtons");
                    field.setAccessible(true);
                    android.widget.Button[] buttons=(android.widget.Button[])field.get(activity);
                    android.widget.Button button=buttons[5];
                    assertEquals("Notification label preserved","NOTIFICATIONS",button.getText().toString());
                    android.text.Layout layout=button.getLayout();
                    if(layout==null)return;
                    assertEquals("Compact notification label must be one line",1,layout.getLineCount());
                    assertEquals("Compact notification label must not be ellipsized",0,layout.getEllipsisCount(0));
                    assertEquals("Compact notification label must not be truncated",button.length(),layout.getLineEnd(0));
                    assertTrue("Notification text must fit inside compound padding",
                            layout.getLineWidth(0)<=button.getWidth()-button.getCompoundPaddingLeft()
                                    -button.getCompoundPaddingRight()+1f);
                    android.graphics.Rect shown=new android.graphics.Rect();
                    visible[0]=button.getGlobalVisibleRect(shown)&&shown.width()>=button.getWidth()-1
                            &&shown.height()>=button.getHeight()-1;
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                break;
            }
        });
        return visible[0];
    }

    private static void verifyCompactSixPageNavigation(UiDevice device,File output,String[] pages,boolean verifyM1Panel) throws Exception {
        String originalSize=device.executeShellCommand("wm size");
        String originalDensity=device.executeShellCommand("wm density");
        java.util.regex.Matcher sizeOverride=java.util.regex.Pattern.compile("Override size: (\\d+x\\d+)").matcher(originalSize);
        java.util.regex.Matcher densityOverride=java.util.regex.Pattern.compile("Override density: (\\d+)").matcher(originalDensity);
        String restoreSize=sizeOverride.find()?sizeOverride.group(1):"reset";
        String restoreDensity=densityOverride.find()?densityOverride.group(1):"reset";
        Throwable captureFailure=null;
        try{
            android.util.Log.i("ChartUiTest","COMPACT_DISPLAY_CHANGE_BEGIN");
            device.executeShellCommand("wm density 160");
            device.executeShellCommand("wm size 480x640");
            launchApp(device,false);
            long deadline=android.os.SystemClock.elapsedRealtime()+30000L;
            while((device.getDisplayWidth()!=640||device.getDisplayHeight()!=480)&&android.os.SystemClock.elapsedRealtime()<deadline){
                Thread.sleep(500);
            }
            assertTrue("Compact 4:3 display not applied: "+device.getDisplayWidth()+"x"+device.getDisplayHeight(),device.getDisplayWidth()==640&&device.getDisplayHeight()==480);
            if(verifyM1Panel)verifyM1ForecastPanelBounds(device);
            File compact=new File(output,"compact-4x3");
            assertTrue("Cannot create compact evidence directory",compact.isDirectory()||compact.mkdirs());
            android.util.Log.i("ChartUiTest","COMPACT_CAPTURE_BEGIN");
            // Isolate layout evidence from transient System UI banners; restore the emulator setting on exit.
            try (HeadsUpIsolation isolation = new HeadsUpIsolation(device)) {
                captureAllPages(device,compact,"landscape",false,pages);
            }
            android.util.Log.i("ChartUiTest","COMPACT_HEADS_UP_ISOLATION_RESTORED");
            android.util.Log.i("ChartUiTest","COMPACT_CAPTURE_END");
            assertScreenshots(compact,"landscape",pages);
            for(String page:pages){
                android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();
                bounds.inJustDecodeBounds=true;
                android.graphics.BitmapFactory.decodeFile(new File(compact,"landscape_"+page.toLowerCase().replace(' ','_')+".png").getAbsolutePath(),bounds);
                assertTrue("Compact screenshot dimensions incorrect for "+page,bounds.outWidth==640&&bounds.outHeight==480);
            }
            android.util.Log.i("ChartUiTest","Compact pages verified at 640x480 px, 160 dpi: "+java.util.Arrays.toString(pages));
        }catch(Exception | AssertionError error){
            captureFailure=error;
            throw error;
        }finally{
            android.util.Log.i("ChartUiTest","COMPACT_DISPLAY_RESTORE_BEGIN");
            try{
                device.executeShellCommand("wm size "+restoreSize);
                device.executeShellCommand("wm density "+restoreDensity);
                awaitOrientation(device,false);
            }catch(Exception | AssertionError cleanup){
                if(captureFailure==null)throw cleanup;
                captureFailure.addSuppressed(cleanup);
            }
        }
    }

    private static UiDevice device() {
        return UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
    }

    private static File outputDirectory() {
        // Use the instrumentation package's private cache. ExternalFilesDir may be null on
        // headless API-34 TCG emulators; private cache is always writable by the test UID.
        // The CI script exports this directory with run-as after instrumentation completes.
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File cache = context.getCacheDir();
        if (cache == null || (!cache.isDirectory() && !cache.mkdirs())) {
            throw new AssertionError("Instrumentation cache directory is unavailable: " + cache);
        }
        File output = new File(cache, "ui-screenshots");
        if (!output.isDirectory() && !output.mkdirs()) {
            throw new AssertionError("Cannot create writable screenshot directory: " + output
                + "; cache=" + cache + "; exists=" + cache.exists()
                + "; writable=" + cache.canWrite());
        }
        if (!output.isDirectory() || !output.canWrite()) {
            throw new AssertionError("Screenshot directory is not writable: " + output);
        }
        return output;
    }

    private static void launchApp(UiDevice device, boolean portrait) throws Exception {
        device.pressHome();
        if (portrait) device.setOrientationPortrait();
        else device.setOrientationLandscape();
        device.executeShellCommand("pm grant " + PACKAGE + " android.permission.POST_NOTIFICATIONS");
        device.executeShellCommand("am start -W -n " + PACKAGE + "/.MainActivity");

        awaitOrientation(device, portrait);

        // Wait for a stable app-owned navigation element, not the REFRESH button.
        // The latter can be absent from the accessibility tree during first-frame/layout work.
        boolean packageVisible = false, mainUiReady = false;
        for (int attempt = 0; attempt < 2; attempt++) {
            packageVisible = device.wait(Until.hasObject(By.pkg(PACKAGE)), 60_000L);
            mainUiReady = device.wait(Until.hasObject(By.text("LIVE CHART")), 60_000L);
            if (packageVisible && mainUiReady && PACKAGE.equals(device.getCurrentPackageName())) break;
            android.util.Log.w("ChartUiTest", "STARTUP_NOT_READY attempt=" + attempt + "; foreground=" + device.getCurrentPackageName());
            if (attempt == 0 && !PACKAGE.equals(device.getCurrentPackageName())) {
                device.wakeUp();
                device.executeShellCommand("wm dismiss-keyguard");
                android.util.Log.i("ChartUiTest", "STARTUP_RELAUNCH " + device.executeShellCommand("am start -W -n " + PACKAGE + "/.MainActivity"));
                awaitOrientation(device, portrait);
            } else break;
        }
        assertTrue("MainActivity did not reach its first usable UI; packageVisible="
            + packageVisible + "; liveChartTab=" + mainUiReady
            + "; foreground=" + device.getCurrentPackageName(),
            packageVisible && mainUiReady && PACKAGE.equals(device.getCurrentPackageName()));
    }

    // UiDevice rotation requests are asynchronous; verify the actual display and
    // screenshot, not merely the presence of a navigation tab from the old layout.
    private static void awaitOrientation(UiDevice device, boolean portrait) throws Exception {
        long deadline = android.os.SystemClock.elapsedRealtime() + 30000L;
        File probe = new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir(), "rotation-probe.png");
        int stable = 0;
        try {
            while (android.os.SystemClock.elapsedRealtime() < deadline) {
                // launchApp requests the orientation once. Avoid repeatedly forcing a
                // configuration change while rendering already has the requested geometry.
                boolean alreadyOriented = portrait ? device.getDisplayHeight() > device.getDisplayWidth()
                    : device.getDisplayWidth() > device.getDisplayHeight();
                if (!alreadyOriented) {
                    if (portrait) device.setOrientationPortrait();
                    else device.setOrientationLandscape();
                }
                device.waitForIdle(1000L);
                android.graphics.BitmapFactory.Options b = new android.graphics.BitmapFactory.Options();
                b.inJustDecodeBounds = true;
                boolean captured = captureActualDisplay(device,probe);
                if (captured) android.graphics.BitmapFactory.decodeFile(probe.getAbsolutePath(), b);
                boolean displayMatches = portrait ? device.getDisplayHeight() > device.getDisplayWidth()
                    : device.getDisplayWidth() > device.getDisplayHeight();
                boolean screenshotMatches = captured && b.outWidth == device.getDisplayWidth() && b.outHeight == device.getDisplayHeight()
                    && (portrait ? b.outHeight > b.outWidth : b.outWidth > b.outHeight);
                stable = displayMatches && screenshotMatches ? stable + 1 : 0;
                if (stable >= 2) return;
                Thread.sleep(500L);
            }
            throw new AssertionError("Rotation did not stabilize: portrait=" + portrait
                + "; display=" + device.getDisplayWidth() + "x" + device.getDisplayHeight());
        } finally { probe.delete(); }
    }

    private static void exerciseChartControls(UiDevice device) throws Exception {
        exerciseChartSelectors(device);
        exerciseChartGestures(device);
    }

    private static void exerciseChartSelectors(UiDevice device) throws Exception {
        // #1049: SystemUI NotificationShade consumed the W1 tap at (1841,224),
        // despite matching stable native/accessibility bounds. Keep real app
        // notifications and LIVE data enabled; isolate only emulator overlay.
        try (HeadsUpIsolation isolation = new HeadsUpIsolation(device)) {
        click(device, "REFRESH");
        click(device, "REFRESH OHLC");
        exerciseTimeframes(device);
        clickTimeframe(device, "M1");
        selectEmaOffForEvidence(device);
        click(device, "EMA: OFF");
        click(device, "INDICATOR: RSI14");
        assertTrue("Indicator selection did not change", device.wait(Until.hasObject(By.text("INDICATOR: MOM14")), 10000L));
        assertTrue("EMA selection did not change", device.wait(Until.hasObject(By.text("EMA: 10")), 10000L));
        // Cover every previously untested option and wraparound, preserving
        // the original final selection for subsequent chart assertions.
        String[] emaOptions={"10","20","50","100","200","OFF","10"};
        for(int i=0;i<emaOptions.length-1;i++){
            click(device,"EMA: "+emaOptions[i]);
            assertTrue("EMA cycle failed: "+emaOptions[i+1],
                device.wait(Until.hasObject(By.text("EMA: "+emaOptions[i+1])),10000L));
        }
        String[] indicatorOptions={"MOM14","ADX14","ATR14","RSI14","MOM14"};
        for(int i=0;i<indicatorOptions.length-1;i++){
            click(device,"INDICATOR: "+indicatorOptions[i]);
            assertTrue("Indicator cycle failed: "+indicatorOptions[i+1],
                device.wait(Until.hasObject(By.text("INDICATOR: "+indicatorOptions[i+1])),10000L));
        }
        verifyEmaRender(device);
        android.util.Log.i("ChartUiTest","CHART_SELECTOR_FULL_CYCLE_VERIFIED");
        }
        android.util.Log.i("ChartUiTest","CHART_SELECTOR_HEADS_UP_ISOLATION_RESTORED");
    }

    private static void exerciseChartGestures(UiDevice device) {
        UiObject2 chart=device.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),10000L);
        assertTrue("Chart missing or too short", chart!=null && chart.getVisibleBounds().height() >= device.getDisplayHeight()/6);
        org.junit.Assert.assertEquals("Default viewport must show up to 300 bars",300,chartState()[2]);
        exerciseChartPinch(device);
        chart=device.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),10000L);
        assertTrue("Chart missing before zoomed drag",chart!=null);
        chart.setGestureMargin(Math.max(1,chart.getVisibleBounds().width()/10));
        chart.pinchOpen(0.85f,400);
        device.waitForIdle();
        exerciseChartDrag(device, chart);
        exerciseChartPanBounds(device);
        exerciseChartLabelGestures(device);
        android.graphics.Rect resetBounds=awaitNativeChartBounds(device);
        // Use the chart header, away from the touch-sensitive price boundaries.
        int resetX=resetBounds.left+resetBounds.width()/4,resetY=resetBounds.top+Math.round(8*
                InstrumentationRegistry.getInstrumentation().getTargetContext().getResources().getDisplayMetrics().density);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(android.app.Activity activity:androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)){
                android.view.View view=findChart(activity.getWindow().getDecorView());
                if(view==null)continue;
                long now=android.os.SystemClock.uptimeMillis();
                int[] location=new int[2];view.getLocationOnScreen(location);
                for(int i=0;i<2;i++){
                    long at=now+i*80L;
                    android.view.MotionEvent down=android.view.MotionEvent.obtain(at,at,android.view.MotionEvent.ACTION_DOWN,resetX-location[0],resetY-location[1],0);
                    android.view.MotionEvent up=android.view.MotionEvent.obtain(at,at+20,android.view.MotionEvent.ACTION_UP,resetX-location[0],resetY-location[1],0);
                    try{view.dispatchTouchEvent(down);view.dispatchTouchEvent(up);}finally{down.recycle();up.recycle();}
                }
                break;
            }
        });
        org.junit.Assert.assertEquals("Reset viewport",300,chartState()[2]);
        org.junit.Assert.assertEquals("Reset pan",0,chartState()[1]);
        click(device, "DETAIL OHLC");
        assertTrue("OHLC detail dialog missing", device.wait(Until.hasObject(By.textContains("OHLC — seluruh timeframe")), 10000L));
        click(device, "TUTUP");
        assertTrue("Chart controls unavailable after closing details", device.wait(Until.hasObject(By.text("DETAIL OHLC")), 10000L));
        device.waitForIdle();
    }

    private static void selectEmaOffForEvidence(UiDevice device) {
        String[] options={"OFF","10","20","50","100","200"};
        for(int attempt=0;attempt<options.length;attempt++){
            UiObject2 button=device.wait(Until.findObject(By.textStartsWith("EMA: ")),10000L);
            assertNotNull("EMA selector missing in compact layout",button);
            String label=button.getText();
            int index=java.util.Arrays.asList(options).indexOf(label.substring("EMA: ".length()));
            assertTrue("Unexpected EMA state: "+label,index>=0);
            if(index==0)return;
            button.click();
            String expected="EMA: "+options[(index+1)%options.length];
            assertTrue("EMA cycle failed: "+expected,device.wait(Until.hasObject(By.text(expected)),10000L));
        }
        throw new AssertionError("EMA selector did not return to OFF");
    }

    private static void verifyEmaRender(UiDevice device) {
        String[] periods={"10","20","50","100","200","OFF"};
        for(int i=0;i<periods.length;i++){
            final String expected=periods[i];
            if(i>0)click(device,"EMA: "+periods[i-1]);
            assertTrue("EMA button did not settle to "+expected, device.wait(Until.hasObject(By.text("EMA: "+expected)),10000L));
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                for(android.app.Activity a:androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)){
                    android.view.View view=findChart(a.getWindow().getDecorView());
                    if(!(view instanceof LiveCandleChartView))continue;
                    LiveCandleChartView chart=(LiveCandleChartView)view;
                    org.junit.Assert.assertEquals("EMA renderer selection",expected,chart.chartEmaSelection());
                    android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(chart.getWidth(),chart.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
                    try{chart.draw(new android.graphics.Canvas(bitmap));}finally{bitmap.recycle();}
                    int points=chart.chartEmaRenderedPoints();
                    android.util.Log.i("ChartUiTest","EMA_RENDER_GEOMETRY period="+expected+" size="+chart.getWidth()+"x"+chart.getHeight()+" closed="+chart.chartClosedCount()+" visible="+chart.chartVisibleBars()+" pan="+chart.chartPanBars()+" points="+points);
                    if("OFF".equals(expected))org.junit.Assert.assertEquals("OFF must draw no EMA points",0,points);
                    else if(chart.chartClosedCount()>=Integer.parseInt(expected)+1)
                        assertTrue("EMA must render a path for "+expected,points>=2);
                    else android.util.Log.i("ChartUiTest","EMA_RENDER_CAPACITY_LIMIT "+expected+" closed="+chart.chartClosedCount());
                    return;
                }
                throw new AssertionError("Chart unavailable for EMA renderer verification");
            });
        }
        selectEmaOffForEvidence(device);
        click(device,"EMA: OFF");
        assertTrue("EMA10 selection after renderer audit",device.wait(Until.hasObject(By.text("EMA: 10")),10000L));
        android.util.Log.i("ChartUiTest","EMA_RENDER_SELECTION_VERIFIED_CAPACITY_SCOPED");
    }

    private static android.view.View findChart(android.view.View view) {
        if(view instanceof LiveCandleChartView)return view;
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                android.view.View found=findChart(group.getChildAt(i));
                if(found!=null)return found;
            }
        }
        return null;
    }

    private static int[] chartState(){
        int[] state={-1,-1,-1,-1};
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(android.app.Activity activity:androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)){
                android.view.View view=findChart(activity.getWindow().getDecorView());
                if(view instanceof LiveCandleChartView){
                    LiveCandleChartView chart=(LiveCandleChartView)view;
                    state[0]=chart.chartClosedCount();state[1]=chart.chartPanBars();state[2]=chart.chartVisibleBars();state[3]=chart.chartLabelCount();break;
                }
            }
        });
        return state;
    }

    private static void exerciseChartDrag(UiDevice device, UiObject2 chart){
        long deadline=android.os.SystemClock.elapsedRealtime()+45000L;
        int[] before=chartState();
        while(before[0]<2 && android.os.SystemClock.elapsedRealtime()<deadline){
            android.os.SystemClock.sleep(500);before=chartState();
        }
        assertTrue("Drag requires real closed candles; count="+before[0],before[0]>=2);
        android.graphics.Rect b=chart.getVisibleBounds();
        int left=b.left+b.width()/10,right=b.left+b.width()/2,y=b.centerY();
        assertTrue("Chart drag injection failed",device.swipe(left,y,right,y,30));
        device.waitForIdle();
        int[] after=chartState();
        assertTrue("Drag did not move toward older candles: "+before[1]+" -> "+after[1],after[1]>before[1]);
        assertTrue("Reverse drag injection failed",device.swipe(right,y,left,y,30));
        device.waitForIdle();
        int[] restored=chartState();
        assertTrue("Reverse drag did not move toward newer candles",restored[1]<after[1]);
        android.util.Log.i("ChartUiTest","Real chart drag verified: "+before[1]+" -> "+after[1]+" -> "+restored[1]+"; closed="+after[0]);
    }

    private static void exerciseChartPinch(UiDevice device){
        UiObject2 chart=device.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),10000L);
        assertTrue("Chart missing before pinch",chart!=null);
        int[] before=chartState();
        assertTrue("Pinch requires real closed candles",before[0]>=2);
        chart.setGestureMargin(Math.max(1,chart.getVisibleBounds().width()/10));
        chart.pinchOpen(0.75f,400);
        device.waitForIdle();
        int[] enlarged=chartState();
        assertTrue("Pinch open did not zoom in: "+before[2]+" -> "+enlarged[2],enlarged[2]<before[2]);
        assertTrue("Zoom below minimum",enlarged[2]>=ChartPinchZoom.MIN_BARS);
        chart=device.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),10000L);
        assertTrue("Chart missing after pinch open",chart!=null);
        chart.setGestureMargin(Math.max(1,chart.getVisibleBounds().width()/10));
        chart.pinchClose(0.75f,400);
        device.waitForIdle();
        int[] reduced=chartState();
        assertTrue("Pinch close did not zoom out: "+enlarged[2]+" -> "+reduced[2],reduced[2]>enlarged[2]);
        assertTrue("Zoom above maximum",reduced[2]<=300);
        android.util.Log.i("ChartUiTest","Pinch viewport verified: "+before[2]+" -> "+enlarged[2]+" -> "+reduced[2]);
    }

    private static void exerciseChartPanBounds(UiDevice device){
        UiObject2 chart=device.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),10000L);
        assertTrue("Chart missing for pan bounds",chart!=null);
        android.graphics.Rect b=chart.getVisibleBounds();
        int left=b.left+b.width()/10,right=b.left+b.width()/2,y=b.centerY();
        int[] initial=chartState();
        assertTrue("Need zoomed viewport for pan boundary test",initial[0]>initial[2]);
        for(int direction=0;direction<2;direction++){
            boolean older=direction==0;
            boolean reached=false;
            for(int i=0;i<80;i++){
                assertTrue("Boundary swipe failed",device.swipe(older?left:right,y,older?right:left,y,12));
                int[] s=chartState();
                int max=Math.max(0,s[0]-s[2]);
                assertTrue("Pan outside viewport bounds",s[1]>=0&&s[1]<=max);
                if(s[1]==(older?max:0)){reached=true;break;}
            }
            assertTrue("Could not reach "+(older?"oldest":"newest")+" boundary",reached);
            assertTrue("Overscroll swipe failed",device.swipe(older?left:right,y,older?right:left,y,12));
            int[] s=chartState();
            org.junit.Assert.assertEquals("Overscroll changed boundary",older?Math.max(0,s[0]-s[2]):0,s[1]);
        }
        android.util.Log.i("ChartUiTest","Oldest and newest pan bounds verified");
    }

    private static android.graphics.Rect awaitNativeChartBounds(UiDevice device){
        long deadline=android.os.SystemClock.elapsedRealtime()+20000L;
        android.graphics.Rect bounds=new android.graphics.Rect();
        while(android.os.SystemClock.elapsedRealtime()<deadline){
            device.waitForIdle(1000L);
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                bounds.setEmpty();
                for(android.app.Activity activity:androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)){
                    android.view.View view=findChart(activity.getWindow().getDecorView());
                    if(view!=null && view.isShown() && view.hasWindowFocus() && view.getGlobalVisibleRect(bounds))return;
                    bounds.setEmpty();
                }
            });
            if(bounds.width()>0 && bounds.height()>0 && !device.hasObject(By.text("Chart levels")))return bounds;
            android.os.SystemClock.sleep(250);
        }
        throw new AssertionError("Native chart not visible/focused after gesture or dialog; bounds="+bounds+"; foreground="+device.getCurrentPackageName());
    }

    private static int safeLabelGestureX(android.graphics.Rect b){
        int[] x={-1};
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(android.app.Activity a:androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)){
                android.view.View v=findChart(a.getWindow().getDecorView());
                if(v==null)continue;
                float density=v.getResources().getDisplayMetrics().density;
                int edge=android.os.Build.VERSION.SDK_INT>=29 && v.getRootWindowInsets()!=null?v.getRootWindowInsets().getSystemGestureInsets().right:0;
                int left=b.right-(int)Math.min(156*density,v.getWidth()*.40f)+(int)(4*density);
                int right=Math.min(b.right,a.getWindow().getDecorView().getWidth()-edge)-(int)(12*density);
                if(right>left)x[0]=(left+right)/2;
                android.util.Log.i("ChartUiTest","Safe label x="+x[0]+" inset="+edge+" bounds="+b);
                break;
            }
        });
        assertTrue("No safe label coordinate outside Android BACK inset",x[0]>=0);
        return x[0];
    }

    private static void exerciseChartLabelGestures(UiDevice device){
        long deadline=android.os.SystemClock.elapsedRealtime()+45000L;
        while(chartState()[3]<1 && android.os.SystemClock.elapsedRealtime()<deadline)
            android.os.SystemClock.sleep(500);
        assertTrue("Real chart levels required for dialog test",chartState()[3]>0);
        UiObject2 chart=device.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),10000L);
        assertTrue("Chart missing for label gestures",chart!=null);
        android.graphics.Rect b=chart.getVisibleBounds();
        int x=safeLabelGestureX(b),y=b.centerY();
        assertTrue("Label tap injection failed",device.click(x,y));
        assertTrue("Intentional label tap did not open dialog",device.wait(Until.hasObject(By.text("Chart levels")),10000L));
        click(device,"OK");
        b=awaitNativeChartBounds(device);
        x=safeLabelGestureX(b);y=b.centerY();
        assertTrue("Label-area drag injection failed",device.swipe(x,y,b.left+b.width()/4,y,25));
        device.waitForIdle();
        assertTrue("Label drag left app foreground","com.xauusdpro99".equals(device.getCurrentPackageName()));
        assertTrue("Drag opened label dialog",!device.hasObject(By.text("Chart levels")));
        b=awaitNativeChartBounds(device);
        chart=device.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),20000L);
        assertTrue("Chart accessibility missing after label drag; native bounds="+b,chart!=null);
        chart.setGestureMargin(Math.max(1,chart.getVisibleBounds().width()/10));
        chart.pinchOpen(0.75f,400);
        device.waitForIdle();
        assertTrue("Pinch opened label dialog",!device.hasObject(By.text("Chart levels")));
        b=awaitNativeChartBounds(device);
        x=safeLabelGestureX(b);y=b.centerY();
        assertTrue("Label tap after gestures failed",device.click(x,y));
        assertTrue("Label dialog no longer responds after gestures",device.wait(Until.hasObject(By.text("Chart levels")),10000L));
        click(device,"OK");
        android.util.Log.i("ChartUiTest","Label tap, drag and pinch dialog safety verified");
    }

    @FunctionalInterface private interface VoiceFixture { void run() throws Exception; }
    /** Isolate explicit manual speech from unpredictable real-market narration. Other tests
     * exercise live delivery with audio enabled; this fixture never changes production defaults. */
    private static void withoutAutomaticVoice(VoiceFixture fixture) throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences prefs=c.getSharedPreferences("notification_settings",Context.MODE_PRIVATE);
        boolean had=prefs.contains("voice_enabled"),original=prefs.getBoolean("voice_enabled",true);
        assertTrue("Cannot isolate automatic narration",prefs.edit().putBoolean("voice_enabled",false).commit());
        try {fixture.run();}
        finally{
            android.content.SharedPreferences.Editor restore=prefs.edit();
            if(had)restore.putBoolean("voice_enabled",original);else restore.remove("voice_enabled");
            assertTrue("Cannot restore narration setting",restore.commit());
        }
    }

    @Test public void forecastVoiceGroupsTargetAndUsesActualCallback() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences prefs=context.getSharedPreferences("notification_settings",Context.MODE_PRIVATE);
        android.content.SharedPreferences history=context.getSharedPreferences("voice_history",Context.MODE_PRIVATE);
        boolean had=prefs.contains("voice_enabled"),original=prefs.getBoolean("voice_enabled",true);
        final String predictionKey=com.xauusdpro99.notification.NotificationSettings.PREDICTION_NOTIFICATIONS;
        boolean hadPrediction=prefs.contains(predictionKey),originalPrediction=prefs.getBoolean(predictionKey,true);
        String oldHistory=history.getString("entries",null);
        java.util.concurrent.atomic.AtomicReference<com.xauusdpro99.voice.VoiceEngine> ref=new java.util.concurrent.atomic.AtomicReference<>();
        try{
            // Dedicated isolated TTS fixture: no Activity or live service owns its test voice.
            com.xauusdpro99.monitoring.MarketMonitoringService.stop(context);
            long deadline=android.os.SystemClock.elapsedRealtime()+15000L;
            while(com.xauusdpro99.monitoring.MarketMonitoringService.isActive()&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(100L);
            assertFalse("Live service must not compete with explicit TTS fixture",com.xauusdpro99.monitoring.MarketMonitoringService.isActive());
            assertTrue(prefs.edit().putBoolean("voice_enabled",true).putBoolean(predictionKey,true).commit());
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->ref.set(new com.xauusdpro99.voice.VoiceEngine(context,status->android.util.Log.i("ForecastVoiceAudit",status))));
            deadline=android.os.SystemClock.elapsedRealtime()+30000L;
            while(!ref.get().isReady()&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(100L);
            assertTrue("Forecast TTS engine not ready",ref.get().isReady());
            long now=System.currentTimeMillis();
            com.xauusdpro99.data.prediction.CandleForecastEngine.Forecast a=new com.xauusdpro99.data.prediction.CandleForecastEngine.Forecast(com.xauusdpro99.data.candle.CandleTimeframe.M3,now,now,com.xauusdpro99.data.prediction.CandleForecastEngine.Direction.BULLISH,4,0,"test fixture",2001.23);
            // Identical actual target and explicit originating test epoch are required by the validated grouping policy.
            com.xauusdpro99.data.prediction.CandleForecastEngine.Forecast b=new com.xauusdpro99.data.prediction.CandleForecastEngine.Forecast(com.xauusdpro99.data.candle.CandleTimeframe.M5,now,now,com.xauusdpro99.data.prediction.CandleForecastEngine.Direction.BULLISH,4,0,"test fixture",2001.23);
            java.util.concurrent.atomic.AtomicLong startA=new java.util.concurrent.atomic.AtomicLong(-1),startB=new java.util.concurrent.atomic.AtomicLong(-1);
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{ref.get().speakForecast(a,()->true,()->2000d,started->startA.compareAndSet(-1,started),87L);ref.get().speakForecast(b,()->true,()->2000d,started->startB.compareAndSet(-1,started),87L);});
            deadline=android.os.SystemClock.elapsedRealtime()+60000L;
            String spoken="";
            while(android.os.SystemClock.elapsedRealtime()<deadline){
                spoken=com.xauusdpro99.voice.VoiceEngine.visualSpeechText();
                if(spoken.contains("prediksi candle berikutnya di M tiga dan M lima")&&startA.get()>=0&&startB.get()>=0)break;
                android.os.SystemClock.sleep(50L);
            }
            assertTrue("Actual grouped TTS callback missing: "+spoken,spoken.contains("prediksi candle berikutnya di M tiga dan M lima, potensi bullish ke harga 2001.23"));
            assertTrue("Prediksi was not distinguished from trade",spoken.contains("bukan sinyal entry"));
            assertTrue("Actual TTS start callback missing",ref.get().getLastTtsStartLatencyMs()>=0);
            assertTrue("Both members must receive the same actual grouped TTS start",startA.get()>=0&&startA.get()==startB.get());
            android.util.Log.i("ForecastVoiceAudit","FORECAST_GROUPED_TARGET_TTS_CALLBACK_VERIFIED; acoustic output not asserted");
        }finally{
            if(ref.get()!=null)InstrumentationRegistry.getInstrumentation().runOnMainSync(()->ref.get().shutdown());
            android.content.SharedPreferences.Editor edit=prefs.edit();
            if(had)edit.putBoolean("voice_enabled",original);else edit.remove("voice_enabled");
            if(hadPrediction)edit.putBoolean(predictionKey,originalPrediction);else edit.remove(predictionKey);
            assertTrue(edit.commit());
            android.content.SharedPreferences.Editor restore=history.edit();
            if(oldHistory==null)restore.remove("entries");else restore.putString("entries",oldHistory);
            assertTrue(restore.commit());
        }
    }

    @Test public void robotPrayerDoubleTapUsesActualTtsOnce() throws Exception {
        withoutAutomaticVoice(()->{
            UiDevice d=device();
            launchApp(d,true);
            Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
            android.content.SharedPreferences history=c.getSharedPreferences("voice_history",Context.MODE_PRIVATE);
            String oldHistory=history.getString("entries",null);
            java.util.concurrent.atomic.AtomicReference<com.xauusdpro99.voice.VoiceEngine> ref=new java.util.concurrent.atomic.AtomicReference<>();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                    if(!(activity instanceof MainActivity))continue;
                    try{
                        java.lang.reflect.Field f=MainActivity.class.getDeclaredField("voiceEngine");
                        f.setAccessible(true);ref.set((com.xauusdpro99.voice.VoiceEngine)f.get(activity));
                    }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
                }
            });
            assertNotNull("Activity voice engine missing",ref.get());
            com.xauusdpro99.voice.VoiceEngine voice=ref.get();
            long deadline=android.os.SystemClock.elapsedRealtime()+30000L;
            while(!voice.isReady()&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(100L);
            assertTrue("Actual prayer TTS engine must be ready",voice.isReady());
            String headsUp=d.executeShellCommand("settings get global heads_up_notifications_enabled").trim();
            try{
                d.executeShellCommand("settings put global heads_up_notifications_enabled 0");
                UiObject2 robot=d.wait(Until.findObject(By.desc(com.xauusdpro99.voice.RobotPrayer.ROBOT_DESCRIPTION)),10000L);
                assertNotNull("Robot missing",robot);
                android.graphics.Rect bounds=robot.getVisibleBounds();
                int baseline=voice.getAcceptedPassCount(),completed=voice.getCompletedPassCount(),bells=voice.getAcceptedBellCount();
                d.click(bounds.centerX(),bounds.centerY());
                assertTrue("Single tap opens the market chat",d.wait(Until.hasObject(By.text("CHAT ASSISTANT")),5000L));
                assertEquals("Single tap must not start a prayer",baseline,voice.getAcceptedPassCount());
                UiObject2 closeChat=d.wait(Until.findObject(By.desc("MARKET_CHAT_CLOSE")),5000L);
                assertNotNull(closeChat);closeChat.click();
                assertTrue(d.wait(Until.gone(By.text("CHAT ASSISTANT")),5000L));
                robot=d.wait(Until.findObject(By.desc(com.xauusdpro99.voice.RobotPrayer.ROBOT_DESCRIPTION)),5000L);
                assertNotNull(robot);bounds=robot.getVisibleBounds();
                // Inject two physical pointer taps inside Android's double-tap interval.
                injectPrayerTap(bounds.centerX(),bounds.centerY());
                android.os.SystemClock.sleep(80L);
                injectPrayerTap(bounds.centerX(),bounds.centerY());
                String expected=com.xauusdpro99.voice.RobotPrayer.text();
                deadline=android.os.SystemClock.elapsedRealtime()+35000L;
                while(!expected.equals(com.xauusdpro99.voice.VoiceEngine.visualSpeechText())&&android.os.SystemClock.elapsedRealtime()<deadline)
                    android.os.SystemClock.sleep(50L);
                assertEquals("Actual TTS must start the complete supplied prayer",expected,com.xauusdpro99.voice.VoiceEngine.visualSpeechText());
                assertFalse("Double tap must not also open single-tap dialog",d.hasObject(By.text("Asisten suara XAUUSD")));
                assertFalse("Double tap must not open market chat",d.hasObject(By.text("CHAT ASSISTANT")));
                assertEquals("Prayer must not request emergency bell",bells,voice.getAcceptedBellCount());
                // A second double tap while speaking must not queue another complete prayer.
                injectPrayerTap(bounds.centerX(),bounds.centerY());android.os.SystemClock.sleep(80L);injectPrayerTap(bounds.centerX(),bounds.centerY());
                deadline=android.os.SystemClock.elapsedRealtime()+315000L;
                while(voice.isRobotPrayerPending()&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(100L);
                assertFalse("Prayer did not finish",voice.isRobotPrayerPending());
                android.os.SystemClock.sleep(3500L);
                assertEquals("Exactly one actual accepted TTS request",baseline+1,voice.getAcceptedPassCount());
                assertEquals("Exactly one actual TTS completion",completed+1,voice.getCompletedPassCount());
                assertEquals("No alert bell for devotional speech",bells,voice.getAcceptedBellCount());
                assertEquals("Prayer must not replace market voice audit history",oldHistory,history.getString("entries",null));
                assertTrue("TTS start callback observed",voice.getLastTtsStartLatencyMs()>=0L);
                android.util.Log.i("RobotPrayerAudit","ROBOT_DOUBLE_TAP_PRAYER_EXACT_TEXT_SINGLE_TTS_PASS_VERIFIED");
            }finally{
                voice.stopRobotPrayer();
                d.executeShellCommand("null".equals(headsUp)?"settings delete global heads_up_notifications_enabled":"settings put global heads_up_notifications_enabled "+headsUp);
            }
        });
    }
    private static void injectPrayerTap(int x,int y){
        long down=android.os.SystemClock.uptimeMillis();
        android.view.MotionEvent first=android.view.MotionEvent.obtain(down,down,android.view.MotionEvent.ACTION_DOWN,x,y,0);
        first.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        try{InstrumentationRegistry.getInstrumentation().sendPointerSync(first);}finally{first.recycle();}
        android.os.SystemClock.sleep(30L);
        android.view.MotionEvent last=android.view.MotionEvent.obtain(down,android.os.SystemClock.uptimeMillis(),android.view.MotionEvent.ACTION_UP,x,y,0);
        last.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        try{InstrumentationRegistry.getInstrumentation().sendPointerSync(last);}finally{last.recycle();}
    }

    @Test public void concurrentManualEnginesSpeakSequentially() throws Exception {
        withoutAutomaticVoice(()->{
            Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
            java.util.concurrent.atomic.AtomicReference<com.xauusdpro99.voice.VoiceEngine> first=new java.util.concurrent.atomic.AtomicReference<>(), second=new java.util.concurrent.atomic.AtomicReference<>();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                first.set(new com.xauusdpro99.voice.VoiceEngine(c,status->android.util.Log.i("VoiceLeaseAudit","first "+status)));
                second.set(new com.xauusdpro99.voice.VoiceEngine(c,status->android.util.Log.i("VoiceLeaseAudit","second "+status)));
            });
            try{
                long deadline=android.os.SystemClock.elapsedRealtime()+30000L;
                while((!first.get().isReady()||!second.get().isReady())&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(100);
                assertTrue("Both actual TTS engines must be ready",first.get().isReady()&&second.get().isReady());
                InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{first.get().testVoice();second.get().testVoice();});
                deadline=android.os.SystemClock.elapsedRealtime()+150000L;
                while(second.get().getCompletedPassCount()<2&&android.os.SystemClock.elapsedRealtime()<deadline){
                    if(second.get().getAcceptedPassCount()>0)assertEquals("Second requested speech before first completed two passes",2,first.get().getCompletedPassCount());
                    android.os.SystemClock.sleep(50);
                }
                assertEquals("First actual speech completions",2,first.get().getCompletedPassCount());
                assertEquals("Second actual speech completions",2,second.get().getCompletedPassCount());
                assertEquals("First accepted TTS requests",2,first.get().getAcceptedPassCount());
                assertEquals("Second accepted TTS requests",2,second.get().getAcceptedPassCount());
                assertEquals("First accepted bell passes",2,first.get().getAcceptedBellCount());
                assertEquals("Second accepted bell passes",2,second.get().getAcceptedBellCount());
                assertTrue("First actual start callback",first.get().getLastTtsStartLatencyMs()>=0);
                assertTrue("Second actual start callback",second.get().getLastTtsStartLatencyMs()>=0);
                android.util.Log.i("VoiceLeaseAudit","CONCURRENT_TTS_SEQUENTIAL_CALLBACKS_VERIFIED; acoustic output not asserted");
            }finally{
                InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{first.get().shutdown();second.get().shutdown();});
            }
        });
    }

    @Test public void premiumRobotVoiceEvidence() throws Exception {
        withoutAutomaticVoice(this::premiumRobotVoiceEvidenceIsolated);
    }
    private void premiumRobotVoiceEvidenceIsolated() throws Exception {
        UiDevice d=device();
        launchApp(d,true);
        File out=new File(outputDirectory(),"premium-robot-voice");
        assertTrue(out.isDirectory()||out.mkdirs());
        android.content.Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        java.util.concurrent.atomic.AtomicReference<com.xauusdpro99.voice.VoiceEngine> ref=new java.util.concurrent.atomic.AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->ref.set(new com.xauusdpro99.voice.VoiceEngine(context,status->android.util.Log.i("RobotVoiceAudit",status))));
        try {
            long deadline=android.os.SystemClock.elapsedRealtime()+30000L;
            while(!ref.get().isReady()&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(100L);
            assertTrue("Robot TTS not ready",ref.get().isReady());
            d.executeShellCommand("dumpsys gfxinfo "+PACKAGE+" reset");
            android.os.SystemClock.sleep(3000L);
            writePremiumEvidence(out,"idle-gfxinfo.txt",d.executeShellCommand("dumpsys gfxinfo "+PACKAGE));
            long requestMs=android.os.SystemClock.elapsedRealtime();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->ref.get().testVoice());
            deadline=android.os.SystemClock.elapsedRealtime()+30000L;
            while(!com.xauusdpro99.voice.VoiceEngine.visualSpeechText().contains("Tes suara")&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(50L);
            assertTrue("Actual test speech callback missing",com.xauusdpro99.voice.VoiceEngine.visualSpeechText().contains("Tes suara"));
            long speechObservedMs=android.os.SystemClock.elapsedRealtime();
            writePremiumEvidence(out,"tts-latency.txt","test_request_to_observed_tts_start_ms="+(speechObservedMs-requestMs)+"\ncallback_poll_interval_ms=50\nincludes_bell_and_queue=true\nmarket_live_latency=NOT_MEASURED");
            android.util.Log.i("RobotVoiceAudit","TTS_START_OBSERVED_MS="+(speechObservedMs-requestMs));
            d.executeShellCommand("dumpsys gfxinfo "+PACKAGE+" reset");
            assertTrue(d.takeScreenshot(new File(out,"speaking.png")));
            android.os.SystemClock.sleep(1000L);
            writePremiumEvidence(out,"speaking-gfxinfo.txt",d.executeShellCommand("dumpsys gfxinfo "+PACKAGE));
            UiObject2 chart=d.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),10000L);
            assertNotNull("Chart missing during robot voice audit",chart);
            android.graphics.Rect bounds=chart.getVisibleBounds();
            assertTrue("Chart too small for gesture",bounds.width()>40&&bounds.height()>40);
            deadline=android.os.SystemClock.elapsedRealtime()+30000L;
            while(!com.xauusdpro99.voice.VoiceEngine.visualSpeechText().contains("Tes suara")&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(50L);
            assertTrue("Speech not active before drag",com.xauusdpro99.voice.VoiceEngine.visualSpeechText().contains("Tes suara"));
            assertTrue("Chart drag injection failed",d.swipe(bounds.left+bounds.width()/2,bounds.centerY(),bounds.left+bounds.width()/4,bounds.centerY(),12));
            assertEquals("Chart drag left app",PACKAGE,d.getCurrentPackageName());
            assertFalse("Chart drag opened dialog",d.hasObject(By.text("Chart levels")));
            chart=d.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),10000L);
            assertNotNull(chart);
            chart.setGestureMargin(Math.max(1,chart.getVisibleBounds().width()/10));
            chart.pinchOpen(.65f,400);
            assertEquals("Pinch left app",PACKAGE,d.getCurrentPackageName());
            assertFalse("Pinch opened dialog",d.hasObject(By.text("Chart levels")));
            assertNotNull("Chart missing after gestures",d.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),10000L));
            writePremiumEvidence(out,"gesture-gfxinfo.txt",d.executeShellCommand("dumpsys gfxinfo "+PACKAGE));
            writePremiumEvidence(out,"gesture-cpu.txt",d.executeShellCommand("dumpsys cpuinfo"));
            writePremiumEvidence(out,"gesture-memory.txt",d.executeShellCommand("dumpsys meminfo "+PACKAGE));
            assertTrue(d.takeScreenshot(new File(out,"after-gestures.png")));
            deadline=android.os.SystemClock.elapsedRealtime()+45000L;
            while(!com.xauusdpro99.voice.VoiceEngine.visualSpeechText().isEmpty()&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(50L);
            assertTrue("Previous speech did not clear",com.xauusdpro99.voice.VoiceEngine.visualSpeechText().isEmpty());
            long previousTransition=com.xauusdpro99.voice.VoiceEngine.visualTransitionElapsedMs();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->ref.get().testVoice());
            deadline=android.os.SystemClock.elapsedRealtime()+30000L;
            while((!com.xauusdpro99.voice.VoiceEngine.visualSpeechText().contains("Tes suara")||com.xauusdpro99.voice.VoiceEngine.visualTransitionElapsedMs()<=previousTransition)&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(50L);
            assertTrue("Repeated speech did not start",com.xauusdpro99.voice.VoiceEngine.visualSpeechText().contains("Tes suara"));
            assertTrue("Repeated speech transition not refreshed",com.xauusdpro99.voice.VoiceEngine.visualTransitionElapsedMs()>previousTransition);
            assertTrue(d.takeScreenshot(new File(out,"repeated-speech.png")));
            for(String page:PAGES){
                if("NOTIFICATIONS".equals(page))openNotificationPage(d);
                else clickRobotNavigation(d,page);
                assertEquals("Navigation left app: "+page,PACKAGE,d.getCurrentPackageName());
                assertRobotPageSelected(page);
                assertTrue(d.takeScreenshot(new File(out,"navigation-"+page.toLowerCase(java.util.Locale.ROOT).replace(' ','-')+".png")));
            }
            clickRobotNavigation(d,"LIVE CHART");
            assertRobotPageSelected("LIVE CHART");
            assertNotNull("Chart missing after robot navigation",d.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),30000L));
            assertTrue(d.takeScreenshot(new File(out,"navigation-return-live.png")));
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->ref.get().testVoice());
            deadline=android.os.SystemClock.elapsedRealtime()+45000L;
            while(!com.xauusdpro99.voice.VoiceEngine.visualFrame().text.contains("Tes suara")&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(20L);
            assertTrue("No active TTS to interrupt",com.xauusdpro99.voice.VoiceEngine.visualFrame().text.contains("Tes suara"));
            long stopRequest=android.os.SystemClock.elapsedRealtime();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->ref.get().shutdown());
            long stopDeadline=android.os.SystemClock.elapsedRealtime()+3000L;
            while(com.xauusdpro99.voice.VoiceEngine.visualFrame().text.contains("Tes suara")&&android.os.SystemClock.elapsedRealtime()<stopDeadline)android.os.SystemClock.sleep(20L);
            com.xauusdpro99.voice.VoiceEngine.VisualFrame stopped=com.xauusdpro99.voice.VoiceEngine.visualFrame();
            assertFalse("Interrupted utterance still displayed",stopped.text.contains("Tes suara"));
            if(stopped.text.isEmpty()){
                assertEquals("Idle range not cleared","",stopped.range);
                assertEquals("Idle level not cleared",0f,stopped.level,0f);
                assertEquals("Idle revision not cleared",0L,stopped.revision);
            }
            writePremiumEvidence(out,"interrupt-latency.txt","stop_request_to_visual_clear_ms="+(android.os.SystemClock.elapsedRealtime()-stopRequest));
            android.os.SystemClock.sleep(500L);
            assertFalse("Interrupted utterance replayed",com.xauusdpro99.voice.VoiceEngine.visualFrame().text.contains("Tes suara"));
            assertTrue(d.takeScreenshot(new File(out,"interrupted-speech.png")));



        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->ref.get().shutdown());
        }
        assertFalse("Cancelled test speech still visible",com.xauusdpro99.voice.VoiceEngine.visualSpeechText().contains("Tes suara"));
        assertTrue(d.takeScreenshot(new File(out,"after-stop.png")));
        writePremiumEvidence(out,"before-screen-cycle-memory.txt",d.executeShellCommand("dumpsys meminfo "+PACKAGE));
        try {
            d.sleep();
            android.os.SystemClock.sleep(1500L);
        } finally {
            d.wakeUp();
            d.executeShellCommand("wm dismiss-keyguard");
        }
        assertNotNull("Live Chart missing after screen wake",d.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),30000L));
        assertEquals("App not foreground after screen wake",PACKAGE,d.getCurrentPackageName());
        assertNotNull("Robot missing after screen wake",d.wait(Until.findObject(By.desc(com.xauusdpro99.voice.RobotPrayer.ROBOT_DESCRIPTION)),15000L));
        assertFalse("Old speech restored after wake",com.xauusdpro99.voice.VoiceEngine.visualSpeechText().contains("Tes suara"));
        assertTrue(d.takeScreenshot(new File(out,"after-screen-wake.png")));
        writePremiumEvidence(out,"after-screen-cycle-memory.txt",d.executeShellCommand("dumpsys meminfo "+PACKAGE));
        writePremiumEvidence(out,"robot-timing-log.txt",d.executeShellCommand("logcat -d -s RobotTiming:I RobotVoiceAudit:I"));
    }

    // A tap or same foreground package alone does not prove the selected page changed.
    private static void assertRobotPageSelected(String page) {
        final int expected=java.util.Arrays.asList(PAGES).indexOf(page);
        assertTrue("Unknown robot audit page "+page,expected>=0);
        long deadline=android.os.SystemClock.elapsedRealtime()+15000L;
        int[] actual={-1};
        int[] visibleCount={0};
        do {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                actual[0]=-1;
                visibleCount[0]=0;
                for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                    if(!(activity instanceof MainActivity))continue;
                    try {
                        java.lang.reflect.Field field=MainActivity.class.getDeclaredField("appPages");
                        field.setAccessible(true);
                        java.util.List<?> pages=(java.util.List<?>)field.get(activity);
                        assertEquals("All six robot audit pages must exist",PAGES.length,pages.size());
                        for(int i=0;i<pages.size();i++){
                            if(((View)pages.get(i)).getVisibility()==View.VISIBLE){actual[0]=i;visibleCount[0]++;}
                        }
                    } catch(ReflectiveOperationException e){throw new AssertionError("Cannot inspect robot navigation",e);}
                    break;
                }
            });
            if(actual[0]==expected&&visibleCount[0]==1){
                android.util.Log.i("RobotVoiceAudit","ROBOT_NAVIGATION_PAGE_VERIFIED "+page);
                return;
            }
            android.os.SystemClock.sleep(150L);
        } while(android.os.SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Robot navigation selected wrong page: expected="+page+
            " actualIndex="+actual[0]+" visiblePages="+visibleCount[0]);
    }

    private static void clickRobotNavigation(UiDevice device,String page){
        UiObject2 nav=waitForText(device,page,3000L);
        for(int attempt=0;nav==null&&attempt<12;attempt++){
            UiObject2 strip=device.wait(Until.findObject(By.desc("MAIN_PAGE_NAVIGATION")),5000L);
            assertNotNull("Robot navigation strip missing",strip);
            android.graphics.Rect bounds=strip.getVisibleBounds();
            int left=bounds.left+bounds.width()/8,right=bounds.right-bounds.width()/8;
            if(attempt<6)device.swipe(right,bounds.centerY(),left,bounds.centerY(),25);
            else device.swipe(left,bounds.centerY(),right,bounds.centerY(),25);
            nav=waitForText(device,page,1500L);
        }
        assertNotNull("Navigation missing during robot audit: "+page,nav);
        nav.click();
        device.waitForWindowUpdate(PACKAGE,5000L);
    }

    @Test public void premiumPortraitTimeframeVisualEvidence() throws Exception {
        premiumTimeframeVisualEvidence(true);
    }

    @Test public void premiumLandscapeTimeframeVisualEvidence() throws Exception {
        premiumTimeframeVisualEvidence(false);
    }

    private void premiumTimeframeVisualEvidence(boolean portrait) throws Exception {
        UiDevice d=device();
        File out=new File(outputDirectory(),"premium-timeframes");
        assertTrue(out.isDirectory()||out.mkdirs());
        java.lang.reflect.Field selected=MainActivity.class.getDeclaredField("selectedTimeframe");
        selected.setAccessible(true);
        // In #934 the emulator NotificationShade, not MainActivity, received
        // the H1 tap while a heads-up notification was unpinning. Isolate only
        // that system overlay; keep the live feed, real taps and all assertions.
        try(HeadsUpIsolation isolation=new HeadsUpIsolation(d)){
            launchApp(d,portrait);
            // Recheck after Activity startup: configuration can change as a
            // previous audit returns from another window.
            awaitOrientation(d,portrait);
            if(!portrait)verifyM1ForecastPanelBounds(d);
            for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values()){
                clickStableTimeframe(d,tf.name(),selected,out);
                assertEquals("Selected timeframe",tf.name(),selectedTimeframeName(selected));
                UiObject2 chart=d.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),10000L);
                assertNotNull(chart);
                assertTrue("Chart bounds "+tf,chart.getVisibleBounds().width()>0&&chart.getVisibleBounds().height()>0);
                assertEquals("Orientation changed before timeframe capture "+tf,portrait,d.getDisplayHeight()>d.getDisplayWidth());
                String name=(portrait?"portrait_":"landscape_")+tf.name();
                // #1058: UiAutomation returned a null frame at portrait M2.
                // Reuse the bounded genuine display capture with fresh-file,
                // dimensions, orientation and foreground validation. Never
                // re-tap or substitute another timeframe's evidence.
                int width=d.getDisplayWidth(),height=d.getDisplayHeight();
                capturePremiumScreen(d,new File(out,name+".png"),width,height,name);
                assertEquals("Selected timeframe changed during capture "+name,tf.name(),selectedTimeframeName(selected));
                assertEquals("Orientation changed during timeframe capture "+tf,portrait,d.getDisplayHeight()>d.getDisplayWidth());
                UiObject2 capturedChart=d.wait(Until.findObject(By.desc("LIVE_CANDLE_CHART")),10000L);
                assertNotNull("Chart missing after capture "+name,capturedChart);
                assertTrue("Chart bounds after capture "+tf,capturedChart.getVisibleBounds().width()>0&&capturedChart.getVisibleBounds().height()>0);
                d.dumpWindowHierarchy(new File(out,name+".xml"));
                android.util.Log.i("PremiumTimeframes","VISUAL_TIMEFRAME_CAPTURED "+name);
            }
        }
        android.util.Log.i("PremiumTimeframes","TIMEFRAME_HEADS_UP_ISOLATION_RESTORED orientation="+(portrait?"portrait":"landscape"));
    }

    private static void exerciseTimeframes(UiDevice device) {
        for (com.xauusdpro99.data.candle.CandleTimeframe tf : com.xauusdpro99.data.candle.CandleTimeframe.values()) {
            clickTimeframe(device, tf.name());
            assertTrue("Chart missing after selecting "+tf.name(),
                device.wait(Until.hasObject(By.desc("LIVE_CANDLE_CHART")),10000L));
            android.util.Log.i("ChartUiTest","Timeframe button exercised: "+tf.name());
        }
    }

    private static void clickTimeframe(UiDevice device,String name) {
        final int target=com.xauusdpro99.data.candle.CandleTimeframe.valueOf(name).ordinal();
        androidx.test.uiautomator.Configurator config=androidx.test.uiautomator.Configurator.getInstance();
        long oldIdle=config.getWaitForIdleTimeout();
        try {
            // Live quote and marker updates need not settle globally. The actual
            // tap still requires the three matching native/accessibility samples.
            config.setWaitForIdleTimeout(0L);
            for(int attempt=0;attempt<20;attempt++){
                UiObject2 strip=device.wait(Until.findObject(By.desc("CHART_TIMEFRAME_NAVIGATION")),5000L);
                assertTrue("Timeframe navigation missing",strip!=null);
                UiObject2 button=strip.findObject(By.text(name));
                if(button!=null && button.getVisibleBounds().width()>0){
                    try {
                        java.lang.reflect.Field selected=MainActivity.class.getDeclaredField("selectedTimeframe");
                        selected.setAccessible(true);
                        File debug=new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getFilesDir(),"timeframe-diagnostics");
                        debug.mkdirs();
                        clickStableTimeframe(device,name,selected,debug);
                        assertEquals("Selected timeframe",name,selectedTimeframeName(selected));
                        return;
                    } catch(Exception e){throw new AssertionError("Timeframe selection "+name,e);}
                }
                android.graphics.Rect b=strip.getVisibleBounds();
                int left=b.left+b.width()/8,right=b.right-b.width()/8;
                int min=Integer.MAX_VALUE,max=-1;
                for(UiObject2 candidate:strip.findObjects(By.clazz("android.widget.Button"))){
                    if(candidate.getVisibleBounds().width()<=0)continue;
                    String label=candidate.getText();
                    if(label==null)continue;
                    try{
                        int ordinal=com.xauusdpro99.data.candle.CandleTimeframe.valueOf(label).ordinal();
                        min=Math.min(min,ordinal);max=Math.max(max,ordinal);
                    }catch(IllegalArgumentException ignored){}
                }
                // The previous fixed direction wasted ten swipes at the W1
                // boundary when the next requested selector was M1.
                boolean towardEarlier=max>=0&&target<min;
                if(max<0||(target>=min&&target<=max))towardEarlier=attempt%2!=0;
                android.util.Log.i("ChartUiTest","TIMEFRAME_SCROLL target="+name+" visible="+min+".."+max+" earlier="+towardEarlier);
                assertTrue("Timeframe swipe injection failed",towardEarlier
                        ?device.swipe(left,b.centerY(),right,b.centerY(),20)
                        :device.swipe(right,b.centerY(),left,b.centerY(),20));
                device.waitForIdle(1000L);
            }
            throw new AssertionError("Timeframe button not reachable: "+name);
        } finally {
            config.setWaitForIdleTimeout(oldIdle);
        }
    }

    // The compact strip can shift as quote labels wrap or the selected marker is laid out.
    // Require fresh, fully visible and stable native/accessibility bounds before a real tap.
    private static android.graphics.Rect compactTimeframeBounds(String name, boolean reveal) {
        final android.graphics.Rect[] result={null};
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                try{
                    java.lang.reflect.Field f=MainActivity.class.getDeclaredField("timeframeButtons");
                    f.setAccessible(true);
                    java.util.Map<?,?> buttons=(java.util.Map<?,?>)f.get(activity);
                    android.widget.Button button=(android.widget.Button)buttons.get(
                            com.xauusdpro99.data.candle.CandleTimeframe.valueOf(name));
                    if(button==null||!button.isShown()||!button.isEnabled()||!button.isClickable()
                            ||button.getWidth()<=0||button.getHeight()<=0)return;
                    if(reveal)button.requestRectangleOnScreen(new android.graphics.Rect(0,0,button.getWidth(),button.getHeight()),true);
                    android.graphics.Rect visible=new android.graphics.Rect();
                    if(!button.getGlobalVisibleRect(visible)||visible.width()!=button.getWidth()
                            ||visible.height()!=button.getHeight())return;
                    int[] location=new int[2];
                    button.getLocationOnScreen(location);
                    result[0]=new android.graphics.Rect(location[0],location[1],
                            location[0]+button.getWidth(),location[1]+button.getHeight());
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                return;
            }
        });
        return result[0];
    }

    private static String selectedTimeframeName(java.lang.reflect.Field field) {
        final String[] name={null};
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                try{name[0]=String.valueOf(field.get(activity));}
                catch(IllegalAccessException e){throw new AssertionError(e);}
            }
        });
        return name[0];
    }

    private static void clickCompactTimeframe(UiDevice device,String name,java.lang.reflect.Field selected,File debug) throws Exception {
        assertTrue("Compact timeframe requires 640x480",device.getDisplayWidth()==640&&device.getDisplayHeight()==480);
        clickStableTimeframe(device,name,selected,debug);
    }

    // Observe real native focus/pressed state while an injected finger remains down.
    // Android may defer long-press dispatch in a scrolling container under live layout load.
    // Never invoke performLongClick or retry a dispatched gesture.
    private static boolean[] d1GestureState(){
        final boolean[] state={false,false,false};
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                try{
                    java.lang.reflect.Field f=MainActivity.class.getDeclaredField("timeframeButtons");
                    f.setAccessible(true);
                    java.util.Map<?,?> buttons=(java.util.Map<?,?>)f.get(activity);
                    android.widget.Button button=(android.widget.Button)buttons.get(com.xauusdpro99.data.candle.CandleTimeframe.D1);
                    if(button!=null){state[0]=button.hasWindowFocus();state[1]=button.isPressed();state[2]=button.isLongClickable();}
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                return;
            }
        });
        return state;
    }

    private static boolean holdD1UntilNativeWindowChanges(android.graphics.Rect bounds){
        boolean[] initial=d1GestureState();
        if(!initial[0]||!initial[2])return false;
        android.app.UiAutomation automation=InstrumentationRegistry.getInstrumentation().getUiAutomation();
        long threshold=android.view.ViewConfiguration.getLongPressTimeout();
        if(!bounds.equals(compactTimeframeBounds("D1",false)))return false;
        long downTime=android.os.SystemClock.uptimeMillis();
        android.view.MotionEvent down=android.view.MotionEvent.obtain(downTime,downTime,android.view.MotionEvent.ACTION_DOWN,bounds.centerX(),bounds.centerY(),0);
        down.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        boolean sent=false,pressed=false,focusChanged=false;
        try{
            sent=automation.injectInputEvent(down,true);
            assertTrue("D1 pointer down was not injected",sent);
            long deadline=downTime+threshold+2000L;
            while(android.os.SystemClock.uptimeMillis()<deadline){
                boolean[] state=d1GestureState();
                pressed|=state[1];
                if(!state[0]){focusChanged=true;break;}
                android.os.SystemClock.sleep(75L);
            }
        }finally{
            down.recycle();
            if(sent){
                long upTime=android.os.SystemClock.uptimeMillis();
                android.view.MotionEvent up=android.view.MotionEvent.obtain(downTime,upTime,android.view.MotionEvent.ACTION_UP,bounds.centerX(),bounds.centerY(),0);
                up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                try{assertTrue("D1 pointer up was not injected",automation.injectInputEvent(up,true));}finally{up.recycle();}
                android.util.Log.i("D1HourlyForecastTest","D1_NATIVE_HOLD durationMs="+(upTime-downTime)+" thresholdMs="+threshold+" pressed="+pressed+" focusChanged="+focusChanged+" bounds="+bounds);
            }
        }
        // Focus transition alone is not proof: the caller checks the exact dialog title,
        // opens the native switch and checks isolation and persistence.
        return true;
    }

    private static void clickStableTimeframe(UiDevice device,String name,java.lang.reflect.Field selected,File debug) throws Exception {
        clickStableTimeframe(device,name,selected,debug,false);
    }

    private static void clickStableTimeframe(UiDevice device,String name,java.lang.reflect.Field selected,File debug,boolean longPress) throws Exception {
        androidx.test.uiautomator.Configurator config=androidx.test.uiautomator.Configurator.getInstance();
        long oldIdle=config.getWaitForIdleTimeout();
        try{
            // Live quote updates and blinking marker can prevent accessibility idle.
            config.setWaitForIdleTimeout(0L);
            compactTimeframeBounds(name,true);
            android.graphics.Rect previous=null,previousAccessibility=null;
            String lastSample="no sample";
            String before=selectedTimeframeName(selected);
            int matches=0,samples=0;
            boolean tapped=false;
            // Require three matching snapshots; validate and inject the real touch in the
            // same bounded loop. Never repeat a touch after injection.
            // On a loaded runner an accessibility sample may itself consume ~17 seconds.
            // Allow a bounded completion window only when two consecutive native AND
            // accessibility samples already agree; mismatches retain the original budget.
            final long started=android.os.SystemClock.elapsedRealtime();
            final long deadline=started+45000L;
            final long stableCompletionDeadline=started+90000L;
            boolean extensionLogged=false;
            while(android.os.SystemClock.elapsedRealtime()<deadline||
                    (matches>=2&&android.os.SystemClock.elapsedRealtime()<stableCompletionDeadline)){
                if(!extensionLogged&&android.os.SystemClock.elapsedRealtime()>=deadline){
                    extensionLogged=true;
                    android.util.Log.i("ChartUiTest","COMPACT_STABLE_SAMPLE_COMPLETION "+name+" matches="+matches+" elapsedMs="+(android.os.SystemClock.elapsedRealtime()-started));
                }
                long sampleStart=android.os.SystemClock.elapsedRealtime();
                samples++;
                android.graphics.Rect nativeBounds=compactTimeframeBounds(name,matches==0);
                android.graphics.Rect accessibility=null;
                try{
                    UiObject2 strip=device.findObject(By.desc("CHART_TIMEFRAME_NAVIGATION"));
                    UiObject2 button=strip==null?null:strip.findObject(By.text(name).clazz("android.widget.Button"));
                    accessibility=button==null?null:button.getVisibleBounds();
                    String pkg=device.getCurrentPackageName();
                    lastSample="native="+nativeBounds+" accessibility="+accessibility+" package="+pkg;
                    if(nativeBounds!=null&&accessibility!=null&&accessibility.contains(nativeBounds.centerX(),nativeBounds.centerY())
                            &&nativeBounds.contains(accessibility.centerX(),accessibility.centerY())
                            &&new android.graphics.Rect(0,0,device.getDisplayWidth(),device.getDisplayHeight()).contains(nativeBounds)
                            &&button.isEnabled()&&button.isClickable()&&PACKAGE.equals(pkg)){
                        matches=nativeBounds.equals(previous)&&accessibility.equals(previousAccessibility)?matches+1:1;
                        if(matches>=3){
                            UiObject2 freshStrip=device.findObject(By.desc("CHART_TIMEFRAME_NAVIGATION"));
                            UiObject2 freshButton=freshStrip==null?null:freshStrip.findObject(By.text(name).clazz("android.widget.Button"));
                            android.graphics.Rect freshAccessibility=freshButton==null?null:freshButton.getVisibleBounds();
                            boolean actionable=freshButton!=null&&freshButton.isEnabled()&&freshButton.isClickable()
                                    &&PACKAGE.equals(device.getCurrentPackageName());
                            // Native geometry LAST: accessibility can block during live layout.
                            android.graphics.Rect current=compactTimeframeBounds(name,false);
                            if(actionable&&nativeBounds.equals(current)&&accessibility.equals(freshAccessibility)
                                    &&freshAccessibility.contains(current.centerX(),current.centerY())){
                                android.util.Log.i("ChartUiTest","COMPACT_TIMEFRAME_TAP "+name+" before="+before+" bounds="+current);
                                if(longPress){
                                    assertEquals("D1",name);
                                    assertEquals("D1 must already be selected",name,before);
                                    if(!holdD1UntilNativeWindowChanges(current)){
                                        android.util.Log.i("D1HourlyForecastTest","D1_NATIVE_HOLD_PRE_TOUCH_RECHECK");
                                        matches=0;previous=null;previousAccessibility=null;
                                        android.os.SystemClock.sleep(150L);
                                        continue;
                                    }
                                }else assertTrue("Compact timeframe touch injection failed: "+name,device.click(current.centerX(),current.centerY()));
                                tapped=true;
                                break;
                            }
                            lastSample="pre-touch native="+nativeBounds+" -> "+current+
                                    " accessibility="+accessibility+" -> "+freshAccessibility+" actionable="+actionable;
                            android.util.Log.i("ChartUiTest","COMPACT_PRE_TOUCH_RECHECK "+name+" "+lastSample);
                            matches=0;
                        }
                    }else{
                        android.util.Log.i("ChartUiTest","COMPACT_BOUNDS_MISMATCH "+name+" "+lastSample);
                        matches=0;
                    }
                }catch(androidx.test.uiautomator.StaleObjectException stale){
                    lastSample="stale accessibility before touch: "+name;
                    android.util.Log.i("ChartUiTest","COMPACT_PRE_TOUCH_RECHECK "+lastSample);
                    matches=0;
                }
                lastSample+=" samples="+samples+" matches="+matches+" sampleMs="+(android.os.SystemClock.elapsedRealtime()-sampleStart);
                previous=nativeBounds;
                previousAccessibility=accessibility;
                android.os.SystemClock.sleep(150L);
            }
            assertTrue("Compact timeframe bounds not settled/tapped: "+name+" "+lastSample,tapped);
            if(longPress)return; // Caller verifies the actual native dialog and its switches.
            long stateDeadline=android.os.SystemClock.elapsedRealtime()+15000L;
            String actual=null;
            while(android.os.SystemClock.elapsedRealtime()<stateDeadline){
                actual=selectedTimeframeName(selected);
                if(name.equals(actual))break;
                android.os.SystemClock.sleep(100L);
            }
            android.util.Log.i("ChartUiTest","COMPACT_TIMEFRAME_TAP_RESULT "+name+" actual="+actual+" boundsAfter="+compactTimeframeBounds(name,false));
            org.junit.Assert.assertEquals("Compact actual timeframe after tap",name,actual);
            config.setWaitForIdleTimeout(oldIdle);
            device.waitForIdle();
        }catch(Exception | AssertionError failure){
            device.takeScreenshot(new File(debug,"compact_timeframe_failed_"+name+".png"));
            try{device.dumpWindowHierarchy(new File(debug,"compact_timeframe_failed_"+name+".xml"));}
            catch(Exception diagnostic){failure.addSuppressed(diagnostic);}
            throw failure;
        }finally{
            config.setWaitForIdleTimeout(oldIdle);
        }
    }

    private static void captureAllPages(UiDevice device, File output, String orientation) throws Exception {
        captureAllPages(device,output,orientation,true);
    }

    private static void captureAllPages(UiDevice device, File output, String orientation, boolean exerciseControls) throws Exception {
        captureAllPages(device,output,orientation,exerciseControls,PAGES);
    }

    private static void captureAllPages(UiDevice device, File output, String orientation, boolean exerciseControls,String[] pages) throws Exception {
        File debug = new File(output, "debug");
        if (!debug.exists()) debug.mkdirs();
        for (String page : pages) {
            awaitOrientation(device, orientation.equals("portrait"));
            UiObject2 nav = waitForText(device, page, 3_000L);
            for (int attempt = 0; nav == null && attempt < 12; attempt++) {
                UiObject2 strip = device.wait(Until.findObject(By.desc("MAIN_PAGE_NAVIGATION")), 5_000L);
                assertTrue("Main navigation strip missing", strip != null);
                android.graphics.Rect bounds = strip.getVisibleBounds();
                int left = bounds.left + bounds.width()/8;
                int right = bounds.right - bounds.width()/8;
                int y = bounds.centerY();
                if (attempt < 6) device.swipe(right, y, left, y, 25);
                else device.swipe(left, y, right, y, 25);
                device.waitForIdle(2_000L);
                nav = waitForText(device, page, 1_500L);
            }
            if (nav == null) {
                device.takeScreenshot(new File(debug, orientation + "_missing_" + page.replace(' ', '_') + ".png"));
                device.dumpWindowHierarchy(new File(debug, orientation + "_missing_" + page.replace(' ', '_') + ".xml"));
                throw new AssertionError("Navigation tab not found: " + page);
            }
            boolean compactNotifications=orientation.equals("landscape")&&!exerciseControls
                    &&device.getDisplayWidth()==640&&device.getDisplayHeight()==480&&page.equals("NOTIFICATIONS");
            if(compactNotifications){
                // A partially visible accessibility node is not proof of full label
                // readability. Scroll the real strip all the way to the card.
                for(int attempt=0;attempt<8&&!compactNotificationLabelFullyVisible();attempt++){
                    UiObject2 strip=device.wait(Until.findObject(By.desc("MAIN_PAGE_NAVIGATION")),5000L);
                    assertNotNull("Compact notification strip missing",strip);
                    android.graphics.Rect bounds=strip.getVisibleBounds();
                    int left=bounds.left+bounds.width()/8,right=bounds.right-bounds.width()/8;
                    device.swipe(attempt<4?right:left,bounds.centerY(),attempt<4?left:right,bounds.centerY(),25);
                    device.waitForIdle(2000L);
                }
                assertTrue("Full compact notification card must be visible",compactNotificationLabelFullyVisible());
                UiObject2 compactStrip=device.wait(Until.findObject(By.desc("MAIN_PAGE_NAVIGATION")),5000L);
                assertNotNull("Compact notification strip missing after scroll",compactStrip);
                nav=compactStrip.findObject(By.text("NOTIFICATIONS").clazz("android.widget.Button"));
                assertNotNull("Full compact notification button missing",nav);
            }
            nav.click();
            device.waitForWindowUpdate(PACKAGE, 5_000L);
            device.waitForIdle(5_000L);
            if(compactNotifications){
                assertRobotPageSelected(page);
                android.util.Log.i("ChartUiTest","COMPACT_NOTIFICATION_LABEL_ONE_LINE_NATIVE_TAP_VERIFIED");
            }
            // Anchors are matched against both initial and live-rendered TextViews
            // in MainActivity. Indicator and signal summaries change their full heading
            // after data arrives, so use stable shared keywords for those two pages.
            String anchor = page.equals("LIVE CHART") ? "LIVE_CANDLE_CHART"
                : page.equals("MARKET JOURNEY") ? "MARKET JOURNEY"
                : page.equals("INDICATOR CENTER") ? "INDICATOR"
                : page.equals("SIGNAL CENTER") ? "SIGNAL or PREDIKSI CANDLE BERIKUTNYA"
                : page.equals("NEWS") ? "ECONOMIC CALENDAR"
                : page.equals("NOTIFICATIONS") ? "VOICE ENGINE & NOTIFICATION CENTER"
                : null;
            assertTrue("No audited content anchor configured for page: " + page, anchor != null);
            BySelector contentSelector = page.equals("LIVE CHART") ? By.pkg(PACKAGE).desc("LIVE_CANDLE_CHART") : page.equals("INDICATOR CENTER") ? By.pkg(PACKAGE).clazz("android.widget.TextView").text(java.util.regex.Pattern.compile("(?s).*(INDICATOR|INDIKATOR).*")) : page.equals("SIGNAL CENTER") ? By.pkg(PACKAGE).clazz("android.widget.TextView").text(java.util.regex.Pattern.compile("(?s).*(SIGNAL CENTER|SIGNAL QUALITY|PREDIKSI CANDLE BERIKUTNYA).*")) : By.pkg(PACKAGE).clazz("android.widget.TextView").textContains(anchor);
            boolean contentVisible = device.wait(Until.hasObject(contentSelector), 15_000L);
            // Reacquire the exact button inside the navigation strip, not a page text node.
            // The failed hierarchy showed NEWS still visible and NOTIFICATIONS fully visible.
            for(int retry=0; !contentVisible && retry<3; retry++){
                UiObject2 strip=device.findObject(By.desc("MAIN_PAGE_NAVIGATION"));
                UiObject2 retryNav=strip==null?null:strip.findObject(By.text(page).clazz("android.widget.Button"));
                if(retryNav==null)break;
                android.graphics.Rect bounds=retryNav.getVisibleBounds();
                android.util.Log.i("PageNavigationAudit","Retry "+retry+" page="+page+" bounds="+bounds);
                if(bounds.width()>0&&bounds.height()>0)device.click(bounds.centerX(),bounds.centerY());
                contentVisible=device.wait(Until.hasObject(contentSelector),10_000L);
            }
            if(page.equals("LIVE CHART")&&contentVisible)verifyBaimHeaderAndQuotePrivacy();
            if(page.equals("INDICATOR CENTER")&&contentVisible)verifyIndicatorRowColors(device);
            if(page.equals("NEWS")&&contentVisible)verifyNewsParagraphColors();
            if (!exerciseControls && page.equals("LIVE CHART") && contentVisible) {
                // Exercise every actual compact timeframe button, including off-screen choices.
                java.lang.reflect.Field selected = MainActivity.class.getDeclaredField("selectedTimeframe");
                selected.setAccessible(true);
                for (String tf : new String[]{"M1","M2","M3","M5","M15","M30","H1","H4","H8","H12","D1","W1","M1"}) {
                    clickCompactTimeframe(device, tf, selected, debug);
                    final String[] actual = {null};
                    InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                        for (android.app.Activity activity : androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)) {
                            if (activity instanceof MainActivity) {
                                try { actual[0] = String.valueOf(selected.get(activity)); }
                                catch (IllegalAccessException e) { throw new AssertionError(e); }
                            }
                        }
                    });
                    org.junit.Assert.assertEquals("Compact timeframe selection " + tf, tf, actual[0]);
                    UiObject2 activeStrip=device.findObject(By.desc("CHART_TIMEFRAME_NAVIGATION"));
                    assertTrue("Active timeframe strip missing",activeStrip!=null);
                    UiObject2 activeButton=activeStrip.findObject(By.text(tf));
                    assertTrue("Active timeframe marker selection missing "+tf,activeButton!=null && activeButton.isSelected());
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                        for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                            if(!(activity instanceof MainActivity))continue;
                            try{
                                java.lang.reflect.Field f=MainActivity.class.getDeclaredField("timeframeButtons");
                                f.setAccessible(true);
                                java.util.Map<?,?> buttons=(java.util.Map<?,?>)f.get(activity);
                                int markers=0;
                                for(Object value:buttons.values()){
                                    android.widget.Button button=(android.widget.Button)value;
                                    if(button.getCompoundDrawables()[0]!=null){
                                        markers++;
                                        android.graphics.Rect visible=new android.graphics.Rect();
                                        assertTrue("Active button clipped "+tf,button.getGlobalVisibleRect(visible)&&visible.width()==button.getWidth());
                                    }
                                }
                                org.junit.Assert.assertEquals("Exactly one marker",1,markers);
                            }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                        }
                    });
                    android.util.Log.i("ChartUiTest", "COMPACT_TIMEFRAME_SELECTION_VERIFIED " + tf);
                }
                selectEmaOffForEvidence(device);
                click(device,"EMA: OFF");
                verifyEmaRender(device);
                // Renderer helper returns after a click; wait for both UI and native state.
                if(device.hasObject(By.text("EMA: OFF")))click(device,"EMA: OFF");
                assertTrue("EMA10 button not active before evidence",device.wait(Until.hasObject(By.text("EMA: 10")),10000L));
                InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                    for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                        View view=findChart(activity.getWindow().getDecorView());
                        if(!(view instanceof LiveCandleChartView))continue;
                        LiveCandleChartView chart=(LiveCandleChartView)view;
                        org.junit.Assert.assertEquals("EMA10 evidence native state","10",chart.chartEmaSelection());
                        assertTrue("EMA10 evidence needs actual closed history",chart.chartClosedCount()>=11);
                        android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(chart.getWidth(),chart.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
                        try{chart.draw(new android.graphics.Canvas(bitmap));}finally{bitmap.recycle();}
                        assertTrue("EMA10 evidence path missing",chart.chartEmaRenderedPoints()>=2);
                        return;
                    }
                    throw new AssertionError("EMA10 evidence chart missing");
                });
                device.waitForIdle(2000L);
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                assertTrue("Compact EMA-on screenshot failed",device.takeScreenshot(new File(debug,"compact_ema10_visual.png")));
                device.dumpWindowHierarchy(new File(debug,"compact_ema10_visual.xml"));
                android.util.Log.i("ChartUiTest","COMPACT_EMA10_VISUAL_CAPTURED");
                // Restore default overlay after verifying the real compact renderer.
                for(String period:new String[]{"10","20","50","100","200"})click(device,"EMA: "+period);
                for(String indicator:new String[]{"RSI14","MOM14","ADX14","ATR14"}){
                    assertTrue("Compact indicator button missing "+indicator,device.wait(Until.hasObject(By.text("INDICATOR: "+indicator)),10000L));
                    InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                        for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                            if(!(activity instanceof MainActivity))continue;
                            try{
                                java.lang.reflect.Field selectedIndicator=MainActivity.class.getDeclaredField("selectedChartIndicator");
                                java.lang.reflect.Field label=MainActivity.class.getDeclaredField("chartIndicatorLabel");
                                selectedIndicator.setAccessible(true);label.setAccessible(true);
                                org.junit.Assert.assertEquals("Compact indicator state",indicator,selectedIndicator.get(activity));
                                String value=((android.widget.TextView)label.get(activity)).getText().toString();
                                assertTrue("Compact indicator label mismatch "+value,value.startsWith(indicator+" • ")||value.equals(indicator+": DATA UNAVAILABLE"));
                                android.util.Log.i("ChartUiTest","COMPACT_INDICATOR_VALUE "+value);
                                return;
                            }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                        }
                        throw new AssertionError("MainActivity not resumed");
                    });
                    click(device,"INDICATOR: "+indicator);
                }
                assertTrue("Indicator wraparound failed",device.wait(Until.hasObject(By.text("INDICATOR: RSI14")),10000L));
                android.util.Log.i("ChartUiTest","COMPACT_SELECTOR_BINDING_VERIFIED");
                // Verify the real compact OHLC dialog, its complete snapshot text and reopening.
                for(int attempt=0;attempt<2;attempt++){
                    click(device,"DETAIL OHLC");
                    assertTrue("Compact OHLC dialog title missing",device.wait(Until.hasObject(By.textContains("OHLC — seluruh timeframe")),10000L));
                    InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                        for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                            if(!(activity instanceof MainActivity))continue;
                            try{
                                java.lang.reflect.Field summary=MainActivity.class.getDeclaredField("candleSummary");
                                summary.setAccessible(true);
                                String value=((android.widget.TextView)summary.get(activity)).getText().toString();
                                assertTrue("OHLC summary empty",!value.trim().isEmpty());
                                return;
                            }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                        }
                        throw new AssertionError("MainActivity not resumed");
                    });
                    assertTrue("Compact OHLC screenshot failed",device.takeScreenshot(new File(debug,"compact_ohlc_"+attempt+".png")));
                    device.dumpWindowHierarchy(new File(debug,"compact_ohlc_"+attempt+".xml"));
                    click(device,"TUTUP");
                    assertTrue("OHLC dialog did not close",device.wait(Until.gone(By.textContains("OHLC — seluruh timeframe")),10000L));
                    assertTrue("OHLC control not restored",device.wait(Until.hasObject(By.text("DETAIL OHLC")),10000L));
                }
                android.util.Log.i("ChartUiTest","COMPACT_OHLC_OPEN_CLOSE_REOPEN_VERIFIED");
                verifyActiveTimeframeBlink();
                long readyDeadline = android.os.SystemClock.elapsedRealtime() + 90_000L;
                int[] state = chartState();
                while (state[0] < 2 && android.os.SystemClock.elapsedRealtime() < readyDeadline) {
                    android.os.SystemClock.sleep(500L);
                    state = chartState();
                }
                if (state[0] < 2) {
                    device.takeScreenshot(new File(debug, "compact_chart_data_unavailable.png"));
                    device.dumpWindowHierarchy(new File(debug, "compact_chart_data_unavailable.xml"));
                    throw new AssertionError("Compact chart actual history not ready; closed=" + state[0]);
                }
                // Cached candles prove geometry only. Wait separately for a live
                // chart label, without treating provider unavailability as live evidence.
                long liveDeadline=android.os.SystemClock.elapsedRealtime()+60000L;
                boolean liveReady=false;
                while(android.os.SystemClock.elapsedRealtime()<liveDeadline){
                    UiObject2 live=device.findObject(By.pkg(PACKAGE).clazz("android.widget.TextView").text("LIVE    Background Monitoring"));
                    UiObject2 stale=device.findObject(By.pkg(PACKAGE).textContains("STALE HISTORIS"));
                    if(live!=null && stale==null && chartState()[0]>=2){
                        // The canvas status is not exposed as a text node; verify
                        // snapshot provenance through the activity on its UI thread.
                        final boolean[] fresh={false};
                        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                            for(android.app.Activity activity:androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)){
                                if(activity instanceof MainActivity)fresh[0]=((MainActivity)activity).compactM1LiveEvidence();
                            }
                        });
                        if(fresh[0]){liveReady=true;break;}
                    }
                    android.os.SystemClock.sleep(500L);
                }
                android.util.Log.i("ChartUiTest","COMPACT_M1_UI_EVIDENCE liveLabel="+(device.findObject(By.pkg(PACKAGE).clazz("android.widget.TextView").text("LIVE    Background Monitoring"))!=null)
                    +" staleLabel="+(device.findObject(By.pkg(PACKAGE).textContains("STALE HISTORIS"))!=null)
                    +" closed="+chartState()[0]);
                android.util.Log.i("ChartUiTest",liveReady?"COMPACT_M1_LIVE_READY":"COMPACT_M1_LIVE_NOT_VERIFIED");
                android.graphics.Rect bounds = awaitNativeChartBounds(device);
                assertTrue("Compact chart visible area too short", bounds.height() >= device.getDisplayHeight()/6);
                android.util.Log.i("ChartUiTest", "Compact actual M1 history ready; closed=" + state[0] + "; bounds=" + bounds);
            }
            if(page.equals("LIVE CHART") && contentVisible){
                UiObject2 zone=device.wait(Until.findObject(By.desc("ZONE_POSITION_DETAILS")),10000L);
                assertTrue("Zone detail control missing",zone!=null);
                android.graphics.Rect zb=zone.getVisibleBounds();
                assertTrue("Zone control not visible",zb.width()>0&&zb.height()>0);
                device.click(zb.centerX(),zb.centerY());
                assertTrue("Zone dialog missing",device.wait(Until.hasObject(By.text("POSISI HARGA LIVE — SUPPLY / DEMAND")),10000L));
                assertTrue("Zone dialog content missing",device.wait(Until.hasObject(By.textStartsWith("POSISI HARGA LIVE")),10000L));
                assertTrue("Zone dialog screenshot failed",device.takeScreenshot(new File(debug,orientation+"_zone_dialog.png")));
                device.dumpWindowHierarchy(new File(debug,orientation+"_zone_dialog.xml"));
                if("landscape".equals(orientation)&&exerciseControls) auditZoneLiveRecovery(device,debug);
                click(device,"TUTUP");
                boolean closed=device.wait(Until.hasObject(By.desc("LIVE_CANDLE_CHART")),10000L);
                if(!closed){
                    device.takeScreenshot(new File(debug,orientation+"_zone_dialog_close_failed.png"));
                    device.dumpWindowHierarchy(new File(debug,orientation+"_zone_dialog_close_failed.xml"));
                }
                assertTrue("Zone dialog did not close",closed);
                android.util.Log.i("ChartUiTest","ZONE_DIALOG_OPEN_CLOSE_VERIFIED "+orientation+" exerciseControls="+exerciseControls);
            }
            String pageKey = page.toLowerCase().replace(' ', '_');
            // Keep a hierarchy snapshot for every page, not only failed pages.
            device.dumpWindowHierarchy(new File(debug, orientation + "_" + pageKey + ".xml"));
            if (!contentVisible) {
                device.takeScreenshot(new File(debug, orientation + "_missing_content_" + pageKey + ".png"));
                device.dumpWindowHierarchy(new File(debug, orientation + "_missing_content_" + pageKey + ".xml"));
                throw new AssertionError("Page content not visible after navigation: " + page
                    + "; foreground=" + device.getCurrentPackageName()
                    + "; expected text contains=" + anchor);
            }
            boolean historicalRiskExpected=false;
            if (exerciseControls && page.equals("NOTIFICATIONS")) {
                // Exercise both states, then leave voice enabled for acceptance screenshots.
                if (!device.hasObject(By.text("SUARA: AKTIF")))
                    click(device, "SUARA: NONAKTIF");
                assertTrue("Voice enable failed", device.wait(Until.hasObject(By.text("SUARA: AKTIF")), 10000L));
                click(device, "SUARA: AKTIF");
                assertTrue("Voice disable failed", device.wait(Until.hasObject(By.text("SUARA: NONAKTIF")), 10000L));
                click(device, "SUARA: NONAKTIF");
                assertTrue("Voice restore failed", device.wait(Until.hasObject(By.text("SUARA: AKTIF")), 10000L));
            }
            if (!exerciseControls && page.equals("NOTIFICATIONS")) {
                String before=device.hasObject(By.text("SUARA: NONAKTIF"))?"SUARA: NONAKTIF":"SUARA: AKTIF";
                // Reveal either state even when the control starts outside the compact viewport.
                final String[] state={null};
                InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                    for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                        if(!(activity instanceof MainActivity))continue;
                        java.util.ArrayList<View> matches=new java.util.ArrayList<>();
                        activity.getWindow().getDecorView().findViewsWithText(matches,"SUARA:",View.FIND_VIEWS_WITH_TEXT);
                        for(View v:matches)if(v instanceof android.widget.Button && v.isShown()){
                            String label=((android.widget.Button)v).getText().toString();
                            if(label.equals("SUARA: AKTIF")||label.equals("SUARA: NONAKTIF"))state[0]=label;
                        }
                    }
                });
                assertTrue("Compact voice control missing",state[0]!=null);
                before=state[0];
                String after=before.equals("SUARA: AKTIF")?"SUARA: NONAKTIF":"SUARA: AKTIF";
                findSettingsControl(device,By.pkg(PACKAGE).text(before),before).click();
                assertTrue("Compact voice toggle failed",device.wait(Until.hasObject(By.text(after)),10000L));
                findSettingsControl(device,By.pkg(PACKAGE).text(after),after).click();
                assertTrue("Compact voice restore failed",device.wait(Until.hasObject(By.text(before)),10000L));
                android.util.Log.i("SettingsUiAudit","COMPACT_VOICE_TOGGLE_RESTORE_VERIFIED");
            }
            Thread.sleep(350L);
            File screenshot = new File(output,
                orientation + "_" + page.toLowerCase().replace(' ', '_') + ".png");
            assertTrue("Screenshot failed for " + page + " (" + orientation + ")",
                device.takeScreenshot(screenshot));
            if (!exerciseControls && page.equals("LIVE CHART")) {
                auditCompactLevelDetails(device, debug);
            }
            if (!exerciseControls && page.equals("INDICATOR CENTER")) auditActualZoneBounds();
            if (page.equals("SIGNAL CENTER")) {
                // Keep the resting screenshot (including the new voice switch), then
                // use real swipes to reveal and verify the original score summary.
                revealSignalSummary(device,debug,orientation);
                historicalRiskExpected=auditRenderedScores(device);
            }
            if (!exerciseControls && page.equals("SIGNAL CENTER")) auditHistoricalRiskReplay();
            if (page.equals("SIGNAL CENTER")) {
                auditRiskEvidence(device, debug, orientation,historicalRiskExpected);
            }
            // Capture the resting News page before deliberately triggering manual
            // feedback. Keep the manual refresh and configuration dialog checks.
            if (!exerciseControls && page.equals("NEWS")) {
                auditCompactCalendarSettings(device, debug);
            }
            if (!exerciseControls && page.equals("NOTIFICATIONS")) {
                auditCompactNotificationDialogs(device, debug);
            }
            if (exerciseControls && page.equals("NEWS")) {
                click(device, "REFRESH ECONOMIC CALENDAR");
                if (orientation.equals("landscape")) auditDialog(device, "ATUR SUMBER KALENDER EKONOMI", "Sumber kalender ekonomi", "BATAL");
            }
            if (!page.equals("LIVE CHART")) auditPageEnd(device,debug,orientation,page);

        }
    }

    private static void revealSignalSummary(UiDevice device, File debug, String orientation) throws Exception {
        BySelector summary=By.pkg(PACKAGE).clazz("android.widget.TextView")
            .text(java.util.regex.Pattern.compile("(?s).*(SIGNAL CENTER|SIGNAL QUALITY).*"));
        for(int attempt=0;attempt<=16;attempt++){
            UiObject2 card=device.findObject(summary);
            if(card!=null){
                android.graphics.Rect b=card.getVisibleBounds();
                if(b.width()>0&&b.height()>0){
                    device.dumpWindowHierarchy(new File(debug,orientation+"_signal_summary_visible.xml"));
                    assertTrue("Signal summary screenshot failed",device.takeScreenshot(new File(debug,orientation+"_signal_summary_visible.png")));
                    android.util.Log.i("SignalUiAudit","SIGNAL_SUMMARY_REACHABLE_AFTER_ZONE_SWITCH "+orientation+" attempts="+attempt+" bounds="+b);
                    return;
                }
            }
            if(attempt==16)break;
            UiObject2 scroll=device.findObject(By.pkg(PACKAGE).clazz("android.widget.ScrollView").scrollable(true));
            if(scroll==null)break;
            android.graphics.Rect b=scroll.getVisibleBounds();
            int top=b.top+b.height()/3,bottom=b.bottom-b.height()/3;
            assertTrue("Signal viewport cannot be swiped",bottom>top);
            boolean down=attempt<8;
            assertTrue("Signal summary swipe failed",device.swipe(b.centerX(),down?bottom:top,b.centerX(),down?top:bottom,25));
            device.waitForIdle(1000L);
        }
        device.dumpWindowHierarchy(new File(debug,orientation+"_signal_summary_unreachable.xml"));
        device.takeScreenshot(new File(debug,orientation+"_signal_summary_unreachable.png"));
        throw new AssertionError("Signal Center score summary not reachable by actual viewport scroll");
    }

    // Independent geometric checks on the actual activity snapshot, including stale chart-only data.
    private static void auditHistoricalRiskReplay() throws Exception {
        final java.util.Map<Object,Object> copy=new java.util.HashMap<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                try {
                    java.lang.reflect.Field field=MainActivity.class.getDeclaredField("latestSnapshots");
                    field.setAccessible(true);
                    copy.putAll((java.util.Map<?,?>)field.get(activity));
                    return;
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
            }
            throw new AssertionError("MainActivity not resumed");
        });
        EntryRiskHistoricalReplay.audit(copy);
    }

    private static void auditActualZoneBounds() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                try {
                    java.lang.reflect.Field field=MainActivity.class.getDeclaredField("latestSnapshots");
                    field.setAccessible(true);
                    java.util.Map<?,?> snapshots=(java.util.Map<?,?>)field.get(activity);
                    long now=System.currentTimeMillis();
                    int checked=0, zones=0;
                    for(Object value:snapshots.values()){
                        com.xauusdpro99.data.candle.CandleEngine.Snapshot s=(com.xauusdpro99.data.candle.CandleEngine.Snapshot)value;
                        if(s.closed.isEmpty())continue;
                        java.util.List<com.xauusdpro99.data.candle.Candle> bars=new java.util.ArrayList<>();
                        for(com.xauusdpro99.data.candle.Candle c:s.closed)
                            if(c!=null&&!c.isOpen&&c.timeframe==s.timeframe&&c.isClosedAt(now)&&com.xauusdpro99.data.candle.CandleEngine.isValid(c,now))bars.add(c);
                        bars.sort(java.util.Comparator.comparingLong(c->c.openTimeMs));
                        if(bars.size()<8)continue;
                        double price=bars.get(bars.size()-1).close;
                        com.xauusdpro99.data.structure.SupplyDemandEngine engine=new com.xauusdpro99.data.structure.SupplyDemandEngine();
                        com.xauusdpro99.data.structure.SupplyDemandEngine.Result result=engine.analyzeForChart(s,price,now);
                        for(com.xauusdpro99.data.structure.SupplyDemandEngine.Zone z:result.zones){
                            assertTrue("Invalid zone bounds",Double.isFinite(z.lower)&&Double.isFinite(z.upper)&&z.lower<=z.upper);
                            org.junit.Assert.assertEquals(s.timeframe.name(),z.timeframe);
                            org.junit.Assert.assertEquals(Math.max(0d,Math.max(z.lower-price,price-z.upper)),z.distance,1e-8);
                            boolean matched=false;
                            for(int end=0;end<bars.size();end++){
                                if(bars.get(end).closeTimeMs()!=z.formedAtMs)continue;
                                double high=Double.NEGATIVE_INFINITY,low=Double.POSITIVE_INFINITY;
                                for(int start=end;start>=Math.max(0,end-2);start--){
                                    high=Math.max(high,bars.get(start).high);low=Math.min(low,bars.get(start).low);
                                    if(Math.abs(high-z.upper)<1e-8&&Math.abs(low-z.lower)<1e-8)matched=true;
                                }
                            }
                            assertTrue("Zone has no matching actual base OHLC",matched);
                            zones++;
                        }
                        if(s.sourceStatus!=com.xauusdpro99.data.candle.CandleEngine.SourceStatus.LIVE)
                            assertTrue("Non-live trading zones leaked",engine.analyze(s,price,now).zones.isEmpty());
                        checked++;
                        android.util.Log.i("ActualZoneAudit","ACTUAL_ZONE_BOUNDS "+s.timeframe+" "+s.sourceStatus+" bars="+bars.size()+" zones="+result.zones.size());
                    }
                    android.util.Log.i("ActualZoneAudit","ACTUAL_ZONE_BOUNDS_SUMMARY timeframes="+checked+" zones="+zones);
                    return;
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
            }
            throw new AssertionError("MainActivity not resumed");
        });
    }

    // Locate the visible page's actual scroll container, not a hidden tab.
    private static android.widget.ScrollView visiblePageScroll(View view){
        if(!view.isShown())return null;
        if(view instanceof android.widget.ScrollView)return (android.widget.ScrollView)view;
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                android.widget.ScrollView found=visiblePageScroll(group.getChildAt(i));
                if(found!=null)return found;
            }
        }
        return null;
    }

    private static android.widget.ScrollView activePageScroll(){
        for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
            if(!(activity instanceof MainActivity))continue;
            android.widget.ScrollView found=visiblePageScroll(activity.getWindow().getDecorView());
            if(found!=null)return found;
        }
        throw new AssertionError("Visible page ScrollView missing");
    }

    // Snapshot on the main thread: last nonblank text line must lie within
    // the actual visible TextView rectangle, not merely exist in its text.
    private static final class PageEnd {
        int offset;
        boolean moreUp,moreDown,lastLineVisible;
        String lastLine="";
        android.graphics.Rect bounds=new android.graphics.Rect();
    }

    private static PageEnd pageEnd(boolean seekEnd){
        PageEnd result=new PageEnd();
        // Wait for the resumed page to publish its native scroll container.
        long deadline=android.os.SystemClock.elapsedRealtime()+10000L;
        java.util.concurrent.atomic.AtomicBoolean ready=new java.util.concurrent.atomic.AtomicBoolean();
        do {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                    if(activity instanceof MainActivity && visiblePageScroll(activity.getWindow().getDecorView())!=null)ready.set(true);
                }
            });
            if(!ready.get())android.os.SystemClock.sleep(100L);
        }while(!ready.get()&&android.os.SystemClock.elapsedRealtime()<deadline);
        assertTrue("Visible page ScrollView missing",ready.get());
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            android.widget.ScrollView scroll=activePageScroll();
            assertTrue("Page scroll content missing",scroll.getChildCount()==1
                    &&scroll.getChildAt(0) instanceof android.view.ViewGroup);
            android.view.ViewGroup content=(android.view.ViewGroup)scroll.getChildAt(0);
            if(seekEnd)scroll.scrollTo(0,content.getHeight());
            result.offset=scroll.getScrollY();
            result.moreUp=scroll.canScrollVertically(-1);
            result.moreDown=scroll.canScrollVertically(1);
            assertTrue("Page scroll bounds missing",scroll.getGlobalVisibleRect(result.bounds));
            int[] scrollLocation=new int[2];
            scroll.getLocationOnScreen(scrollLocation);
            result.bounds.set(scrollLocation[0],scrollLocation[1],
                    scrollLocation[0]+scroll.getWidth(),scrollLocation[1]+scroll.getHeight());
            assertTrue("Page content empty",content.getChildCount()>0);
            View tail=content.getChildAt(content.getChildCount()-1);
            assertTrue("Expected terminal summary TextView",tail instanceof android.widget.TextView);
            android.widget.TextView summary=(android.widget.TextView)tail;
            android.text.Layout layout=summary.getLayout();
            if(layout==null||layout.getLineCount()==0)return;
            String value=summary.getText().toString();
            int line=layout.getLineCount()-1;
            while(line>=0){
                int start=layout.getLineStart(line),end=layout.getLineEnd(line);
                if(start>=0&&end<=value.length()&&end>=start){
                    result.lastLine=value.substring(start,end).trim();
                    if(!result.lastLine.isEmpty())break;
                }
                line--;
            }
            if(line<0)return;
            android.graphics.Rect visible=new android.graphics.Rect();
            if(!summary.getLocalVisibleRect(visible))return;
            int top=summary.getTotalPaddingTop()+layout.getLineTop(line)-summary.getScrollY();
            int bottom=summary.getTotalPaddingTop()+layout.getLineBottom(line)-summary.getScrollY();
            float left=summary.getTotalPaddingLeft()+layout.getLineLeft(line)-summary.getScrollX();
            float right=summary.getTotalPaddingLeft()+layout.getLineRight(line)-summary.getScrollX();
            result.lastLineVisible=top>=visible.top-1&&bottom<=visible.bottom+1
                    &&left>=visible.left-1&&right<=visible.right+1;
        });
        return result;
    }

    private static void auditPageEnd(UiDevice device,File debug,String orientation,String page) throws Exception {
        String key=orientation+"_"+page.toLowerCase(java.util.Locale.US).replace(' ','_')+"_end";
        try{
            // Bounded seek for arbitrarily long structure/indicator reports.
            // Then require a genuine screen swipe away from and back to the end.
            if("News".equalsIgnoreCase(page)){
                // Refresh is asynchronous; do not certify the short loading placeholder.
                PageEnd ready=pageEnd(false);
                long deadline=android.os.SystemClock.elapsedRealtime()+45000L;
                while((ready.lastLine.isEmpty()||ready.lastLine.contains("MENGAMBIL KALENDER"))
                        &&android.os.SystemClock.elapsedRealtime()<deadline){
                    android.os.SystemClock.sleep(250L);
                    ready=pageEnd(false);
                }
                assertTrue("News refresh did not finish before scroll audit",
                        !ready.lastLine.isEmpty()&&!ready.lastLine.contains("MENGAMBIL KALENDER"));
                android.util.Log.i("PageScrollAudit","NEWS_REFRESH_SETTLED_BEFORE_SCROLL "+orientation+" last="+ready.lastLine);
            }
            PageEnd end=pageEnd(true);
            for(int i=0;i<12&&(!end.lastLineVisible||end.moreDown);i++){
                android.os.SystemClock.sleep(150L);
                end=pageEnd(true);
            }
            assertTrue("Terminal text missing or clipped: "+page+" last="+end.lastLine,!end.lastLine.isEmpty()&&end.lastLineVisible&&!end.moreDown);
            if(end.moreUp){
                // #1060: the native NEWS viewport was visible and scrollable, but
                // the single short swipe produced no offset change while the renderer
                // logged ~800-900 ms frames. Wait for native input acquisition and
                // retry only from a genuinely verified terminal position.
                boolean moved=false;
                for(int attempt=0;attempt<3&&!moved;attempt++){
                    device.waitForIdle(1000L);
                    PageEnd before=pageEnd(false);
                    assertTrue("Page no longer at verified end before gesture: "+page,
                            before.moreUp&&!before.moreDown&&before.lastLineVisible);
                    android.graphics.Rect b=before.bounds;
                    int x=b.centerX(),top=b.top+b.height()/4,bottom=b.bottom-b.height()/4;
                    assertTrue("Page scroll viewport too short: "+page,bottom>top);
                    boolean dispatched=device.swipe(x,top,x,bottom,30+30*attempt);
                    PageEnd away=pageEnd(false);
                    long gestureDeadline=android.os.SystemClock.elapsedRealtime()+3500L;
                    do {
                        // More content below distinguishes actual travel away from
                        // the terminal edge from a shrinking/reflowed report.
                        moved=dispatched&&away.offset<before.offset&&away.moreDown
                                &&away.bounds.equals(before.bounds);
                        if(moved||android.os.SystemClock.elapsedRealtime()>=gestureDeadline)break;
                        android.os.SystemClock.sleep(150L);
                        away=pageEnd(false);
                    }while(true);
                    android.util.Log.i("PageScrollAudit","PAGE_AWAY_NATIVE_GESTURE "+orientation+" "+page+
                            " attempt="+(attempt+1)+" dispatched="+dispatched+
                            " before="+before.offset+" after="+away.offset+
                            " moreDown="+away.moreDown+" moved="+moved);
                    if(!moved&&attempt<2){
                        // Never programmatically reset the offset and never retry
                        // after a partial/ambiguous movement or different viewport.
                        assertTrue("Gesture changed page without verified upward travel: "+page,
                                away.offset==before.offset&&!away.moreDown&&away.lastLineVisible
                                        &&away.bounds.equals(before.bounds));
                    }
                }
                assertTrue("Page did not scroll away from end: "+page,moved);
                for(int i=0;i<12;i++){
                    PageEnd now=pageEnd(false);
                    if(!now.moreDown&&now.lastLineVisible)break;
                    android.graphics.Rect b=now.bounds;
                    int x=b.centerX(),top=b.top+b.height()/4,bottom=b.bottom-b.height()/4;
                    assertTrue("Page return viewport too short: "+page,bottom>top);
                    assertTrue("Page return swipe failed: "+page,device.swipe(x,bottom,x,top,30));
                    android.os.SystemClock.sleep(250L);
                }
                end=pageEnd(false);
                for(int i=0;i<12&&(!end.lastLineVisible||end.moreDown);i++){
                    android.os.SystemClock.sleep(150L);
                    end=pageEnd(false);
                }
                assertTrue("Real swipes did not return to visible terminal text: "+page,end.lastLineVisible&&!end.moreDown);
                android.util.Log.i("PageScrollAudit","PAGE_END_SWIPE_VERIFIED "+orientation+" "+page+" offset="+end.offset+" last="+end.lastLine);
            }else{
                android.util.Log.i("PageScrollAudit","PAGE_END_FITS_VIEWPORT "+orientation+" "+page+" last="+end.lastLine);
            }
            if("News".equalsIgnoreCase(page)){
                // Preserve the original evidence; allow transient calendar Toast to expire.
                assertTrue("News immediate evidence failed",device.takeScreenshot(new File(debug,key+"_immediate.png")));
                android.os.SystemClock.sleep(4000L);
                PageEnd settled=pageEnd(false);
                assertTrue("News terminal text changed or clipped after settling",
                        settled.lastLineVisible&&!settled.moreDown&&!settled.lastLine.isEmpty());
                android.util.Log.i("PageScrollAudit","NEWS_SETTLED_CAPTURE "+orientation+" last="+settled.lastLine);
            }
            // Run #1029: UiAutomation returned null for one display capture after
            // the real terminal swipe passed; its immediate diagnostic PNG succeeded.
            // Reuse the bounded real-display capture (including dimensions and
            // foreground validation), not the failed image or a synthetic substitute.
            capturePremiumScreen(device,new File(debug,key+".png"),
                    device.getDisplayWidth(),device.getDisplayHeight(),key);
            PageEnd capturedEnd=pageEnd(false);
            assertTrue("Terminal text missing or clipped after capture: "+page,
                    !capturedEnd.lastLine.isEmpty()&&capturedEnd.lastLineVisible&&!capturedEnd.moreDown);
            device.dumpWindowHierarchy(new File(debug,key+".xml"));
        }catch(Exception|AssertionError failure){
            device.takeScreenshot(new File(debug,key+"_failed.png"));
            try{device.dumpWindowHierarchy(new File(debug,key+"_failed.xml"));}catch(Exception diagnostic){failure.addSuppressed(diagnostic);}
            throw failure;
        }
    }

    // Compact-only: reveal the entire actual button, including when partially visible.
    // Use the existing discovery helper and real UiAutomator taps, not performClick().
    private static UiObject2 compactSettingsControl(UiDevice device, String label) {
        assertTrue("Compact display required: "+label, device.getDisplayWidth()==640 && device.getDisplayHeight()==480);
        final int[] size={0,0};
        final boolean[] fullyVisible={false};
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                java.util.ArrayList<View> matches=new java.util.ArrayList<>();
                activity.getWindow().getDecorView().findViewsWithText(matches,label,View.FIND_VIEWS_WITH_TEXT);
                for(View v:matches){
                    if(!(v instanceof android.widget.Button)||!v.isShown()||!v.isClickable()
                            ||!label.contentEquals(((android.widget.Button)v).getText()))continue;
                    size[0]=v.getWidth();size[1]=v.getHeight();
                    v.requestRectangleOnScreen(new android.graphics.Rect(0,0,size[0],size[1]),true);
                    android.graphics.Rect visible=new android.graphics.Rect();
                    fullyVisible[0]=v.getGlobalVisibleRect(visible)&&visible.width()==size[0]&&visible.height()==size[1];
                    return;
                }
            }
        });
        assertTrue("Compact control not fully visible: "+label,fullyVisible[0]&&size[0]>0&&size[1]>0);
        BySelector selector=By.pkg(PACKAGE).clazz("android.widget.Button").text(label);
        long deadline=android.os.SystemClock.elapsedRealtime()+10000L;
        do {
            UiObject2 button=findSettingsControl(device,selector,label);
            android.graphics.Rect bounds=button.getVisibleBounds();
            if(button.isEnabled()&&button.isClickable()&&bounds.width()==size[0]&&bounds.height()==size[1]){
                android.util.Log.i("SettingsUiAudit","COMPACT_CONTROL_FULL_BOUNDS "+label+" "+bounds);
                return button;
            }
            android.os.SystemClock.sleep(200);
        }while(android.os.SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Compact accessibility bounds clipped: "+label);
    }

    private static void compactDialogEvidence(UiDevice device,File debug,String name){
        assertTrue("Compact dialog screenshot failed: "+name,device.takeScreenshot(new File(debug,"compact_"+name+".png")));
    }

    private static void auditCompactCalendarSettings(UiDevice device,File debug){
        String control="ATUR SUMBER KALENDER EKONOMI",heading="Sumber kalender ekonomi";
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences prefs=context.getSharedPreferences("economic_news_settings",Context.MODE_PRIVATE);
        java.util.Map<String,?> before=prefs.getAll();
        compactSettingsControl(device,control).click();
        assertTrue("Compact calendar dialog missing",device.wait(Until.hasObject(By.text(heading)),10000L));
        compactDialogEvidence(device,debug,"calendar_dialog");
        assertTrue("Compact calendar source explanation missing",device.wait(Until.hasObject(By.textContains("ShowMyTrades")),10000L));
        assertTrue("Compact calendar endpoint label missing",device.wait(Until.hasObject(By.text("ENDPOINT HTTPS (tanpa parameter c=)")),10000L));
        assertTrue("Compact calendar credential label missing",device.wait(Until.hasObject(By.text("API KEY — disimpan terenkripsi Android Keystore")),10000L));
        assertTrue("Compact calendar input fields missing",device.findObjects(By.clazz("android.widget.EditText")).size()==2);
        click(device,"BATAL");
        assertTrue("Compact calendar dialog did not close",device.wait(Until.gone(By.text(heading)),10000L));
        assertTrue("Calendar settings changed on cancel",before.equals(prefs.getAll()));
        compactSettingsControl(device,control); // Verify return to News, without navigating.
        android.util.Log.i("SettingsUiAudit","COMPACT_CALENDAR_DIALOG_CANCEL_VERIFIED");
    }

    private static void auditCompactNotificationDialogs(UiDevice device,File debug){
        String session="PENGATURAN SESI & AKTIVITAS BESAR",heading="Pilih notifikasi sesi";
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences prefs=context.getSharedPreferences("notification_settings",Context.MODE_PRIVATE);
        String[] keys={"session_sydney","session_tokyo","session_london","session_new_york","session_overlap","institutional_alerts_enabled"};
        String[] labels={"Sydney","Tokyo","London","New York","Overlap sesi","Indikasi aktivitas besar M5"};
        java.util.Map<String,?> before=prefs.getAll();
        compactSettingsControl(device,session).click();
        assertTrue("Compact session dialog missing",device.wait(Until.hasObject(By.text(heading)),10000L));
        compactDialogEvidence(device,debug,"session_dialog");
        UiObject2 first=device.wait(Until.findObject(By.text("Sydney")),10000L);
        assertTrue("Compact Sydney option missing",first!=null&&first.isCheckable());
        boolean original=first.isChecked();
        assertTrue("Compact Sydney UI disagrees with preference",original==prefs.getBoolean(keys[0],false));
        first.click();
        assertTrue("Compact session toggle failed",device.wait(Until.hasObject(By.text("Sydney").checked(!original)),5000L));
        for(int i=1;i<labels.length;i++){
            UiObject2 row=device.findObject(By.text(labels[i]));
            for(int attempt=0;row==null&&attempt<6;attempt++){
                UiObject2 list=device.findObject(By.clazz("android.widget.ListView"));
                assertTrue("Compact session list missing",list!=null);
                list.scroll(androidx.test.uiautomator.Direction.DOWN,0.6f);
                row=device.wait(Until.findObject(By.text(labels[i])),1500L);
            }
            assertTrue("Compact session option missing: "+labels[i],row!=null&&row.isCheckable()
                    &&row.isChecked()==prefs.getBoolean(keys[i],false));
        }
        compactDialogEvidence(device,debug,"session_dialog_scrolled");
        click(device,"BATAL");
        assertTrue("Compact session dialog did not close",device.wait(Until.gone(By.text(heading)),10000L));
        compactSettingsControl(device,session).click();
        assertTrue("Compact canceled session selection leaked",device.wait(Until.hasObject(By.text("Sydney").checked(original)),10000L));
        click(device,"BATAL");
        assertTrue("Compact session dialog did not close after reopen",device.wait(Until.gone(By.text(heading)),10000L));
        for(String key:keys)assertTrue("Session preference changed on cancel: "+key,java.util.Objects.equals(before.get(key),prefs.getAll().get(key)));
        compactSettingsControl(device,session);
        android.util.Log.i("SettingsUiAudit","COMPACT_SESSION_DIALOG_CANCEL_VERIFIED");

        String monitoring="STATUS & LOG RECONNECT BACKGROUND";
        compactSettingsControl(device,monitoring);
        auditMonitoringLog(device,debug);
        compactSettingsControl(device,monitoring);
        android.util.Log.i("SettingsUiAudit","COMPACT_MONITORING_DIALOG_VERIFIED");

        String battery="PENGATURAN OPTIMASI BATERAI";
        compactSettingsControl(device,battery);
        auditBatterySettings(device,debug);
        compactSettingsControl(device,battery); // No navigation: verify return to Notifications.
        android.util.Log.i("SettingsUiAudit","COMPACT_BATTERY_DIALOG_RETURN_VERIFIED");
        android.util.Log.i("SettingsUiAudit","COMPACT_FOUR_SETTINGS_CONTROLS_VERIFIED");
    }

    private static void auditMonitoringLog(UiDevice device) {
        auditMonitoringLog(device,null);
    }

    private static void auditMonitoringLog(UiDevice device,File compactDebug) {
        String control="STATUS & LOG RECONNECT BACKGROUND";
        String heading="Background Monitoring Status";
        findSettingsControl(device,By.pkg(PACKAGE).text(control),control).click();
        assertTrue("Monitoring status dialog missing",device.wait(Until.hasObject(By.text(heading)),10000L));
        UiObject2 message=device.wait(Until.findObject(By.res("android","message")),10000L);
        assertTrue("Monitoring status message missing",message!=null);
        String rendered=message.getText();
        for(String label:new String[]{"SERVICE: ","CONNECTION: ","MONITOR: ","LAST TICK: ","HEARTBEAT: ","WORKMANAGER: ","BOOT: ","LOG RECONNECT:"}){
            assertTrue("Monitoring status missing "+label,rendered!=null&&rendered.contains(label));
        }
        assertTrue("Monitoring status contains literal newline escapes",!rendered.contains("\\n"));
        assertTrue("Monitoring fields not on separate lines",rendered.startsWith("SERVICE: ")
                &&rendered.contains("\nCONNECTION: ")&&rendered.contains("\nMONITOR: ")
                &&rendered.contains("\nLAST TICK: ")&&rendered.contains("\nHEARTBEAT: ")
                &&rendered.contains("\nWORKMANAGER: ")&&rendered.contains("\nBOOT: ")
                &&rendered.contains("\n\nLOG RECONNECT:\n"));
        String epoch=java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(0L));
        for(String label:new String[]{"LAST TICK: ","HEARTBEAT: "}){
            int offset=rendered.indexOf("\n"+label)+1+label.length();
            int newline=rendered.indexOf('\n',offset);
            assertTrue("Monitoring timestamp line missing: "+label,newline>offset);
            String value=rendered.substring(offset,newline).trim();
            assertTrue("Empty or misleading epoch timestamp: "+label,!value.isEmpty()&&!epoch.equals(value));
        }
        android.util.Log.i("SettingsUiAudit","MONITORING_READABLE_LINES_AND_TIMESTAMPS_VERIFIED compact="+(compactDebug!=null));
        if(compactDebug!=null)compactDialogEvidence(device,compactDebug,"monitoring_dialog");
        android.util.Log.i("SettingsUiAudit","Monitoring status and reconnect fields rendered; actual reconnect not asserted");
        click(device,"TUTUP");
        assertTrue("Monitoring status dialog did not close",device.wait(Until.gone(By.text(heading)),10000L));
    }

    private static void auditBatterySettings(UiDevice device) {
        auditBatterySettings(device,null);
    }

    private static void auditBatterySettings(UiDevice device,File compactDebug) {
        String control="PENGATURAN OPTIMASI BATERAI";
        String heading="Optimasi baterai Android";
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.os.PowerManager pm=(android.os.PowerManager)context.getSystemService(Context.POWER_SERVICE);
        boolean exempt=android.os.Build.VERSION.SDK_INT<23||pm!=null&&pm.isIgnoringBatteryOptimizations(PACKAGE);
        findSettingsControl(device,By.pkg(PACKAGE).text(control),control).click();
        assertTrue("Battery dialog missing",device.wait(Until.hasObject(By.text(heading)),10000L));
        String expected=exempt?"Aplikasi saat ini dikecualikan":"Aplikasi mungkin dibatasi Doze";
        assertTrue("Battery exemption explanation mismatches OS",device.wait(Until.hasObject(By.textContains(expected)),10000L));
        if(compactDebug!=null)compactDialogEvidence(device,compactDebug,"battery_dialog");
        click(device,"TUTUP");
        assertTrue("Battery dialog did not close",device.wait(Until.gone(By.text(heading)),10000L));
        findSettingsControl(device,By.pkg(PACKAGE).text(control),control).click();
        assertTrue("Battery dialog did not reopen",device.wait(Until.hasObject(By.text(heading)),10000L));
        click(device,"BUKA PENGATURAN");
        assertTrue("Android Settings not opened",device.wait(Until.hasObject(By.pkg("com.android.settings").depth(0)),15000L));
        device.pressBack();
        assertTrue("App not restored from Android Settings",device.wait(Until.hasObject(By.pkg(PACKAGE).depth(0)),15000L));
        assertTrue("Battery exemption unexpectedly changed",exempt==(android.os.Build.VERSION.SDK_INT<23||pm!=null&&pm.isIgnoringBatteryOptimizations(PACKAGE)));
        android.util.Log.i("SettingsUiAudit","Battery explanation, system settings navigation and unchanged exemption verified");
    }

    private static void closeSessionDialog(UiDevice device,boolean save) {
        String label=save?"SIMPAN":"BATAL";
        String resource=save?"button1":"button2";
        androidx.test.uiautomator.Configurator config=androidx.test.uiautomator.Configurator.getInstance();
        long oldIdle=config.getWaitForIdleTimeout();
        try {
            config.setWaitForIdleTimeout(0L);
            assertTrue("Session dialog missing before "+label,device.wait(Until.hasObject(By.text("Pilih notifikasi sesi")),15000L));
            UiObject2 button=device.wait(Until.findObject(By.res("android",resource).text(label)),15000L);
            assertNotNull("Session dialog button missing: "+label,button);
            assertTrue("Session dialog button disabled: "+label,button.isEnabled()&&button.isClickable());
            android.graphics.Rect bounds=button.getVisibleBounds();
            assertTrue("Session dialog button invisible: "+label,bounds.width()>0&&bounds.height()>0);
            android.util.Log.i("SettingsUiAudit","SESSION_DIALOG_TOUCH "+label+" bounds="+bounds);
            assertTrue("Session dialog touch failed: "+label,device.click(bounds.centerX(),bounds.centerY()));
            assertTrue("Session dialog not closed after "+label,device.wait(Until.gone(By.text("Pilih notifikasi sesi")),30000L));
        } finally {
            config.setWaitForIdleTimeout(oldIdle);
        }
    }

    private static void auditSessionSettingsCancel(UiDevice device) {
        String control="PENGATURAN SESI & AKTIVITAS BESAR";
        findSettingsControl(device,By.pkg(PACKAGE).text(control),control).click();
        assertTrue("Session settings dialog missing",device.wait(Until.hasObject(By.text("Pilih notifikasi sesi")),10000L));
        UiObject2 item=device.wait(Until.findObject(By.text("Sydney")),10000L);
        assertTrue("Sydney option missing",item!=null&&item.isCheckable());
        boolean before=item.isChecked();
        item.click();
        if(!device.wait(Until.hasObject(By.pkg(PACKAGE).text("Sydney").checked(!before)),10000L)){
            captureSettingsFailure(device,"session_toggle_failure");
            org.junit.Assert.fail("Session option did not toggle");
        }
        closeSessionDialog(device,false);
        assertTrue("Session dialog not closed",device.wait(Until.gone(By.text("Pilih notifikasi sesi")),10000L));
        findSettingsControl(device,By.pkg(PACKAGE).text(control),control).click();
        assertTrue("Cancelled session selection leaked",device.wait(Until.hasObject(By.text("Sydney").checked(before)),10000L));
        closeSessionDialog(device,false);
        assertTrue("Session dialog not closed after reopen",device.wait(Until.gone(By.text("Pilih notifikasi sesi")),10000L));
        android.util.Log.i("SettingsUiAudit","Session selection cancel and reopen verified");
        // Disable-only save exercise: never enable an alert that was initially disabled.
        android.content.SharedPreferences prefs=InstrumentationRegistry.getInstrumentation().getTargetContext().getSharedPreferences("notification_settings",0);
        String key="session_sydney";
        boolean existed=prefs.contains(key);
        assertTrue("Session UI disagrees with stored preference",prefs.getBoolean(key,false)==before);
        try {
            findSettingsControl(device,By.pkg(PACKAGE).text(control),control).click();
            UiObject2 saveItem=device.wait(Until.findObject(By.text("Sydney")),10000L);
            assertTrue("Session save option missing",saveItem!=null&&saveItem.isChecked()==before);
            if(before)saveItem.click();
            closeSessionDialog(device,true);
            assertTrue("Session save dialog not closed",device.wait(Until.gone(By.text("Pilih notifikasi sesi")),10000L));
            assertTrue("Session save not stored",prefs.contains(key)&&!prefs.getBoolean(key,true));
            findSettingsControl(device,By.pkg(PACKAGE).text(control),control).click();
            assertTrue("Saved session state not rendered",device.wait(Until.hasObject(By.text("Sydney").checked(false)),10000L));
            closeSessionDialog(device,false);
            android.util.Log.i("SettingsUiAudit","Session save and reopen verified; changed="+before);
        } finally {
            android.content.SharedPreferences.Editor restore=prefs.edit();
            if(existed)restore.putBoolean(key,before);else restore.remove(key);
            assertTrue("Session preference restoration failed",restore.commit());
        }

    }

    // These picker tests exercise real touches and DocumentsUI, not SystemUI overlays.
    // Bound per-query idle waits under continuously arriving market/accessibility events.
    private static final class CandidateHistoryUiIsolation implements AutoCloseable {
        private final HeadsUpIsolation headsUp;
        private final androidx.test.uiautomator.Configurator config=androidx.test.uiautomator.Configurator.getInstance();
        private final long oldIdle=config.getWaitForIdleTimeout();
        CandidateHistoryUiIsolation(UiDevice device) throws Exception {
            headsUp=new HeadsUpIsolation(device);
            try {
                config.setWaitForIdleTimeout(1000L);
            } catch(Exception | AssertionError failure) {
                try { close(); } catch(Exception | AssertionError cleanup) { failure.addSuppressed(cleanup); }
                throw failure;
            }
        }
        @Override public void close() throws Exception {
            try {
                config.setWaitForIdleTimeout(oldIdle);
                assertTrue("Candidate history idle timeout not restored",config.getWaitForIdleTimeout()==oldIdle);
            } finally {
                headsUp.close();
            }
        }
    }

    private static final class HeadsUpIsolation implements AutoCloseable {
        private final UiDevice device;
        private final String previous;
        HeadsUpIsolation(UiDevice device) throws Exception {
            this.device=device;
            previous=device.executeShellCommand("settings get global heads_up_notifications_enabled").trim();
            assertTrue("Unexpected heads-up setting: "+previous,previous.matches("null|[01]"));
            try {
                device.executeShellCommand("settings put global heads_up_notifications_enabled 0");
                assertTrue("Could not isolate dialog taps","0".equals(device.executeShellCommand("settings get global heads_up_notifications_enabled").trim()));
                device.executeShellCommand("cmd statusbar collapse");
            } catch (Exception | AssertionError failure) {
                try { close(); } catch (Exception | AssertionError cleanup) { failure.addSuppressed(cleanup); }
                throw failure;
            }
        }
        @Override public void close() throws Exception {
            device.executeShellCommand(previous.equals("null")?"settings delete global heads_up_notifications_enabled":"settings put global heads_up_notifications_enabled "+previous);
            assertTrue("Heads-up setting was not restored",previous.equals(device.executeShellCommand("settings get global heads_up_notifications_enabled").trim()));
        }
    }

    @Test
    public void indonesianVoiceSelectionPersistsAcrossEngines() throws Exception {
        UiDevice device=device();
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences prefs=context.getSharedPreferences("notification_settings",Context.MODE_PRIVATE);
        String oldName=prefs.getString("selected_voice_name",null),oldLocale=prefs.getString("selected_voice_locale",null);
        java.util.concurrent.atomic.AtomicReference<com.xauusdpro99.voice.VoiceEngine> probe=new java.util.concurrent.atomic.AtomicReference<>();
        try (HeadsUpIsolation isolation=new HeadsUpIsolation(device)) {
            launchApp(device,false);
            openNotificationPage(device);
            String label=null;
            long deadline=android.os.SystemClock.elapsedRealtime()+30000L;
            do {
                findSettingsControl(device,By.pkg(PACKAGE).text("PILIH SUARA"),"PILIH SUARA").click();
                assertTrue("Voice dialog missing",device.wait(Until.hasObject(By.text("Pilih suara perangkat")),10000L));
                UiObject2 list=device.findObject(By.clazz("android.widget.ListView"));
                if(list!=null){
                    for(int i=0;i<30;i++){
                        UiObject2 candidate=device.findObject(By.text(java.util.regex.Pattern.compile(".*\\((?:id|in|ind)(?:-[^)]*)?\\)$")));
                        if(candidate!=null){label=candidate.getText();android.util.Log.i("SettingsUiAudit","VOICE_SELECTION_ROW "+label+" bounds="+candidate.getVisibleBounds());candidate.click();break;}
                        if(!list.scroll(androidx.test.uiautomator.Direction.DOWN,0.8f))break;
                    }
                }
                if(label!=null)break;
                click(device,"TUTUP");
                Thread.sleep(500);
            }while(android.os.SystemClock.elapsedRealtime()<deadline);
            if(label==null){
                android.util.Log.w("SettingsUiAudit","VOICE_SELECTION_BLOCKED: no Indonesian voice exposed by device");
                return;
            }
            final String selected=label;
            int split=selected.lastIndexOf(" (");
            String name=selected.substring(0,split),locale=selected.substring(split+2,selected.length()-1);
            long until=android.os.SystemClock.elapsedRealtime()+5000L;
            while((!name.equals(prefs.getString("selected_voice_name",""))||!locale.equals(prefs.getString("selected_voice_locale","")))&&android.os.SystemClock.elapsedRealtime()<until)Thread.sleep(100);
            org.junit.Assert.assertEquals(name,prefs.getString("selected_voice_name",""));
            org.junit.Assert.assertEquals(locale,prefs.getString("selected_voice_locale",""));
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->probe.set(new com.xauusdpro99.voice.VoiceEngine(context,status->android.util.Log.i("SettingsUiAudit",status))));
            until=android.os.SystemClock.elapsedRealtime()+30000L;
            while(!probe.get().isReady()&&android.os.SystemClock.elapsedRealtime()<until)Thread.sleep(200);
            assertTrue("Independent VoiceEngine not ready",probe.get().isReady());
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                org.junit.Assert.assertEquals(name,probe.get().getActiveVoiceName());
                org.junit.Assert.assertEquals(locale,probe.get().getActiveVoiceLocale());
            });
            android.util.Log.i("SettingsUiAudit","VOICE_SELECTION_VERIFIED: UI preference and independent engine restoration; "+selected);
        } finally {
            if(probe.get()!=null)InstrumentationRegistry.getInstrumentation().runOnMainSync(()->probe.get().shutdown());
            android.content.SharedPreferences.Editor restore=prefs.edit();
            if(oldName==null)restore.remove("selected_voice_name");else restore.putString("selected_voice_name",oldName);
            if(oldLocale==null)restore.remove("selected_voice_locale");else restore.putString("selected_voice_locale",oldLocale);
            assertTrue("Voice preference restoration failed",restore.commit());
        }
    }

    @Test
    public void saveVoiceForColdRestart() throws Exception {
        UiDevice device=device();
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences prefs=context.getSharedPreferences("notification_settings",Context.MODE_PRIVATE);
        java.util.Properties evidence=new java.util.Properties();
        for(String key:new String[]{"selected_voice_name","selected_voice_locale"}){
            if(prefs.contains(key))evidence.setProperty("old."+key,prefs.getString(key,""));
        }
        try (HeadsUpIsolation isolation=new HeadsUpIsolation(device)) {
            launchApp(device,false);
            openNotificationPage(device);
            String label=null;
            long deadline=android.os.SystemClock.elapsedRealtime()+30000L;
            do {
                findSettingsControl(device,By.pkg(PACKAGE).text("PILIH SUARA"),"PILIH SUARA").click();
                assertTrue("Voice dialog missing",device.wait(Until.hasObject(By.text("Pilih suara perangkat")),10000L));
                UiObject2 list=device.findObject(By.clazz("android.widget.ListView"));
                if(list!=null){
                    for(int i=0;i<30;i++){
                        UiObject2 candidate=device.findObject(By.text(java.util.regex.Pattern.compile(".*\\((?:id|in|ind)(?:-[^)]*)?\\)$")));
                        if(candidate!=null){label=candidate.getText();android.util.Log.i("SettingsUiAudit","VOICE_COLD_ROW "+label+" bounds="+candidate.getVisibleBounds());candidate.click();break;}
                        if(!list.scroll(androidx.test.uiautomator.Direction.DOWN,0.8f))break;
                    }
                }
                if(label!=null)break;
                click(device,"TUTUP");
                Thread.sleep(500);
            }while(android.os.SystemClock.elapsedRealtime()<deadline);
            if(label==null)android.util.Log.e("SettingsUiAudit","VOICE_COLD_SAVE_BLOCKED: no Indonesian row after dialog retries");
            assertTrue("Indonesian voice missing after bounded dialog retry and list traversal",label!=null);
            int split=label.lastIndexOf(" (");
            String name=label.substring(0,split),locale=label.substring(split+2,label.length()-1);
            long until=android.os.SystemClock.elapsedRealtime()+5000L;
            while((!name.equals(prefs.getString("selected_voice_name",""))||!locale.equals(prefs.getString("selected_voice_locale","")))&&android.os.SystemClock.elapsedRealtime()<until)Thread.sleep(100);
            org.junit.Assert.assertEquals(name,prefs.getString("selected_voice_name",""));
            org.junit.Assert.assertEquals(locale,prefs.getString("selected_voice_locale",""));
            assertTrue("Voice dialog still open after selection",device.wait(Until.gone(By.text("Pilih suara perangkat")),5000L));
            evidence.setProperty("name",name);evidence.setProperty("locale",locale);
            evidence.setProperty("pid",Integer.toString(android.os.Process.myPid()));
            try(java.io.FileOutputStream out=new java.io.FileOutputStream(new File(context.getFilesDir(),"voice-restart-audit.properties"))){evidence.store(out,"CI voice restart evidence");out.getFD().sync();}
        }
    }

    @Test
    public void verifyVoiceAfterColdRestart() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences prefs=context.getSharedPreferences("notification_settings",Context.MODE_PRIVATE);
        java.util.Properties evidence=new java.util.Properties();
        try(java.io.FileInputStream in=new java.io.FileInputStream(new File(context.getFilesDir(),"voice-restart-audit.properties"))){evidence.load(in);}
        java.util.concurrent.atomic.AtomicReference<com.xauusdpro99.voice.VoiceEngine> probe=new java.util.concurrent.atomic.AtomicReference<>();
        try {
            assertTrue("PID unchanged",Integer.parseInt(evidence.getProperty("pid"))!=android.os.Process.myPid());
            org.junit.Assert.assertEquals(evidence.getProperty("name"),prefs.getString("selected_voice_name",""));
            org.junit.Assert.assertEquals(evidence.getProperty("locale"),prefs.getString("selected_voice_locale",""));
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->probe.set(new com.xauusdpro99.voice.VoiceEngine(context,status->android.util.Log.i("SettingsUiAudit",status))));
            long until=android.os.SystemClock.elapsedRealtime()+30000L;
            while(!probe.get().isReady()&&android.os.SystemClock.elapsedRealtime()<until)Thread.sleep(200);
            assertTrue("VoiceEngine not ready after restart",probe.get().isReady());
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                org.junit.Assert.assertEquals(evidence.getProperty("name"),probe.get().getActiveVoiceName());
                org.junit.Assert.assertEquals(evidence.getProperty("locale"),probe.get().getActiveVoiceLocale());
            });
            android.util.Log.i("SettingsUiAudit","VOICE_COLD_RESTART_VERIFIED: old PID="+evidence.getProperty("pid")+" new PID="+android.os.Process.myPid()+" voice="+evidence.getProperty("name"));
        } finally {
            if(probe.get()!=null)InstrumentationRegistry.getInstrumentation().runOnMainSync(()->probe.get().shutdown());
            android.content.SharedPreferences.Editor restore=prefs.edit();
            for(String key:new String[]{"selected_voice_name","selected_voice_locale"}){
                if(evidence.containsKey("old."+key))restore.putString(key,evidence.getProperty("old."+key));else restore.remove(key);
            }
            assertTrue("Voice restore failed",restore.commit());
        }
    }

    @Test
    public void verifyVoiceRepeatSession() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        java.util.concurrent.atomic.AtomicReference<com.xauusdpro99.voice.VoiceEngine> ref=new java.util.concurrent.atomic.AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->ref.set(new com.xauusdpro99.voice.VoiceEngine(context,status->{})));
        com.xauusdpro99.voice.VoiceEngine engine=ref.get();
        try {
            long deadline=android.os.SystemClock.elapsedRealtime()+60000L;
            while(!engine.isReady()&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(200);
            assertTrue("Voice engine not ready",engine.isReady());
            InstrumentationRegistry.getInstrumentation().runOnMainSync(engine::testVoice);
            deadline=android.os.SystemClock.elapsedRealtime()+180000L;
            while(engine.getCompletedPassCount()<2&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(200);
            org.junit.Assert.assertEquals("Two completed TTS passes",2,engine.getCompletedPassCount());
            org.junit.Assert.assertEquals("Two accepted TTS requests",2,engine.getAcceptedPassCount());
            org.junit.Assert.assertEquals("Two accepted bells",2,engine.getAcceptedBellCount());
            assertTrue("Repeat delay shorter than 3000 ms",engine.getLastRepeatDelayMs()>=3000L);
            android.os.SystemClock.sleep(4500L);
            org.junit.Assert.assertEquals("Unexpected third bell",2,engine.getAcceptedBellCount());
            org.junit.Assert.assertEquals("Unexpected third TTS request",2,engine.getAcceptedPassCount());
            android.util.Log.i("SettingsUiAudit","VOICE_REPEAT_SESSION_VERIFIED: bells=2 accepted=2 completed=2 delayMs="+engine.getLastRepeatDelayMs()+"; acoustic output not asserted");
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(engine::shutdown);
        }
    }

    @Test
    public void verifyDirectionalVoiceBurstSession() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences prefs=context.getSharedPreferences("notification_settings",Context.MODE_PRIVATE);
        boolean had=prefs.contains("voice_enabled"), old=prefs.getBoolean("voice_enabled",true);
        java.util.concurrent.atomic.AtomicReference<com.xauusdpro99.voice.VoiceEngine> ref=new java.util.concurrent.atomic.AtomicReference<>();
        try {
            assertTrue(prefs.edit().putBoolean("voice_enabled",true).commit());
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->ref.set(new com.xauusdpro99.voice.VoiceEngine(context,status->{})));
            com.xauusdpro99.voice.VoiceEngine engine=ref.get();
            long deadline=android.os.SystemClock.elapsedRealtime()+60000L;
            while(!engine.isReady()&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(200);
            assertTrue("Voice engine not ready",engine.isReady());
            // Explicit test-only values; never published as market observations.
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                String[] frames={"M1","M2","M3","M5","M15","M30","H1","H4","H8","H12","D1","W1"};
                for(String tf:frames)engine.speakAlert("TREND_BULLISH_CONTINUATION",tf,2650,"Target berikutnya: 2658.00","CONFIRMED",true,()->true,()->2651.0);
            });
            deadline=android.os.SystemClock.elapsedRealtime()+180000L;
            while(engine.getCompletedPassCount()<2&&android.os.SystemClock.elapsedRealtime()<deadline)android.os.SystemClock.sleep(200);
            org.junit.Assert.assertEquals("One grouped session, two completed passes",2,engine.getCompletedPassCount());
            org.junit.Assert.assertEquals("One grouped session, two TTS requests",2,engine.getAcceptedPassCount());
            org.junit.Assert.assertEquals("One grouped session, two bells",2,engine.getAcceptedBellCount());
            android.os.SystemClock.sleep(4500L);
            org.junit.Assert.assertEquals("Unexpected extra session",2,engine.getAcceptedBellCount());
            org.junit.Assert.assertEquals("Unexpected extra speech",2,engine.getAcceptedPassCount());
            android.util.Log.i("SettingsUiAudit","VOICE_BURST_SESSION_VERIFIED testOnly=true frames=12 bells=2 speech=2; acoustic output not asserted");
        } finally {
            if(ref.get()!=null)InstrumentationRegistry.getInstrumentation().runOnMainSync(ref.get()::shutdown);
            android.content.SharedPreferences.Editor restore=prefs.edit();
            if(had)restore.putBoolean("voice_enabled",old);else restore.remove("voice_enabled");
            assertTrue(restore.commit());
        }
    }

    @Test
    public void captureIndonesianVoiceAudio() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        java.util.concurrent.CountDownLatch init=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger state=new java.util.concurrent.atomic.AtomicInteger(-1);
        java.util.concurrent.atomic.AtomicReference<android.speech.tts.TextToSpeech> ref=new java.util.concurrent.atomic.AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->ref.set(new android.speech.tts.TextToSpeech(context,status->{state.set(status);init.countDown();})));
        try {
            assertTrue("TTS init timeout",init.await(60,java.util.concurrent.TimeUnit.SECONDS));
            org.junit.Assert.assertEquals(android.speech.tts.TextToSpeech.SUCCESS,state.get());
            android.speech.tts.TextToSpeech engine=ref.get();
            java.util.Set<android.speech.tts.Voice> voices=engine.getVoices();
            assertTrue("No voice inventory",voices!=null&&!voices.isEmpty());
            android.speech.tts.Voice chosen=null;
            boolean female=false;
            java.util.List<android.speech.tts.Voice> ordered=new java.util.ArrayList<>(voices);
            ordered.sort(java.util.Comparator.comparing(android.speech.tts.Voice::getName));
            for(android.speech.tts.Voice voice:ordered){
                String lang=voice.getLocale().getLanguage();
                if(!("id".equals(lang)||"in".equals(lang)||"ind".equals(lang)))continue;
                String metadata=(voice.getName()+" "+voice.getFeatures()).toLowerCase(java.util.Locale.ROOT);
                boolean hint=metadata.contains("female")||metadata.contains("woman")||metadata.contains("fem");
                android.util.Log.i("SettingsUiAudit","INDONESIAN_AUDIO_CANDIDATE: "+voice.getName()+" "+voice.getLocale()+" femaleHint="+hint);
                if(chosen==null||(!female&&hint)){chosen=voice;female=hint;}
            }
            assertTrue("No Indonesian voice available",chosen!=null);
            org.junit.Assert.assertEquals(android.speech.tts.TextToSpeech.SUCCESS,engine.setVoice(chosen));
            java.io.File audio=new java.io.File(context.getFilesDir(),"indonesian-voice-audit.wav");
            if(audio.exists())assertTrue(audio.delete());
            java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.atomic.AtomicBoolean success=new java.util.concurrent.atomic.AtomicBoolean(false);
            engine.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener(){
                public void onStart(String id){}
                public void onDone(String id){if("voice-audit".equals(id)){success.set(true);done.countDown();}}
                public void onError(String id){if("voice-audit".equals(id))done.countDown();}
            });
            org.junit.Assert.assertEquals(android.speech.tts.TextToSpeech.SUCCESS,engine.synthesizeToFile("Ini adalah uji suara notifikasi XAUUSD Pro sembilan sembilan dalam bahasa Indonesia.",new android.os.Bundle(),audio,"voice-audit"));
            assertTrue("Synthesis timeout",done.await(90,java.util.concurrent.TimeUnit.SECONDS));
            assertTrue("Synthesis failed",success.get());
            assertTrue("Audio file empty",audio.length()>44);
            android.util.Log.i("SettingsUiAudit","INDONESIAN_AUDIO_CAPTURED: voice="+chosen.getName()+" femaleMetadataHint="+female+" bytes="+audio.length()+"; listening review required");
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->ref.get().shutdown());
        }
    }

    @Test
    public void activeMonitoringAdoptsVoiceSelection() throws Exception {
        UiDevice device=device();
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences prefs=context.getSharedPreferences("notification_settings",Context.MODE_PRIVATE);
        android.content.SharedPreferences runtime=context.getSharedPreferences("monitoring_runtime",Context.MODE_PRIVATE);
        String oldName=prefs.getString("selected_voice_name",null),oldLocale=prefs.getString("selected_voice_locale",null);
        try {
            // Force-stop in the preceding gate can leave persisted runtime markers intact.
            // Require a fresh heartbeat from this gate before capturing the service identity.
            long gateStarted=System.currentTimeMillis();
            launchApp(device,false);
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->com.xauusdpro99.monitoring.MarketMonitoringService.start(context));
            long deadline=android.os.SystemClock.elapsedRealtime()+90000L;
            while((!runtime.getBoolean("service_running",false)||runtime.getLong("service_heartbeat_at",0)<gateStarted||!runtime.getString("voice_status","").contains("Indonesia"))&&android.os.SystemClock.elapsedRealtime()<deadline)Thread.sleep(250);
            assertTrue("Monitoring not running",runtime.getBoolean("service_running",false));
            assertTrue("No fresh service heartbeat",runtime.getLong("service_heartbeat_at",0)>=gateStarted);
            long started=runtime.getLong("service_started_at",0);
            assertTrue("Missing service start",started>0);
            android.util.Log.i("SettingsUiAudit","VOICE_SERVICE_BASELINE: gate="+gateStarted+" start="+started+" heartbeat="+runtime.getLong("service_heartbeat_at",0));
            assertTrue("Cannot reset test selection",prefs.edit().remove("selected_voice_name").remove("selected_voice_locale").commit());
            long before=android.os.SystemClock.elapsedRealtime();
            openNotificationPage(device);
            String label=null;
            deadline=android.os.SystemClock.elapsedRealtime()+30000L;
            do {
                findSettingsControl(device,By.pkg(PACKAGE).text("PILIH SUARA"),"PILIH SUARA").click();
                assertTrue("Voice dialog missing",device.wait(Until.hasObject(By.text("Pilih suara perangkat")),10000L));
                UiObject2 list=device.findObject(By.clazz("android.widget.ListView"));
                if(list!=null)for(int i=0;i<30;i++){
                    UiObject2 candidate=device.findObject(By.text(java.util.regex.Pattern.compile(".*\\((?:id|in|ind)(?:-[^)]*)?\\)$")));
                    if(candidate!=null){String attempted=candidate.getText();candidate.click();
                        int sep=attempted.lastIndexOf(" (");
                        String attemptedName=attempted.substring(0,sep),attemptedLocale=attempted.substring(sep+2,attempted.length()-1);
                        long selectionDeadline=android.os.SystemClock.elapsedRealtime()+2500L;
                        while(android.os.SystemClock.elapsedRealtime()<selectionDeadline){
                            if(attemptedName.equals(prefs.getString("selected_voice_name",""))&&attemptedLocale.equals(prefs.getString("selected_voice_locale",""))){label=attempted;break;}
                            Thread.sleep(100);
                        }
                        android.util.Log.i("SettingsUiAudit","VOICE_SELECTION_ATTEMPT: "+attempted+" persisted="+(label!=null));
                        break;}
                    if(!list.scroll(androidx.test.uiautomator.Direction.DOWN,0.8f))break;
                }
                if(label!=null)break;
                if(device.hasObject(By.text("TUTUP")))click(device,"TUTUP");Thread.sleep(500);
            }while(android.os.SystemClock.elapsedRealtime()<deadline);
            assertTrue("No Indonesian voice selection persisted within bounded deadline; inspect VOICE_SELECTION_ATTEMPT and VoiceEngine logs",label!=null);
            int split=label.lastIndexOf(" (");
            String name=label.substring(0,split),locale=label.substring(split+2,label.length()-1);
            deadline=android.os.SystemClock.elapsedRealtime()+15000L;
            while((runtime.getLong("voice_selection_applied_at",0)<before||!name.equals(runtime.getString("active_voice_name",""))||!locale.equals(runtime.getString("active_voice_locale","")))&&android.os.SystemClock.elapsedRealtime()<deadline)Thread.sleep(200);
            org.junit.Assert.assertEquals(name,prefs.getString("selected_voice_name",""));
            org.junit.Assert.assertEquals(locale,prefs.getString("selected_voice_locale",""));
            assertTrue("Service did not acknowledge new selection",runtime.getLong("voice_selection_applied_at",0)>=before);
            org.junit.Assert.assertEquals(name,runtime.getString("active_voice_name",""));
            org.junit.Assert.assertEquals(locale,runtime.getString("active_voice_locale",""));
            assertTrue("Monitoring stopped",runtime.getBoolean("service_running",false));
            org.junit.Assert.assertEquals("Service restarted after fresh heartbeat baseline",started,runtime.getLong("service_started_at",0));
            android.util.Log.i("SettingsUiAudit","VOICE_ACTIVE_SERVICE_VERIFIED: unchanged service start="+started+" voice="+name+" locale="+locale);
        } finally {
            android.content.SharedPreferences.Editor restore=prefs.edit();
            if(oldName==null)restore.remove("selected_voice_name");else restore.putString("selected_voice_name",oldName);
            if(oldLocale==null)restore.remove("selected_voice_locale");else restore.putString("selected_voice_locale",oldLocale);
            assertTrue("Voice restore failed",restore.commit());
        }
    }

    private static void auditVoiceChoices(UiDevice device) {
        findSettingsControl(device,By.pkg(PACKAGE).text("PILIH SUARA"),"PILIH SUARA").click();
        assertTrue("Voice choices dialog missing",device.wait(Until.hasObject(By.text("Pilih suara perangkat")),10000L));
        boolean unavailable=device.hasObject(By.text("Daftar suara TTS belum tersedia"));
        if(!unavailable){
            UiObject2 list=device.wait(Until.findObject(By.clazz("android.widget.ListView")),10000L);
            assertTrue("Voice list empty",list!=null&&!list.getChildren().isEmpty());
        }
        android.util.Log.i("SettingsUiAudit","Voice choices dialog: "+(unavailable?"TTS_UNAVAILABLE":"VOICE_LIST_PRESENT"));
        click(device,"TUTUP");
        assertTrue("Voice choices dialog did not close",device.wait(Until.gone(By.text("Pilih suara perangkat")),10000L));
    }

    private static BySelector historyFixtureRow(String state,String title,String message){
        String prefix=java.util.regex.Pattern.quote(state+" | ");
        String suffix=java.util.regex.Pattern.quote(title+" — "+message);
        return By.pkg(PACKAGE).text(java.util.regex.Pattern.compile("^"+prefix+"[^\\n]*\\n"+suffix+"$"));
    }

    private static UiObject2 revealHistoryFixtureRow(UiDevice device,BySelector row){
        BySelector listSelector=By.pkg(PACKAGE).clazz("android.widget.ListView");
        UiObject2 list=device.wait(Until.findObject(listSelector),10000L);
        if(list==null)return null;
        for(int attempt=0;attempt<50;attempt++){
            list=device.findObject(listSelector);
            if(list==null)return null;
            UiObject2 target=list.findObject(row);
            if(target!=null&&target.getVisibleBounds().height()>0)return target;
            if(!list.isScrollable())break;
            boolean more=list.scroll(androidx.test.uiautomator.Direction.DOWN,0.6f);
            device.waitForIdle(700L);
            if(!more){
                UiObject2 end=device.findObject(listSelector);
                return end==null?null:end.findObject(row);
            }
        }
        return null;
    }

    private static void auditNotificationHistory(UiDevice device) throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        com.xauusdpro99.notification.NotificationCenter history=new com.xauusdpro99.notification.NotificationCenter(context);
        String title="UI TEST ONLY — history "+System.nanoTime();
        String message="Local read-state test; not a market alert";
        BySelector historyControl=By.pkg(PACKAGE).text("RIWAYAT NOTIFIKASI");
        // Reveal the settings control first so live writes cannot displace this
        // fixture while the test is still scrolling through the settings page.
        findSettingsControl(device,historyControl,"RIWAYAT NOTIFIKASI");
        long id=history.record(title,message,System.currentTimeMillis());
        assertTrue("History test record insert failed",id>0);
        try{
            tapFreshSettingsControl(device,historyControl,"RIWAYAT NOTIFIKASI");
            assertTrue("History dialog missing",device.wait(Until.hasObject(By.text("Pilih item untuk tandai dibaca")),10000L));
            BySelector unreadRow=historyFixtureRow("BARU",title,message);
            UiObject2 item=revealHistoryFixtureRow(device,unreadRow);
            if(item==null){
                captureSettingsFailure(device,"history_unread_row_failure");
                int rank=0;
                for(com.xauusdpro99.notification.NotificationCenter.Item row:history.recent(50)){
                    rank++;
                    if(row.id==id){
                        android.util.Log.e("SettingsUiAudit","HISTORY_FIXTURE_DB_PRESENT rank="+rank+" read="+row.read);
                        break;
                    }
                }
                assertNotNull("Exact unread history fixture was not rendered in the dialog",item);
            }
            // Force the selected item outside recent(50) after opening the dialog.
            // The real renderer must keep the original row and mark its exact SQLite ID.
            android.database.sqlite.SQLiteDatabase db=history.getWritableDatabase();
            db.beginTransaction();
            try{
                for(int i=0;i<51;i++)assertTrue("Snapshot pressure insert failed",
                        history.record(title+" snapshot "+i,"UI fixture only",System.currentTimeMillis())>0);
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            for(com.xauusdpro99.notification.NotificationCenter.Item row:history.recent(50))
                assertTrue("Fixture did not push original row outside latest 50",row.id!=id);
            item=device.wait(Until.findObject(unreadRow),10000L);
            assertNotNull("Original snapshot row lost before tap",item);
            item.click();
            BySelector readRow=historyFixtureRow("DIBACA",title,message);
            if(!device.wait(Until.hasObject(readRow),10000L)){
                File debug=new File(outputDirectory(),"debug");
                if(debug.isDirectory()||debug.mkdirs()){
                    device.takeScreenshot(new File(debug,"history-read-state-failure.png"));
                    device.dumpWindowHierarchy(new File(debug,"history-read-state-failure.xml"));
                }
                org.junit.Assert.fail("Read state not rendered");
            }
            assertTrue("History dialog closed on single tap",device.hasObject(By.text("Pilih item untuk tandai dibaca")));
            click(device,"TUTUP");
            assertTrue("Read-state history dialog did not close",
                    device.wait(Until.gone(By.text("Pilih item untuk tandai dibaca")),10000L));
            history.close();
            history=new com.xauusdpro99.notification.NotificationCenter(context);
            try(android.database.Cursor row=history.getReadableDatabase().query("notifications",new String[]{"is_read"},"_id=?",new String[]{Long.toString(id)},null,null,null)){
                assertTrue("History read state not persisted after reopen",row.moveToFirst()&&row.getInt(0)==1);
            }
            history.getWritableDatabase().delete("notifications","title LIKE ?",new String[]{title+" snapshot %"});
            android.util.Log.i("SettingsUiAudit","Notification history single read and SQLite reopen verified");
            // Exercise mark-all on the isolated emulator database, never on a user's device.
            long second=history.record(title+" second","Local history test",System.currentTimeMillis());
            long third=history.record(title+" third","Local history test",System.currentTimeMillis());
            try {
                assertTrue("Additional history inserts failed",second>0&&third>0);
                findSettingsControl(device,By.pkg(PACKAGE).text("RIWAYAT NOTIFIKASI"),"RIWAYAT NOTIFIKASI").click();
                assertTrue("History mark-all dialog missing",device.wait(Until.hasObject(By.text("TANDAI SEMUA DIBACA")),10000L));
                click(device,"TANDAI SEMUA DIBACA");
                assertTrue("Mark-all dialog did not close",device.wait(Until.gone(By.text("TANDAI SEMUA DIBACA")),10000L));
                history.close();
                history=new com.xauusdpro99.notification.NotificationCenter(context);
                boolean secondRead=false,thirdRead=false;
                for(com.xauusdpro99.notification.NotificationCenter.Item row:history.recent(50)){
                    if(row.id==second)secondRead=row.read;
                    if(row.id==third)thirdRead=row.read;
                }
                assertTrue("Mark-all read state not persisted",secondRead&&thirdRead);
                android.util.Log.i("SettingsUiAudit","Notification history mark-all persisted");
            } finally {
                history.getWritableDatabase().delete("notifications","_id=? OR _id=?",new String[]{Long.toString(second),Long.toString(third)});
            }
        }finally{
            history.getWritableDatabase().delete("notifications","_id=? OR title LIKE ?",new String[]{Long.toString(id),title+" snapshot %"});
            history.close();
        }
    }

    private static void auditCooldownSettings(UiDevice device) throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences prefs=context.getSharedPreferences("notification_settings",Context.MODE_PRIVATE);
        int original=prefs.getInt("cooldown_minutes",5);
        String control="COOLDOWN: "+original+" MENIT";
        auditDialog(device,control,"Cooldown (menit, 0–1440)","BATAL");
        click(device,control);
        UiObject2 input=device.wait(Until.findObject(By.clazz("android.widget.EditText")),10000L);
        assertTrue("Cooldown input missing",input!=null);
        input.setText("1441");
        tapFreshSettingsControl(device,By.pkg(PACKAGE).text("BATAL"),"BATAL");
        // In #905 the modal was still visible with 1441; a preference check alone cannot prove CANCEL.
        if(!device.wait(Until.gone(By.clazz("android.widget.EditText")),10000L)){
            captureSettingsFailure(device,"cooldown_cancel_failure");
            org.junit.Assert.fail("Cooldown cancel dialog not closed");
        }
        assertTrue("Canceled cooldown changed preference",prefs.getInt("cooldown_minutes",5)==original);
        // Exercise actual save and restore; retain the primary failure if cleanup also fails.
        int proposed=original==1440?1439:original+1;
        Throwable primary=null;
        try {
            saveCooldownThroughUi(device,prefs,original,proposed);
            String savedControl="COOLDOWN: "+proposed+" MENIT";
            findSettingsControl(device,By.pkg(PACKAGE).text(savedControl),savedControl).click();
            UiObject2 reopened=device.wait(Until.findObject(By.clazz("android.widget.EditText")),10000L);
            assertTrue("Saved cooldown not rendered",reopened!=null&&Integer.toString(proposed).equals(reopened.getText()));
            click(device,"BATAL");
            assertTrue("Cooldown reopen dialog not closed",device.wait(Until.gone(By.clazz("android.widget.EditText")),10000L));
        } catch (Exception | AssertionError failure) {
            primary=failure;
            throw failure;
        } finally {
            try {
                if(device.hasObject(By.clazz("android.widget.EditText"))) {
                    click(device,"BATAL");
                    assertTrue("Cooldown cleanup dialog not closed",device.wait(Until.gone(By.clazz("android.widget.EditText")),10000L));
                }
                int current=prefs.getInt("cooldown_minutes",5);
                if(current!=original)saveCooldownThroughUi(device,prefs,current,original);
                else findSettingsControl(device,By.pkg(PACKAGE).text(control),control);
            } catch (Exception | AssertionError cleanup) {
                if(primary!=null)primary.addSuppressed(cleanup);else throw cleanup;
            }
        }
        android.util.Log.i("SettingsUiAudit","Cooldown save, preference and reopen verified");
        auditNotificationSettingsActivityRestart(device,prefs,original);
    }

    private static void seedLegacyQuietHours(android.content.SharedPreferences prefs) {
        java.util.Calendar now=java.util.Calendar.getInstance();
        int minute=now.get(java.util.Calendar.HOUR_OF_DAY)*60+now.get(java.util.Calendar.MINUTE);
        assertTrue("Legacy Quiet Hours fixture could not be saved",prefs.edit()
                .putBoolean("quiet_enabled",true)
                .putInt("quiet_start",(minute+1380)%1440)
                .putInt("quiet_end",(minute+60)%1440)
                .commit());
    }

    private static void assertLegacyQuietHoursRemoved(android.content.SharedPreferences prefs) {
        assertTrue("Legacy Quiet Hours keys survived startup",!prefs.contains("quiet_enabled")
                && !prefs.contains("quiet_start") && !prefs.contains("quiet_end"));
    }

    @Test
    public void saveNotificationSettingsForColdRestart() throws Exception {
        UiDevice device=device();
        // Keep live notification delivery, but prevent the system's heads-up window
        // taking accessibility focus during coordinate-based settings input.
        try(HeadsUpIsolation isolation=new HeadsUpIsolation(device)){
            launchApp(device,false);
            openNotificationPage(device);
            Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
            android.content.SharedPreferences prefs=context.getSharedPreferences("notification_settings",Context.MODE_PRIVATE);
            int cooldown=prefs.getInt("cooldown_minutes",5);
            int next=cooldown==1440?1439:cooldown+1;
            saveCooldownThroughUi(device,prefs,cooldown,next);
            // Simulate existing installations that still have legacy settings on disk.
            seedLegacyQuietHours(prefs);
            try(java.io.PrintWriter out=new java.io.PrintWriter(new File(context.getFilesDir(),"notification-restart-audit.txt"))){
                out.println(android.os.Process.myPid()+" "+cooldown+" "+next);
                assertTrue("Evidence write failed",!out.checkError());
            }
        }
        android.util.Log.i("SettingsUiAudit","COLD_RESTART_SAVE_HEADS_UP_RESTORED");
    }

    @Test
    public void verifyNotificationSettingsAfterColdRestart() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences prefs=context.getSharedPreferences("notification_settings",Context.MODE_PRIVATE);
        UiDevice device=device();
        // #969: actual control remained clickable but a pinned SystemUI heads-up
        // window was present while restore-tap foreground checks never settled.
        // Scope isolation to this test, restore the device setting on exit, and
        // retain every persistence, actual interaction and service assertion.
        try(HeadsUpIsolation isolation=new HeadsUpIsolation(device);
                java.util.Scanner in=new java.util.Scanner(new File(context.getFilesDir(),"notification-restart-audit.txt"))){
            int oldPid=in.nextInt(),cooldown=in.nextInt(),next=in.nextInt();
            assertTrue("Instrumentation process PID did not change",oldPid!=android.os.Process.myPid());
            launchApp(device,false);
            openNotificationPage(device);
            assertTrue("Cold restart cooldown mismatch",prefs.getInt("cooldown_minutes",-1)==next);
            assertLegacyQuietHoursRemoved(prefs);
            String label="COOLDOWN: "+next+" MENIT";
            tapFreshSettingsControl(device,By.pkg(PACKAGE).text(label),label);
            UiObject2 input=device.wait(Until.findObject(By.clazz("android.widget.EditText")),10000L);
            assertTrue("Cold restart cooldown UI mismatch",input!=null&&Integer.toString(next).equals(input.getText()));
            click(device,"BATAL");
            assertTrue("Cooldown dialog still open",device.wait(Until.gone(By.clazz("android.widget.EditText")),10000L));
            saveCooldownThroughUi(device,prefs,next,cooldown);
            assertTrue("Original cooldown not restored",prefs.getInt("cooldown_minutes",5)==cooldown);
            MarketMonitoringService.start(context);
            long deadline=android.os.SystemClock.elapsedRealtime()+45000L;
            android.content.SharedPreferences runtime=context.getSharedPreferences("monitoring_runtime",Context.MODE_PRIVATE);
            while(android.os.SystemClock.elapsedRealtime()<deadline&&(!runtime.getBoolean("service_running",false)||runtime.getString("connection_status","").isEmpty()))android.os.SystemClock.sleep(500);
            assertTrue("Monitoring did not report running after restart",runtime.getBoolean("service_running",false)&&!runtime.getString("connection_status","").isEmpty());
            android.util.Log.i("SettingsUiAudit","Cold restart settings verified and restored; old PID="+oldPid+" new PID="+android.os.Process.myPid());
        }
        android.util.Log.i("SettingsUiAudit","COLD_RESTART_REOPEN_HEADS_UP_RESTORED");
    }

    // Recreate MainActivity without killing instrumentation, SignalR or the foreground service.
    private static void auditNotificationSettingsActivityRestart(UiDevice device,android.content.SharedPreferences prefs,int cooldown) throws Exception {
        int nextCooldown=cooldown==1440?1439:cooldown+1;
        Throwable primary=null;
        try {
            saveCooldownThroughUi(device,prefs,cooldown,nextCooldown);
            seedLegacyQuietHours(prefs);
            java.util.concurrent.atomic.AtomicReference<android.app.Activity> before=new java.util.concurrent.atomic.AtomicReference<>();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                for(android.app.Activity activity:androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)){
                    if(activity instanceof MainActivity){before.set(activity);break;}
                }
                assertTrue("MainActivity not resumed before recreation",before.get()!=null);
                before.get().recreate();
            });
            long deadline=android.os.SystemClock.elapsedRealtime()+30000L;
            java.util.concurrent.atomic.AtomicBoolean replaced=new java.util.concurrent.atomic.AtomicBoolean(false);
            while(!replaced.get()&&android.os.SystemClock.elapsedRealtime()<deadline){
                InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                    for(android.app.Activity activity:androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)){
                        if(activity instanceof MainActivity&&activity!=before.get())replaced.set(true);
                    }
                });
                if(!replaced.get())android.os.SystemClock.sleep(200);
            }
            assertTrue("New MainActivity instance not resumed",replaced.get());
            assertTrue("Navigation missing after recreation",device.wait(Until.hasObject(By.text("NOTIFICATIONS")),30000L));
            openNotificationPage(device);
            assertTrue("Cooldown preference lost on recreation",prefs.getInt("cooldown_minutes",-1)==nextCooldown);
            assertLegacyQuietHoursRemoved(prefs);
            String saved="COOLDOWN: "+nextCooldown+" MENIT";
            findSettingsControl(device,By.pkg(PACKAGE).text(saved),saved).click();
            UiObject2 input=device.wait(Until.findObject(By.clazz("android.widget.EditText")),10000L);
            assertTrue("Recreated cooldown UI mismatch",input!=null&&Integer.toString(nextCooldown).equals(input.getText()));
            click(device,"BATAL");
            assertTrue("Cooldown dialog not dismissed",device.wait(Until.gone(By.clazz("android.widget.EditText")),10000L));
            android.util.Log.i("SettingsUiAudit","Notification settings survived verified MainActivity recreation");
        } catch(Exception | AssertionError failure) {
            primary=failure;
            throw failure;
        } finally {
            try {
                if(device.hasObject(By.clazz("android.widget.EditText"))) {
                    click(device,"BATAL");
                    assertTrue("Cooldown cleanup not dismissed",device.wait(Until.gone(By.clazz("android.widget.EditText")),10000L));
                }
                if(device.hasObject(By.text("NOTIFICATIONS")))openNotificationPage(device);
                if(prefs.getInt("cooldown_minutes",5)!=cooldown)
                    saveCooldownThroughUi(device,prefs,prefs.getInt("cooldown_minutes",5),cooldown);
                assertTrue("Cooldown restore after recreation failed",prefs.getInt("cooldown_minutes",5)==cooldown);
            } catch(Exception | AssertionError cleanup) {
                if(primary!=null)primary.addSuppressed(cleanup);else throw cleanup;
            }
        }
    }

    private static void saveCooldownThroughUi(UiDevice device, android.content.SharedPreferences prefs,int current,int desired) throws Exception {
        String control="COOLDOWN: "+current+" MENIT";
        tapFreshSettingsControl(device,By.pkg(PACKAGE).text(control),control);
        UiObject2 input=device.wait(Until.findObject(By.clazz("android.widget.EditText")),10000L);
        assertTrue("Cooldown input missing",input!=null);
        input.setText(Integer.toString(desired));
        assertTrue("Cooldown typed value mismatch: "+input.getText(),Integer.toString(desired).equals(input.getText()));
        android.util.Log.i("SettingsUiAudit","Cooldown save requested: current="+current+" desired="+desired);
        click(device,"SIMPAN");
        assertTrue("Cooldown save dialog not closed",device.wait(Until.gone(By.clazz("android.widget.EditText")),10000L));
        long deadline=android.os.SystemClock.elapsedRealtime()+5000L;
        while(prefs.getInt("cooldown_minutes",-1)!=desired && android.os.SystemClock.elapsedRealtime()<deadline)
            android.os.SystemClock.sleep(100);
        int actual=prefs.getInt("cooldown_minutes",-1);
        android.util.Log.i("SettingsUiAudit","Cooldown save result: desired="+desired+" actual="+actual);
        if(actual!=desired){
            File output=outputDirectory();
            device.takeScreenshot(new File(output,"cooldown_save_failure.png"));
            device.dumpWindowHierarchy(new File(output,"cooldown_save_failure.xml"));
        }
        assertTrue("Cooldown preference mismatch: desired="+desired+" actual="+actual,actual==desired);
        String expected="COOLDOWN: "+desired+" MENIT";
        findSettingsControl(device,By.pkg(PACKAGE).text(expected),expected);
    }

    // #1063: a real swipe exposed the enabled history button, but two
    // accessibility queries took 11s and 8s despite a 1s idle timeout.
    // Observe the resumed native hierarchy directly on the UI thread;
    // still use real touch gestures and require a stable, fully visible
    // target before tapping. Never scroll the view programmatically.
    private static android.graphics.Rect fullyVisibleOnScreen(View view){
        if(view==null||!view.isShown()||view.getWidth()<=0||view.getHeight()<=0)return null;
        // getLocalVisibleRect uses the view's scrolled content coordinates.
        // After a genuine swipe, scrollY is nonzero even when the entire
        // ScrollView viewport is on screen (#1064: one swipe, then 107
        // null viewport samples despite the fully visible native button).
        // Global visible dimensions describe the clipped physical view.
        android.graphics.Rect visible=new android.graphics.Rect();
        if(!view.getGlobalVisibleRect(visible)||visible.width()!=view.getWidth()
                ||visible.height()!=view.getHeight())return null;
        int[] location=new int[2];view.getLocationOnScreen(location);
        return new android.graphics.Rect(location[0],location[1],
                location[0]+view.getWidth(),location[1]+view.getHeight());
    }

    private static android.graphics.Rect[] signalHistoryNativeGeometry(){
        final android.graphics.Rect[] result=new android.graphics.Rect[2];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                try{
                    java.lang.reflect.Field field=MainActivity.class.getDeclaredField("appPages");
                    field.setAccessible(true);
                    java.util.List<?> pages=(java.util.List<?>)field.get(activity);
                    View page=(View)pages.get(3);
                    if(!page.isShown()||!page.hasWindowFocus()||!(page instanceof android.widget.LinearLayout))return;
                    View scroll=((android.widget.LinearLayout)page).getChildAt(0);
                    if(!(scroll instanceof android.widget.ScrollView))return;
                    result[0]=fullyVisibleOnScreen(scroll);
                    java.util.ArrayList<View> matches=new java.util.ArrayList<>();
                    scroll.findViewsWithText(matches,"SIGNAL_DECISION_HISTORY",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
                    for(View button:matches){
                        if(button.getContentDescription()==null||!"SIGNAL_DECISION_HISTORY".contentEquals(button.getContentDescription())
                                ||!button.isEnabled()||!button.isClickable())continue;
                        android.graphics.Rect bounds=fullyVisibleOnScreen(button);
                        if(bounds!=null&&result[0]!=null&&result[0].contains(bounds))result[1]=bounds;
                    }
                }catch(ReflectiveOperationException e){throw new AssertionError("Cannot inspect native signal history viewport",e);}
                break;
            }
        });
        return result;
    }

    private static void revealAndTapSignalHistoryAfterRotation(UiDevice device) throws Exception {
        androidx.test.uiautomator.Configurator config=androidx.test.uiautomator.Configurator.getInstance();
        long previousIdle=config.getWaitForIdleTimeout();
        int gestures=0,samples=0;
        android.graphics.Rect previous=null;
        try{
            config.setWaitForIdleTimeout(1000L);
            long deadline=android.os.SystemClock.elapsedRealtime()+60000L;
            while(android.os.SystemClock.elapsedRealtime()<deadline){
                long queryStart=android.os.SystemClock.elapsedRealtime();
                android.graphics.Rect[] geometry=signalHistoryNativeGeometry();
                android.graphics.Rect view=geometry[0],bounds=geometry[1];
                samples++;
                android.util.Log.i("SignalUiAudit","SIGNAL_HISTORY_ROTATION_NATIVE_SAMPLE "+samples
                        +" query_ms="+(android.os.SystemClock.elapsedRealtime()-queryStart)
                        +" viewport="+view+" target="+bounds);
                if(bounds!=null){
                    if(bounds.equals(previous)){
                        android.util.Log.i("SignalUiAudit","SIGNAL_HISTORY_AFTER_ROTATION_REACHABLE gestures="+gestures+" bounds="+bounds);
                        assertTrue("Signal history native touch failed",device.click(bounds.centerX(),bounds.centerY()));
                        return;
                    }
                    previous=new android.graphics.Rect(bounds);
                }else{
                    previous=null;
                    if(view!=null&&view.height()>100&&view.width()>0){
                        int margin=Math.max(20,view.height()/5);
                        assertTrue("Signal history post-rotation swipe failed",
                                device.swipe(view.centerX(),view.bottom-margin,view.centerX(),view.top+margin,30));
                        gestures++;
                    }
                }
                android.os.SystemClock.sleep(250L);
            }
            captureSettingsFailure(device,"signal_history_after_rotation_unreachable");
            throw new AssertionError("Signal history not reachable by native scroll after rotation; gestures="+gestures+" samples="+samples);
        }finally{
            config.setWaitForIdleTimeout(previousIdle);
        }
    }

    private static void captureSettingsFailure(UiDevice device,String label){
        File output=outputDirectory();
        device.takeScreenshot(new File(output,label+".png"));
        try{device.dumpWindowHierarchy(new File(output,label+".xml"));}
        catch(Exception ex){android.util.Log.w("SettingsUiAudit","Failure hierarchy capture failed "+label,ex);}
    }

    // Dialog dismissal or live updates may invalidate the accessibility node.
    private static UiObject2 currentSettingsNode(UiDevice device,BySelector selector,String label) {
        try{
            UiObject2 found=device.findObject(selector);
            if(found!=null&&!found.getVisibleBounds().isEmpty())return found;
        }catch(androidx.test.uiautomator.StaleObjectException stale){
            android.util.Log.i("SettingsUiAudit","SETTINGS_NODE_STALE_REACQUIRE "+label);
        }
        return null;
    }

    private static UiObject2 findSettingsControl(UiDevice device,BySelector selector,String label) {
        UiObject2 found=currentSettingsNode(device,selector,label);
        if(found!=null)return found;

        // Reveal the requested control and keep its viewport stationary while
        // accessibility publishes the new bounds to UiAutomator.
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                java.util.ArrayList<View> matches=new java.util.ArrayList<>();
                activity.getWindow().getDecorView().findViewsWithText(matches,label,
                        View.FIND_VIEWS_WITH_TEXT | View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
                for(View target:matches){
                    // Visibility and clickability are independent: read-only monitoring status must also scroll into view.
                    if(!target.isShown())continue;
                    if(!target.isClickable() && !("BACKGROUND MONITORING".equals(label) && target instanceof android.widget.Button && ((android.widget.Button)target).getText().toString().startsWith("BACKGROUND MONITORING: ")))continue;
                    android.graphics.Rect bounds=new android.graphics.Rect(0,0,target.getWidth(),target.getHeight());
                    target.requestRectangleOnScreen(bounds,true);
                    return;
                }
            }
        });
        long deadline=android.os.SystemClock.elapsedRealtime()+10000L;
        do{
            found=currentSettingsNode(device,selector,label);
            if(found!=null)return found;
            android.os.SystemClock.sleep(150L);
        }while(android.os.SystemClock.elapsedRealtime()<deadline);
        File output=outputDirectory();
        String key=label.replaceAll("[^A-Za-z0-9]+","_");
        device.takeScreenshot(new File(output,"settings_missing_"+key+".png"));
        try{device.dumpWindowHierarchy(new File(output,"settings_missing_"+key+".xml"));}catch(Exception e){android.util.Log.w("SettingsUiAudit","Hierarchy capture failed",e);}
        throw new AssertionError("Settings control not reachable: "+label+"; foreground="+device.getCurrentPackageName());
    }

    // A partially visible master switch is not a safe tap target. Reveal the
    // whole real button even when UiAutomator reports a clipped node.
    private static int revealMasterNotificationButton(String label){
        java.util.concurrent.atomic.AtomicInteger height=new java.util.concurrent.atomic.AtomicInteger();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                java.util.ArrayList<View> matches=new java.util.ArrayList<>();
                activity.getWindow().getDecorView().findViewsWithText(matches,label,View.FIND_VIEWS_WITH_TEXT);
                for(View target:matches){
                    if(!(target instanceof android.widget.Button)||!target.isShown()||!target.isClickable()
                            ||!label.contentEquals(((android.widget.Button)target).getText()))continue;
                    height.set(target.getHeight());
                    target.requestRectangleOnScreen(new android.graphics.Rect(0,0,target.getWidth(),target.getHeight()),true);
                    android.util.Log.i("SettingsUiAudit","MASTER_NOTIFICATION_FULL_REVEAL "+label+" height="+height.get());
                    return;
                }
            }
        });
        assertTrue("Master notification button missing or unmeasured: "+label,height.get()>0);
        return height.get();
    }

    // Retry acquisition only, never repeat a dispatched tap.
    private static void tapFreshSettingsControl(UiDevice device,BySelector selector,String label){
        boolean master=label.equals("NOTIFIKASI: AKTIF")||label.equals("NOTIFIKASI: NONAKTIF");
        int fullHeight=master?revealMasterNotificationButton(label):0;
        if(!master)findSettingsControl(device,selector,label);
        // #1053 measured one accessibility query at 10.512 s. Allow two
        // genuine independent observations after reveal, without repeating a tap.
        long deadline=android.os.SystemClock.elapsedRealtime()+(master?35000L:10000L);
        android.graphics.Rect previous=null;
        while(android.os.SystemClock.elapsedRealtime()<deadline){
            long queryStart=android.os.SystemClock.elapsedRealtime();
            UiObject2 node=currentSettingsNode(device,selector,label);
            android.graphics.Rect bounds=null;
            if(node!=null){
                try{
                    if(node.isEnabled()&&node.isClickable())bounds=node.getVisibleBounds();
                }catch(androidx.test.uiautomator.StaleObjectException stale){
                    android.util.Log.i("SettingsUiAudit","SETTINGS_TAP_NODE_STALE_REACQUIRE "+label);
                }
            }
            android.util.Log.i("SettingsUiAudit","SETTINGS_PRE_TOUCH_SAMPLE "+label
                    +" query_ms="+(android.os.SystemClock.elapsedRealtime()-queryStart)
                    +" bounds="+bounds+" previous="+previous);
            if(bounds!=null&&!bounds.isEmpty()&&bounds.height()>=fullHeight&&bounds.equals(previous)&&PACKAGE.equals(device.getCurrentPackageName())){
                android.util.Log.i("SettingsUiAudit","SETTINGS_FRESH_SCREEN_TAP "+label+" bounds="+bounds);
                assertTrue("Settings touch injection failed: "+label,device.click(bounds.centerX(),bounds.centerY()));
                return;
            }
            previous=bounds;
            android.os.SystemClock.sleep(150L);
        }
        File output=outputDirectory();
        String key=label.replaceAll("[^A-Za-z0-9]+","_");
        device.takeScreenshot(new File(output,"settings_tap_unstable_"+key+".png"));
        try{device.dumpWindowHierarchy(new File(output,"settings_tap_unstable_"+key+".xml"));}
        catch(Exception e){android.util.Log.w("SettingsUiAudit","Hierarchy capture failed",e);}
        throw new AssertionError("Settings control never stabilized before tap: "+label);
    }

    private static void auditDialog(UiDevice device,String control,String heading,String close) {
        UiObject2 button=findSettingsControl(device,By.pkg(PACKAGE).text(control),control);
        button.click();
        assertTrue("Settings dialog not opened: "+heading,device.wait(Until.hasObject(By.text(heading)),10000L));
        click(device,close);
        assertTrue("Settings dialog did not close: "+heading,device.wait(Until.gone(By.text(heading)),10000L));
        android.util.Log.i("SettingsUiAudit","Dialog open/cancel verified: "+control);
    }

    // Risk plan is below the long score summary; capture separate evidence without replacing the six-page screenshots.
    private static void auditRiskEvidence(UiDevice device, File debug, String orientation, boolean historicalRiskExpected) throws Exception {
        UiObject2 risk = null;
        for (int attempt = 0; attempt < 30; attempt++) {
            risk = device.findObject(By.pkg(PACKAGE).textStartsWith("ENTRY / STOP LOSS / TAKE PROFIT"));
            if (risk != null) break;
            UiObject2 withheld=device.findObject(By.pkg(PACKAGE).textStartsWith("ENTRY / RISK PLAN — DITAHAN"));
            if(withheld!=null){
                android.graphics.Rect bounds=withheld.getVisibleBounds();
                if(bounds.width()>0&&bounds.height()>0){
                    assertTrue("Historical risk must withhold all targets",withheld.getText().contains("TP1–TP3 belum tersedia"));
                    device.dumpWindowHierarchy(new File(debug,orientation+"_risk_withheld.xml"));
                    assertTrue("Withheld risk screenshot failed",device.takeScreenshot(new File(debug,orientation+"_risk_withheld.png")));
                    android.util.Log.i("RiskUiAudit","STALE_WITHHELD "+orientation);
                    return;
                }
            }
            UiObject2 scroll=device.findObject(By.pkg(PACKAGE).clazz("android.widget.ScrollView").scrollable(true));
            if(scroll==null)break;
            android.graphics.Rect bounds=scroll.getVisibleBounds();
            int inset=bounds.height()/3;
            if(inset==0)break;
            device.swipe(bounds.centerX(),bounds.bottom-inset,bounds.centerX(),bounds.top+inset,18);
            device.waitForIdle(1000L);
        }
        if (risk == null) {
            assertFalse("Historical risk card was not reachable by scrolling",historicalRiskExpected&&auditHistoricalRiskPair());
            android.util.Log.w("RiskUiAudit", "NOT_VERIFIED: actual risk plan not visible "+orientation);
            return;
        }
        android.graphics.Rect visibleRisk = risk.getVisibleBounds();
        assertTrue("Risk text has no visible viewport intersection",visibleRisk.width()>0 && visibleRisk.height()>0);
        android.util.Log.i("RiskUiAudit","RISK_VIEWPORT "+orientation+" bounds="+visibleRisk.toShortString()+" screen="+device.getDisplayWidth()+"x"+device.getDisplayHeight());
        String value = risk.getText();
        assertTrue("Risk summary missing plan status", value.contains("ENTRY PLAN VALID") || value.contains("ENTRY PLAN BLOCKED"));
        assertTrue("Risk summary missing entry/SL", value.contains("Entry=") && value.contains("SL="));
        android.util.Log.i("RiskUiAudit", "Actual risk plan visible; valid=" + value.contains("ENTRY PLAN VALID")
                + "; TP1=" + value.contains("TP1=") + "; TP2=" + value.contains("TP2=") + "; TP3=" + value.contains("TP3="));
        // Validate each direction separately; a blocked opposite direction cannot supply missing targets.
        int validThreeTargetBlocks=0;
        for(String block:value.split("(?m)(?=^(?:BUY|SELL) \\| SCORE )")){
            if(!block.contains("ENTRY PLAN VALID"))continue;
            assertTrue("Valid risk block missing direction",block.startsWith("BUY")||block.startsWith("SELL"));
            assertTrue("Valid risk block missing SL or RR",block.contains("SL=")&&block.contains("RR="));
            int t1=block.indexOf("TP1="),t2=block.indexOf("TP2="),t3=block.indexOf("TP3=");
            if(t1<0||t2<0||t3<0){
                android.util.Log.i("RiskUiAudit","VALID_THREE_TARGET_UI_INCOMPLETE "+orientation);
                continue;
            }
            assertTrue("Target display order",t1<t2&&t2<t3);
            for(String line:block.split("\\n"))if(line.startsWith("TP1=")||line.startsWith("TP2=")||line.startsWith("TP3="))
                assertTrue("Target missing RR",line.contains(" | RR="));
            validThreeTargetBlocks++;
            android.util.Log.i("RiskUiAudit","VALID_THREE_TARGET_UI "+orientation+" "+(block.startsWith("BUY")?"BUY":"SELL"));
        }
        android.util.Log.i("RiskUiAudit","VALID_THREE_TARGET_UI_COUNT "+orientation+" "+validThreeTargetBlocks);
        device.dumpWindowHierarchy(new File(debug, orientation + "_risk_plan_detail.xml"));
        assertTrue("Risk detail screenshot failed", device.takeScreenshot(new File(debug, orientation + "_risk_plan_detail.png")));
        // Existing screenshot stops at the first visible risk text, not the page end.
        boolean reachedEnd=false;
        for(int attempt=0;attempt<40;attempt++){
            UiObject2 scroll=device.findObject(By.pkg(PACKAGE).clazz("android.widget.ScrollView").scrollable(true));
            if(scroll==null){reachedEnd=true;break;}
            boolean more=scroll.scroll(androidx.test.uiautomator.Direction.DOWN,0.65f);
            device.waitForIdle(1000L);
            assertTrue("Risk scroll screenshot failed",device.takeScreenshot(new File(debug,orientation+"_risk_scroll_"+attempt+".png")));
            if(!more){reachedEnd=true;break;}
        }
        assertTrue("Risk page end not reached within bounded scroll",reachedEnd);
        device.dumpWindowHierarchy(new File(debug,orientation+"_risk_scroll_end.xml"));
        assertTrue("Risk end screenshot failed",device.takeScreenshot(new File(debug,orientation+"_risk_scroll_end.png")));
        android.util.Log.i("RiskUiAudit","RISK_SCROLL_END_CAPTURED "+orientation);
    }

    private static boolean auditHistoricalRiskPair() {
        final String[] widgets=new String[2];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                if(!(activity instanceof MainActivity))continue;
                try{
                    String[] names={"signalSummary","entryRiskSummary"};
                    for(int i=0;i<names.length;i++){
                        java.lang.reflect.Field field=MainActivity.class.getDeclaredField(names[i]);
                        field.setAccessible(true);
                        widgets[i]=((android.widget.TextView)field.get(activity)).getText().toString();
                    }
                }catch(ReflectiveOperationException e){throw new AssertionError("Signal Center rendered fields",e);}
                break;
            }
        });
        assertNotNull("Signal Center rendering unavailable",widgets[0]);
        assertNotNull("Risk card rendering unavailable",widgets[1]);
        if(!widgets[0].startsWith("SIGNAL CENTER — STALE HISTORIS")){
            // A real feed transition between the accessibility sample and the
            // atomic snapshot is not evidence of an incorrect historical risk card.
            android.util.Log.i("SignalUiAudit","STALE_RENDER_CHANGED_BEFORE_RISK_SNAPSHOT");
            return false;
        }
        assertTrue("Historical signal must explicitly block entry",widgets[0].contains("NO TRADE"));
        assertTrue("Historical score must remain unevaluated",widgets[0].contains("skor belum dievaluasi"));
        assertTrue("Historical risk withholding not rendered",widgets[1].startsWith("ENTRY / RISK PLAN — DITAHAN"));
        assertTrue("Historical risk must withhold all targets",widgets[1].contains("TP1–TP3 belum tersedia"));
        android.util.Log.i("SignalUiAudit","STALE_NO_TRADE_AND_RISK_WITHHOLDING_VERIFIED");
        return true;
    }

    // Validate the actual rendered production evaluation, without injecting market data.
    private static boolean auditRenderedScores(UiDevice device) {
        UiObject2 summary = device.findObject(By.pkg(PACKAGE).textStartsWith("SIGNAL QUALITY"));
        if (summary == null) {
            UiObject2 cached = device.findObject(By.pkg(PACKAGE).textStartsWith("SIGNAL CENTER — STALE HISTORIS"));
            if (cached != null) {
                assertTrue("Historical signal must explicitly block entry", cached.getText().contains("NO TRADE"));
                assertTrue("Historical score must remain unevaluated", cached.getText().contains("skor belum dievaluasi"));
                // Compact screens can put the next card below the fold. Check the
                // paired rendered widgets in one UI-thread snapshot; separately
                // auditRiskEvidence scrolls the actual viewport and captures it.
                return auditHistoricalRiskPair();
            }
            android.util.Log.w("SignalUiAudit", "NOT_VERIFIED: evaluated score not visible");
            return false;
        }
        String value = summary.getText();
        java.util.regex.Matcher rows = java.util.regex.Pattern.compile(
                "(?m)^(BUY|SELL) \\| SCORE (\\d+)/100 \\| ([A-Z_]+) \\| ENGINE ([A-Z_]+) \\| FREQUENCY (PUBLISHED|BLOCKED)").matcher(value);
        int count = 0;
        java.util.List<Integer> starts = new java.util.ArrayList<>();
        while (rows.find()) starts.add(rows.start());
        rows.reset();
        while (rows.find()) {
            int end = count + 1 < starts.size() ? starts.get(count + 1) : value.length();
            String block = value.substring(rows.end(), end);
            java.util.regex.Matcher components = java.util.regex.Pattern.compile(
                    "(?m)^(Candle Pattern|Supply/Demand \\+ S/R|Konfirmasi indikator|Market Structure|Multi-timeframe alignment|Entry Confirmation): (\\d+)/(\\d+) —").matcher(block);
            java.util.Map<String,Integer> weights = new java.util.HashMap<>();
            weights.put("Candle Pattern",20); weights.put("Supply/Demand + S/R",25);
            weights.put("Konfirmasi indikator",20); weights.put("Market Structure",15);
            weights.put("Multi-timeframe alignment",15); weights.put("Entry Confirmation",5);
            int sum = 0;
            while (components.find()) {
                Integer weight = weights.remove(components.group(1));
                assertTrue("Unexpected or duplicate score component", weight != null);
                int points = Integer.parseInt(components.group(2));
                org.junit.Assert.assertEquals("Component weight mismatch", weight.intValue(), Integer.parseInt(components.group(3)));
                assertTrue("Component points outside weight", points >= 0 && points <= weight);
                sum += points;
            }
            assertTrue("Missing score components", weights.isEmpty());
            org.junit.Assert.assertEquals("Component sum mismatch", Integer.parseInt(rows.group(2)), sum);
            android.util.Log.i("SignalUiAudit", "Component sum verified: " + sum);
            int score = Integer.parseInt(rows.group(2));
            String expected = score >= 85 ? "HIGH_QUALITY" : score >= 70 ? "MODERATE_QUALITY"
                    : score >= 57 ? "EARLY_LOWER_QUALITY" : "NO_TRADE";
            assertTrue("Score outside 0..100", score >= 0 && score <= 100);
            org.junit.Assert.assertEquals("Rendered quality mismatch", expected, rows.group(3));
            if (score < 57) {
                org.junit.Assert.assertEquals("Below threshold engine status", "NO_TRADE", rows.group(4));
                org.junit.Assert.assertEquals("Below threshold publication", "BLOCKED", rows.group(5));
            }
            if ("PUBLISHED".equals(rows.group(5))) {
                assertTrue("Published below minimum", score >= 57);
                org.junit.Assert.assertEquals("Published without directional engine approval", rows.group(1), rows.group(4));
            }
            android.util.Log.i("SignalUiAudit", rows.group(0));
            count++;
        }
        assertTrue("Evaluated summary contains no parseable score rows", count > 0);
        return false;
    }

    private static void assertScreenshots(File output, String orientation) {
        assertScreenshots(output,orientation,PAGES);
    }

    private static void assertScreenshots(File output, String orientation,String[] pages) {
        for (String page : pages) {
            File screenshot = new File(output,
                orientation + "_" + page.toLowerCase().replace(' ', '_') + ".png");
            assertTrue("Missing or empty screenshot: " + screenshot,
                screenshot.isFile() && screenshot.length() > 0);
            android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(screenshot.getAbsolutePath(), bounds);
            assertTrue("Incorrect screenshot orientation: " + screenshot,
                orientation.equals("portrait") ? bounds.outHeight > bounds.outWidth : bounds.outWidth > bounds.outHeight);
        }
    }

    private static UiObject2 waitForText(UiDevice device, String text, long timeoutMs) {
        BySelector selector = By.text(text);
        if (!device.wait(Until.hasObject(selector), timeoutMs)) return null;
        return device.findObject(selector);
    }

    // The page retains its vertical scroll offset when another tab is selected.
    // Require an exclusive body control, never the navigation tab itself.
    private static boolean notificationBodyVisible(UiDevice device) {
        String[] anchors={"VOICE ENGINE & NOTIFICATION CENTER","PENGATURAN SESI & AKTIVITAS BESAR","TEST VOICE (BELL → SUARA)","PILIH SUARA","PILIH JENIS ALERT","RIWAYAT NOTIFIKASI","RIWAYAT SUARA"};
        for(String anchor:anchors)
            if(device.hasObject(By.pkg(PACKAGE).text(anchor)))return true;
        return device.hasObject(By.pkg(PACKAGE).clazz("android.widget.Button").textStartsWith("COOLDOWN: "));
    }

    private static void openNotificationPage(UiDevice device) {
        if(notificationBodyVisible(device)){
            android.util.Log.i("SettingsUiAudit","NOTIFICATION_PAGE_CONFIRMED existing body");
            return;
        }
        for(int attempt=0;attempt<5;attempt++){
            UiObject2 tab=waitForText(device,"NOTIFICATIONS",3000L);
            if(tab!=null){
                tab.click();
                device.waitForWindowUpdate(PACKAGE,2000L);
                long deadline=android.os.SystemClock.elapsedRealtime()+5000L;
                while(!notificationBodyVisible(device)&&android.os.SystemClock.elapsedRealtime()<deadline)
                    android.os.SystemClock.sleep(200);
                if(notificationBodyVisible(device)){
                    android.util.Log.i("SettingsUiAudit","NOTIFICATION_PAGE_CONFIRMED attempt="+attempt);
                    return;
                }
            }else{
                UiObject2 strip=device.findObject(By.desc("MAIN_PAGE_NAVIGATION"));
                if(strip!=null){
                    android.graphics.Rect bounds=strip.getVisibleBounds();
                    device.swipe(bounds.right-bounds.width()/8,bounds.centerY(),bounds.left+bounds.width()/8,bounds.centerY(),25);
                }
            }
        }
        File output=outputDirectory();
        device.takeScreenshot(new File(output,"notification_navigation_failure.png"));
        try{device.dumpWindowHierarchy(new File(output,"notification_navigation_failure.xml"));}catch(Exception e){android.util.Log.w("SettingsUiAudit","Navigation hierarchy capture failed",e);}
        throw new AssertionError("NOTIFICATIONS page body not confirmed after five navigation attempts; foreground="+device.getCurrentPackageName());
    }

    private static void click(UiDevice device, String text) {
        UiObject2 control = waitForText(device, text, 15_000L);
        if (control == null) throw new AssertionError("Expected control not found: " + text);
        control.click();
        device.waitForIdle();
    }

    private static void clickOneOf(UiDevice device, String first, String second) {
        UiObject2 control = waitForText(device, first, 5_000L);
        if (control == null) control = waitForText(device, second, 5_000L);
        if (control == null) throw new AssertionError("Neither toggle state was found: " + first + " / " + second);
        control.click();
        device.waitForIdle();
    }

    @Test public void calendarNotificationDeliveryAndVoiceSafety() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.app.NotificationManager nm=c.getSystemService(android.app.NotificationManager.class);
        if(android.os.Build.VERSION.SDK_INT>=33){
            InstrumentationRegistry.getInstrumentation().getUiAutomation().grantRuntimePermission(c.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);
        }
        com.xauusdpro99.data.news.EconomicNewsEngine engine=new com.xauusdpro99.data.news.EconomicNewsEngine();
        long now=System.currentTimeMillis(), release=now+7200000L;
        String payload="{\"events\":[{\"currency\":\"USD\",\"title\":\"CPI instrumentation fixture\",\"ts\":"+release+",\"impact\":\"high\"}]}";
        assertTrue(engine.updateJson(payload,com.xauusdpro99.data.news.EconomicCalendarClient.PRIMARY,now));
        java.util.List<com.xauusdpro99.data.news.EconomicNewsEngine.Alert> alerts=engine.evaluateAlerts(now);
        org.junit.Assert.assertEquals(1,alerts.size());
        com.xauusdpro99.notification.NotificationCenter center=new com.xauusdpro99.notification.NotificationCenter(c);
        String title="TEST ONLY — "+alerts.get(0).title()+" "+now;
        long id=center.recordAlert(title,"Instrumentation fixture; not live market data",now,now,0);
        assertTrue(id>0);
        try{
            assertTrue("POST_NOTIFICATIONS permission missing",android.os.Build.VERSION.SDK_INT<33 || c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED);
            assertTrue("App notifications disabled",nm.areNotificationsEnabled());
            if(android.os.Build.VERSION.SDK_INT>=26){
                android.app.NotificationChannel channel=nm.getNotificationChannel(com.xauusdpro99.notification.NotificationCenter.CHANNEL_ID);
                assertTrue("Market alert channel missing",channel!=null);
                assertTrue("Market alert channel blocked",channel.getImportance()!=android.app.NotificationManager.IMPORTANCE_NONE);
                android.app.NotificationChannel fallback=nm.getNotificationChannel(com.xauusdpro99.notification.NotificationCenter.FALLBACK_CHANNEL_ID);
                assertNotNull("Fallback audio channel missing",fallback);
                assertNotNull("Fallback notification sound URI missing",fallback.getSound());
                assertTrue("Fallback channel blocked",fallback.getImportance()!=android.app.NotificationManager.IMPORTANCE_NONE);
                long fallbackId=center.record(title+" fallback","TEST ONLY — no market direction",now);
                assertTrue(fallbackId>0);
                try{
                    assertTrue(center.show(c,fallbackId,title+" fallback","TEST ONLY — no market direction",true));
                    boolean fallbackFound=false;
                    for(int j=0;j<60&&!fallbackFound;j++){
                        for(android.service.notification.StatusBarNotification posted:nm.getActiveNotifications())
                            if(posted.getId()==(int)(fallbackId&0x7fffffff)&&com.xauusdpro99.notification.NotificationCenter.FALLBACK_CHANNEL_ID.equals(posted.getNotification().getChannelId()))fallbackFound=true;
                        if(!fallbackFound)Thread.sleep(250);
                    }
                    assertTrue("Popup fallback not posted on audible channel",fallbackFound);
                    android.util.Log.i("SettingsUiAudit","POPUP_AUDIO_FALLBACK_CHANNEL_VERIFIED; acoustic output not asserted");
                } finally {
                    nm.cancel((int)(fallbackId&0x7fffffff));
                    center.getWritableDatabase().delete("notifications","_id=?",new String[]{Long.toString(fallbackId)});
                }
            }
            center.show(c,id,title,"Instrumentation fixture; not live market data");
            boolean found=false;
            for(int i=0;i<60&&!found;i++){
                for(android.service.notification.StatusBarNotification n:nm.getActiveNotifications())
                    if(n.getId()==(int)(id&0x7fffffff))found=true;
                if(!found)Thread.sleep(250);
            }
            assertTrue("Android notification not posted within 15 seconds; active count="+nm.getActiveNotifications().length+", enabled="+nm.areNotificationsEnabled()+", expected id="+(int)(id&0x7fffffff),found);
            assertTrue("Duplicate alert was recorded",center.recordAlert(title,"duplicate",now,now,0)<0);
            long releaseTime=now+7200000L;
            String cpi=title+" — CPI — "+releaseTime;
            String nfp=title+" — NFP — "+releaseTime;
            assertTrue(center.recordAlert(cpi,"TEST ONLY",releaseTime,now,300000L)>0);
            assertTrue("Different event suppressed by cooldown",center.recordAlert(nfp,"TEST ONLY",releaseTime,now,300000L)>0);
            assertTrue("Same event repeated",center.recordAlert(cpi,"TEST ONLY",releaseTime,now+1000L,300000L)<0);
            assertTrue("Next milestone suppressed",center.recordAlert(cpi+" — 45 minutes","TEST ONLY",releaseTime,now+4500000L,300000L)>0);
            // Exercise the same delivery method called by the running foreground service.
            com.xauusdpro99.data.news.EconomicNewsEngine production=new com.xauusdpro99.data.news.EconomicNewsEngine();
            String unique="CPI CI fixture "+now;
            assertTrue("Production fixture must retain a supported economic event name",production.updateJson(payload.replace("CPI instrumentation fixture",unique),com.xauusdpro99.data.news.EconomicCalendarClient.PRIMARY,now));
            android.content.SharedPreferences prefs=c.getSharedPreferences("notification_settings",Context.MODE_PRIVATE);
            java.util.Map<String,?> saved=prefs.getAll();
            try{
                prefs.edit().remove("alert_types").putBoolean("notifications_enabled",true).putBoolean("voice_enabled",false).commit();
                MarketMonitoringService.deliverCalendarAlerts(c,production,center,null,now);
                int matches=0;
                for(com.xauusdpro99.notification.NotificationCenter.Item item:center.recent(200)){
                    if((item.timestampMs==release && item.title.startsWith("Berita ekonomi — CPI — "))){assertTrue(item.message.contains("CPI Amerika Serikat"));assertFalse(item.message.contains("http"));matches++;nm.cancel((int)(item.id&0x7fffffff));}
                }
                org.junit.Assert.assertEquals("Production delivery history",1,matches);
                MarketMonitoringService.deliverCalendarAlerts(c,production,center,null,now);
                int repeated=0;
                for(com.xauusdpro99.notification.NotificationCenter.Item item:center.recent(200))if((item.timestampMs==release && item.title.startsWith("Berita ekonomi — CPI — ")))repeated++;
                org.junit.Assert.assertEquals(1,repeated);
                // Independent engine represents a new owner with an empty in-memory alert ledger.
                com.xauusdpro99.data.news.EconomicNewsEngine replacement=new com.xauusdpro99.data.news.EconomicNewsEngine();
                assertTrue(replacement.updateJson(payload.replace("CPI instrumentation fixture",unique),com.xauusdpro99.data.news.EconomicCalendarClient.PRIMARY,now));
                try(com.xauusdpro99.notification.NotificationCenter reopened=new com.xauusdpro99.notification.NotificationCenter(c)){
                    MarketMonitoringService.deliverCalendarAlerts(c,replacement,reopened,null,now);
                    int afterHandoff=0;
                    for(com.xauusdpro99.notification.NotificationCenter.Item item:reopened.recent(200))if((item.timestampMs==release && item.title.startsWith("Berita ekonomi — CPI — ")))afterHandoff++;
                    org.junit.Assert.assertEquals("Independent calendar owner must not replay milestone",1,afterHandoff);
                    com.xauusdpro99.data.news.EconomicNewsEngine alternate=new com.xauusdpro99.data.news.EconomicNewsEngine();
                    String alternateName=unique.toUpperCase(java.util.Locale.ROOT).replace(" ","  ");
                    String alternatePayload=payload.replace("CPI instrumentation fixture",alternateName);
                    assertTrue(alternate.updateJson(alternatePayload,com.xauusdpro99.data.news.EconomicCalendarClient.FALLBACK,now));
                    MarketMonitoringService.deliverCalendarAlerts(c,alternate,reopened,null,now);
                    int normalizedCount=0;
                    for(com.xauusdpro99.notification.NotificationCenter.Item item:reopened.recent(200)){
                        if((item.timestampMs==release && item.title.startsWith("Berita ekonomi — CPI — ")))normalizedCount++;
                    }
                    org.junit.Assert.assertEquals("Provider formatting must not replay milestone",1,normalizedCount);
                    // Distinct releases sharing a timestamp must not collide with CPI.
                    String otherName=unique.replace("CPI","PPI");
                    org.junit.Assert.assertNotEquals(unique,otherName);
                    try{
                        for(int owner=0;owner<2;owner++){
                            com.xauusdpro99.data.news.EconomicNewsEngine other=new com.xauusdpro99.data.news.EconomicNewsEngine();
                            assertTrue(other.updateJson(payload.replace("CPI instrumentation fixture",otherName),com.xauusdpro99.data.news.EconomicCalendarClient.PRIMARY,now));
                            MarketMonitoringService.deliverCalendarAlerts(c,other,owner==0?center:reopened,null,now);
                            int cpiCount=0,ppiCount=0;
                            for(com.xauusdpro99.notification.NotificationCenter.Item item:reopened.recent(200)){
                                if((item.timestampMs==release && item.title.startsWith("Berita ekonomi — CPI — ")))cpiCount++;
                                if((item.timestampMs==release && item.title.startsWith("Berita ekonomi — PPI — "))){ppiCount++;nm.cancel((int)(item.id&0x7fffffff));}
                            }
                            org.junit.Assert.assertEquals("Original CPI retained",1,cpiCount);
                            org.junit.Assert.assertEquals("Distinct PPI delivered once",1,ppiCount);
                        }
                    }finally{
                        reopened.getWritableDatabase().delete("notifications","event_time=? AND title LIKE ?",new String[]{Long.toString(release),"Berita ekonomi — PPI — %"});
                    }


                    // Each phase uses a new owner and refreshed calendar snapshot.
                    long[] phases={release-45*60000L,release-30*60000L,release,release+60000L};
                    for(int phase=0;phase<phases.length;phase++){
                        long phaseTime=phases[phase];
                        String phasePayload=payload.replace("CPI instrumentation fixture",unique);
                        if(phase==3)phasePayload=phasePayload.replace("\"impact\":\"high\"","\"impact\":\"high\",\"actual\":\"2.8%\"");
                        for(int owner=0;owner<2;owner++){
                            com.xauusdpro99.data.news.EconomicNewsEngine next=new com.xauusdpro99.data.news.EconomicNewsEngine();
                            assertTrue("Phase snapshot rejected",next.updateJson(phasePayload,com.xauusdpro99.data.news.EconomicCalendarClient.PRIMARY,phaseTime));
                            MarketMonitoringService.deliverCalendarAlerts(c,next,owner==0?center:reopened,null,phaseTime);
                            int count=0;
                            for(com.xauusdpro99.notification.NotificationCenter.Item item:reopened.recent(200)){
                                if((item.timestampMs==release && item.title.startsWith("Berita ekonomi — CPI — "))){count++;nm.cancel((int)(item.id&0x7fffffff));}
                            }
                            org.junit.Assert.assertEquals("Phase "+phase+" owner "+owner,phase+2,count);
                        }
                    }
                    reopened.getWritableDatabase().delete("notifications","event_time=? AND title LIKE ?",new String[]{Long.toString(release),"Berita ekonomi — CPI — %"});
                }

            }finally{
                android.content.SharedPreferences.Editor edit=prefs.edit().clear();
                for(java.util.Map.Entry<String,?> entry:saved.entrySet()){
                    Object v=entry.getValue();String k=entry.getKey();
                    if(v instanceof Boolean)edit.putBoolean(k,(Boolean)v);
                    else if(v instanceof Integer)edit.putInt(k,(Integer)v);
                    else if(v instanceof Long)edit.putLong(k,(Long)v);
                    else if(v instanceof Float)edit.putFloat(k,(Float)v);
                    else if(v instanceof String)edit.putString(k,(String)v);
                    else if(v instanceof java.util.Set)edit.putStringSet(k,(java.util.Set<String>)v);
                }
                edit.commit();
            }
            // Verify the actual delivery gate fails closed even with every session preference enabled.
            String[] sessionKeys={"session_alerts_enabled","session_sydney","session_tokyo","session_london","session_new_york","session_overlap"};
            android.content.SharedPreferences runtime=c.getSharedPreferences("monitoring_runtime",Context.MODE_PRIVATE);
            android.content.SharedPreferences ledger=c.getSharedPreferences("session_alert_ledger",Context.MODE_PRIVATE);
            java.util.Map<String,?> ledgerBefore=ledger.getAll();
            String priorAvailability=runtime.getString("session_market_availability",null);
            try{
                android.content.SharedPreferences.Editor enable=prefs.edit();
                for(String key:sessionKeys)enable.putBoolean(key,true);
                enable.putBoolean("notifications_enabled",true).commit();
                long sessionTime=java.time.Instant.parse("2026-12-07T08:00:00Z").toEpochMilli();
                assertTrue("Session test must exercise a due event",!new com.xauusdpro99.session.TradingSessionEngine().due(java.time.Instant.ofEpochMilli(sessionTime),java.time.Duration.ZERO).isEmpty());
                int historyCount=center.recent(200).size();
                for(String availability:new String[]{"OPEN","CLOSED","UNKNOWN","INVALID"}){
                    runtime.edit().putString("session_market_availability",availability).commit();
                    com.xauusdpro99.session.SessionAlertEngine.deliver(c,center,null,sessionTime);
                    org.junit.Assert.assertEquals("Unverified schedule must not record alerts: "+availability,historyCount,center.recent(200).size());
                    org.junit.Assert.assertEquals("Unverified schedule must not consume ledger",ledgerBefore,ledger.getAll());
                }
                android.util.Log.i("NewsVoiceTest","Session delivery fails closed without verified provider schedule");
            }finally{
                android.content.SharedPreferences.Editor restore=prefs.edit();
                for(String key:sessionKeys){if(saved.containsKey(key))restore.putBoolean(key,(Boolean)saved.get(key));else restore.remove(key);}
                if(saved.containsKey("notifications_enabled"))restore.putBoolean("notifications_enabled",(Boolean)saved.get("notifications_enabled"));else restore.remove("notifications_enabled");
                restore.commit();
                if(priorAvailability==null)runtime.edit().remove("session_market_availability").commit();else runtime.edit().putString("session_market_availability",priorAvailability).commit();
            }
            java.util.concurrent.atomic.AtomicReference<com.xauusdpro99.voice.VoiceEngine> voice=new java.util.concurrent.atomic.AtomicReference<>();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->voice.set(new com.xauusdpro99.voice.VoiceEngine(c,status->android.util.Log.i("NewsVoiceTest",status))));
            try{
                long deadline=android.os.SystemClock.elapsedRealtime()+15000L;
                while(!voice.get().isReady()&&android.os.SystemClock.elapsedRealtime()<deadline)Thread.sleep(250);
                String before=c.getSharedPreferences("voice_history",Context.MODE_PRIVATE).getString("entries","");
                voice.get().speakAlert("NEWS_ALERT","NEWS",Double.NaN,"STALE_TEST_ONLY","INFO",false);
                Thread.sleep(1000);
                org.junit.Assert.assertEquals(before,c.getSharedPreferences("voice_history",Context.MODE_PRIVATE).getString("entries",""));
                android.util.Log.i("NewsVoiceTest","Stale voice suppression checked; TTS status="+voice.get().getStatus());
                assertTrue("TTS unavailable for legacy Quiet Hours playback regression",voice.get().isReady());
                String marker="FRESH_CPI_TEST_"+now;
                voice.get().speakAlert("NEWS_ALERT","NEWS",Double.NaN,marker,"INFO",true);
                long until=android.os.SystemClock.elapsedRealtime()+10000L;
                boolean accepted=false;
                while(android.os.SystemClock.elapsedRealtime()<until){
                    if(c.getSharedPreferences("voice_history",Context.MODE_PRIVATE).getString("entries","").contains(marker)){accepted=true;break;}
                    Thread.sleep(200);
                }
                assertTrue("Fresh news TTS request not accepted",accepted);
                long repeatDeadline=android.os.SystemClock.elapsedRealtime()+30000L;
                while(voice.get().getAcceptedPassCount()<2&&android.os.SystemClock.elapsedRealtime()<repeatDeadline)Thread.sleep(200);
                org.junit.Assert.assertEquals("Second TTS request not accepted",2,voice.get().getAcceptedPassCount());
                android.util.Log.i("NewsVoiceTest","Both TTS requests accepted; audible output not asserted");
                // A queued alert may become stale while waiting for the current utterance.
                java.util.concurrent.atomic.AtomicBoolean sourceFresh=new java.util.concurrent.atomic.AtomicBoolean(true);
                String staleMarker="QUEUED_STALE_TEST_"+now;
                String nextMarker="QUEUE_RECOVERY_TEST_"+now;
                java.util.concurrent.atomic.AtomicBoolean repeatFresh=new java.util.concurrent.atomic.AtomicBoolean(true);
                InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                    voice.get().speakAlert("NEWS_ALERT","NEWS",Double.NaN,staleMarker,"INFO",true,sourceFresh::get);
                    sourceFresh.set(false);
                    voice.get().speakAlert("NEWS_ALERT","NEWS",Double.NaN,nextMarker,"INFO",true,repeatFresh::get);
                });
                long recoveryDeadline=android.os.SystemClock.elapsedRealtime()+45000L;
                while(!c.getSharedPreferences("voice_history",Context.MODE_PRIVATE).getString("entries","").contains(nextMarker)
                        &&android.os.SystemClock.elapsedRealtime()<recoveryDeadline)Thread.sleep(200);
                String history=c.getSharedPreferences("voice_history",Context.MODE_PRIVATE).getString("entries","");
                assertTrue("Queue did not recover after stale request",history.contains(nextMarker));
                assertTrue("Stale queued request reached TTS",!history.contains(staleMarker));
                org.junit.Assert.assertEquals("Unexpected accepted request count",3,voice.get().getAcceptedPassCount());
                android.util.Log.i("NewsVoiceTest","Dynamic queued stale suppression and queue recovery checked");
                repeatFresh.set(false);
                String finalMarker="REPEAT_RECOVERY_TEST_"+now;
                voice.get().speakAlert("NEWS_ALERT","NEWS",Double.NaN,finalMarker,"INFO",true);
                long finalDeadline=android.os.SystemClock.elapsedRealtime()+45000L;
                while(!c.getSharedPreferences("voice_history",Context.MODE_PRIVATE).getString("entries","").contains(finalMarker)
                        &&android.os.SystemClock.elapsedRealtime()<finalDeadline)Thread.sleep(200);
                assertTrue("Queue did not recover after repeat freshness revoked",c.getSharedPreferences("voice_history",Context.MODE_PRIVATE).getString("entries","").contains(finalMarker));
                org.junit.Assert.assertEquals("Stale repeat must not reach TTS",4,voice.get().getAcceptedPassCount());
                android.util.Log.i("NewsVoiceTest","Repeat-time stale suppression and recovery checked");
                // Keep active legacy keys in storage while eligible alerts play and repeat.
                String legacyMarker="LEGACY_QUIET_QUEUE_TEST_"+now;
                try{
                    seedLegacyQuietHours(prefs);
                    voice.get().speakAlert("NEWS_ALERT","NEWS",Double.NaN,legacyMarker,"INFO",true);
                    // The preceding fresh alert still owns the queue for two full utterances.
                    long firstDeadline=android.os.SystemClock.elapsedRealtime()+75000L;
                    while(voice.get().getAcceptedPassCount()<6&&android.os.SystemClock.elapsedRealtime()<firstDeadline)Thread.sleep(200);
                    assertTrue("Legacy Quiet Hours suppressed a fresh queued alert",
                            c.getSharedPreferences("voice_history",Context.MODE_PRIVATE).getString("entries","").contains(legacyMarker));
                    // The repeat starts only after the first utterance completes and the bell delay elapses.
                    long legacyRepeatDeadline=android.os.SystemClock.elapsedRealtime()+45000L;
                    while(voice.get().getAcceptedPassCount()<7&&android.os.SystemClock.elapsedRealtime()<legacyRepeatDeadline)Thread.sleep(200);
                    org.junit.Assert.assertEquals("Legacy alert repeat did not reach TTS",7,voice.get().getAcceptedPassCount());
                    assertTrue("Legacy settings fixture disappeared before queue verification",prefs.getBoolean("quiet_enabled",false));
                    voice.get().testVoice();
                    long manualDeadline=android.os.SystemClock.elapsedRealtime()+45000L;
                    while(voice.get().getAcceptedPassCount()<8&&android.os.SystemClock.elapsedRealtime()<manualDeadline)Thread.sleep(200);
                    assertTrue("Manual test did not reach TTS",
                            voice.get().getAcceptedPassCount()>=8 && c.getSharedPreferences("voice_history",Context.MODE_PRIVATE)
                                    .getString("entries","").contains("Tes suara XAUUSD Pro sembilan sembilan"));
                    android.util.Log.i("NewsVoiceTest","Legacy Quiet Hours ignored at queue dispatch and repeat");
                }finally{
                    prefs.edit().remove("quiet_enabled").remove("quiet_start").remove("quiet_end").commit();
                }
            }finally{InstrumentationRegistry.getInstrumentation().runOnMainSync(()->voice.get().shutdown());}
        }finally{nm.cancel((int)(id&0x7fffffff));center.close();}
    }
}
