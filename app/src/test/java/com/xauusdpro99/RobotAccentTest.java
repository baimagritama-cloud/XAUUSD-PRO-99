package com.xauusdpro99;
import org.junit.Test;
import static org.junit.Assert.*;
public class RobotAccentTest {
 @Test public void ambiguousSpeechDoesNotShowFalseDirection(){
  assertEquals(0xFFFFD740,RobotAssistantView.accentForSpeech("bearish melemah, potensi bullish"));
  assertEquals(0xFF00FF88,RobotAssistantView.accentForSpeech("Potensi bullish"));
  assertEquals(0xFFFF5268,RobotAssistantView.accentForSpeech("Sinyal sell"));
  assertEquals(0xFFFFD740,RobotAssistantView.accentForSpeech("Berita ekonomi bullish"));
  assertEquals(0xFFFFD740,RobotAssistantView.accentForSpeech(null));
 }
}
