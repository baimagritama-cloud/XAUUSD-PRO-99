package com.xauusdpro99;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Presentation only: keep every source line, grouping and coloring related explanations. */
final class MarketChatPresentation {
    private MarketChatPresentation(){}
    enum Tone {
        LIVE(0xFF83E6FF), FRAME(0xFFFFD67F), STATUS(0xFFB6D7FF),
        STRUCTURE(0xFF8FE6DA), INDICATOR(0xFFE0C4FF), LEVELS(0xFFFFE1A1),
        CONTEXT(0xFFBBD4FF), SUPPLY(0xFFFFA8AF), DEMAND(0xFF9DE9CD),
        EVENT(0xFFF8C6AE), PREDICTION(0xFFFFD67F), BULL(0xFF9EF5B4),
        BEAR(0xFFFFABB5), RISE(0xFF9EF5B4), FALL(0xFFFFABB5),
        TIME(0xFFB9DAFC), INVALIDATION(0xFFFFD497), HOURLY(0xFF8DE7FF),
        NOTICE(0xFFFFDAAC), BODY(0xFFEAF2FF);
        final int color;
        Tone(int color){this.color=color;}
    }
    static final int[] HOURS={0xFF83E6FF,0xFFE0C4FF,0xFF9DE9CD,0xFFFFD67F,0xFFFFABB5,0xFFB6D7FF};
    static final class Paragraph {
        final Tone tone;
        final String title;
        final int color;
        final StringBuilder text=new StringBuilder();
        Paragraph(Tone tone,String title,int color){this.tone=tone;this.title=title;this.color=color;}
        void add(String line){if(text.length()>0)text.append('\n');text.append(line);}
    }
    private static final Pattern HOUR=Pattern.compile("^\\d{2}:\\d{2}\\s*[-–—]\\s*\\d{2}:\\d{2}.*");
    static List<Paragraph> paragraphs(String report){
        ArrayList<Paragraph> result=new ArrayList<>();
        if(report==null||report.isEmpty())return result;
        Paragraph current=null; boolean hourly=false;int hour=0;
        for(String line:report.split("\\n",-1)){
            if(line.trim().isEmpty()){current=null;continue;}
            Tone kind=classify(line);
            boolean explicit=kind!=Tone.BODY;
            if(!explicit&&current!=null&&current.tone==Tone.FRAME)kind=Tone.STATUS;
            if(kind==Tone.HOURLY)hourly=true;
            boolean row=hourly&&HOUR.matcher(line).matches();
            if(hourly&&kind==Tone.BODY)kind=Tone.HOURLY;
            if(kind==Tone.BODY&&current!=null)kind=current.tone;
            boolean boundary=(explicit&&(kind==Tone.FRAME||kind==Tone.RISE||kind==Tone.FALL
                ||kind==Tone.INVALIDATION||kind==Tone.PREDICTION||kind==Tone.BULL||kind==Tone.BEAR
                ||kind==Tone.NOTICE))||row||line.startsWith("PREDIKSI D1 PER JAM");
            if(current==null||current.tone!=kind||boundary){
                String title=title(kind,line);
                int color=row?HOURS[hour++%HOURS.length]:kind.color;
                current=new Paragraph(kind,title,color);result.add(current);
            }
            current.add(line);
        }
        return result;
    }
    /** Summary is a projection of the same answer, not a second forecast.
     * Omit only identified technical detail; unrecognized/warning text is never lost. */
    static String compact(String report){
        if(report==null||!report.startsWith("XAUUSD • SNAPSHOT"))return report;
        StringBuilder out=new StringBuilder();
        boolean hourly=false;
        for(String line:report.split("\\n",-1)){
            if(line.startsWith("PREDIKSI D1 PER JAM"))hourly=true;
            if(line.startsWith("Sumber BiQuote")||line.startsWith("OHLC terakhir")
                    ||line.startsWith("RSI14")||line.startsWith("EMA10/20/50/100/200:")
                    ||line.startsWith("Ichimoku Tenkan/Kijun:")||line.startsWith("Pivot harian")
                    ||line.startsWith("Pola ")||line.startsWith("Uji model alternatif:")
                    ||line.startsWith("Model:")||(hourly&&line.startsWith("Rentang close P10–P90:")))continue;
            if(out.length()>0)out.append('\n');
            out.append(line);
        }
        return out.toString().trim();
    }
    private static Tone classify(String line){
        if(line.startsWith("XAUUSD • SNAPSHOT")||line.startsWith("Mid ")||line.startsWith("Sumber BiQuote"))return Tone.LIVE;
        if(line.startsWith("━━ "))return Tone.FRAME;
        if(line.startsWith("Close terakhir:")||line.startsWith("Evaluasi close candle berikut:")||line.startsWith("LIVE •")||line.startsWith("Data analisis belum tersedia"))return Tone.STATUS;
        if(line.startsWith("OHLC terakhir")||line.startsWith("Struktur")||line.startsWith("Regime:")||line.startsWith("Pola "))return Tone.STRUCTURE;
        if(line.startsWith("RSI14")||line.startsWith("EMA10")||line.startsWith("Ichimoku")||line.startsWith("ATR14")||line.startsWith("Indikator"))return Tone.INDICATOR;
        if(line.startsWith("Pivot harian")||line.startsWith("Support terdekat"))return Tone.LEVELS;
        if(line.startsWith("Konteks H1")||line.startsWith("Uji model alternatif"))return Tone.CONTEXT;
        if(line.startsWith("Supply terdekat:"))return Tone.SUPPLY;
        if(line.startsWith("Demand terdekat:"))return Tone.DEMAND;
        if(line.startsWith("Peristiwa zona"))return Tone.EVENT;
        if(line.startsWith("Potensi dini M5 BULLISH"))return Tone.BULL;
        if(line.startsWith("Potensi dini M5 BEARISH"))return Tone.BEAR;
        if(line.startsWith("Bukti dini M5"))return Tone.STRUCTURE;
        if(line.startsWith("Audit dini M5"))return Tone.CONTEXT;
        if(line.startsWith("Waktu dini M5"))return Tone.TIME;
        if(line.startsWith("Prediksi ")){
            int colon=line.indexOf(':');
            String direction=colon<0?"":line.substring(colon+1).trim().toUpperCase(Locale.ROOT);
            if((direction.startsWith("BULLISH")||direction.startsWith("POTENSI BULLISH")))return Tone.BULL;
            if((direction.startsWith("BEARISH")||direction.startsWith("POTENSI BEARISH")))return Tone.BEAR;
            return Tone.PREDICTION;
        }
        if(line.startsWith("NAIK:"))return Tone.RISE;
        if(line.startsWith("TURUN:"))return Tone.FALL;
        if(line.startsWith("Waktu breakout:")||line.startsWith("Waktu sentuhan target"))return Tone.TIME;
        if(line.startsWith("Invalidasi skenario:"))return Tone.INVALIDATION;
        if(line.startsWith("PREDIKSI D1 PER JAM"))return Tone.HOURLY;
        if(line.startsWith("Estimasi berdasarkan")||line.startsWith("DATA LIVE BELUM VALID"))return Tone.NOTICE;
        return Tone.BODY;
    }
    private static String title(Tone tone,String first){
        switch(tone){
            case STATUS:return "STATUS DATA & TREN";
            case STRUCTURE:return "STRUKTUR & CANDLE";
            case INDICATOR:return "INDIKATOR TEKNIKAL";
            case LEVELS:return "LEVEL HARGA";
            case CONTEXT:return "KONTEKS & AUDIT MODEL";
            case TIME:return "PERKIRAAN WAKTU";
            default:return "";
        }
    }
}
