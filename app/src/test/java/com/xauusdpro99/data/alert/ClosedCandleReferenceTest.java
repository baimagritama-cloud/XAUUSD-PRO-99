package com.xauusdpro99.data.alert;
import com.xauusdpro99.data.candle.*;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class ClosedCandleReferenceTest {
 private static final long T=1800000000000L;
 static Candle bar(CandleTimeframe tf,int shift,double o,double h,double l,double close,boolean open){
  long at=T-shift*tf.durationMs;
  return new Candle("XAUUSD",tf,at,o,h,l,close,0,0,open,"UNIT_FIXTURE",T);
 }
 static ClosedCandleReference.View view(CandleTimeframe tf,double price,double o,double h,double l,double close){
  return ClosedCandleReference.fromClosed(tf,Collections.singletonList(bar(tf,1,o,h,l,close,false)),null,price,T+1000);
 }
 @Test public void bearishWickDoesNotRemainBearishAboveItsHigh(){
  ClosedCandleReference.View below=view(CandleTimeframe.H1,101,103,112,100,102);
  assertEquals(ClosedCandleReference.Pressure.DOWN,below.pressure);
  assertEquals(-1,below.liveBias);assertEquals(106,below.midpoint,0);assertEquals(9,below.upperWick,0);
  ClosedCandleReference.View above=view(CandleTimeframe.H1,113,103,112,100,102);
  assertEquals(ClosedCandleReference.Pressure.DOWN,above.pressure);
  assertEquals(ClosedCandleReference.Position.ABOVE_HIGH,above.position);assertEquals(1,above.liveBias);
  assertTrue(above.oppositeExtreme(false));
 }
 @Test public void bullishWickAndOppositeBreakAreSymmetric(){
  ClosedCandleReference.View up=view(CandleTimeframe.H4,109,108,111,99,109);
  assertEquals(ClosedCandleReference.Pressure.UP,up.pressure);assertEquals(1,up.liveBias);
  ClosedCandleReference.View down=view(CandleTimeframe.H4,98,108,111,99,109);
  assertEquals(ClosedCandleReference.Position.BELOW_LOW,down.position);assertTrue(down.oppositeExtreme(true));assertEquals(-1,down.liveBias);
 }
 @Test public void priceAtMidpointOrBoundaryIsNotInventedBreak(){
  ClosedCandleReference.View middle=view(CandleTimeframe.H1,105,96,115,95,114);
  assertEquals(ClosedCandleReference.Pressure.UP,middle.pressure);
  assertEquals(0,middle.liveBias);
  ClosedCandleReference.View high=view(CandleTimeframe.H1,115,96,115,95,114);
  assertEquals(ClosedCandleReference.Position.INSIDE,high.position);
  assertFalse(high.oppositeExtreme(false));
  assertEquals(ClosedCandleReference.Position.FLAT_RANGE,view(CandleTimeframe.H1,105,100,100,100,100).position);
 }
 @Test public void onlyLatestClosedBarAndContiguousPredecessorsAreUsed(){
  CandleTimeframe tf=CandleTimeframe.H4;
  Candle one=bar(tf,1,104,110,100,107,false),two=bar(tf,2,101,108,99,104,false),three=bar(tf,3,100,105,98,101,false);
  List<Candle> bars=Arrays.asList(bar(tf,0,107,200,50,190,true),three,one,two);
  ClosedCandleReference.View v=ClosedCandleReference.fromClosed(tf,bars,null,107,T+1000);
  assertEquals(one,v.candle1);assertEquals(two,v.candle2);assertEquals(three,v.candle3);
  ClosedCandleReference.View gap=ClosedCandleReference.fromClosed(tf,Arrays.asList(one,three),null,107,T+1000);
  assertEquals(one,gap.candle1);assertNull(gap.candle2);assertNull(gap.candle3);
 }
 @Test public void staleFutureDuplicateAndMissingReferenceNeverBecomeEvidence(){
  CandleTimeframe tf=CandleTimeframe.H1;Candle one=bar(tf,1,100,111,99,110,false);
  assertNull(ClosedCandleReference.fromClosed(tf,Collections.singletonList(one),null,110,T+tf.durationMs).candle1);
  assertNull(ClosedCandleReference.fromClosed(tf,Collections.singletonList(bar(tf,0,100,111,99,110,false)),null,110,T+1000).candle1);
  assertNull(ClosedCandleReference.fromClosed(tf,Arrays.asList(one,one),null,110,T+1000).candle1);
  assertEquals(0,ClosedCandleReference.read(tf,null,null,110,T+1000).liveBias);
 }
 @Test public void candleTwoAndThreeCanAddDirectionalContextWithoutEma(){
  CandleTimeframe tf=CandleTimeframe.H1;
  Candle one=bar(tf,1,101,109,98,106,false),two=bar(tf,2,100,105,97,103,false),three=bar(tf,3,99,103,96,100,false);
  assertEquals(ClosedCandleReference.Pressure.NEUTRAL,ClosedCandleReference.fromClosed(tf,Arrays.asList(one,three),null,107,T+1000).pressure);
  assertEquals(ClosedCandleReference.Pressure.UP,ClosedCandleReference.fromClosed(tf,Arrays.asList(one,two,three),null,107,T+1000).pressure);
 }
}
