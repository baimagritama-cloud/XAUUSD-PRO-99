package com.xauusdpro99.data.prediction;

import java.util.*;
import com.xauusdpro99.data.candle.CandleTimeframe;

/**
 * Read-only prospective selector evidence gate. It never changes the active engine,
 * an existing forecast, probability, voice, target or BUY/SELL policy.
 * All comparisons are of the two frozen predictions on the same outcomes.
 */
public final class ProspectiveModelSelection {
    public static final int MIN_PAIRED=100, MIN_EARLY_PAIRED=60, MIN_HOLDOUT_PAIRED=40, MAX_ROWS=10000;
    public static final double MIN_LOWER_ACCURACY=.60, MIN_GAIN=.05;
    private static final double MIN_KNOWN=.90, MIN_COVERAGE=.60, MIN_PAIR_COVERAGE=.50;
    private static final double MAX_COVERAGE_LOSS=.05;
    private static final double EPS=1e-12;
    private static final Set<String> TIMEFRAMES=new HashSet<>(Arrays.asList(
            "M1","M2","M3","M5","M15","M30","H1","H4","H8","H12","D1","W1"));
    private static final Set<String> REGIMES=new HashSet<>(Arrays.asList(
            "TREND_UP","TREND_DOWN","SIDEWAYS","TRANSITION","EXTREME_VOLATILITY","UNAVAILABLE"));
    private ProspectiveModelSelection(){}

    /** Model identity, outcome semantics and evidence provenance are part of the cohort. */
    public static final class Scope {
        public final String kind,timeframe,regime,source,incumbentVersion,challengerVersion;
        public final int lead,clockHour;
        public Scope(String kind,String timeframe,String regime,String source,String incumbentVersion,
                     String challengerVersion,int lead,int clockHour){
            this.kind=kind;this.timeframe=timeframe;this.regime=regime;this.source=source;
            this.incumbentVersion=incumbentVersion;this.challengerVersion=challengerVersion;
            this.lead=lead;this.clockHour=clockHour;
        }
        public static Scope from(ProspectiveDirectionEvidence.Row row){
            return row==null?null:new Scope(row.scope,row.timeframe,row.regime,row.source,
                    row.incumbentVersion,row.candidateVersion,row.lead,row.clockHour);
        }
        boolean valid(){
            boolean hourly="D1_HOUR".equals(kind);
            boolean next="NEXT_CLOSE".equals(kind)||"AUDIT_NEXT_CLOSE".equals(kind);
            boolean clocks=hourly?"D1".equals(timeframe)&&lead>=0&&lead<=23&&clockHour>=0&&clockHour<=23:
                    next&&lead==0&&clockHour==-1;
            return clocks&&TIMEFRAMES.contains(timeframe)&&REGIMES.contains(regime)
                    &&text(incumbentVersion)&&text(challengerVersion)
                    &&!incumbentVersion.equals(challengerVersion)&&sourceMatches();
        }
        private boolean sourceMatches(){
            if("M2".equals(timeframe)||"M3".equals(timeframe))return "BIQUOTE_AGG_M1_MID".equals(source);
            if("H8".equals(timeframe)||"H12".equals(timeframe))return "BIQUOTE_AGG_H4_MID".equals(source);
            if("W1".equals(timeframe))return false; // current weekly session provenance not verified
            return "BIQUOTE_NATIVE_MID".equals(source);
        }
        boolean comparable(){return !"AUDIT_NEXT_CLOSE".equals(kind)&&!"UNAVAILABLE".equals(regime);}
        @Override public boolean equals(Object value){
            if(!(value instanceof Scope))return false;
            Scope s=(Scope)value;
            return lead==s.lead&&clockHour==s.clockHour&&Objects.equals(kind,s.kind)
                    &&Objects.equals(timeframe,s.timeframe)&&Objects.equals(regime,s.regime)
                    &&Objects.equals(source,s.source)&&Objects.equals(incumbentVersion,s.incumbentVersion)
                    &&Objects.equals(challengerVersion,s.challengerVersion);
        }
        @Override public int hashCode(){return Objects.hash(kind,timeframe,regime,source,incumbentVersion,
                challengerVersion,lead,clockHour);}
        @Override public String toString(){return kind+" "+timeframe+" "+regime+" "+source
                +" lead="+lead+" jam="+clockHour+" | "+incumbentVersion+" vs "+challengerVersion;}
    }
    private static boolean text(String s){return s!=null&&!s.trim().isEmpty();}
    private static boolean direction(int d){return d==-1||d==1;}
    private static boolean known(int d){return d>=-1&&d<=1;}
    private static boolean abstainOrDirection(int d){return d>=-1&&d<=1;}
    private static boolean validProbability(double p){return Double.isNaN(p)||(Double.isFinite(p)&&p>=0&&p<=1);}
    private static double ratio(int v,int total){return total==0?Double.NaN:(double)v/total;}
    public enum Decision { KEEP_INCUMBENT, CHALLENGER_ELIGIBLE, AUDIT_ONLY }

