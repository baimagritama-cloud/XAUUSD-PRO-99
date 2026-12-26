package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleTimeframe;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.prediction.PredictionErrorAudit.*;

public class PredictionErrorAuditTest {
    private static final String SRC="BiQuote OHLC SQLite", BID="EVTradeLabs candidate BID";
    private static final long BASE=1_735_689_600_000L,H=3_600_000L;
    private static long aligned(CandleTimeframe tf){
        long a=BASE-Math.floorMod(BASE,tf.durationMs);
        while(!tf.isAligned(a))a-=86_400_000L;
        return a;
    }
    private static Candle bar(CandleTimeframe tf,long open,double o,double hi,double lo,double c,String src,long receipt){
        return new Candle("XAUUSD",tf,open,o,hi,lo,c,0,0,false,src,receipt);
    }
    private static List<Candle> history(CandleTimeframe tf,long end,boolean breakout,boolean late,String src){
        List<Candle> out=new ArrayList<>();
        long d=tf.durationMs;
        for(int i=15;i>0;i--){
            long start=end-i*d,receipt=BID.equals(src)?0:late?end+1:start+d;
            out.add(i==1&&breakout?bar(tf,start,100,102.2,99.8,102,src,receipt):
                bar(tf,start,100,100.5,99.5,100,src,receipt));
        }
        return out;
    }
    private static Frozen freezeM15(List<Candle> prefix,int direction,List<Candle> higher){
        CandleTimeframe tf=CandleTimeframe.M15;long issue=aligned(tf);
        return freeze(tf,false,prefix,direction,issue,issue,issue+2*H,Mode.MARKET_TIME_REPLAY,false,higher);
    }
    @Test public void detectsFailedCloseBreakoutButNotPathOrder(){
        CandleTimeframe tf=CandleTimeframe.M15;long end=aligned(tf);
        Frozen frozen=freezeM15(history(tf,end,true,false,SRC),1,null);
        assertNotNull(frozen);
        Outcome r=settle(frozen,bar(tf,end,102,102.2,99.8,100,SRC,end+tf.durationMs),end+H);
        assertTrue(r.valid);assertFalse(r.hit);
        assertEquals(EnumSet.of(Evidence.FAILED_CLOSE_BREAKOUT),r.evidence);
        assertEquals(100.5,frozen.resistance,0);
    }
    @Test public void priorRangeRejectionAndConflictCanCoexist(){
        CandleTimeframe tf=CandleTimeframe.M15;long issue=aligned(tf),d=tf.durationMs;
        List<Candle> higher=new ArrayList<>();
        for(int i=3;i>0;i--){
            long start=issue-i*H;double v=103+i;
            higher.add(bar(CandleTimeframe.H1,start,v+0.3,v+0.4,v-0.2,v,SRC,start+H));
        }
        Frozen f=freezeM15(history(tf,issue,false,false,SRC),1,higher);
        assertEquals(-1,f.higherDirection);
        Outcome r=settle(f,bar(tf,issue,100,101,99,99.5,SRC,issue+d),issue+H);
        assertTrue(r.valid);assertFalse(r.hit);
        assertEquals(EnumSet.of(Evidence.PRIOR_RANGE_REJECTION,Evidence.HIGHER_TIMEFRAME_CONFLICT),r.evidence);
        // Late receipt is marked in market-time replay, but never used in receipt-locked context.
        higher.set(2,bar(CandleTimeframe.H1,issue-H,104.3,104.4,103.8,104,SRC,issue+1));
        f=freezeM15(history(tf,issue,false,false,SRC),1,higher);
        assertEquals(-1,f.higherDirection);assertTrue(f.lateReceipt);
        Frozen locked=freeze(tf,false,history(tf,issue,false,false,SRC),1,issue,issue,issue+H,
            Mode.RECEIPT_LOCKED,false,higher);
        assertEquals(0,locked.higherDirection);
        // Derived/native family permitted but candidate cannot be mixed.
        Frozen derived=freeze(tf,false,history(tf,issue,false,false,"BiQuote complete native aggregate (research)"),
            1,issue,issue,issue+H,Mode.MARKET_TIME_REPLAY,false,higher);
        assertEquals(-1,derived.higherDirection);
        Frozen candidate=freeze(tf,false,history(tf,issue,false,false,BID),1,issue,issue,issue+H,
            Mode.MARKET_TIME_REPLAY,false,higher);
        assertEquals(0,candidate.higherDirection);
    }
    @Test public void receiptLockedAndArchiveModeAreDifferent(){
        CandleTimeframe tf=CandleTimeframe.M15;long issue=aligned(tf);
        List<Candle> late=history(tf,issue,false,true,SRC);
        assertNull(freeze(tf,false,late,1,issue,issue,issue+H,Mode.RECEIPT_LOCKED,false,null));
        assertTrue(freezeM15(late,1,null).lateReceipt);
        assertTrue(freezeM15(history(tf,issue,false,false,BID),1,null).lateReceipt);
        assertNull(freeze(tf,false,history(tf,issue,false,false,BID),1,issue,issue,issue+H,
            Mode.RECEIPT_LOCKED,false,null));
    }
    @Test public void exactTargetsNoGapsNoSourceMixingNoFuture(){
        CandleTimeframe tf=CandleTimeframe.M15;long issue=aligned(tf),d=tf.durationMs;
        List<Candle> p=history(tf,issue,false,false,SRC);
        Frozen f=freezeM15(p,1,null);
        assertFalse(settle(f,bar(tf,issue+d,100,101,99,100.2,SRC,issue+2*d),issue+H).valid);
        assertFalse(settle(f,bar(tf,issue,100,101,99,100.2,BID,0),issue+H).valid);
        assertFalse(settle(f,bar(tf,issue,100,101,99,100.2,SRC,issue+d),issue).valid);
        p.remove(5);
        assertNull(freezeM15(p,1,null));
        p=history(tf,issue,false,false,SRC);
        p.add(bar(tf,issue,100,101,99,100.2,SRC,issue+d));
        assertNull(freezeM15(p,1,null));
        p=history(tf,issue,false,false,SRC);
        // Original frozen resistance remains fixed after caller mutates list.
        p.set(2,bar(tf,issue-13*d,100,500,99,100,SRC,issue-12*d));
        assertEquals(100.5,f.resistance,0);
    }
    @Test public void supportsAllTimeframesAndWithholdsUnverifiedWeekly(){
        for(CandleTimeframe tf:CandleTimeframe.values()){
            long issue=aligned(tf),d=tf.durationMs;
            List<Candle> p=history(tf,issue,false,false,SRC);
            if(tf==CandleTimeframe.W1)
                assertNull(freeze(tf,false,p,1,issue,issue,issue+d,Mode.MARKET_TIME_REPLAY,false,null));
            Frozen f=freeze(tf,false,p,1,issue,issue,issue+d,Mode.MARKET_TIME_REPLAY,true,null);
            assertNotNull(tf.name(),f);
            assertTrue(settle(f,bar(tf,issue,100,101,99,100.8,SRC,issue+d),issue+d).hit);
        }
    }
    @Test public void persistedHourlyUsesSeparateOriginIssueAndFrozenAtr(){
        CandleTimeframe tf=CandleTimeframe.H1;long issue=aligned(tf),target=issue+2*H;
        List<Candle> p=history(tf,issue,false,false,SRC);
        p.set(14,bar(tf,issue-H,100,100.5,99.5,100,SRC,issue+10));
        Frozen f=freezeStoredHourly(p,1,issue,issue+20,target,target+H,1,null);
        assertNotNull(f);assertEquals(2,f.lead);assertEquals(1,f.atr,0);
        assertNull(freezeStoredHourly(p,1,issue,issue+5,target,target+H,1,null));
        assertNull(freezeStoredHourly(p,1,issue,issue+20,issue,target+H,1,null));
        assertNull(freezeStoredHourly(p,1,issue,issue+20,target,target+H,1.1,null));
        Candle y=bar(tf,target,100,100.4,99.6,100.12,SRC,target+H);
        Builder b=new Builder(Mode.RECEIPT_LOCKED);
        b.recordStoredHourly(2,issue,target,f,y,2,target+H);
        assertEquals(1,b.hourly().misses);
        assertEquals(1,b.lead(2).dojiActual);
        // Mismatched stored actual direction: unknown, not wrong forecast.
        Builder bad=new Builder(Mode.RECEIPT_LOCKED);
        bad.recordStoredHourly(2,issue,target,f,y,1,target+H);
        assertEquals(1,bad.hourly().unknown);assertEquals(0,bad.hourly().misses);
    }
    @Test public void sampleAccountingUnknownAbstainHitsAndDuplicateAreSeparate(){
        CandleTimeframe tf=CandleTimeframe.M15;long issue=aligned(tf),d=tf.durationMs;
        Builder b=new Builder(Mode.MARKET_TIME_REPLAY);
        for(int k=0;k<4;k++){
            long start=issue+k*d;
            int forecast=k==0?1:k==1?0:k==2?2:1;
            Frozen f=freeze(tf,false,history(tf,start,false,false,SRC),forecast,start,start,start+d,
                Mode.MARKET_TIME_REPLAY,false,null);
            Candle y=bar(tf,start,100,100.5,99.5,k==0?100.4:k==2?100:99.7,SRC,start+d);
            b.record(tf,false,0,start,start,k==3?null:f,y,start+d);
            b.record(tf,false,0,start,start,f,y,start+d);
        }
        Counts c=b.timeframe(tf);
        assertEquals(4,c.attempted);assertEquals(3,c.evaluable);
        assertEquals(1,c.directional);assertEquals(1,c.hits);assertEquals(0,c.misses);
        assertEquals(1,c.abstained);assertEquals(1,c.sidewaysPredictions);assertEquals(1,c.sidewaysHits);
        assertEquals(1,c.unknown);
        assertTrue(b.render().contains("W1 | uji=0"));
        assertTrue(b.render().contains("D1 per jam | uji=0"));
        assertTrue(b.render().contains("Duplikat diabaikan=4"));
    }

