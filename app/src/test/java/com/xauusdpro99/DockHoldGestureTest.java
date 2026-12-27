package com.xauusdpro99;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
public class DockHoldGestureTest {
    @Test public void earlySwipeRemainsScrollEvenWhenProcessedLate(){
        assertEquals(DockHoldGesture.Decision.SCROLL,DockHoldGesture.classify(1000,1110,500,32,0,8));
    }
    @Test public void slightMotionBeforeTimeoutWaits(){
        assertEquals(DockHoldGesture.Decision.WAIT,DockHoldGesture.classify(1000,1300,500,2,3,8));
    }
    @Test public void firstMotionAfterHoldCanTravelPastSlop(){
        assertEquals(DockHoldGesture.Decision.HOLD,DockHoldGesture.classify(1000,1500,500,120,0,8));
    }
    @Test public void lateStationaryEventArmsHoldWithoutMovingMenu(){
        assertEquals(DockHoldGesture.Decision.HOLD,DockHoldGesture.classify(1000,1800,500,0,0,8));
    }
}
