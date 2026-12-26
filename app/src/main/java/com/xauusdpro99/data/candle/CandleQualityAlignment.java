package com.xauusdpro99.data.candle;

import com.xauusdpro99.data.indicator.IndicatorEngine;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Read-only diagnostic for the same immutable closed-candle cohort passed to technical analysis.
 * A gap is a missing UTC bucket between observed bars, NOT proof that the market was trading.
 * This does not ingest/repair data or grant permission to publish any trading signal.
 */
public final class CandleQualityAlignment {
    private CandleQualityAlignment() {}

    public enum Freshness { CURRENT_CLOSED, LATE_OR_SESSION, STALE, UNAVAILABLE, INVALID }
    public enum Direction { BULLISH, BEARISH, SIDEWAYS, MIXED, UNAVAILABLE }
    public enum Relation { SELARAS, KONFLIK, NETRAL, CAMPURAN, MENUNGGU, REFERENSI }

    public static final class Quality {
        public final CandleTimeframe tf;
        public final CandleEngine.DataKind kind;
        public final CandleEngine.SourceStatus sourceStatus;
        public final Freshness freshness;
        public final int validBars, invalidBars, rejectedLastResponse, gapIntervals;
        public final long unconfirmedSlots, lastCloseAgeMs, responseAgeMs;
        public final boolean depthShort;
        private final Candle last;

        private Quality(CandleTimeframe tf, CandleEngine.DataKind kind,
                        CandleEngine.SourceStatus sourceStatus, Freshness freshness,
                        int validBars, int invalidBars, int rejectedLastResponse,
                        int gapIntervals, long unconfirmedSlots, long lastCloseAgeMs,
                        long responseAgeMs, Candle last) {
            this.tf=tf; this.kind=kind; this.sourceStatus=sourceStatus; this.freshness=freshness;
            this.validBars=validBars; this.invalidBars=invalidBars;
            this.rejectedLastResponse=rejectedLastResponse; this.gapIntervals=gapIntervals;
            this.unconfirmedSlots=unconfirmedSlots; this.lastCloseAgeMs=lastCloseAgeMs;
            this.responseAgeMs=responseAgeMs; this.last=last;
            this.depthShort=validBars<CandleEngine.RETAIN_CLOSED;
        }
    }

    public static final class Row {
        public final Quality quality;
        public final Direction direction;
        public final Relation h1, h4;
        private Row(Quality quality, Direction direction, Relation h1, Relation h4) {
            this.quality=quality; this.direction=direction; this.h1=h1; this.h4=h4;
        }
    }

    public static final class Report {
        public final long evaluatedAtMs;
        public final Map<CandleTimeframe,Row> rows;
        private Report(long evaluatedAtMs, EnumMap<CandleTimeframe,Row> rows) {
            this.evaluatedAtMs=evaluatedAtMs;
            this.rows=Collections.unmodifiableMap(new EnumMap<>(rows));
        }

        public String render() {
            StringBuilder out=new StringBuilder("\nAUDIT KUALITAS OHLC — diagnosis, bukan status harga LIVE\n")
                    .append("Snapshot: ").append(evaluatedAtMs).append(" (epoch ms)\n")
                    .append("Gap = selang bucket tak teramati; bisa jeda sesi/libur, bukan bukti candle hilang.\n");
            for(CandleTimeframe tf:CandleTimeframe.values()){
                Quality q=rows.get(tf).quality;
                out.append(tf).append(" | ").append(q.kind).append(" | ").append(freshnessText(q.freshness))
                        .append(" | candle=").append(q.validBars).append("/").append(CandleEngine.RETAIN_CLOSED)
                        .append(q.depthShort?" (KURANG)":" (PENUH)")
                        .append(" | close age=").append(age(q.lastCloseAgeMs))
                        .append(" | respons age=").append(age(q.responseAgeMs))
                        .append(" | gap=").append(q.gapIntervals)
                        .append(" (").append(q.unconfirmedSlots).append(" slot belum terkonfirmasi)")
                        .append(" | invalid=").append(q.invalidBars)
                        .append(" | ditolak respons terakhir=").append(q.rejectedLastResponse).append("\n");
            }
            out.append("\nMATRIKS KESELARASAN 12 TIMEFRAME — indikasi teknikal candle tertutup\n")
                    .append("Minimal 50 candle valid, ADX14, DI, EMA20/50 dan arah indikator. Bukan prediksi atau BUY/SELL.\n")
                    .append("TF | ARAH | vs H1 | vs H4\n");
            for(CandleTimeframe tf:CandleTimeframe.values()){
                Row row=rows.get(tf);
                out.append(tf).append(" | ").append(row.direction).append(" | ")
                        .append(row.h1).append(" | ").append(row.h4).append("\n");
            }
            return out.toString();
        }
    }

