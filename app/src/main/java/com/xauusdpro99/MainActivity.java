package com.xauusdpro99;

import android.app.Activity;
import android.app.AlertDialog;
import android.Manifest;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.Toast;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.xauusdpro99.data.connection.BiquoteConnectionEngine;
import com.xauusdpro99.data.news.EconomicNewsEngine;
import com.xauusdpro99.data.news.EconomicCalendarClient;
import com.xauusdpro99.data.news.CalendarCredentialStore;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.alert.MonitoringTrendContext;
import com.xauusdpro99.data.alert.MarketAlertOutcomeAudit;
import com.xauusdpro99.data.prediction.CandleForecastAudit;
import com.xauusdpro99.data.prediction.CandlePathAudit;
import com.xauusdpro99.data.prediction.CandlePathVoice;
import com.xauusdpro99.data.prediction.CandleForecastEngine;
import com.xauusdpro99.data.prediction.ChartTimeframeForecast;
import com.xauusdpro99.data.prediction.M5HorizonForecast;
import com.xauusdpro99.data.connection.BiquoteTick;
import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.data.candle.MultiTimeframeEngine;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.pattern.CandlePatternEngine;
import com.xauusdpro99.data.structure.MarketStructureEngine;
import com.xauusdpro99.data.structure.SupplyDemandEngine;
import com.xauusdpro99.data.signal.SignalScoringEngine;
import com.xauusdpro99.data.signal.SignalFrequencyController;
import com.xauusdpro99.data.signal.EntryRiskEngine;
import com.xauusdpro99.data.signal.MarketJourneyEngine;
import com.xauusdpro99.voice.VoiceEngine;
import com.xauusdpro99.notification.NotificationCenter;
import com.xauusdpro99.notification.MarketReplay;
import com.xauusdpro99.notification.MarketReplayStore;
import com.xauusdpro99.notification.NotificationPolicy;
import com.xauusdpro99.notification.NotificationSettings;
import com.xauusdpro99.monitoring.MarketMonitoringService;
import com.xauusdpro99.monitoring.MonitoringWorkScheduler;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import java.text.DateFormat;
import java.util.Date;
import java.util.Map;

