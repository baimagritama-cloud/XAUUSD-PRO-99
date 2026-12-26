package com.xauusdpro99;

import android.content.Context;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.prediction.*;
import java.util.*;

/** Runs only on the existing audit worker, with read-only research outputs. */
final class AdaptiveAccuracyReport {
    private AdaptiveAccuracyReport(){}
    static String run(Context ctx,long now){
        EnumMap<CandleTimeframe,List<Candle>> nativeRows=new EnumMap<>(CandleTimeframe.class);
        String warning="";
        if(ctx.getDatabasePath("biquote_ohlc.db").isFile()){
            CandleStore store=null;
            try{
            store=new CandleStore(ctx);
            int cap=HistoricalDirectionTransfer.MAX_NATIVE;
            List<Candle> m1=store.loadNative(CandleTimeframe.M1,cap*3,now);
            List<Candle> h4=store.loadNative(CandleTimeframe.H4,cap*3,now);
            for(CandleTimeframe tf:CandleTimeframe.values()){
                if(Thread.currentThread().isInterrupted())throw new IllegalStateException("Audit interrupted");
                try{
                    if(tf==CandleTimeframe.M1)nativeRows.put(tf,tail(m1,cap));
                    else if(tf==CandleTimeframe.H4)nativeRows.put(tf,tail(h4,cap));
                    else if(tf.nativeSupported)nativeRows.put(tf,store.loadNative(tf,tf==CandleTimeframe.H1?D1HourlyForecastEngine.HISTORY_LIMIT:cap,now));
                    else if(tf.isAggregatedFromM1())nativeRows.put(tf,HistoricalDirectionTransfer.derive(tf,tail(m1,cap*(int)(tf.durationMs/CandleTimeframe.M1.durationMs)),now));
                    else if(tf.isAggregatedFromH4())nativeRows.put(tf,HistoricalDirectionTransfer.derive(tf,tail(h4,cap*(int)(tf.durationMs/CandleTimeframe.H4.durationMs)),now));
                }catch(IllegalArgumentException invalid){warning+="\n"+tf+": arsip native/aggregasi tidak valid.";}
            }
        }catch(RuntimeException e){
            if(Thread.currentThread().isInterrupted())throw e;
            warning+="\nHistori native tidak tersedia: "+e.getClass().getSimpleName();
            }finally{if(store!=null)store.close();}
        }else warning="\nHistori native belum tersedia.";
        return RegimeAccuracyReplay.run(nativeRows,now)+warning+
            D1HourlyAccuracyReadback.run(ctx,nativeRows,now);
    }
    private static List<Candle> tail(List<Candle> rows,int limit){return rows.subList(Math.max(0,rows.size()-limit),rows.size());}
}
