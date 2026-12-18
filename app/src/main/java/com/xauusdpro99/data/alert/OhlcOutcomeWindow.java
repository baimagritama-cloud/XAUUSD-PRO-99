package com.xauusdpro99.data.alert;
import com.xauusdpro99.data.candle.*;
import java.util.Map;
/** Historical diagnostic only: forward contiguous M1 OHLC, not executable quotes. */
public final class OhlcOutcomeWindow {
 public enum Outcome { CORRECT, WRONG, FLAT, INCOMPLETE }
 public static final class Result {
  public final Outcome outcome; public final int observedMinutes; public final double favorable,adverse;
  Result(Outcome o,int n,double f,double a){outcome=o;observedMinutes=n;favorable=f;adverse=a;}
 }
 public static Result measure(Map<Long,Candle> bars,long start,double price,boolean bull,int minutes){
  if(bars==null||start<=0||!Double.isFinite(price)||price<=0||minutes<=0)return new Result(Outcome.INCOMPLETE,0,Double.NaN,Double.NaN);
  long at=start;double favorable=0,adverse=0,close=price;
  for(int n=0;n<minutes;n++){
   Candle b=bars.get(at);
   if(b==null||b.timeframe!=CandleTimeframe.M1||b.openTimeMs!=at||b.isOpen||!CandleEngine.isValid(b,b.closeTimeMs()))return new Result(Outcome.INCOMPLETE,n,Double.NaN,Double.NaN);
   favorable=Math.max(favorable,bull?b.high-price:price-b.low);
   adverse=Math.max(adverse,bull?price-b.low:b.high-price);
   close=b.close;at=b.closeTimeMs();
  }
  double delta=bull?close-price:price-close;
  return new Result(delta>0?Outcome.CORRECT:delta<0?Outcome.WRONG:Outcome.FLAT,minutes,favorable,adverse);
 }
 private OhlcOutcomeWindow(){}
}
