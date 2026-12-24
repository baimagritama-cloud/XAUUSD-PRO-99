package com.xauusdpro99.data.prediction;

/** A target touch is observed, not a prediction of the eventual close or trade result. */
public final class ForecastTargetTouch {
    public static final String HIT="SUDAH TERSENTUH", PENDING="BELUM TERSENTUH";
    private ForecastTargetTouch(){}
    public static String status(boolean touched){return touched?HIT:PENDING;}
    public static boolean price(double p){return Double.isFinite(p)&&p>0;}
    public static boolean eligible(long issued,long end,Long source,long now){
        return issued>0&&end>issued&&source!=null&&source>=issued&&source<end&&
                now>=source&&now-source<=15_000L&&now<end;
    }
    public static boolean reached(String direction,double target,double mid){
        if(!price(target)||!price(mid))return false;
        if("BULLISH".equalsIgnoreCase(direction))return mid>=target;
        if("BEARISH".equalsIgnoreCase(direction))return mid<=target;
        return false;
    }
    /** Hourly forecast is issued before its slot; using native H1 range is valid only in that exact slot. */
    public static boolean rangeReached(String direction,double initial,double target,double low,double high){
        if(!price(initial)||!price(target)||!price(low)||!price(high)||low>high)return false;
        if("BULLISH".equalsIgnoreCase(direction))return high>=target;
        if("BEARISH".equalsIgnoreCase(direction))return low<=target;
        if("SIDEWAYS".equalsIgnoreCase(direction))return low<=target&&high>=target;
        return false;
    }
    public static final class Range {
        public final long slot; public final double low,high;
        Range(long slot,double low,double high){this.slot=slot;this.low=low;this.high=high;}
    }
    /** Retain only two source-hour ranges, never infer a touch from missing ticks. */
    public static final class HourRanges {
        private static final long HOUR=3_600_000L;
        private final java.util.TreeMap<Long,Range> ranges=new java.util.TreeMap<>();
        public synchronized void observe(Long source,long now,double mid){
            if(source==null||source<=0||source>now||now-source>15_000L||!price(mid))return;
            long slot=Math.floorDiv(source,HOUR)*HOUR;
            Range old=ranges.get(slot);
            ranges.put(slot,old==null?new Range(slot,mid,mid):new Range(slot,Math.min(old.low,mid),Math.max(old.high,mid)));
            while(ranges.size()>2)ranges.pollFirstEntry();
        }
        public synchronized java.util.List<Range> snapshot(){return new java.util.ArrayList<>(ranges.values());}
    }
}
