package com.xauusdpro99;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class NewsParagraphPaletteTest {
    @Test public void dashboardAndFifteenEventsAreDistinctAndReadable(){
        Set<Integer> colors=new HashSet<>();
        double background=luminance(0xFF080F1D);
        for(int i=0;i<=16;i++){
            int color=NewsParagraphPalette.colorForParagraph(i);
            assertTrue("Unique paragraph "+i,colors.add(color));
            assertTrue("Readable contrast "+i,(luminance(color)+0.05)/(background+0.05)>=4.5);
        }
        for(int i=1;i<=50;i++)assertNotEquals(NewsParagraphPalette.colorForParagraph(i-1),NewsParagraphPalette.colorForParagraph(i));
    }
    @Test public void fullParagraphsRetainAllTextIncludingWrappedFieldsAndUnavailableStatus(){
        String header="ECONOMIC NEWS DASHBOARD\nSTATUS: LIVE\n",first="Event 1\nRisk: HIGH\nActual: DATA UNAVAILABLE\n",second="Event 2\nForecast: 2%\n";
        String text=header+NewsParagraphPalette.SEPARATOR+first+NewsParagraphPalette.SEPARATOR+second;
        List<Integer> starts=NewsParagraphPalette.paragraphStarts(text);
        assertEquals(3,starts.size());
        assertEquals(header,text.substring(starts.get(0),starts.get(1)));
        assertEquals(NewsParagraphPalette.SEPARATOR+first,text.substring(starts.get(1),starts.get(2)));
        assertEquals(NewsParagraphPalette.SEPARATOR+second,text.substring(starts.get(2)));
        assertEquals(Collections.singletonList(0),NewsParagraphPalette.paragraphStarts("DATA UNAVAILABLE"));
        assertTrue(NewsParagraphPalette.paragraphStarts("").isEmpty());
    }
    private static double luminance(int c){
        return 0.2126*linear((c>>16)&255)+0.7152*linear((c>>8)&255)+0.0722*linear(c&255);
    }
    private static double linear(int component){
        double v=component/255.0;
        return v<=0.04045?v/12.92:Math.pow((v+0.055)/1.055,2.4);
    }
}
