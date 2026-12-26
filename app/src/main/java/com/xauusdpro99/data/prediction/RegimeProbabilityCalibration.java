package com.xauusdpro99.data.prediction;

import java.util.*;

/**
 * Frozen, read-only calibration experiment for the probability of the issued
 * class matching its exact settled outcome. It is NOT a trade probability.
 * Caller must use a scope containing timeframe, source/evidence mode, model
 * version, outcome definition and forecast horizon (including D1 hourly lead).
 * A market-time retrospective replay and recorded LIVE must be separate scopes.
 * No probabilities here are published to the production forecast or entry gate.
 */
public final class RegimeProbabilityCalibration {
    public static final int BINS=5, MAX_ROWS=10000;
    private static final int MIN_POOL_BIN=20, MIN_POOL_CLASS=30, MIN_REGIME_BIN=10;
    private static final double SHRINKAGE=20d;
    private RegimeProbabilityCalibration(){}

    private enum Side { UP, DOWN, NEUTRAL, MIXED, UNKNOWN }
    private static Side side(String text) {
        if ("BULLISH".equalsIgnoreCase(text)) return Side.UP;
        if ("BEARISH".equalsIgnoreCase(text)) return Side.DOWN;
        if ("DOJI".equalsIgnoreCase(text)||"SIDEWAYS".equalsIgnoreCase(text)) return Side.NEUTRAL;
        if ("MIXED".equalsIgnoreCase(text)) return Side.MIXED;
        return Side.UNKNOWN;
    }
    private static boolean issued(Side s){return s==Side.UP||s==Side.DOWN||s==Side.NEUTRAL;}
    private static boolean directional(Side s){return s==Side.UP||s==Side.DOWN;}
    private static boolean probability(double p){return Double.isFinite(p)&&p>=0&&p<=1;}
    private static int bin(double p){return Math.min(BINS-1,(int)(p*BINS));}
    private static String pct(int h,int n) {
        return n==0?"— (0/0)":String.format(Locale.US,"%.1f%% (%d/%d)",100d*h/n,h,n);
    }
    private static String decimal(double n){
        return Double.isFinite(n)?String.format(Locale.US,"%.4f",n):"—";
    }

