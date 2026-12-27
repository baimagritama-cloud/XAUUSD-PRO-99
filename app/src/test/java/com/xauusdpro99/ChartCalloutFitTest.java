package com.xauusdpro99;
import org.junit.Test;
import static org.junit.Assert.*;
public class ChartCalloutFitTest {
    @Test public void keepsPreferredWhenItFits(){
        assertEquals(10f,ChartCalloutFit.fit(10f,60f,s->s*5),0f);
    }
    @Test public void fitsQuantizedGlyphAdvancesRatherThanOverflowing(){
        ChartCalloutFit.Width measured=s->12f*(float)Math.ceil(s*.6);
        float preferred=10f,available=64f;
        float estimate=preferred*available/measured.measure(preferred);
        assertTrue(measured.measure(estimate)>available);
        float fit=ChartCalloutFit.fit(preferred,available,measured);
        assertTrue(fit>0&&measured.measure(fit)<=available);
        assertTrue(measured.measure(fit+.02f)>available);
    }
    @Test public void compactPlotFitsLongRows(){
        ChartCalloutFit.Width measured=s->(float)Math.ceil(s*1.7)+(float)Math.ceil(s*4.8);
        for(float width:new float[]{22,35,55,80,135}){
            float fit=ChartCalloutFit.fit(26.25f,width,measured);
            assertTrue(fit>0&&fit<=26.25f&&measured.measure(fit)<=width);
        }
    }
}
