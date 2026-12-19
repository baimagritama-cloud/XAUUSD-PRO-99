package com.xauusdpro99.notification;

import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.*;

/** An immutable causal view of recorded market context, with subsequently observed closed OHLC. */
public final class MarketReplay {
    public static final int BEFORE_LIMIT=40, AFTER_LIMIT=20;
    public final CandleTimeframe frame;
    public final long recordedAt,eventAt;
    public final double price;
    public final String indicator,source;
    public final List<Bar> before,after;

    public static final class Bar {
        public final long time;
        public final double open,high,low,close;
        public final String source;
        Bar(Candle c){time=c.openTimeMs;open=c.open;high=c.high;low=c.low;close=c.close;source=c.source;}
        Candle candle(CandleTimeframe tf){return new Candle("XAUUSD",tf,time,open,high,low,close,Double.NaN,0,false,source,0);}
    }
    private MarketReplay(CandleTimeframe tf,long recordedAt,long eventAt,double price,String indicator,String source,List<Bar> before,List<Bar> after){
        this.frame=tf;this.recordedAt=recordedAt;this.eventAt=eventAt;this.price=price;this.indicator=indicator;this.source=source;
        this.before=Collections.unmodifiableList(new ArrayList<>(before));this.after=Collections.unmodifiableList(new ArrayList<>(after));
    }
    private static boolean usable(Candle c,CandleTimeframe tf,long now){
        return c!=null&&tf==c.timeframe&&"XAUUSD".equalsIgnoreCase(c.symbol)&&c.openTimeMs>0&&tf.isAligned(c.openTimeMs)&&c.isClosedAt(now)
            &&(c.receivedAtMs<=0||c.receivedAtMs<=now)&&Double.isFinite(c.open)&&Double.isFinite(c.high)&&Double.isFinite(c.low)&&Double.isFinite(c.close)
            &&c.low>0&&c.low<=Math.min(c.open,c.close)&&c.high>=Math.max(c.open,c.close);
    }
    public static MarketReplay capture(CandleTimeframe tf,long recordedAt,long eventAt,double price,String indicator,String source,List<Candle> data){
        if(tf==null||recordedAt<=0||eventAt<=0||eventAt>recordedAt||!Double.isFinite(price)||price<=0||data==null)return null;
        TreeMap<Long,Bar> eligible=new TreeMap<>();
        for(Candle c:data)if(usable(c,tf,recordedAt))eligible.put(c.openTimeMs,new Bar(c));
        while(eligible.size()>BEFORE_LIMIT)eligible.pollFirstEntry();
        if(eligible.isEmpty())return null;
        return new MarketReplay(tf,recordedAt,eventAt,price,indicator,source,new ArrayList<>(eligible.values()),Collections.emptyList());
    }
    public MarketReplay withObserved(List<Candle> data,long now){
        if(data==null||now<recordedAt)return this;
        TreeMap<Long,Bar> eligible=new TreeMap<>();
        for(Bar b:after)eligible.put(b.time,b);
        for(Candle c:data)if(usable(c,frame,now)&&c.openTimeMs>=recordedAt&&c.closeTimeMs()<=recordedAt+(AFTER_LIMIT+1L)*frame.durationMs)eligible.putIfAbsent(c.openTimeMs,new Bar(c));
        while(eligible.size()>AFTER_LIMIT)eligible.pollLastEntry();
        if(eligible.size()==after.size()&&new ArrayList<>(eligible.values()).equals(after))return this;
        return new MarketReplay(frame,recordedAt,eventAt,price,indicator,source,before,new ArrayList<>(eligible.values()));
    }
    public List<Candle> chartCandles(){
        List<Candle> result=new ArrayList<>();for(Bar b:before)result.add(b.candle(frame));for(Bar b:after)result.add(b.candle(frame));return result;
    }
    public int gaps(){
        int n=0;
        for(List<Bar> bars:Arrays.asList(before,after))for(int i=1;i<bars.size();i++)if(bars.get(i).time-bars.get(i-1).time!=frame.durationMs)n++;
        return n;
    }
    public boolean valid(){return frame!=null&&recordedAt>0&&eventAt>0&&eventAt<=recordedAt&&Double.isFinite(price)&&price>0&&before!=null&&!before.isEmpty()&&after!=null&&before.size()<=BEFORE_LIMIT&&after.size()<=AFTER_LIMIT;}
}