    private static final class Row {
        final long target,issue,end,settled;
        final Side prediction,actual;
        final MarketRegimeEngine.Regime regime;
        final double raw;
        Row(long target,long issue,long end,long settled,Side prediction,Side actual,
            MarketRegimeEngine.Regime regime,double raw) {
            this.target=target;this.issue=issue;this.end=end;this.settled=settled;
            this.prediction=prediction;this.actual=actual;this.regime=regime;this.raw=raw;
        }
        boolean hit(){return prediction==actual;}
    }
    private static final class Cohort {
        final Map<Long,Row> rows=new HashMap<>();
        final Set<Long> duplicates=new HashSet<>();
        int excluded;
    }
    public static final class Builder {
        private final long asOf,embargoMs;
        private final Map<String,Cohort> cohorts=new TreeMap<>();
        private int seen,unassigned,truncated;
        public Builder(long asOf,long embargoMs){
            if(asOf<=0||embargoMs<0)throw new IllegalArgumentException("cutoff/embargo");
            this.asOf=asOf;this.embargoMs=embargoMs;
        }
        /** Declare a required scope even when no settled rows exist. */
        public void register(String scope){
            if(scope==null||scope.trim().isEmpty())throw new IllegalArgumentException("scope");
            cohorts.computeIfAbsent(scope,k->new Cohort());
        }
        /**
         * Input probability is a frozen probability for the predicted class,
         * not the subsequently observed accuracy, trade score or label support. A frozen\n         * reported validation hit proxy may be audited only in its own explicitly\n         * named SCORE scope; this does not make it an individual probability.
         * NaN denotes unavailable. Unknown, pending, late or duplicate outcomes
         * are excluded, not wrong predictions; MIXED is a counted abstention.
         * target identifies one issued forecast per scope. All conflicting
         * repeated target IDs are withheld; caller should select frozen first issuance.
         */
        public void add(String scope,MarketRegimeEngine.Regime regime,long target,long issuedAt,
            long ends,long settled,String predicted,String actual,double rawProbability){
            if(seen>=MAX_ROWS){truncated++;return;}
            seen++;
            if(scope==null||scope.trim().isEmpty()){unassigned++;return;}
            Cohort c=cohorts.computeIfAbsent(scope,k->new Cohort());
            Side p=side(predicted),a=side(actual);
            if(target<=0||issuedAt<=0||issuedAt>=ends||target>ends||ends>asOf||
                settled<ends||settled>asOf||p==Side.UNKNOWN||!issued(a)){
                c.excluded++;return;
            }
            if(c.duplicates.contains(target)){c.excluded++;return;}
            Row row=new Row(target,issuedAt,ends,settled,p,a,
                regime==null?MarketRegimeEngine.Regime.UNAVAILABLE:regime,rawProbability);
            if(c.rows.put(target,row)!=null){
                c.rows.remove(target);c.duplicates.add(target);c.excluded+=2;
            }
        }
        public Map<String,ScopeResult> evaluate(){
            Map<String,ScopeResult> out=new TreeMap<>();
            for(Map.Entry<String,Cohort> e:cohorts.entrySet())
                out.put(e.getKey(),evaluateScope(e.getValue(),embargoMs));
            return Collections.unmodifiableMap(out);
        }
        public String report(String title){
            StringBuilder s=new StringBuilder("\n").append(title).append('\n')
                .append("Kalibrasi kelas prediksi / reliabilitas skor historis — SHADOW, bukan probabilitas trading. Blok awal 60% sebelum blok uji akhir 40%; ")
                .append("label latih harus sudah diterima sebelum blok uji dan jeda ").append(embargoMs)
                .append(" ms. Model, horizon, sumber tidak dicampur. MIXED = abstain. ")
                .append("Brier/ECE mentah dan terkalibrasi dibanding pada pasangan probabilitas yang sama. ")
                .append("Frekuensi regime menyusut ke kelompok kelas/timeframe jika sampel sedikit; tidak ada target paksa 60%.\n");
            Map<String,ScopeResult> results=evaluate();
            int excluded=unassigned;
            for(Map.Entry<String,ScopeResult> e:results.entrySet()){
                ScopeResult r=e.getValue();excluded+=r.excluded;
                s.append(e.getKey()).append(" | latih layak=").append(r.trainRows)
                    .append(" (prob valid=").append(r.trainProbabilities).append("), purge=")
                    .append(r.purgedRows).append(", cutoff=").append(r.firstTestIssue)
                    .append(", test=").append(r.overall.eligible).append('\n')
                    .append("  TOTAL: ").append(r.overall.render()).append('\n')
                    .append("  Reliabilitas pasangan: ").append(r.overall.reliability()).append('\n');
                for(Map.Entry<MarketRegimeEngine.Regime,Metrics> v:r.byRegime.entrySet())
                    s.append("  ").append(v.getKey()).append(": ").append(v.getValue().render())
                        .append(" | ").append(v.getValue().reliability()).append('\n');
            }
            if(results.isEmpty())s.append("Belum ada prediksi tersimpan dengan kelas/horizon yang terdaftar.\n");
            return s.append("Tidak dapat dinilai=").append(excluded).append('/').append(seen)
                .append(" | melebihi batas=").append(truncated).append(".\n").toString();
        }
    }
    private static final class Tally {
        int n,h;
        void add(boolean hit){n++;if(hit)h++;}
        double rate(){return (h+1d)/(n+2d);} // Laplace smoothing, avoids fake 0/100%.
    }
    private static final class Fit {
        final Tally[][] bins=new Tally[Side.values().length][BINS];
        final Tally[] classes=new Tally[Side.values().length];
        final EnumMap<MarketRegimeEngine.Regime,Tally[][]> regimes=new EnumMap<>(MarketRegimeEngine.Regime.class);
        Fit(){
            for(int i=0;i<classes.length;i++){
                classes[i]=new Tally();
                for(int j=0;j<BINS;j++)bins[i][j]=new Tally();
            }
        }
        void add(Row row){
            int p=row.prediction.ordinal(),b=bin(row.raw);
            classes[p].add(row.hit());bins[p][b].add(row.hit());
            if(row.regime==MarketRegimeEngine.Regime.UNAVAILABLE)return;
            Tally[][] local=regimes.computeIfAbsent(row.regime,k->{
                Tally[][] t=new Tally[Side.values().length][BINS];
                for(int i=0;i<t.length;i++)for(int j=0;j<BINS;j++)t[i][j]=new Tally();
                return t;
            });
            local[p][b].add(row.hit());
        }
        Estimate estimate(Row row) {
            if(!issued(row.prediction)||!probability(row.raw))return Estimate.MISSING;
            int p=row.prediction.ordinal(),b=bin(row.raw);
            Tally pooled=bins[p][b];
            // If the bucket is sparse, pool across confidence bins for the
            // same class/scope only, and label this explicitly as fallback.
            Tally base=pooled.n>=MIN_POOL_BIN?pooled:
                classes[p].n>=MIN_POOL_CLASS?classes[p]:null;
            if(base==null)return Estimate.MISSING;
            Tally[][] group=regimes.get(row.regime);
            Tally local=group==null?null:group[p][b];
            if(local!=null&&local.n>=MIN_REGIME_BIN){
                return new Estimate((local.h+base.rate()*SHRINKAGE)/(local.n+SHRINKAGE),
                    local.n,base.n,0);
            }
            return new Estimate(base.rate(),0,base.n,base==pooled?1:2);
        }
    }
    private static final class Estimate {
        static final Estimate MISSING=new Estimate(Double.NaN,0,0,-1);
        final double p;final int regimeN,poolN,method;
        Estimate(double p,int regimeN,int poolN,int method){
            this.p=p;this.regimeN=regimeN;this.poolN=poolN;this.method=method;
        }
    }
    public static final class Reliability {
        public final int n,hits;
        public final double meanProbability,observed;
        Reliability(int n,int hits,double sum){
            this.n=n;this.hits=hits;meanProbability=n==0?Double.NaN:sum/n;
            observed=n==0?Double.NaN:(double)hits/n;
        }
    }
    private static final class BinTotals {
        int n,h;double sum;
        void add(double p,boolean hit){n++;if(hit)h++;sum+=p;}
        Reliability freeze(){return new Reliability(n,h,sum);}
    }
    private static final class Accumulator {
        int eligible,abstained,directional,directionalHits,neutral,neutralHits,
            rawCount,missingRaw,paired,regimeFit,binFallback,classFallback,minFitN=Integer.MAX_VALUE,maxFitN;
        double rawAll,rawPaired,calPaired;
        final BinTotals[] before=new BinTotals[BINS],after=new BinTotals[BINS];
        Accumulator(){for(int i=0;i<BINS;i++){before[i]=new BinTotals();after[i]=new BinTotals();}}
        void add(Row x,Estimate e){
            eligible++;
            if(x.prediction==Side.MIXED){abstained++;return;}
            if(directional(x.prediction)){directional++;if(x.hit())directionalHits++;}
            else {neutral++;if(x.hit())neutralHits++;}
            if(!probability(x.raw)){missingRaw++;return;}
            double y=x.hit()?1d:0d;
            rawCount++;rawAll+=square(x.raw-y);
            if(!probability(e.p))return;
            paired++;rawPaired+=square(x.raw-y);calPaired+=square(e.p-y);
            if(e.method==0)regimeFit++;else if(e.method==1)binFallback++;else classFallback++;
            int support=e.method==0?e.regimeN:e.poolN;
            minFitN=Math.min(minFitN,support);maxFitN=Math.max(maxFitN,support);
            before[bin(x.raw)].add(x.raw,x.hit());after[bin(e.p)].add(e.p,x.hit());
        }
        private static double square(double v){return v*v;}
    }
    public static final class Metrics {
        public final int eligible,abstained,directional,directionalHits,neutral,neutralHits,
            rawCount,missingRaw,paired,regimeFit,binFallback,classFallback,minFitN,maxFitN;
        public final double rawBrierAll,rawBrierPaired,calibratedBrierPaired,rawEcePaired,calibratedEcePaired;
        public final List<Reliability> rawBins,calibratedBins;
        Metrics(Accumulator a){
            eligible=a.eligible;abstained=a.abstained;directional=a.directional;directionalHits=a.directionalHits;
            neutral=a.neutral;neutralHits=a.neutralHits;rawCount=a.rawCount;missingRaw=a.missingRaw;paired=a.paired;
            regimeFit=a.regimeFit;binFallback=a.binFallback;classFallback=a.classFallback;
            minFitN=paired==0?0:a.minFitN;maxFitN=a.maxFitN;
            rawBrierAll=mean(a.rawAll,a.rawCount);rawBrierPaired=mean(a.rawPaired,a.paired);
            calibratedBrierPaired=mean(a.calPaired,a.paired);
            rawBins=bins(a.before);calibratedBins=bins(a.after);
            rawEcePaired=ece(rawBins,paired);calibratedEcePaired=ece(calibratedBins,paired);
        }
        private static double mean(double sum,int n){return n==0?Double.NaN:sum/n;}
        private static List<Reliability> bins(BinTotals[] values){
            List<Reliability> b=new ArrayList<>();
            for(BinTotals t:values)b.add(t.freeze());
            return Collections.unmodifiableList(b);
        }
        private static double ece(List<Reliability> values,int n){
            if(n==0)return Double.NaN;
            double error=0;
            for(Reliability r:values)if(r.n>0)
                error+=r.n*Math.abs(r.meanProbability-r.observed);
            return error/n;
        }
        public String render(){
            return "n="+eligible+" | cakupan arah "+pct(directional,eligible)+
                " | akurasi arah "+pct(directionalHits,directional)+
                " | netral "+pct(neutralHits,neutral)+" | MIXED "+abstained+
                " | prob mentah="+rawCount+", tanpa prob="+missingRaw+
                " | pasangan="+paired+" (regime/bin/kelas="+regimeFit+"/"+binFallback+"/"+classFallback+
                "; n fit="+minFitN+"–"+maxFitN+")"+
                " | Brier mentah semua "+decimal(rawBrierAll)+
                " | Brier pasangan "+decimal(rawBrierPaired)+" → "+decimal(calibratedBrierPaired)+
                " | ECE pasangan "+decimal(rawEcePaired)+" → "+decimal(calibratedEcePaired)+
                (paired<30?" | DATA UJI PROB BELUM CUKUP":" | DESKRIPTIF, belum bukti peningkatan LIVE");
        }
        public String reliability(){
            return "5 bin (n: mean % → aktual %), mentah "+binText(rawBins)+
                "; kalibrasi "+binText(calibratedBins);
        }
        private static String binText(List<Reliability> bins){
            StringBuilder s=new StringBuilder();
            for(int i=0;i<bins.size();i++){
                if(i>0)s.append(", ");
                Reliability b=bins.get(i);
                s.append(i*20).append("–").append((i+1)*20).append("%=").append(b.n);
                if(b.n>0)s.append(String.format(Locale.US,":%.1f→%.1f",100*b.meanProbability,100*b.observed));
            }
            return s.toString();
        }
    }
    public static final class ScopeResult {
        public final long firstTestIssue;
        public final int trainRows,trainProbabilities,purgedRows,excluded;
        public final Metrics overall;
        public final Map<MarketRegimeEngine.Regime,Metrics> byRegime;
        ScopeResult(long firstTestIssue,int trainRows,int trainProbabilities,int purgedRows,int excluded,
            Accumulator overall,Map<MarketRegimeEngine.Regime,Accumulator> regimes){
            this.firstTestIssue=firstTestIssue;this.trainRows=trainRows;this.trainProbabilities=trainProbabilities;
            this.purgedRows=purgedRows;this.excluded=excluded;this.overall=new Metrics(overall);
            EnumMap<MarketRegimeEngine.Regime,Metrics> all=new EnumMap<>(MarketRegimeEngine.Regime.class);
            for(Map.Entry<MarketRegimeEngine.Regime,Accumulator> e:regimes.entrySet())
                all.put(e.getKey(),new Metrics(e.getValue()));
            byRegime=Collections.unmodifiableMap(all);
        }
    }
    private static ScopeResult evaluateScope(Cohort cohort,long embargoMs){
        List<Row> rows=new ArrayList<>(cohort.rows.values());
        rows.sort(Comparator.comparingLong((Row r)->r.issue).thenComparingLong(r->r.target));
        int n=rows.size(),split=n==0?0:(int)(n*3L/5L);
        long firstIssue=n==0?0:rows.get(split).issue;
        // Keep forecasts issued at the same instant in the same block.
        while(split>0&&rows.get(split-1).issue>=firstIssue)split--;
        Fit fit=new Fit();int train=0,validProb=0,purged=0;
        for(int i=0;i<split;i++){
            Row r=rows.get(i);
            if(embargoMs>=firstIssue||(r.end>=firstIssue-embargoMs||r.settled>=firstIssue-embargoMs)){purged++;continue;}
            train++;
            if(!issued(r.prediction)||!probability(r.raw))continue;
            fit.add(r);validProb++;
        }
        Accumulator all=new Accumulator();
        EnumMap<MarketRegimeEngine.Regime,Accumulator> per=new EnumMap<>(MarketRegimeEngine.Regime.class);
        for(int i=split;i<n;i++){
            Row r=rows.get(i);
            Estimate e=fit.estimate(r); // Test outcomes never update fit, even for later test rows.
            all.add(r,e);per.computeIfAbsent(r.regime,k->new Accumulator()).add(r,e);
        }
        return new ScopeResult(firstIssue,train,validProb,purged,cohort.excluded,all,per);
    }
}

