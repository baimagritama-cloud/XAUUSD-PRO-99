package com.xauusdpro99.voice;
import org.junit.Test;
import static org.junit.Assert.*;
public class IndonesianAlertSpeechTest {
 @Test public void allTimeframes(){
  assertEquals("M satu, M dua, M tiga, M lima, M limabelas, M tigapuluh, H satu, H empat, H delapan, H duabelas, D satu, W satu",IndonesianAlertSpeech.normalize("M1, M2, M3, M5, M15, M30, H1, H4, H8, H12, D1, W1"));
  assertEquals("peringatan untuk taimfrem M limabelas. ",IndonesianAlertSpeech.normalize(IndonesianAlertSpeech.prefix("M15")));
  assertEquals("harga 3650.15; ema200; m150",IndonesianAlertSpeech.normalize("Harga 3650.15; EMA200; M150"));
 }
 @Test public void technicalWords(){
  assertEquals("failed failed rites rijeksien M limabelas bullish engulfing",IndonesianAlertSpeech.normalize("FILED FAILED RETEST REJECTION M15 Bullish Engulfing"));
  assertEquals("taimfrem M limabelas ema dua puluh cross ke atas ema lima puluh",IndonesianAlertSpeech.normalize("TIMEFRAME M15 EMA20 cross ke atas EMA 50"));
  assertEquals("suplai demand bullish bearish support resistance sideways breakout rites",IndonesianAlertSpeech.normalize("SUPPLY DEMAND BULLISH BEARISH SUPPORT RESISTANCE SIDEWAYS BREAKOUT RETEST"));
  assertEquals("Peringatan untuk taimfrem M3. ",IndonesianAlertSpeech.prefix("M3"));
  assertEquals("harga 3650.20; ema200",IndonesianAlertSpeech.normalize("Harga 3650.20; EMA200"));
 }
}
