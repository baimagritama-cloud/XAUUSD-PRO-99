package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.List;

/** Experimental prospective path. Pure logic; no order placement or signal-engine dependency. */
final class CandlePathEngine {
    static final long MAX_GAP_MS=10_000L, MAX_QUOTE_AGE_MS=5_000L, MAX_LOCK_DELAY_MS=30_000L;
    enum Outcome { PENDING, BOTH_ORDERED, SECOND_BEFORE_FIRST, INVALIDATED, FIRST_ONLY, NEITHER, INCOMPLETE }
    static boolean price(double p){return Double.isFinite(p)&&p>0;}
    static final class Zone {
        final boolean demand; final double low,high; final long confirmed;
        Zone(boolean demand,double low,double high,long confirmed){this.demand=demand;this.low=low;this.high=high;this.confirmed=confirmed;}
        boolean valid(long cutoff){return price(low)&&price(high)&&low<high&&confirmed>0&&confirmed<=cutoff;}
        boolean contains(double p){return p>=low&&p<=high;}
        boolean skipped(double a,double b){return (a<low&&b>high)||(b<low&&a>high);}
    }
    static final class Quote {
        final long source,received;final double mid;
        Quote(long source,long received,double mid){this.source=source;this.received=received;this.mid=mid;}
        boolean valid(long now){return source>0&&received>=source&&now>=received&&now-source<=MAX_QUOTE_AGE_MS&&price(mid);}
    }
    static final class Plan {
        final CandleTimeframe frame;final boolean downFirst;final long open,close,locked;
        final Quote anchor;final Zone first,second;final double invalidation;
        Plan(CandleTimeframe frame,long open,long close,long locked,Quote anchor,boolean downFirst,Zone first,Zone second,double invalidation){
            this.frame=frame;this.open=open;this.close=close;this.locked=locked;this.anchor=anchor;this.downFirst=downFirst;
            this.first=first;this.second=second;this.invalidation=invalidation;
        }
    }
    /** The existing close-direction forecast is a filter, not evidence of intrabar ordering. */
    static Plan select(CandleTimeframe frame,long open,long locked,boolean bullish,double atr,Quote anchor,List<Zone> zones){
        if((frame!=CandleTimeframe.M3&&frame!=CandleTimeframe.M5&&frame!=CandleTimeframe.M15)||open<=0||!frame.isAligned(open)||
            locked<open||locked-open>MAX_LOCK_DELAY_MS||anchor==null||anchor.source<open||!anchor.valid(locked)||!price(atr)||zones==null)return null;
        Zone demand=null,supply=null;
        double minDistance=Math.max(.02,.05*atr);
        for(Zone z:zones){
            if(z==null||!z.valid(open))continue;
            if(z.demand&&anchor.mid-z.high>=minDistance&&anchor.mid-z.high<=atr&&z.high-z.low<=atr*.5
                &&(demand==null||z.high>demand.high||(z.high==demand.high&&z.low>demand.low)))demand=z;
            if(!z.demand&&z.low-anchor.mid>=minDistance&&z.low-anchor.mid<=atr&&z.high-z.low<=atr*.5
                &&(supply==null||z.low<supply.low||(z.low==supply.low&&z.high<supply.high)))supply=z;
        }
        if(demand==null||supply==null)return null;
        double invalidation=bullish?Math.floor((demand.low-minDistance)*100)/100:Math.ceil((supply.high+minDistance)*100)/100;
        if(!price(invalidation))return null;
        return new Plan(frame,open,open+frame.durationMs,locked,anchor,bullish,bullish?demand:supply,bullish?supply:demand,invalidation);
    }
    static final class Tracker {
        final Plan plan;
        long lastSource,firstAt,secondAt;
        double lastMid;
        Outcome outcome=Outcome.PENDING;
        Tracker(Plan plan){this.plan=plan;this.lastSource=plan.anchor.source;this.lastMid=plan.anchor.mid;}
        void breakCoverage(){if(outcome==Outcome.PENDING)outcome=Outcome.INCOMPLETE;}
        void observe(Quote q,long now){
            if(outcome!=Outcome.PENDING)return;
            if(q==null||!q.valid(now)){breakCoverage();return;}
            if(q.source<=plan.locked)return; // queued/delayed quotes from before the prospective lock are never scored
            if(q.source>=plan.close){expire(now);return;}
            if(q.source==lastSource&&q.mid==lastMid)return;
            if(q.source<=lastSource||q.source-lastSource>MAX_GAP_MS){breakCoverage();return;}
            // A jump completely over a still-relevant zone is ambiguous; do not infer a touch.
            if((firstAt==0&&plan.first.skipped(lastMid,q.mid))||plan.second.skipped(lastMid,q.mid)){breakCoverage();return;}
            lastSource=q.source;lastMid=q.mid;
            if((plan.downFirst&&q.mid<=plan.invalidation)||(!plan.downFirst&&q.mid>=plan.invalidation)){outcome=Outcome.INVALIDATED;return;}
            if(plan.second.contains(q.mid)){
                secondAt=q.source;outcome=firstAt==0?Outcome.SECOND_BEFORE_FIRST:Outcome.BOTH_ORDERED;return;
            }
            if(firstAt==0&&plan.first.contains(q.mid))firstAt=q.source;
        }
        void expire(long now){
            if(outcome!=Outcome.PENDING||now<plan.close+MAX_QUOTE_AGE_MS)return;
            if(plan.close-lastSource>MAX_GAP_MS){breakCoverage();return;}
            outcome=firstAt==0?Outcome.NEITHER:Outcome.FIRST_ONLY;
        }
    }
}
