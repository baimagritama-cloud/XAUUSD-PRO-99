package com.xauusdpro99;

import java.util.Locale;

/** Pure price-level selection for an informational close condition, never a trade signal. */
final class ZoneBreakoutTarget {
    private ZoneBreakoutTarget(){}
    private static boolean valid(double price){
        return Double.isFinite(price)&&price>0&&price<Long.MAX_VALUE/100d;
    }
    private static boolean beyond(double boundary,boolean upper,double candidate){
        if(!valid(boundary)||!valid(candidate))return false;
        long from=Math.round(boundary*100d),to=Math.round(candidate*100d);
        return upper?to>from:to<from;
    }
    static double nearer(double boundary,boolean upper,double current,double candidate){
        boolean currentValid=beyond(boundary,upper,current);
        if(!beyond(boundary,upper,candidate))return currentValid?current:Double.NaN;
        if(!currentValid)return candidate;
        return upper?Math.min(current,candidate):Math.max(current,candidate);
    }
    static String description(double boundary,boolean upper,double target){
        String prefix=String.format(Locale.US,"Jika candle close di %s %.2f, ",upper?"atas":"bawah",boundary);
        if(!beyond(boundary,upper,target))return prefix+"target belum valid.";
        return prefix+String.format(Locale.US,"potensi %s ke %.2f.",upper?"naik":"turun",target);
    }
}
