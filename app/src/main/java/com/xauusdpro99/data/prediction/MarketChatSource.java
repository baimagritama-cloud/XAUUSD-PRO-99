package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.alert.MonitoringTrendContext;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.structure.*;
import java.util.*;

/** Adapter to a single completed monitoring-owner analysis. Never queries provider/database or publishes signals. */
public final class MarketChatSource {
    private MarketChatSource(){}
    public static MarketChatEngine.Frame frame(MarketAlertEngine.Input input,CandleTimeframe tf,MarketChatEngine.Quote q,MarketChatEngine.Prediction prediction){
        long now=q.now;
        CandleEngine.Snapshot s=input==null||input.candles==null?null:input.candles.get(tf);
        String reason=s==null?"Belum ada snapshot":s.sourceStatus+" • "+s.closed.size()+"/300 candle";
        if(tf==CandleTimeframe.W1)return withheld(tf,reason+" • Kalender/agregasi W1 belum tervalidasi LIVE.");
        if(input==null||s==null||s.timeframe!=tf||s.sourceStatus!=CandleEngine.SourceStatus.LIVE||s.closed.isEmpty()||
                input.nowMs<=0||input.nowMs>now||now-input.nowMs>tf.durationMs||s.lastResponseAtMs<=0||s.lastResponseAtMs>now)
            return withheld(tf,reason+" • belum ada analisis tertutup LIVE yang valid.");
        Candle last=s.closed.get(s.closed.size()-1);
        if(last==null||last.isOpen||last.timeframe!=tf||!CandleEngine.isValid(last,now)||!last.isClosedAt(now)||
                last.receivedAtMs<last.closeTimeMs()||last.receivedAtMs>now||now-last.closeTimeMs()>=tf.durationMs||s.lastResponseAtMs<last.closeTimeMs())
            return withheld(tf,reason+" • close terakhir belum sinkron.");
        List<MarketChatEngine.Bar> bars=new ArrayList<>();
        long prev=0;
        for(Candle c:s.closed){
            if(c==null||c.isOpen||c.timeframe!=tf||!c.isClosedAt(now)||!CandleEngine.isValid(c,now)||
                    c.receivedAtMs<c.closeTimeMs()||c.receivedAtMs>now||c.openTimeMs<=prev)
                return withheld(tf,reason+" • urutan/provenans candle belum valid.");
            prev=c.openTimeMs;bars.add(new MarketChatEngine.Bar(c.openTimeMs,c.open,c.high,c.low,c.close));
        }
        long cutoff=last.closeTimeMs();
        MonitoringTrendContext.Grade grade=MonitoringTrendContext.assess(input,tf,now);
        IndicatorEngine.Result i=input.indicators==null?null:input.indicators.get(tf);
        MarketStructureEngine.Result m=input.structures==null?null:input.structures.get(tf);
        boolean indicatorValid=i!=null&&tf.name().equals(i.timeframe)&&i.closedBars==s.closed.size()&&i.updatedAtMs>=cutoff&&i.updatedAtMs<=now&&
                (i.validity==IndicatorEngine.Validity.LIVE||i.validity==IndicatorEngine.Validity.NOT_ENOUGH_DATA);
        boolean structureValid=m!=null&&tf.name().equals(m.timeframe)&&m.closedBars==s.closed.size()&&m.updatedAtMs>=cutoff&&m.updatedAtMs<=now&&
                m.validity!=null&&m.validity.startsWith("VALID CLOSED OHLC");
        List<MarketChatEngine.Level> levels=new ArrayList<>();
        List<MarketChatEngine.Zone> zones=new ArrayList<>();
        StringBuilder details=new StringBuilder("OHLC terakhir O ").append(p(last.open)).append(" H ").append(p(last.high)).append(" L ").append(p(last.low)).append(" C ").append(p(last.close));
        if(tf==CandleTimeframe.M5&&q.fresh(now)){
            EarlyBreakoutSetup.Setup early=EarlyBreakoutSetup.live(s,now,q.mid);
            if(early!=null){
                EarlyBreakoutSetup.Audit audit=EarlyBreakoutSetup.audit(s,early,now);
                details.append('\n').append(early.summary(q.mid)).append('\n').append(early.evidence())
                    .append('\n').append(audit.summary()).append('\n').append(audit.timing());
            }
        }
        if(structureValid){
            details.append("\nStruktur: ").append(m.trend).append(" / ").append(m.transition);
            for(MarketStructureEngine.Swing swing:m.swings){
                if(swing==null||swing.confirmedAtMs<=0||swing.confirmedAtMs>cutoff||!MarketChatEngine.positive(swing.price))continue;
                boolean high=swing.type==MarketStructureEngine.SwingType.SWING_HIGH;
                levels.add(new MarketChatEngine.Level(swing.price,high?"resistance swing "+swing.label:"support swing "+swing.label,high,!high));
            }
        }else details.append("\nStruktur belum valid.");
        if(indicatorValid){
            details.append("\nRSI14 ").append(p(i.rsi14)).append(" • Momentum14 ").append(p(i.momentum14)).append(" • ADX14 ").append(p(i.adx14)).append(" • +DI ").append(p(i.plusDi14)).append(" / −DI ").append(p(i.minusDi14));
            details.append("\nEMA10/20/50/100/200: ").append(p(i.ema10)).append(" / ").append(p(i.ema20)).append(" / ").append(p(i.ema50)).append(" / ").append(p(i.ema100)).append(" / ").append(p(i.ema200));
            details.append("\nIchimoku Tenkan/Kijun: ").append(p(i.tenkan9)).append(" / ").append(p(i.kijun26)).append(" • Kumo saat harga ").append(p(i.cloudAtPriceA)).append(" / ").append(p(i.cloudAtPriceB));
            details.append("\nATR14 ").append(p(i.atr14)).append(" • Volatilitas ").append(i.volatility==IndicatorEngine.Volatility.LOW?"RENDAH":i.volatility==IndicatorEngine.Volatility.NORMAL?"SEDANG":i.volatility==IndicatorEngine.Volatility.HIGH?"TINGGI":"BELUM VALID");
            if(tf==CandleTimeframe.D1){
                details.append("\nPivot harian ").append(p(i.pivot)).append(" • R1/R2/R3 ").append(p(i.r1)).append("/").append(p(i.r2)).append("/").append(p(i.r3)).append(" • S1/S2/S3 ").append(p(i.s1)).append("/").append(p(i.s2)).append("/").append(p(i.s3));
                pivot(levels,i.r1,"R1",true);pivot(levels,i.r2,"R2",true);pivot(levels,i.r3,"R3",true);
                pivot(levels,i.s1,"S1",false);pivot(levels,i.s2,"S2",false);pivot(levels,i.s3,"S3",false);
            }
        }else details.append("\nIndikator belum sinkron.");
        details.append("\nRegime: ").append(MarketRegimeEngine.evaluate(s,now).detail());
        double resistance=Double.NaN,support=Double.NaN;
        for(MarketChatEngine.Level l:levels){
            if(l.label.startsWith("resistance")&&l.price>q.mid&&(!Double.isFinite(resistance)||l.price<resistance))resistance=l.price;
            if(l.label.startsWith("support")&&l.price<q.mid&&(!Double.isFinite(support)||l.price>support))support=l.price;
        }
        details.append("\nSupport terdekat ").append(p(support)).append(" • Resistance terdekat ").append(p(resistance));
        String event="";
        long newestBreak=0;
        if(MarketAlertEngine.zoneInputFresh(input,tf,now)){
            SupplyDemandEngine.Result z=input.zones.get(tf);
            for(SupplyDemandEngine.Zone a:z.activeZones()){
                if(!MarketAlertEngine.validZone(a,tf,now)||a.confirmedAtMs>cutoff)continue;
                boolean supply=a.type==SupplyDemandEngine.ZoneType.SUPPLY;
                zones.add(new MarketChatEngine.Zone(a.lower,a.upper,supply,a.status.name()));
                levels.add(new MarketChatEngine.Level(a.upper,a.label+" batas atas",supply,false));
                levels.add(new MarketChatEngine.Level(a.lower,a.label+" batas bawah",false,!supply));
            }
            for(SupplyDemandEngine.Breakout b:z.breakouts){
                if(b==null||b.timestampMs<=newestBreak||b.timestampMs>cutoff||!MarketChatEngine.positive(b.level)||!MarketChatEngine.positive(b.close))continue;
                newestBreak=b.timestampMs;
                boolean valid=b.type==SupplyDemandEngine.BreakoutType.VALID_UP||b.type==SupplyDemandEngine.BreakoutType.VALID_DOWN;
                event="Peristiwa zona terakhir (historis): "+(valid?"BREAKOUT CLOSE TERKONFIRMASI ":"")+b.type+" level "+p(b.level)+" | close "+p(b.close)+" | "+MarketChatEngine.time(b.timestampMs)+" | "+b.note;
            }
        }
        if(structureValid){
            for(MarketStructureEngine.Event b:m.events){
                if(b==null||b.timestampMs<=newestBreak||b.timestampMs>cutoff||!MarketChatEngine.positive(b.level)||!MarketChatEngine.positive(b.close))continue;
                newestBreak=b.timestampMs;
                event="Peristiwa struktur terakhir (historis): "+b.type+" level "+p(b.level)+" | close "+p(b.close)+" | "+MarketChatEngine.time(b.timestampMs)+" | "+b.detail;
            }
        }
        if(event.isEmpty())event="Belum ada catatan breakout terverifikasi pada snapshot ini.";
        String context="Konteks H1 "+MonitoringTrendContext.assess(input,CandleTimeframe.H1,now).description+
                " • H4 "+MonitoringTrendContext.assess(input,CandleTimeframe.H4,now).description+
                " • D1 "+MonitoringTrendContext.assess(input,CandleTimeframe.D1,now).description;
        if(input.patterns!=null&&input.patterns.get(tf)!=null){
            int count=0;
            for(com.xauusdpro99.data.pattern.CandlePatternEngine.Pattern pattern:input.patterns.get(tf)){
                if(pattern==null||!tf.name().equals(pattern.timeframe)||pattern.timestampMs<=0||pattern.timestampMs>cutoff||
                        pattern.confirmationTimestampMs>cutoff||pattern.status==com.xauusdpro99.data.pattern.CandlePatternEngine.Status.INVALIDATED)continue;
                details.append("\nPola ").append(pattern.name).append(" / ").append(pattern.direction).append(" • ").append(pattern.status)
                       .append(" • ").append(MarketChatEngine.time(pattern.timestampMs));
                if(++count==3)break;
            }
            if(count==0)details.append("\nPola candle valid belum tersedia.");
        }
        // Next close is the existing candle bucket, not an exchange trading-hours claim.
        long next=cutoff+tf.durationMs;
        if(tf==CandleTimeframe.D1){
            Candle running=s.running;
            next=running!=null&&running.timeframe==tf&&running.isOpen&&CandleEngine.isValid(running,now)&&running.openTimeMs<=now&&running.closeTimeMs()>now?running.closeTimeMs():0;
        }
        // No locked forecast? Use the existing chronological model selection, only as chat research.
        // Only the independently qualified held-out model may add direction; the result never enters the production ledger.
        if(prediction==null&&tf!=CandleTimeframe.M1&&tf!=CandleTimeframe.M5&&next>now&&indicatorValid&&structureValid){
            CausalForecastCalibration.Result cal=CausalForecastCalibration.evaluate(s,now);
            details.append("\nUji model alternatif: ").append(cal.label());
            if(cal.qualified){
                String dir=cal.direction>0?"BULLISH":"BEARISH";
                double fraction=Math.min(1d,(next-now)/(double)tf.durationMs);
                // Target derives from already confirmed levels, never an invented ATR projection.
                double candidate=Double.NaN;
                if(i.atr14!=null&&MarketChatEngine.positive(i.atr14)){
                    MarketChatEngine.Level level=MarketChatEngine.nearest(levels,q.mid,cal.direction>0,false);
                    if(level!=null&&Math.abs(level.price-q.mid)<=i.atr14*Math.sqrt(fraction))candidate=level.price;
                }
                prediction=new MarketChatEngine.Prediction(dir,"CAL_V1_WALK_FORWARD_CHAT",cal.probability(dir),
                        cal.label()+"; model dari closed candle. Estimasi dihitung di tengah jendela bila close awal telah lewat, bukan forecast tersimpan atau sinyal.",
                        "uji arah khusus chat",candidate,q.mid,Double.NaN,now,next,false,false);
            }
        }
        return new MarketChatEngine.Frame(tf,reason+" • analisis pada "+MarketChatEngine.time(input.nowMs),grade.description,details.toString(),event,context,cutoff,next,levels,zones,bars,prediction);
    }
    private static MarketChatEngine.Frame withheld(CandleTimeframe tf,String reason){
        return new MarketChatEngine.Frame(tf,reason,"DATA BELUM CUKUP","","","",0,0,Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),null);
    }
    private static String p(Double d){return d==null?"—":MarketChatEngine.price(d);}
    private static void pivot(List<MarketChatEngine.Level> l,Double v,String name,boolean up){if(v!=null&&MarketChatEngine.positive(v))l.add(new MarketChatEngine.Level(v,"pivot "+name,up,!up));}
}
