package com.xauusdpro99;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.HashSet;
import java.util.Set;

public class IndicatorRowPaletteTest {
    @Test public void eachLogicalDataRowHasDistinctReadableColorAcrossTimeframes(){
        String[] rows={"M1 | LIVE — lengkap", "RSI14=47", "EMA10/20/50/100/200=1",
                "Tenkan/Kijun/SpanA/SpanB=2", "ATR14=3", "Pivot/R1/R2/R3/S1/S2/S3=4",
                "Swing S=[1] R=[2]", "LIVE — lengkap"};
        Set<Integer> colors=new HashSet<>();
        double background=luminance(0xFF080F1D);
        for(String row:rows){
            int color=IndicatorRowPalette.colorForLine(row);
            assertTrue("Distinct color for "+row,colors.add(color));
            assertTrue("Readable contrast for "+row,(luminance(color)+0.05)/(background+0.05)>=4.5);
        }
        for(String tf:new String[]{"M1","M2","M3","M5","M15","M30","H1","H4","H8","H12","D1","W1"})
            assertEquals(IndicatorRowPalette.colorForLine(rows[0]), IndicatorRowPalette.colorForLine(tf+" | DATA BELUM LENGKAP"));
        assertEquals(IndicatorRowPalette.colorForLine("LIVE — lengkap"),IndicatorRowPalette.colorForLine("HISTORIS — bukan sinyal LIVE"));
        assertEquals(IndicatorRowPalette.colorForLine("LIVE — lengkap"),IndicatorRowPalette.colorForLine("DATA BELUM LENGKAP"));
    }
    private static double luminance(int c){
        return 0.2126*linear((c>>16)&255)+0.7152*linear((c>>8)&255)+0.0722*linear(c&255);
    }
    private static double linear(int component){
        double v=component/255.0;
        return v<=0.04045?v/12.92:Math.pow((v+0.055)/1.055,2.4);
    }
}
