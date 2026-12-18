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
 @Test public void playbackLeasePreventsConcurrentEngineSessions(){
  VoiceDeliveryPolicy.PlaybackLease lease=new VoiceDeliveryPolicy.PlaybackLease();
  Object activity=new Object(), service=new Object(), manual=new Object();
  assertTrue(lease.acquire(activity));
  assertTrue(lease.busyFor(service));
  assertFalse(lease.acquire(service));
  assertFalse(lease.acquire(manual));
  assertTrue(lease.acquire(activity));
  lease.release(activity);
  assertFalse(lease.acquire(manual));
  assertTrue(lease.acquire(service));
  assertFalse(lease.acquire(activity));
  lease.release(service);
  assertTrue(lease.acquire(manual));
  lease.release(manual);
  assertTrue(lease.acquire(activity));
 }
 @Test public void cancelledWaiterAndNonOwnerReleaseCannotBlockNextEngine(){
  VoiceDeliveryPolicy.PlaybackLease lease=new VoiceDeliveryPolicy.PlaybackLease();
  Object first=new Object(), stale=new Object(), next=new Object();
  assertTrue(lease.acquire(first));
  assertFalse(lease.acquire(stale));
  assertFalse(lease.acquire(next));
  lease.release(stale);
  assertTrue(lease.busyFor(next));
  lease.release(first);
  assertTrue(lease.acquire(next));
  lease.release(next);
  assertFalse(lease.busyFor(first));
 }
 @Test public void callbackWatchdogBoundedByLength(){
  assertEquals(30000L,VoiceDeliveryPolicy.completionTimeoutMs(0));
  assertEquals(95000L,VoiceDeliveryPolicy.completionTimeoutMs(500));
  assertEquals(180000L,VoiceDeliveryPolicy.completionTimeoutMs(Integer.MAX_VALUE));
 }
}
