package com.xauusdpro99;

import android.content.Context;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class BaimHeaderPressureTest {
    @Test public void splitArabicAndPressurePanelsOnCompactAndWideHeaders(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
            float density=context.getResources().getDisplayMetrics().density;
            BaimHeaderView v=new BaimHeaderView(context,Typeface.DEFAULT_BOLD);
            for(int width:new int[]{220,360,720}){
                int w=Math.round(width*density),h=Math.round(36*density);
                v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                     View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
                v.layout(0,0,w,h);
                RectF logo=v.brandArtworkBounds(),sholawat=v.runningTextTrack(),pressure=v.pressurePanelTrack();
                assertFalse(logo.isEmpty());assertFalse(sholawat.isEmpty());assertFalse(pressure.isEmpty());
                assertTrue("Adjacent panels do not overlap",logo.right<sholawat.left&&sholawat.right<pressure.left&&pressure.right<=w);
                assertTrue(Math.abs(v.runningStartX()-sholawat.right)<=1);
                assertTrue(Math.abs(v.runningEndX()+v.runningTextWidth()-sholawat.left)<=1);
                assertTrue(v.runningTextBottom()<=sholawat.bottom+1);
            }
            v.setPressure("M5",70,30);
            assertEquals("BUY:70%",v.pressureBuyText());assertEquals("SELL:30%",v.pressureSellText());assertEquals("TEKANAN M5",v.pressureFrameText());
            AccessibilityNodeInfo info=AccessibilityNodeInfo.obtain();v.onInitializeAccessibilityNodeInfo(info);
            assertTrue(info.getContentDescription().toString().contains("BUY:70%"));info.recycle();
            v.setPressure("H1",80,30);assertEquals("BUY:—",v.pressureBuyText());assertEquals("SELL:—",v.pressureSellText());
            assertEquals("TEKANAN H1",v.pressureFrameText());
            android.util.Log.i("BaimHeaderPressure","HEADER_PRESSURE_SPLIT_GEOMETRY_AND_LIVE_VALUES_VERIFIED");
        });
    }
}
