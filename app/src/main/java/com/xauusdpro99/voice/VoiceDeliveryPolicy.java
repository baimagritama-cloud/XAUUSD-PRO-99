package com.xauusdpro99.voice;
/** A popup may request an independent system tone when immediate bell/TTS is unavailable. */
public final class VoiceDeliveryPolicy {
 public static boolean popupFallback(boolean voiceEnabled,boolean ready,boolean busy){return voiceEnabled&&(!ready||busy);}
 static long completionTimeoutMs(int chars){return Math.max(30000L,Math.min(180000L,15000L+Math.max(0,chars)*160L));}
 private VoiceDeliveryPolicy(){}
}