public final class MainActivity extends Activity implements BiquoteConnectionEngine.Listener, MultiTimeframeEngine.Listener {
    // Process-scoped guard survives Activity recreation; SQLite remains the durable authority.
    private static final java.util.concurrent.atomic.AtomicBoolean LOCAL_HISTORY_IMPORT_RUNNING=new java.util.concurrent.atomic.AtomicBoolean();
    private static volatile String localHistoryImportStatus="Belum ada hasil impor pada proses ini";
    private TextView price, bidAsk, timestamp, status, source, log, candleSummary, indicatorSummary, patternSummary, structureSummary, supplySummary, signalSummary, entryRiskSummary, marketJourneySummary, alertSummary;
    private LinearLayout pageHost;
    private LinearLayout mainNavigationRow;
    private final Button[] primaryPageButtons=new Button[6];
    private final java.util.List<View> appPages=new java.util.ArrayList<>();
    private LiveCandleChartView chartView;
    private LinearLayout chatSplit,chatChartColumn;
    private MarketChatPanel chatPanel;
    private android.app.Dialog chatDialog;
    private CandleTimeframe lastChatTimeframe;
    private final java.util.concurrent.ExecutorService chatWorker=java.util.concurrent.Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"MarketChatAnalysis");t.setDaemon(true);return t;
    });
    private com.xauusdpro99.data.candle.M1MinuteForecast.Reading chatMinuteReading;
    private final java.util.EnumMap<CandleTimeframe,ChartTimeframeForecast.Reading> chatChartReadings=new java.util.EnumMap<>(CandleTimeframe.class);

    private CandleTimeframe selectedTimeframe=CandleTimeframe.M1;
    private BaimHeaderView baimHeader;
    private final java.util.EnumMap<CandleTimeframe,Button> timeframeButtons=new java.util.EnumMap<>(CandleTimeframe.class);
    private final Handler timeframeHandler=new Handler(Looper.getMainLooper());
    private android.widget.HorizontalScrollView timeframeScroll;
    private void revealSelectedTimeframe(){
        if(timeframeScroll==null)return;
        timeframeScroll.post(()->{
            Button button=timeframeButtons.get(selectedTimeframe);
            if(button==null)return;
            int left=button.getLeft(), right=button.getRight();
            int x=timeframeScroll.getScrollX(), width=timeframeScroll.getWidth();
            if(left<x)timeframeScroll.scrollTo(left,0);
            else if(right>x+width)timeframeScroll.scrollTo(right-width,0);
        });
    }
    private TextView digitalClock, robotSpeechCaption;
    private TimestampTickerView timestampTicker;
    private java.time.LocalDate lastTickerDate;
    private String fullConnectionStatus="DISCONNECTED";
    private boolean liveStatusPulsing;
    static final class LivePulseSpan extends android.text.style.CharacterStyle implements android.text.style.UpdateAppearance {
        @Override public void updateDrawState(android.text.TextPaint ds){
            boolean bright=(android.os.SystemClock.uptimeMillis()/500L)%2L==0L;
            ds.setColor(bright?0xFF20C997:0xFF0A4232);
        }
    }
    // Preserve the original robotic typeface; add synthetic weight only to the time line.
    static final class HeaderTimeWeightSpan extends android.text.style.MetricAffectingSpan {
        @Override public void updateDrawState(android.text.TextPaint paint){paint.setFakeBoldText(true);}
        @Override public void updateMeasureState(android.text.TextPaint paint){paint.setFakeBoldText(true);}
    }
    private static CharSequence styledHeaderClock(String value){
        int lineBreak=value.indexOf('\n');
        if(lineBreak<0)return value;
        android.text.SpannableString styled=new android.text.SpannableString(value);
        int flags=android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
        styled.setSpan(new android.text.style.ForegroundColorSpan(0xFFFFFFFF),0,lineBreak,flags);
        styled.setSpan(new android.text.style.ForegroundColorSpan(0xFF36BFFF),lineBreak+1,value.length(),flags);
        styled.setSpan(new HeaderTimeWeightSpan(),0,lineBreak,flags);
        return styled;
    }
    private Button liveChartNav;
    private final Runnable clockPulse=new Runnable(){
        @Override public void run(){
            if(digitalClock!=null){
                java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("HH:mm:ss 'WIB'\ndd MMM yyyy",new java.util.Locale("id","ID"));
                fmt.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Jakarta"));
                String clockText=fmt.format(new java.util.Date());
                if(!android.text.TextUtils.equals(digitalClock.getText(),clockText))digitalClock.setText(styledHeaderClock(clockText));
                boolean bright=(android.os.SystemClock.uptimeMillis()/500L)%2L==0L;
                if(liveStatusPulsing&&status!=null)status.invalidate();
                if(liveChartNav!=null)liveChartNav.setAlpha(bright?1f:.78f);
            }
            if(robotSpeechCaption!=null){
                String speech=VoiceEngine.visualSpeechText();
                String caption=speech.isEmpty()?"Assistant Ready":speech;
                if(!android.text.TextUtils.equals(robotSpeechCaption.getText(),caption)){
                    robotSpeechCaption.setText(caption);
                    robotSpeechCaption.setContentDescription(caption);
                    String lower=speech.toLowerCase(java.util.Locale.ROOT);
                    robotSpeechCaption.setTextColor(lower.contains("bearish")?0xFFFF8798:lower.contains("bullish")?0xFF70FFB5:0xFFFFD740);
                }
            }
            timeframeHandler.postDelayed(this,500L);
        }
    };
    private boolean timeframeBlinkOn=true;
    private final Runnable timeframeBlink=new Runnable(){
        @Override public void run(){
            timeframeBlinkOn=!timeframeBlinkOn;
            renderTimeframeMarker();
            timeframeHandler.postDelayed(this,600L);
        }
    };
    private void renderTimeframeMarker(){
        for(Map.Entry<CandleTimeframe,Button> entry:timeframeButtons.entrySet()){
            boolean active=entry.getKey()==selectedTimeframe;
            Button button=entry.getValue();
            if(button.isSelected()!=active)button.setSelected(active);
            int padding=dp(2);
            if(button.getCompoundDrawablePadding()!=padding)button.setCompoundDrawablePadding(padding);
            android.graphics.drawable.Drawable existing=button.getCompoundDrawables()[0];
            if(!active){
                if(existing!=null)button.setCompoundDrawables(null,null,null,null);
                continue;
            }
            int markerColor=timeframeBlinkOn?0xFFFFD166:0xFF756438;
            if(existing instanceof android.graphics.drawable.GradientDrawable){
                // Blink changes paint only. Reinstalling drawables on every card
                // triggered unnecessary layout work on the main thread.
                android.graphics.drawable.GradientDrawable marker=(android.graphics.drawable.GradientDrawable)existing;
                if(marker.getColor()==null||marker.getColor().getDefaultColor()!=markerColor){
                    marker.setColor(markerColor);
                    button.invalidate();
                }
            }else{
                android.graphics.drawable.GradientDrawable marker=new android.graphics.drawable.GradientDrawable();
                marker.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                marker.setColor(markerColor);
                marker.setBounds(0,0,dp(5),dp(5));
                button.setCompoundDrawables(marker,null,null,null);
            }
        }
    }
    private final com.xauusdpro99.data.candle.M1MinuteForecast m1MinuteForecast=new com.xauusdpro99.data.candle.M1MinuteForecast();
    private final com.xauusdpro99.data.candle.M1ForecastFeed m1ForecastFeed=new com.xauusdpro99.data.candle.M1ForecastFeed();
    private final java.text.SimpleDateFormat m1MinuteFormat=new java.text.SimpleDateFormat("HH:mm",java.util.Locale.getDefault());
    private final java.text.SimpleDateFormat forecastAnchorFormat=new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.getDefault());
    private boolean chartActivityResumed;
    private final ChartTimeframeForecast cardForecasts=new ChartTimeframeForecast();
    private final M5HorizonForecast.Tracker m5HorizonForecasts=new M5HorizonForecast.Tracker();
    private final java.text.NumberFormat cardPriceFormat=java.text.NumberFormat.getNumberInstance(new java.util.Locale("id","ID"));
    private TextView m1ForecastPanelText;
    private final Map<CandleTimeframe,ForecastMarqueeView> forecastBodies=new java.util.EnumMap<>(CandleTimeframe.class);
    private long m1DiagnosticMinute=-1L;
    private String m1DiagnosticState="";
    private long m1LastEvaluatedMinute=-1L;
    private String m1PreviewDiagnostic="";
    private boolean m1ChartVisible(){
        return chartActivityResumed&&!appPages.isEmpty()&&appPages.get(0).isShown();
    }
    private final Runnable m1DataReady=()->timeframeHandler.post(()->{
        if(m1ChartVisible()&&!isDestroyed())renderM1ForecastOnly();
    });
    // The first request is aligned to the minute, rather than drifting behind the
    // one-second all-timeframe/indicator render. Quote arrivals and the REST callback
    // can independently complete the render once both required inputs are ready.
    private final Runnable m1BoundaryPulse=new Runnable(){
        @Override public void run(){
            if(!chartActivityResumed)return;
            if(m1ChartVisible())renderM1ForecastOnly();
            long now=System.currentTimeMillis();
            long offset=Math.floorMod(now,CandleTimeframe.M1.durationMs);
            long first=com.xauusdpro99.data.candle.M1ForecastFeed.FIRST_REQUEST_MS;
            long previewAt=CandleTimeframe.M1.durationMs-com.xauusdpro99.data.candle.M1MinuteForecast.PREVIEW_WINDOW_MS;
            long delay=offset<first?first-offset:offset<previewAt?previewAt-offset:CandleTimeframe.M1.durationMs-offset+first;
            timeframeHandler.postDelayed(this,Math.max(1L,delay));
        }
    };
    private void renderM1ForecastOnly(){
        Button raw=timeframeButtons.get(CandleTimeframe.M1);
        if(!(raw instanceof TimeframeTrendButton))return;
        boolean serviceOwner=backgroundMonitoring||MarketMonitoringService.isActive();
        MarketAlertEngine.Input source=connectionStatus==BiquoteConnectionEngine.Status.LIVE?
                (serviceOwner?MarketMonitoringService.currentTrendAnalysis():latestAlertAnalysis):null;
        CandleEngine.Snapshot shared=(serviceOwner?MarketMonitoringService.currentCandleSnapshots():latestSnapshots).get(CandleTimeframe.M1);
        QuoteObservation quote=quoteObservation;
        boolean fresh=voiceMarketFresh(quote);
        long now=System.currentTimeMillis();
        Long at=fresh?com.xauusdpro99.data.candle.M1MinuteForecast.quoteTimeForChart(
                quote.sourceAt,quote.receivedAt,now,quote.tick.quoteAgeSeconds):null;
        renderM1ForecastOnly((TimeframeTrendButton)raw,source,shared,quote,at,now,fresh);
    }
    private void renderM1ForecastOnly(TimeframeTrendButton button,MarketAlertEngine.Input source,
                                      CandleEngine.Snapshot shared,QuoteObservation quote,
                                      Long chartQuoteAt,long now,boolean freshQuote){
        List<Double> highs=new ArrayList<>(),lows=new ArrayList<>();
        long open=now-Math.floorMod(now,CandleTimeframe.M1.durationMs);
        SupplyDemandEngine.Result levels=source==null||source.zones==null?null:source.zones.get(CandleTimeframe.M1);
        if(levels!=null&&"M1".equals(levels.timeframe)&&levels.updatedAtMs>=open&&levels.updatedAtMs<=now&&
                levels.validity!=null&&levels.validity.startsWith("VALID CLOSED OHLC")){
            for(SupplyDemandEngine.Zone z:levels.activeZones()){
                if(z.confirmedAtMs<=0||z.confirmedAtMs>open||z.lower>=z.upper)continue;
                if(z.type==SupplyDemandEngine.ZoneType.SUPPLY)highs.add(z.lower);
                else if(z.type==SupplyDemandEngine.ZoneType.DEMAND)lows.add(z.upper);
            }
        }
        boolean chartVisible=chartActivityResumed&&!appPages.isEmpty()&&appPages.get(0).isShown();
        CandleEngine.Snapshot minuteData=m1ForecastFeed.snapshot(now,chartVisible&&freshQuote,shared,m1DataReady);
        com.xauusdpro99.data.candle.M1MinuteForecast.Reading forecast=m1MinuteForecast.update(minuteData,now,
                chartQuoteAt,chartQuoteAt!=null&&now-chartQuoteAt<=15_000L?quote.tick.mid:Double.NaN,highs,lows);
        chatMinuteReading=forecast;
        com.xauusdpro99.data.prediction.VisualForecastAudit.recordM1(forecast,minuteData,now);
        String minuteLabel=forecast.direction;
        if(forecast.dataStatus!=com.xauusdpro99.data.candle.M1MinuteForecast.DataStatus.EVALUATED)
            minuteLabel="data belum cukup";
        else if("belum terkonfirmasi".equals(minuteLabel))
            minuteLabel="CONFLICT".equals(forecast.evidence)||"CLOSED_SETUP_LIVE_VETO".equals(forecast.evidence)||
                    "CALIBRATED_LIVE_VETO".equals(forecast.evidence)?"mixed":"bukti kurang";
        button.setMinuteForecast(minuteLabel);
        if(forecast.dataStatus==com.xauusdpro99.data.candle.M1MinuteForecast.DataStatus.EVALUATED)
            m1LastEvaluatedMinute=forecast.minuteOpenMs;
        renderM1ForecastPanel(forecast,!(chartVisible&&m1ForecastPanelText!=null&&com.xauusdpro99.data.candle.M1MinuteForecast.inPreviewWindow(now)));
        if(chartVisible&&m1ForecastPanelText!=null&&com.xauusdpro99.data.candle.M1MinuteForecast.inPreviewWindow(now)){
            CandleEngine.Snapshot previewData=m1ForecastFeed.preview(now,freshQuote,shared,m1DataReady);
            com.xauusdpro99.data.candle.M1MinuteForecast.Preview preview=
                    com.xauusdpro99.data.candle.M1MinuteForecast.preview(previewData,now,chartQuoteAt,
                            freshQuote?quote.tick.mid:Double.NaN,highs,lows);
            long next=open+CandleTimeframe.M1.durationMs;
            boolean up=preview!=null&&"bullish".equals(preview.direction),down=preview!=null&&"bearish".equals(preview.direction);
            String line=m1MinuteFormat.format(new Date(next))+" • ESTIMASI "+
                    (preview==null?"menunggu data candle berjalan":up?"BULLISH":down?"BEARISH":"MIXED");
            if(preview!=null&&Double.isFinite(preview.target))line+=" ke "+fmt(preview.target);
            if(preview!=null){
                com.xauusdpro99.data.prediction.VisualForecastAudit.recordM1Preview(preview,now,freshQuote?quote.tick.mid:Double.NaN);
                line+=" • "+com.xauusdpro99.data.prediction.VisualForecastAudit.label("M1_PREVIEW",CandleTimeframe.M1,"M1_PREVIEW_V1",preview.direction);
            }
            if(Double.isFinite(forecast.target))line+="\nM1 "+fmt(forecast.target)+" • "+com.xauusdpro99.data.prediction.ForecastTargetTouch.status(forecast.reached);
            setForecastPanelText(m1ForecastPanelText,line,up?0xFF56EF72:down?0xFFFF657B:0xFFFFD166);
            String diagnostic=next+":"+(preview==null?"PENDING":preview.direction);
            if(!diagnostic.equals(m1PreviewDiagnostic)){
                m1PreviewDiagnostic=diagnostic;
                android.util.Log.i("M1Forecast","M1_PREVIEW_DISPLAY targetMinute="+next+" remaining_ms="+
                        (next-now)+" state="+diagnostic);
            }
        }
    }
    private void renderHeaderPressure(MarketAlertEngine.Input source,long now,boolean fresh){
        if(baimHeader==null)return;
        com.xauusdpro99.data.indicator.HeaderDirectionalPressure.Reading pressure=
                com.xauusdpro99.data.indicator.HeaderDirectionalPressure.read(source,selectedTimeframe,now,fresh);
        baimHeader.setPressure(selectedTimeframe.name(),pressure.buy,pressure.sell);
    }
    private void refreshSelectedHeaderPressure(){
        MarketAlertEngine.Input source=connectionStatus==BiquoteConnectionEngine.Status.LIVE?
                ((backgroundMonitoring||MarketMonitoringService.isActive())?MarketMonitoringService.currentTrendAnalysis():latestAlertAnalysis):null;
        QuoteObservation q=quoteObservation;long now=System.currentTimeMillis();
        Long at=voiceMarketFresh(q)?com.xauusdpro99.data.candle.M1MinuteForecast.quoteTimeForChart(q.sourceAt,q.receivedAt,now,q.tick.quoteAgeSeconds):null;
        renderHeaderPressure(source,now,at!=null&&now-at<=15_000L);
    }
    private void renderTimeframeTrends(){
        MarketAlertEngine.Input source=null;
        boolean serviceOwner=backgroundMonitoring||MarketMonitoringService.isActive();
        if(connectionStatus==BiquoteConnectionEngine.Status.LIVE){
            source=serviceOwner?MarketMonitoringService.currentTrendAnalysis():latestAlertAnalysis;
        }
        Map<CandleTimeframe,CandleEngine.Snapshot> fastSnapshots=serviceOwner?
                MarketMonitoringService.currentCandleSnapshots():latestSnapshots;
        QuoteObservation quote=quoteObservation;
        boolean freshQuote=voiceMarketFresh(quote);
        long now=System.currentTimeMillis();
        Long chartQuoteAt=freshQuote?com.xauusdpro99.data.candle.M1MinuteForecast
                .quoteTimeForChart(quote.sourceAt,quote.receivedAt,now,quote.tick.quoteAgeSeconds):null;
        boolean freshForecastQuote=chartQuoteAt!=null&&now-chartQuoteAt<=15_000L;
        renderHeaderPressure(source,now,freshForecastQuote);
        for(Map.Entry<CandleTimeframe,Button> entry:timeframeButtons.entrySet()){
            if(!(entry.getValue() instanceof TimeframeTrendButton))continue;
            CandleTimeframe tf=entry.getKey();
            TimeframeTrendButton button=(TimeframeTrendButton)entry.getValue();
            if(tf==CandleTimeframe.M1){
                renderM1ForecastOnly(button,source,fastSnapshots.get(tf),quote,chartQuoteAt,now,freshQuote);
                continue;
            }
            MonitoringTrendContext.Grade grade=freshQuote?MonitoringTrendContext.assess(source,tf,now):
                    MonitoringTrendContext.Grade.DATA_UNAVAILABLE;
            if(freshQuote&&com.xauusdpro99.data.candle.FastTimeframeTrend.supports(tf)&&
                    (grade==MonitoringTrendContext.Grade.DATA_UNAVAILABLE||grade==MonitoringTrendContext.Grade.INSUFFICIENT_EVIDENCE)){
                // Fast independently validated closed price action is potential, not a strong trend.
                String fast=com.xauusdpro99.data.candle.FastTimeframeTrend.direction(fastSnapshots.get(tf),tf,now,quote.tick.mid);
                if("bullish".equals(fast))grade=MonitoringTrendContext.Grade.POTENTIAL_BULLISH;
                else if("bearish".equals(fast))grade=MonitoringTrendContext.Grade.POTENTIAL_BEARISH;
            }
            String label=grade.label;
            if(ChartTimeframeForecast.supports(tf)){
                double mid=freshQuote?quote.tick.mid:Double.NaN;
                double trendTarget=cardForecasts.trendTarget(source,tf,now,mid,label);
                ChartTimeframeForecast.Reading prediction=freshForecastQuote&&tf!=CandleTimeframe.M5?
                        cardForecasts.update(source,tf,now,mid,chartQuoteAt):null;
                if(prediction==null)chatChartReadings.remove(tf);else chatChartReadings.put(tf,prediction);
                String trend="Tren "+grade.description;
                if(Double.isFinite(trendTarget))trend+=" ke "+formatCardPrice(trendTarget);
                String outlook="Pred. menunggu data";
                int color=0xFFFFD166;
                if(prediction!=null){
                    switch(prediction.direction){
                        case BULLISH: color=0xFF56EF72; break;
                        case BEARISH: color=0xFFFF657B; break;
                        case DOJI: color=0xFFFFD166; break;
                        default: break;
                    }
                    outlook="Pred. "+prediction.displayDirection;
                    if(Double.isFinite(prediction.target)){
                        if(Double.isFinite(prediction.projectedStart))
                            outlook+=" jika "+formatCardPrice(prediction.projectedStart)+"→"+formatCardPrice(prediction.target);
                        else outlook+=" ke "+formatCardPrice(prediction.target)+" • Awal belum valid";
                        outlook+=" • "+com.xauusdpro99.data.prediction.ForecastTargetTouch.status(prediction.reached());
                    }else if(prediction.direction==CandleForecastEngine.Direction.BULLISH||
                            prediction.direction==CandleForecastEngine.Direction.BEARISH)outlook+=" • Target belum valid";
                }
                if(prediction!=null){
                    com.xauusdpro99.data.prediction.VisualForecastAudit.recordChart(tf,prediction,now);
                    outlook+=" • "+com.xauusdpro99.data.prediction.VisualForecastAudit.label("CHART_END",tf,prediction.model,prediction.direction.name(),null,prediction.generatedAt,prediction.generatedAt,prediction.expiresAt);
                }
                if(tf==CandleTimeframe.D1&&freshForecastQuote){
                    com.xauusdpro99.data.prediction.D1HourlyForecastMonitor.Plan plan=com.xauusdpro99.data.prediction.D1HourlyForecastMonitor.latest();
                    if(plan!=null&&plan.fresh(now)){
                        com.xauusdpro99.data.prediction.D1HourlyForecastEngine.Row next=plan.next(now);
                        String activeHour=plan.activeLine(now);
                        if(activeHour!=null){outlook="Pred. "+activeHour;color=com.xauusdpro99.data.prediction.D1HourlyForecastEngine.color(now);}
                        else if(next!=null&&next.valid()){
                            outlook="Pred. "+next.window()+" "+next.direction+" "+formatCardPrice(next.target)+" • "+plan.probability(next)+" • VOL "+next.volatility+" • BELUM TERSENTUH";
                            color=com.xauusdpro99.data.prediction.D1HourlyForecastEngine.color(next.start);
                        }else if(next!=null){outlook="Pred. per jam • "+next.status+" • "+plan.probability(next);color=0xFFFFD166;}
                    }
                }
                if(tf==CandleTimeframe.M5){
                    outlook="Pred. M5 10/15/30 menit • menunggu data";
                    color=0xFFFFD166;
                    if(!freshForecastQuote)m5HorizonForecasts.update(null,now,Double.NaN,0);
                    if(freshForecastQuote){
                        java.util.List<M5HorizonForecast.Reading> rows=m5HorizonForecasts.update(source,now,mid,chartQuoteAt);
                        if(!rows.isEmpty()){
                            StringBuilder line=new StringBuilder("Pred. M5 ");
                            for(M5HorizonForecast.Reading r:rows){
                                if(r.bars!=2)line.append(" • ");
                                line.append(r.summary());
                                com.xauusdpro99.data.prediction.VisualForecastAudit.recordM5Horizon(r,m5HorizonForecasts.issued());
                            }
                            outlook=line.toString()+" • estimasi, bukan warna candle pertama";
                            int d=rows.get(rows.size()-1).direction;
                            color=d>0?0xFF56EF72:d<0?0xFFFF657B:0xFFFFD166;
                        }
                    }
                }
                if(tf==CandleTimeframe.M5&&freshForecastQuote){
                    // Separate early setup, not a change to the published/locked prediction or alert gates.
                    com.xauusdpro99.data.prediction.EarlyBreakoutSetup.Setup early=
                        com.xauusdpro99.data.prediction.EarlyBreakoutSetup.live(fastSnapshots.get(tf),now,mid);
                    if(early!=null){
                        boolean conflict=false;for(M5HorizonForecast.Reading r:m5HorizonForecasts.current(now))
                            conflict|=early.bullish?r.direction<0:r.direction>0;
                        outlook=early.summary(mid)+" • "+outlook;
                        color=conflict?0xFFFFD166:early.bullish?0xFF56EF72:0xFFFF657B;
                    }
                }
                button.setCardOutlook(trend,outlook,color);
                ForecastMarqueeView fixed=forecastBodies.get(tf);
                if(fixed!=null)setForecastPanelText(fixed,outlook,color);
            }
            button.setTrend(label);
        }
    }
    private void setForecastPanelText(TextView view,String wording,int color){
        if(view instanceof ForecastMarqueeView){
            wording=wording.replace("\n"," • ").replace("SIDEWAYS","SIDWAY");
        }
        if(!android.text.TextUtils.equals(view.getText(),wording))view.setText(wording);
        if(view.getCurrentTextColor()!=color)view.setTextColor(color);
    }
    private void showTimeframeOutlooks(){
        StringBuilder content=new StringBuilder();
        long now=System.currentTimeMillis();
        boolean serviceOwner=backgroundMonitoring||MarketMonitoringService.isActive();
        Map<CandleTimeframe,CandleEngine.Snapshot> snapshots=serviceOwner?MarketMonitoringService.currentCandleSnapshots():latestSnapshots;
        QuoteObservation q=quoteObservation;
        CandleEngine.Snapshot m5=snapshots.get(CandleTimeframe.M5);
        com.xauusdpro99.data.prediction.EarlyBreakoutSetup.Setup early=voiceMarketFresh(q)?
            com.xauusdpro99.data.prediction.EarlyBreakoutSetup.live(m5,now,q.tick.mid):null;
        for(CandleTimeframe tf:CandleTimeframe.values()){
            Button b=timeframeButtons.get(tf);
            if(b instanceof TimeframeTrendButton){
                content.append(tf.name()).append(" | ").append(((TimeframeTrendButton)b).outlookText());
                if(tf==CandleTimeframe.M1&&m1ForecastPanelText!=null)
                    content.append(" | ").append(m1ForecastPanelText.getText());
                if(tf==CandleTimeframe.M5&&voiceMarketFresh(q)){
                    for(M5HorizonForecast.Reading r:m5HorizonForecasts.current(now)){
                        content.append('\n').append(r.summary()).append(" • acuan close ").append(formatCardPrice(r.anchor))
                            .append(" • evaluasi ").append(com.xauusdpro99.data.prediction.MarketChatEngine.time(r.end))
                            .append(" • ").append(r.pullback())
                            .append(" • audit LIVE ").append(com.xauusdpro99.data.prediction.VisualForecastAudit.m5HorizonLabel(r));
                    }
                    content.append("\nProb. analog = frekuensi arah akhir historis; pullback awal bukan kesalahan arah akhir. Belum ada klaim lulus 60%.");
                }
                if(tf==CandleTimeframe.M5&&early!=null){
                    com.xauusdpro99.data.prediction.EarlyBreakoutSetup.Audit audit=
                        com.xauusdpro99.data.prediction.EarlyBreakoutSetup.audit(m5,early,now);
                    content.append('\n').append(early.evidence()).append('\n').append(audit.summary()).append('\n').append(audit.timing());
                }
                content.append("\n\n");
            }
        }
        ScrollView scroll=new ScrollView(this);
        TextView details=text(content.toString(),13,0xFFEAF2FF);details.setTextIsSelectable(true);
        details.setPadding(dp(12),dp(8),dp(12),dp(8));scroll.addView(details);
        new AlertDialog.Builder(this).setTitle("PREDIKSI & TREN — 12 TIMEFRAME")
                .setView(scroll).setPositiveButton("TUTUP",null).show();
    }
    private String formatCardPrice(double value){
        cardPriceFormat.setMinimumFractionDigits(2);
        cardPriceFormat.setMaximumFractionDigits(2);
        return cardPriceFormat.format(value);
    }
    private void renderM1ForecastPanel(com.xauusdpro99.data.candle.M1MinuteForecast.Reading forecast,boolean displayRegular){
        if(m1ForecastPanelText==null)return;
        boolean bullish="bullish".equals(forecast.direction),bearish="bearish".equals(forecast.direction);
        boolean sideways="sideways".equals(forecast.direction);
        String wording=sideways?"SIDWAY • potensi mendatar":"MIXED • sudah dihitung, arah belum jelas";
        if(!bullish&&!bearish&&!sideways){
            if("CLOSED_SETUP_LIVE_VETO".equals(forecast.evidence))wording="MIXED • harga LIVE berlawanan";
            else if("CONFLICT".equals(forecast.evidence))wording="MIXED • pola dan momentum bertentangan";
            else if("NO_CLOSED_SETUP".equals(forecast.evidence))wording="MIXED • Insufficient candle pattern evidence";
        }
        if(bullish||bearish){
            String side=bullish?"Potensi naik":"Potensi turun";
            wording=Double.isFinite(forecast.target)?
                    side+(Double.isFinite(forecast.projectedStart)?" jika "+fmt(forecast.projectedStart)+" ke ":" ke ")+
                            fmt(forecast.target)+(" • "+com.xauusdpro99.data.prediction.ForecastTargetTouch.status(forecast.reached))+(Double.isFinite(forecast.projectedStart)?"":" • Awal belum valid"):
                    side+" • target belum valid";
        }
        switch(forecast.dataStatus){
            case QUOTE_PENDING: wording="Menunggu harga LIVE"; break;
            case CANDLE_PENDING: wording="Menunggu candle M1 tertutup"; break;
            case CANDLE_GAP: wording="Data candle M1 belum berurutan"; break;
            case TOO_LATE: wording="Prediksi belum sempat dihitung"; break;
            default: break;
        }
        if(chartActivityResumed&&m1ForecastPanelText.isShown()){
            String state=forecast.dataStatus.name()+":"+forecast.direction+(forecast.lateEstimate?":LATE":"");
            if(m1DiagnosticMinute!=forecast.minuteOpenMs||!m1DiagnosticState.equals(state)){
                m1DiagnosticMinute=forecast.minuteOpenMs;
                m1DiagnosticState=state;
                android.util.Log.i("M1Forecast","M1_CARD_STATE minute="+m1DiagnosticMinute+" state="+state+
                        " close_to_render_ms="+(System.currentTimeMillis()-forecast.minuteOpenMs)+
                        " evidence="+forecast.evidence+" hasTechnicalTarget="+Double.isFinite(forecast.target));
            }
        }
        if(forecast.dataStatus==com.xauusdpro99.data.candle.M1MinuteForecast.DataStatus.EVALUATED){
            wording+=" • "+com.xauusdpro99.data.prediction.VisualForecastAudit.label(forecast.lateEstimate?"M1_LATE":"M1_CLOSE",CandleTimeframe.M1,forecast.model,forecast.direction,forecast.lateEstimate?null:forecast.probabilityEstimate,forecast.minuteOpenMs,forecast.evaluatedAtMs,forecast.minuteOpenMs+60_000L);
        }
        if(forecast.lateEstimate&&forecast.dataStatus==com.xauusdpro99.data.candle.M1MinuteForecast.DataStatus.EVALUATED)
            wording="Sisa menit: "+wording;
        wording=(forecast.anchorAt>0?forecastAnchorFormat.format(new Date(forecast.anchorAt)):
                m1MinuteFormat.format(new Date(forecast.minuteOpenMs)))+" • "+wording;
        boolean evaluated=forecast.dataStatus==com.xauusdpro99.data.candle.M1MinuteForecast.DataStatus.EVALUATED;
        if(displayRegular)setForecastPanelText(m1ForecastPanelText,wording,evaluated&&bullish?0xFF56EF72:evaluated&&bearish?0xFFFF657B:0xFFFFD166);
    }
    private String selectedEma="OFF",selectedChartIndicator="RSI14";
    private boolean selectedIchimoku;
    private TextView chartIndicatorLabel,forecastSummary;
    private volatile BiquoteConnectionEngine.Status connectionStatus = BiquoteConnectionEngine.Status.DISCONNECTED;
    private TextView zoneCompact, zoneDetail, zoneDialogDetail;
    private final Runnable zoneTicker = new Runnable(){public void run(){if(backgroundMonitoring){
        MarketMonitoringService.renderQuoteTo(MainActivity.this);
        Map<CandleTimeframe,CandleEngine.Snapshot> serviceData=MarketMonitoringService.currentCandleSnapshots();
        if(!serviceData.isEmpty() && serviceData!=latestSnapshots){
            latestSnapshots=serviceData;
            updateChartFromSnapshots();
            setIndicatorSummaryText(buildIndicatorSummary(serviceData,null));
        }
    }renderChartLivePrice();renderTimeframeTrends();renderForecastSummary();renderZonePosition();timeframeHandler.postDelayed(this,1000L);}};
    private void renderForecastSummary(){
        if(forecastSummary==null)return;
        String value=CandleForecastAudit.currentLine(System.currentTimeMillis(),voiceMarketFresh());
        if(!android.text.TextUtils.equals(forecastSummary.getText(),value))forecastSummary.setText(value);
    }
    private volatile BiquoteTick latestTick;
    private volatile long latestQuoteReceivedAtMs;
    private static final class QuoteObservation {
        final BiquoteTick tick; final long receivedAt;
        final Long sourceAt;
        QuoteObservation(BiquoteTick tick,long receivedAt,Long sourceAt){
            this.tick=tick;this.receivedAt=receivedAt;this.sourceAt=sourceAt;
        }
    }
    private volatile QuoteObservation quoteObservation;
    private final SignalScoringEngine signalEngine = new SignalScoringEngine();
    private com.xauusdpro99.data.signal.SignalDecisionStore signalDecisionStore;
    private final SignalFrequencyController frequencyController = new SignalFrequencyController();
    private final EntryRiskEngine entryRiskEngine = new EntryRiskEngine();
    private final MarketJourneyEngine marketJourneyEngine = new MarketJourneyEngine();
    private final MarketAlertEngine marketAlertEngine = new MarketAlertEngine();
    private BiquoteConnectionEngine engine;
    private MultiTimeframeEngine candleEngine;
    private VoiceEngine voiceEngine;
    private AlertDialog voiceChoicesDialog;
    private NotificationCenter notificationCenter;
    private final NotificationPolicy notificationPolicy = new NotificationPolicy();
    private SharedPreferences notificationPrefs;
    private TextView voiceStatus, economicNewsSummary, monitoringStatus;
    private Button monitoringButton;
    private SharedPreferences monitoringPrefs;
    private volatile boolean backgroundMonitoring;
    private final EconomicNewsEngine economicNewsEngine = new EconomicNewsEngine();
    private SharedPreferences newsPrefs;
    private final Handler newsHandler = new Handler(Looper.getMainLooper());
    private final java.util.concurrent.ExecutorService newsExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();
    private final java.util.concurrent.ExecutorService replayAuditExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();
    private final IndicatorEngine uiIndicatorEngine = new IndicatorEngine();
    private final MarketStructureEngine uiStructureEngine = new MarketStructureEngine();
    private final SupplyDemandEngine uiSupplyEngine = new SupplyDemandEngine();
    private final CandlePatternEngine uiPatternEngine = new CandlePatternEngine();
    private volatile Map<CandleTimeframe, CandleEngine.Snapshot> latestSnapshots = java.util.Collections.emptyMap();
    private String calendarEndpoint = "";
    private volatile long lastCalendarFetchAtMs;
    private final Runnable newsTicker = new Runnable() {
        @Override public void run() {
            long now=System.currentTimeMillis();
            economicNewsEngine.markStale(now);
            if(!calendarEndpoint.isEmpty() && now-lastCalendarFetchAtMs>15*60_000L) fetchEconomicCalendar();
            dispatchEconomicAlerts(now);
            renderEconomicNews(latestSnapshots);
            newsHandler.postDelayed(this,30_000L);
        }
    };
    private boolean notificationsEnabled=true, voiceEnabled=true;
    private Button candlePathVoiceSwitch,m1VoiceSwitch,zonePresenceVoiceSwitch;
    private com.xauusdpro99.voice.M1VoiceMonitor m1VoiceMonitor;
    private com.xauusdpro99.voice.ZonePresenceVoiceMonitor zonePresenceVoiceMonitor;
    private long m1VoiceEpoch;
    private int cooldownMinutes=5;
    private final Set<String> enabledAlertTypes=new HashSet<>();

    @Override protected void onResume(){
        super.onResume();
        chartActivityResumed=true;
        timeframeHandler.removeCallbacks(clockPulse);
        clockPulse.run();
        timeframeHandler.removeCallbacks(timeframeBlink);
        timeframeBlinkOn=true;
        renderTimeframeMarker();
        timeframeHandler.postDelayed(timeframeBlink,600L);
        renderTimeframeTrends();
        timeframeHandler.removeCallbacks(m1BoundaryPulse);
        m1BoundaryPulse.run();
        if(monitoringPrefs!=null && (!backgroundMonitoring || !MarketMonitoringService.isActive())){
            try {
                MarketMonitoringService.start(this);
                if(engine!=null){engine.disconnect();engine=null;}
                if(candleEngine!=null){candleEngine.close();candleEngine=null;}
                backgroundMonitoring=true;
            } catch(RuntimeException ex){android.util.Log.w("Monitoring","Automatic recovery deferred",ex);}
        }
        refreshMonitoringStatus();
        runAutomaticLocalHistory(false);
    }
    @Override protected void onPause(){
        chartActivityResumed=false;
        timeframeHandler.removeCallbacks(m1BoundaryPulse);
        timeframeHandler.removeCallbacks(timeframeBlink);
        timeframeHandler.removeCallbacks(clockPulse);
        super.onPause();
    }
    private void refreshMonitoringStatus(){
        if(monitoringStatus==null)return;
        SharedPreferences p=getSharedPreferences("monitoring_runtime",MODE_PRIVATE);
        boolean running=p.getBoolean("service_running",false);
        String service=p.getString("service_status","UNKNOWN");
        String conn=p.getString("connection_status","UNKNOWN");
        monitoringStatus.setText("SERVICE: "+service+" | CONNECTION: "+conn
            +" | MONITOR: "+p.getString("monitoring_status","Menunggu data")
            +" | "+(running?"heartbeat "+DateFormat.getTimeInstance().format(new Date(p.getLong("service_heartbeat_at",0))):"Service belum berjalan"));
        if(monitoringButton!=null)monitoringButton.setText("BACKGROUND MONITORING: "+(running?"RUNNING":"NOT RUNNING"));
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        selectedIchimoku=getSharedPreferences("chart_display_settings",MODE_PRIVATE).getBoolean("ichimoku_enabled",false);
        com.xauusdpro99.monitoring.AppEnduranceDiagnostics.initialize(this);
        signalDecisionStore = new com.xauusdpro99.data.signal.SignalDecisionStore(this);
        monitoringPrefs=getSharedPreferences("monitoring_settings",MODE_PRIVATE);
        backgroundMonitoring=true;
        monitoringPrefs.edit().putBoolean("background_monitor_enabled",true).apply();
        if(!backgroundMonitoring){
            engine = new BiquoteConnectionEngine(this);
            candleEngine = new MultiTimeframeEngine(this, this);
        }
        MonitoringWorkScheduler.schedule(this);
        notificationCenter = new NotificationCenter(this);
        MarketAlertOutcomeAudit.initialize(this);
        CandleForecastAudit.initialize(this);
        CandlePathAudit.initialize(this);
        notificationPrefs = NotificationSettings.open(this);
        newsPrefs = getSharedPreferences("economic_news_settings", MODE_PRIVATE);
        calendarEndpoint = newsPrefs.getString("calendar_endpoint", EconomicCalendarClient.PRIMARY);
        if(calendarEndpoint.trim().isEmpty()) {
            calendarEndpoint=EconomicCalendarClient.PRIMARY;
            newsPrefs.edit().putString("calendar_endpoint",calendarEndpoint).apply();
        }
        loadNotificationSettings();
        voiceEngine = new VoiceEngine(this, message -> runOnUiThread(() -> { if (voiceStatus != null) voiceStatus.setText("VOICE: " + message); }));
        m1VoiceMonitor=new com.xauusdpro99.voice.M1VoiceMonitor(this,this::m1VoiceSample,()->voiceEngine);
        zonePresenceVoiceMonitor=new com.xauusdpro99.voice.ZonePresenceVoiceMonitor(this,this::zonePresenceVoiceSample,()->voiceEngine);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(4), dp(3), dp(4), dp(3));
        root.setBackgroundColor(0xFF060D17);
        boolean wideHeader=getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        int headerWidthDp=getResources().getConfiguration().screenWidthDp;
        final boolean mockupLandscape=wideHeader&&headerWidthDp>=600;
        // Phones with a short landscape viewport need more room for the
        // actual chart, even at FHD pixel resolution and high density.
        final boolean shortLandscape=mockupLandscape&&getResources().getConfiguration().screenHeightDp<=420;
        final int brandHeight=shortLandscape?36:mockupLandscape?Math.max(42,Math.min(62,headerWidthDp/20)):36;
        final int navHeight=shortLandscape?32:40;
        final int quoteHeight=shortLandscape?30:36;
        final int detailHeight=shortLandscape?30:36;
        final int selectorHeight=shortLandscape?36:40;
        final int overlayHeight=shortLandscape?32:40;
        final int footerHeight=shortLandscape?22:26;
        LinearLayout header=new LinearLayout(this);
        header.setOrientation(wideHeader?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        header.setBaselineAligned(false);
        BaimHeaderView title=new BaimHeaderView(this,premiumFont(true));
        baimHeader=title;
        title.setTag("BAIM_BRAND_HEADER");
        header.addView(title,wideHeader?new LinearLayout.LayoutParams(0,dp(brandHeight),1):new LinearLayout.LayoutParams(-1,dp(brandHeight)));
        digitalClock=text("",12,0xFFFFFFFF);
        digitalClock.setTypeface(premiumFont(true));
        digitalClock.setGravity(Gravity.CENTER);
        digitalClock.setMaxLines(2);
        digitalClock.setTypeface(premiumFont(true));
        digitalClock.setIncludeFontPadding(false);
        digitalClock.setFontFeatureSettings("tnum");
        digitalClock.setTextSize(11);
        digitalClock.setAutoSizeTextTypeUniformWithConfiguration(6,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        digitalClock.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        digitalClock.setPadding(dp(4),dp(3),dp(4),dp(3));
        // Keep the existing clock panel dimensions and center WIB date/time in its own area.
        // A compact independent robotic badge occupies only the formerly empty left area.
        LinearLayout clockPanel=new LinearLayout(this);
        clockPanel.setOrientation(LinearLayout.HORIZONTAL);
        clockPanel.setGravity(Gravity.CENTER_VERTICAL);
        clockPanel.setBackground(neonSurface(0xFFFFC107,0xFF18202B,0xFF080F1D));
        clockPanel.setPadding(dp(4),0,0,0);
        TextView automaticBadge=text("AUTOMATIC",10,0xFF76EFFF);
        automaticBadge.setTag("HEADER_AUTOMATIC_BADGE");
        automaticBadge.setTypeface(premiumFont(true));
        automaticBadge.setGravity(Gravity.CENTER);
        automaticBadge.setSingleLine(true);
        automaticBadge.setIncludeFontPadding(false);
        automaticBadge.setPadding(dp(6),0,dp(6),dp(2));
        automaticBadge.setAutoSizeTextTypeUniformWithConfiguration(6,10,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        automaticBadge.setBackground(neonSurface(0xFF41C7F3,0xFF18394C,0xFF080F1D));
        LinearLayout.LayoutParams badgeParams=new LinearLayout.LayoutParams(dp(78),dp(mockupLandscape?brandHeight-12:24));
        badgeParams.setMargins(0,0,dp(2),0);
        clockPanel.addView(automaticBadge,badgeParams);
        clockPanel.addView(digitalClock,new LinearLayout.LayoutParams(0,dp(brandHeight),1));
        header.addView(clockPanel,wideHeader?new LinearLayout.LayoutParams(dp(200),dp(brandHeight)):new LinearLayout.LayoutParams(-1,dp(brandHeight)));
        RobotAssistantView robot=new RobotAssistantView(this);
        robot.setPrayerVoice(voiceEngine);
        robot.setOnClickListener(v->openMarketChat());
        robot.setBackground(neonSurface(0xFF56C9EA,0xFF183447,0xFF081320));
        robot.setPadding(dp(3),dp(2),dp(3),dp(4));
        int robotWidth=mockupLandscape?Math.max(54,brandHeight*2):wideHeader&&headerWidthDp>=840?72:54;
        if(wideHeader)header.addView(robot,new LinearLayout.LayoutParams(dp(robotWidth),dp(brandHeight)));
        else { LinearLayout clockRow=new LinearLayout(this);clockRow.setOrientation(LinearLayout.HORIZONTAL);header.removeView(clockPanel);clockRow.addView(clockPanel,new LinearLayout.LayoutParams(0,dp(brandHeight),1));clockRow.addView(robot,new LinearLayout.LayoutParams(dp(48),dp(brandHeight)));header.addView(clockRow,matchWrap()); }
        robotSpeechCaption=text("Assistant Ready",10,0xFFFFD740);
        robotSpeechCaption.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.NORMAL));
        robotSpeechCaption.setMaxLines(2);
        robotSpeechCaption.setEllipsize(android.text.TextUtils.TruncateAt.END);
        robotSpeechCaption.setGravity(Gravity.CENTER_VERTICAL);
        robotSpeechCaption.setPadding(dp(6),dp(2),dp(6),dp(2));
        robotSpeechCaption.setBackground(neonSurface(0xFF287D91,0xFF142431,0xFF080F1D));
        robotSpeechCaption.setOnClickListener(v->robot.showSpeechDialog());
        // The existing speech-detail action remains accessible independently of the chat.
        robotSpeechCaption.setOnLongClickListener(v->{robot.showSpeechDialog();return true;});
        if(wideHeader){
            header.addView(robotSpeechCaption,new LinearLayout.LayoutParams(dp(headerWidthDp>=840?135:88),dp(brandHeight)));
            if(mockupLandscape){header.removeView(robot);header.addView(robot,new LinearLayout.LayoutParams(dp(robotWidth),dp(brandHeight)));}
        }else header.addView(robotSpeechCaption,new LinearLayout.LayoutParams(-1,dp(28)));
        header.setBackground(neonSurface(0xFF9B771F,0xFF102330,0xFF030B12));
        root.addView(header,matchWrap());
        root.addView(goldAccent(),new LinearLayout.LayoutParams(-1,dp(3)));

        LinearLayout nav=new LinearLayout(this);nav.setOrientation(LinearLayout.HORIZONTAL);mainNavigationRow=nav;
        android.widget.HorizontalScrollView navScroll=new android.widget.HorizontalScrollView(this);
        navScroll.setHorizontalScrollBarEnabled(false);
        navScroll.setContentDescription("MAIN_PAGE_NAVIGATION");
        String[] pageNames={"LIVE CHART","MARKET JOURNEY","INDICATOR CENTER","SIGNAL CENTER","NEWS","NOTIFICATIONS"};
        // Keep the approved navy/gold navigation, scrolling and stored free
        // placement. A long unbroken landscape label may need a wider card.
        int dockWidth=wideHeader?Math.max(dp(mockupLandscape?87:108),(getResources().getDisplayMetrics().widthPixels-root.getPaddingLeft()-root.getPaddingRight()-dp(mockupLandscape?78:66))/pageNames.length):-2;
        for(int i=0;i<pageNames.length;i++){
            final int page=i;Button n=new Button(this);n.setText(pageNames[i]);n.setTextSize(10);
            styleCompactButton(n);stylePrimaryNavigation(n);primaryPageButtons[i]=n;n.setSelected(i==0);
            if(i==0)liveChartNav=n;n.setMinWidth(0);n.setPadding(dp(wideHeader?5:8),0,dp(wideHeader?5:8),dp(2));
            if(wideHeader){n.setMaxLines(2);if(Build.VERSION.SDK_INT>=26)n.setAutoSizeTextTypeUniformWithConfiguration(8,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);}
            if(mockupLandscape){
                n.setTypeface(android.graphics.Typeface.create("sans-serif-condensed",android.graphics.Typeface.BOLD));
                android.graphics.drawable.Drawable icon=controlIcon(pageNames[i],0xFF38E3FF);
                if(icon!=null)n.setCompoundDrawables(icon,null,null,null);
            }
            n.setOnClickListener(v->showPage(page));
            int cardWidth=dockWidth;
            if(wideHeader&&pageNames[i].equals("NOTIFICATIONS")){
                // Reserve enough native text width at the top of the autosize range,
                // including the icon and compound padding. Install the controller
                // only after these final dock widths are assigned.
                n.setMaxLines(1);
                n.setHorizontallyScrolling(false);
                n.setEllipsize(null);
                android.text.TextPaint labelPaint=new android.text.TextPaint(n.getPaint());
                labelPaint.setTextSize(android.util.TypedValue.applyDimension(
                        android.util.TypedValue.COMPLEX_UNIT_SP,11,getResources().getDisplayMetrics()));
                int textWidth=(int)Math.ceil(android.text.Layout.getDesiredWidth(n.getText(),labelPaint));
                cardWidth=Math.max(dockWidth,textWidth+n.getCompoundPaddingLeft()
                        +n.getCompoundPaddingRight()+dp(4));
            }
            LinearLayout.LayoutParams navParams=new LinearLayout.LayoutParams(cardWidth,dp(navHeight));
            if(mockupLandscape)navParams.setMargins(dp(1),0,dp(1),0);
            nav.addView(n,navParams);
        }
        navScroll.addView(nav);
        android.widget.FrameLayout landscapeContainer=wideHeader?new android.widget.FrameLayout(this):null;
        android.widget.FrameLayout floatingNav=wideHeader?new android.widget.FrameLayout(this):null;
        if(wideHeader){
            LinearLayout navBar=new LinearLayout(this);navBar.setOrientation(LinearLayout.HORIZONTAL);
            Button editNav=new NavigationSettingsButton(this);editNav.setText("");editNav.setTextSize(10);
            styleCompactButton(editNav);editNav.setMinWidth(0);editNav.setMinimumWidth(0);
            editNav.setPadding(dp(3),0,dp(3),0);editNav.setContentDescription("ATUR NAVIGASI");
            Button resetNav=new Button(this);resetNav.setText("RESET");resetNav.setTextSize(10);
            styleCompactButton(resetNav);resetNav.setMinWidth(0);resetNav.setMinimumWidth(0);
            resetNav.setPadding(dp(3),0,dp(3),0);resetNav.setContentDescription("RESET POSISI NAVIGASI");resetNav.setVisibility(View.GONE);
            navBar.addView(navScroll,new LinearLayout.LayoutParams(0,dp(navHeight),1));
            navBar.addView(resetNav,new LinearLayout.LayoutParams(dp(66),dp(navHeight)));
            navBar.addView(editNav,new LinearLayout.LayoutParams(dp(66),dp(navHeight)));
            floatingNav.setContentDescription("MAIN_PAGE_FLOATING_NAVIGATION");
            new LandscapeNavigationController(nav,navScroll,floatingNav,getSharedPreferences(LandscapeNavigationController.PREFS,MODE_PRIVATE)).install(editNav,resetNav);
            root.addView(navBar,matchWrap());
        }else root.addView(navScroll,matchWrap());

        price=new MetallicLivePriceView(this);
        price.setText("--");price.setTextSize(30);price.setTypeface(premiumFont(true));
        price.setPaintFlags(price.getPaintFlags()|android.graphics.Paint.ANTI_ALIAS_FLAG|android.graphics.Paint.SUBPIXEL_TEXT_FLAG);
        bidAsk=text("Bid: DATA UNAVAILABLE  •  Ask: DATA UNAVAILABLE  •  Spread: DATA UNAVAILABLE",12,0xFFB8C7D9);
        timestamp=text("Timestamp: menunggu data",10,0xFF91A2B8);
        status=text("DISCONNECTED",15,0xFFFFC857);source=text("Sumber: BiQuote",10,0xFF91A2B8);
        status.setSingleLine(true);
        status.setHorizontallyScrolling(false);
        status.setLines(1);
        status.setEllipsize(null);
        status.setIncludeFontPadding(false);
        status.setGravity(Gravity.CENTER);
        bidAsk.setGravity(Gravity.CENTER);
        status.setPadding(0,0,0,0);
        if(Build.VERSION.SDK_INT>=26)status.setAutoSizeTextTypeUniformWithConfiguration(8,15,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        timestampTicker=new TimestampTickerView(this);
        timestampTicker.setTag("LIVE_TIMESTAMP_TICKER");
        candleSummary=text("OHLC: menunggu data",10,0xFFB8C7D9);
        indicatorSummary=text("INDICATOR CENTER — menunggu candle tertutup yang valid.",12,0xFFEAF2FF);
        setIndicatorSummaryText(indicatorSummary.getText().toString());
        patternSummary=text("CANDLE PATTERN ENGINE: menunggu data.",11,0xFFB8C7D9);
        structureSummary=text("MARKET STRUCTURE: menunggu data.",11,0xFFB8C7D9);
        supplySummary=text("SUPPLY / DEMAND: menunggu data.",11,0xFFB8C7D9);
        signalSummary=text("SIGNAL CENTER: menunggu data tervalidasi.",12,0xFFEAF2FF);
        entryRiskSummary=text("ENTRY / RISK PLAN: menunggu data tervalidasi.",12,0xFFEAF2FF);
        marketJourneySummary=text("MARKET JOURNEY: menunggu quote dan level aktual.",12,0xFFEAF2FF);
        alertSummary=text("ALERT HISTORY: belum ada peristiwa.",11,0xFFB8C7D9);
        log=text("Log koneksi dan candle…",10,0xFF91A2B8);
        economicNewsSummary=text("DATA UNAVAILABLE — kalender ekonomi belum dikonfigurasi. Angka tidak direkayasa.",12,0xFFB8C7D9);
        setEconomicNewsSummaryText(economicNewsSummary.getText().toString());

        pageHost=new LinearLayout(this);pageHost.setOrientation(LinearLayout.VERTICAL);
        root.addView(pageHost,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout livePage=new LinearLayout(this);livePage.setOrientation(LinearLayout.VERTICAL);
        boolean landscape=getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        price.setBackground(neonSurface(0xFFFFC107,0xFF242015,0xFF0B1220));
        price.setPadding(dp(8),dp(3),dp(8),dp(5));
        if(landscape){
            LinearLayout quoteRow=new LinearLayout(this);
            quoteRow.setBaselineAligned(false);
            quoteRow.setGravity(Gravity.CENTER_VERTICAL);
            quoteRow.setBackground(neonSurface(0xFF9B771F,0xFF131E2C,0xFF080F1D));
            price.setGravity(Gravity.CENTER);
            quoteRow.addView(price,new LinearLayout.LayoutParams(-2,-2));
            LinearLayout forecastBox=new LinearLayout(this);
            forecastBox.setOrientation(LinearLayout.VERTICAL);
            forecastBox.setGravity(Gravity.CENTER);
            forecastBox.setContentDescription("LIVE_M1_FORECAST_PANEL");
            forecastBox.setBackground(neonSurface(0xFF41C7F3,0xFF12344D,0xFF0B1220));
            // Move the M1 text down 2dp with the same total vertical inset.
            // This keeps the chart height and two reserved forecast lines unchanged.
            forecastBox.setPadding(dp(6),dp(4)+dp(2),dp(6),dp(4)-dp(2));
            TextView m1Title=text("PREDIKSI CANDLE M1",10,0xFFBCD5ED);
            m1Title.setGravity(Gravity.CENTER);
            m1Title.setSingleLine(true);
            // Remove default text() vertical padding so the reserved two-line body
            // does not take extra room from the candle chart.
            m1Title.setPadding(0,0,0,0);
            forecastBox.addView(m1Title,matchWrap());
            m1ForecastPanelText=text("MIXED • arah belum jelas",12,0xFFEAF2FF);
            m1ForecastPanelText.setGravity(Gravity.CENTER);
            // Reserve both forecast lines even when the status fits on one. The quote row
            // must not change height at M1 preview/close and move the timeframe controls.
            m1ForecastPanelText.setLines(2);
            if(android.os.Build.VERSION.SDK_INT>=26)m1ForecastPanelText.setAutoSizeTextTypeUniformWithConfiguration(8,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            m1ForecastPanelText.setPadding(0,0,0,0);
            m1ForecastPanelText.setEllipsize(android.text.TextUtils.TruncateAt.END);
            forecastBox.addView(m1ForecastPanelText,matchWrap());
            LinearLayout.LayoutParams forecastParams=new LinearLayout.LayoutParams(0,-2,1.15f);
            forecastParams.setMargins(dp(6),0,dp(6),0);
            quoteRow.addView(forecastBox,forecastParams);
            LinearLayout quoteDetails=new LinearLayout(this);quoteDetails.setOrientation(LinearLayout.VERTICAL);
            quoteDetails.setBackground(neonSurface(0xFF287D91,0xFF142431,0xFF080F1D));
            quoteDetails.setPadding(dp(4),0,dp(4),0);
            // Keep the visible quote row height fixed under live updates. The hidden
            // source and timestamp TextViews retain their full data for the detail dialog.
            int metadataLines=getResources().getConfiguration().screenWidthDp<=720?2:1;
            for(TextView detail:new TextView[]{bidAsk,source,timestamp}){
                detail.setMinWidth(0);
                // Reserve the bounded metadata rows even for short/disconnected quotes.
                detail.setLines(metadataLines);
                detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
                detail.setPadding(0,dp(2),0,dp(2));
                detail.setOnClickListener(v->showCompactQuoteDetails());
            }
            status.setOnClickListener(v->showCompactQuoteDetails());
            // The provider and received/source timestamps remain updated for quote
            // auditing, but are not attached to the compact live-chart header.
            // On broad landscape displays arrange the actual Bid/Ask/Spread
            // and monitoring status inline as in the mockup. Preserve the
            // separate received date ticker and M1 prediction, and retain
            // compact stacked rows where text would otherwise be crowded.
            if(headerWidthDp>=1000){
                LinearLayout inlineQuote=new LinearLayout(this);inlineQuote.setTag("WIDE_QUOTE_INLINE");
                inlineQuote.setOrientation(LinearLayout.HORIZONTAL);inlineQuote.setGravity(Gravity.CENTER_VERTICAL);
                if(Build.VERSION.SDK_INT>=26)bidAsk.setAutoSizeTextTypeUniformWithConfiguration(8,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
                inlineQuote.addView(bidAsk,new LinearLayout.LayoutParams(0,dp(25),1.4f));
                inlineQuote.addView(status,new LinearLayout.LayoutParams(0,dp(25),1));
                quoteDetails.addView(inlineQuote,matchWrap());
            }else{
                quoteDetails.addView(bidAsk,matchWrap());
                quoteDetails.addView(status,new LinearLayout.LayoutParams(-1,dp(25)));
            }
            quoteDetails.addView(timestampTicker,new LinearLayout.LayoutParams(-1,dp(22)));
            if(mockupLandscape){
                // Approved mockup: one machined quote bar with symbol, price,
                // actual bid/ask/spread and monitoring. Keep all additional
                // real app details directly below it, not hidden or invented.
                quoteRow.removeView(price);quoteRow.removeView(forecastBox);
                ((ViewGroup)bidAsk.getParent()).removeView(bidAsk);
                ((ViewGroup)status.getParent()).removeView(status);
                quoteDetails.removeView(timestampTicker);
                quoteRow.setTag("WIDE_QUOTE_INLINE");
                quoteRow.setPadding(dp(8),0,dp(8),dp(5));
                TextView symbol=text("XAUUSD",14,0xFFF7F2DC);
                symbol.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                symbol.setGravity(Gravity.CENTER);
                symbol.setSingleLine(true);symbol.setPadding(0,0,0,0);
                quoteRow.addView(symbol,new LinearLayout.LayoutParams(dp(66),-1));
                quoteDivider(quoteRow);
                price.setBackground(null);price.setTextSize(25);price.setSingleLine(true);
                price.setPadding(dp(2),0,dp(2),0);
                if(Build.VERSION.SDK_INT>=26)price.setAutoSizeTextTypeUniformWithConfiguration(13,25,1,android.util.TypedValue.COMPLEX_UNIT_SP);
                price.setOnClickListener(v->showCompactQuoteDetails());
                quoteRow.addView(price,new LinearLayout.LayoutParams(0,-1,1.0f));
                quoteDivider(quoteRow);
                if(Build.VERSION.SDK_INT>=26)bidAsk.setAutoSizeTextTypeUniformWithConfiguration(7,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
                quoteRow.addView(bidAsk,new LinearLayout.LayoutParams(0,-1,1.65f));
                quoteDivider(quoteRow);
                quoteRow.addView(status,new LinearLayout.LayoutParams(0,-1,1.45f));
                livePage.addView(quoteRow,new LinearLayout.LayoutParams(-1,dp(quoteHeight)));
                LinearLayout detailRow=new LinearLayout(this);
                detailRow.setOrientation(LinearLayout.HORIZONTAL);
                detailRow.setGravity(Gravity.CENTER_VERTICAL);
                detailRow.setBaselineAligned(false);
                // Five fixed, equal cards replace the previous three-panel row.
                // The header retains date/time; the full received date remains in quote details.
                detailRow.setTag("FIXED_PREDICTION_ROW");
                for(CandleTimeframe frame:new CandleTimeframe[]{CandleTimeframe.M1,CandleTimeframe.M5,
                        CandleTimeframe.M15,CandleTimeframe.H1,CandleTimeframe.H4}){
                    LinearLayout card=new LinearLayout(this);
                    card.setOrientation(LinearLayout.VERTICAL);
                    card.setGravity(Gravity.CENTER);
                    card.setTag("PRED_PANEL_"+frame.name());
                    card.setContentDescription(frame==CandleTimeframe.M1?"LIVE_M1_FORECAST_PANEL":"PRED."+frame.name());
                    card.setBackground(neonSurface(0xFF41C7F3,0xFF12344D,0xFF0B1220));
                    // Keep both text rows within the machined glass, clear of the gold bevel.
                    // Lift the two text rows by 2dp without changing the card or chart height.
                    card.setPadding(dp(8),dp(shortLandscape?3:4),dp(8),dp(shortLandscape?6:7));
                    TextView predictionCardTitle=text("PRED."+frame.name(),shortLandscape?8:9,0xFFBCD5ED);
                    predictionCardTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                    predictionCardTitle.setGravity(Gravity.CENTER);predictionCardTitle.setSingleLine(true);predictionCardTitle.setIncludeFontPadding(false);
                    predictionCardTitle.setPadding(0,0,0,0);predictionCardTitle.setTag("PRED_TITLE_"+frame.name());
                    card.addView(predictionCardTitle,matchWrap());
                    ForecastMarqueeView body=new ForecastMarqueeView(this);
                    body.setTextSize(shortLandscape?11:12);
                    body.setTag("PRED_BODY_"+frame.name());
                    setForecastPanelText(body,"Menunggu data",0xFFFFD166);
                    card.addView(body,new LinearLayout.LayoutParams(-1,0,1));
                    card.setOnClickListener(v->showTimeframeOutlooks());
                    forecastBodies.put(frame,body);
                    if(frame==CandleTimeframe.M1)m1ForecastPanelText=body;
                    detailRow.addView(card,new LinearLayout.LayoutParams(0,dp(detailHeight),1));
                }
                livePage.addView(detailRow,matchWrap());
            }else{
                quoteRow.addView(quoteDetails,new LinearLayout.LayoutParams(0,-2,1.35f));
                livePage.addView(quoteRow,matchWrap());
            }
        }else{
            livePage.addView(price,matchWrap());
            LinearLayout quoteDetails=new LinearLayout(this);quoteDetails.setOrientation(LinearLayout.VERTICAL);
            quoteDetails.setBackground(neonSurface(0xFF287D91,0xFF142431,0xFF080F1D));
            quoteDetails.setPadding(dp(4),0,dp(4),0);
            quoteDetails.addView(bidAsk,matchWrap());
            quoteDetails.addView(status,new LinearLayout.LayoutParams(-1,dp(25)));
            quoteDetails.addView(timestampTicker,new LinearLayout.LayoutParams(-1,dp(22)));
            livePage.addView(quoteDetails,matchWrap());
            for(TextView detail:new TextView[]{price,bidAsk,status})detail.setOnClickListener(v->showCompactQuoteDetails());
        }
        LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);actions.setBaselineAligned(false);actions.setGravity(Gravity.CENTER_VERTICAL);
        Button refresh=new Button(this);refresh.setTag("CHART_REFRESH_QUOTE");refresh.setText("REFRESH");refresh.setTextSize(11);styleCompactButton(refresh);
        refresh.setOnClickListener(v->{if(engine!=null)engine.refresh();else if(backgroundMonitoring)MarketMonitoringService.requestManualRefresh(this,false);else Toast.makeText(this,"Mesin tick belum siap",Toast.LENGTH_SHORT).show();});
        Button refreshCandles=new Button(this);refreshCandles.setTag("CHART_REFRESH_OHLC");refreshCandles.setText("REFRESH OHLC");refreshCandles.setTextSize(11);styleCompactButton(refreshCandles);
        refreshCandles.setOnClickListener(v->{if(candleEngine!=null)candleEngine.refreshAll();else if(backgroundMonitoring)MarketMonitoringService.requestManualRefresh(this,true);else Toast.makeText(this,"Mesin candle belum siap",Toast.LENGTH_SHORT).show();});
        actions.addView(refresh,new LinearLayout.LayoutParams(0,dp(selectorHeight),1));actions.addView(refreshCandles,new LinearLayout.LayoutParams(0,dp(selectorHeight),1));if(!landscape)livePage.addView(actions);
        LinearLayout tfRow=new LinearLayout(this);tfRow.setOrientation(LinearLayout.HORIZONTAL);
        tfRow.setBaselineAligned(false);
        // Compute card widths during measurement, not after layout. In particular
        // round each real margin separately (dp(2) != 2*dp(1) at some densities).
        final int cardMargin=dp(1);
        final int minCardWidth=dp(37);
        android.widget.HorizontalScrollView tfScroll=new android.widget.HorizontalScrollView(this){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                if(mockupLandscape&&View.MeasureSpec.getMode(widthSpec)!=View.MeasureSpec.UNSPECIFIED&&tfRow.getChildCount()>0){
                    int available=View.MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight()
                            -tfRow.getPaddingLeft()-tfRow.getPaddingRight();
                    int fitted=Math.max(minCardWidth,available/tfRow.getChildCount()-2*cardMargin);
                    for(int j=0;j<tfRow.getChildCount();j++){
                        View child=tfRow.getChildAt(j);ViewGroup.LayoutParams params=child.getLayoutParams();
                        if(params.width!=fitted){params.width=fitted;child.forceLayout();}
                    }
                    tfRow.forceLayout();
                }
                super.onMeasure(widthSpec,heightSpec);
            }
        };
        tfScroll.setHorizontalScrollBarEnabled(false);
        timeframeScroll=tfScroll;
        tfScroll.setContentDescription("CHART_TIMEFRAME_NAVIGATION");
        tfScroll.addOnLayoutChangeListener((v,l,top,r,b,ol,ot,or,ob)->{
            if(r-l!=or-ol)revealSelectedTimeframe();
        });
        int refreshRowWidth=mockupLandscape?124:180;
        int uniformTfWidth=mockupLandscape?Math.max(minCardWidth,(getResources().getDisplayMetrics().widthPixels-root.getPaddingLeft()-root.getPaddingRight()-dp(refreshRowWidth))/12-2*cardMargin):0;
        for(CandleTimeframe tf:CandleTimeframe.values()){final CandleTimeframe choice=tf;TimeframeTrendButton t=new TimeframeTrendButton(this,tf.name());t.setTextSize(shortLandscape?10:11);styleCompactButton(t);t.setMinWidth(0);t.setMinimumWidth(0);t.setIncludeFontPadding(false);t.setCompactDashboard(mockupLandscape);t.setPadding(dp(mockupLandscape?3:5),0,dp(mockupLandscape?3:5),dp(mockupLandscape?(shortLandscape?17:18):tf!=CandleTimeframe.M5&&ChartTimeframeForecast.supports(tf)?32:18));t.setOnClickListener(v->{selectedTimeframe=choice;timeframeBlinkOn=true;renderTimeframeMarker();revealSelectedTimeframe();refreshSelectedHeaderPressure();updateChartFromSnapshots();renderZonePosition();});if(choice==CandleTimeframe.D1)t.setOnLongClickListener(v->{android.util.Log.i("D1HourlyForecast","D1_NATIVE_LONG_CLICK_CALLBACK");showD1HourlyForecast();return true;});timeframeButtons.put(tf,t);boolean forecastCard=tf!=CandleTimeframe.M5&&ChartTimeframeForecast.supports(tf);
            LinearLayout.LayoutParams cardParams=new LinearLayout.LayoutParams(mockupLandscape?uniformTfWidth:dp(forecastCard?181:74),dp(mockupLandscape?selectorHeight:forecastCard?54:40));
            cardParams.gravity=Gravity.CENTER_VERTICAL;
            if(mockupLandscape)cardParams.setMargins(cardMargin,0,cardMargin,0);
            tfRow.addView(t,cardParams);}
        renderTimeframeMarker();
        tfScroll.addView(tfRow);
        if(landscape){
            LinearLayout chartControls=new LinearLayout(this);
            chartControls.setOrientation(LinearLayout.HORIZONTAL);
            chartControls.setBaselineAligned(false);
            // The regular 40dp timeframe cards are centered inside the 54dp row.
            // Center the two equal-height refresh cards on that same axis.
            chartControls.setGravity(Gravity.CENTER_VERTICAL);
            if(mockupLandscape){
                refresh.setTextSize(9);refreshCandles.setTextSize(9);
                refresh.setCompoundDrawables(null,null,null,null);refreshCandles.setCompoundDrawables(null,null,null,null);
                refresh.setPadding(dp(3),0,dp(3),dp(5));refreshCandles.setPadding(dp(3),0,dp(3),dp(5));
                if(Build.VERSION.SDK_INT>=26){refresh.setAutoSizeTextTypeUniformWithConfiguration(7,10,1,android.util.TypedValue.COMPLEX_UNIT_SP);refreshCandles.setAutoSizeTextTypeUniformWithConfiguration(7,10,1,android.util.TypedValue.COMPLEX_UNIT_SP);}
            }
            chartControls.addView(actions,new LinearLayout.LayoutParams(dp(refreshRowWidth),dp(selectorHeight)));
            chartControls.addView(tfScroll,new LinearLayout.LayoutParams(0,dp(mockupLandscape?selectorHeight:54),1));
            livePage.addView(chartControls,matchWrap());
        }else livePage.addView(tfScroll,matchWrap());
        if(mockupLandscape){
            chatSplit=new LinearLayout(this);chatSplit.setOrientation(LinearLayout.HORIZONTAL);chatSplit.setBaselineAligned(false);
            chatChartColumn=new LinearLayout(this);chatChartColumn.setOrientation(LinearLayout.VERTICAL);
            chatSplit.addView(chatChartColumn,new LinearLayout.LayoutParams(0,-1,63));
            livePage.addView(chatSplit,new LinearLayout.LayoutParams(-1,0,1));
        }
        LinearLayout chartBody=chatChartColumn==null?livePage:chatChartColumn;
        chartView=new LiveCandleChartView(this);chartView.setIchimoku(selectedIchimoku);chartView.setContentDescription("LIVE_CANDLE_CHART");chartBody.addView(chartView,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout overlays=new LinearLayout(this);overlays.setOrientation(LinearLayout.HORIZONTAL);
        Button ema=new Button(this);ema.setText("EMA: "+selectedEma);ema.setTextSize(10);styleCompactButton(ema);ema.setOnClickListener(v->{String[] opts={"OFF","10","20","50","100","200"};int idx=0;for(int i=0;i<opts.length;i++)if(opts[i].equals(selectedEma))idx=i;selectedEma=opts[(idx+1)%opts.length];chartView.setEma(selectedEma);ema.setText("EMA: "+selectedEma);});
        Button ichimoku=new Button(this);ichimoku.setText("ICHIMOKU: "+(selectedIchimoku?"ON":"OFF"));
        ichimoku.setTextSize(10);styleCompactButton(ichimoku);
        ichimoku.setOnClickListener(v->{
            selectedIchimoku=!selectedIchimoku;
            getSharedPreferences("chart_display_settings",MODE_PRIVATE).edit().putBoolean("ichimoku_enabled",selectedIchimoku).apply();
            ichimoku.setText("ICHIMOKU: "+(selectedIchimoku?"ON":"OFF"));styleCompactButton(ichimoku);
            chartView.setIchimoku(selectedIchimoku);
        });
        Button indicator=new Button(this);indicator.setText("INDICATOR: "+selectedChartIndicator);indicator.setTextSize(10);styleCompactButton(indicator);indicator.setOnClickListener(v->{String[] opts={"RSI14","MOM14","ADX14","ATR14"};int idx=0;for(int i=0;i<opts.length;i++)if(opts[i].equals(selectedChartIndicator))idx=i;selectedChartIndicator=opts[(idx+1)%opts.length];indicator.setText("INDICATOR: "+selectedChartIndicator);updateChartIndicatorLabel();});
        overlays.addView(ema,new LinearLayout.LayoutParams(0,dp(overlayHeight),1));
        overlays.addView(ichimoku,new LinearLayout.LayoutParams(0,dp(overlayHeight),1));
        LinearLayout secondOverlays=new LinearLayout(this);secondOverlays.setOrientation(LinearLayout.HORIZONTAL);
        if(landscape)overlays.addView(indicator,new LinearLayout.LayoutParams(0,dp(overlayHeight),1));
        else secondOverlays.addView(indicator,new LinearLayout.LayoutParams(0,dp(40),1));
        chartBody.addView(overlays);
        if(!landscape)chartBody.addView(secondOverlays);
        chartIndicatorLabel=text("RSI14: DATA UNAVAILABLE",10,0xFFFFD166);
        chartIndicatorLabel.setBackground(neonSurface(0xFF9B771F,0xFF172233,0xFF080F1D));
        chartIndicatorLabel.setPadding(dp(5),dp(2),dp(5),dp(2));
        if(!mockupLandscape)chartBody.addView(chartIndicatorLabel,matchWrap());
        // Keep the chart weighted; long OHLC diagnostics must never consume its viewport.
        Button ohlcDetails=new Button(this);
        ohlcDetails.setText("DETAIL OHLC");
        ohlcDetails.setTextSize(10);styleCompactButton(ohlcDetails);
        ohlcDetails.setOnClickListener(v->{
            ScrollView details=new ScrollView(this);
            TextView content=text(candleSummary.getText().toString(),12,0xFFEAF2FF);
            details.addView(content);
            new AlertDialog.Builder(this).setTitle("OHLC — seluruh timeframe")
                .setView(details).setPositiveButton("TUTUP",null).show();
        });
        if(landscape) overlays.addView(ohlcDetails,new LinearLayout.LayoutParams(0,dp(overlayHeight),1));
        if(mockupLandscape)for(int i=0;i<overlays.getChildCount();i++){
            LinearLayout.LayoutParams params=(LinearLayout.LayoutParams)overlays.getChildAt(i).getLayoutParams();
            params.setMargins(dp(1),dp(1),dp(1),dp(1));
        }
        if(!landscape) secondOverlays.addView(ohlcDetails,new LinearLayout.LayoutParams(0,dp(40),1));
        zoneCompact=text("POSISI ZONA: menunggu data LIVE",10,0xFFFFD166);
        zoneCompact.setBackground(neonSurface(0xFFFFB300,0xFF101820,0xFF101820));
        zoneCompact.setPadding(dp(7),0,dp(7),dp(2));
        zoneCompact.setMaxLines(1);
        zoneCompact.setEllipsize(android.text.TextUtils.TruncateAt.END);
        zoneCompact.setTextSize(12);
        zoneCompact.setTypeface(premiumFont(false));
        zoneCompact.setGravity(Gravity.CENTER_VERTICAL);
        zoneCompact.setMinHeight(dp(22));
        zoneCompact.setContentDescription("ZONE_POSITION_DETAILS");
        zoneCompact.setOnClickListener(v->{
            ScrollView scroll=new ScrollView(this);
            zoneDialogDetail=text("",13,0xFFEAF2FF);
            zoneDialogDetail.setText(zoneDetail.getText());
            scroll.addView(zoneDialogDetail);
            // Keep the action row stationary as the live report grows or shrinks.
            // Only the report scrolls; the close button must not follow its height.
            int windowHeight=getWindow().getDecorView().getHeight();
            if(windowHeight<=0)windowHeight=getResources().getDisplayMetrics().heightPixels;
            int reportHeight=Math.max(dp(100),Math.min(dp(440),Math.round(windowHeight*0.42f)));
            android.widget.FrameLayout report=new android.widget.FrameLayout(this);
            report.addView(scroll,new android.widget.FrameLayout.LayoutParams(-1,reportHeight));
            AlertDialog dialog=new AlertDialog.Builder(this).setTitle("POSISI HARGA LIVE — SUPPLY / DEMAND")
                    .setView(report).setPositiveButton("TUTUP",null).create();
            dialog.setOnDismissListener(x->zoneDialogDetail=null);
            dialog.show();
        });
        if(mockupLandscape){
            LinearLayout footer=new LinearLayout(this);footer.setOrientation(LinearLayout.HORIZONTAL);footer.setGravity(Gravity.CENTER_VERTICAL);
            footer.setBackground(neonSurface(0xFFD9B150,0xFF0D2839,0xFF040B13));
            chartIndicatorLabel.setBackground(null);zoneCompact.setBackground(null);
            chartIndicatorLabel.setSingleLine(true);chartIndicatorLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
            chartIndicatorLabel.setGravity(Gravity.CENTER_VERTICAL);chartIndicatorLabel.setPadding(dp(7),0,dp(3),dp(4));
            chartIndicatorLabel.setTextSize(10);
            chartIndicatorLabel.setOnClickListener(v->{new AlertDialog.Builder(this).setTitle("INDIKATOR CHART").setMessage(chartIndicatorLabel.getText()).setPositiveButton("TUTUP",null).show();});
            footer.addView(chartIndicatorLabel,new LinearLayout.LayoutParams(0,dp(footerHeight),2));
            footer.addView(zoneCompact,new LinearLayout.LayoutParams(0,dp(footerHeight),1));
            chartBody.addView(footer,matchWrap());
        }else chartBody.addView(zoneCompact,matchWrap());
        chartBody.addView(goldAccent(),new LinearLayout.LayoutParams(-1,dp(2)));
        addPage(livePage);

        LinearLayout journeyPage=scrollPage();zoneDetail=text("POSISI HARGA LIVE: menunggu data",12,0xFFEAF2FF);journeyPage.addView(zoneDetail,matchWrap());journeyPage.addView(marketJourneySummary,matchWrap());journeyPage.addView(supplySummary,matchWrap());journeyPage.addView(structureSummary,matchWrap());addScrollPage(journeyPage,true);
        LinearLayout indicatorPage=scrollPage();indicatorPage.addView(indicatorSummary,matchWrap());addScrollPage(indicatorPage);
        LinearLayout signalPage=scrollPage();
        forecastSummary=text("PREDIKSI CANDLE BERIKUTNYA (uji)\nM3: menunggu | M5: menunggu | M15: menunggu",12,0xFFFFD166);
        forecastSummary.setContentDescription("NEXT_CANDLE_FORECAST_SUMMARY");
        signalPage.addView(forecastSummary,matchWrap());
        Button forecastAudit=new Button(this);
        forecastAudit.setText("AUDIT PREDIKSI CANDLE");
        forecastAudit.setContentDescription("NEXT_CANDLE_FORECAST_AUDIT");
        forecastAudit.setOnClickListener(v->{
            forecastAudit.setEnabled(false);
            final long contextAt=System.currentTimeMillis();
            final boolean contextLive=voiceMarketFresh();
            final Map<CandleTimeframe,CandleEngine.Snapshot> contextSnapshots=
                    (backgroundMonitoring||MarketMonitoringService.isActive())
                        ?MarketMonitoringService.currentCandleSnapshots():latestSnapshots;
            CandleForecastAudit.readSummary(report->{
                String context;
                try{context=com.xauusdpro99.data.prediction.MarketRegimeNewsReport.render(
                        contextSnapshots,economicNewsEngine,contextAt,contextLive);}
                catch(RuntimeException failure){context="Audit kondisi pasar belum tersedia: "+failure.getClass().getSimpleName();}
                final String result=report+"\n\n"+context;
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    forecastAudit.setEnabled(true);
                    new AlertDialog.Builder(this).setTitle("Audit prediksi candle")
                            .setMessage(result).setPositiveButton("OK",null).show();
                });
            });
        });
        signalPage.addView(forecastAudit,matchWrap());
        Button pathAudit=new Button(this);
        pathAudit.setText("PREDIKSI JALUR CANDLE");
        pathAudit.setContentDescription("CANDLE_PATH_AUDIT");
        pathAudit.setOnClickListener(v->{
            pathAudit.setEnabled(false);
            CandlePathAudit.read(report->runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                pathAudit.setEnabled(true);
                new AlertDialog.Builder(this).setTitle("Prediksi jalur candle").setMessage(report).setPositiveButton("OK",null).show();
            }));
        });
        signalPage.addView(pathAudit,matchWrap());
        candlePathVoiceSwitch=new Button(this);
        candlePathVoiceSwitch.setContentDescription("CANDLE_PATH_VOICE_SWITCH");
        updateCandlePathVoiceSwitch();
        candlePathVoiceSwitch.setOnClickListener(v->{
            notificationPrefs.edit().putBoolean(NotificationSettings.PATH_VOICE,!NotificationSettings.pathVoicePreferenceEnabled(notificationPrefs)).apply();
            updateCandlePathVoiceSwitch();
        });
        signalPage.addView(candlePathVoiceSwitch,matchWrap());
        m1VoiceSwitch=new Button(this);
        m1VoiceSwitch.setContentDescription("M1_FORECAST_VOICE_SWITCH");
        updateM1VoiceSwitch();
        m1VoiceSwitch.setOnClickListener(v->{notificationPrefs.edit().putBoolean(NotificationSettings.M1_VOICE,!NotificationSettings.m1VoicePreferenceEnabled(notificationPrefs)).apply();updateM1VoiceSwitch();});
        signalPage.addView(m1VoiceSwitch,matchWrap());
        zonePresenceVoiceSwitch=new Button(this);
        zonePresenceVoiceSwitch.setContentDescription("ZONE_PRESENCE_VOICE_SWITCH");
        updateZonePresenceVoiceSwitch();
        zonePresenceVoiceSwitch.setOnClickListener(v->{notificationPrefs.edit().putBoolean(NotificationSettings.ZONE_PRESENCE_VOICE,!NotificationSettings.zonePresenceVoiceEnabled(notificationPrefs)).apply();updateZonePresenceVoiceSwitch();});
        signalPage.addView(zonePresenceVoiceSwitch,matchWrap());
        Button decisionHistory=new Button(this);
        decisionHistory.setText("RIWAYAT & STATISTIK SINYAL");
        decisionHistory.setContentDescription("SIGNAL_DECISION_HISTORY");
        decisionHistory.setOnClickListener(v->showSignalHistory());
        signalPage.addView(decisionHistory,matchWrap());
        signalPage.addView(signalSummary,matchWrap());
        signalPage.addView(entryRiskSummary,matchWrap());
        addScrollPage(signalPage);
        LinearLayout newsPage=scrollPage();newsPage.addView(text("ECONOMIC CALENDAR",15,0xFFFFFFFF),matchWrap());
        Button configureCalendar=new Button(this);configureCalendar.setText("ATUR SUMBER KALENDER EKONOMI");configureCalendar.setOnClickListener(v->configureCalendarEndpoint());newsPage.addView(configureCalendar,matchWrap());
        Button refreshCalendar=new Button(this);refreshCalendar.setText("REFRESH ECONOMIC CALENDAR");refreshCalendar.setOnClickListener(v->fetchEconomicCalendar(true));newsPage.addView(refreshCalendar,matchWrap());
        newsPage.addView(economicNewsSummary,matchWrap());addScrollPage(newsPage);
        LinearLayout notificationPage=scrollPage();addNotificationControls(notificationPage);addMonitoringControls(notificationPage);
        Button historyImport=new Button(this);
        historyImport.setText("IMPOR HISTORI LOKAL (KANDIDAT)");
        historyImport.setContentDescription("LOCAL_HISTORY_IMPORT");
        historyImport.setOnClickListener(v->{
            if(LOCAL_HISTORY_IMPORT_RUNNING.get()){
                Toast.makeText(this,"Impor kandidat masih berlangsung",Toast.LENGTH_LONG).show();
                return;
            }
            try {startActivityForResult(LocalHistoryDocument.picker(),9912);}
            catch(android.content.ActivityNotFoundException e){
                Toast.makeText(this,"Pemilih dokumen Android tidak tersedia",Toast.LENGTH_LONG).show();
            }catch(SecurityException e){
                Toast.makeText(this,"Akses pemilih dokumen ditolak",Toast.LENGTH_LONG).show();
            }
        });
        notificationPage.addView(historyImport,matchWrap());
        Button historyZipImport=new Button(this);
        historyZipImport.setText("IMPOR 14 HISTORI ZIP (KANDIDAT)");
        historyZipImport.setContentDescription("LOCAL_HISTORY_ZIP_IMPORT");
        historyZipImport.setOnClickListener(v->{
            if(LOCAL_HISTORY_IMPORT_RUNNING.get()){
                Toast.makeText(this,"Impor masih berlangsung",Toast.LENGTH_LONG).show();
                return;
            }
            try {startActivityForResult(LocalHistoryDocument.picker(),9916);}
            catch(android.content.ActivityNotFoundException|SecurityException e){
                Toast.makeText(this,"Pemilih ZIP Android tidak tersedia",Toast.LENGTH_LONG).show();
            }
        });
        notificationPage.addView(historyZipImport,matchWrap());
        Button historyCoverage=new Button(this);
        historyCoverage.setText("KAPASITAS HISTORI KANDIDAT");
        historyCoverage.setContentDescription("LOCAL_HISTORY_COVERAGE");
        historyCoverage.setOnClickListener(v->showLocalHistoryCoverage());
        notificationPage.addView(historyCoverage,matchWrap());
        Button historyAutomatic=new Button(this);
        historyAutomatic.setText("HISTORI OTOMATIS (KANDIDAT)");
        historyAutomatic.setContentDescription("LOCAL_HISTORY_AUTOMATIC_FOLDER");
        historyAutomatic.setOnClickListener(v->{
            if(LOCAL_HISTORY_IMPORT_RUNNING.get()){
                Toast.makeText(this,"Impor kandidat masih berlangsung",Toast.LENGTH_LONG).show();
                return;
            }
            new AlertDialog.Builder(this).setTitle("Histori otomatis kandidat")
                .setMessage("Pilih folder khusus yang berisi ZIP HISTORI-XAUUSD-14-FILE-ANDROID lama. Akses baca satu kali; aplikasi memuat ulang hanya bila perlu. Data kandidat tidak menggantikan BiQuote.")
                .setPositiveButton("Pilih folder",(dialog,which)->{
                    try {startActivityForResult(AutomaticLocalHistory.folderPicker(),9917);}
                    catch(android.content.ActivityNotFoundException|SecurityException e){
                        Toast.makeText(this,"Pemilih folder Android tidak tersedia",Toast.LENGTH_LONG).show();
                    }
                }).setNeutralButton("Cabut akses",(dialog,which)->revokeAutomaticHistoryFolder())
                .setNegativeButton("Batal",null).show();
        });
        notificationPage.addView(historyAutomatic,matchWrap());
        Button historyExport=new Button(this);
        historyExport.setText("EKSPOR TSV HISTORI KANDIDAT");
        historyExport.setContentDescription("LOCAL_HISTORY_EXPORT_TSV");
        historyExport.setOnClickListener(v->{
            if(LOCAL_HISTORY_IMPORT_RUNNING.get()){
                Toast.makeText(this,"Impor masih berjalan; ekspor setelah selesai",Toast.LENGTH_LONG).show();
                return;
            }
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/tab-separated-values").putExtra(Intent.EXTRA_TITLE,"xauusd-candidate-coverage.tsv");
            try {startActivityForResult(intent,9913);}
            catch(android.content.ActivityNotFoundException|SecurityException e){
                Toast.makeText(this,"Pemilih lokasi ekspor tidak tersedia",Toast.LENGTH_LONG).show();
            }
        });
        notificationPage.addView(historyExport,matchWrap());
        Button historyQuality=new Button(this);
        historyQuality.setText("EKSPOR AUDIT KUALITAS KANDIDAT");
        historyQuality.setContentDescription("LOCAL_HISTORY_QUALITY_TSV");
        historyQuality.setOnClickListener(v->{
            if(LOCAL_HISTORY_IMPORT_RUNNING.get()){
                Toast.makeText(this,"Impor masih berjalan; audit setelah selesai",Toast.LENGTH_LONG).show();
                return;
            }
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/tab-separated-values").putExtra(Intent.EXTRA_TITLE,"xauusd-candidate-quality.tsv");
            try {startActivityForResult(intent,9914);}
            catch(android.content.ActivityNotFoundException|SecurityException e){
                Toast.makeText(this,"Pemilih lokasi audit tidak tersedia",Toast.LENGTH_LONG).show();
            }
        });
        notificationPage.addView(historyQuality,matchWrap());
        Button historyResearch=new Button(this);
        historyResearch.setText("EKSPOR AUDIT KANDIDAT VS BIQUOTE & INDIKATOR");
        historyResearch.setContentDescription("LOCAL_HISTORY_RESEARCH_TSV");
        historyResearch.setOnClickListener(v->{
            if(LOCAL_HISTORY_IMPORT_RUNNING.get()){
                Toast.makeText(this,"Impor masih berjalan; audit setelah selesai",Toast.LENGTH_LONG).show();return;
            }
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/tab-separated-values").putExtra(Intent.EXTRA_TITLE,"xauusd-candidate-research.tsv");
            try {startActivityForResult(intent,9915);}
            catch(android.content.ActivityNotFoundException|SecurityException e){
                Toast.makeText(this,"Pemilih lokasi audit tidak tersedia",Toast.LENGTH_LONG).show();
            }
        });
        notificationPage.addView(historyResearch,matchWrap());
        Button outcomeAudit=new Button(this);
        outcomeAudit.setText("AUDIT HASIL NOTIFIKASI");
        outcomeAudit.setContentDescription("LIVE_ALERT_OUTCOME_AUDIT");
        outcomeAudit.setOnClickListener(v->{
            outcomeAudit.setEnabled(false);
            MarketAlertOutcomeAudit.readSummary(report->runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                outcomeAudit.setEnabled(true);
                new AlertDialog.Builder(this).setTitle("Audit hasil notifikasi").setMessage(report+"\n\n"+MarketMonitoringService.currentLatencySummary()).setPositiveButton("OK",null).show();
            }));
        });
        notificationPage.addView(outcomeAudit,matchWrap());
        Button marketReplay=new Button(this);marketReplay.setText("MARKET REPLAY");marketReplay.setContentDescription("MARKET_REPLAY_HISTORY");marketReplay.setOnClickListener(v->showReplayHistory());notificationPage.addView(marketReplay,matchWrap());
        Button replayAudit=new Button(this); replayAudit.setText("AUDIT REPLAY HISTORIS OTOMATIS");
        replayAudit.setContentDescription("CAUSAL_MARKET_REPLAY_AUDIT");
        replayAudit.setOnClickListener(v->{
            if(LOCAL_HISTORY_IMPORT_RUNNING.get()){Toast.makeText(this,"Impor masih berjalan; audit setelah selesai",Toast.LENGTH_SHORT).show();return;}
            replayAudit.setEnabled(false);
            final android.content.Context ctx=getApplicationContext();
            try{
                replayAuditExecutor.execute(()->{
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                    String report;
                    try{report=OfflineReplayReport.run(ctx,System.currentTimeMillis());}
                    catch(Exception e){report="Audit replay tidak tersedia: "+e.getClass().getSimpleName();}
                    final String result=report;
                    if(!Thread.currentThread().isInterrupted())runOnUiThread(()->{
                        if(isFinishing()||isDestroyed())return;
                        replayAudit.setEnabled(true);
                        new AlertDialog.Builder(this).setTitle("Audit replay historis").setMessage(result).setPositiveButton("TUTUP",null).show();
                    });
                });
            }catch(java.util.concurrent.RejectedExecutionException e){replayAudit.setEnabled(true);}
        });
        notificationPage.addView(replayAudit,matchWrap());
        Button adaptiveAccuracy=new Button(this); adaptiveAccuracy.setText("AUDIT AKURASI ADAPTIF");
        adaptiveAccuracy.setContentDescription("REGIME_ADAPTIVE_ACCURACY_AUDIT");
        adaptiveAccuracy.setOnClickListener(v->{
            if(LOCAL_HISTORY_IMPORT_RUNNING.get()){Toast.makeText(this,"Impor masih berjalan; audit setelah selesai",Toast.LENGTH_SHORT).show();return;}
            adaptiveAccuracy.setEnabled(false);
            final android.content.Context ctx=getApplicationContext();
            try{
                replayAuditExecutor.execute(()->{
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                    String report;
                    try{report=AdaptiveAccuracyReport.run(ctx,System.currentTimeMillis());}
                    catch(Exception e){report="Audit akurasi tidak tersedia: "+e.getClass().getSimpleName();}
                    final String result=report;
                    if(!Thread.currentThread().isInterrupted())runOnUiThread(()->{
                        if(isFinishing()||isDestroyed())return;
                        adaptiveAccuracy.setEnabled(true);
                        new AlertDialog.Builder(this).setTitle("Audit akurasi adaptif").setMessage(result).setPositiveButton("TUTUP",null).show();
                    });
                });
            }catch(java.util.concurrent.RejectedExecutionException e){adaptiveAccuracy.setEnabled(true);}
        });
        notificationPage.addView(adaptiveAccuracy,matchWrap());
        Button liveAccuracy=new Button(this); liveAccuracy.setText("AUDIT PREDIKSI LIVE");
        liveAccuracy.setContentDescription("PROSPECTIVE_LIVE_ACCURACY_AUDIT");
        liveAccuracy.setOnClickListener(v->{
            liveAccuracy.setEnabled(false);
            final android.content.Context ctx=getApplicationContext();
            try{
                replayAuditExecutor.execute(()->{
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                    String report;
                    try{report=com.xauusdpro99.data.prediction.ProspectiveSelectionMonitor.report(ctx,System.currentTimeMillis());}
                    catch(Exception e){report="Audit LIVE tidak tersedia: "+e.getClass().getSimpleName();}
                    final String result=report;
                    if(!Thread.currentThread().isInterrupted())runOnUiThread(()->{
                        if(isFinishing()||isDestroyed())return;
                        liveAccuracy.setEnabled(true);
                        new AlertDialog.Builder(this).setTitle("Audit prediksi LIVE").setMessage(result).setPositiveButton("TUTUP",null).show();
                    });
                });
            }catch(java.util.concurrent.RejectedExecutionException e){liveAccuracy.setEnabled(true);}
        });
        notificationPage.addView(liveAccuracy,matchWrap());
        Button dbProtection=new Button(this);
        dbProtection.setText("PERLINDUNGAN DATABASE SQLITE");
        dbProtection.setContentDescription("LOCAL_DATABASE_PROTECTION");
        dbProtection.setOnClickListener(v->com.xauusdpro99.data.candle.DatabaseProtectionPanel.show(this));
        notificationPage.addView(dbProtection,matchWrap());
        Button enduranceAudit=new Button(this);enduranceAudit.setText("AUDIT KETAHANAN APK 24 JAM");
        enduranceAudit.setContentDescription("APP_ENDURANCE_DIAGNOSTICS");
        enduranceAudit.setOnClickListener(v->com.xauusdpro99.monitoring.AppEnduranceDiagnostics.show(this));
        notificationPage.addView(enduranceAudit,matchWrap());
        notificationPage.addView(text("RIWAYAT ALERT PASAR",15,0xFFFFFFFF),matchWrap());notificationPage.addView(alertSummary,matchWrap());
        notificationPage.addView(text("LOG KONEKSI",15,0xFFFFFFFF),matchWrap());notificationPage.addView(log,matchWrap());
        Button dailyDetail=new Button(this);dailyDetail.setText("PREDIKSI D1 PER JAM");dailyDetail.setContentDescription("D1_HOURLY_FORECAST_DETAIL");
        dailyDetail.setOnClickListener(v->showD1HourlyForecast());notificationPage.addView(dailyDetail,matchWrap());addScrollPage(notificationPage);
        showPage(0);
        if(wideHeader){
            landscapeContainer.addView(root,new android.widget.FrameLayout.LayoutParams(-1,-1));
            landscapeContainer.addView(floatingNav,new android.widget.FrameLayout.LayoutParams(-1,-1));
            setContentView(landscapeContainer);
        }else setContentView(root);
        restoreChartHistoryOnCreate();
        requestNotificationPermission();
        if(backgroundMonitoring){
            try{
                MarketMonitoringService.start(this);
                monitoringStatus.setText("FOREGROUND SERVICE: START REQUESTED — menunggu status service");
                monitoringButton.setText("BACKGROUND MONITORING: STARTING");
            }catch(RuntimeException ex){
                backgroundMonitoring=false;
                monitoringPrefs.edit().putBoolean("background_monitor_enabled",true).apply();
                engine=new BiquoteConnectionEngine(this);candleEngine=new MultiTimeframeEngine(this, this);engine.connect();
                monitoringStatus.setText("SERVICE GAGAL DIMULAI: "+ex.getClass().getSimpleName());
                monitoringButton.setText("BACKGROUND MONITORING: NONAKTIF");
            }
        }else{
            engine.connect();
            monitoringStatus.setText("BACKGROUND MONITORING: NONAKTIF — koneksi hanya selama layar aplikasi aktif");
        }
        // Cache restore is display-only; request actual OHLC when this activity owns the engine.
        if (!backgroundMonitoring && candleEngine != null) candleEngine.refreshAll();
        newsHandler.post(newsTicker);
        timeframeHandler.post(zoneTicker);
        if(!calendarEndpoint.trim().isEmpty()) fetchEconomicCalendar();
    }


    // Color an entire logical row, including wrapped continuation text.
    // All data/validity strings and downstream calculations are unchanged.
    private void setIndicatorSummaryText(String value){
        if(indicatorSummary==null)return;
        android.text.SpannableString styled=new android.text.SpannableString(value);
        int start=0;
        while(start<value.length()){
            int newline=value.indexOf('\n',start);
            int end=newline<0?value.length():newline;
            if(end>start){
                int color=IndicatorRowPalette.colorForLine(value.substring(start,end));
                styled.setSpan(new android.text.style.ForegroundColorSpan(color),start,end,
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            start=end+1;
        }
        indicatorSummary.setText(styled);
    }

    // Read-only cached display, independent of the foreground service's network ownership.
    private String buildIndicatorSummary(Map<CandleTimeframe, CandleEngine.Snapshot> snapshots, Map<CandleTimeframe, IndicatorEngine.Result> indicatorResults) {
        return buildIndicatorSummary(snapshots,indicatorResults,System.currentTimeMillis());
    }
    private String buildIndicatorSummary(Map<CandleTimeframe, CandleEngine.Snapshot> snapshots, Map<CandleTimeframe, IndicatorEngine.Result> indicatorResults,long indicatorNow) {
        CandleEngine.Snapshot daily = snapshots.get(CandleTimeframe.D1);
        IndicatorEngine indicatorEngine = uiIndicatorEngine;
        java.util.EnumMap<CandleTimeframe,IndicatorEngine.Result> qualityInputs = new java.util.EnumMap<>(CandleTimeframe.class);
            StringBuilder indicators = new StringBuilder("INDIKATOR — candle tertutup\nNilai tersedia ditampilkan per indikator; data historis bukan sinyal LIVE.\n");
            for (CandleTimeframe tf : CandleTimeframe.values()) {
                IndicatorEngine.Result r = indicatorEngine.calculate(snapshots.get(tf), daily, indicatorNow);
                qualityInputs.put(tf,r);
                if (indicatorResults != null) indicatorResults.put(tf, r); // Trading consumers retain strict freshness validation.
                if (r.validity == IndicatorEngine.Validity.STALE) {
                    r = indicatorEngine.calculateForChart(snapshots.get(tf), daily, indicatorNow);
                }
                indicators.append("\n").append(tf).append(" | ").append(indicatorValidityId(r.validity))
                        .append(" | arah=").append(indicatorDirectionId(r.bias.name()))
                        .append(" | momentum=").append(indicatorDirectionId(r.momentumDirection.name()))
                        .append(" | kekuatan tren=").append(indicatorDirectionId(r.trendStrength.name()))
                        .append(" | volatilitas=").append(indicatorDirectionId(r.volatility.name()))
                        .append(" | candle=").append(r.closedBars)
                        .append(" | dihitung=").append(DateFormat.getDateTimeInstance().format(new Date(r.updatedAtMs))).append("\n")
                        .append("RSI14=").append(indicatorValue(r.rsi14)).append(" MOM14=").append(indicatorValue(r.momentum14))
                        .append(" ADX14=").append(indicatorValue(r.adx14)).append(" +DI=").append(indicatorValue(r.plusDi14))
                        .append(" -DI=").append(indicatorValue(r.minusDi14)).append("\n")
                        .append("EMA10/20/50/100/200=").append(indicatorValue(r.ema10)).append("/")
                        .append(indicatorValue(r.ema20)).append("/").append(indicatorValue(r.ema50)).append("/")
                        .append(indicatorValue(r.ema100)).append("/").append(indicatorValue(r.ema200)).append("\n")
                        .append("Tenkan/Kijun/SpanA/SpanB=").append(indicatorValue(r.tenkan9)).append("/")
                        .append(indicatorValue(r.kijun26)).append("/").append(indicatorValue(r.senkouA)).append("/")
                        .append(indicatorValue(r.senkouB52)).append("\n")
                        .append("ATR14=").append(indicatorValue(r.atr14))
                        .append(" ATR%=").append(indicatorValue(r.atrPercent)).append("\n")
                        .append("Pivot/R1/R2/R3/S1/S2/S3=").append(indicatorValue(r.pivot)).append("/")
                        .append(indicatorValue(r.r1)).append("/").append(indicatorValue(r.r2)).append("/").append(indicatorValue(r.r3)).append("/")
                        .append(indicatorValue(r.s1)).append("/").append(indicatorValue(r.s2)).append("/").append(indicatorValue(r.s3)).append("\n")
                        .append("Swing S=").append(r.swingSupports.toString())
                        .append(" R=").append(r.swingResistances.toString()).append("\n")
                        .append(indicatorValidityId(r.validity)).append("\n");
            }

        indicators.append(com.xauusdpro99.data.candle.CandleQualityAlignment.audit(snapshots,qualityInputs,indicatorNow).render());
        return indicators.toString();
    }

    private void restoreChartHistoryOnCreate() {
        new Thread(() -> {
            long now = System.currentTimeMillis();
            java.util.EnumMap<CandleTimeframe, CandleEngine.Snapshot> cached =
                    new java.util.EnumMap<>(CandleTimeframe.class);
            try (com.xauusdpro99.data.candle.CandleStore store =
                         new com.xauusdpro99.data.candle.CandleStore(getApplicationContext())) {
                for (CandleTimeframe tf : CandleTimeframe.values()) {
                    if (!tf.nativeSupported) continue;
                    CandleEngine local = new CandleEngine(tf);
                    local.restoreNativeHistory(store.loadNative(tf, CandleEngine.RETAIN_CLOSED, now), now);
                    cached.put(tf, local.snapshot(now));
                }
                cached.putAll(MultiTimeframeEngine.restoreDerivedCache(store, now));
            } catch (Exception error) {
                android.util.Log.w("ChartCache", "SQLite display restore failed", error);
                return;
            }
            final String cachedIndicators = buildIndicatorSummary(cached, null);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || !latestSnapshots.isEmpty()) return;
                setIndicatorSummaryText(cachedIndicators);
                latestSnapshots = java.util.Collections.unmodifiableMap(cached);
                updateChartFromSnapshots();
                CandleEngine.Snapshot historicalM1 = cached.get(CandleTimeframe.M1);
                if (historicalM1 != null && !historicalM1.closed.isEmpty()) {
                    Candle last = historicalM1.closed.get(historicalM1.closed.size()-1);
                    signalSummary.setText("SIGNAL CENTER — STALE HISTORIS"
                            + "\nClose M1 terakhir: " + fmt(last.close)
                            + "\nCandle tertutup M1: " + historicalM1.closed.size()
                            + "\nWaktu candle: " + DateFormat.getDateTimeInstance().format(new Date(last.closeTimeMs()))
                            + "\nNO TRADE — skor belum dievaluasi; data LIVE belum tervalidasi."
                            + "\nBatas kandidat: 57; seluruh hard gate tetap wajib.");
                    entryRiskSummary.setText("ENTRY / RISK PLAN — DITAHAN"
                            + "\nBUY/SELL, Entry, SL dan TP1–TP3 belum tersedia tanpa sinyal valid.");
                    marketJourneySummary.setText("MARKET JOURNEY — STALE HISTORIS"
                            + "\nClose M1 terakhir: " + fmt(last.close)
                            + "\nWaktu candle: " + DateFormat.getDateTimeInstance().format(new Date(last.closeTimeMs()))
                            + "\nSinyal dan target trading LIVE ditahan." + historicalJourneyContext(cached));
                }
                android.util.Log.i("ChartCache", "Restored display-only native M1 closed="
                        + cached.get(CandleTimeframe.M1).closed.size());
            });
        }, "chart-cache-restore").start();
    }

    private LinearLayout scrollPage(){LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(8,8,8,20);return content;}
    private void addPage(View page){appPages.add(page);pageHost.addView(page,new LinearLayout.LayoutParams(-1,-1));}
    private void addScrollPage(LinearLayout content){addScrollPage(content,false);}
    private void addScrollPage(LinearLayout content,boolean keepEnd){
        int[] accents={0xFFFFC107,0xFF28A9FF,0xFFC471FF,0xFF56EF72,0xFFFF526B,0xFF28A9FF};
        int accent=accents[Math.min(appPages.size(),accents.length-1)];
        content.setBackgroundColor(0xFF060D17);
        for(int i=0;i<content.getChildCount();i++){
            View child=content.getChildAt(i);
            if(child instanceof Button){
                Button button=(Button)child;
                button.setBackground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(0x44FFFFFF),
                        neonSurface(accent,0xFF18283C,0xFF0C1523),null));
                button.setBackgroundTintList(null);
                button.setPadding(dp(9),dp(4),dp(9),dp(6));
                button.setTextColor(0xFFEAF2FF);
                button.setTypeface(premiumFont(false));
                button.setPaintFlags(button.getPaintFlags()|android.graphics.Paint.ANTI_ALIAS_FLAG|android.graphics.Paint.SUBPIXEL_TEXT_FLAG);
            }else if(child instanceof TextView){
                TextView label=(TextView)child;
                if(label.getTextSize()>=15*getResources().getDisplayMetrics().scaledDensity&&label.getText().length()<64){
                    label.setTextColor(accent);
                    label.setTypeface(premiumFont(false));
                }else{
                    label.setBackground(neonSurface(accent,0xFF122235,0xFF080F1D));
                    label.setPadding(dp(9),dp(8),dp(9),dp(10));
                }
            }
            if(child.getLayoutParams() instanceof LinearLayout.LayoutParams){
                LinearLayout.LayoutParams params=(LinearLayout.LayoutParams)child.getLayoutParams();
                params.bottomMargin=dp(3);
            }
        }
        ScrollView scroll=keepEnd?new EndAnchoredScrollView(this):new ScrollView(this);scroll.setFillViewport(false);scroll.addView(content);LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);page.addView(scroll,new LinearLayout.LayoutParams(-1,-1));addPage(page);}
    private void showPage(int index){if(index!=0)closeMarketChat();for(int i=0;i<appPages.size();i++)appPages.get(i).setVisibility(i==index?View.VISIBLE:View.GONE);for(int i=0;i<primaryPageButtons.length;i++)if(primaryPageButtons[i]!=null)primaryPageButtons[i].setSelected(i==index);if(index==0)revealSelectedTimeframe();}
    // Display-only historical context. Never feed these results to scoring or alerts.
    private String historicalJourneyContext(Map<CandleTimeframe,CandleEngine.Snapshot> snapshots){
        StringBuilder out=new StringBuilder("\nKONTEKS HISTORIS — bukan sinyal LIVE\n");
        long now=System.currentTimeMillis();
        for(CandleTimeframe tf:CandleTimeframe.values()){
            if(tf.durationMs<CandleTimeframe.M5.durationMs)continue;
            CandleEngine.Snapshot snap=snapshots.get(tf);
            if(snap==null||snap.closed.isEmpty())continue;
            Candle last=snap.closed.get(snap.closed.size()-1);
            IndicatorEngine.Result ir=uiIndicatorEngine.calculateForChart(snap,snapshots.get(CandleTimeframe.D1),now);
            SupplyDemandEngine.Result sd=uiSupplyEngine.analyzeForChart(snap,last.close,now);
            out.append(tf).append(" | close=").append(fmt(last.close)).append(" | bias historis=").append(ir.bias)
                .append(" | waktu=").append(DateFormat.getDateTimeInstance().format(new Date(last.closeTimeMs()))).append("\n");
            out.append("Swing S=").append(ir.swingSupports).append(" R=").append(ir.swingResistances).append("\n");
            for(SupplyDemandEngine.Zone z:sd.activeZones())out.append(z.label).append(" [").append(fmt(z.lower)).append("–").append(fmt(z.upper)).append("]\n");
        }
        return out.toString();
    }

    // Same validated quote and mid price as the large LIVE display. No candle is
    // synthesized from it and historical indicator/forecast inputs are unchanged.
    private void renderChartLivePrice(){
        if(chartView==null)return;
        QuoteObservation q=quoteObservation;
        if(voiceMarketFresh(q))chartView.setLivePrice(q.tick.mid,q.receivedAt);
        else chartView.setLivePrice(Double.NaN,0L);
        // Same validated quote observation; new unchanged displayed price is yellow.
        // A stale or first quote is neutral gold, never a directional signal.
        if(price instanceof MetallicLivePriceView)
            ((MetallicLivePriceView)price).setDirectionColor(chartView.largeLivePriceColor());
    }

    private void updateChartFromSnapshots(){
        if(chartView==null)return;CandleEngine.Snapshot snap=latestSnapshots.get(selectedTimeframe);
        java.util.List<LiveCandleChartView.Zone> zones=new java.util.ArrayList<>();
        double sup=Double.NaN,res=Double.NaN;
        if(snap!=null){
            double current=snap.closed.isEmpty()?Double.NaN:snap.closed.get(snap.closed.size()-1).close;
            SupplyDemandEngine.Result z=uiSupplyEngine.analyzeForChart(snap,current,System.currentTimeMillis());
            for(SupplyDemandEngine.Zone item:z.activeZones())zones.add(new LiveCandleChartView.Zone(item.lower,item.upper,item.type==SupplyDemandEngine.ZoneType.DEMAND,item.label));
            IndicatorEngine.Result ir=uiIndicatorEngine.calculateForChart(snap,latestSnapshots.get(CandleTimeframe.D1),System.currentTimeMillis());
            if(!ir.swingSupports.isEmpty())sup=ir.swingSupports.get(ir.swingSupports.size()-1);
            if(!ir.swingResistances.isEmpty())res=ir.swingResistances.get(ir.swingResistances.size()-1);
        }
        chartView.setData(snap==null?java.util.Collections.emptyList():snap.closed,zones,selectedTimeframe.name()+(snap!=null && snap.sourceStatus==CandleEngine.SourceStatus.STALE?" | STALE HISTORIS":""),sup,res);
        chartView.setEma(selectedEma);chartView.setIchimoku(selectedIchimoku);renderChartLivePrice();updateChartIndicatorLabel();
    }
    private void updateChartIndicatorLabel(){
        if(chartIndicatorLabel==null)return;CandleEngine.Snapshot snap=latestSnapshots.get(selectedTimeframe);
        if(snap==null){chartIndicatorLabel.setText(selectedChartIndicator+": DATA UNAVAILABLE | "+selectedTimeframe.name()+" Support: -- | Resistance: --"+(selectedTimeframe==CandleTimeframe.D1?" | Pivot harian: --":""));return;}
        IndicatorEngine.Result r=uiIndicatorEngine.calculateForChart(snap,latestSnapshots.get(CandleTimeframe.D1),System.currentTimeMillis());
        Double v="MOM14".equals(selectedChartIndicator)?r.momentum14:"ADX14".equals(selectedChartIndicator)?r.adx14:"ATR14".equals(selectedChartIndicator)?r.atr14:r.rsi14;
        String levels=" | "+selectedTimeframe.name()+" Support: "+(r.swingSupports.isEmpty()?"--":fmt(r.swingSupports.get(r.swingSupports.size()-1)))+" | Resistance: "+(r.swingResistances.isEmpty()?"--":fmt(r.swingResistances.get(r.swingResistances.size()-1)));
        if(selectedTimeframe==CandleTimeframe.D1)levels+=" | Pivot harian: "+fmt(r.pivot)+" | S1: "+fmt(r.s1)+" | S2: "+fmt(r.s2)+" | S3: "+fmt(r.s3)+" | R1: "+fmt(r.r1)+" | R2: "+fmt(r.r2)+" | R3: "+fmt(r.r3);
        chartIndicatorLabel.setText(selectedChartIndicator+" • "+fmt(v)+" • "+(connectionStatus==BiquoteConnectionEngine.Status.LIVE?r.validity:"STALE")+" • "+(connectionStatus==BiquoteConnectionEngine.Status.LIVE?snap.sourceStatus:"NOT LIVE")+levels);
        chartIndicatorLabel.setMaxLines(Integer.MAX_VALUE);
        chartIndicatorLabel.setEllipsize(null);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void appendQuoteColor(android.text.SpannableStringBuilder text,String value,int color){
        int start=text.length();text.append(value);
        text.setSpan(new android.text.style.ForegroundColorSpan(color),start,text.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
    private View goldAccent(){
        View accent=new View(this){
            private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.Path path=new android.graphics.Path();
            @Override protected void onDraw(android.graphics.Canvas c){
                super.onDraw(c);float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
                paint.setShader(new android.graphics.LinearGradient(0,0,w,0,new int[]{0x003D2900,0xFFFFD740,0xFF9B6B12,0x00FFB300},null,android.graphics.Shader.TileMode.CLAMP));
                paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(dp(1));
                path.reset();path.moveTo(0,h*.7f);path.cubicTo(w*.25f,0,w*.65f,h,w,h*.2f);c.drawPath(path,paint);
                paint.setShader(null);
            }
        };
        accent.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return accent;
    }
    private android.graphics.drawable.Drawable neonSurface(int edge,int top,int bottom) {
        return new RoboticFrameDrawable(getResources().getDisplayMetrics().density,edge,top,bottom);
    }
    // Native vector icons: no bitmap scaling or external font dependency.
    /** Icon-only navigation editor when docked; keeps the original finish label in edit mode. */
    private static final class NavigationSettingsButton extends Button {
        private final android.graphics.Paint gearPaint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path gearPath=new android.graphics.Path();
        NavigationSettingsButton(android.content.Context context){super(context);}
        @Override protected void onDraw(android.graphics.Canvas canvas){
            super.onDraw(canvas);
            if(getText().length()!=0)return;
            float radius=Math.min(12f*getResources().getDisplayMetrics().density,Math.min(getWidth(),getHeight())*.38f);
            if(radius<=0)return;
            float cx=getWidth()/2f, cy=getHeight()/2f;
            gearPath.reset();
            gearPath.setFillType(android.graphics.Path.FillType.EVEN_ODD);
            for(int i=0;i<32;i++){
                double angle=-Math.PI/2+i*Math.PI*2/32.0;
                float r=(i%4==0||i%4==3)?radius*.75f:radius;
                float x=cx+(float)Math.cos(angle)*r,y=cy+(float)Math.sin(angle)*r;
                if(i==0)gearPath.moveTo(x,y);else gearPath.lineTo(x,y);
            }
            gearPath.close();
            gearPath.addCircle(cx,cy,radius*.38f,android.graphics.Path.Direction.CW);
            gearPaint.setColor(0xFFEAF2FF);
            canvas.drawPath(gearPath,gearPaint);
        }
    }

    private android.graphics.drawable.Drawable controlIcon(String label,int color){
        final String kind=label;
        if(!(kind.equals("LIVE CHART")||kind.equals("MARKET JOURNEY")||kind.equals("INDICATOR CENTER")||kind.equals("SIGNAL CENTER")||kind.equals("NEWS")||kind.equals("NOTIFICATIONS")||kind.equals("REFRESH")||kind.equals("REFRESH OHLC")||kind.startsWith("EMA:")||kind.startsWith("ICHIMOKU:")||kind.startsWith("INDICATOR:")||kind.equals("DETAIL OHLC")))return null;
        android.graphics.drawable.Drawable icon=new android.graphics.drawable.Drawable(){
            private final android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override public void draw(android.graphics.Canvas c){
                c.save();c.translate(getBounds().left,getBounds().top);c.scale(getBounds().width()/24f,getBounds().height()/24f);
                p.setColor(color);p.setStyle(android.graphics.Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setStrokeCap(android.graphics.Paint.Cap.ROUND);p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
                android.graphics.Path q=new android.graphics.Path();
                if(kind.equals("LIVE CHART")||kind.startsWith("EMA:")){
                    q.moveTo(3,3);q.lineTo(3,21);q.lineTo(22,21);q.moveTo(6,16);q.lineTo(11,10);q.lineTo(15,13);q.lineTo(21,5);q.moveTo(16,5);q.lineTo(21,5);q.lineTo(21,10);
                }else if(kind.startsWith("ICHIMOKU:")){
                    q.moveTo(2,17);q.lineTo(7,8);q.lineTo(12,12);q.lineTo(17,5);q.lineTo(22,7);
                    q.moveTo(2,21);q.lineTo(7,14);q.lineTo(12,16);q.lineTo(17,11);q.lineTo(22,13);
                }else if(kind.equals("MARKET JOURNEY")){
                    q.moveTo(3,5);q.lineTo(9,2);q.lineTo(15,5);q.lineTo(21,2);q.lineTo(21,19);q.lineTo(15,22);q.lineTo(9,19);q.lineTo(3,22);q.close();q.moveTo(9,2);q.lineTo(9,19);q.moveTo(15,5);q.lineTo(15,22);
                }else if(kind.equals("SIGNAL CENTER")){
                    c.drawCircle(12,12,8,p);c.drawCircle(12,12,3,p);c.drawLine(12,1,12,5,p);c.drawLine(12,19,12,23,p);c.drawLine(1,12,5,12,p);c.drawLine(19,12,23,12,p);
                }else if(kind.equals("NEWS")){
                    c.drawRect(3,3,21,21,p);c.drawRect(6,6,11,11,p);for(int y=7;y<=17;y+=5)c.drawLine(14,y,18,y,p);c.drawLine(6,16,11,16,p);
                }else if(kind.equals("NOTIFICATIONS")){
                    q.moveTo(4,18);q.lineTo(7,14);q.lineTo(7,8);q.quadTo(7,3,12,3);q.quadTo(17,3,17,8);q.lineTo(17,14);q.lineTo(20,18);q.close();c.drawArc(9,17,15,23,0,180,false,p);
                }else if(kind.equals("REFRESH")){
                    c.drawArc(4,4,20,20,40,285,false,p);q.moveTo(20,3);q.lineTo(20,10);q.lineTo(13,10);
                }else if(kind.equals("DETAIL OHLC")){
                    for(int y=0;y<=8;y+=4){q.moveTo(2,7+y);q.lineTo(12,2+y);q.lineTo(22,7+y);q.lineTo(12,12+y);q.close();}
                }else{
                    for(int i=0;i<3;i++){int x=5+i*7;int y=5+(i%2)*4;c.drawLine(x,y-3,x,21,p);c.drawRect(x-2,y,x+2,y+9,p);}
                }
                c.drawPath(q,p);c.restore();
            }
            @Override public void setAlpha(int alpha){p.setAlpha(alpha);}
            @Override public void setColorFilter(android.graphics.ColorFilter filter){p.setColorFilter(filter);}
            @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
        };
        icon.setBounds(0,0,dp(15),dp(15));return icon;
    }
    private android.graphics.Typeface orbitronFont, rajdhaniFont;
    private android.graphics.Typeface premiumFont(boolean display){
        if(display){
            if(orbitronFont==null)orbitronFont=android.graphics.Typeface.create(android.graphics.Typeface.createFromAsset(getAssets(),"fonts/Orbitron.ttf"),android.graphics.Typeface.BOLD);
            return orbitronFont;
        }
        if(rajdhaniFont==null)rajdhaniFont=android.graphics.Typeface.createFromAsset(getAssets(),"fonts/Rajdhani-Bold.ttf");
        return rajdhaniFont;
    }
    /** Gold-edged navy cards keep existing page names, icons, accessibility
     * and click listeners; the selected page has a clear cyan accent. */
    private void stylePrimaryNavigation(Button b){
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_selected},neonSurface(0xFF5CEAFF,0xFF116B8A,0xFF061C2B));
        states.addState(new int[]{},neonSurface(0xFF54C2D9,0xFF16475B,0xFF030B13));
        b.setBackgroundTintList(null);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x44FFFFFF),states,null));
    }
    private void styleCompactButton(Button button) {
        String label=button.getText().toString();
        int edge=0xFF28A9FF, top=0xFF123D70, bottom=0xFF071D42;
        if(label.equals("LIVE CHART")||label.startsWith("EMA:")){
            edge=0xFFFFC107;top=0xFF624000;bottom=0xFF302000;
        }else if(label.startsWith("ICHIMOKU:")){
            boolean on=label.endsWith("ON");
            edge=on?0xFF50FFB0:0xFF329C85;top=on?0xFF146D4D:0xFF153F37;bottom=on?0xFF093D2F:0xFF092823;
        }else if(label.equals("INDICATOR CENTER")||label.startsWith("INDICATOR:")){
            edge=0xFFC471FF;top=0xFF49206C;bottom=0xFF241039;
        }else if(label.equals("SIGNAL CENTER")){
            edge=0xFF56EF72;top=0xFF185A2A;bottom=0xFF092D17;
        }else if(label.equals("NEWS")){
            edge=0xFFFF526B;top=0xFF702031;bottom=0xFF390C19;
        }else if(label.equals("REFRESH OHLC")||label.equals("DETAIL OHLC")){
            edge=0xFF00E5FF;top=0xFF125667;bottom=0xFF082C39;
        }
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
        if(label.equals("LIVE CHART")||label.equals("ATUR")){
            states.addState(new int[]{android.R.attr.state_selected},neonSurface(0xFFFFF078,0xFF8A5700,0xFF493000));
        }
        if(label.matches("M[1235]|M15|M30|H1|H4|H8|H12|D1|W1")){
            states.addState(new int[]{android.R.attr.state_selected},neonSurface(0xFFFFD740,0xFF654400,0xFF382000));
        }
        states.addState(new int[]{},neonSurface(edge,top,bottom));
        if(button instanceof TimeframeTrendButton)((TimeframeTrendButton)button).applyTrendBackground();
        else {button.setBackgroundTintList(null);button.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x44FFFFFF),states,null));}
        button.setTextColor(0xFFFFFFFF);
        android.graphics.drawable.Drawable icon=controlIcon(label,edge);
        if(icon!=null){button.setCompoundDrawables(icon,null,null,null);button.setCompoundDrawablePadding(dp(3));}
        button.setPaintFlags(button.getPaintFlags()|android.graphics.Paint.ANTI_ALIAS_FLAG|android.graphics.Paint.SUBPIXEL_TEXT_FLAG);
        button.setTypeface(premiumFont(false));
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(dp(5),0,dp(5),dp(2));
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setPaintFlags(view.getPaintFlags() | android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.SUBPIXEL_TEXT_FLAG);
        view.setPadding(0, 7, 0, 7);
        return view;
    }
    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void quoteDivider(LinearLayout row){
        View divider=new View(this);divider.setBackgroundColor(0xFFB58F43);
        divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(1),dp(20));p.gravity=Gravity.CENTER_VERTICAL;
        p.setMargins(dp(2),0,dp(2),0);row.addView(divider,p);
    }
    private void showCompactQuoteDetails(){
        ScrollView scroll=new ScrollView(this);
        LinearLayout details=new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        for(TextView original:new TextView[]{price,bidAsk,status,source,timestamp}){
            TextView line=text(original==status?fullConnectionStatus:original.getText().toString(),13,original.getCurrentTextColor());
            line.setTextIsSelectable(true);
            details.addView(line,matchWrap());
        }
        if(timestampTicker!=null){
            TextView receivedDate=text(timestampTicker.dateLine(),13,0xFFFFD166);
            receivedDate.setTextIsSelectable(true);
            details.addView(receivedDate,matchWrap());
        }
        scroll.addView(details);
        new AlertDialog.Builder(this).setTitle("DETAIL QUOTE BIQUOTE")
            .setView(scroll).setPositiveButton("TUTUP",null).show();
    }

    private void openMarketChat(){
        if(isFinishing()||isDestroyed())return;
        showPage(0);
        if(chatPanel==null){
            chatPanel=new MarketChatPanel(this,this::submitMarketChat,this::closeMarketChat,()->lastChatTimeframe=null);
            if(chatSplit!=null){
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,37);
                lp.leftMargin=dp(2);
                chatSplit.addView(chatPanel,lp);
            }else{
                chatDialog=new android.app.Dialog(this,android.R.style.Theme_Material_NoActionBar);
                chatDialog.setContentView(chatPanel);
                chatDialog.setOnDismissListener(d->hideMarketChatKeyboard());
            }
        }
        if(chatSplit!=null){chatPanel.setVisibility(View.VISIBLE);chatPanel.requestFocus();}
        else if(!chatDialog.isShowing()){
            chatDialog.show();
            android.view.Window w=chatDialog.getWindow();
            if(w!=null){w.setLayout(-1,-1);w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}
        }
        android.util.Log.i("MarketChatAudit","MARKET_CHAT_OPEN split="+(chatSplit!=null));
    }
    private void hideMarketChatKeyboard(){
        if(chatPanel!=null){
            android.view.inputmethod.InputMethodManager imm=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
            if(imm!=null&&chatPanel.getWindowToken()!=null)imm.hideSoftInputFromWindow(chatPanel.getWindowToken(),0);
        }
    }
    private boolean marketChatOpen(){return chatPanel!=null&&(chatSplit!=null?chatPanel.getVisibility()==View.VISIBLE:chatDialog!=null&&chatDialog.isShowing());}
    private void closeMarketChat(){
        if(chatPanel==null)return;
        hideMarketChatKeyboard();
        if(chatSplit!=null)chatPanel.setVisibility(View.GONE);
        else if(chatDialog!=null&&chatDialog.isShowing())chatDialog.dismiss();
    }
    @Override public void onBackPressed(){if(marketChatOpen())closeMarketChat();else super.onBackPressed();}
    private static double chatNumber(Double value){return value==null?Double.NaN:value;}
    private void submitMarketChat(String question){
        final long started=android.os.SystemClock.elapsedRealtime(),now=System.currentTimeMillis();
        final com.xauusdpro99.data.prediction.MarketChatEngine.Question parsed=
                com.xauusdpro99.data.prediction.MarketChatEngine.parse(question,lastChatTimeframe==null?selectedTimeframe:lastChatTimeframe);
        if(parsed.understood&&parsed.unsupported==null&&parsed.frames.size()==1)lastChatTimeframe=parsed.frames.get(0);
        final QuoteObservation observation=quoteObservation;
        final BiquoteTick tick=observation==null?null:observation.tick;
        final boolean fresh=voiceMarketFresh(observation);
        final Long at=fresh?com.xauusdpro99.data.candle.M1MinuteForecast.quoteTimeForChart(observation.sourceAt,observation.receivedAt,now,tick.quoteAgeSeconds):null;
        final com.xauusdpro99.data.prediction.MarketChatEngine.Quote quote=new com.xauusdpro99.data.prediction.MarketChatEngine.Quote(
                now,at==null?0:at,observation==null?0:observation.receivedAt,
                tick==null?Double.NaN:chatNumber(tick.bid),tick==null?Double.NaN:chatNumber(tick.ask),tick==null?Double.NaN:chatNumber(tick.mid),
                tick==null?Double.NaN:chatNumber(tick.spread),tick==null?null:tick.source,fresh&&at!=null);
        final MarketAlertEngine.Input analysis=(backgroundMonitoring||MarketMonitoringService.isActive())?MarketMonitoringService.currentTrendAnalysis():latestAlertAnalysis;
        final java.util.EnumMap<CandleTimeframe,com.xauusdpro99.data.prediction.MarketChatEngine.Prediction> forecasts=new java.util.EnumMap<>(CandleTimeframe.class);
        // Freeze existing model outputs on the UI thread; never recalculate a model or write its ledger for a chat reply.
        if(quote.fresh(now))for(CandleTimeframe tf:parsed.frames){
            if(tf==CandleTimeframe.M1){
                com.xauusdpro99.data.candle.M1MinuteForecast.Reading r=chatMinuteReading;
                if(r!=null&&r.dataStatus==com.xauusdpro99.data.candle.M1MinuteForecast.DataStatus.EVALUATED&&r.evaluatedAtMs>0&&
                        now>=r.minuteOpenMs&&now<r.minuteOpenMs+tf.durationMs)
                    forecasts.put(tf,new com.xauusdpro99.data.prediction.MarketChatEngine.Prediction(r.direction,r.model,
                        com.xauusdpro99.data.prediction.VisualForecastAudit.label(r.lateEstimate?"M1_LATE":"M1_CLOSE",tf,r.model,r.direction,r.lateEstimate?null:r.probabilityEstimate,r.minuteOpenMs,r.evaluatedAtMs,r.minuteOpenMs+60_000L),
                        r.evidence,r.lateEstimate?"sisa menit":"M1",r.target,r.anchor,r.projectedStart,r.evaluatedAtMs,r.minuteOpenMs+tf.durationMs,r.reached));
            }else if(tf==CandleTimeframe.M5){
                java.util.List<M5HorizonForecast.Reading> rows=m5HorizonForecasts.current(now);
                if(!rows.isEmpty()){
                    java.util.Map<Integer,com.xauusdpro99.data.prediction.MarketChatEngine.Prediction> byHorizon=new java.util.LinkedHashMap<>();
                    for(M5HorizonForecast.Reading r:rows){
                        String evidence=r.pullback()+" • audit LIVE "+com.xauusdpro99.data.prediction.VisualForecastAudit.m5HorizonLabel(r);
                        byHorizon.put(r.bars*5,new com.xauusdpro99.data.prediction.MarketChatEngine.Prediction(r.direction(),M5HorizonForecast.VERSION,
                            com.xauusdpro99.data.prediction.VisualForecastAudit.m5DisplayProbability(r),evidence,"M5 "+(r.bars*5)+" menit",r.target,r.anchor,Double.NaN,
                            m5HorizonForecasts.issued(),r.end,r.touched()));
                    }
                    forecasts.put(tf,com.xauusdpro99.data.prediction.MarketChatEngine.Prediction.m5Horizons(byHorizon));
                }
            }else{
                ChartTimeframeForecast.Reading r=chatChartReadings.get(tf);
                if(r!=null&&r.generatedAt<=now&&r.expiresAt>now)
                    forecasts.put(tf,new com.xauusdpro99.data.prediction.MarketChatEngine.Prediction(r.displayDirection,r.model,
                        com.xauusdpro99.data.prediction.VisualForecastAudit.label("CHART_END",tf,r.model,r.direction.name(),null,r.generatedAt,r.generatedAt,r.expiresAt),
                        r.evidence,"chart",r.target,r.anchor,r.projectedStart,r.generatedAt,r.expiresAt,r.reached()));
                else {
                    com.xauusdpro99.data.prediction.MarketChatEngine.Prediction locked=CandleForecastAudit.chatPrediction(tf,now);
                    if(locked!=null)forecasts.put(tf,locked);
                }
            }
        }
        final com.xauusdpro99.data.prediction.D1HourlyForecastMonitor.Plan daily=com.xauusdpro99.data.prediction.D1HourlyForecastMonitor.latest();
        try{chatWorker.execute(()->{
            String result;
            try{
                final java.util.List<com.xauusdpro99.data.prediction.MarketChatEngine.Frame> reports=new ArrayList<>();
                if(parsed.understood&&parsed.unsupported==null&&quote.fresh(System.currentTimeMillis()))
                    for(CandleTimeframe tf:parsed.frames)reports.add(com.xauusdpro99.data.prediction.MarketChatSource.frame(analysis,tf,quote,forecasts.get(tf)));
                String hourly=parsed.hourly&&quote.fresh(System.currentTimeMillis())?com.xauusdpro99.data.prediction.MarketChatHourly.hourly(daily,now):null;
                result=com.xauusdpro99.data.prediction.MarketChatEngine.answer(parsed,quote,reports,hourly,System.currentTimeMillis());
                if(parsed.understood&&parsed.unsupported==null&&quote.fresh(System.currentTimeMillis()))
                    result+="\nKonteks risiko berita: "+com.xauusdpro99.data.prediction.MarketRegimeNewsReport.news(economicNewsEngine,now).label();
            }catch(RuntimeException failure){
                android.util.Log.w("MarketChatAudit","CHAT_ANALYSIS_FAILED",failure);
                result="Analisis chat belum tersedia. Coba kembali setelah snapshot tersinkronisasi.";
            }
            final String answer=result;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()||chatPanel==null)return;
                String actual=answer;
                if(parsed.understood&&parsed.unsupported==null&&quote.live&&(!voiceMarketFresh()||!quote.fresh(System.currentTimeMillis())))
                    actual="DATA LIVE BERUBAH / TIDAK SEGAR. Ulangi pertanyaan agar analisis memakai snapshot terbaru.";
                chatPanel.answer(actual);
                android.util.Log.i("MarketChatAudit","MARKET_CHAT_REPLY_MS="+(android.os.SystemClock.elapsedRealtime()-started)+" frames="+parsed.frames.size()+" snapshot_live="+quote.fresh(System.currentTimeMillis()));
            });
        });}catch(java.util.concurrent.RejectedExecutionException ex){chatPanel.answer("Analisis chat sedang ditutup.");}
    }
    private void renderZonePosition(){
        if(zoneCompact==null||zoneDetail==null)return;
        QuoteObservation quote=quoteObservation;
        BiquoteTick tick=quote==null?null:quote.tick;
        if(!voiceMarketFresh(quote)||tick==null||!Double.isFinite(tick.mid)||tick.mid<=0){
            zoneCompact.setTextColor(ZonePositionMath.footerColor(false,false,null));
            zoneCompact.setText("ZONA: TIDAK LIVE | DETAIL");
            setZoneDetail("POSISI HARGA LIVE — DATA TIDAK LIVE");return;
        }
        double mid=tick.mid;
        // Read a single completed analysis from the actual monitoring owner. Do not
        // pair historical chart geometry or a discarded Activity cache with LIVE quotes.
        boolean serviceOwner=backgroundMonitoring||MarketMonitoringService.isActive();
        MarketAlertEngine.Input trendSource=serviceOwner?MarketMonitoringService.currentTrendAnalysis():latestAlertAnalysis;
        long now=System.currentTimeMillis();
        java.util.List<SupplyDemandEngine.Zone> inside=new java.util.ArrayList<>();
        ZonePositionMath.Nearest<SupplyDemandEngine.Zone> nearest=new ZonePositionMath.Nearest<>();
        int covered=0;
        boolean selectedZoneValid=false;
        for(CandleTimeframe tf:CandleTimeframe.values()){
            if(!MarketAlertEngine.zoneInputFresh(trendSource,tf,now))continue;
            SupplyDemandEngine.Result result=trendSource.zones.get(tf);
            covered++;
            if(tf==selectedTimeframe)selectedZoneValid=true;
            for(SupplyDemandEngine.Zone z:result.activeZones()){
                if(!MarketAlertEngine.validZone(z,tf,now))continue;
                double distance=ZonePositionMath.distance(mid,z.lower,z.upper);
                if(!Double.isFinite(distance))continue;
                if(distance==0)inside.add(z);
                nearest.consider(z,z.type==SupplyDemandEngine.ZoneType.SUPPLY,distance);
            }
        }
        SupplyDemandEngine.Zone supply=nearest.supply,demand=nearest.demand;
        double sd=nearest.supplyDistance,dd=nearest.demandDistance;
        android.text.SpannableStringBuilder detail=new android.text.SpannableStringBuilder();
        zoneLine(detail,"POSISI HARGA LIVE: "+fmt(mid)+" | TF valid "+covered+"/12",0xFFFFD166);
        java.util.Set<String> supplyTf=new java.util.LinkedHashSet<>(), demandTf=new java.util.LinkedHashSet<>();
        StringBuilder compact=new StringBuilder("ZONA: ");
        for(SupplyDemandEngine.Zone z:inside){
            zoneLine(detail,"DI DALAM "+z.label+" ["+fmt(z.lower)+" – "+fmt(z.upper)+"] | "+z.status,z.type==SupplyDemandEngine.ZoneType.SUPPLY?0xFFFF6464:0xFF60A5FA);
            (z.type==SupplyDemandEngine.ZoneType.SUPPLY?supplyTf:demandTf).add(z.timeframe);
        }
        if(inside.isEmpty()){zoneLine(detail,covered==0?"DATA ZONA BELUM TERSEDIA":"Di luar zona aktif yang tersedia",0xFFEAF2FF);compact.append(covered==0?"DATA BELUM TERSEDIA":"DI LUAR ZONA");}
        if(supply!=null&&sd>0)zoneLine(detail,"SUPPLY TERDEKAT "+supply.label+" ["+fmt(supply.lower)+" – "+fmt(supply.upper)+"] | Jarak "+fmt(sd)+" USD",0xFFFF6464);
        if(demand!=null&&dd>0)zoneLine(detail,"DEMAND TERDEKAT "+demand.label+" ["+fmt(demand.lower)+" – "+fmt(demand.upper)+"] | Jarak "+fmt(dd)+" USD",0xFF60A5FA);
        if(!inside.isEmpty())zoneLine(detail,"AREA WASPADA: "+(inside.size()>1?"Zona bertumpang tindih. ":"")+"Tunggu konfirmasi rejection atau breakout.",0xFFFFD166);
        if(covered<12)zoneLine(detail,"Cakupan parsial; TF tidak LIVE atau belum cukup data dikecualikan.",0xFFB8C7D9);
        if(!inside.isEmpty())compact.append("S ").append(supplyTf.size()).append(" TF / D ").append(demandTf.size()).append(" TF");
        // Zone presence is not a direction signal. Color only from the selected timeframe\'s existing validated trend, never from the number of supply/demand zones.
        String direction=null;
        if(selectedZoneValid){
            if(com.xauusdpro99.data.candle.FastTimeframeTrend.supports(selectedTimeframe))
                direction=com.xauusdpro99.data.candle.FastTimeframeTrend.direction(trendSource.candles.get(selectedTimeframe),selectedTimeframe,now,mid);
            if(direction==null)direction=MonitoringTrendContext.label(trendSource,selectedTimeframe,now);
        }
        zoneCompact.setTextColor(ZonePositionMath.footerColor(true,selectedZoneValid,direction));
        zoneCompact.setText(compact+" | DETAIL");
        setZoneDetail(detail);
    }
    private void setZoneDetail(CharSequence value){
        zoneDetail.setText(value);
        if(zoneDialogDetail!=null)zoneDialogDetail.setText(value);
    }
    private void zoneLine(android.text.SpannableStringBuilder out,String line,int color){
        int start=out.length();out.append(line).append("\n");
        out.setSpan(new android.text.style.ForegroundColorSpan(color),start,out.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    @Override public void onStatus(BiquoteConnectionEngine.Status value, String detail) {
        boolean changed=connectionStatus!=value;
        connectionStatus = value;
        if(changed&&value!=BiquoteConnectionEngine.Status.LIVE)m1VoiceEpoch++;
        if(!backgroundMonitoring&&!MarketMonitoringService.isActive()&&(value==BiquoteConnectionEngine.Status.ERROR||value==BiquoteConnectionEngine.Status.DISCONNECTED||value==BiquoteConnectionEngine.Status.RECONNECTING))com.xauusdpro99.data.prediction.D1HourlyForecastMonitor.sessionDisconnected();
        if(changed&&value!=BiquoteConnectionEngine.Status.LIVE&&!backgroundMonitoring&&!MarketMonitoringService.isActive()){
            MarketAlertOutcomeAudit.invalidate("CONNECTION_NOT_LIVE");CandlePathAudit.invalidate();
        }
        if(changed){renderChartLivePrice();updateChartIndicatorLabel();}
        fullConnectionStatus=value.name()+" — "+detail;
        if(detail!=null&&detail.startsWith("Background Monitoring"))
            fullConnectionStatus+=" | "+MarketMonitoringService.currentConnectionDetail();
        boolean backgroundLive=value==BiquoteConnectionEngine.Status.LIVE
                &&detail!=null&&detail.startsWith("Background Monitoring");
        String shown=backgroundLive?"LIVE    Background Monitoring":value.name()+(detail==null||detail.isEmpty()?"":" "+detail);
        if(!shown.contentEquals(status.getText())||liveStatusPulsing!=backgroundLive){
            if(backgroundLive){
                android.text.SpannableString styled=new android.text.SpannableString(shown);
                styled.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),0,4,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                styled.setSpan(new LivePulseSpan(),0,4,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                status.setText(styled);
            }else status.setText(shown);
        }
        liveStatusPulsing=backgroundLive;
        status.setTextColor(value==BiquoteConnectionEngine.Status.LIVE?0xFF20C997:value==BiquoteConnectionEngine.Status.STALE?0xFFFF6677:0xFFFFC857);
    }

    // Read-only instrumentation evidence; never changes quote or candle state.
    boolean compactM1LiveEvidence(){
        CandleEngine.Snapshot snap=latestSnapshots.get(CandleTimeframe.M1);
        long age=System.currentTimeMillis()-latestQuoteReceivedAtMs;
        boolean ready=snap!=null && snap.sourceStatus==CandleEngine.SourceStatus.LIVE
            && snap.closed.size()>=2 && latestQuoteReceivedAtMs>0 && age>=0 && age<=15000L;
        android.util.Log.i("ChartUiTest", "COMPACT_M1_PROVENANCE monitoring="+backgroundMonitoring
            +" localEngine="+(candleEngine!=null)+" connection="+connectionStatus
            +" quoteAgeMs="+age+" snapshot="+(snap==null?"MISSING":snap.sourceStatus)
            +" source="+(snap==null?"NONE":snap.source)+" closed="+(snap==null?0:snap.closed.size())
            +" responseAt="+(snap==null?0:snap.lastResponseAtMs)
            +" lastOpen="+(snap==null?0:snap.lastCandleOpenTimeMs)+" ready="+ready);
        return ready;
    }

    private Runnable refreshJourneyFromQuote;
    private long lastJourneyQuoteRenderMs;
    @Override public void onTick(BiquoteTick tick, long receivedAt, Long sourceAt) {
        if(backgroundMonitoring && latestQuoteReceivedAtMs==receivedAt)return;
        dispatchEconomicAlerts(System.currentTimeMillis());
        latestTick = tick;
        latestQuoteReceivedAtMs = receivedAt;
        quoteObservation = new QuoteObservation(tick,receivedAt,sourceAt);
        long m1Now=System.currentTimeMillis();
        Long touchAt=voiceMarketFresh()?com.xauusdpro99.data.candle.M1MinuteForecast.quoteTimeForChart(sourceAt,receivedAt,m1Now,tick.quoteAgeSeconds):null;
        if(touchAt!=null){
            if(!backgroundMonitoring&&!MarketMonitoringService.isActive())CandleForecastAudit.observeQuote(touchAt,m1Now,tick.mid);
            boolean cardHit=cardForecasts.observeQuote(touchAt,m1Now,tick.mid);
            cardHit|=m5HorizonForecasts.observeQuote(touchAt,m1Now,tick.mid);
            boolean m1Hit=m1MinuteForecast.observeQuote(touchAt,m1Now,tick.mid);
            if(cardHit&&chartActivityResumed)renderTimeframeTrends();
            else if(m1ChartVisible()&&(m1Hit||m1LastEvaluatedMinute!=m1Now-Math.floorMod(m1Now,CandleTimeframe.M1.durationMs)))renderM1ForecastOnly();
        }else if(m1ChartVisible()&&m1LastEvaluatedMinute!=m1Now-Math.floorMod(m1Now,CandleTimeframe.M1.durationMs))renderM1ForecastOnly();
        if(!backgroundMonitoring&&!MarketMonitoringService.isActive())com.xauusdpro99.data.prediction.D1HourlyForecastMonitor.observeSession(tick,receivedAt,sourceAt,voiceMarketFresh());
        if(!backgroundMonitoring&&!MarketMonitoringService.isActive())CandlePathAudit.tick(tick,receivedAt,sourceAt,voiceMarketFresh(),
                NotificationSettings.pathVoiceEnabled(notificationPrefs)?
                status->runOnUiThread(()->speakCandlePathStatus(status)):null);
        if(!backgroundMonitoring&&!MarketMonitoringService.isActive()&&voiceMarketFresh()){
            com.xauusdpro99.data.prediction.D1HourlyForecastMonitor.offer(this,latestAlertAnalysis,economicNewsEngine,voiceEngine,()->chartActivityResumed&&!isFinishing()&&!isDestroyed()&&!backgroundMonitoring&&!MarketMonitoringService.isActive()&&voiceMarketFresh());
            MarketAlertOutcomeAudit.observe(tick,receivedAt,System.currentTimeMillis());
            if(candleEngine!=null)candleEngine.onLiveQuote(receivedAt);
            long zoneNow=System.currentTimeMillis();
            long zoneStart=android.os.SystemClock.elapsedRealtimeNanos();
            for(MarketAlertEngine.Alert a:marketAlertEngine.evaluateLiveZones(latestAlertAnalysis,tick.mid,zoneNow))deliverAlert(a,true,zoneStart);
        }
        price.setText(String.format(java.util.Locale.US, "%.2f", tick.mid));
        renderChartLivePrice();
        String bidPart="Bid: "+fmt(tick.bid), askPart="Ask: "+fmt(tick.ask);
        String spreadPart="Spread: "+fmt(tick.spread != null ? tick.spread
                : (tick.ask != null && tick.bid != null ? tick.ask - tick.bid : null));
        android.text.SpannableStringBuilder quoteColors=new android.text.SpannableStringBuilder();
        appendQuoteColor(quoteColors,bidPart,0xFF56EF72);
        quoteColors.append("    ");
        appendQuoteColor(quoteColors,askPart,0xFFFF7888);
        quoteColors.append("    ");
        appendQuoteColor(quoteColors,spreadPart,0xFFFFD740);
        bidAsk.setText(quoteColors);
        String sourceTime = sourceAt == null ? "tidak tersedia" : DateFormat.getDateTimeInstance().format(new Date(sourceAt));
        timestamp.setText("Diterima: " + DateFormat.getDateTimeInstance().format(new Date(receivedAt))
                + " | Sumber: " + sourceTime);
        source.setText("Sumber data: " + (tick.source == null ? "BiQuote (source tidak disertakan)" : tick.source));
        if(timestampTicker!=null&&receivedAt>0){
            java.time.LocalDate day=java.time.Instant.ofEpochMilli(receivedAt)
                    .atZone(java.time.ZoneId.of("Asia/Jakarta")).toLocalDate();
            if(!day.equals(lastTickerDate)){
                lastTickerDate=day;
                timestampTicker.setDateLine(JavaneseDate.formatTickerReceivedAt(receivedAt));
            }
        }
        // Reuse closed-candle analysis; only re-evaluate the quote-dependent journey.
        long elapsed = android.os.SystemClock.elapsedRealtime();
        if (refreshJourneyFromQuote != null && elapsed - lastJourneyQuoteRenderMs >= 250L) {
            lastJourneyQuoteRenderMs = elapsed;
            refreshJourneyFromQuote.run();
        }
    }

    @Override public void onUpdated(Map<CandleTimeframe, CandleEngine.Snapshot> snapshots) {
        runOnUiThread(() -> {
            latestSnapshots=snapshots;
            updateChartFromSnapshots();
            renderEconomicNews(snapshots);
            dispatchEconomicAlerts(System.currentTimeMillis());
            StringBuilder out = new StringBuilder("TIMEFRAME | CLOSED | RUNNING | LAST CANDLE UTC | STATUS | TYPE\n");
            for (CandleTimeframe tf : CandleTimeframe.values()) {
                CandleEngine.Snapshot s = snapshots.get(tf);
                String last = s.lastCandleOpenTimeMs == 0 ? "--"
                        : DateFormat.getDateTimeInstance().format(new Date(s.lastCandleOpenTimeMs));
                out.append(tf).append(" | ").append(s.closed.size()).append(" | ")
                        .append(s.running == null ? "NO" : "YES").append(" | ").append(last)
                        .append(" | ").append(s.sourceStatus).append(" | ").append(s.kind)
                        .append(" | gaps=").append(s.gapCount).append(" rejected=").append(s.rejectedCount).append("\n");
            }
            candleSummary.setText(out.toString());

            final long analysisPipelineStart=android.os.SystemClock.elapsedRealtimeNanos();
            CandleEngine.Snapshot daily = snapshots.get(CandleTimeframe.D1);
            IndicatorEngine indicatorEngine = uiIndicatorEngine;
            java.util.Map<CandleTimeframe, IndicatorEngine.Result> indicatorResults = new java.util.EnumMap<>(CandleTimeframe.class);
            final long analysisSnapshotAt=System.currentTimeMillis();
            final String analysisStamp="Snapshot candle: "+analysisSnapshotAt+" (epoch ms)\n";
            setIndicatorSummaryText(analysisStamp+buildIndicatorSummary(snapshots, indicatorResults,analysisSnapshotAt));

            MarketStructureEngine structureEngine = uiStructureEngine;
            SupplyDemandEngine supplyEngine = uiSupplyEngine;
            java.util.Map<CandleTimeframe, MarketStructureEngine.Result> structureResults = new java.util.EnumMap<>(CandleTimeframe.class);
            java.util.Map<CandleTimeframe, SupplyDemandEngine.Result> supplyResults = new java.util.EnumMap<>(CandleTimeframe.class);
            StringBuilder structures = new StringBuilder("MARKET STRUCTURE — CLOSED CANDLES ONLY\n");
            StringBuilder supplies = new StringBuilder("SUPPLY / DEMAND — NO FIBONACCI\n");
            java.util.Map<CandleTimeframe, java.util.List<CandlePatternEngine.PriceZone>> zonesByTf = new java.util.EnumMap<>(CandleTimeframe.class);
            for (CandleTimeframe tf : CandleTimeframe.values()) {
                CandleEngine.Snapshot snap = snapshots.get(tf);
                MarketStructureEngine.Result ms = structureEngine.analyze(snap, analysisSnapshotAt);
                structureResults.put(tf, ms);
                structures.append("\n").append(tf).append(" | trend=").append(ms.trend).append(" | ").append(ms.validity).append("\n");
                structures.append("Last swing high=").append(ms.lastSwingHigh == null ? "--" : ms.lastSwingHigh.label + " " + fmt(ms.lastSwingHigh.price) + " confirmed " + DateFormat.getDateTimeInstance().format(new Date(ms.lastSwingHigh.confirmedAtMs)))
                        .append(" | low=").append(ms.lastSwingLow == null ? "--" : ms.lastSwingLow.label + " " + fmt(ms.lastSwingLow.price) + " confirmed " + DateFormat.getDateTimeInstance().format(new Date(ms.lastSwingLow.confirmedAtMs))).append("\n");
                for (MarketStructureEngine.Event e : ms.events) structures.append(e.type).append(" level=").append(fmt(e.level)).append(" close=").append(fmt(e.close)).append(" at=").append(DateFormat.getDateTimeInstance().format(new Date(e.timestampMs))).append("\n");
                Candle latest = snap == null || snap.closed.isEmpty() ? null : snap.closed.get(snap.closed.size()-1);
                double current = latest == null ? 0d : latest.close;
                SupplyDemandEngine.Result sd = supplyEngine.analyze(snap, current, analysisSnapshotAt);
                supplyResults.put(tf, sd);
                java.util.List<CandlePatternEngine.PriceZone> patternZones = new java.util.ArrayList<>();
                supplies.append("\n").append(tf).append(" | ").append(sd.validity).append("\n");
                for (SupplyDemandEngine.Zone z : sd.zones) {
                    supplies.append(z.label).append(" [").append(fmt(z.lower)).append(" - ").append(fmt(z.upper)).append("] | status=").append(z.status)
                            .append(" | tests=").append(z.tests).append(" | distance=").append(fmt(z.distance))
                            .append(" | formed=").append(DateFormat.getDateTimeInstance().format(new Date(z.formedAtMs)))
                            .append(" | color=").append(z.color).append(" | invalidate: ").append(z.invalidationCondition).append("\n");
                    if (z.active()) patternZones.add(new CandlePatternEngine.PriceZone(
                            z.type == SupplyDemandEngine.ZoneType.DEMAND ? CandlePatternEngine.ZoneType.DEMAND : CandlePatternEngine.ZoneType.SUPPLY,
                            z.lower, z.upper, z.label + " " + z.status));
                }
                for (SupplyDemandEngine.Breakout e : sd.breakouts) supplies.append(e.type).append(" level=").append(fmt(e.level)).append(" close=").append(fmt(e.close)).append(" retest=").append(e.retest).append(" ").append(e.note).append("\n");
                zonesByTf.put(tf, patternZones);
            }
            java.util.Map<CandleTimeframe, java.util.List<CandlePatternEngine.Pattern>> patternResults = new java.util.EnumMap<>(CandleTimeframe.class);
            StringBuilder patterns = new StringBuilder("CANDLE PATTERNS — closed OHLC only\n");
            CandlePatternEngine patternEngine = uiPatternEngine;
            for (CandleTimeframe tf : CandleTimeframe.values()) {
                CandleEngine.Snapshot snap = snapshots.get(tf);
                CandleTimeframe higherTf = higherTimeframe(tf);
                IndicatorEngine.Result same = indicatorResults.get(tf);
                IndicatorEngine.Result higher = higherTf == null ? null
                        : indicatorResults.get(higherTf);
                CandlePatternEngine.Context context = new CandlePatternEngine.Context(same, higher, zonesByTf.get(tf));
                java.util.List<CandlePatternEngine.Pattern> detected = patternEngine.detect(snap, context, analysisSnapshotAt);
                patternResults.put(tf, detected);
                patterns.append("\n").append(tf).append(" | ");
                if (detected.isEmpty()) {
                    patterns.append("NO CONFIRMED PATTERN / DATA NOT LIVE\n");
                } else {
                    for (CandlePatternEngine.Pattern p : detected) {
                        patterns.append(p.name).append(" | ").append(p.direction)
                                .append(" | price=").append(fmt(p.formationPrice))
                                .append(" | time=").append(DateFormat.getDateTimeInstance().format(new Date(p.timestampMs)))
                                .append(" | location=").append(p.location)
                                .append(" | strength=").append(p.strength).append("/100")
                                .append(" | status=").append(p.status)
                                .append(" | invalidate: ").append(p.invalidationCondition).append("\n");
                    }
                }
            }
            patternSummary.setText(patterns.toString());
            structureSummary.setText(structures.toString());
             supplySummary.setText(supplies.toString());

            QuoteObservation signalObservation=quoteObservation;
            BiquoteTick tick=signalObservation==null?null:signalObservation.tick;
            final long signalQuoteAt=signalObservation==null?0:signalObservation.receivedAt;
            boolean quoteValid = tick != null && tick.isValidFor("XAUUSD")
                    && !Boolean.TRUE.equals(tick.stale)
                    && !"closed".equalsIgnoreCase(tick.marketState)
                    && (tick.quoteAgeSeconds == null || (Double.isFinite(tick.quoteAgeSeconds)&&tick.quoteAgeSeconds>=0&&tick.quoteAgeSeconds<=15));
            double bidValue = tick == null || tick.bid == null ? Double.NaN : tick.bid;
            double askValue = tick == null || tick.ask == null ? Double.NaN : tick.ask;
            double spreadValue = tick == null ? Double.NaN : (tick.spread != null ? tick.spread
                    : (tick.ask != null && tick.bid != null ? tick.ask - tick.bid : Double.NaN));
            SignalScoringEngine.Input scoringInput = new SignalScoringEngine.Input(
                    snapshots, indicatorResults, structureResults, supplyResults, patternResults,
                    connectionStatus == BiquoteConnectionEngine.Status.LIVE, quoteValid,
                    signalQuoteAt, System.currentTimeMillis(), bidValue, askValue,
                    spreadValue, SignalScoringEngine.DEFAULT_MAX_SPREAD);
            StringBuilder signals = new StringBuilder("SIGNAL QUALITY — SKOR BUKAN PROBABILITAS WINRATE\n");
            java.util.List<SignalScoringEngine.Result> scoredResults = signalEngine.evaluate(scoringInput);
            java.util.List<SignalFrequencyController.Decision> frequencyDecisions;
            try {
                frequencyDecisions = signalDecisionStore.processAtomically(scoredResults, System.currentTimeMillis());
                frequencyController.recordCommittedDecisions(frequencyDecisions);
            } catch (android.database.sqlite.SQLiteException failure) {
                android.util.Log.e("SignalDecisionStore", "Atomic decision transaction failed", failure);
                frequencyDecisions = java.util.Collections.emptyList();
                signals.append("\nSQLITE DECISION HISTORY: WRITE FAILED — CONTROLLER BLOCKED\n");
            }
            for (SignalFrequencyController.Decision decision : frequencyDecisions) {
                SignalScoringEngine.Result result = decision.result;
                signals.append("\n").append(result.direction).append(" | SCORE ")
                        .append(result.totalScore).append("/100 | ").append(result.quality)
                        .append(" | ENGINE ").append(result.status)
                        .append(" | FREQUENCY ").append(decision.published ? "ELIGIBLE (CONTROLLER)" : "BLOCKED")
                        .append(" — ").append(decision.reason).append("\n");
                signals.append("Pattern: ").append(result.patternName)
                        .append(" | Entry=").append(fmt(result.entry))
                        .append(" | SL=").append(fmt(result.stopLoss))
                        .append(" | Target=").append(fmt(result.target))
                        .append(" | Setup=").append(result.setupKey.isEmpty() ? "DATA UNAVAILABLE" : result.setupKey)
                        .append(" | Evaluated=").append(result.evaluatedAtMs <= 0 ? "--" : DateFormat.getDateTimeInstance().format(new Date(result.evaluatedAtMs)))
                        .append(" | RR=").append(fmt(result.riskReward))
                        .append(" | Spread=").append(fmt(result.spread)).append("\n");
                for (SignalScoringEngine.Component component : result.components)
                    signals.append(component.name).append(": ").append(component.points).append("/")
                            .append(component.weight).append(" — ").append(component.explanation).append("\n");
                for (SignalScoringEngine.Conflict conflict : result.conflicts)
                    signals.append("CONFLICT ").append(conflict.timeframe).append(" [").append(conflict.role)
                            .append("]: ").append(conflict.explanation).append("\n");
                for (String reason : result.acceptedReasons) signals.append("OK: ").append(reason).append("\n");
                for (String reason : result.rejectedReasons) signals.append("BLOCK: ").append(reason).append("\n");
            }
            signals.append("\n").append(frequencyController.report(System.currentTimeMillis()));
            signals.append("\nCatatan: 12 kandidat/hari adalah target evaluasi, bukan kuota. Batas skor 57 dan seluruh hard gate tetap wajib. Statistik performa belum tersedia tanpa hasil historis/outcome tervalidasi.");
            signalSummary.setText(analysisStamp+"Harga evaluasi sinyal: "+fmt(tick==null?Double.NaN:tick.mid)+" | waktu quote: "+signalQuoteAt+" (epoch ms)\n"+signals.toString());
            long alertEvalStart=android.os.SystemClock.elapsedRealtimeNanos();
            latestAlertAnalysis=new MarketAlertEngine.Input(snapshots, indicatorResults, structureResults, supplyResults, patternResults, scoredResults, System.currentTimeMillis());
            renderZonePosition();
            renderTimeframeTrends();
            java.util.List<MarketAlertEngine.Alert> alerts = marketAlertEngine.evaluate(latestAlertAnalysis);
            long alertConfirmedAt=android.os.SystemClock.elapsedRealtimeNanos();
            android.util.Log.i("AlertTiming","ALERT_ANALYSIS_PIPELINE_NS="+(alertConfirmedAt-analysisPipelineStart)+" owner=activity events="+alerts.size());
            android.util.Log.i("AlertTiming","ALERT_EVALUATION_NS="+(alertConfirmedAt-alertEvalStart)+" owner=activity events="+alerts.size());
            StringBuilder alertText = new StringBuilder("EMA20/EMA50 + MARKET ALERT — CLOSED CANDLES ONLY\n");
            if (alerts.isEmpty()) alertText.append("Belum ada peristiwa baru yang memenuhi syarat.\n");
            boolean freshForAudio=quoteValid&&connectionStatus==BiquoteConnectionEngine.Status.LIVE&&latestQuoteReceivedAtMs>0&&System.currentTimeMillis()-latestQuoteReceivedAtMs<=15000L;
            for(MarketAlertEngine.Alert a:alerts){
                alertText.append(a.type).append(" | TF=").append(a.timeframe).append(" | Harga=").append(fmt(a.price)).append(" | Waktu=").append(DateFormat.getDateTimeInstance().format(new Date(a.timestampMs))).append(" | ").append(a.status)
                    .append("\nAlasan: ").append(a.reason).append("\nInvalidasi: ").append(a.invalidation).append("\n\n");
                deliverAlert(a,freshForAudio,alertConfirmedAt);
            }
            alertText.append("Persilangan EMA dan pemantauan arah: M1–W1 | pola candle: M5–W1 | cooldown ").append(cooldownMinutes).append(" menit.");
            alertSummary.setText(alertText.toString());
            if(!backgroundMonitoring&&!MarketMonitoringService.isActive()){
                CandleForecastAudit.observeWithPathVoice(latestAlertAnalysis,voiceMarketFresh(),System.currentTimeMillis(),(f,path)->runOnUiThread(()->speakCandleForecast(f,path)));
                MarketReplayStore.observe(this,snapshots,System.currentTimeMillis());
                com.xauusdpro99.data.prediction.ProspectiveFullFrameAudit.offer(latestAlertAnalysis,voiceMarketFresh(),
                    ()->chartActivityResumed&&!isFinishing()&&!isDestroyed()&&!backgroundMonitoring&&!MarketMonitoringService.isActive()&&voiceMarketFresh());
            }

            StringBuilder riskText = new StringBuilder("ENTRY / STOP LOSS / TAKE PROFIT — LEVEL TEKNIS AKTUAL\n");
            for (SignalScoringEngine.Result scored : scoredResults) {
                EntryRiskEngine.Result plan = entryRiskEngine.calculate(new EntryRiskEngine.Input(scored,
                        snapshots, indicatorResults, structureResults, supplyResults, patternResults,
                        bidValue, askValue, spreadValue, tick == null ? Double.NaN : tick.mid,
                        signalQuoteAt, System.currentTimeMillis(),
                        connectionStatus == BiquoteConnectionEngine.Status.LIVE, quoteValid));
                riskText.append("\n").append(scored.direction).append(" | SCORE ").append(scored.totalScore)
                        .append(" | ").append(plan.summary).append("\nEntry=").append(fmt(plan.entry))
                        .append(" SL=").append(fmt(plan.sl)).append(" Risk=").append(fmt(plan.risk))
                        .append(" ATR=").append(fmt(plan.atr)).append(" RR=").append(fmt(plan.rr)).append("\n");
                for (EntryRiskEngine.Target t : plan.targets)
                    riskText.append(t.label).append("=").append(fmt(t.price)).append(" | ").append(t.timeframe)
                            .append(" | ").append(t.source).append(" | RR=").append(fmt(t.rr)).append("\n");
                for (String reason : plan.accepted) riskText.append("OK: ").append(reason).append("\n");
                for (String reason : plan.rejected) riskText.append("BLOCK: ").append(reason).append("\n");
            }
            entryRiskSummary.setText(analysisStamp+"Waktu quote evaluasi: "+signalQuoteAt+" (epoch ms)\n"+riskText.toString());

            refreshJourneyFromQuote = () -> {
            QuoteObservation journeyObservation=quoteObservation;
            BiquoteTick journeyTick=journeyObservation==null?null:journeyObservation.tick;
            final long journeyQuoteAt=journeyObservation==null?0:journeyObservation.receivedAt;
            boolean journeyQuoteValid = journeyTick != null && journeyTick.isValidFor("XAUUSD")
                    && !Boolean.TRUE.equals(journeyTick.stale)
                    && !"closed".equalsIgnoreCase(journeyTick.marketState)
                    && (journeyTick.quoteAgeSeconds == null || (Double.isFinite(journeyTick.quoteAgeSeconds)&&journeyTick.quoteAgeSeconds>=0&&journeyTick.quoteAgeSeconds<=15));
            double journeyBidValue = journeyTick == null || journeyTick.bid == null ? Double.NaN : journeyTick.bid;
            double journeyAskValue = journeyTick == null || journeyTick.ask == null ? Double.NaN : journeyTick.ask;
            double journeySpreadValue = journeyTick == null ? Double.NaN : (journeyTick.spread != null ? journeyTick.spread
                    : (journeyTick.ask != null && journeyTick.bid != null ? journeyTick.ask - journeyTick.bid : Double.NaN));
            MarketJourneyEngine.Result journey = marketJourneyEngine.analyze(new MarketJourneyEngine.Input(
                    journeyTick == null ? Double.NaN : journeyTick.mid, journeyBidValue, journeyAskValue, journeySpreadValue,
                    connectionStatus == BiquoteConnectionEngine.Status.LIVE, journeyQuoteValid,
                    journeyQuoteAt, System.currentTimeMillis(), snapshots,
                    indicatorResults, structureResults, supplyResults, patternResults));
            StringBuilder journeyText = new StringBuilder(analysisStamp).append("Waktu quote Journey: ").append(journeyQuoteAt).append(" (epoch ms)\n").append("MARKET JOURNEY — ")
                    .append(journey.dataValid ? "DATA AKTUAL" : "DATA TIDAK VALID / BUKAN LIVE")
                    .append("\n");
            journeyText.append("Harga analisis (snapshot)=").append(fmt(journey.currentPrice)).append(" | Arah=").append(journey.mainDirection)
                    .append(" | State=").append(journey.state).append(" | Area=").append(journey.safety)
                    .append("\nPosisi=").append(journey.position).append("\nDemand=").append(journey.nearestDemand)
                    .append("\nSupply=").append(journey.nearestSupply).append("\nTujuan=").append(journey.nextDestination)
                    .append("\nArea Aman=").append(journey.safeArea).append("\nArea Waspada=").append(journey.cautionArea)
                    .append("\nSkenario bullish:\n");
            for (String s : journey.bullishScenario) journeyText.append("• ").append(s).append("\n");
            journeyText.append("Pembatalan bullish: ").append(journey.cancelBullish).append("\nSkenario bearish:\n");
            for (String s : journey.bearishScenario) journeyText.append("• ").append(s).append("\n");
            journeyText.append("Pembatalan bearish: ").append(journey.cancelBearish).append("\nPotensi reversal:\n");
            for (String s : journey.reversalNotes) journeyText.append("• ").append(s).append("\n");
            for (MarketJourneyEngine.Level l : journey.nearbyLevels)
                journeyText.append(l.type).append(" ").append(l.timeframe).append(" ").append(l.label)
                        .append(" [").append(fmt(l.lower)).append("–").append(fmt(l.upper))
                        .append("] distance=").append(fmt(l.distance)).append("\n");
            if (!journey.dataValid) journeyText.append("DATA INVALID — sinyal dan target trading LIVE ditahan.\n").append(historicalJourneyContext(snapshots));
            marketJourneySummary.setText(journeyText.toString());
            };
            refreshJourneyFromQuote.run();
        });
    }

    @Override public void onLog(String message) {
        runOnUiThread(() -> log.append("\n" + DateFormat.getTimeInstance().format(new Date()) + " " + message));
    }

    private CandleTimeframe higherTimeframe(CandleTimeframe tf) {
        switch (tf) {
            case M1: case M2: case M3: case M5: case M15: return CandleTimeframe.H1;
            case M30: case H1: return CandleTimeframe.H4;
            case H4: case H8: case H12: return CandleTimeframe.D1;
            case D1: case W1: return null;
            default: return null;
        }
    }

    private String indicatorValue(Double value) {
        return value == null || Double.isNaN(value) || Double.isInfinite(value)
                ? "DATA BELUM CUKUP" : fmt(value);
    }
    private String indicatorValidityId(IndicatorEngine.Validity validity) {
        switch (validity) {
            case LIVE: return "LIVE — lengkap";
            case STALE: return "HISTORIS — bukan sinyal LIVE";
            case NOT_ENOUGH_DATA: return "DATA BELUM LENGKAP";
            default: return "SUMBER TIDAK TERSEDIA";
        }
    }
    private String indicatorDirectionId(String value) {
        switch (value) {
            case "BULLISH": return "BULLISH";
            case "BEARISH": return "BEARISH";
            case "NEUTRAL": return "NETRAL";
            case "STRONG": return "KUAT";
            case "MODERATE": return "SEDANG";
            case "WEAK": return "LEMAH";
            case "LOW": return "RENDAH";
            case "NORMAL": return "NORMAL";
            case "HIGH": return "TINGGI";
            default: return "DATA BELUM CUKUP";
        }
    }
    private String fmt(Double value) { return value == null || Double.isNaN(value) || Double.isInfinite(value) ? "NOT ENOUGH DATA" : String.format(java.util.Locale.US, "%.2f", value); }


    private void addMonitoringControls(LinearLayout root){
        root.addView(text("BACKGROUND MONITORING SERVICE",16,0xFFFFFFFF),matchWrap());
        monitoringStatus=text("Memeriksa status service…",13,0xFFFFD54F);
        root.addView(monitoringStatus,matchWrap());
        monitoringButton=new Button(this);
        monitoringButton.setText("BACKGROUND MONITORING: "+(backgroundMonitoring?"AKTIF":"NONAKTIF"));
        monitoringButton.setEnabled(false);
        monitoringButton.setClickable(false);
        monitoringButton.setLongClickable(false);
        root.addView(monitoringButton,matchWrap());
        Button battery=new Button(this);battery.setText("PENGATURAN OPTIMASI BATERAI");
        battery.setOnClickListener(v->openBatterySettings());root.addView(battery,matchWrap());
        Button logButton=new Button(this);logButton.setText("STATUS & LOG RECONNECT BACKGROUND");
        logButton.setOnClickListener(v->showMonitoringLog());root.addView(logButton,matchWrap());
        root.addView(text("Catatan: Force Stop menghentikan service. Setelah restart perangkat, monitoring yang aktif akan mencoba pulih otomatis sesuai kebijakan Android; jika gagal, buka aplikasi. Monitoring aktif otomatis.",11,0xFFFFCC80),matchWrap());
    }
    private void openBatterySettings(){
        PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);
        boolean exempt=Build.VERSION.SDK_INT<23||pm!=null&&pm.isIgnoringBatteryOptimizations(getPackageName());
        new AlertDialog.Builder(this).setTitle("Optimasi baterai Android")
            .setMessage(exempt?"Aplikasi saat ini dikecualikan dari optimasi baterai. Sistem tetap dapat menghentikan proses karena kebijakan lain."
                :"Aplikasi mungkin dibatasi Doze/optimasi baterai. Anda dapat mengatur pengecualian secara manual; ini bukan jaminan service selalu hidup.")
            .setPositiveButton("BUKA PENGATURAN",(d,w)->{
                try{startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}
                catch(Exception e){startActivity(new Intent(Settings.ACTION_SETTINGS));}
            }).setNegativeButton("TUTUP",null).show();
    }
    private void showMonitoringLog(){
        SharedPreferences p=getSharedPreferences("monitoring_runtime",MODE_PRIVATE);
        String message=com.xauusdpro99.monitoring.MonitoringStatusFormatter.format(p.getAll());
        new AlertDialog.Builder(this).setTitle("Background Monitoring Status").setMessage(message)
            .setPositiveButton("TUTUP",null).show();
    }

    private void loadNotificationSettings(){
        notificationsEnabled=notificationPrefs.getBoolean("notifications_enabled",true);voiceEnabled=notificationPrefs.getBoolean("voice_enabled",true);
        cooldownMinutes=notificationPrefs.getInt("cooldown_minutes",5);
        Set<String> saved=notificationPrefs.getStringSet("alert_types",null);if(saved==null)for(MarketAlertEngine.Type t:MarketAlertEngine.Type.values())enabledAlertTypes.add(t.name());else enabledAlertTypes.addAll(saved);if(!notificationPrefs.getBoolean("trend_alert_defaults_v1",false)){for(MarketAlertEngine.Type t:MarketAlertEngine.Type.values())if(t.name().startsWith("TREND_"))enabledAlertTypes.add(t.name());notificationPrefs.edit().putBoolean("trend_alert_defaults_v1",true).putStringSet("alert_types",new HashSet<>(enabledAlertTypes)).apply();}
        marketAlertEngine.setCooldownMinutes(cooldownMinutes);
    }
    private void saveNotificationSettings(){
        notificationPrefs.edit().putBoolean("notifications_enabled",notificationsEnabled).putBoolean("voice_enabled",voiceEnabled)
            .putInt("cooldown_minutes",cooldownMinutes).putStringSet("alert_types",new HashSet<>(enabledAlertTypes)).apply();
        marketAlertEngine.setCooldownMinutes(cooldownMinutes);
    }
    private void addSessionPreferences(LinearLayout root){
        Button sessions=new Button(this);
        sessions.setText("PENGATURAN SESI & AKTIVITAS BESAR");
        sessions.setOnClickListener(v->{
            String[] labels={"Sydney","Tokyo","London","New York","Overlap sesi","Indikasi aktivitas besar M5"};
            String[] keys={"session_sydney","session_tokyo","session_london","session_new_york","session_overlap","institutional_alerts_enabled"};
            boolean[] selected=new boolean[keys.length];
            for(int i=0;i<keys.length;i++)selected[i]=notificationPrefs.getBoolean(keys[i],false);
            new AlertDialog.Builder(this).setTitle("Pilih notifikasi sesi")
                .setMultiChoiceItems(labels,selected,(d,i,on)->selected[i]=on)
                .setPositiveButton("SIMPAN",(d,w)->{
                    SharedPreferences.Editor editor=notificationPrefs.edit();
                    for(int i=0;i<keys.length;i++)editor.putBoolean(keys[i],selected[i]);
                    editor.apply();
                    Toast.makeText(this,"Pilihan tersimpan. Jadwal sesi menunggu validasi hari libur.",Toast.LENGTH_LONG).show();
                }).setNegativeButton("BATAL",null).show();
        });
        root.addView(sessions,matchWrap());
    }
    private void addNotificationControls(LinearLayout root){
        Button history=new Button(this);history.setText("RIWAYAT NOTIFIKASI");history.setOnClickListener(v->showNotificationHistory());root.addView(history,matchWrap());
        addSessionPreferences(root);
        root.addView(text("VOICE ENGINE & NOTIFICATION CENTER",16,0xFFFFFFFF),matchWrap());voiceStatus=text("VOICE: menyiapkan TextToSpeech…",12,0xFFFFD54F);root.addView(voiceStatus,matchWrap());
        Button test=new Button(this);test.setText("TEST VOICE (BELL → SUARA)");test.setOnClickListener(v->{if(voiceEngine!=null)voiceEngine.testVoice();});root.addView(test,matchWrap());
        Button voices=new Button(this);voices.setText("PILIH SUARA");voices.setOnClickListener(v->showVoiceChoices());root.addView(voices,matchWrap());
        Button notif=new Button(this);notif.setText("NOTIFIKASI: "+(notificationsEnabled?"AKTIF":"NONAKTIF"));notif.setOnClickListener(v->{notificationsEnabled=!notificationsEnabled;saveNotificationSettings();notif.setText("NOTIFIKASI: "+(notificationsEnabled?"AKTIF":"NONAKTIF"));if(notificationsEnabled)requestNotificationPermission();});root.addView(notif,matchWrap());
        addCategoryNotificationSwitch(root,"NOTIF PEMANTAUAN HARGA","PRICE_MONITOR_NOTIFICATIONS_SWITCH",NotificationSettings.PRICE_MONITOR_NOTIFICATIONS);
        addCategoryNotificationSwitch(root,"NOTIF PREDIKSI","PREDICTION_NOTIFICATIONS_SWITCH",NotificationSettings.PREDICTION_NOTIFICATIONS);
        Button pricePopup=new Button(this);
        pricePopup.setContentDescription("PRICE_MONITOR_POPUP_SWITCH");
        Runnable renderPricePopup=()->pricePopup.setText("POP-UP PANTAU HARGA: "+
                (NotificationSettings.priceMonitorPopupEnabled(notificationPrefs)?"ON":"OFF"));
        renderPricePopup.run();
        pricePopup.setOnClickListener(v->{
            boolean enabled=!NotificationSettings.priceMonitorPopupEnabled(notificationPrefs);
            notificationPrefs.edit().putBoolean(NotificationSettings.PRICE_MONITOR_POPUP,enabled).apply();
            if(enabled&&notificationsEnabled)requestNotificationPermission();
            renderPricePopup.run();
        });
        root.addView(pricePopup,matchWrap());
        Button sound=new Button(this);sound.setText("SUARA: "+(voiceEnabled?"AKTIF":"NONAKTIF"));sound.setOnClickListener(v->{voiceEnabled=!voiceEnabled;saveNotificationSettings();updateCandlePathVoiceSwitch();sound.setText("SUARA: "+(voiceEnabled?"AKTIF":"NONAKTIF"));});root.addView(sound,matchWrap());
        Button types=new Button(this);types.setText("PILIH JENIS ALERT");types.setOnClickListener(v->showAlertTypes());root.addView(types,matchWrap());
        Button cooldown=new Button(this);cooldown.setText("COOLDOWN: "+cooldownMinutes+" MENIT");cooldown.setOnClickListener(v->showCooldownDialog(cooldown));root.addView(cooldown,matchWrap());
        Button voiceHistory=new Button(this);voiceHistory.setText("RIWAYAT SUARA");voiceHistory.setOnClickListener(v->showVoiceHistory());root.addView(voiceHistory,matchWrap());
    }
    private void addCategoryNotificationSwitch(LinearLayout root,String label,String description,String key){
        Button control=new Button(this);control.setContentDescription(description);
        Runnable render=()->control.setText(label+": "+(notificationPrefs.getBoolean(key,true)?"ON":"OFF"));
        render.run();
        control.setOnClickListener(v->{
            boolean enabled=!notificationPrefs.getBoolean(key,true);
            notificationPrefs.edit().putBoolean(key,enabled).apply();
            render.run();
            android.util.Log.i("NotificationCategoryUi","CATEGORY_CHANGED "+description+" enabled="+notificationPrefs.getBoolean(key,true));
        });
        root.addView(control,matchWrap());
    }
    private void updateZonePresenceVoiceSwitch(){
        if(zonePresenceVoiceSwitch!=null)zonePresenceVoiceSwitch.setText("SUARA POSISI ZONA: "+(NotificationSettings.zonePresenceVoiceEnabled(notificationPrefs)?"ON":"OFF"));
    }
    private void updateM1VoiceSwitch(){
        if(m1VoiceSwitch!=null)m1VoiceSwitch.setText("SUARA PREDIKSI M1: "+(NotificationSettings.m1VoicePreferenceEnabled(notificationPrefs)?"ON":"OFF"));
    }
    private void updateCandlePathVoiceSwitch(){
        if(candlePathVoiceSwitch!=null)candlePathVoiceSwitch.setText("SUARA PREDIKSI CANDLE DUA ARAH: "+
                (NotificationSettings.pathVoicePreferenceEnabled(notificationPrefs)?"ON":"OFF"));
    }
    private void requestNotificationPermission(){if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},1101);}
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){super.onRequestPermissionsResult(code,permissions,results);if(code==1101){boolean ok=results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED;Toast.makeText(this,ok?"Izin notifikasi diberikan":"Izin ditolak; riwayat tetap tersimpan di aplikasi",Toast.LENGTH_LONG).show();}}
    private void showVoiceChoices(){
        if(isFinishing()||isDestroyed())return;
        if(voiceChoicesDialog!=null&&voiceChoicesDialog.isShowing())return;
        List<String> x=voiceEngine==null?new ArrayList<>():voiceEngine.getVoiceNames();
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle("Pilih suara perangkat").setNegativeButton("TUTUP",null);
        if(x.isEmpty())builder.setMessage("Daftar suara TTS belum tersedia");
        else builder.setSingleChoiceItems(x.toArray(new String[0]),-1,(dialog,position)->{
            android.util.Log.i("VoiceSelectionUi","VOICE_ROW_CLICK position="+position+" label="+x.get(position));
            boolean saved=voiceEngine!=null&&voiceEngine.selectVoice(position);
            android.util.Log.i("VoiceSelectionUi","VOICE_ROW_RESULT saved="+saved);
            if(saved)dialog.dismiss();
            else Toast.makeText(this,"Suara belum berhasil diterapkan. Silakan pilih kembali.",Toast.LENGTH_LONG).show();
        });
        AlertDialog dialog=builder.create();
        voiceChoicesDialog=dialog;
        dialog.setOnDismissListener(d->{if(voiceChoicesDialog==dialog)voiceChoicesDialog=null;});
        dialog.show();
    }
    private void showAlertTypes(){MarketAlertEngine.Type[] a=MarketAlertEngine.Type.values();String[] names=new String[a.length];boolean[] checked=new boolean[a.length];for(int i=0;i<a.length;i++){names[i]=a[i].name();checked[i]=enabledAlertTypes.contains(names[i]);}
        LinearLayout choices=new LinearLayout(this);choices.setOrientation(LinearLayout.VERTICAL);
        for(int i=0;i<names.length;i++){final int index=i;android.widget.CheckBox box=new android.widget.CheckBox(this);box.setText(names[i]);box.setChecked(checked[i]);box.setMinHeight((int)(48*getResources().getDisplayMetrics().density));box.setOnCheckedChangeListener((button,on)->{checked[index]=on;android.util.Log.i("SettingsUiAudit","ALERT_OPTION_CHANGED "+names[index]+"="+on);});choices.addView(box,new LinearLayout.LayoutParams(-1,-2));}
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);scroll.addView(choices);
        new AlertDialog.Builder(this).setTitle("Jenis alert aktif").setView(scroll).setPositiveButton("SIMPAN",(d,w)->{enabledAlertTypes.clear();for(int i=0;i<names.length;i++)if(checked[i])enabledAlertTypes.add(names[i]);saveNotificationSettings();}).setNegativeButton("BATAL",null).show();}
    private void showCooldownDialog(Button b){EditText input=new EditText(this);input.setInputType(2);input.setText(Integer.toString(cooldownMinutes));new AlertDialog.Builder(this).setTitle("Cooldown (menit, 0–1440)").setView(input).setPositiveButton("SIMPAN",(d,w)->{try{cooldownMinutes=Math.max(0,Math.min(1440,Integer.parseInt(input.getText().toString())));saveNotificationSettings();b.setText("COOLDOWN: "+cooldownMinutes+" MENIT");}catch(NumberFormatException e){Toast.makeText(this,"Cooldown tidak valid",Toast.LENGTH_SHORT).show();}}).setNegativeButton("BATAL",null).show();}
    private void showVoiceHistory(){
        String history=getSharedPreferences("voice_history",MODE_PRIVATE).getString("entries","");
        if(history.trim().isEmpty())history="Belum ada pesan suara yang berhasil dikirim ke mesin TTS.";
        new AlertDialog.Builder(this).setTitle("Riwayat Suara (50 terakhir)").setMessage(history).setPositiveButton("TUTUP",null).show();
    }

    private String dailyVoiceLabel(){return "SUARA PREDIKSI D1: "+(NotificationSettings.d1HourlyVoicePreference(notificationPrefs)?"ON":"OFF");}
    private void showD1HourlyForecast(){
        com.xauusdpro99.data.prediction.D1HourlyForecastMonitor.Plan plan=com.xauusdpro99.data.prediction.D1HourlyForecastMonitor.latest();
        android.text.SpannableStringBuilder body=new android.text.SpannableStringBuilder();
        long now=System.currentTimeMillis();
        if(plan==null)body.append("Menunggu pembukaan market LIVE dan data H1/D1 tervalidasi. Tidak ada harga atau probabilitas buatan.");
        else{
            body.append(plan.context).append("\n\n");
            ChartTimeframeForecast.Reading daily=cardForecasts.current(CandleTimeframe.D1,now);
            if(daily!=null&&Double.isFinite(daily.target))body.append("Prediksi D1 keseluruhan: ").append(daily.direction.name()).append(" ").append(formatCardPrice(daily.target)).append(" • ").append(com.xauusdpro99.data.prediction.ForecastTargetTouch.status(daily.reached())).append(" • ").append(com.xauusdpro99.data.prediction.VisualForecastAudit.label("CHART_END",CandleTimeframe.D1,daily.model,daily.direction.name(),null,daily.generatedAt,daily.generatedAt,daily.expiresAt)).append("\n\n");
            String activeHour=plan.activeLine(now);if(activeHour!=null)body.append("Jam aktif: ").append(activeHour).append("\n\n");
            boolean fresh=plan.fresh(now)&&voiceMarketFresh();
            if(!fresh)body.append("STALE • Prediksi tidak dapat dianggap aktif.\n\n");
            for(int j=0;j<plan.rows.size();j++){
                com.xauusdpro99.data.prediction.D1HourlyForecastEngine.Row r=plan.rows.get(j);
                int begin=body.length();
                body.append(r.start<=now?r.window()+" WIB • "+(plan.prior.get(j).isEmpty()?r.status+"; tidak ada prediksi sebelum slot dimulai.":plan.prior.get(j)):plan.line(r));
                if(r.valid()&&r.start>now){
                    body.append(" • BELUM TERSENTUH (jam belum dimulai)");
                    body.append("\nRentang estimasi close P10–P90: ").append(formatCardPrice(r.lower)).append(" – ").append(formatCardPrice(r.upper))
                            .append(" | Dukungan analog ").append(Long.toString(Math.round(r.analogSupport*100))).append("% (n=").append(Integer.toString(r.analogs)).append(")")
                            .append("\n").append(r.status).append("\n").append(r.explanation());
                }
                body.append("\n\n");
                body.setSpan(new android.text.style.ForegroundColorSpan(com.xauusdpro99.data.prediction.D1HourlyForecastEngine.color(r.start)),begin,body.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            body.append(plan.audit).append("\nVolatilitas estimasi berdasarkan median rentang H1 relatif terhadap ATR: rendah <0,75; sedang 0,75–1,25; tinggi >1,25. Uji arah historis bukan jaminan probabilitas per transaksi.");
        }
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Prediksi D1 per jam • WIB").setMessage(body)
                .setNeutralButton(dailyVoiceLabel(),null).setPositiveButton("TUTUP",null).create();
        dialog.show();
        android.util.Log.i("D1HourlyForecast","D1_NATIVE_DETAIL_SHOWN");
        Button voice=dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        voice.setContentDescription("D1_HOURLY_VOICE_SWITCH");
        voice.setOnClickListener(v->{notificationPrefs.edit().putBoolean(NotificationSettings.D1_HOURLY_VOICE,!NotificationSettings.d1HourlyVoicePreference(notificationPrefs)).apply();voice.setText(dailyVoiceLabel());});
    }
    private void showNotificationHistory(){renderNotificationHistory(notificationCenter.recent(50));}
    private String historyLabel(NotificationCenter.Item item,boolean read){
        return (read?"DIBACA":"BARU")+" | "+DateFormat.getDateTimeInstance().format(new Date(item.timestampMs))+"\n"+item.title+" — "+item.message;
    }
    void renderNotificationHistory(List<NotificationCenter.Item>x){
        if(x.isEmpty()){
            new AlertDialog.Builder(this).setMessage("Belum ada riwayat notifikasi.").setPositiveButton("OK",null).show();
            return;
        }
        // Keep this snapshot stable while new market alerts are written in the background.
        List<NotificationCenter.Item> rows=new ArrayList<>(x);
        List<String> labels=new ArrayList<>();
        for(NotificationCenter.Item item:rows)labels.add(historyLabel(item,item.read));
        android.widget.ArrayAdapter<String> adapter=new android.widget.ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,labels){
            @Override public android.view.View getView(int pos,android.view.View convert,android.view.ViewGroup parent){
                android.widget.TextView tv=(android.widget.TextView)super.getView(pos,null,parent);
                NotificationCenter.Item item=rows.get(pos);
                if(item.title.startsWith("Prediksi D1")||item.title.startsWith("Pembaruan D1")){
                    tv.setBackgroundColor(0xff101a2a);
                    tv.setTextColor(com.xauusdpro99.data.prediction.D1HourlyForecastEngine.color(item.timestampMs));
                }
                return tv;
            }
        };
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Pilih item untuk tandai dibaca")
                .setAdapter(adapter,null)
                .setNeutralButton("TANDAI SEMUA DIBACA",(d,w)->{notificationCenter.markAllRead();Toast.makeText(this,"Riwayat ditandai dibaca",Toast.LENGTH_SHORT).show();})
                .setPositiveButton("TUTUP",null).create();
        dialog.show();
        dialog.getListView().setOnItemClickListener((parent,view,position,id)->{
            NotificationCenter.Item item=rows.get(position);
            if(notificationCenter.markRead(item.id)){
                labels.set(position,historyLabel(item,true));
                adapter.notifyDataSetChanged();
                android.util.Log.i("NotificationCenter","HISTORY_READ_CONFIRMED id="+item.id);
                if(dialog.isShowing())openReplay(item,false,dialog);
            }else{
                Toast.makeText(this,"Riwayat tidak ditemukan",Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showReplayHistory(){
        List<NotificationCenter.Item> items=notificationCenter.recent(200);
        if(items.isEmpty()){new AlertDialog.Builder(this).setTitle("Market Replay").setMessage("Belum ada riwayat notifikasi.").setPositiveButton("OK",null).show();return;}
        List<String> labels=new ArrayList<>();for(NotificationCenter.Item item:items)labels.add(historyLabel(item,item.read));
        new AlertDialog.Builder(this).setTitle("Market Replay — pilih riwayat")
            .setItems(labels.toArray(new String[0]),(d,i)->openReplay(items.get(i),true,null)).setPositiveButton("TUTUP",null).show();
    }
    private void openReplay(NotificationCenter.Item item,boolean explainMissing,AlertDialog parent){
        MarketReplayStore.read(this,item.id,r->runOnUiThread(()->{
            if(isFinishing()||isDestroyed()||(parent!=null&&!parent.isShowing()))return;
            if(r==null){
                if(explainMissing)new AlertDialog.Builder(this).setTitle("Market Replay").setMessage("Snapshot belum tersimpan untuk notifikasi ini (misalnya riwayat lama, berita, atau batas retensi 200). Data tidak direka ulang.").setPositiveButton("OK",null).show();
                return;
            }
            renderReplay(item,r);
        }));
    }
    void renderReplay(NotificationCenter.Item item,MarketReplay replay){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(12),dp(8),dp(12),dp(8));panel.setBackgroundColor(0xFF0B1220);
        java.text.SimpleDateFormat time=new java.text.SimpleDateFormat("dd MMM yyyy HH:mm:ss 'WIB'",new java.util.Locale("id","ID"));time.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Jakarta"));
        String details=item.title+"\n"+item.message+"\nWaktu peristiwa: "+time.format(new Date(replay.eventAt))+"\nPencatatan: "+time.format(new Date(replay.recordedAt))+"\nHarga konfirmasi: "+fmt(replay.price)+" | "+replay.frame+"\nGaris emas: harga konfirmasi / batas sebelum-sesudah.";
        panel.addView(text(details,13,0xFFEAF2FF),matchWrap());
        LiveCandleChartView replayChart=new LiveCandleChartView(this);replayChart.setContentDescription("MARKET_REPLAY_CHART");
        replayChart.setData(replay.chartCandles(),java.util.Collections.emptyList(),replay.frame.name()+" REPLAY",Double.NaN,Double.NaN);
        replayChart.setReplayMarker(replay.before.size(),replay.price);
        panel.addView(replayChart,new LinearLayout.LayoutParams(-1,dp(260)));
        String following=replay.after.isEmpty()?"Belum ada candle utuh setelah pencatatan.":"Candle setelah pencatatan: "+replay.after.size()+"/"+MarketReplay.AFTER_LIMIT+" | Pertama "+time.format(new Date(replay.after.get(0).time))+" | Terakhir "+time.format(new Date(replay.after.get(replay.after.size()-1).time+replay.frame.durationMs))+" | Penutupan terakhir "+fmt(replay.after.get(replay.after.size()-1).close)+" | Selisih dari harga konfirmasi "+fmt(replay.after.get(replay.after.size()-1).close-replay.price);
        panel.addView(text(following+"\nSumber snapshot: "+replay.source+"\nCandle sebelum: "+replay.before.size()+" | Celah waktu dalam seri: "+replay.gaps()+"\nCandle yang sedang berjalan saat pencatatan tidak dimasukkan; harga konfirmasi bukan harga transaksi. Data sesudahnya hanya candle tertutup yang tersedia dalam 21 interval timeframe setelah pencatatan, maksimum 20. Bukan sinyal entry.",12,0xFFFFD166),matchWrap());
        panel.addView(text("INDIKATOR SAAT PENCATATAN\n"+replay.indicator,13,0xFFEAF2FF),matchWrap());
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle("Market Replay — "+replay.frame.name()).setView(scroll).setPositiveButton("TUTUP",null).show();
    }

    private void configureCalendarEndpoint() {
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(24,8,24,8);
        EditText endpoint=new EditText(this);endpoint.setSingleLine(true);
        endpoint.setHint(EconomicCalendarClient.PRIMARY);
        endpoint.setText(calendarEndpoint);
        EditText apiKey=new EditText(this);apiKey.setSingleLine(true);apiKey.setInputType(129);
        apiKey.setHint(CalendarCredentialStore.load(this).isEmpty()?"API key Trading Economics":"API key tersimpan terenkripsi — isi hanya jika ingin mengganti");
        form.addView(text("ENDPOINT HTTPS (tanpa parameter c=)",12,0xFFFFFFFF));form.addView(endpoint);
        form.addView(text("API KEY — disimpan terenkripsi Android Keystore",12,0xFFFFFFFF));form.addView(apiKey);
        new AlertDialog.Builder(this).setTitle("Sumber kalender ekonomi")
            .setMessage("Sumber bawaan: ShowMyTrades, cadangan XOOMAR, tanpa API key. Endpoint khusus tetap didukung; jangan tempel key ke URL. Kosongkan endpoint untuk kembali ke sumber bawaan.")
            .setView(form).setPositiveButton("SIMPAN",(d,w)->{
                calendarEndpoint=endpoint.getText().toString().trim();
                if(calendarEndpoint.isEmpty())calendarEndpoint=EconomicCalendarClient.PRIMARY;
                newsPrefs.edit().putString("calendar_endpoint",calendarEndpoint).apply();
                try {String key=apiKey.getText().toString().trim();if(!key.isEmpty())CalendarCredentialStore.save(this,key);
                    if(calendarEndpoint.isEmpty())economicNewsEngine.markUnavailable("endpoint belum dikonfigurasi",System.currentTimeMillis());
                    else fetchEconomicCalendar(true);
                } catch(Exception ex){Toast.makeText(this,"Gagal menyimpan API key secara aman",Toast.LENGTH_LONG).show();}
                renderEconomicNews(latestSnapshots);
            }).setNegativeButton("BATAL",null).show();
    }

    private void fetchEconomicCalendar() { fetchEconomicCalendar(false); }

    private void fetchEconomicCalendar(boolean userInitiated) {
        final String endpoint=calendarEndpoint;
        if(endpoint==null||endpoint.trim().isEmpty()) {
            economicNewsEngine.markUnavailable("endpoint belum dikonfigurasi",System.currentTimeMillis());
            renderEconomicNews(latestSnapshots);return;
        }
        setEconomicNewsSummaryText("MENGAMBIL KALENDER — menunggu respons sumber HTTPS…");
        lastCalendarFetchAtMs=System.currentTimeMillis();
        newsExecutor.execute(()->{
            try {
                boolean ok=EconomicCalendarClient.refresh(economicNewsEngine,endpoint,CalendarCredentialStore.load(this));
                lastCalendarFetchAtMs=System.currentTimeMillis();
                runOnUiThread(()->{
                    renderEconomicNews(latestSnapshots);
                    if(userInitiated) Toast.makeText(this,ok?"Kalender ekonomi diperbarui":"Kalender ditolak: "+economicNewsEngine.getDetail(),Toast.LENGTH_LONG).show();
                });
            } catch(Exception ex) {
                runOnUiThread(()->{
                    economicNewsEngine.markUnavailable("fetch gagal: "+ex.getClass().getSimpleName(),System.currentTimeMillis());
                    renderEconomicNews(latestSnapshots);
                });
            }
        });
    }

    // One color for the dashboard and one for each complete news-event paragraph.
    // This is presentation only; timestamps, reaction data and missing values stay intact.
    private void setEconomicNewsSummaryText(String text){
        if(economicNewsSummary==null)return;
        android.text.SpannableString styled=new android.text.SpannableString(text);
        java.util.List<Integer> starts=NewsParagraphPalette.paragraphStarts(text);
        for(int i=0;i<starts.size();i++){
            int start=starts.get(i),end=i+1<starts.size()?starts.get(i+1):text.length();
            if(end>start)styled.setSpan(new android.text.style.ForegroundColorSpan(NewsParagraphPalette.colorForParagraph(i)),
                    start,end,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        economicNewsSummary.setText(styled);
    }

    private void renderEconomicNews(Map<CandleTimeframe,CandleEngine.Snapshot> snapshots) {
        if(economicNewsSummary==null)return;
        StringBuilder out=new StringBuilder("ECONOMIC NEWS DASHBOARD\n");
        out.append("STATUS: ").append(economicNewsEngine.getDataStatus())
            .append(" | ").append(economicNewsEngine.getDetail()).append("\n");
        out.append("SOURCE: ").append(safeCalendarSource(economicNewsEngine.getSource())).append("\n");
        out.append("UPDATED: ").append(economicNewsEngine.getUpdatedAtMs()==0?"--":
            DateFormat.getDateTimeInstance().format(new Date(economicNewsEngine.getUpdatedAtMs()))).append("\n");
        if(economicNewsEngine.getDataStatus()!=EconomicNewsEngine.DataStatus.LIVE) {
            out.append("DATA UNAVAILABLE / STALE — jadwal, Previous, Forecast dan Actual tidak ditampilkan sebagai angka buatan.");
            setEconomicNewsSummaryText(out.toString());return;
        }
        long now=System.currentTimeMillis();
        CandleEngine.Snapshot m1=snapshots==null?null:snapshots.get(CandleTimeframe.M1);
        for(EconomicNewsEngine.Event e:economicNewsEngine.getEvents()) {
            if(e.status==EconomicNewsEngine.EventStatus.CANCELLED)continue;
            long delta=e.releaseAtMs-now;
            String countdown=delta>=0?formatCountdown(delta):"SUDAH LEWAT "+formatCountdown(-delta);
            out.append(NewsParagraphPalette.SEPARATOR)
                .append(e.name).append(" | ").append(e.country).append(" | ").append(e.impact).append("\n")
                .append("Rilis: ").append(DateFormat.getDateTimeInstance().format(new Date(e.releaseAtMs)))
                .append(" | ").append(countdown).append(" | ").append(e.status).append("\n")
                .append("Previous: ").append(newsValue(e.previous)).append(" | Forecast: ").append(newsValue(e.forecast))
                .append(" | Actual: ").append(newsValue(e.actual)).append("\n")
                .append("Sumber rilis: ").append(e.source).append("\n");
            EconomicNewsEngine.Reaction reaction=economicNewsEngine.analyzeReaction(e,m1);
            out.append("REAKSI XAUUSD: ").append(reaction.status).append(" | arah awal=").append(reaction.initialDirection)
                .append(" | perubahan=").append(fmt(reaction.change)).append(" | rentang candle=").append(fmt(reaction.reactionRange))
                .append(" | ").append(reaction.persistence).append("\n")
                .append("Harga sebelum=").append(fmt(reaction.before)).append(" | close awal=").append(fmt(reaction.firstClose))
                .append(" | close lanjutan=").append(fmt(reaction.laterClose)).append("\n")
                .append("Spread saat rilis: DATA UNAVAILABLE (riwayat bid/ask bertimestamp belum direkam).\n");
        }
        setEconomicNewsSummaryText(out.toString());
    }

    private void dispatchEconomicAlerts(long nowMs) {
        SharedPreferences runtime=getSharedPreferences("monitoring_runtime",MODE_PRIVATE);
        long heartbeat=runtime.getLong("service_heartbeat_at",0L);
        if(runtime.getBoolean("service_running",false)&&heartbeat>0&&nowMs>=heartbeat&&nowMs-heartbeat<=60_000L)return;
        MarketMonitoringService.deliverCalendarAlerts(this,economicNewsEngine,notificationCenter,voiceEngine,nowMs);
    }

    private static String newsValue(String value){return value==null||value.trim().isEmpty()?"DATA UNAVAILABLE":value;}
    private static String safeCalendarSource(String sourceUrl) {
        return sourceUrl==null||sourceUrl.trim().isEmpty()?"Belum dikonfigurasi":sourceUrl;
    }
    private static String formatCountdown(long ms) {
        long sec=Math.max(0,ms/1000);return String.format(java.util.Locale.US,"%02d hari %02d:%02d:%02d",
            sec/86400,(sec%86400)/3600,(sec%3600)/60,sec%60);
    }

    private boolean voiceMarketFresh(){return voiceMarketFresh(quoteObservation);}
    private boolean voiceMarketFresh(QuoteObservation o){BiquoteTick t=o==null?null:o.tick;long at=o==null?0:o.receivedAt,now=System.currentTimeMillis();return connectionStatus==BiquoteConnectionEngine.Status.LIVE&&t!=null&&t.isValidFor("XAUUSD")&&!Boolean.TRUE.equals(t.stale)&&!"closed".equalsIgnoreCase(t.marketState)&&MarketAlertEngine.quoteFreshForAlert(t.quoteAgeSeconds,at,now);}
    private MarketAlertEngine.ZonePresence zonePresenceVoiceSample(){
        QuoteObservation q=quoteObservation;
        if(!chartActivityResumed||isFinishing()||isDestroyed()||backgroundMonitoring||MarketMonitoringService.isActive()||!voiceMarketFresh(q))return null;
        return marketAlertEngine.currentZonePresence(latestAlertAnalysis,q.tick.mid,System.currentTimeMillis());
    }
    private com.xauusdpro99.voice.M1VoiceMonitor.Sample m1VoiceSample(){
        QuoteObservation q=quoteObservation;
        if(!chartActivityResumed||isFinishing()||isDestroyed()||backgroundMonitoring||MarketMonitoringService.isActive()||!voiceMarketFresh(q))return null;
        long now=System.currentTimeMillis();
        Long at=com.xauusdpro99.data.candle.M1MinuteForecast.quoteTimeForChart(q.sourceAt,q.receivedAt,now,q.tick.quoteAgeSeconds);
        return at==null?null:new com.xauusdpro99.voice.M1VoiceMonitor.Sample(m1VoiceEpoch,at,q.tick.mid,
                latestSnapshots.get(CandleTimeframe.M1),latestAlertAnalysis);
    }
    private double forecastVoicePrice(CandleForecastEngine.Forecast f){
        QuoteObservation o=quoteObservation;
        if(isFinishing()||isDestroyed()||backgroundMonitoring||MarketMonitoringService.isActive()||!voiceEnabled||!NotificationSettings.predictionEnabled(notificationPrefs)||!voiceMarketFresh(o))return Double.NaN;
        BiquoteTick t=o.tick;
        return CandleForecastEngine.voiceTargetValid(f,t.bid,t.ask,t.spread,System.currentTimeMillis())?t.mid:Double.NaN;
    }
    private boolean pathVoiceFresh(CandlePathVoice path){
        QuoteObservation o=quoteObservation;
        return !isFinishing()&&!isDestroyed()&&!backgroundMonitoring&&!MarketMonitoringService.isActive()&&NotificationSettings.pathVoiceEnabled(notificationPrefs)&&voiceMarketFresh(o)
            &&CandlePathAudit.voiceFresh(path,System.currentTimeMillis(),o.tick.bid,o.tick.ask);
    }
    private boolean candlePathStatusFresh(CandlePathAudit.RolloverStatus status){
        return !isFinishing()&&!isDestroyed()&&!backgroundMonitoring&&!MarketMonitoringService.isActive()
                &&voiceMarketFresh()&&CandlePathAudit.statusFresh(status,System.currentTimeMillis());
    }
    private void speakCandlePathStatus(CandlePathAudit.RolloverStatus status){
        if(voiceEngine!=null&&candlePathStatusFresh(status))
            voiceEngine.speakCandlePathStatus(status,()->candlePathStatusFresh(status));
    }
    private void speakCandleForecast(CandleForecastEngine.Forecast f,CandlePathVoice path){
        if(path!=null){if(voiceEngine!=null&&pathVoiceFresh(path))voiceEngine.speakCandlePath(path,()->pathVoiceFresh(path));return;}
        if(voiceEngine!=null&&Double.isFinite(forecastVoicePrice(f)))
            voiceEngine.speakForecast(f,()->Double.isFinite(forecastVoicePrice(f)),()->forecastVoicePrice(f));
    }
    private volatile MarketAlertEngine.Input latestAlertAnalysis;
    private boolean alertLive(MarketAlertEngine.Alert a){QuoteObservation o=quoteObservation;return !backgroundMonitoring&&!MarketMonitoringService.isActive()&&voiceMarketFresh(o)&&MarketAlertEngine.directionStillValid(a,latestAlertAnalysis,o.tick.mid,System.currentTimeMillis())&&MarketAlertEngine.alignsWithExecutableTarget(a,o.tick.mid,o.tick.bid,o.tick.ask,o.tick.spread,System.currentTimeMillis());}
    private void deliverAlert(MarketAlertEngine.Alert a,boolean fresh,long confirmedAtNs){if(!fresh||!alertLive(a))return;if(a==null||!MarketAlertEngine.supportsPublication(a))return;boolean typeOn=enabledAlertTypes.contains(a.type.name());if(MarketAlertEngine.isZoneInformation(a.type)){if(!typeOn)return;}else if(!notificationPolicy.accept(a.type.name(),a.timeframe,System.currentTimeMillis(),fresh,typeOn,cooldownMinutes))return;
        String title="XAUUSD — "+a.type.name()+" ("+a.timeframe+")",message=(MarketAlertEngine.isTradeAlert(a.type)?"":"Pemantauan, bukan sinyal entry. ")+(MarketAlertEngine.isZoneInformation(a.type)?"Harga live saat terdeteksi ":"Harga saat konfirmasi ")+fmt(a.price)+". "+a.reason;
        message=MonitoringTrendContext.append(message,MonitoringTrendContext.summary(a.type,latestAlertAnalysis,System.currentTimeMillis()));
        if(!alertLive(a))return;
        long replayAt=System.currentTimeMillis();
        long id=notificationCenter.recordAlert(title,message,a.timestampMs,replayAt,cooldownMinutes*60000L);
        if(id<=0)return;
        MarketReplayStore.record(this,id,a,latestAlertAnalysis,replayAt);
        marketAlertEngine.acknowledgeLiveZoneClaim(a,System.currentTimeMillis());
        if(!alertLive(a)){android.util.Log.w("AlertTiming","ALERT_CLAIM_WITHHELD owner=activity id="+id+" tf="+a.timeframe+" type="+a.type.name());return;}
        long dispatchAt=System.currentTimeMillis();
        long quoteAge=dispatchAt-latestQuoteReceivedAtMs;
        if(quoteAge<0 || quoteAge>15000L)return;
        boolean marketVoiceOn=NotificationSettings.marketVoiceEnabled(notificationPrefs,MarketAlertEngine.isTradeAlert(a.type));
        if(NotificationSettings.marketPopupEnabled(notificationPrefs,MarketAlertEngine.isTradeAlert(a.type))&&alertLive(a)){
            QuoteObservation beforePopup=quoteObservation;
            double preDispatchMid=beforePopup==null||beforePopup.tick==null?Double.NaN:beforePopup.tick.mid;
            if(notificationCenter.show(this,id,title,message,VoiceEngine.needsPopupSoundFallback(marketVoiceOn,voiceEngine))){
                MarketAlertOutcomeAudit.notificationReturn(a,System.currentTimeMillis());
                if(MarketAlertEngine.isZoneInformation(a.type))android.util.Log.i("AlertTiming","LIVE_ZONE_POPUP_POSTED owner=activity tf="+a.timeframe+" type="+a.type.name()+" detectedMid="+a.price+" preDispatchMid="+preDispatchMid+" lower="+a.liveLower+" upper="+a.liveUpper);
            }
            android.util.Log.i("AlertTiming","ALERT_CONFIRM_TO_NOTIFY_RETURN_NS="+(android.os.SystemClock.elapsedRealtimeNanos()-confirmedAtNs)+" owner=activity tf="+a.timeframe+" type="+a.type.name());
            android.util.Log.i("AlertTiming","ALERT_QUOTE_TO_DISPATCH_MS="+quoteAge+" tf="+a.timeframe+" type="+a.type.name()+" channel=notification");
        }
        if(marketVoiceOn&&voiceEngine!=null&&alertLive(a)){
            android.util.Log.i("AlertTiming","ALERT_QUOTE_TO_DISPATCH_MS="+quoteAge+" tf="+a.timeframe+" type="+a.type.name()+" channel=voice_request");
            voiceEngine.speakAlert(a.type.name(),a.timeframe,a.price,a.reason,a.status,fresh,()->alertLive(a),()->{QuoteObservation o=quoteObservation;return !backgroundMonitoring&&!MarketMonitoringService.isActive()&&voiceMarketFresh(o)&&MarketAlertEngine.alignsWithExecutableTarget(a,o.tick.mid,o.tick.bid,o.tick.ask,o.tick.spread,System.currentTimeMillis())?o.tick.mid:Double.NaN;},MarketAlertOutcomeAudit.exposure(a,"TTS_START"),()->MonitoringTrendContext.summary(a.type,latestAlertAnalysis,System.currentTimeMillis()));
        }
    }

    /** Entry point for a future economic-news provider; never publishes stale-market voice alerts. */
    public void onNewsAlert(String headline,String summary,long timestampMs){
        boolean fresh=latestTick!=null&&connectionStatus==BiquoteConnectionEngine.Status.LIVE
                &&latestQuoteReceivedAtMs>0&&System.currentTimeMillis()-latestQuoteReceivedAtMs<=15000L
                &&!Boolean.TRUE.equals(latestTick.stale)&&(latestTick.quoteAgeSeconds==null||(Double.isFinite(latestTick.quoteAgeSeconds)&&latestTick.quoteAgeSeconds>=0&&latestTick.quoteAgeSeconds<=15));
        if(!notificationPolicy.accept("NEWS_ALERT","NEWS",System.currentTimeMillis(),fresh,enabledAlertTypes.contains("NEWS_ALERT"),cooldownMinutes))return;
        String title="Berita ekonomi",message=com.xauusdpro99.data.news.IndonesianEconomicNews.name(headline)+". rincian tersedia pada kalender ekonomi.";
        long id=notificationCenter.recordAlert(title,message,timestampMs,System.currentTimeMillis(),cooldownMinutes*60000L);
        if(id<=0)return;
        if(notificationsEnabled)notificationCenter.show(this,id,title,message,VoiceEngine.needsPopupSoundFallback(voiceEnabled,voiceEngine));
        if(voiceEnabled&&voiceEngine!=null)voiceEngine.speakAlert("NEWS_ALERT","NEWS",Double.NaN,message,"INFO",fresh,this::voiceMarketFresh);
    }

    private final java.util.concurrent.ExecutorService signalHistoryExecutor =
        java.util.concurrent.Executors.newSingleThreadExecutor();
    private AlertDialog signalHistoryDialog;
    private java.util.concurrent.Future<?> signalHistoryTask;

    private void showSignalHistory() {
        if(signalHistoryDialog!=null && signalHistoryDialog.isShowing()) return;
        ScrollView details=new ScrollView(this);
        TextView content=text("Memuat riwayat & statistik...",12,0xFFEAF2FF);
        details.addView(content);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Riwayat & statistik keputusan")
            .setView(details).setPositiveButton("TUTUP",null).create();
        signalHistoryDialog=dialog;
        dialog.setOnDismissListener(ignored->{
            if(signalHistoryDialog==dialog){
                signalHistoryDialog=null;
                if(signalHistoryTask!=null) signalHistoryTask.cancel(true);
                signalHistoryTask=null;
            }
        });
        dialog.show();
        final android.content.Context context=getApplicationContext();
        final long now=System.currentTimeMillis();
        signalHistoryTask=signalHistoryExecutor.submit(()->{
            String report;
            // Independent helper: activity teardown cannot close this reader mid-query.
            try(com.xauusdpro99.data.signal.SignalDecisionStore reader=
                    new com.xauusdpro99.data.signal.SignalDecisionStore(context)){
                report=reader.dailyStatistics(now,7)+reader.distributionStatistics(now,7)+reader.recentHistory(20);
            }catch(android.database.sqlite.SQLiteException failure){
                android.util.Log.e("SignalDecisionStore","History read failed",failure);
                report="\nRIWAYAT SQLITE: READ FAILED";
            }
            final String result=report;
            if(!Thread.currentThread().isInterrupted()) runOnUiThread(()->{
                if(!isFinishing() && !isDestroyed() && signalHistoryDialog==dialog && dialog.isShowing())
                    content.setText(result);
            });
        });
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if(!MarketMonitoringService.isActive())com.xauusdpro99.monitoring.AppEnduranceDiagnostics.trim(level);
    }
    @Override protected void onDestroy() {
        closeMarketChat();chatWorker.shutdownNow();
        if(signalHistoryDialog!=null) signalHistoryDialog.dismiss();
        signalHistoryExecutor.shutdownNow();
        replayAuditExecutor.shutdownNow();
        timeframeHandler.removeCallbacks(m1BoundaryPulse);
        if(m1VoiceMonitor!=null)m1VoiceMonitor.close();
        if(zonePresenceVoiceMonitor!=null)zonePresenceVoiceMonitor.close();
        m1ForecastFeed.close();
        if(voiceChoicesDialog!=null){voiceChoicesDialog.dismiss();voiceChoicesDialog=null;}
        if (engine != null) engine.disconnect();
        if (candleEngine != null) candleEngine.close();
        if (voiceEngine != null) voiceEngine.shutdown();
        timeframeHandler.removeCallbacks(timeframeBlink);
        newsHandler.removeCallbacks(newsTicker);
        timeframeHandler.removeCallbacks(zoneTicker);
        newsExecutor.shutdownNow();
        if (notificationCenter != null) notificationCenter.close();
        if (signalDecisionStore != null) signalDecisionStore.close();
        timeframeHandler.removeCallbacks(clockPulse);
        super.onDestroy();
    }

    private void showLocalHistoryCoverage(){
        final android.content.Context context=getApplicationContext();
        new Thread(()->{
            String message;
            try(android.database.sqlite.SQLiteDatabase db=context.openOrCreateDatabase("local_history_staging.db",MODE_PRIVATE,null)){
                java.util.Map<Integer,Integer> counts=LocalHistoryCoverage.counts(db,"EVTradeLabs-local");
                String[] labels={"M1","M2","M3","M5","M15","M30","H1","H4","H8","H12","D1","W1"};
                int[] seconds={60,120,180,300,900,1800,3600,14400,28800,43200,86400,604800};
                StringBuilder report=new StringBuilder("KANDIDAT LOKAL — bukan data LIVE\n");
                for(int i=0;i<seconds.length;i++){
                    int count=counts.get(seconds[i]);
                    report.append(labels[i]).append(": ").append(count).append(" candle; kurang ").append(Math.max(0,300-count)).append("\n");
                }
                report.append("Kapasitas kandidat: ").append(LocalHistoryCoverage.cappedTotal(counts)).append("/3600");
                report.append("\nStatus impor (proses ini): ").append(localHistoryImportStatus);
                message=report.toString();
            }catch(Exception e){message="Kapasitas tidak tersedia: "+e.getClass().getSimpleName();}
            final String result=message;
            runOnUiThread(()->{
                if(!isFinishing() && !isDestroyed())
                    new AlertDialog.Builder(this).setTitle("Kapasitas histori kandidat").setMessage(result).setPositiveButton("Tutup",null).show();
            });
        },"local-history-coverage").start();
    }

    private void revokeAutomaticHistoryFolder(){
        SharedPreferences prefs=getSharedPreferences(AutomaticLocalHistory.PREFS,MODE_PRIVATE);
        String old=prefs.getString(AutomaticLocalHistory.TREE,"");
        if(!old.isEmpty()){
            prefs.edit().remove(AutomaticLocalHistory.TREE).apply();
            try{getContentResolver().releasePersistableUriPermission(android.net.Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION);}
            catch(SecurityException ignored){}
        }
        Toast.makeText(this,"Akses folder dicabut; histori kandidat yang tersimpan tetap ada",Toast.LENGTH_LONG).show();
    }
    private void runAutomaticLocalHistory(boolean explicit) {
        final android.content.Context context=getApplicationContext();
        final String folder=context.getSharedPreferences(AutomaticLocalHistory.PREFS,MODE_PRIVATE)
            .getString(AutomaticLocalHistory.TREE,"");
        final boolean bundled=AutomaticLocalHistory.hasBundledArchive(context);
        if((folder.isEmpty() && !bundled) || !LOCAL_HISTORY_IMPORT_RUNNING.compareAndSet(false,true))return;
        localHistoryImportStatus=bundled?"Memeriksa histori bawaan kandidat":"Memeriksa histori otomatis kandidat";
        try {
            new Thread(()->{
                String message;boolean announce=explicit;
                try {
                    AutomaticLocalHistory.Result result=bundled
                        ?AutomaticLocalHistory.importBundledAsset(context)
                        :AutomaticLocalHistory.importAuthorizedFolder(context,android.net.Uri.parse(folder));
                    message=(bundled?"BAWAAN APK • ":"")+result.message();announce|=!result.alreadyStored;
                    android.util.Log.i("LocalHistoryAuto","CANDIDATE_ONLY_AUTO_RESULT raw="+result.rawRows+
                        " staged="+result.stagedRows+" reused="+result.alreadyStored);
                }catch(java.io.IOException e){
                    message="Histori otomatis belum dimuat: "+e.getMessage();
                }catch(SecurityException e){
                    message="Akses folder histori tidak tersedia; pilih ulang folder";
                }catch(Exception e){
                    message="Histori otomatis ditolak: "+e.getClass().getSimpleName();
                }
                localHistoryImportStatus=message;
                LOCAL_HISTORY_IMPORT_RUNNING.set(false);
                if(announce){
                    final String result=message;
                    new Handler(Looper.getMainLooper()).post(()->Toast.makeText(context,result,Toast.LENGTH_LONG).show());
                }
            },"local-history-auto").start();
        }catch(RuntimeException e){
            localHistoryImportStatus="Histori otomatis tidak dapat dimulai";
            LOCAL_HISTORY_IMPORT_RUNNING.set(false);
        }
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==9917){
            if(resultCode!=RESULT_OK || data==null || data.getData()==null)return;
            android.net.Uri tree=data.getData();
            if(!android.provider.DocumentsContract.isTreeUri(tree)){
                Toast.makeText(this,"Pilih folder histori yang sah",Toast.LENGTH_LONG).show();return;
            }
            SharedPreferences prefs=getSharedPreferences(AutomaticLocalHistory.PREFS,MODE_PRIVATE);
            String old=prefs.getString(AutomaticLocalHistory.TREE,"");
            try{
                getContentResolver().takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if(!prefs.edit().putString(AutomaticLocalHistory.TREE,tree.toString()).commit())
                    throw new IllegalStateException("Tidak dapat menyimpan akses");
                if(!old.isEmpty()&&!old.equals(tree.toString())){
                    try{getContentResolver().releasePersistableUriPermission(android.net.Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION);}
                    catch(SecurityException ignored){}
                }
                runAutomaticLocalHistory(true);
            }catch(SecurityException|IllegalStateException e){
                Toast.makeText(this,"Akses baca folder tidak dapat disimpan",Toast.LENGTH_LONG).show();
            }
            return;
        }
        if(requestCode==9916){
            if(resultCode!=RESULT_OK || data==null || data.getData()==null)return;
            if(!LOCAL_HISTORY_IMPORT_RUNNING.compareAndSet(false,true)){
                Toast.makeText(this,"Impor kandidat masih berlangsung",Toast.LENGTH_LONG).show();
                return;
            }
            final android.net.Uri uri=data.getData();
            final android.content.Context context=getApplicationContext();
            localHistoryImportStatus="Sedang mengimpor ZIP kandidat; bukan data LIVE";
            new Thread(()->{
                String message;
                try(android.database.sqlite.SQLiteDatabase db=context.openOrCreateDatabase("local_history_staging.db",MODE_PRIVATE,null)){
                    int count=LocalHistoryDocument.importBundle(context.getContentResolver(),uri,db,
                        "EVTradeLabs-local",System.currentTimeMillis()/1000L);
                    message="ZIP kandidat berhasil diimpor: "+count+" candle; data LIVE tetap BiQuote";
                }catch(Exception e){
                    message="Impor ZIP kandidat gagal: "+e.getClass().getSimpleName()+
                        "; periksa laporan dan kapasitas";
                }finally{
                    LOCAL_HISTORY_IMPORT_RUNNING.set(false);
                }
                localHistoryImportStatus=message;
                final String result=message;
                new Handler(Looper.getMainLooper()).post(()->
                    Toast.makeText(context,result,Toast.LENGTH_LONG).show());
            },"local-history-zip-import").start();
            return;
        }
        if(requestCode==9913 || requestCode==9914 || requestCode==9915){
            final boolean researchAudit=requestCode==9915;
            final boolean qualityAudit=requestCode==9914;
            if(resultCode!=RESULT_OK || data==null || data.getData()==null)return;
            final android.net.Uri destination=data.getData();
            final android.content.Context context=getApplicationContext();
            new Thread(()->{
                String message;
                try(android.database.sqlite.SQLiteDatabase db=context.openOrCreateDatabase("local_history_staging.db",MODE_PRIVATE,null)){
                    String report;
                    if(researchAudit){
                        long now=System.currentTimeMillis();
                        java.util.Map<CandleTimeframe,java.util.List<Candle>> refs=new java.util.EnumMap<>(CandleTimeframe.class);
                        try(com.xauusdpro99.data.candle.CandleStore nativeStore=new com.xauusdpro99.data.candle.CandleStore(context)){
                            for(CandleTimeframe tf:CandleTimeframe.values())if(tf.nativeSupported)
                                refs.put(tf,nativeStore.loadNative(tf,10000,now));
                        }
                        report=LocalHistoryResearchAudit.report(db,refs,now);
                    }else report=qualityAudit?LocalHistoryQualityAudit.report(db,"EVTradeLabs-local"):LocalHistoryCoverage.auditTsv(db,"EVTradeLabs-local");
                    try(java.io.OutputStream out=context.getContentResolver().openOutputStream(destination,"wt")){
                        if(out==null)throw new java.io.IOException("No output stream");
                        out.write(report.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        out.flush();
                    }
                    message=(researchAudit?"TSV audit kandidat vs BiQuote":qualityAudit?"TSV audit kualitas":"TSV kapasitas")+" kandidat berhasil disimpan; bukan data LIVE";
                }catch(Exception e){message="Ekspor TSV gagal: "+e.getClass().getSimpleName();}
                final String result=message;
                new Handler(Looper.getMainLooper()).post(()->Toast.makeText(context,result,Toast.LENGTH_LONG).show());
            },"local-history-export").start();
            return;
        }
        if(requestCode!=9912 || resultCode!=RESULT_OK || data==null || data.getData()==null)return;
        if(isFinishing() || isDestroyed())return;
        final android.net.Uri uri=data.getData();
        final String[] labels={"M1","M5","M15","H1","H4","D1"};
        final int[] seconds={60,300,900,3600,14400,86400};
        new AlertDialog.Builder(this).setTitle("Pilih timeframe file histori kandidat")
            .setItems(labels,(dialog,index)->{
                if(!LOCAL_HISTORY_IMPORT_RUNNING.compareAndSet(false,true)){
                    Toast.makeText(this,"Impor kandidat masih berlangsung",Toast.LENGTH_LONG).show();
                    return;
                }
                final android.content.Context context=getApplicationContext();
                localHistoryImportStatus="Sedang mengimpor "+labels[index]+"; jumlah belum terverifikasi";
                Toast.makeText(this,"Impor kandidat dimulai; data LIVE tidak berubah",Toast.LENGTH_SHORT).show();
                try {
                    new Thread(()->{
                        String message="Impor terhenti; periksa kapasitas kandidat";
                        try(android.database.sqlite.SQLiteDatabase db=context.openOrCreateDatabase("local_history_staging.db",MODE_PRIVATE,null)){
                            int count=LocalHistoryDocument.importSelected(context.getContentResolver(),uri,db,"EVTradeLabs-local",seconds[index],System.currentTimeMillis()/1000L);
                            message="Kandidat tersimpan: "+count+" candle "+labels[index];
                        }catch(android.database.sqlite.SQLiteConstraintException e){
                            message="Impor ditolak: duplikasi atau overlap; transaksi dibatalkan";
                        }catch(java.io.IOException e){
                            message="Impor ditolak: file rusak, tidak dapat dibaca, atau candle tidak valid";
                        }catch(SecurityException e){
                            message="Impor ditolak: akses file tidak diizinkan";
                        }catch(Exception e){
                            message="Impor ditolak: "+e.getClass().getSimpleName();
                        }finally{
                            localHistoryImportStatus=message;
                            LOCAL_HISTORY_IMPORT_RUNNING.set(false);
                        }
                        final String result=message;
                        new Handler(Looper.getMainLooper()).post(()->Toast.makeText(context,result,Toast.LENGTH_LONG).show());
                    },"local-history-import").start();
                }catch(RuntimeException e){
                    localHistoryImportStatus="Impor tidak dapat dimulai";
                    LOCAL_HISTORY_IMPORT_RUNNING.set(false);
                    Toast.makeText(context,localHistoryImportStatus,Toast.LENGTH_LONG).show();
                }
            }).setNegativeButton("Batal",null).show();
    }
}


