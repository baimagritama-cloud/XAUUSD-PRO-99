package com.xauusdpro99.voice;
import org.junit.Test;
import static org.junit.Assert.*;
public class DirectionalVoiceGroupTest {
 @Test public void targetsAreDirectionalAndMissingIsNotInvented(){
  assertEquals(2658,DirectionalVoiceGroup.target("Target berikutnya: 2658.00. Invalidasi: x"),0);
  assertTrue(Double.isNaN(DirectionalVoiceGroup.target("Target berikutnya: belum terkonfirmasi")));
  assertEquals(2658,DirectionalVoiceGroup.nearest(2660,2658,2650,true),0);
  assertEquals(2642,DirectionalVoiceGroup.nearest(2640,2642,2650,false),0);
  assertTrue(Double.isNaN(DirectionalVoiceGroup.nearest(Double.NaN,2642,2650,true)));
  assertTrue(DirectionalVoiceGroup.message(new java.util.LinkedHashSet<>(java.util.Arrays.asList("M5","M1","M2","M3")),true,2650,2658).contains("M1, M2, M3 dan M5"));
 }
 @Test public void onlyExplicitConfirmedDirectionTypesAcrossFrames(){
  for(String tf:new String[]{"M1","M2","M3","M5","M15","M30","H1","H4","H8","H12","D1","W1"}){
   assertEquals("BULLISH",DirectionalVoiceGroup.key("TREND_BULLISH_CONTINUATION",tf,"CONFIRMED"));
   assertEquals("BULLISH",DirectionalVoiceGroup.key("EMA_BULLISH_CROSSOVER",tf,"CONFIRMED"));
   assertEquals("BULLISH",DirectionalVoiceGroup.key("BULLISH_REVERSAL_CONFIRMED",tf,"CONFIRMED"));
   assertEquals("BEARISH",DirectionalVoiceGroup.key("EMA_BEARISH_CROSSOVER",tf,"CONFIRMED"));
   assertEquals("BEARISH",DirectionalVoiceGroup.key("BEARISH_REVERSAL_CONFIRMED",tf,"CONFIRMED"));
   assertNotEquals(DirectionalVoiceGroup.key("TREND_BULLISH_CONTINUATION",tf,"CONFIRMED"),DirectionalVoiceGroup.key("TREND_BEARISH_CONTINUATION",tf,"CONFIRMED"));
   assertNull(DirectionalVoiceGroup.key("BUY_CONFIRMED",tf,"CONFIRMED"));
   assertNull(DirectionalVoiceGroup.key("NEWS_ALERT",tf,"CONFIRMED"));
   assertNull(DirectionalVoiceGroup.key("EMA_BULLISH_CROSSOVER",tf,"ACTIVE"));
  }
 }
}
