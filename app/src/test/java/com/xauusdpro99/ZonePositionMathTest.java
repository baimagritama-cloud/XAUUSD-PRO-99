package com.xauusdpro99;

import org.junit.Test;
import static org.junit.Assert.*;

public class ZonePositionMathTest {
    @Test public void footerColorFollowsConfirmedDirectionOnly() {
        assertEquals(0xFF56EF72, ZonePositionMath.footerColor(true,true,"bullish"));
        assertEquals(0xFFFF657B, ZonePositionMath.footerColor(true,true,"bearish"));
        assertEquals(0xFFFFD166, ZonePositionMath.footerColor(true,true,"sideways"));
        assertEquals(0xFFFFD166, ZonePositionMath.footerColor(true,true,"belum terkonfirmasi"));
        assertEquals(0xFFFFD166, ZonePositionMath.footerColor(true,true,null));
        assertEquals(0xFFFFD166, ZonePositionMath.footerColor(false,true,"bullish"));
        assertEquals(0xFFFFD166, ZonePositionMath.footerColor(false,true,"bearish"));
        assertEquals(0xFFFFD166, ZonePositionMath.footerColor(true,false,"bullish"));
    }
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
    @Test public void nearestAcrossTimeframesAndTypes() {
        ZonePositionMath.Nearest<String> n=new ZonePositionMath.Nearest<>();
        n.consider("H4 supply",true,ZonePositionMath.distance(100,110,120));
        n.consider("M1 demand",false,ZonePositionMath.distance(100,90,97));
        n.consider("D1 supply",true,ZonePositionMath.distance(100,102,130));
        n.consider("W1 demand",false,ZonePositionMath.distance(100,80,99));
        n.consider("M5 supply",true,ZonePositionMath.distance(100,105,106));
        assertEquals("D1 supply",n.supply);
        assertEquals("W1 demand",n.demand);
        assertEquals(2,n.supplyDistance,0);
        assertEquals(1,n.demandDistance,0);
    }
    @Test public void nearestEmptyInvalidTieAndInside() {
        ZonePositionMath.Nearest<String> n=new ZonePositionMath.Nearest<>();
        n.consider("invalid",true,Double.NaN);
        n.consider("negative",false,-1);
        assertNull(n.supply);assertNull(n.demand);
        n.consider("first",true,2);n.consider("tie",true,2);
        assertEquals("first",n.supply);
        n.consider("inside",true,0);n.consider("farther",true,1);
        assertEquals("inside",n.supply);assertEquals(0,n.supplyDistance,0);
        assertNull(n.demand);
    }
}
