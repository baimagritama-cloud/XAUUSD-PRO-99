package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.*;
import java.util.*;

/** Read-only on-demand integration. Native archives and actually issued D1 rows must never be pooled. */
public final class RegimeAccuracyReplay {
    private RegimeAccuracyReplay(){}
    public static String predictionLabel(int d){return d==1?"BULLISH":d==-1?"BEARISH":d==2?"SIDEWAYS":"MIXED";}
    public static String actualLabel(int d){return d==1?"BULLISH":d==-1?"BEARISH":"SIDEWAYS";}
    public static int side(String s){return "BULLISH".equals(s)?1:"BEARISH".equals(s)?-1:("SIDEWAYS".equals(s)||"DOJI".equals(s))?2:0;}
    static List<Candle> prefix(List<Candle> bars,long origin){
        int lo=0,hi=bars.size();
        while(lo<hi){int mid=(lo+hi)>>>1;if(bars.get(mid).closeTimeMs()<=origin)lo=mid+1;else hi=mid;}
        return bars.subList(0,lo);
    }
    /** Archive snapshots in close-time order; higher context has a strictly earlier closed prefix. */
    static List<Candle> higher(Map<CandleTimeframe,List<Candle>> bars,CandleTimeframe tf,long origin){
        CandleTimeframe parent=tf.durationMs<CandleTimeframe.M15.durationMs?CandleTimeframe.M15:
            tf.durationMs<CandleTimeframe.H1.durationMs?CandleTimeframe.H1:
            tf.durationMs<CandleTimeframe.H4.durationMs?CandleTimeframe.H4:
            tf.durationMs<CandleTimeframe.D1.durationMs?CandleTimeframe.D1:null;
        return parent==null?Collections.emptyList():prefix(bars.getOrDefault(parent,Collections.emptyList()),origin);
    }
    public static String run(Map<CandleTimeframe,List<Candle>> nativeRows,long now){
        StringBuilder out=new StringBuilder("AUDIT AKURASI ADAPTIF — SHADOW / BUKAN SINYAL ENTRY\n")
            .append("Kondisi: tren, sideways, transisi/reversal, volatilitas ekstrem. Model tetap tidak diterapkan ke LIVE. ")
            .append("Prediksi arah berikutnya dibandingkan dengan arah candle terakhir pada kasus sama, bukan klaim mengalahkan mesin LIVE. ")
            .append("Arsip native MID mengasumsikan data tersedia pada close; receipt terlambat dihitung. Data EVTradeLabs BID tetap terpisah dalam audit transfer. ")
            .append("Batas range dari 14 candle sebelum origin (H8:11, H12:7); penolakan adalah bukti OHLC, bukan penyebab pasti atau urutan sentuh.\n")
            .append("Kalibrasi: 60% kronologis latih, 40% akhir uji; outcome latih harus selesai sebelum blok uji + jeda satu candle. ")
            .append("Bandingkan Brier dan reliabilitas pada kasus sama; cakupan dan akurasi terpisah; Prob. — bila n kurang.\n");
        PredictionErrorAudit.Builder errors=new PredictionErrorAudit.Builder(PredictionErrorAudit.Mode.MARKET_TIME_REPLAY);
        for(CandleTimeframe tf:CandleTimeframe.values()){
            if(Thread.currentThread().isInterrupted())throw new IllegalStateException("Audit interrupted");
            RegimeAdaptiveDirectionAudit.Report r=RegimeAdaptiveDirectionAudit.evaluate(tf,nativeRows.getOrDefault(tf,Collections.emptyList()),now);
            out.append("\n=== ").append(tf).append(" ===\n").append(r.render());
            String scope=tf+" ARCHIVE MID NEXT_CLOSE / window "+r.featureWindow;
            RegimeProbabilityCalibration.Builder cal=new RegimeProbabilityCalibration.Builder(now,tf.durationMs);
            cal.register(scope);
            add(r,cal,scope,errors,nativeRows,now,false);
            appendCalibration(out,cal,scope);
            int nonContiguous=0;
            for(RegimeAdaptiveDirectionAudit.Observation o:r.observations)if(o.outcome.openTimeMs!=o.issue)nonContiguous++;
            out.append("Bukti meleset: ").append(errors.timeframe(tf).detail())
                .append(" | pasangan arsip D1 Jumat–Minggu=").append(nonContiguous).append('\n');
        }
        out.append("\n=== D1 per jam: penelitian H1 horizon 0–23 (BUKAN rencana sesi D1) ===\n")
           .append("Setiap target memiliki lead tetap dan H1 lengkap; audit sesi D1 sebenarnya di bagian terpisah.\n");
        PredictionErrorAudit.Builder hourlyErrors=new PredictionErrorAudit.Builder(PredictionErrorAudit.Mode.MARKET_TIME_REPLAY);
        for(RegimeAdaptiveDirectionAudit.Report r:RegimeAdaptiveDirectionAudit.evaluateHourly(nativeRows.getOrDefault(CandleTimeframe.H1,Collections.emptyList()),now)){
            String scope="H1 ARCHIVE MID ROLLING lead "+r.horizon+"j / window "+r.featureWindow;
            out.append(r.render());
            RegimeProbabilityCalibration.Builder cal=new RegimeProbabilityCalibration.Builder(now,CandleTimeframe.H1.durationMs);
            cal.register(scope);
            add(r,cal,scope,hourlyErrors,nativeRows,now,true);
            appendCalibration(out,cal,scope);
            out.append("Bukti meleset: ").append(hourlyErrors.lead(r.horizon).detail()).append('\n');
        }
        return out.toString();
    }
    private static void add(RegimeAdaptiveDirectionAudit.Report r,RegimeProbabilityCalibration.Builder cal,String scope,
                            PredictionErrorAudit.Builder errors,Map<CandleTimeframe,List<Candle>> nativeRows,long now,boolean rolling){
        for(RegimeAdaptiveDirectionAudit.Observation o:r.observations){
            cal.add(scope,o.regime,o.outcome.openTimeMs,o.issue,o.expiry,o.settled,
                predictionLabel(o.direction),actualLabel(o.actual),o.probability);
            CandleTimeframe tf=rolling?CandleTimeframe.D1:r.timeframe;
            List<Candle> higher=higher(nativeRows,r.timeframe,o.issue);
            PredictionErrorAudit.Frozen f=PredictionErrorAudit.freeze(tf,rolling,r.prefix(o),o.direction,o.issue,
                o.outcome.openTimeMs,now,PredictionErrorAudit.Mode.MARKET_TIME_REPLAY,false,higher);
            errors.record(tf,rolling,rolling?r.horizon:0,o.issue,o.outcome.openTimeMs,f,o.outcome,now);
        }
    }
    static void appendCalibration(StringBuilder out,RegimeProbabilityCalibration.Builder cal,String scope){
        appendCalibration(out,cal.evaluate().get(scope));
    }
    static void appendCalibration(StringBuilder out,RegimeProbabilityCalibration.ScopeResult c){
        if(c==null){out.append("Kalibrasi: belum cukup sampel.\n");return;}
        out.append("Kalibrasi | latih=").append(c.trainRows).append(" | purge=").append(c.purgedRows).append(" | test: ")
            .append(c.overall.render()).append('\n').append("  ").append(c.overall.reliability()).append('\n');
        for(Map.Entry<MarketRegimeEngine.Regime,RegimeProbabilityCalibration.Metrics> e:c.byRegime.entrySet())
            out.append("  ").append(e.getKey()).append(" | ").append(e.getValue().render()).append(" | ").append(e.getValue().reliability()).append('\n');
    }
}
