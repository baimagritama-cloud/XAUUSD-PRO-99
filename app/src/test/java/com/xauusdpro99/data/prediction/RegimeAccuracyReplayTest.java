package com.xauusdpro99.data.prediction;
import com.xauusdpro99.data.candle.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class RegimeAccuracyReplayTest {
    @Test public void allTwelveAndTwentyFourScopesWhenDataMissing(){
        String result=RegimeAccuracyReplay.run(Collections.emptyMap(),1_800_000_000_000L);
        for(CandleTimeframe tf:CandleTimeframe.values())assertTrue(tf.name(),result.contains("=== "+tf+" ==="));
        assertTrue(result.contains(RegimeAdaptiveDirectionAudit.W1_WITHHELD));
        for(int h=0;h<24;h++)assertTrue("hour "+h,result.contains("+"+h+" jam"));
        assertTrue(result.contains("BUKAN rencana sesi D1"));
        assertFalse(result.contains("LOLOS GERBANG RETROSPEKTIF"));
    }
    @Test public void retrospectiveOriginCutoffAndCoverageAreExplicit(){
        long step=CandleTimeframe.M15.durationMs,start=1_800_000_000_000L;
        start-=start%step;
        List<Candle> rows=new ArrayList<>();
        long now=start+120*step+1;
        for(int i=0;i<120;i++){
            double o=100+i*.3;
            rows.add(new Candle("XAUUSD",CandleTimeframe.M15,start+i*step,o,o+.5,o-.2,o+.3,1,1,false,
                HistoricalDirectionTransfer.NATIVE,now));
        }
        Map<CandleTimeframe,List<Candle>> m=new EnumMap<>(CandleTimeframe.class);m.put(CandleTimeframe.M15,rows);
        String report=RegimeAccuracyReplay.run(m,now);
        assertTrue(report,report.contains("receipt terlambat="));
        assertTrue(report,report.contains("Kalibrasi | latih="));
        assertTrue(report,report.contains("Bukti meleset"));
        assertEquals(10,RegimeAccuracyReplay.prefix(rows,start+10*step).size());
    }
}
