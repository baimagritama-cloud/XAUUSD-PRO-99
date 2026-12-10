package com.xauusdpro99.data.signal;
import org.junit.Test;import java.util.*;import com.xauusdpro99.data.candle.CandleTimeframe;
import static org.junit.Assert.*;
public class SignalScoringEngineTest {
 @Test public void exactQualityThresholds(){assertEquals(SignalScoringEngine.Quality.NO_TRADE,SignalScoringEngine.qualityForTest(56));assertEquals(SignalScoringEngine.Quality.EARLY_LOWER_QUALITY,SignalScoringEngine.qualityForTest(57));assertEquals(SignalScoringEngine.Quality.MODERATE_QUALITY,SignalScoringEngine.qualityForTest(70));assertEquals(SignalScoringEngine.Quality.HIGH_QUALITY,SignalScoringEngine.qualityForTest(85));}
 @Test public void weightsSumTo100(){assertEquals(100,SignalScoringEngine.WEIGHT_PATTERN+SignalScoringEngine.WEIGHT_LOCATION+SignalScoringEngine.WEIGHT_INDICATORS+SignalScoringEngine.WEIGHT_STRUCTURE+SignalScoringEngine.WEIGHT_ALIGNMENT+SignalScoringEngine.WEIGHT_ENTRY);}
 @Test public void missingTimeframesCannotEmitBuyOrSell(){long n=1800000000000L;SignalScoringEngine.Input in=new SignalScoringEngine.Input(Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),true,true,n,n,2000,2000.2,.2,.8);SignalScoringEngine.Result r=new SignalScoringEngine().evaluateDirection(in,SignalScoringEngine.Direction.BUY);assertNotEquals(SignalScoringEngine.Status.BUY,r.status);assertNotEquals(SignalScoringEngine.Status.SELL,r.status);assertFalse(r.rejectedReasons.isEmpty());}

 @Test public void everyScoreMapsToRequiredQualityBand(){
  for(int score=0;score<=100;score++){
   SignalScoringEngine.Quality expected=score<57?SignalScoringEngine.Quality.NO_TRADE:score<70?SignalScoringEngine.Quality.EARLY_LOWER_QUALITY:score<85?SignalScoringEngine.Quality.MODERATE_QUALITY:SignalScoringEngine.Quality.HIGH_QUALITY;
   assertEquals("score="+score,expected,SignalScoringEngine.qualityForTest(score));
  }
 }
 @Test public void missingDataAndInvalidQuotesFailClosedForBothDirections(){
  long n=1800000000000L;
  for(boolean live:new boolean[]{true,false}) for(long age:new long[]{0,15001}) for(double ask:new double[]{2000.2,2001.0,1999.0,Double.NaN}){
   SignalScoringEngine.Input in=new SignalScoringEngine.Input(Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),live,true,n-age,n,2000,ask,ask-2000,.8);
   for(SignalScoringEngine.Result result:new SignalScoringEngine().evaluate(in)){
    assertEquals(0,result.totalScore);
    assertEquals(SignalScoringEngine.Status.NO_TRADE,result.status);
    assertFalse(result.rejectedReasons.isEmpty());
   }
  }
 }

 @Test public void exactComponentWeightsAndQuoteGateBoundaries(){
  assertEquals(20,SignalScoringEngine.WEIGHT_PATTERN);
  assertEquals(25,SignalScoringEngine.WEIGHT_LOCATION);
  assertEquals(20,SignalScoringEngine.WEIGHT_INDICATORS);
  assertEquals(15,SignalScoringEngine.WEIGHT_STRUCTURE);
  assertEquals(15,SignalScoringEngine.WEIGHT_ALIGNMENT);
  assertEquals(5,SignalScoringEngine.WEIGHT_ENTRY);
  assertEquals(57,SignalScoringEngine.MIN_CANDIDATE_SCORE);
  long now=1800000000000L;
  for(long age:new long[]{-1,0,14999,15000,15001}){
   for(double ask:new double[]{2000.0,2000.5,2001.0,1999.0,Double.NaN}){
    SignalScoringEngine.Input in=new SignalScoringEngine.Input(Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap(),true,true,now-age,now,2000,ask,ask-2000,.5);
    boolean quoteOk=age>=0&&age<=15000&&Double.isFinite(ask)&&ask>=2000;
    boolean spreadOk=quoteOk&&ask<=2000.5;
    for(SignalScoringEngine.Result result:new SignalScoringEngine().evaluate(in)){
     assertEquals(!quoteOk,result.rejectedReasons.stream().anyMatch(x->x.startsWith("Tick/koneksi")));
     assertEquals(!spreadOk,result.rejectedReasons.stream().anyMatch(x->x.startsWith("Spread tidak layak")));
     assertEquals(SignalScoringEngine.Status.NO_TRADE,result.status);
     assertEquals(6,result.components.size());
     assertArrayEquals(new int[]{20,25,20,15,15,5},result.components.stream().mapToInt(x->x.weight).toArray());
     assertEquals(result.totalScore,result.components.stream().mapToInt(x->x.points).sum());
    }
   }
  }
 }
 @Test public void publicationDecisionRejectsHighScoreWhenGateFails(){
  for(SignalScoringEngine.Direction d:SignalScoringEngine.Direction.values()){
   for(int score=0;score<=100;score++){
    assertEquals(score<57?SignalScoringEngine.Status.NO_TRADE:SignalScoringEngine.Status.WAIT,SignalScoringEngine.publicationStatus(score,false,d));
    assertEquals(score<57?SignalScoringEngine.Status.NO_TRADE:d==SignalScoringEngine.Direction.BUY?SignalScoringEngine.Status.BUY:SignalScoringEngine.Status.SELL,SignalScoringEngine.publicationStatus(score,true,d));
   }
  }
 }
 @Test public void directionalStopNeverExposesInvalidSideOrInventsReplacement(){
  for(SignalScoringEngine.Direction direction:SignalScoringEngine.Direction.values()){
   boolean buy=direction==SignalScoringEngine.Direction.BUY;
   double valid=buy?1990:2010,wrong=buy?2010:1990;
   assertEquals(valid,SignalScoringEngine.directionalStop(direction,2000,valid),0);
   for(double stop:new double[]{wrong,2000,0,-1,Double.NaN,Double.POSITIVE_INFINITY})
    assertTrue(Double.isNaN(SignalScoringEngine.directionalStop(direction,2000,stop)));
   for(double entry:new double[]{0,-1,Double.NaN,Double.POSITIVE_INFINITY})
    assertTrue(Double.isNaN(SignalScoringEngine.directionalStop(direction,entry,valid)));
  }
  assertTrue(Double.isNaN(SignalScoringEngine.directionalStop(SignalScoringEngine.Direction.SELL,3789.12,3787.33)));
 }
}
