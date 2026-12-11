package com.xauusdpro99;

import org.junit.Test;
import static org.junit.Assert.*;

public class ZonePositionMathTest {
    @Test public void inclusiveBoundariesAndInterior() {
        assertEquals(0, ZonePositionMath.distance(100,100,110),0);
        assertEquals(0, ZonePositionMath.distance(110,100,110),0);
        assertEquals(0, ZonePositionMath.distance(105,100,110),0);
        assertEquals(0, ZonePositionMath.distance(100,100,100),0);
    }
    @Test public void outsideAndNearestDistance() {
        assertEquals(2, ZonePositionMath.distance(98,100,110),0);
        assertEquals(3, ZonePositionMath.distance(113,100,110),0);
        assertEquals(2, Math.min(ZonePositionMath.distance(98,100,110),ZonePositionMath.distance(98,80,90)),0);
    }
    @Test public void invalidInputs() {
        assertTrue(Double.isNaN(ZonePositionMath.distance(100,110,100)));
        assertTrue(Double.isNaN(ZonePositionMath.distance(Double.NaN,100,110)));
        assertTrue(Double.isNaN(ZonePositionMath.distance(100,Double.NEGATIVE_INFINITY,110)));
        assertTrue(Double.isNaN(ZonePositionMath.distance(100,100,Double.POSITIVE_INFINITY)));
        assertTrue(Double.isNaN(ZonePositionMath.distance(0,100,110)));
    }
}
