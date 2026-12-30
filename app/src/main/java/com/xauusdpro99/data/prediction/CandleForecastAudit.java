package com.xauusdpro99.data.prediction;

import android.content.Context;
import android.util.Log;
import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

/** Shared service/activity process queue. Forecasts have no consumers in the trade engine. */
public final class CandleForecastAudit {
    private static final ThreadPoolExecutor DISK=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(32),r->new Thread(r,"candle-forecast-disk"));
    static {DISK.allowCoreThreadTimeOut(true);}
    private static volatile CandleForecastStore store;
    private static volatile Map<CandleTimeframe,CandleForecastStore.Latest> latest=Collections.emptyMap();
    private static long lastDriftAt;
    private static String lastDriftWarnings="";
    private static final Map<CandleTimeframe,Long> touched=new ConcurrentHashMap<>();
    private CandleForecastAudit(){}
    public static synchronized void initialize(Context context){
        if(store!=null)return;
        VisualForecastAudit.initialize(context);
        ProspectiveDirectionLedger.initialize(context);
        ProspectiveSelectionMonitor.initialize(context);
        CandleForecastStore next=new CandleForecastStore(context);
        store=next;
        DISK.execute(()->{try{latest=next.latest();}catch(RuntimeException e){Log.e("CandleForecast","FORECAST_READ_FAILED",e);}});
    }
    /** Invoked on a completed analysis, not on each tick. Future running OHLC never enters the forecast. */
    public static void observe(MarketAlertEngine.Input input,boolean live,long now){observe(input,live,now,null);}
    public static void observe(MarketAlertEngine.Input input,boolean live,long now,Consumer<CandleForecastEngine.Forecast> onInserted){
        observeWithPathVoice(input,live,now,onInserted==null?null:(f,ignored)->onInserted.accept(f));
    }
    public static void observeWithPathVoice(MarketAlertEngine.Input input,boolean live,long now,BiConsumer<CandleForecastEngine.Forecast,CandlePathVoice> onInserted){
        observeGuarded(input,live,now,onInserted,()->true,()->true);
    }
    /** Service-only ownership/epoch guard; existing Activity API stays unchanged. */
    public static void observeGuarded(MarketAlertEngine.Input input,boolean live,long now,BiConsumer<CandleForecastEngine.Forecast,CandlePathVoice> onInserted,BooleanSupplier ownerCurrent,BooleanSupplier publicationCurrent){
        CandleForecastStore current=store;
        if(current==null||input==null||input.candles==null||!ownerCurrent.getAsBoolean())return;
        try{
            long analysisStarted=android.os.SystemClock.elapsedRealtime();
            List<CandleForecastEngine.Forecast> predictions=CandleForecastEngine.evaluate(input,now,live&&publicationCurrent.getAsBoolean());
            long queued=android.os.SystemClock.elapsedRealtime();
            DISK.execute(()->{
                try{
                    long began=android.os.SystemClock.elapsedRealtime();
                    if(!ownerCurrent.getAsBoolean())return;
                    List<CandleForecastEngine.Forecast> candidates=publicationCurrent.getAsBoolean()?predictions:Collections.emptyList();
                    List<CandleForecastEngine.Forecast> inserted=current.apply(input.candles,candidates,now,System.currentTimeMillis(),ownerCurrent,publicationCurrent);
                    long committed=android.os.SystemClock.elapsedRealtime();
                    long committedWall=System.currentTimeMillis();
                    for(CandleForecastEngine.Forecast f:inserted)Log.i("CandleForecast","FORECAST_LATENCY tf="+f.frame+
                        " close_to_analysis_ms="+(f.generatedAt-f.targetOpen)+" calculation_ms="+(queued-analysisStarted)+
                        " disk_queue_ms="+(began-queued)+" persist_ms="+(committed-began)+
                        " close_to_insert_ms="+(committedWall-f.targetOpen));
                    // Dispatch only AFTER the forecast has been inserted. The dashboard
                    // read is independent and must not hold up valid path/voice delivery.
                    if(ownerCurrent.getAsBoolean()&&publicationCurrent.getAsBoolean())CandlePathAudit.onInserted(input,inserted,onInserted,ownerCurrent,publicationCurrent);
                    if(ownerCurrent.getAsBoolean()){VisualForecastAudit.observeClosedM5(input.candles.get(CandleTimeframe.M5),now);for(CandleTimeframe tf:CandleForecastEngine.FRAMES)AdaptiveDirectionAudit.observeClosed(input.candles.get(tf),now);for(CandleForecastEngine.Forecast f:inserted)AdaptiveDirectionAudit.next(f,input.candles.get(f.frame),committedWall);
                        if(live&&publicationCurrent.getAsBoolean())for(CandleForecastEngine.Forecast f:inserted)
                            ProspectiveDirectionLedger.next(f,input.candles.get(f.frame),committedWall);}
                    latest=current.latest();
                    // Background audit after forecast/voice dispatch, at most once per five minutes.
                    long elapsed=android.os.SystemClock.elapsedRealtime();
                    if(lastDriftAt==0||elapsed-lastDriftAt>=300_000L){
                        lastDriftAt=Math.max(1,elapsed);
                        String warnings=ForecastAccuracyDrift.warningLines(current.driftReport(committedWall));
                        if(!warnings.equals(lastDriftWarnings)){lastDriftWarnings=warnings;if(!warnings.isEmpty())Log.w("ForecastDrift",warnings);}
                    }
                }catch(RuntimeException e){Log.e("CandleForecast","FORECAST_WRITE_FAILED",e);}
            });
        }catch(RejectedExecutionException e){Log.w("CandleForecast","FORECAST_QUEUE_FULL",e);}
        catch(RuntimeException e){Log.e("CandleForecast","FORECAST_ANALYSIS_FAILED",e);}
    }
    /** Called only with validated LIVE source/receipt; latches the exact stored forecast, not its candle before issuance. */
    public static void observeQuote(Long source,long now,double mid){
        VisualForecastAudit.observeQuote(source,now,mid);
        CandleForecastStore current=store;if(current==null)return;
        for(Map.Entry<CandleTimeframe,CandleForecastStore.Latest> e:latest.entrySet()){
            CandleForecastStore.Latest v=e.getValue();CandleTimeframe tf=e.getKey();
            if(v.touchAt>0||!"PENDING".equals(v.result)||!ForecastTargetTouch.eligible(Math.max(v.created,v.storedAt),v.end,source,now)||
                    !ForecastTargetTouch.reached(v.label,v.targetPrice,mid))continue;
            Long previous=touched.put(tf,v.start);
            if(previous!=null&&previous==v.start)continue;
            long at=source;
            try{DISK.execute(()->{try{current.recordTouch(tf,v.start,at);latest=current.latest();}catch(RuntimeException ex){Log.e("CandleForecast","TOUCH_SAVE_FAILED",ex);}});}
            catch(RejectedExecutionException ex){Log.w("CandleForecast","TOUCH_QUEUE_FULL",ex);}
        }
    }
    /** Read only the exact already issued prediction; chat cannot insert or update audit records. */
    public static MarketChatEngine.Prediction chatPrediction(CandleTimeframe tf,long now){
        CandleForecastStore.Latest v=latest.get(tf);
        if(v==null||v.created<=0||v.created>now||v.storedAt>now||v.end<=now||!"PENDING".equals(v.result))return null;
        return new MarketChatEngine.Prediction(v.label,v.model,v.probability,v.evidence,"candle berikutnya",v.targetPrice,
                Double.NaN,Double.NaN,v.created,v.end,v.touchAt>0||Objects.equals(touched.get(tf),v.start));
    }
    public static String currentLine(long now,boolean live){
        StringBuilder out=new StringBuilder("PREDIKSI CANDLE BERIKUTNYA (uji)\n");
        Map<CandleTimeframe,CandleForecastStore.Latest> state=latest;
        for(CandleTimeframe tf:CandleForecastEngine.FRAMES){
            CandleForecastStore.Latest value=state.get(tf);
            if(tf!=CandleTimeframe.M3)out.append(" | ");
            if(live&&value!=null&&now>=value.created&&now<value.end&&"PENDING".equals(value.result)){
                out.append(tf.name()).append(": ").append(value.label).append(" • ").append(value.probability);
                if(Double.isFinite(value.targetPrice)&&value.targetPrice>0)out.append(" ").append(String.format(Locale.US,"%.2f",value.targetPrice)).append(" • ").append(ForecastTargetTouch.status(value.touchAt>0||Objects.equals(touched.get(tf),value.start)));
            }else out.append(tf.name()).append(": menunggu");
        }
        return out.toString();
    }
    public static void readSummary(Consumer<String> callback){
        CandleForecastStore current=store;
        if(current==null){callback.accept("Audit prediksi belum siap.");return;}
        try{DISK.execute(()->{
            String report;
            try{report=current.summary(System.currentTimeMillis())+VisualForecastAudit.evidenceAndDriftReport(System.currentTimeMillis())+AdaptiveDirectionAudit.report();}
            catch(RuntimeException e){Log.e("CandleForecast","FORECAST_READ_FAILED",e);report="Audit prediksi gagal dibaca.";}
            callback.accept(report);
        });}catch(RejectedExecutionException e){callback.accept("Audit prediksi sibuk. Coba lagi.");}
    }
}

