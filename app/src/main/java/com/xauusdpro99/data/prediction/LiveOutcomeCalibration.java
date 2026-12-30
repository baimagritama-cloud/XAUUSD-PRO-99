package com.xauusdpro99.data.prediction;
import java.util.*;

/** Calibration on immutable forecasts settled by their actual market outcome.
 * One scope = exact source, timeframe, model, event/horizon and issued side.
 * Not a profit probability or a model-selection/entry decision. */
public final class LiveOutcomeCalibration {
    static final int MIN_TRAIN=30, MIN_TEST=20, MAX_ROWS=15000;
    static final double MAX_GAP=.15;
    private LiveOutcomeCalibration(){}
    static boolean issued(String s){return "BULLISH".equals(s)||"BEARISH".equals(s)||"DOJI".equals(s)||"SIDEWAYS".equals(s);}
    static String normal(String s){if(s==null)return "";s=s.toUpperCase(Locale.ROOT);return "SIDEWAYS".equals(s)?"DOJI":s;}
    static String rate(int hits,int n){return n==0?"—":String.format(Locale.US,"%.1f%% (%d/%d)",100d*hits/n,hits,n);}
    private static final class Row {
        final long window,issue,end,settle;final boolean hit;
        Row(long window,long issue,long end,long settle,boolean hit){this.window=window;this.issue=issue;this.end=end;this.settle=settle;this.hit=hit;}
    }
    private static final class Cohort {
        final TreeMap<Long,Row> rows=new TreeMap<>();final Set<Long> duplicates=new HashSet<>();
        int excluded,pending,abstained;
    }
    public static final class Result {
        public final int n,hits,trainN,trainHits,testN,testHits,overlap,excluded,pending,abstained,purged;
        public final double estimated,trainEstimate,testRate,lower95,validationBrier;
        public final boolean calibrated,proved60;
        Result(int n,int hits,int trainN,int trainHits,int testN,int testHits,int overlap,int excluded,int pending,int abstained,int purged,double brier){
            this.n=n;this.hits=hits;this.trainN=trainN;this.trainHits=trainHits;this.testN=testN;this.testHits=testHits;this.overlap=overlap;
            this.excluded=excluded;this.pending=pending;this.abstained=abstained;this.purged=purged;
            estimated=n>0?(hits+1d)/(n+2d):Double.NaN;
            trainEstimate=trainN>0?(trainHits+1d)/(trainN+2d):Double.NaN;
            testRate=testN>0?(double)testHits/testN:Double.NaN;
            lower95=wilsonLower(hits,n);validationBrier=brier;
            calibrated=trainN>=MIN_TRAIN&&testN>=MIN_TEST&&Math.abs(trainEstimate-testRate)<=MAX_GAP;
            // A stable estimate below 60% is still descriptive; claiming the
            // minimum accuracy requires a 95% lower bound >=60% in both groups.
            proved60=calibrated&&wilsonLower(trainHits,trainN)>=.60&&wilsonLower(testHits,testN)>=.60;
        }
        public String label(){
            if(n==0)return "Prob. —";
            return calibrated?String.format(Locale.US,"Prob. %.0f%% (kalibrasi LIVE n=%d)",100d*estimated,n):
                String.format(Locale.US,"Prob. %.0f%% (LIVE n=%d, belum terkalibrasi)",100d*hits/n,n);
        }
        public String report(){
            return "aktual "+rate(hits,n)+" | latih "+rate(trainHits,trainN)+" | uji "+rate(testHits,testN)
                +" | "+(calibrated?"KALIBRASI LIVE":"BELUM TERKALIBRASI")+" | "+(proved60?"BUKTI ≥60%":"60% BELUM TERBUKTI")
                +" | overlap="+overlap+", purge="+purged+", pending="+pending+", tidak valid="+excluded+", abstain="+abstained
                +(Double.isFinite(validationBrier)?String.format(Locale.US," | Brier uji %.3f",validationBrier):"");
        }
    }
    static double wilsonLower(int h,int n){
        if(n<=0)return Double.NaN;
        double p=(double)h/n,z=1.96,z2=z*z;
        return (p+z2/(2*n)-z*Math.sqrt(p*(1-p)/n+z2/(4d*n*n)))/(1+z2/n);
    }
    public static final class Builder {
        private final long asOf;private final TreeMap<String,Cohort> groups=new TreeMap<>();private int seen;
        public Builder(long asOf){if(asOf<=0)throw new IllegalArgumentException("cutoff");this.asOf=asOf;}
        public void register(String scope){if(scope!=null&&!scope.isEmpty())groups.computeIfAbsent(scope,k->new Cohort());}
        public void add(String scope,long window,long issuedAt,long ends,long settledAt,String predicted,String actual){
            if(scope==null||scope.isEmpty()||seen>=MAX_ROWS)return;seen++;
            Cohort c=groups.computeIfAbsent(scope,k->new Cohort());String p=normal(predicted),a=normal(actual);
            if(window<=0||issuedAt<=0||window>=ends||issuedAt>=ends||issuedAt>asOf){c.excluded++;return;}
            if(ends>asOf||"PENDING".equals(a)){c.pending++;return;}
            if(settledAt<ends||settledAt>asOf||!issued(a)){c.excluded++;return;}
            if(!issued(p)){c.abstained++;return;}
            if(c.duplicates.contains(window)){c.excluded++;return;}
            if(c.rows.put(window,new Row(window,issuedAt,ends,settledAt,p.equals(a)))!=null){
                c.rows.remove(window);c.duplicates.add(window);c.excluded+=2;
            }
        }
        public Map<String,Result> evaluate(){
            Map<String,Result> out=new TreeMap<>();for(Map.Entry<String,Cohort> e:groups.entrySet())out.put(e.getKey(),result(e.getValue()));
            return Collections.unmodifiableMap(out);
        }
        public String report(String title,int maxGroups){
            StringBuilder out=new StringBuilder("\n").append(title).append('\n')
                .append("Hasil aktual real market; model, sumber, timeframe, arah dan horizon tidak dicampur. Hanya jendela tidak bertumpuk, latih lebih dahulu daripada uji. Tidak ada jaminan harga/profit.\n");
            Map<String,Result> r=evaluate();int shown=0;
            for(Map.Entry<String,Result> e:r.entrySet()){if(shown++>=maxGroups)break;out.append(e.getKey()).append(" | ").append(e.getValue().report()).append('\n');}
            if(r.size()>maxGroups)out.append("Kelompok lain: ").append(r.size()-maxGroups).append(" tersimpan.\n");
            return out.toString();
        }
    }
    private static Result result(Cohort c){
        List<Row> usable=new ArrayList<>();long previousEnd=0;int overlap=0,hits=0;
        for(Row r:c.rows.values()){
            // Use the entire prediction exposure: a preview may be issued before target open.
            if(Math.min(r.window,r.issue)<previousEnd){overlap++;continue;}
            previousEnd=r.end;usable.add(r);if(r.hit)hits++;
        }
        int n=usable.size(),split=(int)Math.floor(n*.60),tn=0,th=0,vn=0,vh=0,purge=0;double brier=Double.NaN;
        if(split>0&&split<n){
            long firstTest=Long.MAX_VALUE;
            for(int i=split;i<n;i++)firstTest=Math.min(firstTest,usable.get(i).issue);
            for(int i=0;i<split;i++){Row r=usable.get(i);if(r.settle>=firstTest){purge++;continue;}tn++;if(r.hit)th++;}
            for(int i=split;i<n;i++){vn++;if(usable.get(i).hit)vh++;}
            if(tn>0&&vn>0){double p=(th+1d)/(tn+2d);brier=(vh*(1-p)*(1-p)+(vn-vh)*p*p)/vn;}
        }
        return new Result(n,hits,tn,th,vn,vh,overlap,c.excluded,c.pending,c.abstained,purge,brier);
    }
}
