package com.xauusdpro99;

/** Absolute gesture-span projection: avoids losing small close movements to per-event rounding. */
final class ChartPinchZoom {
 static final int MIN_BARS=1,MAX_BARS=300;
 static int visibleBars(int startBars,double startSpan,double currentSpan){
  int safe=Math.max(MIN_BARS,Math.min(MAX_BARS,startBars));
  if(!Double.isFinite(startSpan)||!Double.isFinite(currentSpan)||startSpan<=0||currentSpan<=0)return safe;
  double projected=safe*startSpan/currentSpan;
  return (int)Math.round(Math.max(MIN_BARS,Math.min(MAX_BARS,projected)));
 }
}