    private static String freshnessText(Freshness f) {
        switch(f){
            case CURRENT_CLOSED: return "CANDLE TERKINI";
            case LATE_OR_SESSION: return "CLOSE TERTUNDA / JEDA SESI?";
            case STALE: return "STALE";
            case INVALID: return "DATA TIDAK VALID";
            default: return "BELUM TERSEDIA";
        }
    }
    private static String age(long ageMs){return ageMs<0?"--":(ageMs/1000L)+"s";}

    private static boolean validSource(Candle bar, CandleTimeframe tf) {
        if(tf.nativeSupported) return "BiQuote OHLC REST".equals(bar.source)
                ||"BiQuote OHLC SQLite".equals(bar.source);
        if(tf.isAggregatedFromM1()) return "AGGREGATED dari BiQuote M1".equals(bar.source);
        if(tf.isAggregatedFromH4()) return "AGGREGATED dari BiQuote H4".equals(bar.source);
        return tf==CandleTimeframe.W1 && "AGGREGATED D1 Minggu-Jumat UTC (historical)".equals(bar.source);
    }

    /** Guard again at the audit boundary. No candidate-source label is accepted. */
    public static Quality inspect(CandleTimeframe tf, CandleEngine.Snapshot snapshot, long nowMs) {
        CandleEngine.DataKind kind=snapshot==null?CandleEngine.DataKind.UNAVAILABLE:snapshot.kind;
        CandleEngine.SourceStatus status=snapshot==null?CandleEngine.SourceStatus.UNAVAILABLE:snapshot.sourceStatus;
        boolean kindMismatch=snapshot!=null && (snapshot.timeframe!=tf
                || (kind!=CandleEngine.DataKind.UNAVAILABLE
                && kind!=(tf.nativeSupported?CandleEngine.DataKind.NATIVE:CandleEngine.DataKind.AGGREGATED)));
        Candle last=null;
        int valid=0, invalid=0, gaps=0;
        long slots=0, response=snapshot==null?0:snapshot.lastResponseAtMs;
        long responseAge=response>0 && response<=nowMs?nowMs-response:-1L;
        if(snapshot!=null) for(Candle b:snapshot.closed){
            if(kindMismatch || b==null || b.timeframe!=tf || b.isOpen || !CandleEngine.isValid(b,nowMs)
                    || !validSource(b,tf) || b.receivedAtMs<b.closeTimeMs() || b.receivedAtMs>nowMs
                    || (last!=null && b.openTimeMs<=last.openTimeMs)){
                invalid++;
                continue;
            }
            if(last!=null){
                long difference=b.openTimeMs-last.openTimeMs;
                if(difference>tf.durationMs){
                    gaps++;
                    slots+=difference/tf.durationMs-1L;
                }
            }
            last=b; valid++;
        }
        long closeAge=last==null?-1L:nowMs-last.closeTimeMs();
        Freshness freshness;
        long limit=Math.max(120_000L,tf.durationMs*2L);
        if(kindMismatch || invalid>0 || response>nowMs) freshness=Freshness.INVALID;
        else if(valid==0 || status==CandleEngine.SourceStatus.UNAVAILABLE
                || kind==CandleEngine.DataKind.UNAVAILABLE) freshness=Freshness.UNAVAILABLE;
        else if(tf==CandleTimeframe.W1 || status!=CandleEngine.SourceStatus.LIVE
                || responseAge<0 || responseAge>limit) freshness=Freshness.STALE;
        else if(closeAge>=tf.durationMs || response<last.closeTimeMs())
            freshness=Freshness.LATE_OR_SESSION;
        else freshness=Freshness.CURRENT_CLOSED;
        return new Quality(tf,kind,status,freshness,valid,invalid,snapshot==null?0:snapshot.rejectedCount,
                gaps,slots,closeAge,responseAge,last);
    }

