package com.xauusdpro99;
import org.junit.Test;
import static org.junit.Assert.*;

public class TimeframeTrendPaletteTest {
    private static int r(int c){return (c>>>16)&255;}
    private static int g(int c){return (c>>>8)&255;}
    private static int b(int c){return c&255;}
    @Test public void uppercaseBadgesDoNotChangeCanonicalAnalysis(){
        assertEquals("BULLISH",TimeframeTrendPalette.from("bullish").badge);
        assertEquals("BEARISH",TimeframeTrendPalette.from("bearish").badge);
        assertEquals("SIDEWAYS",TimeframeTrendPalette.from("sideways").badge);
        assertEquals("MIXED",TimeframeTrendPalette.from(null).badge);
        assertEquals("bullish",TimeframeTrendPalette.from("bullish").label);
        assertEquals("belum terkonfirmasi",TimeframeTrendPalette.from("unrecognized").label);
        assertEquals("MIXED, belum terkonfirmasi",TimeframeTrendPalette.from(null).accessible);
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
