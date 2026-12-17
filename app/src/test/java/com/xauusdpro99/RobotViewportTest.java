package com.xauusdpro99;
import org.junit.Test;
import static org.junit.Assert.*;
public class RobotViewportTest {
 @Test public void preservesAspectRatioAcrossDisplaySizes(){
  int[][] sizes={{720,1280},{1080,1920},{1440,2560},{2160,3840},{1280,720},{1920,1080},{2560,1440},{3840,2160},{64,48},{120,48}};
  for(int[] size:sizes){
   float scale=RobotAssistantView.fitScale(size[0],size[1]);
   assertTrue(scale>0);
   assertTrue(64*scale<=size[0]+.01f);
   assertTrue(48*scale<=size[1]+.01f);
   assertTrue(Math.abs(64*scale-size[0])<.01f||Math.abs(48*scale-size[1])<.01f);
  }
  assertEquals(0f,RobotAssistantView.fitScale(0,48),0f);
  assertEquals(0f,RobotAssistantView.fitScale(64,-1),0f);
  assertEquals(0f,RobotAssistantView.fitScale(Float.NaN,48),0f);
 }
}