    @Test public void d1ObservedFridaySundayAndShortLargeFramesAreExplicit(){
        CandleTimeframe tf=CandleTimeframe.D1;long d=tf.durationMs;
        long fri=aligned(tf);while(Math.floorMod(Math.floorDiv(fri,d)+4,7)!=5)fri+=d;
        long issue=fri+d,target=issue+d;
        List<Candle> p=history(tf,issue,false,false,SRC);
        Frozen f=freeze(tf,false,p,1,issue,target,target+d,Mode.MARKET_TIME_REPLAY,false,null);
        assertNotNull(f);
        assertNull(freeze(tf,false,p,1,issue,target,target+d,Mode.RECEIPT_LOCKED,false,null));
        assertNull(freeze(tf,false,p,1,issue,target+d,target+2*d,Mode.MARKET_TIME_REPLAY,false,null));
        Builder b=new Builder(Mode.MARKET_TIME_REPLAY);
        b.record(tf,false,0,issue,target,f,bar(tf,target,100,101,99,100.8,SRC,target+d),target+d);
        assertEquals(1,b.timeframe(tf).hits);
        for(CandleTimeframe x:new CandleTimeframe[]{CandleTimeframe.H8,CandleTimeframe.H12}){
            long end=aligned(x),step=x.durationMs;
            List<Candle> rows=history(x,end,false,false,SRC);
            int n=x==CandleTimeframe.H8?12:8;
            rows=rows.subList(rows.size()-n,rows.size());
            assertNotNull(freeze(x,false,rows,1,end,end,end+step,Mode.MARKET_TIME_REPLAY,false,null));
        }
    }
}