    private static boolean finite(Double v){return v!=null && Double.isFinite(v);}
    private static Direction classify(Quality q,IndicatorEngine.Result r,long nowMs){
        if(q.freshness!=Freshness.CURRENT_CLOSED || q.validBars<50 || q.last==null || r==null
                || r.updatedAtMs!=nowMs || r.closedBars!=q.validBars || !q.tf.name().equals(r.timeframe)
                || (r.validity!=IndicatorEngine.Validity.LIVE && r.validity!=IndicatorEngine.Validity.NOT_ENOUGH_DATA)
                || !finite(r.adx14) || !finite(r.plusDi14) || !finite(r.minusDi14)
                || !finite(r.ema20) || !finite(r.ema50)) return Direction.UNAVAILABLE;
        if(r.adx14<20d) return Direction.SIDEWAYS;
        if(r.bias==IndicatorEngine.Bias.BULLISH && r.plusDi14>r.minusDi14
                && r.ema20>r.ema50 && q.last.close>r.ema20) return Direction.BULLISH;
        if(r.bias==IndicatorEngine.Bias.BEARISH && r.minusDi14>r.plusDi14
                && r.ema20<r.ema50 && q.last.close<r.ema20) return Direction.BEARISH;
        return Direction.MIXED;
    }

    private static Relation compare(CandleTimeframe current,CandleTimeframe reference,
                                    Direction a,Direction b){
        if(a==Direction.UNAVAILABLE || b==Direction.UNAVAILABLE) return Relation.MENUNGGU;
        if(current==reference) return Relation.REFERENSI;
        if(a==Direction.MIXED || b==Direction.MIXED) return Relation.CAMPURAN;
        if(a==Direction.SIDEWAYS || b==Direction.SIDEWAYS) return Relation.NETRAL;
        return a==b?Relation.SELARAS:Relation.KONFLIK;
    }

    /** Call with indicator results calculated for these exact snapshots at nowMs, not chart-only fallback. */
    public static Report audit(Map<CandleTimeframe,CandleEngine.Snapshot> snapshots,
                               Map<CandleTimeframe,IndicatorEngine.Result> indicators,long nowMs){
        EnumMap<CandleTimeframe,Quality> quality=new EnumMap<>(CandleTimeframe.class);
        EnumMap<CandleTimeframe,Direction> directions=new EnumMap<>(CandleTimeframe.class);
        EnumMap<CandleTimeframe,Row> rows=new EnumMap<>(CandleTimeframe.class);
        for(CandleTimeframe tf:CandleTimeframe.values()){
            Quality q=inspect(tf,snapshots==null?null:snapshots.get(tf),nowMs);
            quality.put(tf,q);
            directions.put(tf,classify(q,indicators==null?null:indicators.get(tf),nowMs));
        }
        for(CandleTimeframe tf:CandleTimeframe.values()){
            Direction a=directions.get(tf);
            rows.put(tf,new Row(quality.get(tf),a,compare(tf,CandleTimeframe.H1,a,directions.get(CandleTimeframe.H1)),
                    compare(tf,CandleTimeframe.H4,a,directions.get(CandleTimeframe.H4))));
        }
        return new Report(nowMs,rows);
    }
}
