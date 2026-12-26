package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.news.EconomicNewsEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import org.junit.Test;
import java.util.Collections;
import static org.junit.Assert.*;

public class MarketRegimeNewsReportTest {
    private static final long NOW=1_800_000_000_000L;
    @Test public void realCalendarIngestionAndClickAuditEntryPoint(){
        EconomicNewsEngine c=new EconomicNewsEngine();
        assertTrue(c.updateJson("[{\"Country\":\"USD\",\"Event\":\"CPI\",\"Impact\":\"HIGH\",\"Date\":\""+
                (NOW+60_000)+"\"}]", "https://example.test", NOW-1));
        assertEquals(NewsConfidenceContext.Risk.HIGH_CAUTION,MarketRegimeNewsReport.news(c,NOW).risk);
        String text=MarketRegimeNewsReport.render(Collections.emptyMap(),c,NOW,false);
        assertTrue(text.contains("RISIKO NEWS TINGGI"));
        assertTrue(text.contains("Harga tidak LIVE"));
        for(CandleTimeframe tf:CandleTimeframe.values())assertTrue(text.contains(tf.name()+": DATA BELUM CUKUP / STALE"));
        assertTrue(text.contains("Tidak mengubah prediksi"));
    }
    @Test public void calendarFetchedAfterAuditCutoffCannotAffectIt(){
        EconomicNewsEngine c=new EconomicNewsEngine();
        assertTrue(c.updateJson("[{\"Country\":\"USD\",\"Event\":\"CPI\",\"Impact\":\"HIGH\",\"Date\":\""+
                (NOW+60_000)+"\"}]", "https://example.test", NOW+1));
        assertEquals(NewsConfidenceContext.Risk.UNAVAILABLE,MarketRegimeNewsReport.news(c,NOW).risk);
    }
}
