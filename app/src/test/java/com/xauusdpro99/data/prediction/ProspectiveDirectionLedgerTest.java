package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.prediction.ProspectiveDirectionEvidence.*;

public class ProspectiveDirectionLedgerTest {
    static final long M5=300_000L,ORIGIN=1_735_689_600_000L;
    static Candle bar(CandleTimeframe tf,long open,double price,String source,long receipt){
        return new Candle("XAUUSD",tf,open,price,price+1.2,price-.2,price+1,1,1,false,source,receipt);
    }
    static List<Candle> trend(){
        ArrayList<Candle> out=new ArrayList<>();
        for(int j=0;j<40;j++){long at=ORIGIN-(40-j)*M5;out.add(bar(CandleTimeframe.M5,at,3000+j,"BiQuote OHLC REST",at+M5+100));}
        return out;
    }
    @Test public void frozenNextUsesOnlyObservedClosedPrefixAndNoFutureReceipt(){
        List<Candle> b=trend();long issue=ORIGIN+500;
        RegimeAdaptiveDirectionAudit.FrozenNext f=RegimeAdaptiveDirectionAudit.forecastNext(CandleTimeframe.M5,b,ORIGIN,issue);
        assertEquals(1,f.direction);
        assertFalse(f.regime==MarketRegimeEngine.Regime.UNAVAILABLE);
        assertTrue(Double.isNaN(f.probability)); // no pre-issue training receipt proof
        List<Candle> later=new ArrayList<>(b);
        later.set(later.size()-1,bar(CandleTimeframe.M5,ORIGIN-M5,3050,"BiQuote OHLC REST",issue+1));
        assertEquals(0,RegimeAdaptiveDirectionAudit.forecastNext(CandleTimeframe.M5,later,ORIGIN,issue).direction);
        assertTrue(ProspectiveDirectionLedger.prefix(later,CandleTimeframe.M5,ORIGIN,issue).isEmpty());
        b.remove(b.size()-3);
        assertEquals(0,RegimeAdaptiveDirectionAudit.forecastNext(CandleTimeframe.M5,b,ORIGIN,issue).direction);
    }
    @Test public void provenanceAndTimingRejectCandidateWeeklyAndLate(){
        long issued=ORIGIN+500;
        assertEquals(NATIVE,ProspectiveDirectionLedger.source(CandleTimeframe.M30));
        assertEquals(AGG_M1,ProspectiveDirectionLedger.source(CandleTimeframe.M2));
        assertEquals(AGG_H4,ProspectiveDirectionLedger.source(CandleTimeframe.H12));
        assertNull(ProspectiveDirectionLedger.source(CandleTimeframe.W1));
        Candle restored=bar(CandleTimeframe.M5,ORIGIN-M5,3000,"BiQuote OHLC SQLite",issued);
        assertTrue(ProspectiveDirectionLedger.validBar(restored,CandleTimeframe.M5,issued,false));
        assertFalse(ProspectiveDirectionLedger.validBar(restored,CandleTimeframe.M5,issued,true));
        assertFalse(ProspectiveDirectionLedger.validBar(bar(CandleTimeframe.M5,ORIGIN-M5,3000,"EVTRADE BID",issued),CandleTimeframe.M5,issued,false));
        assertTrue(ProspectiveDirectionLedger.openingWindow(ORIGIN,ORIGIN+30_000,ORIGIN+M5));
        assertFalse(ProspectiveDirectionLedger.openingWindow(ORIGIN,ORIGIN+30_001,ORIGIN+M5));
        assertFalse(ProspectiveDirectionLedger.openingWindow(ORIGIN,ORIGIN-1,ORIGIN+M5));
        assertFalse(ProspectiveDirectionLedger.openingWindow(ORIGIN,ORIGIN+60_000,ORIGIN+60_000));
    }
}
