package com.xauusdpro99.data.candle;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class M1MinuteForecastTest {
    private static final long M=60_000L, OPEN=1_800_000L;
    private static final String MIXED="belum terkonfirmasi";

    private static CandleEngine.Snapshot snapshot(long open,boolean falling){
        CandleTimeframe tf=CandleTimeframe.M1;
        List<Candle> bars=new ArrayList<>();
        for(int i=0;i<8;i++){
            long t=open-(8-i)*M;
            double o=i<7?100:(falling?99.65:100.35);
            double c=i<6?100:i==6?(falling?99.65:100.35):(falling?99.18:100.82);
            double pad=i<6?.5:.08;
            bars.add(new Candle("XAUUSD",tf,t,o,Math.max(o,c)+pad,Math.min(o,c)-pad,c,
                    0,0,false,"fixture",t+M));
        }
        return new CandleEngine.Snapshot(tf,bars,null,CandleEngine.DataKind.NATIVE,CandleEngine.SourceStatus.LIVE,
                "fixture",open,open-M,0,0);
    }

    @Test public void reforecastsAtMinuteRolloverAndDoesNotReusePreviousClose(){
        M1MinuteForecast f=new M1MinuteForecast();
        assertEquals("bearish",f.label(snapshot(OPEN,true),OPEN+2000,OPEN+1900,99.18));
        long next=OPEN+M;
        assertEquals(MIXED,f.label(snapshot(OPEN,true),next,next-100,99.15));
        assertEquals(MIXED,f.label(snapshot(OPEN,true),next+2000,next+1900,100.82));
        assertEquals("bullish",f.label(snapshot(next,false),next+5000,next+4900,100.82));
    }

    @Test public void oneCallPerMinuteEvenIfPriceReversesAndNoStaleDisplay(){
        M1MinuteForecast f=new M1MinuteForecast();
        CandleEngine.Snapshot s=snapshot(OPEN,true);
        assertEquals("bearish",f.label(s,OPEN+2000,OPEN+1900,99.18));
        assertEquals("bearish",f.label(s,OPEN+8000,OPEN+7900,101));
        assertEquals(MIXED,f.label(s,OPEN+30000,OPEN+2000,101));
        assertEquals(MIXED,f.label(s,OPEN+34000,null,101));
        assertEquals("bearish",f.label(s,OPEN+50000,OPEN+49900,101));
    }

    @Test public void mixedWhenNoEvidenceOrNoTimelyOpeningData(){
        M1MinuteForecast f=new M1MinuteForecast();
        CandleEngine.Snapshot s=snapshot(OPEN,true);
        assertEquals(MIXED,f.label(s,OPEN+5000,OPEN+6000,99.18));
        assertEquals(MIXED,f.label(s,OPEN+8000,OPEN+7900,101));
        assertEquals(MIXED,f.label(s,OPEN+26000,OPEN+25900,99.18));
    }
}
