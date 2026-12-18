package com.xauusdpro99;

/** Absolute gesture-span projection: avoids losing small close movements to per-event rounding. */
final class ChartPinchZoom {
 static int visibleBars(int startBars,double startSpan,double currentSpan){
  int safe=Math.max(10,Math.min(300,startBars));
  if(!Double.isFinite(startSpan)||!Double.isFinite(currentSpan)||startSpan<=0||currentSpan<=0)return safe;
  double projected=safe*startSpan/currentSpan;
  return (int)Math.round(Math.max(10,Math.min(300,projected)));
 }
}
