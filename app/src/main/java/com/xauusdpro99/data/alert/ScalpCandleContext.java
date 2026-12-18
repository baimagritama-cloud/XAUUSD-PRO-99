package com.xauusdpro99.data.alert;
import com.xauusdpro99.data.candle.*;
/** H4 structure reference, H1 pressure, M15 confirmation, M1 immediate response. */
public final class ScalpCandleContext {
 public final ClosedCandleReference.View h4,h1,m15,m1;
 private ScalpCandleContext(ClosedCandleReference.View h4,ClosedCandleReference.View h1,ClosedCandleReference.View m15,ClosedCandleReference.View m1){this.h4=h4;this.h1=h1;this.m15=m15;this.m1=m1;}
 public static ScalpCandleContext evaluate(MarketAlertEngine.Input in,double price){
  return new ScalpCandleContext(view(in,CandleTimeframe.H4,price),view(in,CandleTimeframe.H1,price),view(in,CandleTimeframe.M15,price),view(in,CandleTimeframe.M1,price));
 }
 private static ClosedCandleReference.View view(MarketAlertEngine.Input in,CandleTimeframe tf,double price){
  return ClosedCandleReference.read(tf,in==null||in.candles==null?null:in.candles.get(tf),in==null||in.patterns==null?null:in.patterns.get(tf),price,in==null?0:in.nowMs);
 }
 /** Missing H1/H4 does not veto local direction. Only known adverse breaks with independent corroboration matter. */
 static boolean permits(boolean bull,ClosedCandleReference.View h4,ClosedCandleReference.View h1,ClosedCandleReference.View m15,ClosedCandleReference.View m1,int m15Indicator){
  if(h1.oppositeExtreme(bull)&&m1.opposes(bull))return false;
  if(h4.oppositeExtreme(bull)&&h1.oppositeExtreme(bull))return m15.supports(bull)&&m15Indicator==1&&m1.supports(bull);
  return true;
 }
 public boolean permits(boolean bull,int m15Indicator){return permits(bull,h4,h1,m15,m1,m15Indicator);}
 /** An opposed live context may neutralize a lagging closed-indicator direction, not flip it. */
 static int reconcile(int closedRelativeDirection,boolean bull,ClosedCandleReference.View ref){
  if(closedRelativeDirection==0||ref.candle1==null||ref.position==ClosedCandleReference.Position.UNKNOWN)return 0;
  boolean closedBull=closedRelativeDirection==1?bull:!bull;
  return ref.opposes(closedBull)?0:closedRelativeDirection;
 }
 public String summary(){return h1.summary()+" | "+h4.summary();}
 public String responseSummary(boolean bull){return "Respons M1 "+(m1.supports(bull)?"searah":m1.opposes(bull)?"berlawanan":"belum terkonfirmasi")+", candle M15 "+(m15.supports(bull)?"searah":m15.opposes(bull)?"berlawanan":"belum terkonfirmasi");}
}
