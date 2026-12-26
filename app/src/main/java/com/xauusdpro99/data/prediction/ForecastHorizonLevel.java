package com.xauusdpro99.data.prediction;

import java.util.Collection;

/** Exact historical/production target geometry shared by both call paths. No direction or trade gate. */
final class ForecastHorizonLevel {
    private ForecastHorizonLevel(){}
    private static boolean positive(Double v){return v!=null&&Double.isFinite(v)&&v>0;}
    static double select(int direction,double close,double atr,double fraction,Collection<Double> levels){
        if((direction!=1&&direction!=-1)||!positive(close)||!positive(atr)||
                !Double.isFinite(fraction)||fraction<=0||fraction>1||levels==null)return Double.NaN;
        double scale=atr*Math.sqrt(fraction),minimum=Math.max(.02,.20*scale),ideal=.65*scale;
        double best=Double.NaN,error=Double.POSITIVE_INFINITY;
        for(Double level:levels){
            if(!positive(level))continue;
            double rounded=Math.round(level*100d)/100d;
            double distance=direction==1?rounded-close:close-rounded;
            if(distance<minimum||distance>scale)continue;
            double delta=Math.abs(distance-ideal);
            if(delta<error||(delta==error&&(direction==1?rounded<best:rounded>best))){
                best=rounded;error=delta;
            }
        }
        return best;
    }
}
