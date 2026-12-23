package com.xauusdpro99;

/** Display-only color mapping: same category in every timeframe, never a signal. */
public final class IndicatorRowPalette {
    private static final java.util.regex.Pattern FRAME = java.util.regex.Pattern.compile("^(M1|M2|M3|M5|M15|M30|H1|H4|H8|H12|D1|W1) \\|.*");
    private IndicatorRowPalette() {}
    public static int colorForLine(String row) {
        if (row.startsWith("INDIKATOR") || row.startsWith("INDICATOR")) return 0xFFFFD166;
        if (row.startsWith("Nilai tersedia")) return 0xFFB5C8E3;
        if (row.startsWith("Snapshot candle:")) return 0xFFE0E9F7;
        // Gold headings, with separate high-contrast neon/pastel data rows.
        if (FRAME.matcher(row).matches()) return 0xFFFFD166;
        if (row.startsWith("RSI14=")) return 0xFF69DFFF;
        if (row.startsWith("EMA10/")) return 0xFFCDA0FF;
        if (row.startsWith("Tenkan/")) return 0xFF74F5DB;
        if (row.startsWith("ATR14=")) return 0xFFFFB482;
        if (row.startsWith("Pivot/")) return 0xFF91BAFF;
        if (row.startsWith("Swing S=")) return 0xFFFF9ED6;
        // Keep status text readable rather than implying a bullish/bearish signal.
        return 0xFFEAF2FF;
    }
}
