package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.ArrayList;
import java.util.List;

/** Experimental prospective path. Pure logic; no order placement or signal-engine dependency. */
final class CandlePathEngine {
    static final long MAX_GAP_MS=10_000L, MAX_QUOTE_AGE_MS=5_000L, MAX_LOCK_DELAY_MS=30_000L;
    static final int DOWN=-1, UP=1, UNKNOWN=0;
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
        final int version,nearest,legacy;
        Plan(CandleTimeframe frame,long open,long close,long locked,Quote anchor,boolean downFirst,Zone first,Zone second,double invalidation){
            this(frame,open,close,locked,anchor,downFirst,first,second,invalidation,1,UNKNOWN,UNKNOWN);
        }
        Plan(CandleTimeframe frame,long open,long close,long locked,Quote anchor,boolean downFirst,Zone first,Zone second,double invalidation,
                int version,int nearest,int legacy){
            this.version=version;this.nearest=nearest;this.legacy=legacy;
            this.frame=frame;this.open=open;this.close=close;this.locked=locked;this.anchor=anchor;this.downFirst=downFirst;
            this.first=first;this.second=second;this.invalidation=invalidation;
        }
    }
    private static Zone[] bands(CandleTimeframe frame,long open,long locked,double atr,Quote anchor,List<Zone> zones){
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
        return demand==null||supply==null?null:new Zone[]{demand,supply};
    }

    private static Plan plan(CandleTimeframe frame,long open,long locked,double atr,Quote anchor,Zone[] bands,int first,
                             int version,int nearest,int legacy){
        boolean downFirst=first==DOWN;
        Zone demand=bands[0],supply=bands[1];
        double buffer=Math.max(.02,.05*atr);
        double invalidation=downFirst?Math.floor((demand.low-buffer)*100)/100:Math.ceil((supply.high+buffer)*100)/100;
        if(!price(invalidation))return null;
        return new Plan(frame,open,open+frame.durationMs,locked,anchor,downFirst,downFirst?demand:supply,
                downFirst?supply:demand,invalidation,version,nearest,legacy);
    }

    /** Legacy selector retained for reproducibility of v1 fixtures, not for live selection. */
    static Plan select(CandleTimeframe frame,long open,long locked,boolean bullish,double atr,Quote anchor,List<Zone> zones){
        Zone[] pair=bands(frame,open,locked,atr,anchor,zones);
        return pair==null?null:plan(frame,open,locked,atr,anchor,pair,bullish?DOWN:UP,1,UNKNOWN,UNKNOWN);
    }

    /** Ranks the first zone independently of the predicted closing direction. */
    static Plan selectOrdered(CandleTimeframe frame,long open,long locked,double atr,Quote anchor,List<Zone> zones,
                              List<Quote> observed,int legacy){
        Zone[] pair=bands(frame,open,locked,atr,anchor,zones);
        if(pair==null||observed==null||observed.isEmpty())return null;
        List<Quote> recent=new ArrayList<>();
        Quote previous=null,beginning=null;
        for(Quote q:observed){
            if(q==null)return null;
            if(q.source<open)continue;
            // Use only ticks that were received by the prospective lock.
            if(q.source>anchor.source||q.received>locked||q.received<q.source||!price(q.mid))return null;
            if(previous!=null){
                if(q.source==previous.source&&q.mid==previous.mid)continue;
                if(q.source<=previous.source||q.source-previous.source>MAX_GAP_MS)return null;
            }
            if(beginning==null)beginning=q;
            previous=q;
            if(q.mid<=pair[0].high||q.mid>=pair[1].low)return null; // first-zone call must still be prospective
            if(q.source>=anchor.source-12_000L)recent.add(q);
        }
        if(beginning==null||beginning.source-open>MAX_GAP_MS||previous.source!=anchor.source||previous.mid!=anchor.mid||
                recent.size()<4||anchor.source-recent.get(0).source<1_500L)return null;
        double net=anchor.mid-recent.get(0).mid,total=0,recentTravel=0,recentNet=0;
        int up=0,down=0;
        int recentLegStart=recent.size()-Math.max(2,(recent.size()-1)/2);
        for(int i=1;i<recent.size();i++){
            double move=recent.get(i).mid-recent.get(i-1).mid;
            total+=Math.abs(move);
            if(move>0)up++;else if(move<0)down++;
            if(i>=recentLegStart){recentNet+=move;recentTravel+=Math.abs(move);}
        }
        if(up+down<3||total==0||Math.abs(net)<Math.max(.02,atr*.025)||recentTravel==0)return null;
        double latestImpulse=recentNet/recentTravel;
        if(Math.signum(net)*latestImpulse<-.25)return null;
        double pressure=.48*net/total+.32*(up-down)/(up+down)+.20*latestImpulse;
        double gapDown=anchor.mid-pair[0].high,gapUp=pair[1].low-anchor.mid;
        double distanceBias=(gapDown-gapUp)/(gapDown+gapUp);
        double score=.78*pressure+.22*distanceBias;
        if(Math.abs(score)<.30||Math.signum(score)!=Math.signum(pressure))return null;
        int first=score<0?DOWN:UP;
        double remaining=(double)(open+frame.durationMs-locked)/frame.durationMs;
        double required=(first==DOWN?gapDown:gapUp)+(pair[1].low-pair[0].high);
        if(required>1.35*atr*Math.sqrt(remaining))return null;
        int nearest=Math.abs(gapDown-gapUp)<.005?UNKNOWN:(gapDown<gapUp?DOWN:UP);
        return plan(frame,open,locked,atr,anchor,pair,first,2,nearest,legacy);
    }
    static final class Tracker {
        final Plan plan;
        long lastSource,firstAt,secondAt;
        double lastMid;
        long tentativeAt;
        double tentativeMid;
        int tentativeDirection,verifiedFirst;
        boolean firstSaved;
        Outcome outcome=Outcome.PENDING;
        Tracker(Plan plan){this.plan=plan;this.lastSource=plan.anchor.source;this.lastMid=plan.anchor.mid;}
        void breakCoverage(){if(outcome==Outcome.PENDING||waitingForFirstProof())outcome=Outcome.INCOMPLETE;tentativeAt=0;}
        boolean waitingForFirstProof(){return plan.version==2&&tentativeAt>0&&verifiedFirst==UNKNOWN;}
        private void confirmFirst(Quote q,long now){
            if(!waitingForFirstProof()||q==null||!q.valid(now))return;
            if(q.source==tentativeAt&&q.mid!=tentativeMid){breakCoverage();return;}
            if(q.source>tentativeAt){
                verifiedFirst=tentativeDirection;
                tentativeAt=0;
            }
        }
        private void rememberFirst(Quote q,int direction){
            if(plan.version==2&&verifiedFirst==UNKNOWN&&tentativeAt==0){
                tentativeAt=q.source;tentativeMid=q.mid;tentativeDirection=direction;
            }
        }
        void observe(Quote q,long now){
            confirmFirst(q,now);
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
                if(firstAt==0)rememberFirst(q,plan.downFirst?UP:DOWN);
                secondAt=q.source;outcome=firstAt==0?Outcome.SECOND_BEFORE_FIRST:Outcome.BOTH_ORDERED;return;
            }
            if(firstAt==0&&plan.first.contains(q.mid)){
                firstAt=q.source;
                rememberFirst(q,plan.downFirst?DOWN:UP);
            }
        }
        void expire(long now){
            if(waitingForFirstProof()&&now-tentativeAt>MAX_GAP_MS)breakCoverage();
            if(outcome!=Outcome.PENDING||now<plan.close+MAX_QUOTE_AGE_MS)return;
            if(plan.close-lastSource>MAX_GAP_MS){breakCoverage();return;}
            outcome=firstAt==0?Outcome.NEITHER:Outcome.FIRST_ONLY;
        }
    }
}