    public static final class Metrics {
        public final int due,known,unknown,incumbentDirectional,challengerDirectional,paired,incumbentHits,
                challengerHits,wins,losses,scoreSamples,scoreHits;
        /** Same paired denominators, all known outcomes for coverage. Missing is NaN, not 0%. */
        public final double incumbentAccuracy,challengerAccuracy,incumbentLower95,challengerLower95,gain,pairedSignTail,
                incumbentCoverage,challengerCoverage,pairCoverage,knownCoverage,scoreMean;
        private Metrics(Tally t){
            due=t.due;known=t.known;unknown=due-known;incumbentDirectional=t.incDir;
            challengerDirectional=t.chDir;paired=t.paired;incumbentHits=t.incHits;challengerHits=t.chHits;
            wins=t.wins;losses=t.losses;scoreSamples=t.scoreN;scoreHits=t.scoreHits;
            incumbentAccuracy=ratio(incumbentHits,paired);challengerAccuracy=ratio(challengerHits,paired);
            incumbentLower95=wilsonLower(incumbentHits,paired);
            challengerLower95=wilsonLower(challengerHits,paired);
            gain=ratio(challengerHits-incumbentHits,paired);
            pairedSignTail=signTail(wins,losses);
            incumbentCoverage=ratio(incumbentDirectional,known);challengerCoverage=ratio(challengerDirectional,known);
            pairCoverage=ratio(paired,known);knownCoverage=ratio(known,due);
            scoreMean=t.scoreN==0?Double.NaN:t.scoreSum/t.scoreN;
        }
        boolean coveragePass(){
            return knownCoverage+EPS>=MIN_KNOWN&&challengerCoverage+EPS>=MIN_COVERAGE
                    &&incumbentCoverage+EPS>=MIN_COVERAGE&&pairCoverage+EPS>=MIN_PAIR_COVERAGE
                    &&challengerCoverage+MAX_COVERAGE_LOSS+EPS>=incumbentCoverage;
        }
        boolean incumbentPass(int minimum){
            return paired>=minimum&&incumbentLower95+EPS>=MIN_LOWER_ACCURACY&&coveragePass();
        }
        boolean accuracyPass(int minimum,double pMaximum){
            return paired>=minimum&&challengerLower95+EPS>=MIN_LOWER_ACCURACY&&gain+EPS>=MIN_GAIN
                    &&pairedSignTail<=pMaximum;
        }
        public String render(){
            return "jatuh tempo="+due+" | hasil valid="+known+" | unknown="+unknown
                    +" | pasangan="+paired+" | incumbent="+rate(incumbentHits,paired)
                    +" | challenger="+rate(challengerHits,paired)
                    +" | batas bawah 95% lama/baru="+percent(incumbentLower95)+"/"+percent(challengerLower95)+" | selisih="+percent(gain)
                    +" | menang/kalah="+wins+"/"+losses+" | p-pasangan="+decimal(pairedSignTail)
                    +" | cakupan incumbent/challenger/pasang="+percent(incumbentCoverage)+"/"
                    +percent(challengerCoverage)+"/"+percent(pairCoverage)
                    +" | skor beku challenger (bukan prob. kalibrasi): n="+scoreSamples
                    +", rerata="+percent(scoreMean)+", aktual="+rate(scoreHits,scoreSamples);
        }
    }
    private static final class Tally {
        int due,known,incDir,chDir,paired,incHits,chHits,wins,losses,scoreN,scoreHits;
        double scoreSum;
        void add(ProspectiveDirectionEvidence.Row r,long cutoff){
            due++;
            if(!known(r.actual)||r.settledAt<r.targetClose||r.settledAt>cutoff)return;
            known++;
            boolean i=direction(r.incumbent),c=direction(r.candidate);
            if(i)incDir++;
            if(c)chDir++;
            if(!i||!c)return;
            paired++;
            boolean iHit=r.incumbent==r.actual,cHit=r.candidate==r.actual;
            if(iHit)incHits++;
            if(cHit)chHits++;
            if(cHit&&!iHit)wins++;
            if(iHit&&!cHit)losses++;
            if(Double.isFinite(r.candidateProbability)&&validProbability(r.candidateProbability)){
                scoreN++;scoreSum+=r.candidateProbability;
                if(cHit)scoreHits++;
            }
        }
    }

