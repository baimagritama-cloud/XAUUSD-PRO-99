package com.xauusdpro99.voice;
import org.junit.Test;
import static org.junit.Assert.*;
public class IndonesianAlertSpeechTest {
 @Test public void technicalWords(){
  assertEquals("failed failed rites rijeksien m15 bullish engulfing",IndonesianAlertSpeech.normalize("FILED FAILED RETEST REJECTION M15 Bullish Engulfing"));
  assertEquals("taimfrem m15 ema dua puluh cross ke atas ema lima puluh",IndonesianAlertSpeech.normalize("TIMEFRAME M15 EMA20 cross ke atas EMA 50"));
  assertEquals("suplai demand bullish bearish support resistance sideways breakout rites",IndonesianAlertSpeech.normalize("SUPPLY DEMAND BULLISH BEARISH SUPPORT RESISTANCE SIDEWAYS BREAKOUT RETEST"));
  assertEquals("Peringatan untuk taimfrem M3. ",IndonesianAlertSpeech.prefix("M3"));
  assertEquals("harga 3650.20; ema200",IndonesianAlertSpeech.normalize("Harga 3650.20; EMA200"));
 }
}
