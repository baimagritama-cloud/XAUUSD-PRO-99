package com.xauusdpro99;
import org.junit.Test;
import static org.junit.Assert.*;

public class TimeframeTrendPaletteTest {
    private static int r(int c){return (c>>>16)&255;}
    private static int g(int c){return (c>>>8)&255;}
    private static int b(int c){return c&255;}
    @Test public void capitalizedBadgesDoNotChangeCanonicalAnalysis(){
        assertEquals("Bullish",TimeframeTrendPalette.from("bullish").badge);
        assertEquals("Bearish",TimeframeTrendPalette.from("bearish").badge);
        assertEquals("Sideways",TimeframeTrendPalette.from("sideways").badge);
        assertEquals("Belum pasti",TimeframeTrendPalette.from(null).badge);
        assertEquals("bullish",TimeframeTrendPalette.from("bullish").label);
        assertEquals("belum terkonfirmasi",TimeframeTrendPalette.from("unrecognized").label);
    }
    @Test public void bothGradientStopsFollowRegimeAndSelectionOnlyChangesOutline(){
        for(TimeframeTrendPalette p:TimeframeTrendPalette.values()){
            for(int color:new int[]{p.top,p.bottom}){
                switch(p){
                    case BULLISH:assertTrue(g(color)>r(color)&&g(color)>b(color));break;
                    case BEARISH:assertTrue(r(color)>g(color)&&r(color)>b(color));break;
                    case SIDEWAYS:assertTrue(r(color)>b(color)&&g(color)>b(color));break;
                    default:assertTrue(b(color)>r(color)&&b(color)>g(color));
                }
            }
            assertEquals(0xFFFFD740,p.border(true));
            assertEquals(p.edge,p.border(false));
        }
    }
}
