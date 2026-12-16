package com.xauusdpro99.voice;
import com.xauusdpro99.data.alert.MarketAlertEngine;
final class DirectionalVoiceGroup {
 static String key(String type,String tf,String status){
  if(!"CONFIRMED".equalsIgnoreCase(status)||!MarketAlertEngine.supportsMonitoringTimeframe(tf))return null;
  switch(type){
   case "EMA_BULLISH_CROSSOVER":case "EMA_BEARISH_CROSSOVER":
   case "TREND_BULLISH_CONTINUATION":case "TREND_BEARISH_CONTINUATION":
   case "BULLISH_REVERSAL_CONFIRMED":case "BEARISH_REVERSAL_CONFIRMED":return type;
   default:return null;
  }
 }
}