    public static final class Result {
        public final Scope scope;
        public final long evaluatedAt,firstHoldoutIssue;
        public final Decision decision;
        /** Eligible for engineering review ONLY, not permission to promote live or trade. */
        public final boolean eligibleForReview;
        /** Audit-only cohorts may qualify for further research, never production review. */
        public final boolean eligibleForResearch;
        /** Baseline validated on the same paired scope; NOT a universal production certificate. */
        public final boolean incumbentValidated;
        /** No model reliability score is converted to a calibrated probability by this class. */
        public final boolean calibratedProbabilityAvailable=false;
        public final Metrics overall,early,holdout;
        public final int futureRows,notDueRows,invalidRows,duplicateRows,overlappingRows,purgedEarlyRows;
        public final List<String> reasons;
        private Result(Scope scope,long now,long split,Metrics total,Metrics early,Metrics recent,
                    int future,int notDue,int invalid,int duplicates,int overlapping,int purged,
                    List<String> reasons,Decision decision,boolean eligibleForResearch,boolean incumbentValidated){
            this.scope=scope;evaluatedAt=now;firstHoldoutIssue=split;overall=total;this.early=early;
            holdout=recent;futureRows=future;notDueRows=notDue;invalidRows=invalid;
            duplicateRows=duplicates;overlappingRows=overlapping;purgedEarlyRows=purged;
            this.reasons=Collections.unmodifiableList(new ArrayList<>(reasons));this.decision=decision;
            eligibleForReview=decision==Decision.CHALLENGER_ELIGIBLE;
            this.eligibleForResearch=eligibleForResearch;this.incumbentValidated=incumbentValidated;
        }
        public String render(){
            return scope+" | "+decision+"\n  TOTAL "+overall.render()
                    +"\n  BLOK AWAL "+early.render()+"\n  HOLDOUT KRONOLOGIS "+holdout.render()
                    +"\n  belum jatuh tempo="+notDueRows+", invalid="+invalidRows
                    +", duplikat="+duplicateRows+", overlap="+overlappingRows
                    +", purge awal="+purgedEarlyRows+" | "+String.join("; ",reasons)
                    +"\n  SHADOW; kelayakan riset="+eligibleForResearch+", incumbent lolos="+incumbentValidated+". Batas dan p-pasangan deskriptif, bukan jaminan akurasi (dependensi waktu/cek berulang). Prob. kalibrasi tidak diterbitkan.\n";
        }
    }
    private static String percent(double value){return Double.isFinite(value)?String.format(Locale.US,"%.1f%%",100*value):"—";}
    private static String decimal(double value){return Double.isFinite(value)?String.format(Locale.US,"%.4g",value):"—";}
    private static String rate(int hits,int total){return percent(ratio(hits,total))+" ("+hits+"/"+total+")";}

    /** Descriptive Wilson bound on the accuracy of frozen matched directional cases.
     * This does not establish independent sampling or future statistical guarantees. */
    public static double wilsonLower(int hits,int n){
        if(n<=0||hits<0||hits>n)return Double.NaN;
        double p=ratio(hits,n),z=1.959963984540054,z2=z*z;
        return Math.max(0,(p+z2/(2*n)-z*Math.sqrt(p*(1-p)/n+z2/(4d*n*n)))/(1+z2/n));
    }
    /** Exact one-sided binomial tail on discordant matched predictions, descriptive only
     * (serial dependence/repeated evaluations may violate nominal p-value assumptions). */
    public static double signTail(int wins,int losses){
        if(wins<0||losses<0||wins+losses==0)return Double.NaN;
        int n=wins+losses;
        if(wins==0)return 1.0;
        if(wins<=losses)return Math.max(0,1.0-upperTail(losses+1,n));
        return upperTail(wins,n);
    }
    private static double upperTail(int wins,int n){
        int k=Math.min(wins, n-wins);
        double log=-n*Math.log(2);
        for(int j=1;j<=k;j++)log+=Math.log(n-k+j)-Math.log(j);
        double ratio=1,sum=1;
        for(int j=wins;j<n;j++){ratio*=((double)(n-j))/(j+1d);sum+=ratio;}
        return Math.min(1,Math.exp(log+Math.log(sum)));
    }

