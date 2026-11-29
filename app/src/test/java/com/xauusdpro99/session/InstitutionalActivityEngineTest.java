package com.xauusdpro99.session;
import com.xauusdpro99.data.candle.*;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class InstitutionalActivityEngineTest {
    private static final long START=1800000000000L;
    private static final long STEP=300000L;
    private static final long NOW=START+21*STEP;
    private CandleEngine.Snapshot snapshot(int direction, boolean gap){
        List<Candle> bars=new ArrayList<>();
        for(int i=0;i<21;i++){
            if(gap&&i==10)continue;
            double o=2000,h=2001,l=1999,c=2000;
            if(i==20&&direction>0){h=2006;l=1999;c=2006;}
            if(i==20&&direction<0){h=2001;l=1994;c=1994;}
            bars.add(new Candle("XAUUSD",CandleTimeframe.M5,START+i*STEP,o,h,l,c,0,0,false,"BiQuote OHLC REST",NOW));
        }
        CandleEngine engine=new CandleEngine(CandleTimeframe.M5);
        engine.replaceFromServer(bars,NOW,"BiQuote OHLC REST");
        return engine.snapshot(NOW);
    }
    @Test public void detectsBothDirectionsAndNormal(){
        InstitutionalActivityEngine e=new InstitutionalActivityEngine();
        assertEquals(InstitutionalActivityEngine.State.BULLISH_DISPLACEMENT,e.evaluate(snapshot(1,false),true,NOW));
        assertEquals(InstitutionalActivityEngine.State.BEARISH_DISPLACEMENT,e.evaluate(snapshot(-1,false),true,NOW));
        assertEquals(InstitutionalActivityEngine.State.NORMAL,e.evaluate(snapshot(0,false),true,NOW));
    }
    @Test public void rejectsUnavailableInputs(){
        InstitutionalActivityEngine e=new InstitutionalActivityEngine();
        assertEquals(InstitutionalActivityEngine.State.UNAVAILABLE,e.evaluate(snapshot(1,false),false,NOW));
        assertEquals(InstitutionalActivityEngine.State.UNAVAILABLE,e.evaluate(snapshot(1,true),true,NOW));
        assertEquals(InstitutionalActivityEngine.State.UNAVAILABLE,e.evaluate(snapshot(1,false),true,NOW+120001));
        assertEquals(InstitutionalActivityEngine.State.UNAVAILABLE,e.evaluate(null,true,NOW));
    }
}
