package com.xauusdpro99;

/** A visible core at any zoom; soft glow scales with pixel spacing, not the number of candles. */
final class CandleTipGlowStyle {
    private CandleTipGlowStyle(){}
    static int coreColor(){return 0xFFFFFFFF;}
    static int haloColor(int alpha){return (Math.max(0,Math.min(255,alpha))<<24)|0x00FFFFFF;}
    static float radius(float step,float density){
        // There is always at least a visible pixel even when 300 candles fit in a narrow phone chart.
        return Math.max(1.2f,Math.min(3.2f*density,step*.45f));
    }
    static float coreRadius(float radius){return Math.max(.95f,radius*.40f);}
    static int haloAlpha(int candle,long uptimeMs){
        double wave=.5+.5*Math.sin((uptimeMs%1800L)/1800d*2*Math.PI+candle*.73);
        return 84+(int)(40*wave);
    }
}
