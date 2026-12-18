package com.xauusdpro99.voice;
import org.junit.Test;
import static org.junit.Assert.*;
public class DirectionalVoiceGroupTest {
 @Test public void targetsAreDirectionalAndMissingIsNotInvented(){
  assertEquals(2658,DirectionalVoiceGroup.target("Target berikutnya: 2658.00. Invalidasi: x"),0);
  assertTrue(Double.isNaN(DirectionalVoiceGroup.target("Target berikutnya: belum terkonfirmasi")));
  assertEquals(2658,DirectionalVoiceGroup.nearest(2660,2658,2650,true),0);
  assertEquals(2642,DirectionalVoiceGroup.nearest(2640,2642,2650,false),0);
  assertTrue(Double.isNaN(DirectionalVoiceGroup.nearest(Double.NaN,2642,2650,true)));
  assertTrue(DirectionalVoiceGroup.message(new java.util.LinkedHashSet<>(java.util.Arrays.asList("M5","M1","M2","M3")),true,2650,2658).contains("M1, M2, M3 dan M5"));
 }
 @Test public void onlyExplicitConfirmedDirectionTypesAcrossFrames(){
  for(String tf:new String[]{"M1","M2","M3","M5","M15","M30","H1","H4","H8","H12","D1","W1"}){
   assertEquals("BULLISH",DirectionalVoiceGroup.key("TREND_BULLISH_CONTINUATION",tf,"CONFIRMED"));
   assertEquals("BULLISH",DirectionalVoiceGroup.key("EMA_BULLISH_CROSSOVER",tf,"CONFIRMED"));
   assertEquals("BULLISH",DirectionalVoiceGroup.key("BULLISH_REVERSAL_CONFIRMED",tf,"CONFIRMED"));
   assertEquals("BEARISH",DirectionalVoiceGroup.key("EMA_BEARISH_CROSSOVER",tf,"CONFIRMED"));
   assertEquals("BEARISH",DirectionalVoiceGroup.key("BEARISH_REVERSAL_CONFIRMED",tf,"CONFIRMED"));
   assertNotEquals(DirectionalVoiceGroup.key("TREND_BULLISH_CONTINUATION",tf,"CONFIRMED"),DirectionalVoiceGroup.key("TREND_BEARISH_CONTINUATION",tf,"CONFIRMED"));
   assertNull(DirectionalVoiceGroup.key("BUY_CONFIRMED",tf,"CONFIRMED"));
   assertNull(DirectionalVoiceGroup.key("NEWS_ALERT",tf,"CONFIRMED"));
   assertNull(DirectionalVoiceGroup.key("EMA_BULLISH_CROSSOVER",tf,"ACTIVE"));
  }
 }
 @Test public void twelveFrameBurstAndOppositeDirectionBoundary(){
  java.util.Set<String> frames=new java.util.LinkedHashSet<>();
  String[] all={"M1","M2","M3","M5","M15","M30","H1","H4","H8","H12","D1","W1"};
  frames.add(all[0]);
  for(int i=1;i<all.length;i++){
   assertTrue(DirectionalVoiceGroup.canMerge("BULLISH","BULLISH",frames,all[i],i*80));
   assertFalse(DirectionalVoiceGroup.canMerge("BULLISH","BEARISH",frames,all[i],i*80));
   frames.add(all[i]);
  }
  assertEquals(12,frames.size());
  assertFalse(DirectionalVoiceGroup.canMerge("BULLISH","BULLISH",frames,"M1",900));
  assertFalse(DirectionalVoiceGroup.canMerge("BULLISH","BULLISH",java.util.Collections.emptySet(),"M1",1001));
  assertFalse(DirectionalVoiceGroup.canMerge("BULLISH","BULLISH",java.util.Collections.emptySet(),"M1",-1));
  assertTrue(DirectionalVoiceGroup.canMerge("BULLISH","BULLISH",java.util.Collections.emptySet(),"M1",1000));
  String message=DirectionalVoiceGroup.message(frames,true,2650,2658);
  assertTrue(message.contains("M1, M2, M3, M5, M15, M30, H1, H4, H8, H12, D1 dan W1"));
 }
 @Test public void reachedTargetsAndRemainingFrames(){
  assertTrue(Double.isNaN(DirectionalVoiceGroup.nearest(Double.NaN,2658,2658,true)));
  assertTrue(Double.isNaN(DirectionalVoiceGroup.nearest(Double.NaN,2642,2641,false)));
  assertTrue(Double.isNaN(DirectionalVoiceGroup.nearest(Double.NaN,2658,2659,true)));
  String single=DirectionalVoiceGroup.message(java.util.Collections.singleton("M5"),true,2659,Double.NaN);
  assertTrue(single.contains("timeframe M5 mengonfirmasi"));
  assertFalse(single.contains("hampir bersamaan"));
  assertTrue(single.contains("target belum terkonfirmasi"));
 }
 @Test public void scalpPriorityAndStructuralGrouping(){
  java.util.Set<String> early=java.util.Collections.singleton("M1"),core=java.util.Collections.singleton("M3"),slow=java.util.Collections.singleton("H4");
  assertTrue(DirectionalVoiceGroup.prefer(core,early));
  assertTrue(DirectionalVoiceGroup.prefer(core,slow));
  assertFalse(DirectionalVoiceGroup.prefer(early,core));
  assertFalse(DirectionalVoiceGroup.prefer(core,java.util.Collections.singleton("M15")));
  assertEquals("BULLISH",DirectionalVoiceGroup.key("BOS","M3","CONFIRMED","Potensi bullish"));
  assertEquals("BEARISH",DirectionalVoiceGroup.key("CHOCH","M5","CONFIRMED","Potensi bearish"));
  assertNull(DirectionalVoiceGroup.key("BOS","M3","CONFIRMED","Potensi bullish; Potensi bearish"));
  assertNull(DirectionalVoiceGroup.key("BOS","M3","ACTIVE","Potensi bullish"));
  assertEquals("BULLISH",DirectionalVoiceGroup.key("BREAK_RESISTANCE","M15","CONFIRMED",null));
  assertEquals(2658d,DirectionalVoiceGroup.nearest(2649,2658,2650,true),0d);
  assertTrue(Double.isNaN(DirectionalVoiceGroup.nearest(2650,2649,2650,true)));
 }
 @org.junit.Test public void groupedVoicePreservesCorrectionAndConflictingContext(){
  String correction=DirectionalVoiceGroup.contextSummary(java.util.Arrays.asList("potensi koreksi terhadap tren M15",null));
  org.junit.Assert.assertTrue(correction.contains("Potensi koreksi terhadap tren M15"));
  org.junit.Assert.assertTrue(correction.contains("bukan konfirmasi pembalikan"));
  String mixed=DirectionalVoiceGroup.contextSummary(java.util.Arrays.asList("searah tren M15","potensi koreksi terhadap tren M15"));
  org.junit.Assert.assertTrue(mixed.contains("berbeda antar timeframe"));
  org.junit.Assert.assertFalse(mixed.contains("Pergerakan searah tren M15"));
  org.junit.Assert.assertTrue(DirectionalVoiceGroup.contextSummary(java.util.Collections.emptyList()).contains("bukan perintah entry"));
 }
 @org.junit.Test public void groupedSpeechLabelsMonitoringBeforeDirection(){
  String message=DirectionalVoiceGroup.message(java.util.Collections.singleton("M5"),false,2650,2640);
  org.junit.Assert.assertTrue(message.startsWith("Pemantauan, bukan sinyal entry."));
  org.junit.Assert.assertTrue(message.contains("bearish lokal"));
 }
 @Test public void explicitHigherFrameContextRetained(){
  String aligned="Konteks H1/H4: kelanjutan searah H1 dan H4; teks lain";
  String correction="Konteks H1/H4: koreksi lokal terhadap H1 dan H4, bukan pembalikan tren utama; teks lain";
  assertTrue(DirectionalVoiceGroup.contextSummary(java.util.Arrays.asList(aligned,aligned)).contains("kelanjutan searah H1 dan H4"));
  assertTrue(DirectionalVoiceGroup.contextSummary(java.util.Collections.singletonList(correction)).contains("bukan pembalikan tren utama"));
  assertTrue(DirectionalVoiceGroup.contextSummary(java.util.Arrays.asList(aligned,correction)).contains("Konteks H1 dan H4 berbeda"));
 }
 @Test public void groupedVoiceKeepsCandleOneContext(){
  String reason="Referensi candle 1: H1 tekanan turun, harga di atas high, respons naik | H4 tekanan netral, harga dalam range; akhir";
  assertTrue(DirectionalVoiceGroup.contextSummary(java.util.Arrays.asList(reason,reason)).contains("H1 tekanan turun, harga di atas high, respons naik"));
  assertTrue(DirectionalVoiceGroup.contextSummary(java.util.Arrays.asList(reason,"Referensi candle 1: H1 tekanan naik; akhir")).contains("Referensi candle satu berbeda"));
 }
 @Test public void forecastVoiceIsDistinctGroupedTargetedAndLowerPriority(){
  java.util.Set<String> frames=new java.util.LinkedHashSet<>(java.util.Arrays.asList("M5","M3"));
  String msg=DirectionalVoiceGroup.forecastMessage(frames,true,2670.25);
  assertTrue(msg.contains("prediksi candle berikutnya di M tiga dan M lima, potensi bullish ke harga 2670.25"));
  assertTrue(msg.contains("bukan sinyal entry"));
  assertNull(DirectionalVoiceGroup.forecastMessage(frames,true,Double.NaN));
  assertFalse(DirectionalVoiceGroup.canMerge("BULLISH","FORECAST_BULLISH",java.util.Collections.singleton("M3"),"M5",100));
  assertTrue(DirectionalVoiceGroup.canMerge("FORECAST_BULLISH","FORECAST_BULLISH",java.util.Collections.singleton("M3"),"M5",100));
  assertTrue(DirectionalVoiceGroup.preferGroup("BULLISH",java.util.Collections.singleton("H4"),"FORECAST_BULLISH",frames));
  assertFalse(DirectionalVoiceGroup.preferGroup("FORECAST_BULLISH",frames,"BULLISH",java.util.Collections.singleton("H4")));
 }
}
