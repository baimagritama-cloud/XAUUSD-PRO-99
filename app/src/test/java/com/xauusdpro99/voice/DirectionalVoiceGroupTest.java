package com.xauusdpro99.voice;
import org.junit.Test;
import static org.junit.Assert.*;
public class DirectionalVoiceGroupTest {
 @Test public void onlyExplicitConfirmedDirectionTypesAcrossFrames(){
  for(String tf:new String[]{"M1","M2","M3","M5","M15","M30","H1","H4","H8","H12","D1","W1"}){
   assertEquals("TREND_BULLISH_CONTINUATION",DirectionalVoiceGroup.key("TREND_BULLISH_CONTINUATION",tf,"CONFIRMED"));
   assertNotEquals(DirectionalVoiceGroup.key("TREND_BULLISH_CONTINUATION",tf,"CONFIRMED"),DirectionalVoiceGroup.key("TREND_BEARISH_CONTINUATION",tf,"CONFIRMED"));
   assertNull(DirectionalVoiceGroup.key("BUY_CONFIRMED",tf,"CONFIRMED"));
   assertNull(DirectionalVoiceGroup.key("NEWS_ALERT",tf,"CONFIRMED"));
   assertNull(DirectionalVoiceGroup.key("EMA_BULLISH_CROSSOVER",tf,"ACTIVE"));
  }
 }
}
