package com.xauusdpro99.data.alert;

/** Closed-price reaction to an exact structural level. Does not issue trades. */
final class LevelReaction {
 private static boolean positive(double x){return Double.isFinite(x)&&x>0;}
 static int side(double level,double tolerance,double price){
  if(!positive(level)||!positive(price)||!Double.isFinite(tolerance)||tolerance<0)return 0;
  // A close inside the existing breakout tolerance is inconclusive.
  return price>level+tolerance?1:price<level-tolerance?-1:0;
 }
 static boolean holds(int direction,double level,double tolerance,double price){
  return (direction==1||direction==-1)&&side(level,tolerance,price)==direction;
 }
 static boolean zoneRejection(boolean supply,double previous,double open,double high,double low,double close,
                              double lower,double upper,double tolerance){
  if(!positive(previous)||!positive(open)||!positive(high)||!positive(low)||!positive(close)||
     !positive(lower)||!positive(upper)||lower>=upper||high<=low||open<low||open>high||close<low||close>high||
     !Double.isFinite(tolerance)||tolerance<0||high<lower||low>upper)return false;
  double body=Math.abs(close-open),position=(close-low)/(high-low);
  // A wick is not a rejection while price remains within the zone.
  if(supply)return previous<=upper+tolerance&&holds(-1,lower,tolerance,close)&&
    high-Math.max(open,close)>=Math.max(body*1.5,0.00001)&&position<=0.40;
  return previous>=lower-tolerance&&holds(1,upper,tolerance,close)&&
    Math.min(open,close)-low>=Math.max(body*1.5,0.00001)&&position>=0.60;
 }
}
