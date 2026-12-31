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
                // The real glass face is not the outer chassis. The lower
                // beveled heel stays clear of pressure glyphs on all widths.
                assertTrue("Pressure track excludes raised lower bevel",pressure.bottom<h-4*density);
                v.setPressure("M15",100,0);
                if(width>=360){
                    android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
                    try{
                        v.draw(new android.graphics.Canvas(bitmap));
                        int green=0,red=0;
                        android.graphics.Rect greenInk=new android.graphics.Rect(),redInk=new android.graphics.Rect();
                        for(int y=0;y<h;y++)for(int x=(int)Math.ceil(sholawat.right);x<w;x++){
                            int color=bitmap.getPixel(x,y);
                            if(color==0xFF56EF72||color==0xFFFF657B){
                                assertTrue("Pressure glyph outside inset glass",pressure.contains(x+.5f,y+.5f));
                                if(color==0xFF56EF72){green++;greenInk.union(x,y,x+1,y+1);}else{red++;redInk.union(x,y,x+1,y+1);}
                            }
                        }
                        assertTrue("Rendered pressure text missing or unreadable",green>0&&red>0);
                        if(width==720){
                            assertTrue("Wide pressure values must share a row",greenInk.right<redInk.left
                                    &&Math.min(greenInk.bottom,redInk.bottom)>Math.max(greenInk.top,redInk.top));
                            assertTrue("Wide pressure values must use meaningful glass height",
                                    greenInk.height()>=pressure.height()*.30f&&redInk.height()>=pressure.height()*.30f);
                        }
                    }finally{bitmap.recycle();}
                }
            }
            v.setPressure("M5",70,30);
            assertEquals("BUY:70%",v.pressureBuyText());assertEquals("SELL:30%",v.pressureSellText());assertEquals("TEKANAN M5",v.pressureFrameText());
            AccessibilityNodeInfo info=AccessibilityNodeInfo.obtain();v.onInitializeAccessibilityNodeInfo(info);
            assertTrue(info.getContentDescription().toString().contains("BUY:70%"));info.recycle();
            v.setPressure("H1",80,30);assertEquals("BUY:—",v.pressureBuyText());assertEquals("SELL:—",v.pressureSellText());
            assertEquals("TEKANAN H1",v.pressureFrameText());
            android.util.Log.i("BaimHeaderPressure","HEADER_PRESSURE_SPLIT_GEOMETRY_AND_LIVE_VALUES_VERIFIED");
            android.util.Log.i("BaimHeaderPressure","HEADER_PRESSURE_NATIVE_GLYPHS_INSET_VERIFIED");
            android.util.Log.i("BaimHeaderPressure","HEADER_PRESSURE_WIDE_VALUE_ROW_LEGIBLE_VERIFIED");
        });
    }
}
