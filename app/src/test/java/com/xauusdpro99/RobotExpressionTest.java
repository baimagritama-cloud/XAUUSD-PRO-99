package com.xauusdpro99;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.xauusdpro99.RobotAssistantView.Expression.*;
public class RobotExpressionTest {
 @Test public void distinguishesSpeechContext(){
  assertEquals(BULLISH,RobotAssistantView.expressionForSpeech("potensi bullish"));
  assertEquals(BEARISH,RobotAssistantView.expressionForSpeech("potensi bearish"));
  assertEquals(SIDEWAYS,RobotAssistantView.expressionForSpeech("market sideways"));
  assertEquals(CAUTION,RobotAssistantView.expressionForSpeech("bearish melemah"));
  assertEquals(CAUTION,RobotAssistantView.expressionForSpeech("CHOCH bullish"));
  assertEquals(NEWS,RobotAssistantView.expressionForSpeech("berita ekonomi bullish"));
  assertEquals(NEUTRAL,RobotAssistantView.expressionForSpeech(null));
  assertEquals(0xFFFFD740,RobotAssistantView.accentForSpeech("perubahan struktur bullish"));
 }
}
