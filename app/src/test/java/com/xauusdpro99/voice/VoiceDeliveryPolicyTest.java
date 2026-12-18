package com.xauusdpro99.voice;
import org.junit.Test;
import static org.junit.Assert.*;
public class VoiceDeliveryPolicyTest{
 @Test public void fallbackOnlyWhenAudioEnabledAndPrimaryUnavailable(){
  assertTrue(VoiceDeliveryPolicy.popupFallback(true,false,false));
  assertTrue(VoiceDeliveryPolicy.popupFallback(true,true,true));
  assertFalse(VoiceDeliveryPolicy.popupFallback(true,true,false));
  assertFalse(VoiceDeliveryPolicy.popupFallback(false,false,true));
  assertFalse(VoiceDeliveryPolicy.popupFallback(false,true,true));
 }
 @Test public void callbackWatchdogBoundedByLength(){
  assertEquals(30000L,VoiceDeliveryPolicy.completionTimeoutMs(0));
  assertEquals(95000L,VoiceDeliveryPolicy.completionTimeoutMs(500));
  assertEquals(180000L,VoiceDeliveryPolicy.completionTimeoutMs(Integer.MAX_VALUE));
 }
}
