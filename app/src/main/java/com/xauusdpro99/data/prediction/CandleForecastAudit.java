package com.xauusdpro99.data.prediction;

import android.content.Context;
import android.util.Log;
import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Shared service/activity process queue. Forecasts have no consumers in the trade engine. */
public final class CandleForecastAudit {
    private static final ThreadPoolExecutor DISK=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(32),r->new Thread(r,"candle-forecast-disk"));
    static {DISK.allowCoreThreadTimeOut(true);}
    private static volatile CandleForecastStore store;
    private static volatile Map<CandleTimeframe,CandleForecastStore.Latest> latest=Collections.emptyMap();
    private CandleForecastAudit(){}
    public static synchronized void initialize(Context context){
        if(store!=null)return;
        CandleForecastStore next=new CandleForecastStore(context);
        store=next;
        DISK.execute(()->{try{latest=next.latest();}catch(RuntimeException e){Log.e("CandleForecast","FORECAST_READ_FAILED",e);}});
    }
    /** Invoked on a completed analysis, not on each tick. Future running OHLC never enters the forecast. */
    public static void observe(MarketAlertEngine.Input input,boolean live,long now){observe(input,live,now,null);}
    public static void observe(MarketAlertEngine.Input input,boolean live,long now,Consumer<CandleForecastEngine.Forecast> onInserted){
        CandleForecastStore current=store;
        if(current==null||input==null||input.candles==null)return;
        try{
            List<CandleForecastEngine.Forecast> predictions=CandleForecastEngine.evaluate(input,now,live);
            DISK.execute(()->{
                try{
                    List<CandleForecastEngine.Forecast> inserted=current.apply(input.candles,predictions,now,System.currentTimeMillis());
                    latest=current.latest();
                    if(onInserted!=null)for(CandleForecastEngine.Forecast f:inserted){
                        try{onInserted.accept(f);}catch(RuntimeException e){Log.w("CandleForecast","FORECAST_VOICE_DISPATCH_FAILED",e);}
                    }
                    try{CandlePathAudit.onInserted(input,inserted);}catch(RuntimeException e){Log.w("CandleForecast","PATH_DISPATCH_FAILED",e);}
                }catch(RuntimeException e){Log.e("CandleForecast","FORECAST_WRITE_FAILED",e);}
            });
        }catch(RejectedExecutionException e){Log.w("CandleForecast","FORECAST_QUEUE_FULL",e);}
        catch(RuntimeException e){Log.e("CandleForecast","FORECAST_ANALYSIS_FAILED",e);}
    }
    public static String currentLine(long now,boolean live){
        StringBuilder out=new StringBuilder("PREDIKSI CANDLE BERIKUTNYA (uji)\n");
        Map<CandleTimeframe,CandleForecastStore.Latest> state=latest;
        for(CandleTimeframe tf:CandleForecastEngine.FRAMES){
            CandleForecastStore.Latest value=state.get(tf);
            if(tf!=CandleTimeframe.M3)out.append(" | ");
            out.append(tf.name()).append(": ").append(live&&value!=null&&now>=value.created&&now<value.end&&"PENDING".equals(value.result)?value.label:"menunggu");
        }
        return out.toString();
    }
    public static void readSummary(Consumer<String> callback){
        CandleForecastStore current=store;
        if(current==null){callback.accept("Audit prediksi belum siap.");return;}
        try{DISK.execute(()->{
            String report;
            try{report=current.summary(System.currentTimeMillis());}
            catch(RuntimeException e){Log.e("CandleForecast","FORECAST_READ_FAILED",e);report="Audit prediksi gagal dibaca.";}
            callback.accept(report);
        });}catch(RejectedExecutionException e){callback.accept("Audit prediksi sibuk. Coba lagi.");}
    }
}