    private static boolean sourceOutcome(ProspectiveDirectionEvidence.Row r){
        if("BIQUOTE_NATIVE_MID".equals(r.source))return "BiQuote OHLC REST".equals(r.actualSource);
        if("BIQUOTE_AGG_M1_MID".equals(r.source))return "AGGREGATED dari BiQuote M1".equals(r.actualSource);
        if("BIQUOTE_AGG_H4_MID".equals(r.source))return "AGGREGATED dari BiQuote H4".equals(r.actualSource);
        return false;
    }
    private static boolean validRow(ProspectiveDirectionEvidence.Row r,long asOf){
        CandleTimeframe tf;
        try{tf=CandleTimeframe.valueOf(r.timeframe);}catch(RuntimeException e){return false;}
        final long hour=3_600_000L;
        boolean hourly="D1_HOUR".equals(r.scope);
        long duration=hourly?hour:tf.durationMs;
        if(r.issuedAt<=0||r.targetOpen<=0||r.targetClose<=r.targetOpen||
                r.targetClose-r.targetOpen!=duration||r.issuedAt>=r.targetClose||
                !abstainOrDirection(r.incumbent)||!abstainOrDirection(r.candidate)||
                !validProbability(r.candidateProbability)||r.incumbentIssuedAt<=0||
                r.incumbentIssuedAt>r.issuedAt||r.origin<=0||r.originReceipt<r.origin||
                r.originReceipt>r.incumbentIssuedAt)return false;
        // Existing direct forecasts are issued during a short opening window, not before opening.
        // Hourly direction uses a full future H1 slot and the frozen D1 ATR threshold.
        if(hourly){
            if(tf!=CandleTimeframe.D1||r.targetOpen%hour!=0||r.issuedAt>=r.targetOpen||
                    r.lead<0||r.lead>23||r.targetOpen-r.origin!=r.lead*hour||
                    r.clockHour!=(int)Math.floorMod(Math.floorDiv(r.targetOpen,hour)+7L,24L)||
                    !Double.isFinite(r.atrReference)||r.atrReference<=0)return false;
        }else if(!tf.isAligned(r.targetOpen)||r.origin!=r.targetOpen||
                r.incumbentIssuedAt<r.targetOpen||r.issuedAt-r.targetOpen>30_000L)return false;
        // Later settlements are unavailable as-of cutoff. Do not inspect their labels or proof.
        if(r.settledAt>asOf)return true;
        if(r.actual==3)return r.settledAt==0;
        if(r.actual<-1||r.actual>2||r.settledAt<r.targetClose)return false;
        if(r.actual==2)return true;
        return r.actualReceipt>=r.targetClose&&r.actualReceipt>r.issuedAt&&r.actualReceipt<=r.settledAt
                &&sourceOutcome(r)&&Double.isFinite(r.actualOpen)&&r.actualOpen>0
                &&Double.isFinite(r.actualClose)&&r.actualClose>0
                &&(r.actual==0||(r.actual==1?r.actualClose>r.actualOpen:r.actualClose<r.actualOpen));
    }
    private static final Comparator<ProspectiveDirectionEvidence.Row> TARGET_ORDER=
            Comparator.comparingLong((ProspectiveDirectionEvidence.Row r)->r.targetOpen)
                    .thenComparingLong(r->r.targetClose).thenComparingLong(r->r.issuedAt);

