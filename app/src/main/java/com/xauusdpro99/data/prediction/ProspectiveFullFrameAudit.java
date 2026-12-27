package com.xauusdpro99.data.prediction;

import android.util.Log;
import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.pattern.CandlePatternEngine;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Low-priority, audit-only full-frame lane. Existing published NEXT_CLOSE and M1
 * predictions are captured at their original hooks; other frames get a separately
 * labelled prospective research baseline, never masquerading as published forecasts. */
public final class ProspectiveFullFrameAudit {
    private static final String TAG="ProspectiveFullFrame";
    private static final ThreadPoolExecutor EXEC=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(2),r->new Thread(r,"prospective-full-frame"));
    private static final EnumMap<CandleTimeframe,Long> attempted=new EnumMap<>(CandleTimeframe.class);
    static {EXEC.allowCoreThreadTimeOut(true);}
    private ProspectiveFullFrameAudit(){}
    private static <T> Map<CandleTimeframe,T> copy(Map<CandleTimeframe,T> source){
        EnumMap<CandleTimeframe,T> m=new EnumMap<>(CandleTimeframe.class);
        if(source!=null)m.putAll(source);return Collections.unmodifiableMap(m);
    }
    static MarketAlertEngine.Input freeze(MarketAlertEngine.Input in){
        EnumMap<CandleTimeframe,List<CandlePatternEngine.Pattern>> p=new EnumMap<>(CandleTimeframe.class);
        if(in.patterns!=null)for(Map.Entry<CandleTimeframe,List<CandlePatternEngine.Pattern>> e:in.patterns.entrySet())
            if(e.getValue()!=null)p.put(e.getKey(),Collections.unmodifiableList(new ArrayList<>(e.getValue())));
        return new MarketAlertEngine.Input(copy(in.candles),copy(in.indicators),copy(in.structures),
                copy(in.zones),Collections.unmodifiableMap(p),Collections.emptyList(),in.nowMs);
    }
    public static void offer(MarketAlertEngine.Input in,boolean fresh,BooleanSupplier current){offer(in,fresh,current,false);}
    public static void offerFast(MarketAlertEngine.Input in,boolean fresh,BooleanSupplier current){offer(in,fresh,current,true);}
    private static void offer(MarketAlertEngine.Input in,boolean fresh,BooleanSupplier current,boolean fast){
        if(!fresh||in==null||in.candles==null||current==null||!current.getAsBoolean())return;
        MarketAlertEngine.Input frozen=freeze(in);
        try{EXEC.execute(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            try{
                if(!current.getAsBoolean())return;
                long now=System.currentTimeMillis();
                for(CandleTimeframe tf:CandleTimeframe.values())ProspectiveDirectionLedger.observeClosed(frozen.candles.get(tf),now);
                // For frames with real next-close publication, keep the actual inserted
                // forecast instead; M1 gets an explicitly separate research lane too.
                for(CandleTimeframe tf:CandleTimeframe.values()){
                    if(tf==CandleTimeframe.W1||CandleForecastEngine.supports(tf)||!current.getAsBoolean()||(fast&&tf!=CandleTimeframe.M1&&tf!=CandleTimeframe.M2))continue;
                    CandleEngine.Snapshot snap=frozen.candles.get(tf);
                    if(snap==null||snap.closed.isEmpty())continue;
                    long window=snap.closed.get(snap.closed.size()-1).closeTimeMs();
                    now=System.currentTimeMillis();
                    if(!CandleForecastEngine.onTime(window,now)||Objects.equals(attempted.get(tf),window))continue;
                    CandleForecastEngine.Forecast f=CandleForecastEngine.auditNextClose(frozen,tf,now);
                    if(f==null)continue;
                    long issued=System.currentTimeMillis();
                    if(current.getAsBoolean()&&CandleForecastEngine.onTime(window,issued)){
                        ProspectiveDirectionLedger.auditNext(f,snap,issued);
                        attempted.put(tf,window);
                    }
                }
                if(!fast)ProspectiveSelectionMonitor.reviewDue();
            }catch(RuntimeException e){Log.w(TAG,"AUDIT_ONLY_FAILED",e);}
        });}catch(RejectedExecutionException busy){Log.w(TAG,"AUDIT_ONLY_BUSY");}
    }
}
