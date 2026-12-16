package com.xauusdpro99.voice;
import com.xauusdpro99.data.alert.MarketAlertEngine;
final class DirectionalVoiceGroup {
 static boolean canMerge(String existing,String incoming,java.util.Set<String> frames,String tf,long elapsed){
  return existing!=null&&existing.equals(incoming)&&!frames.contains(tf)&&elapsed>=0&&elapsed<=1000L;
 }
 static double target(String reason){
  if(reason==null)return Double.NaN;
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("Target berikutnya: ([0-9]+(?:[.][0-9]+)?)").matcher(reason);
  if(!m.find())return Double.NaN;
  try{return Double.parseDouble(m.group(1));}catch(NumberFormatException e){return Double.NaN;}
 }
 static double nearest(double current,double candidate,double price,boolean bull){
  if(!Double.isFinite(candidate)||candidate<=0||(bull?candidate<=price:candidate>=price))return current;
  return !Double.isFinite(current)?candidate:bull?Math.min(current,candidate):Math.max(current,candidate);
 }
 static String message(java.util.Set<String> frames,boolean bull,double price,double target){
  java.util.List<String> ordered=new java.util.ArrayList<>();
  for(com.xauusdpro99.data.candle.CandleTimeframe tf:com.xauusdpro99.data.candle.CandleTimeframe.values())if(frames.contains(tf.name()))ordered.add(tf.name());
  String names=ordered.size()==1?ordered.get(0):String.join(", ",ordered.subList(0,ordered.size()-1))+" dan "+ordered.get(ordered.size()-1);
  return "Pemantauan di timeframe "+names+" mengonfirmasi arah "+(bull?"bullish":"bearish")+(ordered.size()>1?" hampir bersamaan":"")+" dari harga "+String.format(java.util.Locale.US,"%.2f",price)+(Double.isFinite(target)?", dengan potensi menuju harga "+String.format(java.util.Locale.US,"%.2f",target):", target belum terkonfirmasi")+".";
 }
 static String key(String type,String tf,String status){
  if(!"CONFIRMED".equalsIgnoreCase(status)||!MarketAlertEngine.supportsMonitoringTimeframe(tf))return null;
  switch(type){
   case "EMA_BULLISH_CROSSOVER":case "TREND_BULLISH_CONTINUATION":case "BULLISH_REVERSAL_CONFIRMED":return "BULLISH";
   case "EMA_BEARISH_CROSSOVER":case "TREND_BEARISH_CONTINUATION":case "BEARISH_REVERSAL_CONFIRMED":return "BEARISH";
   default:return null;
  }
 }
}
