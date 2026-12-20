package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.CandleTimeframe;
import org.junit.Test;
import static org.junit.Assert.*;

public class CandlePathCadenceTest {
    @Test public void verifiesSourceCandleAndStatusWindow(){
        long open=1_800_000L;
        for(CandleTimeframe frame:new CandleTimeframe[]{CandleTimeframe.M3,CandleTimeframe.M5,CandleTimeframe.M15}){
            long next=open+frame.durationMs;
            assertEquals(-1L,CandlePathCadence.statusOpen(frame,open,open+30_000));
            assertEquals(open,CandlePathCadence.statusOpen(frame,open+30_001,open+30_001));
            assertEquals(open,CandlePathCadence.statusOpen(frame,open+89_999,open+89_999));
            assertEquals(-1L,CandlePathCadence.statusOpen(frame,open+90_000,open+90_000));
            assertEquals(-1L,CandlePathCadence.statusOpen(frame,next-1,next+30_001));
            assertEquals(next,CandlePathCadence.statusOpen(frame,next+30_001,next+30_001));
        }
        assertEquals(-1L,CandlePathCadence.statusOpen(CandleTimeframe.M1,open+31_000,open+31_000));
        assertEquals(-1L,CandlePathCadence.statusOpen(CandleTimeframe.M5,open+31_001,open+31_000));
    }
}
