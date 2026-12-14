package com.xauusdpro99;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.*;

/** Candidate-only diagnostics. Missing nominal slots are never classified as
 * holidays, outages or provider errors without an external session calendar. */
public final class LocalHistoryQualityAudit {
    private LocalHistoryQualityAudit(){}
    private static final String[] LABELS={"M1","M2","M3","M5","M15","M30","H1","H4","H8","H12","D1","W1"};
    private static final String FIELDS="ts,o,h,l,c,ao,ah,al,ac";
    private static Cursor rows(SQLiteDatabase db,String source,int tf){
        return db.rawQuery("SELECT "+FIELDS+" FROM local_history_candidate WHERE source=? AND seconds=? ORDER BY ts",
            new String[]{source,Integer.toString(tf)});
    }
    private static String label(int tf){
        for(int i=0;i<LocalHistoryCoverage.TIMEFRAMES.length;i++)if(LocalHistoryCoverage.TIMEFRAMES[i]==tf)return LABELS[i];
        throw new IllegalArgumentException("Unknown timeframe");
    }
    private static void row(StringBuilder out,String source,String scope,String metric,Object value,String status){
        out.append(source).append('\t').append(scope).append('\t').append(metric).append('\t').append(value)
            .append('\t').append(status).append('\n');
    }
    private static LocalHistoryCandidate.Bar bar(Cursor c){
        double[] p=new double[8];for(int i=0;i<8;i++)p[i]=c.getDouble(i+1);
        return new LocalHistoryCandidate.Bar(c.getLong(0),p);
    }
    private static boolean validGeometry(LocalHistoryCandidate.Bar b,int tf){
        if(b.timestamp<=0 || b.timestamp%(tf==604800?86400:tf)!=0)return false;
        for(int i=0;i<8;i++)if(!Double.isFinite(b.price(i)) || b.price(i)<=0)return false;
        for(int i=0;i<8;i+=4)if(b.price(i+2)>Math.min(b.price(i),b.price(i+3)) ||
            b.price(i+1)<Math.max(b.price(i),b.price(i+3)))return false;
        return true;
    }
    public static String report(SQLiteDatabase db,String source){
        if(source==null || !source.matches("[A-Za-z0-9._-]{1,100}"))throw new IllegalArgumentException("Invalid source");
        StringBuilder out=new StringBuilder("source\tscope\tmetric\tvalue\tstatus\n");
        db.beginTransactionNonExclusive();
        try{
            boolean table;
            try(Cursor c=db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name='local_history_candidate'",null)){table=c.moveToFirst();}
            for(int tf:LocalHistoryCoverage.TIMEFRAMES){
                long count=0,gaps=0,missing=0,maxGap=0,irregular=0,crossed=0,invalid=0;
                long prior=-1;
                if(table)try(Cursor c=rows(db,source,tf)){
                    while(c.moveToNext()){
                        LocalHistoryCandidate.Bar b=bar(c);count++;
                        boolean bad=!validGeometry(b,tf);
                        boolean cross=false;
                        for(int i=0;i<4;i++)if(b.price(i)>b.price(i+4))cross=true;
                        if(bad)invalid++;
                        if(cross)crossed++;
                        if(prior>0 && b.timestamp>prior){
                            long delta=b.timestamp-prior;
                            if(delta%tf!=0)irregular++;
                            if(delta>tf){gaps++;long slots=(delta-1)/tf;missing+=slots;maxGap=Math.max(maxGap,slots);}
                        }else if(prior!=-1)irregular++;
                        prior=b.timestamp;
                    }
                }
                String scope=label(tf);
                row(out,source,scope,"stored_rows",count,"CANDIDATE_ONLY");
                row(out,source,scope,"gap_intervals",gaps,"UNCLASSIFIED_NOMINAL_GAPS");
                row(out,source,scope,"missing_nominal_slots",missing,"UNCLASSIFIED_NOMINAL_GAPS");
                row(out,source,scope,"max_nominal_gap_slots",maxGap,"UNCLASSIFIED_NOMINAL_GAPS");
                row(out,source,scope,"irregular_steps",irregular,"REVIEW_REQUIRED_IF_NONZERO");
                row(out,source,scope,"crossed_bid_ask_rows",crossed,"REVIEW_REQUIRED_IF_NONZERO");
                row(out,source,scope,"invalid_geometry_rows",invalid,"REVIEW_REQUIRED_IF_NONZERO");
            }
            // Compare only fully populated fixed UTC buckets. Partial session
            // buckets and missing counterparts are evidence gaps, not mismatches.
            int[][] pairs={{60,120},{60,180},{60,300},{60,900},{60,3600},{900,1800},{900,3600},{14400,28800},{14400,43200}};
            for(int[] pair:pairs)compare(db,source,pair[0],pair[1],table,out);
            db.setTransactionSuccessful();return out.toString();
        }finally{db.endTransaction();}
    }
    private static final class Comparison{
        long complete,paired,exact,mismatch,missingTarget,partial,targetWithoutCompleteBase,invalidBase,invalidTarget;
        double maxDelta;
        void compare(List<LocalHistoryCandidate.Bar> bucket,int base,int target,Cursor targetRows,boolean[] next){
            for(LocalHistoryCandidate.Bar b:bucket)if(!validGeometry(b,base)){invalidBase++;return;}
            List<LocalHistoryCandidate.Bar> candidates=LocalHistoryAggregation.completeBuckets(bucket,base,target);
            if(candidates.isEmpty()){partial++;return;}
            LocalHistoryCandidate.Bar a=candidates.get(0);complete++;
            while(next[0] && targetRows.getLong(0)<a.timestamp){
                targetWithoutCompleteBase++;next[0]=targetRows.moveToNext();
            }
            if(!next[0] || targetRows.getLong(0)!=a.timestamp){missingTarget++;return;}
            if(!validGeometry(bar(targetRows),target)){
                invalidTarget++;next[0]=targetRows.moveToNext();return;
            }
            paired++;boolean same=true;
            for(int i=0;i<8;i++){
                double b=targetRows.getDouble(i+1),delta=Math.abs(a.price(i)-b);
                if(!Double.isFinite(delta)){same=false;maxDelta=Double.POSITIVE_INFINITY;}
                else{maxDelta=Math.max(maxDelta,delta);if(delta!=0)same=false;}
            }
            if(same)exact++;else mismatch++;
            next[0]=targetRows.moveToNext();
        }
    }
    private static void compare(SQLiteDatabase db,String source,int base,int target,boolean table,StringBuilder out){
        Comparison stats=new Comparison();
        if(table)try(Cursor input=rows(db,source,base);Cursor targets=rows(db,source,target)){
            boolean[] next={targets.moveToNext()};
            List<LocalHistoryCandidate.Bar> bucket=new ArrayList<>(target/base);
            long key=-1;
            while(input.moveToNext()){
                LocalHistoryCandidate.Bar b=bar(input);
                long current=b.timestamp-b.timestamp%target;
                if(current!=key && !bucket.isEmpty()){
                    stats.compare(bucket,base,target,targets,next);bucket.clear();
                }
                key=current;bucket.add(b);
            }
            if(!bucket.isEmpty())stats.compare(bucket,base,target,targets,next);
            while(next[0]){stats.targetWithoutCompleteBase++;next[0]=targets.moveToNext();}
        }
        String scope=label(base)+"_TO_"+label(target),status="INTERNAL_CANDIDATE_ONLY";
        row(out,source,scope,"complete_base_buckets",stats.complete,status);
        row(out,source,scope,"partial_base_buckets",stats.partial,status);
        row(out,source,scope,"paired_buckets",stats.paired,status);
        row(out,source,scope,"exact_8_field_matches",stats.exact,status);
        row(out,source,scope,"mismatched_buckets",stats.mismatch,status);
        row(out,source,scope,"missing_target_buckets",stats.missingTarget,status);
        row(out,source,scope,"target_without_complete_base",stats.targetWithoutCompleteBase,status);
        row(out,source,scope,"invalid_base_buckets",stats.invalidBase,"NOT_COMPARABLE");
        row(out,source,scope,"invalid_target_buckets",stats.invalidTarget,"NOT_COMPARABLE");
        row(out,source,scope,"max_absolute_ohlc_delta",stats.paired==0?"NOT_AVAILABLE":Double.toString(stats.maxDelta),status);
    }
}
