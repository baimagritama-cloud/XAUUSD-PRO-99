package com.xauusdpro99.voice;

import java.util.Locale;

/** One bounded M1 speech opportunity; preview and confirmed fallback share the same minute key. */
public final class M1ForecastVoiceMessage {
    public static final long PREVIEW_MS=5_000L, CONFIRMED_MS=10_000L;
    public final long targetMinute;
    public final boolean preview;
    public final String direction;
    public final double target;
    public M1ForecastVoiceMessage(long targetMinute,boolean preview,String direction,double target){
        this.targetMinute=targetMinute;this.preview=preview;this.direction=direction;this.target=target;
    }
    public boolean fresh(long now){
        return text()!=null&&targetMinute>0&&targetMinute%60_000L==0&&now>0&&
                (preview?now>=targetMinute-PREVIEW_MS&&now<targetMinute:
                         now>=targetMinute&&now<=targetMinute+CONFIRMED_MS);
    }
    public String text(){
        boolean up="bullish".equals(direction),down="bearish".equals(direction);
        if((!up&&!down)||!Double.isFinite(target)||target<=0)return null;
        return "M satu "+(up?"naik":"turun")+" ke "+String.format(new Locale("id","ID"),"%.2f",target);
    }
}
