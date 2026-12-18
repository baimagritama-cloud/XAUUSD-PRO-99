package com.xauusdpro99.data.alert;
import com.xauusdpro99.data.candle.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class OhlcOutcomeWindowTest{
 private static final long START=1700000040000L;
 private static Candle bar(long at,double open,double high,double low,double close,boolean isOpen){
  return new Candle("XAUUSD",CandleTimeframe.M1,at,open,high,low,close,0,0,isOpen,"UNIT_FIXTURE",at+60000);
 }
 @Test public void immediateWrongMayBecomeCorrectAtH1ButNotH4(){
  Map<Long,Candle> bars=new HashMap<>();
  for(int n=0;n<60;n++){long at=START+n*60000L;bars.put(at,bar(at,100,104,95,n<3?99:103,false));}
  assertEquals(OhlcOutcomeWindow.Outcome.WRONG,OhlcOutcomeWindow.measure(bars,START,100,true,1).outcome);
  OhlcOutcomeWindow.Result hour=OhlcOutcomeWindow.measure(bars,START,100,true,60);
  assertEquals(OhlcOutcomeWindow.Outcome.CORRECT,hour.outcome);assertEquals(4,hour.favorable,0);assertEquals(5,hour.adverse,0);
  OhlcOutcomeWindow.Result four=OhlcOutcomeWindow.measure(bars,START,100,true,240);
  assertEquals(OhlcOutcomeWindow.Outcome.INCOMPLETE,four.outcome);assertEquals(60,four.observedMinutes);assertTrue(Double.isNaN(four.favorable));
 }
 @Test public void bearishExcursionAndCompleteFourHours(){
  Map<Long,Candle> bars=new HashMap<>();
  for(int n=0;n<240;n++){long at=START+n*60000L;bars.put(at,bar(at,100,103,94,96,false));}
  OhlcOutcomeWindow.Result result=OhlcOutcomeWindow.measure(bars,START,100,false,240);
  assertEquals(OhlcOutcomeWindow.Outcome.CORRECT,result.outcome);assertEquals(6,result.favorable,0);assertEquals(3,result.adverse,0);
 }
 @Test public void noSkippingMissingOrOpenBar(){
  Map<Long,Candle> bars=new HashMap<>();bars.put(START,bar(START,100,101,99,100,false));bars.put(START+120000,bar(START+120000,100,103,99,102,false));
  assertEquals(OhlcOutcomeWindow.Outcome.FLAT,OhlcOutcomeWindow.measure(bars,START,100,true,1).outcome);
  assertEquals(1,OhlcOutcomeWindow.measure(bars,START,100,true,3).observedMinutes);
  bars.put(START+60000,bar(START+60000,100,103,99,102,true));
  assertEquals(OhlcOutcomeWindow.Outcome.INCOMPLETE,OhlcOutcomeWindow.measure(bars,START,100,true,3).outcome);
 }
}
