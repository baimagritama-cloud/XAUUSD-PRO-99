package com.xauusdpro99.data.prediction;

import java.util.*;

/** Read-only prospective outcome monitoring. No model selection, probability or trade gate changes. */
final class ForecastAccuracyDrift {
    private static final int WINDOW=30, MAX_ROWS=5000, MAX_LINES=24;
    private static final long MINUTE=60_000L,HOUR=60*MINUTE;
    private ForecastAccuracyDrift(){}
    static boolean direction(String value){return "BULLISH".equals(value)||"BEARISH".equals(value)||"DOJI".equals(value)||"SIDEWAYS".equals(value);}
    static String visualHorizon(String kind,long window,long issued,long end){
        if("M1_CLOSE".equals(kind))return "close 1m";
        if("M1_PREVIEW".equals(kind))return "preview ≤5 detik";
        if("M1_LATE".equals(kind))return end<=issued?null:"akhir menit, sisa ≤"+(((end-issued-1)/5_000L+1)*5)+" detik";
        if(!"CHART_END".equals(kind)||end<=issued)return null;
        // Chart cards are issued partway through a window. Keep different remaining
        // time bands apart (ceiling minutes up to 1h; hours above that).
        long duration=end-issued;
        return duration<=HOUR?"sisa "+((duration-1)/MINUTE+1)+"m":"sisa "+((duration-1)/HOUR+1)+"j";
    }
    static String hourlyHorizon(long slot,long origin){
        long lead=slot-origin;
        if(lead<0||lead>23*HOUR||lead%HOUR!=0)return null;
        return "lead "+lead/HOUR+"j, slot "+Math.floorMod(Math.floorDiv(slot,HOUR)+7,24)+":00 WIB";
    }
    private static final class Row {
        final long target,issued,ends,settled; final boolean hit;
        Row(long target,long issued,long ends,long settled,boolean hit){this.target=target;this.issued=issued;this.ends=ends;this.settled=settled;this.hit=hit;}
    }
    private static final class Cohort {
        final TreeMap<Long,Row> data=new TreeMap<>();final Set<Long> duplicates=new HashSet<>();
        int excluded;
    }
    static final class Builder{
        private final long asOf;
        private final Map<String,Cohort> cohorts=new TreeMap<>();
        private int seen,unassigned;
        Builder(long asOf){this.asOf=asOf;}
        // key must include kind, timeframe, immutable model, horizon and predicted direction.
        void add(String key,long target,long issued,long ends,long settled,String predicted,String actual){
            if(seen>=MAX_ROWS)return;
            seen++;
            if(key==null||key.isEmpty()||!direction(predicted)){unassigned++;return;}
            Cohort c=cohorts.computeIfAbsent(key+" "+predicted,k->new Cohort());
            if(target<=0||issued<=0||issued>=ends||target>=ends||ends>asOf||
                    settled<ends||settled>asOf||!direction(actual)){
                c.excluded++;return;
            }
            if(c.duplicates.contains(target)){c.excluded++;return;}
            Row row=new Row(target,issued,ends,settled,predicted.equals(actual));
            if(c.data.put(target,row)!=null){c.data.remove(target);c.duplicates.add(target);c.excluded+=2;}
        }
        String report(String title){
            StringBuilder out=new StringBuilder("\n").append(title).append("\nDua blok kronologis masing-masing 30 hasil aktual dengan model, arah, horizon dan timeframe sama. Blok lama harus sudah selesai sebelum blok baru diterbitkan; data hilang/tertunda tidak dihitung salah. Indikasi audit, bukan probabilitas trading atau uji independen statistik.\n");
            List<Comparison> all=new ArrayList<>();
            int excluded=unassigned;
            for(Map.Entry<String,Cohort> e:cohorts.entrySet()){
                excluded+=e.getValue().excluded;
                all.add(compare(e.getKey(),e.getValue()));
            }
            // Show severe deterioration first, then completed cohorts, then small samples.
            all.sort(Comparator.comparingInt((Comparison x)->x.level).reversed().thenComparing(x->x.key));
            int shown=0,small=0,valid=0;
            for(Comparison c:all){
                if(c.level==0)small++;else valid++;
                if(shown++<MAX_LINES)out.append(c.line).append('\n');
            }
            if(all.isEmpty())out.append("Belum ada kohort prediksi terdaftar.\n");
            if(all.size()>MAX_LINES)out.append("Kohort lain tidak ditampilkan: ").append(all.size()-MAX_LINES).append(".\n");
            out.append("Kohort cukup=").append(valid).append(", belum cukup=").append(small).append(", tidak dapat dinilai=").append(excluded).append(" dari ").append(seen).append(" catatan (batas ").append(MAX_ROWS).append(").\n");
            return out.toString();
        }
    }
    private static final class Comparison{
        final String key,line;final int level;
        Comparison(String key,String line,int level){this.key=key;this.line=line;this.level=level;}
    }
    private static Comparison compare(String key,Cohort c){
        List<Row> rows=new ArrayList<>(c.data.values());
        int size=rows.size(), recentN=Math.min(WINDOW,size),recentHits=0,priorN=0,priorHits=0;
        long firstIssue=Long.MAX_VALUE;
        int split=size-recentN;
        for(int i=split;i<size;i++){
            Row r=rows.get(i);firstIssue=Math.min(firstIssue,r.issued);
            if(r.hit)recentHits++;
        }
        // No outcomes observed after newer forecast issuance may enter the baseline.
        for(int i=split-1;i>=0&&priorN<WINDOW;i--){
            Row r=rows.get(i);if(r.ends>firstIssue||r.settled>firstIssue)continue;
            priorN++;if(r.hit)priorHits++;
        }
        String detail=key+": lama "+pct(priorHits,priorN)+" → baru "+pct(recentHits,recentN);
        if(priorN<WINDOW||recentN<WINDOW)return new Comparison(key,detail+" | BELUM CUKUP SAMPEL",0);
        double oldRate=(double)priorHits/priorN,newRate=(double)recentHits/recentN,difference=oldRate-newRate;
        int level=difference>=.10&&wilson(priorHits,priorN,false)>wilson(recentHits,recentN,true)?3:
                difference>=.10?2:1;
        String status=level==3?"PERINGATAN PENURUNAN (interval tidak tumpang tindih)":
                level==2?"INDIKASI PENURUNAN (belum kuat)":"TIDAK ADA PENURUNAN BESAR TERAMATI";
        return new Comparison(key,detail+String.format(Locale.US," | selisih baru-lama %+.1f pp | %s",100*(newRate-oldRate),status),level);
    }
    static String warningLines(String report){
        StringBuilder out=new StringBuilder();
        for(String line:report.split("\\n"))if(line.contains(" | PERINGATAN PENURUNAN"))out.append(line).append('\n');
        return out.toString();
    }
    private static String pct(int hit,int n){
        return n==0?"— (n=0)":String.format(Locale.US,"%.1f%% (%d/%d)",100d*hit/n,hit,n);
    }
    private static double wilson(int hit,int n,boolean upper){
        double p=(double)hit/n,z=1.96,z2=z*z;
        return (p+z2/(2*n)+(upper?1:-1)*z*Math.sqrt(p*(1-p)/n+z2/(4d*n*n)))/(1+z2/n);
    }
}
