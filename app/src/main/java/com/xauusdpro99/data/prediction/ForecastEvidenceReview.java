package com.xauusdpro99.data.prediction;

import java.util.*;

/** Explanations use only information frozen with the issued forecast; no reconstructed attribution. */
final class ForecastEvidenceReview {
    private ForecastEvidenceReview(){}
    private static String probability(String p){
        return p==null||p.trim().isEmpty()?"Prob. —":p;
    }
    private static String summary(Collection<String> values){return values.isEmpty()?"tidak tercatat":String.join(", ",values);}
    static String rules(String direction,String model,String evidence,String p){
        Set<String> support=new LinkedHashSet<>(),weak=new LinkedHashSet<>(),context=new LinkedHashSet<>();
        Set<String> unknown=new LinkedHashSet<>(Arrays.asList("OHLC 3 candle","ema/ADX/DI","RSI/momentum","struktur","pola candle","suplai/demand"));
        String side=direction==null?"":direction.toLowerCase(Locale.ROOT);
        if(evidence!=null)for(String note:evidence.split(";")){
            note=note.trim();
            // These exact tokens correspond to the actual rule vote used at issuance.
            for(String name:new ArrayList<>(unknown)){
                if(note.equals(name+" bullish")||note.equals(name+" bearish")){
                    unknown.remove(name);
                    if(note.endsWith(" "+side))support.add(name);
                    else if("bullish".equals(side)||"bearish".equals(side))weak.add(name+" ("+note.substring(name.length()+1)+")");
                    else context.add(note);
                }
            }
            // Higher context is shown separately, not counted as an independent extra vote.
            if(note.matches("(H1|H4|D1|W1)(/(H1|H4|D1|W1))? (bullish|bearish|belum terkonfirmasi)(, (H4|D1|W1) (bullish|bearish|belum terkonfirmasi))?"))
                context.add(note);
            if(note.equals("dua atau lebih doji dan ADX lemah")||note.equals("tidak memberi prediksi arah"))context.add(note);
        }
        boolean directional="bullish".equals(side)||"bearish".equals(side);
        return "Dasar prediksi tersimpan ["+(model==null?"model tidak tercatat":model)+"]: "+
                (directional?"searah: "+summary(support)+"; berlawanan: "+summary(weak)+".":"tidak ada arah naik/turun yang dapat dinilai.")+
                "\nKonteks: "+summary(context)+". Tidak ada vote arah yang tercatat: "+summary(unknown)+
                " (tidak berarti indikator pasti netral)."+("CAL_V1_WALK_FORWARD".equals(model)?" Model analog menentukan arah; vote aturan di atas hanya konteks, bukan atribusi penyebab model analog.":"")+
                "\n"+probability(p)+"; frekuensi historis, bukan kepastian atau peluang profit.";
    }
    static String m1(String code,String probability){
        String basis;
        if(code==null)basis="faktor awal tidak tersimpan";
        else switch(code){
            case "BULLISH_REJECTION":case "BEARISH_REJECTION":basis="penolakan level pada candle tertutup";break;
            case "BULLISH_BREAKOUT":case "BEARISH_BREAKOUT":basis="breakout pola candle tertutup";break;
            case "CALIBRATED_CLOSED_OHLC":basis="model analog OHLC tertutup yang lolos audit kausal";break;
            case "MOMENTUM":basis="momentum pada saat evaluasi";break;
            case "CONFLICT":basis="konflik momentum dengan pola tertutup; arah ditahan";break;
            case "CALIBRATED_LIVE_VETO":case "CLOSED_SETUP_LIVE_VETO":basis="harga LIVE membatalkan kelayakan arah";break;
            case "CONSOLIDATION":basis="konsolidasi";break;
            case "PREVIEW_PROVISIONAL":basis="preview sementara sebelum close; bukan prediksi terkunci";break;
            default:basis="faktor awal tidak tersedia atau tidak dikenal";
        }
        return "Dasar M1: "+basis+". Faktor pendukung/pelemah lain tidak dicatat; tidak diasumsikan. "+probability(probability)+" (frekuensi historis).";
    }
    static String hourly(double analogSupport,int analogs,double hit,double baseline,int n,double error,double baselineError){
        return String.format(Locale.US,"Dasar D1 per jam: dukungan analog %s (n=%d); uji arah kronologis %s (n=%d), pembanding %s. MAE model/pembanding = %s/%s ATR. %s. Faktor kontribusi individual tidak tercatat; bukan jaminan harga atau peluang profit.",
            fraction(analogSupport),Math.max(0,analogs),fraction(hit),Math.max(0,n),fraction(baseline),number(error),number(baselineError),
            n<30?"Sampel uji <30, belum mantap":!Double.isFinite(hit)||!Double.isFinite(baseline)||!Double.isFinite(error)||!Double.isFinite(baselineError)?"Data pembanding belum lengkap":hit>baseline&&error<=baselineError?"Hasil uji mendukung relatif pembanding":"Hasil uji tidak unggul pada kedua kriteria");
    }
    private static String fraction(double value){return Double.isFinite(value)&&value>=0&&value<=1?String.format(Locale.US,"%.1f%%",100*value):"—";}
    private static String number(double value){return Double.isFinite(value)&&value>=0?String.format(Locale.US,"%.3f",value):"—";}
}
