package com.xauusdpro99.data.prediction;
import org.junit.Test;
import com.xauusdpro99.data.candle.*;
import java.util.*;
import static org.junit.Assert.*;

public class AdaptiveDirectionPairTest {
    @Test public void comparesOnlyPairedDirectionsAndDoesNotCountAbstentionAsLoss(){
        AdaptiveDirectionPair.Stats s=new AdaptiveDirectionPair.Stats();
        s.add(1,0,1);s.add(0,-1,-1);s.add(1,-1,-1);s.add(-1,1,-1);s.add(1,1,0);
        assertEquals(5,s.settled);assertEquals(4,s.incCoverage);assertEquals(4,s.shadowCoverage);
        assertEquals(3,s.pairs);assertEquals(1,s.incHits);assertEquals(1,s.shadowHits);
        assertEquals(1,s.wins);assertEquals(1,s.losses);assertFalse(s.qualifies());
    }
    @Test public void noPromotionWithoutIndependentPairedEvidence(){
        AdaptiveDirectionPair.Stats[] prior=new AdaptiveDirectionPair.Stats[4];
        for(int i=0;i<4;i++)prior[i]=new AdaptiveDirectionPair.Stats();
        int[] pred={1,-1,1,0};
        for(int i=0;i<29;i++)prior[1].add(1,-1,-1);
        assertEquals(0,AdaptiveDirectionPair.choose(prior,pred));
        prior[1].add(1,-1,-1);
        assertEquals(1,AdaptiveDirectionPair.choose(prior,pred));
        assertEquals("UDUX",AdaptiveDirectionPair.encode(pred));assertEquals(-1,AdaptiveDirectionPair.at("UDUX",1));
        pred[1]=0;assertEquals(0,AdaptiveDirectionPair.choose(prior,pred));
    }
    @Test public void nativePrefixRejectsCandidateFutureAndOpenRows(){
        CandleTimeframe tf=CandleTimeframe.M5;long start=1797552000000L;
        start-=Math.floorMod(start,tf.durationMs);long cutoff=start+8*tf.durationMs;
        List<Candle> bars=new ArrayList<>();
        for(int i=0;i<8;i++){long t=start+i*tf.durationMs;double p=100+i;
            bars.add(new Candle("XAUUSD",tf,t,p,p+1.1,p-.1,p+1,1,1,false,"BiQuote OHLC REST",t+tf.durationMs));}
        CandleEngine engine=new CandleEngine(tf);engine.replaceFromServer(bars,cutoff,"BiQuote OHLC REST");
        assertEquals("UDUD",AdaptiveDirectionPair.encode(AdaptiveDirectionPair.predictions(engine.snapshot(cutoff),cutoff,cutoff)));
        assertEquals("XXXX",AdaptiveDirectionPair.encode(AdaptiveDirectionPair.predictions(engine.snapshot(cutoff),cutoff-tf.durationMs,cutoff)));
        Candle good=bars.get(7);
        Candle candidate=new Candle("XAUUSD",tf,good.openTimeMs,good.open,good.high,good.low,good.close,1,1,false,"candidate history",cutoff);
        assertFalse(AdaptiveDirectionPair.nativeBar(candidate,tf,cutoff));
        Candle future=new Candle("XAUUSD",tf,good.openTimeMs,good.open,good.high,good.low,good.close,1,1,false,"BiQuote OHLC REST",cutoff+1);
        assertFalse(AdaptiveDirectionPair.nativeBar(future,tf,cutoff));
        assertTrue(AdaptiveDirectionPair.nativeBar(good,tf,cutoff));
    }
}
