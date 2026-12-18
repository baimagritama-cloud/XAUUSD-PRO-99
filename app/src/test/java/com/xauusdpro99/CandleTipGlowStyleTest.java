package com.xauusdpro99;
import org.junit.Test;
import static org.junit.Assert.*;

public class CandleTipGlowStyleTest {
    @Test public void densePhoneChartKeepsEveryTipVisible(){
        for(float spacing:new float[]{.2f,.5f,1f,2f,4.9f,5f,25f}){
            float r=CandleTipGlowStyle.radius(spacing,2.5f);
            assertTrue(r>=1.2f && r<=8f);
            assertTrue(CandleTipGlowStyle.coreRadius(r)>=.95f);
        }
    }
    @Test public void highAndLowUseOnlyWhiteLightAtEveryAlpha(){
        assertEquals(0xFFFFFFFF,CandleTipGlowStyle.coreColor());
        for(int alpha=0;alpha<=255;alpha++){
            int color=CandleTipGlowStyle.haloColor(alpha);
            assertEquals(0x00FFFFFF,color&0x00FFFFFF);
            assertEquals(alpha,color>>>24);
        }
    }
    @Test public void glowPulseDoesNotDisappear(){
        int low=255,high=0;
        for(int i=0;i<300;i++)for(long ms=0;ms<1800;ms+=100){
            int a=CandleTipGlowStyle.haloAlpha(i,ms);
            assertTrue(a>=84&&a<=124);
            low=Math.min(low,a);high=Math.max(high,a);
        }
        assertTrue(high-low>=35);
    }
}
