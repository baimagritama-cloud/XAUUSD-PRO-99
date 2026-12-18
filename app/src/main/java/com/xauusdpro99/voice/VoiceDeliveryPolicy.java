package com.xauusdpro99.voice;
/** A popup may request an independent system tone when immediate bell/TTS is unavailable. */
public final class VoiceDeliveryPolicy {
 public static boolean popupFallback(boolean voiceEnabled,boolean ready,boolean busy){return voiceEnabled&&(!ready||busy);}
 static long completionTimeoutMs(int chars){return Math.max(30000L,Math.min(180000L,15000L+Math.max(0,chars)*160L));}
 /** FIFO process-wide owner for the bell and both speech passes, shared by Activity and Service. */
 static final class PlaybackLease {
  private Object owner;
  private final java.util.LinkedHashSet<Object> waiting=new java.util.LinkedHashSet<>();
  synchronized boolean acquire(Object contender){
   if(owner==contender)return true;
   waiting.add(contender);
   if(owner!=null||waiting.iterator().next()!=contender)return false;
   waiting.remove(contender);owner=contender;return true;
  }
  synchronized boolean busyFor(Object contender){return owner!=null&&owner!=contender;}
  synchronized void release(Object contender){waiting.remove(contender);if(owner==contender)owner=null;}
 }
 private VoiceDeliveryPolicy(){}
}
