package com.xauusdpro99;

import com.xauusdpro99.data.candle.Candle;
import java.util.Arrays;
import java.util.List;

/** Closed-candle visual projection only. No signals, prices, or synthetic candles. */
final class IchimokuOverlay {
    static final int TENKAN=9,KIJUN=26,SPAN_B=52,SHIFT=26;
    final double[] tenkan,kijun,spanA,spanB,chikou;
    final int count;
    IchimokuOverlay(List<Candle> bars){
        count=bars.size();
        int length=count+SHIFT;
        tenkan=empty(length);kijun=empty(length);spanA=empty(length);spanB=empty(length);chikou=empty(length);
        for(int i=0;i<count;i++){
            if(!valid(bars.get(i)))continue;
            tenkan[i]=midpoint(bars,i,TENKAN);
            kijun[i]=midpoint(bars,i,KIJUN);
            if(Double.isFinite(tenkan[i])&&Double.isFinite(kijun[i]))spanA[i+SHIFT]=(tenkan[i]+kijun[i])/2d;
            spanB[i+SHIFT]=midpoint(bars,i,SPAN_B);
            if(i>=SHIFT)chikou[i-SHIFT]=bars.get(i).close;
        }
    }
    private static double[] empty(int n){double[] out=new double[n];Arrays.fill(out,Double.NaN);return out;}
    private static boolean valid(Candle c){
        return c!=null&&!c.isOpen&&Double.isFinite(c.open)&&Double.isFinite(c.high)&&Double.isFinite(c.low)&&Double.isFinite(c.close)
                &&c.low>0&&c.high>=Math.max(c.open,c.close)&&c.low<=Math.min(c.open,c.close);
    }
    static double midpoint(List<Candle> bars,int end,int period){
        if(end<period-1||end>=bars.size()||period<=0)return Double.NaN;
        double low=Double.POSITIVE_INFINITY,high=Double.NEGATIVE_INFINITY;
        Candle previous=null;
        for(int j=end-period+1;j<=end;j++){
            Candle b=bars.get(j);
            if(!valid(b)||(previous!=null&&(b.timeframe!=previous.timeframe||b.openTimeMs<=previous.openTimeMs)))return Double.NaN;
            low=Math.min(low,b.low);high=Math.max(high,b.high);previous=b;
        }
        return (low+high)/2d;
    }
    boolean fullCloudAvailable(){return count>=SPAN_B&&Double.isFinite(spanB[count-1+SHIFT])&&Double.isFinite(spanA[count-1+SHIFT]);}
    /** Reserve a bounded forward index region only at the newest OHLC.
     * In deep zoom keep body width; zoom out to see all 26 projected slots. */
    int futureSlots(int start,int end){
        if(end!=count||count==0||!fullCloudAvailable())return 0;
        return end-start>=SPAN_B?SHIFT:Math.min(SHIFT,Math.max(0,(end-start)/3));
    }
    double[] includeVisibleRange(int start,int end,double min,double max){
        for(double[] line:new double[][]{tenkan,kijun,spanA,spanB,chikou})
            for(int i=Math.max(0,start);i<Math.min(end,line.length);i++){
                double v=line[i];
                if(Double.isFinite(v)){min=Math.min(min,v);max=Math.max(max,v);}
            }
        return new double[]{min,max};
    }
}
