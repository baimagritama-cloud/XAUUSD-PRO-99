package com.xauusdpro99.voice;

import java.util.Locale;

/** Speech-only formatting; never changes displayed text or analysis. */
public final class IndonesianAlertSpeech {
 private IndonesianAlertSpeech(){}
 public static String prefix(String tf){
  return "Peringatan untuk taimfrem "+(tf==null?"tidak diketahui":tf)+". ";
 }
 public static String withTrendContext(String message,java.util.function.Supplier<String> context){
  if(context==null)return message;
  String value=context.get();
  return com.xauusdpro99.data.alert.MonitoringTrendContext.append(message,normalize(value));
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
  out=out.toLowerCase(Locale.ROOT).replaceAll("\\bfiled\\b","failed").replaceAll("\\bretest\\b","rites").replaceAll("\\brejection\\b","rijeksien");
  out=out.replaceAll("\\bm1\\b","M satu");
  out=out.replaceAll("\\bm2\\b","M dua");
  out=out.replaceAll("\\bm3\\b","M tiga");
  out=out.replaceAll("\\bm5\\b","M lima");
  out=out.replaceAll("\\bm15\\b","M limabelas");
  out=out.replaceAll("\\bm30\\b","M tigapuluh");
  out=out.replaceAll("\\bh1\\b","H satu");
  out=out.replaceAll("\\bh4\\b","H empat");
  out=out.replaceAll("\\bh8\\b","H delapan");
  out=out.replaceAll("\\bh12\\b","H duabelas");
  out=out.replaceAll("\\bd1\\b","D satu");
  out=out.replaceAll("\\bw1\\b","W satu");
  return out;
 }
}
