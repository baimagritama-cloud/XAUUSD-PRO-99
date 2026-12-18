package com.xauusdpro99.data.alert;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.alert.HigherTimeframeContext.State.*;
import static com.xauusdpro99.data.structure.MarketStructureEngine.Transition.*;
public class HigherTimeframeContextTest{
 @Test public void alignedContinuationAndCorrection(){
  assertEquals(ALIGNED,HigherTimeframeContext.classify(true,1,1,NONE,NONE));
  assertEquals(CORRECTION,HigherTimeframeContext.classify(false,-1,-1,NONE,NONE));
 }
 @Test public void partialAndConflictNeverConfirm(){
  assertEquals(PARTIAL,HigherTimeframeContext.classify(true,1,0,NONE,CONFIRMED_BULLISH));
  assertEquals(SPLIT,HigherTimeframeContext.classify(true,1,-1,CONFIRMED_BULLISH,NONE));
  assertFalse(PARTIAL.confirmed());assertFalse(SPLIT.confirmed());
 }
 @Test public void onlyActualConfirmedTransitionLabelsReversal(){
  assertEquals(ALIGNED,HigherTimeframeContext.classify(true,1,1,POTENTIAL_BULLISH,POTENTIAL_BULLISH));
  assertEquals(H1_REVERSAL,HigherTimeframeContext.classify(true,1,1,CONFIRMED_BULLISH,NONE));
  assertEquals(H4_REVERSAL,HigherTimeframeContext.classify(false,1,1,NONE,CONFIRMED_BEARISH));
  assertEquals(CORRECTION,HigherTimeframeContext.classify(true,-1,-1,NONE,CONFIRMED_BEARISH));
 }
 @Test public void oldOrFutureReversalIsNotNew(){
  assertTrue(HigherTimeframeContext.recentReversal(1000,1000+3599999,1800000));
  assertFalse(HigherTimeframeContext.recentReversal(1000,1000+3600000,1800000));
  assertFalse(HigherTimeframeContext.recentReversal(1000,999,1800000));
 }
}
