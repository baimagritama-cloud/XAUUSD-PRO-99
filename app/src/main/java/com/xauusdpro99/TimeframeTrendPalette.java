package com.xauusdpro99;

/** Visual palette only. Canonical analysis direction remains lowercase and unchanged. */
enum TimeframeTrendPalette {
    BULLISH("bullish","BULLISH","Bullish",0xFF56EF72,0xFF167A3C,0xFF0B3B21,0xFFDBFFE8),
    BEARISH("bearish","BEARISH","Bearish",0xFFFF657B,0xFFB82C42,0xFF581725,0xFFFFE5E8),
    SIDEWAYS("sideways","SIDEWAYS","Sideways",0xFFFFD166,0xFF785708,0xFF392A0B,0xFFFFEDB2),
    UNKNOWN("belum terkonfirmasi","MIXED","MIXED, belum terkonfirmasi",0xFF28A9FF,0xFF123D70,0xFF071D42,0xFFCCD6E5);

    final String label,badge,accessible;
    final int edge,top,bottom,badgeColor;
    TimeframeTrendPalette(String label,String badge,String accessible,int edge,int top,int bottom,int badgeColor){
        this.label=label;this.badge=badge;this.accessible=accessible;this.edge=edge;this.top=top;this.bottom=bottom;this.badgeColor=badgeColor;
    }
    static TimeframeTrendPalette from(String value){
        for(TimeframeTrendPalette palette:values())if(palette.label.equals(value))return palette;
        return UNKNOWN;
    }
    int border(boolean selected){return selected?0xFFFFD740:edge;}
}
