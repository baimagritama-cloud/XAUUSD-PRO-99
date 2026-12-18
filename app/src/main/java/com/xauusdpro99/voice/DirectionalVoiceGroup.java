package com.xauusdpro99.voice;
import com.xauusdpro99.data.alert.MarketAlertEngine;
final class DirectionalVoiceGroup {
 static boolean canMerge(String existing,String incoming,java.util.Set<String> frames,String tf,long elapsed){
  return existing!=null&&existing.equals(incoming)&&!frames.contains(tf)&&elapsed>=0&&elapsed<=1000L;
 }
 static int priority(java.util.Set<String> frames){
  if(frames.contains("M3")||frames.contains("M5")||frames.contains("M15"))return 2;
  for(String frame:frames)if(!"M1".equals(frame)&&!"M2".equals(frame))return 1;
  return 0;
 }
 static boolean prefer(java.util.Set<String> candidate,java.util.Set<String> current){return priority(candidate)>priority(current);}
 static boolean isForecast(String key){return key!=null&&key.startsWith("FORECAST_");}
 static boolean preferGroup(String candidate,java.util.Set<String> candidateFrames,String current,java.util.Set<String> currentFrames){
  if(isForecast(candidate)!=isForecast(current))return !isForecast(candidate); // actual monitoring outranks prediction
  return prefer(candidateFrames,currentFrames);
 }
 static double target(String reason){
  if(reason==null)return Double.NaN;
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("Target berikutnya: ([0-9]+(?:[.][0-9]+)?)").matcher(reason);
  if(!m.find())return Double.NaN;
  try{return Double.parseDouble(m.group(1));}catch(NumberFormatException e){return Double.NaN;}
 }
 static double nearest(double current,double candidate,double price,boolean bull){
  if(!Double.isFinite(current)||current<=0||(bull?current<=price:current>=price))current=Double.NaN;
  if(!Double.isFinite(candidate)||candidate<=0||(bull?candidate<=price:candidate>=price))return current;
  return !Double.isFinite(current)?candidate:bull?Math.min(current,candidate):Math.max(current,candidate);
 }
 static String message(java.util.Set<String> frames,boolean bull,double price,double target){
  java.util.List<String> ordered=new java.util.ArrayList<>();
  for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values())if(frames.contains(tf.name()))ordered.add(tf.name());
  String names=ordered.size()==1?ordered.get(0):String.join(", ",ordered.subList(0,ordered.size()-1))+" dan "+ordered.get(ordered.size()-1);
  return "Pemantauan, bukan sinyal entry. Pemantauan di timeframe "+names+" mengonfirmasi arah "+(bull?"bullish":"bearish")+" lokal"+(ordered.size()>1?" hampir bersamaan":"")+" dari harga "+String.format(java.util.Locale.US,"%.2f",price)+(Double.isFinite(target)?", dengan potensi menuju harga "+String.format(java.util.Locale.US,"%.2f",target):", target belum terkonfirmasi")+".";
 }
 static String forecastMessage(java.util.Set<String> frames,boolean bull,double target){
  if(!Double.isFinite(target)||target<=0||frames.isEmpty())return null;
  java.util.List<String> ordered=new java.util.ArrayList<>();
  for(String tf:new String[]{"M3","M5","M15"})if(frames.contains(tf))ordered.add(tf);
  if(ordered.isEmpty())return null;
  String names=ordered.size()==1?ordered.get(0):String.join(", ",ordered.subList(0,ordered.size()-1))+" dan "+ordered.get(ordered.size()-1);
  return IndonesianAlertSpeech.normalize("Prediksi candle berikutnya di "+names+", potensi "+(bull?"bullish":"bearish")+" ke harga "+String.format(java.util.Locale.US,"%.2f",target)+". Bukan sinyal entry.");
 }
 static String contextSummary(java.util.List<String> reasons){
  StringBuilder out=new StringBuilder();
  for(String label:new String[]{"tren M15","tren utama","tren jangka panjang"}){
   boolean aligned=false,correction=false;
   for(String reason:reasons){if(reason==null)continue;
    String lower=reason.toLowerCase(java.util.Locale.ROOT), key=label.toLowerCase(java.util.Locale.ROOT);
    aligned|=lower.contains("searah "+key);
    correction|=lower.contains("terhadap "+key);
   }
   if(aligned&&correction)out.append(" Konteks ").append(label).append(" berbeda antar timeframe.");
   else if(correction)out.append(" Potensi koreksi terhadap ").append(label).append(", bukan konfirmasi pembalikan tren tersebut.");
   else if(aligned)out.append(" Pergerakan searah ").append(label).append(".");
  }
  java.util.Set<String> higher=new java.util.LinkedHashSet<>();
  for(String reason:reasons){if(reason==null)continue;String tag="Konteks H1/H4: ";int at=reason.indexOf(tag);if(at<0)continue;int end=reason.indexOf(';',at+tag.length());higher.add(reason.substring(at+tag.length(),end<0?reason.length():end));}
  if(higher.size()==1)out.append(" Konteks H1 dan H4: ").append(higher.iterator().next()).append(".");
  else if(higher.size()>1)out.append(" Konteks H1 dan H4 berbeda antar timeframe.");
  java.util.Set<String> candle1=new java.util.LinkedHashSet<>();
  for(String reason:reasons){if(reason==null)continue;String tag="Referensi candle 1: ";int at=reason.indexOf(tag);if(at<0)continue;int end=reason.indexOf(';',at+tag.length());candle1.add(reason.substring(at+tag.length(),end<0?reason.length():end));}
  if(candle1.size()==1)out.append(" Referensi candle satu: ").append(candle1.iterator().next().replace(" | "," dan ")).append(".");
  else if(candle1.size()>1)out.append(" Referensi candle satu berbeda antar timeframe.");
  return out.append(" Ini informasi pemantauan, bukan perintah entry.").toString();
 }
 static String key(String type,String tf,String status){return key(type,tf,status,null);}
 static String key(String type,String tf,String status,String reason){
  if(!"CONFIRMED".equalsIgnoreCase(status)||!MarketAlertEngine.supportsMonitoringTimeframe(tf))return null;
  switch(type){
   case "EMA_BULLISH_CROSSOVER":case "TREND_BULLISH_CONTINUATION":case "BULLISH_REVERSAL_CONFIRMED":return "BULLISH";
   case "EMA_BEARISH_CROSSOVER":case "TREND_BEARISH_CONTINUATION":case "BEARISH_REVERSAL_CONFIRMED":return "BEARISH";
   case "BREAK_RESISTANCE":case "BREAKOUT_SUPPLY":return "BULLISH";
   case "BREAK_SUPPORT":case "BREAKOUT_DEMAND":return "BEARISH";
   case "BOS":case "CHOCH":case "RETEST":case "REJECTION":case "FALSE_BREAKOUT":
    if(reason==null)return null;
    boolean bull=reason.contains("Potensi bullish"),bear=reason.contains("Potensi bearish");
    return bull==bear?null:bull?"BULLISH":"BEARISH";
   default:return null;
  }
 }
}
