package com.xauusdpro99;
import org.junit.Test;
import static org.junit.Assert.*;
public class RobotFrameDelayTest {
 @Test public void activeAnimationUsesFastCadence(){
  assertEquals(33L,RobotAssistantView.frameDelay(true,0,false));
  assertEquals(33L,RobotAssistantView.frameDelay(false,.1f,false));
  assertEquals(33L,RobotAssistantView.frameDelay(false,0,true));
  assertEquals(250L,RobotAssistantView.frameDelay(false,0,false));
 }
}
