package com.xauusdpro99;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import java.util.*;

/** Device-local research and exact-UTC cross-feed diagnostics; no native writes. */
public final class LocalHistoryResearchAudit {
    private LocalHistoryResearchAudit(){}
    private static final String SOURCE="EVTradeLabs-local";
    private static final long DAY=86400L,WEEK=604800L;
    private static final String ATTRIBUTION="EV Trading Labs (Dukascopy tick aggregation), https://evtradelabs.com/data";
    public static List<LocalHistoryCandidate.Bar> nominalWeeks(List<LocalHistoryCandidate.Bar> daily,long nowSec){
        TreeMap<Long,List<Long>> schedule=new TreeMap<>();
        for(LocalHistoryCandidate.Bar b:daily){
            long start=b.timestamp-Math.floorMod(b.timestamp+4*DAY,WEEK);
            if(start<=0 || start+WEEK>nowSec)continue;
            if(!schedule.containsKey(start)){
                ArrayList<Long> days=new ArrayList<>();
                for(int i=0;i<6;i++)days.add(start+i*DAY);
                schedule.put(start,days);
            }
        }
        return LocalHistoryWeekly.aggregate(daily,schedule,nowSec);
    }
    static void nominalWeekDiagnostics(List<LocalHistoryCandidate.Bar> daily,long nowSec,StringBuilder out){
        TreeMap<Long,Set<Long>> groups=new TreeMap<>();
        for(LocalHistoryCandidate.Bar b:daily){
            long start=b.timestamp-Math.floorMod(b.timestamp+4*DAY,WEEK);
            if(start<=0 || start+WEEK>nowSec)continue;
            groups.computeIfAbsent(start,k->new HashSet<>()).add(b.timestamp);
        }
        int missingWeeks=0,extraWeeks=0,missingDays=0,complete=0;
        for(Map.Entry<Long,Set<Long>> entry:groups.entrySet()){
            long start=entry.getKey();Set<Long> days=entry.getValue();
            int missing=0;
            for(int i=0;i<6;i++)if(!days.contains(start+i*DAY))missing++;
            boolean extra=false;
            for(long day:days)if(day<start || day>start+5*DAY || (day-start)%DAY!=0)extra=true;
            if(missing>0){missingWeeks++;missingDays+=missing;}
            if(extra)extraWeeks++;
            if(missing==0&&!extra)complete++;
        }
        String status="NOMINAL_CALENDAR_UNVERIFIED";
        metric(out,"W1","observed_closed_week_groups",groups.size(),status);
        long span=groups.isEmpty()?0:Math.floorDiv(groups.lastKey()-groups.firstKey(),WEEK)+1;
        long absent=span-groups.size();
        metric(out,"W1","observed_span_week_slots",groups.isEmpty()?"NOT_AVAILABLE":span,status);
        metric(out,"W1","entirely_absent_internal_weeks",groups.isEmpty()?"NOT_AVAILABLE":absent,status);
        metric(out,"W1","missing_daily_slots_including_absent_weeks",groups.isEmpty()?"NOT_AVAILABLE":missingDays+6L*absent,status);
        metric(out,"W1","nominal_complete_groups",complete,status);
        metric(out,"W1","groups_missing_expected_days",missingWeeks,status);
        metric(out,"W1","groups_with_unexpected_days",extraWeeks,status);
        metric(out,"W1","missing_nominal_daily_slots",missingDays,status);
    }
    private static List<LocalHistoryCandidate.Bar> last300(List<LocalHistoryCandidate.Bar> bars){
        return bars.subList(Math.max(0,bars.size()-300),bars.size());
    }
    private static CandleEngine.Snapshot snapshot(CandleTimeframe tf,List<LocalHistoryCandidate.Bar> bars,long now){
        List<Candle> out=new ArrayList<>();
        for(LocalHistoryCandidate.Bar b:last300(bars)){
            long ts=Math.multiplyExact(b.timestamp,1000L);
            if(ts+tf.durationMs>now)continue;
            out.add(new Candle("XAUUSD",tf,ts,b.price(0),b.price(1),b.price(2),b.price(3),0,0,false,"EVTradeLabs candidate BID",0));
        }
        return CandidateResearchSnapshot.create(tf,out,now);
    }
    private static void metric(StringBuilder out,String scope,String key,Object value,String status){
        out.append(scope).append('\t').append(key).append('\t').append(value).append('\t').append(status).append('\n');
    }
    public static String report(SQLiteDatabase db,Map<CandleTimeframe,List<Candle>> nativeRows,long now){
        if(now<=0 || nativeRows==null)throw new IllegalArgumentException();
        StringBuilder out=new StringBuilder("scope\tmetric\tvalue\tstatus\n");
        metric(out,"SOURCE","attribution",ATTRIBUTION,"LOCAL_RESEARCH_ONLY");
        metric(out,"SOURCE","price_semantics","EVTradeLabs BID/ASK vs BiQuote MID","NOT_INTERCHANGEABLE");
        metric(out,"SOURCE","production_promotion","BLOCKED","NO_APPROVED_EQUIVALENCE");
        db.beginTransactionNonExclusive();
        try{
            List<LocalHistoryCandidate.Bar> daily=LocalHistoryReadback.readClosed(db,SOURCE,86400,10000,now/1000L);
            List<LocalHistoryCandidate.Bar> weekly=nominalWeeks(daily,now/1000L);
            int capped=0,nominalCapped=0;
            for(CandleTimeframe tf:CandleTimeframe.values()){
                List<LocalHistoryCandidate.Bar> bars=tf==CandleTimeframe.W1?weekly:
                    LocalHistoryReadback.readClosed(db,SOURCE,(int)(tf.durationMs/1000),300,now/1000L);
                CandleEngine.Snapshot snap=snapshot(tf,bars,now);
                IndicatorEngine.Result historical=new IndicatorEngine().calculateForChart(snap,null,now);
                IndicatorEngine.Result trading=new IndicatorEngine().calculate(snap,null,now);
                String scope=tf.name();
                String status=tf==CandleTimeframe.W1?"NOMINAL_SUNDAY_FRIDAY_UNVERIFIED":"CANDIDATE_BID_STALE";
                metric(out,scope,"closed_capped",snap.closed.size(),status);
                metric(out,scope,"missing_to_300",Math.max(0,300-snap.closed.size()),status);
                metric(out,scope,"candidate_capacity_percent",100.0*snap.closed.size()/300,status);
                metric(out,scope,"candidate_depth_status",snap.closed.size()==300?"DEPTH_MET":"DEPTH_NOT_MET",status);
                metric(out,scope,"production_eligible","NO","LOCAL_RESEARCH_ONLY");
                metric(out,scope,"first_closed_open_utc_ms",snap.closed.isEmpty()?"NOT_AVAILABLE":snap.closed.get(0).openTimeMs,status);
                metric(out,scope,"last_closed_open_utc_ms",snap.closed.isEmpty()?"NOT_AVAILABLE":snap.closed.get(snap.closed.size()-1).openTimeMs,status);
                nominalCapped+=snap.closed.size();if(tf!=CandleTimeframe.W1)capped+=snap.closed.size();
                metric(out,scope,"trading_validity",trading.validity,"MUST_NOT_BE_LIVE");
                if(trading.validity==IndicatorEngine.Validity.LIVE)throw new IllegalStateException("Candidate became LIVE");
                Double[] values={historical.rsi14,historical.momentum14,historical.adx14,historical.plusDi14,historical.minusDi14,
                    historical.ema10,historical.ema20,historical.ema50,historical.ema100,historical.ema200,
                    historical.tenkan9,historical.kijun26,historical.senkouA,historical.senkouB52,
                    historical.atr14,historical.atrPercent,historical.atrVsAverage};
                String[] labels={"RSI14","Momentum14","ADX14","PlusDI14","MinusDI14","EMA10","EMA20","EMA50","EMA100","EMA200","Tenkan9","Kijun26","SenkouA","SenkouB52","ATR14","ATRPercent","ATRVsAverage"};
                int finite=0;
                for(int i=0;i<values.length;i++){
                    boolean ok=values[i]!=null && Double.isFinite(values[i]);
                    if(ok)finite++;
                    metric(out,scope,labels[i],ok?values[i]:"NOT_AVAILABLE",status);
                }
                metric(out,scope,"finite_indicators",finite,status);
                metric(out,scope,"unavailable_indicators",values.length-finite,status);
                metric(out,scope,"indicator_numeric_coverage_percent",100.0*finite/values.length,status);
                metric(out,scope,"swing_support_count",historical.swingSupports.size(),status);
                metric(out,scope,"swing_resistance_count",historical.swingResistances.size(),status);
                metric(out,scope,"production_pivots","WITHHELD","NO_LIVE_D1");
                if(tf.nativeSupported)compare(db,tf,nativeRows.get(tf),now,out);
            }
            if(!daily.isEmpty()){
                LocalHistoryCandidate.Bar d=daily.get(daily.size()-1);
                if(d.timestamp+DAY<=now/1000){
                    double high=d.price(1),low=d.price(2),p=(high+low+d.price(3))/3d,range=high-low;
                    String status="CANDIDATE_BID_DAILY_PIVOT_ONLY";
                    metric(out,"D1_PIVOT","pivot",p,status);
                    metric(out,"D1_PIVOT","r1",2*p-low,status);metric(out,"D1_PIVOT","s1",2*p-high,status);
                    metric(out,"D1_PIVOT","r2",p+range,status);metric(out,"D1_PIVOT","s2",p-range,status);
                    metric(out,"D1_PIVOT","r3",2*p+high-2*low,status);metric(out,"D1_PIVOT","s3",2*p-2*high+low,status);
                }
            }
            metric(out,"TOTAL","capped_excluding_unverified_w1",capped,"NOT_PRODUCTION_CAPACITY");
            metric(out,"TOTAL","capped_including_nominal_w1",nominalCapped,"NOT_PRODUCTION_CAPACITY");
            metric(out,"W1","nominal_complete_weeks",weekly.size(),"CALENDAR_UNVERIFIED");
            nominalWeekDiagnostics(daily,now/1000L,out);
            db.setTransactionSuccessful();
            return out.toString();
        }finally{db.endTransaction();}
    }
    private static void compare(SQLiteDatabase db,CandleTimeframe tf,List<Candle> refs,long now,StringBuilder out){
        long eligible=0,paired=0,outside=0,firstNative=Long.MAX_VALUE;double maxOutside=0;
        double[] fieldMax=new double[4],fieldSum=new double[4];
        long[] fieldWorst=new long[4];
        long worstTimestamp=0;
        String scope=tf.name()+"_CROSS_FEED";
        List<Candle> list=refs==null?Collections.emptyList():refs;
        boolean table;
        try(Cursor c=db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name='local_history_candidate'",null)){table=c.moveToFirst();}
        Set<Long> seen=new HashSet<>();
        for(Candle ref:list){
            if(ref==null || ref.timeframe!=tf || ref.isOpen || !"BiQuote OHLC SQLite".equals(ref.source) ||
                !CandleEngine.isValid(ref,now) || ref.receivedAtMs<ref.closeTimeMs() || ref.receivedAtMs>now ||
                ref.openTimeMs%1000!=0 || !seen.add(ref.openTimeMs))continue;
            eligible++;
            firstNative=Math.min(firstNative,ref.openTimeMs/1000L);
            if(!table)continue;
            try(Cursor c=db.rawQuery("SELECT o,h,l,c,ao,ah,al,ac FROM local_history_candidate WHERE source=? AND seconds=? AND ts=?",
                new String[]{SOURCE,Long.toString(tf.durationMs/1000),Long.toString(ref.openTimeMs/1000)})){
                if(!c.moveToFirst())continue;
                double[] mid={ref.open,ref.high,ref.low,ref.close};
                boolean valid=true;for(int i=0;i<4;i++)if(!Double.isFinite(c.getDouble(i))||!Double.isFinite(c.getDouble(i+4))||c.getDouble(i)>c.getDouble(i+4))valid=false;
                if(!valid)continue;
                paired++;boolean mismatch=false;
                for(int i=0;i<4;i++){
                    // A same-tick mid lies within corresponding bid/ask extrema.
                    // Distinct feeds and independent extrema mean no proof of equivalence.
                    double distance=Math.max(0,Math.max(c.getDouble(i)-mid[i],mid[i]-c.getDouble(i+4)));
                    fieldSum[i]+=distance;
                    if(distance>fieldMax[i]){fieldMax[i]=distance;fieldWorst[i]=ref.openTimeMs/1000L;}
                    if(distance>0){mismatch=true;if(distance>maxOutside){maxOutside=distance;worstTimestamp=ref.openTimeMs/1000L;}}
                }
                if(mismatch)outside++;
            }
        }
        String status="DIAGNOSTIC_ONLY_NOT_EQUIVALENCE";
        metric(out,scope,"native_eligible",eligible,status);metric(out,scope,"exact_utc_overlap",paired,status);
        metric(out,scope,"outside_bid_ask_envelope_bars",outside,status);
        metric(out,scope,"max_outside_envelope_delta",paired==0?"NOT_AVAILABLE":maxOutside,status);
        metric(out,scope,"native_overlap_percent",eligible==0?"NOT_AVAILABLE":100.0*paired/eligible,status);
        metric(out,scope,"outside_envelope_percent",paired==0?"NOT_AVAILABLE":100.0*outside/paired,status);
        metric(out,scope,"worst_outside_open_utc_seconds",worstTimestamp==0?"NOT_AVAILABLE":worstTimestamp,status);
        String[] fields={"open","high","low","close"};
        for(int i=0;i<fields.length;i++){
            metric(out,scope,fields[i]+"_max_outside_delta",paired==0?"NOT_AVAILABLE":fieldMax[i],status);
            metric(out,scope,fields[i]+"_mean_outside_delta",paired==0?"NOT_AVAILABLE":fieldSum[i]/paired,status);
            metric(out,scope,fields[i]+"_worst_open_utc_seconds",fieldWorst[i]==0?"NOT_AVAILABLE":fieldWorst[i],status);
        }
        metric(out,scope,"equivalence","NOT_ESTABLISHED",status);
        long seconds=tf.durationMs/1000L;
        Long lastCandidate=null;
        if(table){
            try(Cursor c=db.rawQuery("SELECT MAX(ts) FROM local_history_candidate WHERE source=? AND seconds=? AND ts<=?",
                new String[]{SOURCE,Long.toString(seconds),Long.toString(now/1000L-seconds)})){
                if(c.moveToFirst()&&!c.isNull(0))lastCandidate=c.getLong(0);
            }
        }
        String gapStatus="NOMINAL_SLOTS_UNCLASSIFIED";
        long candidateCount=0,internalMissing=0,internalGaps=0,largestGap=0;
        Long previous=null,largestGapAfter=null;
        if(table){
            try(Cursor c=db.rawQuery("SELECT ts FROM local_history_candidate WHERE source=? AND seconds=? AND ts<=? ORDER BY ts",
                new String[]{SOURCE,Long.toString(seconds),Long.toString(now/1000L-seconds)})){
                while(c.moveToNext()){
                    long ts=c.getLong(0);candidateCount++;
                    if(previous!=null){
                        long missing=Math.max(0L,Math.floorDiv(ts-previous,seconds)-1L);
                        if(missing>0){internalGaps++;internalMissing+=missing;
                            if(missing>largestGap){largestGap=missing;largestGapAfter=previous;}}
                    }
                    previous=ts;
                }
            }
        }
        metric(out,scope,"candidate_closed_rows",candidateCount,gapStatus);
        metric(out,scope,"candidate_internal_gap_intervals",candidateCount<2?"NOT_AVAILABLE":internalGaps,gapStatus);
        metric(out,scope,"candidate_internal_missing_slots",candidateCount<2?"NOT_AVAILABLE":internalMissing,gapStatus);
        metric(out,scope,"candidate_largest_internal_gap_slots",candidateCount<2?"NOT_AVAILABLE":largestGap,gapStatus);
        metric(out,scope,"candidate_largest_gap_after_utc_seconds",largestGapAfter==null?"NOT_AVAILABLE":largestGapAfter,gapStatus);
        metric(out,scope,"candidate_last_closed_open_utc_seconds",lastCandidate==null?"NOT_AVAILABLE":lastCandidate,gapStatus);
        metric(out,scope,"native_first_eligible_open_utc_seconds",eligible==0?"NOT_AVAILABLE":firstNative,gapStatus);
        metric(out,scope,"nominal_bridge_missing_slots",lastCandidate==null||eligible==0?"NOT_AVAILABLE":
            Math.max(0L,Math.floorDiv(firstNative-lastCandidate,seconds)-1L),gapStatus);
    }
}
