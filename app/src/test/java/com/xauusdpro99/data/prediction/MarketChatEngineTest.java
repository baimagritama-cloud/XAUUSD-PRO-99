package com.xauusdpro99.data.prediction;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class MarketChatEngineTest {
    static final long NOW=1_800_000_000_000L, STEP=60_000L;
    private static MarketChatEngine.Quote quote(long age,boolean live){
        return new MarketChatEngine.Quote(NOW,NOW-age,NOW,3500.0,3500.14,3500.07,.14,"BiQuote",live);
    }
    @Test public void parsesAllFramesAndFollowupsWithoutSubstringAmbiguity(){
        assertEquals(Arrays.asList(CandleTimeframe.M15,CandleTimeframe.H4),MarketChatEngine.parse("arah m15 dan H 4",CandleTimeframe.M1).frames);
        assertEquals(Collections.singletonList(CandleTimeframe.H1),MarketChatEngine.parse("kapan breakout",CandleTimeframe.H1).frames);
        assertEquals(12,MarketChatEngine.parse("semua timeframe",null).frames.size());
        assertEquals(Arrays.asList(CandleTimeframe.M3,CandleTimeframe.M5,CandleTimeframe.M15),MarketChatEngine.parse("M3 sampai M15",null).frames);
        assertEquals(Collections.singletonList(CandleTimeframe.M5),MarketChatEngine.parse("analisis 5 menit",null).frames);
        assertTrue(MarketChatEngine.parse("D1 per jam",null).hourly);
        assertEquals("M99",MarketChatEngine.parse("M99",null).unsupported);
        assertFalse(MarketChatEngine.parse("halo robot",null).understood);
    }
    @Test public void preservesExplicitFramesAndTreatsTimeQualifiersAsDurations(){
        MarketChatEngine.Question a=MarketChatEngine.parse("Apakah M15 breakout hari ini?",CandleTimeframe.H1);
        assertEquals(Collections.singletonList(CandleTimeframe.M15),a.frames);
        assertFalse(a.hourly);
        String response=MarketChatEngine.answer(a,quote(0,true),Collections.emptyList(),null,NOW);
        assertTrue(response.contains("━━ M15 ━━"));
        assertFalse(response.contains("━━ D1 ━━"));
        assertFalse(response.contains("PREDIKSI D1 PER JAM"));
        assertEquals(Collections.singletonList(CandleTimeframe.M15),MarketChatEngine.parse("Harga M15 bisa naik ke mana dalam 1 jam?",null).frames);
        assertEquals(Collections.singletonList(CandleTimeframe.M5),MarketChatEngine.parse("harga ke mana 1 jam lagi?",CandleTimeframe.M5).frames);
        assertEquals(Arrays.asList(CandleTimeframe.M1,CandleTimeframe.M2,CandleTimeframe.M3,CandleTimeframe.M5,CandleTimeframe.M15,CandleTimeframe.H4),MarketChatEngine.parse("Bandingkan M1-M15 dan H4",null).frames);
        assertEquals(Arrays.asList(CandleTimeframe.H4,CandleTimeframe.M1,CandleTimeframe.M2,CandleTimeframe.M3,CandleTimeframe.M5,CandleTimeframe.M15,CandleTimeframe.H8,CandleTimeframe.H12),MarketChatEngine.parse("H4, M1-M15 dan H8-H12",null).frames);
        assertEquals(Arrays.asList(CandleTimeframe.M15,CandleTimeframe.H1),MarketChatEngine.parse("M15 dan timeframe 1 jam",null).frames);
        assertFalse(MarketChatEngine.parse("M15 setiap jam",null).hourly);
        MarketChatEngine.Question d=MarketChatEngine.parse("Prediksi D1 per jam",CandleTimeframe.M15);
        assertEquals(Collections.singletonList(CandleTimeframe.D1),d.frames);
        assertTrue(d.hourly);
        assertTrue(MarketChatEngine.parse("prediksi harian tiap jam",null).hourly);
        assertEquals(Collections.singletonList(CandleTimeframe.M15),MarketChatEngine.parse("semua zona M15",null).frames);
        assertEquals("M99",MarketChatEngine.parse("M1-M99 dan H4",null).unsupported);
    }
    @Test public void freshnessUsesSourceAndReceiptNotOnlyProviderLiveLabel(){
        assertTrue(quote(0,true).fresh(NOW));
        assertFalse(quote(15_001,true).fresh(NOW));
        assertFalse(quote(1,false).fresh(NOW));
        assertFalse(quote(1,true).fresh(NOW+15_001));
        assertFalse(new MarketChatEngine.Quote(NOW,NOW,NOW,3500.1,3500,3500.05,.1,"x",true).fresh(NOW));
        assertTrue(MarketChatEngine.answer(MarketChatEngine.parse("M15",null),quote(16_000,true),Collections.emptyList(),null,NOW).startsWith("DATA LIVE BELUM VALID"));
    }
    private static MarketChatEngine.Frame frame(CandleTimeframe tf,List<MarketChatEngine.Level> levels,MarketChatEngine.Prediction f){
        return new MarketChatEngine.Frame(tf,"LIVE • 300/300","POTENSI BULLISH","RSI14 55","BREAKOUT CLOSE TERKONFIRMASI pada close historis","",NOW-15_000,NOW+tf.durationMs-15_000,levels,
                Arrays.asList(new MarketChatEngine.Zone(3501,3502,true,"FRESH"),new MarketChatEngine.Zone(3498,3499,false,"TESTED")),Collections.emptyList(),f);
    }
    @Test public void conditionalTargetMustBeStrictlyBeyondCloseTrigger(){
        List<MarketChatEngine.Level> l=Arrays.asList(new MarketChatEngine.Level(3502,"R",true,false),
                new MarketChatEngine.Level(3504,"R2",true,false),new MarketChatEngine.Level(3502,"duplicate",true,false),
                new MarketChatEngine.Level(3498,"S",false,true),new MarketChatEngine.Level(3496,"S2",false,true));
        MarketChatEngine.Prediction p=new MarketChatEngine.Prediction("BULLISH","model","Prob. 61% (n=50)","bukti","chart",3504,3500,3499,NOW-2000,NOW+10_000,true);
        String answer=MarketChatEngine.answer(MarketChatEngine.parse("Analisis M15",null),quote(0,true),Collections.singletonList(frame(CandleTimeframe.M15,l,p)),null,NOW);
        assertTrue(answer,answer.contains("close di atas 3502.00 (R), target teknis berikutnya 3504.00"));
        assertTrue(answer,answer.contains("close di bawah 3498.00 (S), target teknis berikutnya 3496.00"));
        assertTrue(answer.contains("SUDAH TERSENTUH"));assertTrue(answer.contains("Prob. 61% (n=50)"));
        assertTrue(answer.contains("Evaluasi close candle berikut:"));assertTrue(answer.contains("bukan jam breakout pasti"));
        assertTrue(answer.contains("Invalidasi skenario:"));assertTrue(answer.contains("Waktu breakout:"));
    }
    @Test public void refusesMissingAndExpiredTargetsInsteadOfInventing(){
        MarketChatEngine.Prediction p=new MarketChatEngine.Prediction("BEARISH","model","Prob. 80%","old","chart",3400,3500,Double.NaN,NOW-10_000,NOW,false);
        String answer=MarketChatEngine.answer(MarketChatEngine.parse("M5",null),quote(0,true),
                Collections.singletonList(frame(CandleTimeframe.M5,Collections.singletonList(new MarketChatEngine.Level(3501,"only",true,false)),p)),null,NOW);
        assertTrue(answer.contains("target teknis berikutnya belum tersedia"));
        assertTrue(answer.contains("Prob. —"));assertFalse(answer.contains("3400"));assertFalse(answer.contains("80%"));assertFalse(answer.contains("NaN"));
    }
    private static List<MarketChatEngine.Bar> bars(boolean gap){
        List<MarketChatEngine.Bar> out=new ArrayList<>();
        for(int j=0;j<300;j++){
            double c=3500+(j%2)*.01;
            long start=NOW-(300L-j)*STEP+(gap&&j>=150?STEP:0);
            out.add(new MarketChatEngine.Bar(start,c,c+2,c-2,c));
        }
        return out;
    }
    @Test public void timingDistinguishesWickTouchFromCloseBreakout(){
        MarketChatEngine.Timing touch=MarketChatEngine.timing(bars(false),STEP,.5,true,false,NOW);
        MarketChatEngine.Timing close=MarketChatEngine.timing(bars(false),STEP,.5,true,true,NOW);
        assertTrue(touch.sufficient());assertEquals(1,touch.q25);assertEquals(1,touch.q75);
        assertEquals(touch.n,close.n);assertEquals(0,close.hits);assertFalse(close.sufficient());
        assertEquals(0,MarketChatEngine.timing(bars(true),STEP,.5,true,false,NOW).n); // current prefix includes future bar
    }
    @Test public void chatOnlyEstimateCannotClaimPersistedTouch(){
        MarketChatEngine.Prediction p=new MarketChatEngine.Prediction("BULLISH","CAL_CHAT","Prob. 60%","u ji","khusus chat",3503,3500,Double.NaN,NOW,NOW+60_000,false,false);
        String a=MarketChatEngine.answer(MarketChatEngine.parse("M3",null),quote(0,true),Collections.singletonList(frame(CandleTimeframe.M3,Collections.emptyList(),p)),null,NOW);
        assertTrue(a.contains("target bersyarat (khusus chat)"));assertFalse(a.contains("BELUM TERSENTUH"));
    }
    @Test public void hourlyUsesProvidedPlanAndNeverBackfills(){
        String a=MarketChatEngine.answer(MarketChatEngine.parse("D1 per jam",null),quote(0,true),Collections.emptyList(),"H1 belum cukup",NOW);
        assertTrue(a.contains("PREDIKSI D1 PER JAM"));assertTrue(a.contains("H1 belum cukup"));
    }
    @Test public void explicitM5HorizonNeverUsesAnotherRow(){
        Map<Integer,MarketChatEngine.Prediction> rows=new LinkedHashMap<>();
        long close=NOW-60_000L;
        for(int minutes:new int[]{10,15,30}){
            rows.put(minutes,new MarketChatEngine.Prediction(minutes==15?"POTENSI BEARISH":"POTENSI BULLISH",
                "M5_HORIZON_ANALOG_V1","Prob. "+minutes+"% (analog n=25)","pullback close awal 2/10",
                "M5 "+minutes+" menit",3500+minutes,3500,Double.NaN,close+1000,close+minutes*60_000L,false));
        }
        MarketChatEngine.Frame frame=new MarketChatEngine.Frame(CandleTimeframe.M5,"LIVE","MIXED","","","",
            close,close+300_000L,List.of(),List.of(),List.of(),MarketChatEngine.Prediction.m5Horizons(rows));
        for(int minutes:new int[]{10,15,30}){
            MarketChatEngine.Question q=MarketChatEngine.parse("Target M5 dalam "+minutes+" menit?",null);
            assertEquals(Integer.valueOf(minutes),q.m5HorizonMinutes);
            String answer=MarketChatEngine.answer(q,quote(0,true),List.of(frame),null,NOW);
            assertTrue(answer.contains("Prediksi M5 "+minutes+" menit:"));
            assertTrue(answer.contains(MarketChatEngine.time(close+minutes*60_000L)));
            for(int other:new int[]{10,15,30})if(other!=minutes)assertFalse(answer.contains("Prediksi M5 "+other+" menit:"));
        }
        String generic=MarketChatEngine.answer(MarketChatEngine.parse("analisis M5",null),quote(0,true),List.of(frame),null,NOW);
        for(int minutes:new int[]{10,15,30})assertTrue(generic.contains("Prediksi M5 "+minutes+" menit:"));
        assertTrue(generic.contains("bukan dari jam chat"));
        assertFalse(generic.contains("Evaluasi close candle berikut:"));
        assertTrue(MarketChatEngine.answer(MarketChatEngine.parse("M5 dalam 20 menit",null),quote(0,true),List.of(frame),null,NOW).startsWith("Horizon M5 20 menit belum tersedia"));
        assertTrue(MarketChatEngine.answer(MarketChatEngine.parse("M5 dalam 100 menit",null),quote(0,true),List.of(frame),null,NOW).startsWith("Horizon M5 100 menit belum tersedia"));
        assertEquals(Integer.valueOf(15),MarketChatEngine.parse("harga ke mana 15 menit lagi?",CandleTimeframe.M5).m5HorizonMinutes);
        assertNull(MarketChatEngine.parse("analisis 5 menit",null).m5HorizonMinutes);
        assertNull(MarketChatEngine.parse("M15 dalam 10 menit",null).m5HorizonMinutes);
    }
}

