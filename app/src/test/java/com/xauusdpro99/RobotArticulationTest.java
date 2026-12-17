package com.xauusdpro99;
import org.junit.Test;
import static org.junit.Assert.*;
public class RobotArticulationTest {
 @Test public void mouthClosesWithoutCurrentSpeechRange(){
  assertEquals(1f,RobotAssistantView.mouthOpening(false,"a",0,3.5f),0f);
  assertEquals(1f,RobotAssistantView.mouthOpening(true,"",0,3.5f),0f);
  assertEquals(4.5f,RobotAssistantView.mouthOpening(true,"a",30,3.5f),0f);
  assertEquals(1f,RobotAssistantView.mouthOpening(true,"a",95,3.5f),0f);
  assertEquals(1f,RobotAssistantView.mouthOpening(true,"kata",500,2f),0f);
 }
}
