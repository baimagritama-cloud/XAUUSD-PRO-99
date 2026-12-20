package com.xauusdpro99.data.prediction;

import java.util.Locale;
import static com.xauusdpro99.data.prediction.CandlePathEngine.*;

/** Read-only speech snapshot; freshness is revoked permanently at the first observed touch or lost coverage. */
public final class CandlePathVoice {
    private final Plan plan;
    private final long streamEpoch;
    private volatile Quote quote;
    private volatile boolean cancelled;
    CandlePathVoice(Plan plan,long epoch){this.plan=plan;this.streamEpoch=epoch;this.quote=plan.anchor;}
    public String timeframe(){return plan.frame.name();}
    public long candleOpen(){return plan.open;}
    private static String priceText(double price){return String.format(new Locale("id","ID"),"%.2f",price);}
    public String message(){
        String frame=plan.frame.name().equals("M3")?"M tiga":plan.frame.name().equals("M5")?"M lima":"M lima belas";
        return formatMessage(frame);
    }
    public String popupMessage(){return formatMessage(plan.frame.name());}
    private String formatMessage(String frame){
        return "Prediksi jalur candle di "+frame+". Potensi "+(plan.downFirst?"turun":"naik")+" dulu ke area "+
            priceText(plan.first.low)+" sampai "+priceText(plan.first.high)+", lalu "+(plan.downFirst?"naik":"turun")+" ke area "+
            priceText(plan.second.low)+" sampai "+priceText(plan.second.high)+". Bukan sinyal entry.";
    }
    void update(Tracker tracker,Quote latest){
        if(tracker.outcome!=Outcome.PENDING||tracker.firstAt>0||latest==null){cancelled=true;return;}
        quote=latest;
    }
    void cancel(){cancelled=true;}
    boolean fresh(long epoch,long now,Double bid,Double ask){
        Quote q=quote;
        if(cancelled||epoch!=streamEpoch||now<plan.locked||now>=plan.close||now-plan.open>MAX_LOCK_DELAY_MS||
            q==null||!q.valid(now)||bid==null||ask==null||!price(bid)||!price(ask)||bid>ask)return false;
        double low=plan.downFirst?plan.first.high:plan.second.high,high=plan.downFirst?plan.second.low:plan.first.low;
        return q.mid>low&&q.mid<high&&bid>low&&ask<high;
    }
}
