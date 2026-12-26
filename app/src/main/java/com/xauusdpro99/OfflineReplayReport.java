package com.xauusdpro99;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.prediction.CausalMarketReplay;
import com.xauusdpro99.data.prediction.HistoricalDirectionTransfer;
import java.io.File;
import java.util.*;

/** On-demand automated historical walk-forward, independent from notification replay and LIVE. */
final class OfflineReplayReport {
    private OfflineReplayReport(){}
    private static final String SOURCE="EVTradeLabs-local";
    static String run(Context context,long now){
        StringBuilder out=new StringBuilder("AUDIT REPLAY HISTORIS — BUKAN LIVE / BUKAN SIGNAL ENTRY\n")
            .append(CausalMarketReplay.SCOPE).append('\n')
            .append("Arah = penutupan candle berikutnya; cakupan = prediksi arah / origin eligible. ")
            .append("Akurasi = arah benar / arah terbit; baseline candle lalu diuji pada kasus arah yang sama. Shadow juga mencatat kandidat belum lolos tanpa mengaktifkannya. ")
            .append("Target hanya level swing yang diketahui ketika prediksi dibekukan, bukan semua target APK. ")
            .append("Sentuhan = high/low candle berikutnya (bukan urutan tick, waktu sentuh, atau eksekusi). ")
            .append("Riwayat arsip mengasumsikan OHLC tersedia pada close historis; bukan audit receipt aktual. ")
            .append("Waktu analisis replay lokal, bukan latensi LIVE/voice. ")
            .append("Maksimal ").append(CausalMarketReplay.MAX_ORIGINS).append(" origin terbaru per seri; ")
            .append("jendela maksimum ").append(CausalMarketReplay.WINDOW).append(" candle.\n")
            .append("Model kalibrasi saja: bukan prediksi M1 terlambat, jalur dua arah, D1 hourly, atau keseluruhan model LIVE.\n\n")
            .append("=== BiQuote native SQLite, arsip MID ===\n");
        if(!context.getDatabasePath("biquote_ohlc.db").isFile())out.append("Belum ada histori native.\n");
        else try(CandleStore nativeStore=new CandleStore(context)){
            for(CandleTimeframe tf:CandleTimeframe.values()){
                if(!tf.nativeSupported){out.append(tf).append(": seri native tidak didukung; tidak direka.\n");continue;}
                append(out,CausalMarketReplay.Source.NATIVE,tf,nativeStore.loadNative(tf,CausalMarketReplay.MAX_ROWS,now),now);
            }
        }catch(RuntimeException nativeFailure){
            if(Thread.currentThread().isInterrupted())throw nativeFailure;
            out.append("Arsip native gagal dibaca: ").append(nativeFailure.getClass().getSimpleName()).append('\n');
        }
        out.append("\n=== Kandidat EVTradeLabs (Dukascopy), arsip BID, terisolasi ===\n");
        File file=context.getDatabasePath("local_history_staging.db");
        if(!file.isFile())out.append("Belum ada histori kandidat.\n");
        else try(SQLiteDatabase db=SQLiteDatabase.openDatabase(file.getPath(),null,SQLiteDatabase.OPEN_READONLY)){
            for(CandleTimeframe tf:CandleTimeframe.values()){
                if(tf==CandleTimeframe.W1){out.append("W1: kalender mingguan belum terverifikasi; tidak diuji.\n");continue;}
                List<LocalHistoryCandidate.Bar> raw=LocalHistoryReadback.readClosed(db,SOURCE,
                    (int)(tf.durationMs/1000L),CausalMarketReplay.MAX_ROWS,now/1000L);
                List<Candle> bars=new ArrayList<>(raw.size());
                for(LocalHistoryCandidate.Bar b:raw)
                    bars.add(new Candle("XAUUSD",tf,Math.multiplyExact(b.timestamp,1000L),b.price(0),
                        b.price(1),b.price(2),b.price(3),0d,0L,false,"EVTradeLabs candidate BID",0L));
                append(out,CausalMarketReplay.Source.CANDIDATE_BID,tf,bars,now);
            }
        }catch(RuntimeException candidateFailure){
            if(Thread.currentThread().isInterrupted())throw candidateFailure;
            out.append("Arsip kandidat gagal dibaca: ").append(candidateFailure.getClass().getSimpleName()).append('\n');
        }
        appendTransfer(out,context,now);
        return out.append("\nTidak ada penggabungan BID/MID, perubahan sinyal atau klaim akurasi LIVE 60%.").toString();
    }
    private static void appendTransfer(StringBuilder out,Context context,long now){
        out.append("\n=== ANALISIS ARAH TAMBAHAN EVTRADELABS → BIQUOTE (SHADOW) ===\n")
            .append("Analog arah penutupan candle berikutnya (D1: pasangan arsip UTC Jumat-Minggu teramati, bukan jadwal resmi); pola ternormalisasi, bukan harga campuran. ")
            .append("Model gabungan: 2/3 native + maks 1/3 kandidat, masing-masing. ")
            .append("Hanya outcome yang telah tertutup pada origin; receipt historis yang terlambat dilaporkan. ")
            .append("Evaluasi retrospektif pada BiQuote, bukan sinyal atau probabilitas trading LIVE. ")
            .append("W1 dan D1 per jam tidak termasuk evaluasi ini. W1 kalender belum terverifikasi.\n");
        File nativeFile=context.getDatabasePath("biquote_ohlc.db");
        File candidateFile=context.getDatabasePath("local_history_staging.db");
        if(!nativeFile.isFile()||!candidateFile.isFile()){
            out.append("Histori dua sumber belum tersedia; tidak ada analisis transfer.\n");return;
        }
        try(CandleStore nativeStore=new CandleStore(context);
            SQLiteDatabase candidateDb=SQLiteDatabase.openDatabase(candidateFile.getPath(),null,SQLiteDatabase.OPEN_READONLY)){
            int cap=HistoricalDirectionTransfer.MAX_NATIVE;
            List<Candle> m1=null,h4=null;
            for(CandleTimeframe tf:CandleTimeframe.values()){
                if(Thread.currentThread().isInterrupted())throw new IllegalStateException("Transfer interrupted");
                if(tf==CandleTimeframe.W1){out.append("W1: tidak dievaluasi; kalender mingguan belum terverifikasi.\n");continue;}
                try{
                    List<Candle> nativeRows;
                    if(tf.nativeSupported)nativeRows=nativeStore.loadNative(tf,cap,now);
                    else if(tf.isAggregatedFromM1()){
                        int parts=(int)(tf.durationMs/CandleTimeframe.M1.durationMs);
                        if(m1==null)m1=nativeStore.loadNative(CandleTimeframe.M1,cap*3,now);
                        List<Candle> tail=m1.subList(Math.max(0,m1.size()-cap*parts),m1.size());
                        nativeRows=HistoricalDirectionTransfer.derive(tf,tail,now);
                    }else if(tf.isAggregatedFromH4()){
                        int parts=(int)(tf.durationMs/CandleTimeframe.H4.durationMs);
                        if(h4==null)h4=nativeStore.loadNative(CandleTimeframe.H4,cap*3,now);
                        List<Candle> tail=h4.subList(Math.max(0,h4.size()-cap*parts),h4.size());
                        nativeRows=HistoricalDirectionTransfer.derive(tf,tail,now);
                    }else continue;
                    List<LocalHistoryCandidate.Bar> raw=LocalHistoryReadback.readClosed(candidateDb,SOURCE,
                        (int)(tf.durationMs/1000L),HistoricalDirectionTransfer.MAX_CANDIDATE,now/1000L);
                    List<Candle> candidates=new ArrayList<>(raw.size());
                    for(LocalHistoryCandidate.Bar b:raw)
                        candidates.add(new Candle("XAUUSD",tf,Math.multiplyExact(b.timestamp,1000L),b.price(0),
                            b.price(1),b.price(2),b.price(3),0d,0L,false,HistoricalDirectionTransfer.CANDIDATE,0L));
                    out.append(HistoricalDirectionTransfer.evaluate(tf,nativeRows,candidates,now).render()).append('\n');
                }catch(IllegalArgumentException invalid){
                    out.append(tf).append(": audit transfer diblokir (arsip/kalender tidak valid).\n");
                }
            }
        }catch(RuntimeException failure){
            if(Thread.currentThread().isInterrupted())throw failure;
            out.append("Analisis transfer tidak tersedia: ").append(failure.getClass().getSimpleName()).append('\n');
        }
    }
    private static void append(StringBuilder out,CausalMarketReplay.Source src,CandleTimeframe tf,List<Candle> bars,long now){
        try{
            out.append(CausalMarketReplay.evaluate(src,tf,bars,now).render()).append('\n');
        }catch(IllegalArgumentException badArchive){
            out.append(tf).append(": arsip tidak valid / audit diblokir.\n");
        }
    }
}
