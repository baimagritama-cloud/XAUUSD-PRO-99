package com.xauusdpro99;

import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * UI-thread-owned, bounded memo for the rendered OHLC projection. No market
 * source, freshness, analysis or notification state is cached here.
 */
final class ChartRenderMemo {
    private List<Candle> candles=Collections.emptyList();
    private Geometry geometry;
    private Bounds bounds;
    private int emaPeriod;
    private double[] emaValues;
    private IchimokuOverlay ichimoku;
    private String[] timeLabels=new String[0];
    private final SimpleDateFormat utcFormat=new SimpleDateFormat("MM-dd HH:mm",Locale.US);
    private int geometryBuilds,emaBuilds,ichimokuBuilds;
    ChartRenderMemo(){utcFormat.setTimeZone(TimeZone.getTimeZone("UTC"));}

    static boolean sameProjection(List<Candle> a,List<Candle> b){
        if(a==b)return true;
        if(b==null)return a.isEmpty();
        if(a.size()!=b.size())return false;
        for(int i=0;i<a.size();i++){
            Candle x=a.get(i),y=b.get(i);
            if(x==y)continue;
            // All and only fields read by the chart. Native provenance and
            // receipt metadata are never consumed by this visual projection.
            if(x.openTimeMs!=y.openTimeMs||x.isOpen!=y.isOpen||x.timeframe!=y.timeframe||Double.compare(x.open,y.open)!=0||
                    Double.compare(x.high,y.high)!=0||Double.compare(x.low,y.low)!=0||
                    Double.compare(x.close,y.close)!=0)return false;
        }
        return true;
    }
    boolean update(List<Candle> incoming) {
        if(sameProjection(candles,incoming))return false;
        candles=incoming==null?Collections.emptyList():new ArrayList<>(incoming);
        geometry=null;bounds=null;emaValues=null;ichimoku=null;timeLabels=new String[candles.size()];
        return true;
    }
    List<Candle> candles(){return candles;}

    static final class Bounds {
        final int start,end;
        final double min,max;
        Bounds(int start,int end,List<Candle> values){
            this.start=start;this.end=end;
            double lo=Double.MAX_VALUE,hi=-Double.MAX_VALUE;
            for(int i=start;i<end;i++){
                Candle c=values.get(i);lo=Math.min(lo,c.low);hi=Math.max(hi,c.high);
            }
            min=lo;max=hi;
        }
    }
    Bounds bounds(int start,int end){
        if(bounds==null||bounds.start!=start||bounds.end!=end)bounds=new Bounds(start,end,candles);
        return bounds;
    }
    static float map(double v,double min,double max,float top,float bottom){
        return bottom-(float)((v-min)/(max-min))*(bottom-top);
    }

    /** Single retained viewport; all numbers use the original float projection. */
    static final class Geometry {
        final int start,end;
        final float left,step,top,bottom;
        final double min,max;
        final float[] x,high,low,open,close;
        Geometry(int start,int end,float left,float step,double min,double max,float top,float bottom,List<Candle> candles){
            this.start=start;this.end=end;this.left=left;this.step=step;this.min=min;this.max=max;this.top=top;this.bottom=bottom;
            int count=end-start;
            x=new float[count];high=new float[count];low=new float[count];open=new float[count];close=new float[count];
            for(int i=0;i<count;i++){
                Candle c=candles.get(start+i);
                x[i]=left+(i+.5f)*step;
                high[i]=map(c.high,min,max,top,bottom);
                low[i]=map(c.low,min,max,top,bottom);
                open[i]=map(c.open,min,max,top,bottom);
                close[i]=map(c.close,min,max,top,bottom);
            }
        }
        boolean matches(int s,int e,float l,float st,double lo,double hi,float t,float b){
            return start==s&&end==e&&Float.compare(left,l)==0&&Float.compare(step,st)==0&&
                    Double.compare(min,lo)==0&&Double.compare(max,hi)==0&&Float.compare(top,t)==0&&Float.compare(bottom,b)==0;
        }
    }
    Geometry geometry(int start,int end,float left,float step,double min,double max,float top,float bottom){
        if(geometry==null||!geometry.matches(start,end,left,step,min,max,top,bottom)){
            geometry=new Geometry(start,end,left,step,min,max,top,bottom,candles);geometryBuilds++;
        }
        return geometry;
    }
    double[] emaValues(int period){
        if(emaValues==null||emaPeriod!=period){
            // emaSeries is forward recursive after its SMA seed, so the
            // prefix [0,end) is bit-for-bit identical to an end-sized input.
            double[] closes=new double[candles.size()];
            for(int i=0;i<closes.length;i++)closes[i]=candles.get(i).close;
            emaValues=IndicatorEngine.emaSeries(closes,period);emaPeriod=period;emaBuilds++;
        }
        return emaValues;
    }
    IchimokuOverlay ichimoku(){
        if(ichimoku==null){ichimoku=new IchimokuOverlay(candles);ichimokuBuilds++;}
        return ichimoku;
    }
    int ichimokuBuilds(){return ichimokuBuilds;}
    String timeLabel(int index){
        String label=timeLabels[index];
        if(label==null)timeLabels[index]=label=utcFormat.format(new Date(candles.get(index).openTimeMs));
        return label;
    }
    int geometryBuilds(){return geometryBuilds;}
    int emaBuilds(){return emaBuilds;}
}
