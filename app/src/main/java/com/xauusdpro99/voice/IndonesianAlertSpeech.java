package com.xauusdpro99.voice;

import java.util.Locale;

/** Speech-only formatting; never changes displayed text or analysis. */
public final class IndonesianAlertSpeech {
 private IndonesianAlertSpeech(){}
 public static String prefix(String tf){
  return "Peringatan untuk taimfrem "+(tf==null?"tidak diketahui":tf)+". ";
 }
 public static String normalize(String text){
  if(text==null)return "";
  String out=text.replaceAll("(?i)\\btimeframe\\b","taimfrem")
   .replaceAll("(?i)\\bEMA\\s*20\\b","ema dua puluh")
   .replaceAll("(?i)\\bEMA\\s*50\\b","ema lima puluh")
   .replaceAll("(?i)\\bEMA(?=\\b|\\d)","ema")
   .replaceAll("(?i)\\bsupply\\b","suplai");
  for(String word:new String[]{"demand","suplai","bullish","bearish","support","resistance","sideways","breakout","retest","rejection"})
   out=out.replaceAll("(?i)\\b"+word+"\\b",word.toLowerCase(Locale.ROOT));
  return out.toLowerCase(Locale.ROOT).replaceAll("\\bfiled\\b","failed").replaceAll("\\bretest\\b","rites").replaceAll("\\brejection\\b","rijeksien");
 }
}
