package com.xauusdpro99.data.prediction;
import com.xauusdpro99.data.candle.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class EarlyBreakoutSetupTest {
    private static final long STEP=300_000L,BASE=1797552000000L;
    private static final double[] H={104,105,106,105,104,108,109,108,104,106,107,106,104,105.4,104,103.4,104.1,103,101.6,101.6,102,101.8,102.1,102.8};
    private static final double[] L={98,99,99,98,97,99,100,99,98,99,99,98,96,98,98,97,98,98,99.5,99.8,99.9,99.6,100.2,100.8};
    private static final double[] LAST={100.1,100.9,100.5,101.4,101.8,102.6};
    private static final long NOW=BASE+H.length*STEP+1000;
    private static Candle bar(int i,double o,double h,double l,double c,long receipt,String source){
        return new Candle("XAUUSD",CandleTimeframe.M5,BASE+i*STEP,o,h,l,c,0,1,false,source,receipt);
    }
    static List<Candle> fixture(boolean inverse){
        List<Candle> b=new ArrayList<>();
        for(int i=0;i<H.length;i++){
            double h=H[i],l=L[i],o=(h+l)/2,c=i>=18?LAST[i-18]:o;
            b.add(inverse?bar(i,300-o,300-l,300-h,300-c,NOW,"BiQuote OHLC REST"):bar(i,o,h,l,c,NOW,"BiQuote OHLC REST"));
        }
        return b;
    }
    private static CandleEngine.Snapshot snapshot(List<Candle> bars,long now){
        CandleEngine e=new CandleEngine(CandleTimeframe.M5);e.replaceFromServer(bars,now,"BiQuote OHLC REST");return e.snapshot(now);
    }
    @Test public void contractionFindsEarlyBullishConfirmedLevelsBeforeBreakout(){
        List<Candle> bars=fixture(false);
        EarlyBreakoutSetup.Setup s=EarlyBreakoutSetup.live(snapshot(bars,NOW),NOW,102.6);
        assertNotNull(s);assertTrue(s.bullish);assertTrue(s.compression<=.8);assertTrue(s.position>=.75);
        assertEquals(104.1,s.trigger,.0001);assertEquals(99.5,s.invalidation,.0001);
        assertEquals(Arrays.asList(106d,107d,109d),s.targets);
        assertTrue(s.summary(102.6).contains("jika CLOSE > 104.100"));
        assertTrue(s.summary(104.3).contains("tunggu close"));
        assertNull(EarlyBreakoutSetup.live(snapshot(bars,NOW),NOW,99));
    }
    @Test public void bearishIsSymmetricAndNoFutureSwingChangesFrozenTargets(){
        List<Candle> bars=fixture(true);
        EarlyBreakoutSetup.Setup s=EarlyBreakoutSetup.detect(bars,H.length-1,NOW);
        assertNotNull(s);assertFalse(s.bullish);assertEquals(195.9,s.trigger,.0001);
        assertEquals(200.5,s.invalidation,.0001);assertEquals(Arrays.asList(194d,193d,191d),s.targets);
        for(int i=0;i<6;i++)bars.add(bar(H.length+i,195,196,190,192,NOW+6*STEP,"BiQuote OHLC REST"));
        EarlyBreakoutSetup.Setup old=EarlyBreakoutSetup.detect(bars,H.length-1,NOW+6*STEP);
        assertEquals(s.trigger,old.trigger,0);assertEquals(s.targets,old.targets);
    }
    @Test public void rejectsGapCandidateOrStalePriceValidation(){
        List<Candle> b=fixture(false);
        b.remove(b.size()-3);
        assertNull(EarlyBreakoutSetup.detect(b,b.size()-1,NOW));
        b=fixture(false);Candle last=b.get(b.size()-1);
        b.set(b.size()-1,bar(H.length-1,last.open,last.high,last.low,last.close,NOW,"EVTrade candidate"));
        assertNull(EarlyBreakoutSetup.detect(b,b.size()-1,NOW));
        assertNull(EarlyBreakoutSetup.live(snapshot(fixture(false),NOW),NOW+STEP,102.6));
    }
    @Test public void wickOnlyAndReturnInsideAreSeparateFromConfirmationAndTargetTouch(){
        List<Candle> b=fixture(false);
        EarlyBreakoutSetup.Setup s=EarlyBreakoutSetup.detect(b,b.size()-1,NOW);
        long receipt=NOW+6*STEP;
        double[][] path={{103,105,102,103},{104,107,103,104.2},{104.2,105,103,103.8},{103.8,104,102,103},{103,104,102,103},{103,104,102,103}};
        for(int k=0;k<path.length;k++){double[] x=path[k];b.add(bar(H.length+k,x[0],x[1],x[2],x[3],receipt,"BiQuote OHLC REST"));}
        EarlyBreakoutSetup.Audit a=new EarlyBreakoutSetup.Audit();
        EarlyBreakoutSetup.assess(a,s,b,H.length-1);
        assertEquals(1,a.n);assertEquals(1,a.confirmed);assertEquals(1,a.wickOnly);assertEquals(1,a.falseClose);
        assertEquals(1,a.holdEvaluable);assertEquals(1,a.t1Eligible);
        assertEquals("Intrabar high of confirm candle before its close does not count",0,a.t1Reached);
        assertTrue(a.summary().contains("Prob. —"));assertTrue(a.timing().contains("belum cukup sampel"));
    }
    @Test public void noBreakoutAndOppositeCloseAreSeparate(){
        List<Candle> base=fixture(false);
        EarlyBreakoutSetup.Setup s=EarlyBreakoutSetup.detect(base,base.size()-1,NOW);
        for(int k=0;k<6;k++)base.add(bar(H.length+k,102,104,101,102,NOW+6*STEP,"BiQuote OHLC REST"));
        EarlyBreakoutSetup.Audit a=new EarlyBreakoutSetup.Audit();
        EarlyBreakoutSetup.assess(a,s,base,H.length-1);assertEquals(1,a.noClose);assertEquals(0,a.confirmed);
        base.set(H.length,bar(H.length,102,103,98,99,NOW+6*STEP,"BiQuote OHLC REST"));
        EarlyBreakoutSetup.assess(a,s,base,H.length-1);assertEquals(1,a.opposite);assertEquals(2,a.n);
    }
}
