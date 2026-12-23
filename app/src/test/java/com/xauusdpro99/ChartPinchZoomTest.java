package com.xauusdpro99;
import org.junit.Test;
import static org.junit.Assert.*;
public class ChartPinchZoomTest {
 @Test public void closeAndOpenUseAbsoluteSpan(){
  int open=ChartPinchZoom.visibleBars(300,100,270);
  assertEquals(111,open);
  assertTrue(ChartPinchZoom.visibleBars(open,270,100)>open);
 }
 @Test public void smallMovesAccumulateEvenIfIndividualStepsRoundToSameBar(){
  assertEquals(111,ChartPinchZoom.visibleBars(111,270,269.9));
  assertTrue(ChartPinchZoom.visibleBars(111,270,260)>111);
  assertTrue(ChartPinchZoom.visibleBars(111,270,280)<111);
 }
 @Test public void viewportBoundsAndInvalidGeometry(){
  assertEquals(300,ChartPinchZoom.visibleBars(290,200,2));
  assertEquals(1,ChartPinchZoom.visibleBars(11,20,500));
  assertEquals(1,ChartPinchZoom.visibleBars(1,20,500));
  assertEquals(10,ChartPinchZoom.visibleBars(1,500,50));
  assertEquals(111,ChartPinchZoom.visibleBars(111,270,Double.NaN));
  assertEquals(111,ChartPinchZoom.visibleBars(111,270,0));
 }
}
