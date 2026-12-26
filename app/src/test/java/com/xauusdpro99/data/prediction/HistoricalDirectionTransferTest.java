package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class HistoricalDirectionTransferTest {
    static final long BASE=1_700_000_000_000L;
    static List<Candle> series(CandleTimeframe tf,long begin,int count,double price,boolean rise,String source){
        long start=begin-Math.floorMod(begin,tf.durationMs);
        List<Candle> rows=new ArrayList<>();
        for(int i=0;i<count;i++){
            long t=start+i*tf.durationMs;double close=price+(rise?1:-1);
            rows.add(new Candle("XAUUSD",tf,t,price,Math.max(price,close)+.3,
                Math.min(price,close)-.3,close,0,0,false,source,
                HistoricalDirectionTransfer.CANDIDATE.equals(source)?0:t+tf.durationMs));
            price=close;
        }
        return rows;
    }
    @Test public void historicalPriorWorksAcrossNativeFramesButNoUnprovedPromotion(){
        for(CandleTimeframe tf:CandleTimeframe.values()){
            if(!tf.nativeSupported)continue;
            long nativeStart=BASE+500L*tf.durationMs;
            List<Candle> n=series(tf,nativeStart,200,5000,true,HistoricalDirectionTransfer.NATIVE);
            List<Candle> c=series(tf,BASE,300,1000,true,HistoricalDirectionTransfer.CANDIDATE);
            long now=n.get(n.size()-1).closeTimeMs();
            HistoricalDirectionTransfer.Report r=HistoricalDirectionTransfer.evaluate(tf,n,c,now);
            assertTrue(tf.name(),r.candidateAvailable>100);
            assertTrue(tf.name(),r.paired>100);
            assertEquals(r.paired,r.pairedBlendHits);
            assertEquals(r.paired,r.pairedNativeHits);
            assertFalse("Perfect baseline cannot be beaten by matching predictions",r.passesResearchGate());
            assertEquals(1,r.latestBlend.direction);
            assertEquals(1.0,r.latestBlendProbability(),1e-12);
        }
    }
    @Test public void futureCandidateLabelsCannotAffectExistingNativeOrigins(){
        CandleTimeframe tf=CandleTimeframe.M5;
        long start=BASE+500L*tf.durationMs;
        List<Candle> n=series(tf,start,200,4000,true,HistoricalDirectionTransfer.NATIVE);
        long last=n.get(n.size()-1).closeTimeMs();
        List<Candle> past=series(tf,BASE,300,1000,true,HistoricalDirectionTransfer.CANDIDATE);
        List<Candle> altered=new ArrayList<>(past);
        altered.addAll(series(tf,last+tf.durationMs,250,5000,false,HistoricalDirectionTransfer.CANDIDATE));
        long now=last+300L*tf.durationMs;
        HistoricalDirectionTransfer.Report a=HistoricalDirectionTransfer.evaluate(tf,n,past,now);
        HistoricalDirectionTransfer.Report b=HistoricalDirectionTransfer.evaluate(tf,n,altered,now);
        assertEquals(a.paired,b.paired);assertEquals(a.blendHits,b.blendHits);
        assertEquals(a.latestCandidate.up,b.latestCandidate.up);
        assertEquals(a.latestCandidate.n,b.latestCandidate.n);
        assertEquals(a.latestBlendProbability(),b.latestBlendProbability(),0);
    }
    @Test public void blendCapsCandidateThirdAndAbstainsWithoutNativeEvidence(){
        HistoricalDirectionTransfer.Vote n=new HistoricalDirectionTransfer.Vote(18,22,0);
        HistoricalDirectionTransfer.Vote c=new HistoricalDirectionTransfer.Vote(48,0,0);
        HistoricalDirectionTransfer.Blend b=new HistoricalDirectionTransfer.Blend(n,c);
        assertEquals(1,b.direction);
        assertEquals((2*.45+1)/3,b.up,1e-12);
        assertEquals(0,new HistoricalDirectionTransfer.Blend(
            new HistoricalDirectionTransfer.Vote(1,0,0),c).direction);
        assertEquals(0,new HistoricalDirectionTransfer.Blend(n,
            new HistoricalDirectionTransfer.Vote(0,0,0)).direction);
    }
    @Test public void noMissingSourceOrFutureArchiveCanBeFabricated(){
        CandleTimeframe tf=CandleTimeframe.M1;
        List<Candle> n=series(tf,BASE,200,4000,true,HistoricalDirectionTransfer.NATIVE);
        long now=n.get(n.size()-1).closeTimeMs();
        HistoricalDirectionTransfer.Report empty=HistoricalDirectionTransfer.evaluate(tf,n,Collections.emptyList(),now);
        assertEquals(0,empty.blendDirectional);
        assertTrue(Double.isNaN(empty.latestBlendProbability()));
        try{
            HistoricalDirectionTransfer.evaluate(tf,n,n,now);fail("Native MID accepted as candidate BID");
        }catch(IllegalArgumentException expected){}
        try{
            HistoricalDirectionTransfer.evaluate(tf,n,series(tf,now,30,4000,true,HistoricalDirectionTransfer.CANDIDATE),now);
            fail("Future candles accepted");
        }catch(IllegalArgumentException expected){}
        try{
            HistoricalDirectionTransfer.evaluate(CandleTimeframe.W1,Collections.emptyList(),Collections.emptyList(),now);
            fail("Unverified W1 accepted");
        }catch(IllegalArgumentException expected){}
    }
    @Test public void researchAggregatesOnlyCompleteNativeBuckets(){
        CandleTimeframe tf=CandleTimeframe.M1,target=CandleTimeframe.M3;
        long start=BASE-Math.floorMod(BASE,target.durationMs);
        List<Candle> n=series(tf,start,9,4000,true,HistoricalDirectionTransfer.NATIVE);
        long now=n.get(8).closeTimeMs();
        List<Candle> all=HistoricalDirectionTransfer.derive(target,n,now);
        assertEquals(3,all.size());assertEquals(HistoricalDirectionTransfer.DERIVED,all.get(0).source);
        assertEquals(n.get(2).close,all.get(0).close,0);
        assertEquals(n.get(2).receivedAtMs,all.get(0).receivedAtMs);
        n.remove(4);
        List<Candle> incomplete=HistoricalDirectionTransfer.derive(target,n,now);
        assertEquals(2,incomplete.size());
        assertEquals(start+2*target.durationMs,incomplete.get(1).openTimeMs);
    }
    @Test public void d1ObservedFridaySundayPairDoesNotFillUnknownHoliday(){
        CandleTimeframe tf=CandleTimeframe.D1;
        long fri=java.time.Instant.parse("2026-12-18T00:00:00Z").toEpochMilli();
        Candle f=series(tf,fri,1,1000,true,HistoricalDirectionTransfer.NATIVE).get(0);
        Candle s=series(tf,fri+2*tf.durationMs,1,1001,true,HistoricalDirectionTransfer.NATIVE).get(0);
        Candle m=series(tf,fri+3*tf.durationMs,1,1002,true,HistoricalDirectionTransfer.NATIVE).get(0);
        assertTrue(HistoricalDirectionTransfer.adjacent(f,s));
        assertFalse(HistoricalDirectionTransfer.adjacent(f,m));
        assertTrue(HistoricalDirectionTransfer.adjacent(s,m));
    }
    @Test public void dojiCountsAndPairedOnlyGateAreConservative(){
        HistoricalDirectionTransfer.Report r=new HistoricalDirectionTransfer.Report(CandleTimeframe.M5,100,100);
        HistoricalDirectionTransfer.Vote n=new HistoricalDirectionTransfer.Vote(12,28,0);
        HistoricalDirectionTransfer.Vote c=new HistoricalDirectionTransfer.Vote(48,0,0);
        HistoricalDirectionTransfer.Blend b=new HistoricalDirectionTransfer.Blend(n,c);
        assertEquals(1,b.direction);
        for(int i=0;i<40;i++)r.settle(n,c,b,1,-1);
        assertEquals(40,r.candidatePairedHits);assertEquals(40,r.candidateWins);
        assertEquals(40,r.pairedBlendHits);assertEquals(0,r.pairedNativeHits);assertEquals(40,r.blendWins);
        assertTrue(r.passesResearchGate());
        r.settle(n,c,b,0,0);
        assertEquals(1,r.pairedPersistenceHits);
        assertTrue(r.render().contains("tetap SHADOW"));
    }
}
