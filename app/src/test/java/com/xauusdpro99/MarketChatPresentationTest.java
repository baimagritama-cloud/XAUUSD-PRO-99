package com.xauusdpro99;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class MarketChatPresentationTest {
    @Test public void groupsAndPreservesSourceText(){
        String report="XAUUSD • SNAPSHOT 30 Des\nMid 3565.43\nSumber BiQuote\n\n━━ M1 ━━\nLIVE • 300/300 candle\nClose terakhir: 13:01 | Tren: BUKTI ARAH BELUM CUKUP\nOHLC terakhir O 1 H 2 L 1 C 2\nStruktur: BULLISH\nRSI14 47 • ADX14 24\nEMA10/20/50/100/200: 1 / 2\nIchimoku Tenkan/Kijun: 1 / 2\nATR14 1.8 • Volatilitas SEDANG\nSupport terdekat 3564\nSupply terdekat: 3565–3567\nDemand terdekat: 3561–3563\nPrediksi M1: bearish → 3564.22 • BELUM TERSENTUH | Prob. 26%\nAcuan 3564.323; diterbitkan 13:01\nModel: M1_RULE_V2\nNAIK: jika candle M1 close di atas 3565.64\nWaktu breakout: referensi historis 1–2 candle\nWaktu sentuhan target: referensi historis\nInvalidasi skenario: close di bawah 3565.64\nTURUN: jika close di bawah 3564\nEstimasi berdasarkan bukti.";
        List<MarketChatPresentation.Paragraph> p=MarketChatPresentation.paragraphs(report);
        ArrayList<String> actual=new ArrayList<>();
        Set<Integer> colors=new HashSet<>();
        for(MarketChatPresentation.Paragraph a:p){
            actual.addAll(Arrays.asList(a.text.toString().split("\\n")));
            colors.add(a.color);
        }
        ArrayList<String> expected=new ArrayList<>();
        for(String line:report.split("\\n"))if(!line.trim().isEmpty())expected.add(line);
        assertEquals(expected,actual);
        assertTrue(colors.size()>=9);
        assertTrue(p.stream().anyMatch(x->x.title.equals("INDIKATOR TEKNIKAL")&&x.text.toString().contains("ATR14")));
        assertTrue(p.stream().anyMatch(x->x.tone==MarketChatPresentation.Tone.BEAR&&x.text.toString().contains("Model: M1_RULE_V2")));
        assertTrue(p.stream().anyMatch(x->x.tone==MarketChatPresentation.Tone.RISE));
        assertTrue(p.stream().anyMatch(x->x.tone==MarketChatPresentation.Tone.FALL));
    }
    @Test public void hourlyRowsHaveDistinctColorsAndKeepExplanation(){
        List<MarketChatPresentation.Paragraph> p=MarketChatPresentation.paragraphs("PREDIKSI D1 PER JAM\nJam aktif: 13:00\n13:00–14:00 WIB • BULLISH\nRentang close P10–P90: 1 – 2\n14:00–15:00 WIB • BEARISH");
        assertEquals(3,p.size());
        assertNotEquals(p.get(1).color,p.get(2).color);
        assertTrue(p.get(1).text.toString().contains("Rentang close P10–P90"));
    }
    @Test public void withheldAndUnsupportedRemainExact(){
        String a="DATA LIVE BELUM VALID. Harga BiQuote belum segar.";
        assertEquals(a,MarketChatPresentation.paragraphs(a).get(0).text.toString());
        assertEquals(MarketChatPresentation.Tone.NOTICE,MarketChatPresentation.paragraphs(a).get(0).tone);
        String b="Timeframe M99 tidak tersedia.";
        assertEquals(b,MarketChatPresentation.paragraphs(b).get(0).text.toString());
    }
}