    public static Result evaluate(Scope scope,Collection<ProspectiveDirectionEvidence.Row> rows,long asOf){
        Objects.requireNonNull(scope,"scope");Objects.requireNonNull(rows,"rows");
        if(asOf<=0)throw new IllegalArgumentException("cutoff");
        List<String> reasons=new ArrayList<>();
        if(!scope.valid())reasons.add("scope tidak valid/terverifikasi");
        int future=0,notDue=0,invalid=0,duplicates=0,overlap=0,purged=0,matched=0;
        Map<Long,ProspectiveDirectionEvidence.Row> unique=new HashMap<>();
        Set<Long> conflict=new HashSet<>();
        for(ProspectiveDirectionEvidence.Row r:rows){
            if(r==null||!scope.equals(Scope.from(r)))continue;
            // Future information must not affect current evaluation, even a future duplicate.
            if(r.issuedAt>asOf){future++;continue;}
            if(++matched>MAX_ROWS){invalid++;break;}
            if(!validRow(r,asOf)){invalid++;continue;}
            if(conflict.contains(r.targetOpen)){duplicates++;continue;}
            if(unique.put(r.targetOpen,r)!=null){unique.remove(r.targetOpen);conflict.add(r.targetOpen);duplicates+=2;}
        }
        List<ProspectiveDirectionEvidence.Row> due=new ArrayList<>();
        for(ProspectiveDirectionEvidence.Row r:unique.values()){
            if(r.targetClose<=asOf)due.add(r);else notDue++;
        }
        due.sort(TARGET_ORDER);
        long previousClose=0;
        for(ProspectiveDirectionEvidence.Row r:due){
            if(r.targetOpen<previousClose)overlap++;
            previousClose=Math.max(previousClose,r.targetClose);
        }
        if(invalid!=0||duplicates!=0||overlap!=0)reasons.add("integritas waktu/duplikat/overlap tidak lulus");
        int split=(int)(due.size()*.60);
        long firstHoldout=0;
        if(split<due.size()){
            firstHoldout=Long.MAX_VALUE;
            for(int i=split;i<due.size();i++)firstHoldout=Math.min(firstHoldout,due.get(i).issuedAt);
        }
        Tally all=new Tally(),train=new Tally(),test=new Tally();
        for(int i=0;i<due.size();i++){
            ProspectiveDirectionEvidence.Row r=due.get(i);all.add(r,asOf);
            if(i>=split){test.add(r,asOf);continue;}
            // A late early-block outcome may not support a prior-to-holdout decision.
            if(r.settledAt>=firstHoldout||r.targetClose>=firstHoldout){purged++;continue;}
            train.add(r,firstHoldout);
        }
        Metrics total=new Metrics(all),early=new Metrics(train),recent=new Metrics(test);
        if(total.paired<MIN_PAIRED||early.paired<MIN_EARLY_PAIRED||recent.paired<MIN_HOLDOUT_PAIRED)
            reasons.add("sampel pasangan belum cukup");
        if(!total.coveragePass()||!early.coveragePass()||!recent.coveragePass())
            reasons.add("cakupan/abstain/hasil unknown tidak lulus");
        if(!total.accuracyPass(MIN_PAIRED,.01)||!early.accuracyPass(MIN_EARLY_PAIRED,.05)
                ||!recent.accuracyPass(MIN_HOLDOUT_PAIRED,.05))
            reasons.add("batas akurasi, selisih atau bukti menang pasangan belum lulus");
        if("UNAVAILABLE".equals(scope.regime))reasons.add("regime tidak tersedia");
        boolean research=reasons.isEmpty();
        boolean incumbentValidated=scope.valid()&&!"UNAVAILABLE".equals(scope.regime)
                &&invalid==0&&duplicates==0&&overlap==0
                &&total.incumbentPass(MIN_PAIRED)&&early.incumbentPass(MIN_EARLY_PAIRED)
                &&recent.incumbentPass(MIN_HOLDOUT_PAIRED);
        if(!scope.comparable())reasons.add("pembanding audit saja atau regime tidak tersedia");
        Decision decision=research&&scope.comparable()?Decision.CHALLENGER_ELIGIBLE:
                "AUDIT_NEXT_CLOSE".equals(scope.kind)?Decision.AUDIT_ONLY:Decision.KEEP_INCUMBENT;
        if(reasons.isEmpty())reasons.add("bukti arah layak ditinjau; tetap SHADOW");
        return new Result(scope,asOf,firstHoldout,total,early,recent,future,notDue,invalid,
                duplicates,overlap,purged,reasons,decision,research,incumbentValidated);
    }

    /** Never pools cases across timeframe, source, horizon, regime or model version.
     * Unseen scopes should be evaluated explicitly with an empty collection. */
    public static List<Result> evaluateAll(Collection<ProspectiveDirectionEvidence.Row> rows,long asOf){
        Map<Scope,List<ProspectiveDirectionEvidence.Row>> grouped=new LinkedHashMap<>();
        for(ProspectiveDirectionEvidence.Row row:rows){
            if(row==null||row.issuedAt>asOf)continue;
            grouped.computeIfAbsent(Scope.from(row),s->new ArrayList<>()).add(row);
        }
        List<Result> result=new ArrayList<>();
        for(Map.Entry<Scope,List<ProspectiveDirectionEvidence.Row>> entry:grouped.entrySet())
            result.add(evaluate(entry.getKey(),entry.getValue(),asOf));
        result.sort(Comparator.comparing(r->r.scope.toString()));
        return Collections.unmodifiableList(result);
    }
}
