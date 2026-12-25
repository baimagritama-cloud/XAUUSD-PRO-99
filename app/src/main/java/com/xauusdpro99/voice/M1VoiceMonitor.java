package com.xauusdpro99.voice;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import com.xauusdpro99.notification.NotificationSettings;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.structure.SupplyDemandEngine;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Owns only the independent, opt-in M1 forecast speech. No trade or price-monitor publication. */
public final class M1VoiceMonitor implements AutoCloseable {
    public static final class Sample {
        public final long epoch,quoteAt,receivedWallMs,liveReceiptNs;
        public final double mid;
        final CandleEngine.Snapshot candles;
        final MarketAlertEngine.Input analysis;
        public Sample(long epoch,long quoteAt,double mid,CandleEngine.Snapshot candles,MarketAlertEngine.Input analysis){
            this(epoch,quoteAt,mid,candles,analysis,0L,0L);
        }
        public Sample(long epoch,long quoteAt,double mid,CandleEngine.Snapshot candles,MarketAlertEngine.Input analysis,long receivedWallMs,long liveReceiptNs){
            this.epoch=epoch;this.quoteAt=quoteAt;this.mid=mid;this.candles=candles;this.analysis=analysis;this.receivedWallMs=receivedWallMs;this.liveReceiptNs=liveReceiptNs;
        }
    }
    private final SharedPreferences settings;
    private final Supplier<Sample> source;
    private final Supplier<VoiceEngine> voice;
    public interface Trace {
        java.util.function.LongConsumer offer(Sample sample,long startNs,long confirmedNs,boolean preview);
    }
    private final Trace trace;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final M1ForecastFeed feed=new M1ForecastFeed();
    private final M1MinuteForecast confirmed=new M1MinuteForecast();
    private volatile boolean closed;
    private long previewOffered=-1L,confirmedOffered=-1L;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener=(prefs,key)->{
        if(NotificationSettings.M1_VOICE.equals(key))wake();
    };
    public M1VoiceMonitor(Context context,Supplier<Sample> source,Supplier<VoiceEngine> voice){
        this(context,source,voice,null);
    }
    public M1VoiceMonitor(Context context,Supplier<Sample> source,Supplier<VoiceEngine> voice,Trace trace){
        this.settings=NotificationSettings.open(context);this.source=source;this.voice=voice;this.trace=trace;
        settings.registerOnSharedPreferenceChangeListener(listener);
        wake();
    }
    private final Runnable pulse=()->poll();
    private void wake(){if(!closed){handler.removeCallbacks(pulse);handler.post(pulse);}}
    private static boolean usable(Sample sample,long now){
        return sample!=null&&sample.quoteAt>0&&sample.quoteAt<=now&&now-sample.quoteAt<=5_000L&&
                Double.isFinite(sample.mid)&&sample.mid>0;
    }
    private boolean stillFresh(M1ForecastVoiceMessage message,long epoch){
        long now=System.currentTimeMillis();
        Sample current=source.get();
        return !closed&&NotificationSettings.m1VoiceEnabled(settings)&&message.fresh(now)&&
                usable(current,now)&&current.epoch==epoch&&
                (message.preview||current.quoteAt>=message.targetMinute)&&
                ("bullish".equals(message.direction)?current.mid<message.target:current.mid>message.target);
    }
    private void poll(){
        if(closed||!NotificationSettings.m1VoiceEnabled(settings))return;
        long now=System.currentTimeMillis(),open=now-Math.floorMod(now,60_000L),offset=now-open;
        boolean preview=M1MinuteForecast.inPreviewWindow(now);
        boolean fallback=offset<=M1ForecastVoiceMessage.CONFIRMED_MS;
        if(preview||fallback){
            long target=preview?open+60_000L:open;
            VoiceEngine engine=voice.get();
            long startNs=android.os.SystemClock.elapsedRealtimeNanos();
            Sample sample=source.get();
            if(engine!=null&&usable(sample,now)&&!engine.m1AlreadyAnnounced(target)&&
                    (preview?previewOffered!=target:confirmedOffered!=target)){
                List<Double> highs=new ArrayList<>(),lows=new ArrayList<>();
                SupplyDemandEngine.Result levels=sample.analysis==null||sample.analysis.zones==null?null:
                    sample.analysis.zones.get(CandleTimeframe.M1);
                if(levels!=null&&"M1".equals(levels.timeframe)&&levels.updatedAtMs>=open&&levels.updatedAtMs<=now&&
                        levels.validity!=null&&levels.validity.startsWith("VALID CLOSED OHLC"))
                    for(SupplyDemandEngine.Zone z:levels.activeZones()){
                        if(z.confirmedAtMs<=0||z.confirmedAtMs>open||z.lower>=z.upper)continue;
                        if(z.type==SupplyDemandEngine.ZoneType.SUPPLY)highs.add(z.lower);
                        else if(z.type==SupplyDemandEngine.ZoneType.DEMAND)lows.add(z.upper);
                    }
                M1ForecastVoiceMessage message=null;
                if(preview){
                    CandleEngine.Snapshot data=feed.preview(now,true,sample.candles,this::wake);
                    M1MinuteForecast.Preview p=M1MinuteForecast.preview(data,now,sample.quoteAt,sample.mid,highs,lows);
                    com.xauusdpro99.data.prediction.VisualForecastAudit.recordM1Preview(p,now,sample.mid);
                    if(p!=null)message=new M1ForecastVoiceMessage(p.targetMinute,true,p.direction,p.target);
                }else if(sample.quoteAt>=open){
                    CandleEngine.Snapshot data=feed.snapshot(now,true,sample.candles,this::wake);
                    M1MinuteForecast.Reading r=confirmed.update(data,now,sample.quoteAt,sample.mid,highs,lows);
                    com.xauusdpro99.data.prediction.VisualForecastAudit.recordM1(r,data,now);
                    if(r.dataStatus==M1MinuteForecast.DataStatus.EVALUATED&&!r.lateEstimate)
                        message=new M1ForecastVoiceMessage(open,false,r.direction,r.target);
                }
                if(message!=null&&stillFresh(message,sample.epoch)){
                    final M1ForecastVoiceMessage offer=message;
                    if(preview)previewOffered=target;else confirmedOffered=target;
                    android.util.Log.i("M1Forecast","M1_VOICE_OFFER targetMinute="+target+" preview="+preview+" lead_ms="+(target-now));
                    java.util.function.LongConsumer exposure=null;
                    if(trace!=null)exposure=trace.offer(sample,startNs,android.os.SystemClock.elapsedRealtimeNanos(),preview);
                    engine.speakM1Forecast(offer,()->stillFresh(offer,sample.epoch),exposure);
                }
            }
        }
        long after=System.currentTimeMillis(),position=Math.floorMod(after,60_000L);
        long delay=position<=10_000L||position>=55_000L?Math.min(250L,60_000L-position):55_000L-position;
        handler.removeCallbacks(pulse);
        handler.postDelayed(pulse,Math.max(1L,delay));
    }
    @Override public void close(){
        closed=true;settings.unregisterOnSharedPreferenceChangeListener(listener);
        handler.removeCallbacksAndMessages(null);feed.close();
    }
}
