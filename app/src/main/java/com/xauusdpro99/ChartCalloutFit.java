package com.xauusdpro99;

/** Bounded fit using the real glyph measurements at each candidate size. */
final class ChartCalloutFit {
    interface Width { float measure(float textSize); }
    private ChartCalloutFit(){}
    static float fit(float preferred,float available,Width width){
        if(preferred<=0||available<=0)return 0;
        if(width.measure(preferred)<=available)return preferred;
        // A proportional estimate is a useful starting point, but may still
        // overflow when the renderer rounds advances to device pixels.
        float estimate=preferred*available/width.measure(preferred);
        float low=0,high=preferred;
        if(estimate>0&&estimate<preferred){
            if(width.measure(estimate)<=available)low=estimate;
            else high=estimate;
        }
        for(int i=0;i<16;i++){
            float middle=(low+high)*.5f;
            if(width.measure(middle)<=available)low=middle;
            else high=middle;
        }
        return low;
    }
}
