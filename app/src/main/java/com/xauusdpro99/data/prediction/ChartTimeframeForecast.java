package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.structure.SupplyDemandEngine;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;

/** In-memory display forecasts only. No voice, notification, or trade-engine consumers. */
public final class ChartTimeframeForecast {
    private final EnumMap<CandleTimeframe,Reading> active=new EnumMap<>(CandleTimeframe.class);

    public static boolean supports(CandleTimeframe tf){
        return tf==CandleTimeframe.M5||tf==CandleTimeframe.M15||tf==CandleTimeframe.H1||tf==CandleTimeframe.H4||tf==CandleTimeframe.D1;
    }

    public static final class Reading {
        public final CandleForecastEngine.Direction direction;
        public final String model,validationLabel,probabilityEstimate,evidence,displayDirection;
        final int[] shadows;
        public final double anchor,target,projectedStart;
        public final long generatedAt,expiresAt,session,anchorAt;
        private boolean touched;
        Reading(CandleForecastEngine.Direction direction,double anchor,double target,
                        long generatedAt,long expiresAt,long session,long anchorAt,double projectedStart){
            this(direction,anchor,target,generatedAt,expiresAt,session,anchorAt,projectedStart,CandleForecastEngine.VERSION,"UJI 60%: DATA BELUM CUKUP","Prob. —");
        }
        Reading(CandleForecastEngine.Direction direction,double anchor,double target,long generatedAt,long expiresAt,long session,long anchorAt,double projectedStart,String model,String validationLabel,String probabilityEstimate){
            this(direction,anchor,target,generatedAt,expiresAt,session,anchorAt,projectedStart,model,validationLabel,probabilityEstimate,new int[AdaptiveDirectionPair.MODELS],null,0,0);
        }
        private Reading(CandleForecastEngine.Direction direction,double anchor,double target,long generatedAt,long expiresAt,long session,long anchorAt,double projectedStart,String model,String validationLabel,String probabilityEstimate,int[] shadows,String evidence,int bull,int bear){
            this.shadows=shadows.clone();this.evidence=evidence;
            this.displayDirection=directionLabel(direction,bull,bear);
            this.direction=direction;this.model=model;this.validationLabel=validationLabel;this.probabilityEstimate=probabilityEstimate; this.anchor=anchor; this.target=target;
            this.generatedAt=generatedAt; this.expiresAt=expiresAt; this.session=session;this.anchorAt=anchorAt;this.projectedStart=projectedStart;
        }
        static String directionLabel(CandleForecastEngine.Direction direction,int bull,int bear){
            if(direction==CandleForecastEngine.Direction.DOJI)return "SIDWAY";
            if(direction==CandleForecastEngine.Direction.MIXED)return bull>0&&bear>0?"MIXED":"BUKTI ARAH BELUM CUKUP";
            return direction.name();
        }
        public boolean reached(){return touched;}
        boolean observe(Long source,long now,double mid){
            if(touched||!ForecastTargetTouch.eligible(generatedAt,expiresAt,source,now)||
                    !ForecastTargetTouch.reached(direction.name(),target,mid))return false;
            touched=true;return true;
        }
    }

    /** Tick arrivals latch all issued chart targets before the next UI render. */
    public boolean observeQuote(Long source,long now,double mid){boolean changed=false;for(Reading r:active.values())changed|=r.observe(source,now,mid);return changed;}

    public Reading current(CandleTimeframe tf,long now){Reading r=active.get(tf);return r!=null&&now>=r.generatedAt&&now<r.expiresAt?r:null;}
    public Reading update(MarketAlertEngine.Input in,CandleTimeframe tf,long now,double mid){
        return update(in,tf,now,mid,now);
    }
    public Reading update(MarketAlertEngine.Input in,CandleTimeframe tf,long now,double mid,long quoteAt){
        if(quoteAt<=0||quoteAt>now||now-quoteAt>15_000L)return null;
        if(!supports(tf)||!CandleForecastEngine.positive(mid)||in==null||in.candles==null||
                in.nowMs<=0||in.nowMs>now||now-in.nowMs>120_000L)return null;
        CandleEngine.Snapshot snap=in.candles.get(tf);
        if(snap==null||snap.timeframe!=tf||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||
                snap.lastResponseAtMs<=0||snap.lastResponseAtMs>now||now-snap.lastResponseAtMs>120_000L)return null;
        if(tf==CandleTimeframe.D1&&(snap.running==null||
                snap.running.openTimeMs>now||snap.running.closeTimeMs()<=now))return null;
        long session=tf==CandleTimeframe.D1?snap.running.openTimeMs:0L;
        Reading saved=active.get(tf);
        if(saved!=null&&saved.generatedAt<=now&&now<saved.expiresAt&&saved.session==session)return saved;
        CandleForecastEngine.Forecast f=CandleForecastEngine.chartForecast(in,tf,now);
        if(f==null)return null;
        IndicatorEngine.Result i=in.indicators.get(tf);
        SupplyDemandEngine.Result zones=in.zones==null?null:in.zones.get(tf);
        double target=tf==CandleTimeframe.D1?dailyTarget(f.direction,mid,i,snap,zones,f.targetOpen,now):
                CandleForecastEngine.horizonTechnicalTarget(f.direction,mid,i.atr14,i,zones,f.targetOpen,now,1d);
        long until=tf==CandleTimeframe.D1?snap.running.closeTimeMs():now+tf.durationMs;
        double fraction=tf==CandleTimeframe.D1?(until-now)/(double)tf.durationMs:1d;
        CandleForecastEngine.Direction opposite=f.direction==CandleForecastEngine.Direction.BULLISH?
                CandleForecastEngine.Direction.BEARISH:CandleForecastEngine.Direction.BULLISH;
        double candidate=CandleForecastEngine.technicalTarget(opposite,mid,i.atr14,i,zones,f.targetOpen,now);
        double start=conditionalStart(f.direction,mid,target,candidate,i.atr14,fraction);
        Reading result=new Reading(f.direction,mid,target,now,until,session,quoteAt,start,f.model,f.validationLabel,f.probabilityEstimate,AdaptiveDirectionAudit.predictions(snap,f.targetOpen,now),f.evidence,f.bullish,f.bearish);
        // If no scenario can be displayed, allow the next valid refresh to find one.
        if(Double.isFinite(target))active.put(tf,result);
        return result;
    }

    // Daily targets are distinct from the nearby technical target used by the
    // shorter forecasts, alerts and the current-trend line. Use only confirmed
    // D1 levels, and account for the real remaining daily session.
    private static double dailyTarget(CandleForecastEngine.Direction direction,double mid,
            IndicatorEngine.Result i,CandleEngine.Snapshot snap,SupplyDemandEngine.Result zones,long cutoff,long now){
        if(i==null||!CandleForecastEngine.positive(i.atr14)||snap.closed.isEmpty())return Double.NaN;
        boolean up=direction==CandleForecastEngine.Direction.BULLISH;
        if(!up&&direction!=CandleForecastEngine.Direction.BEARISH)return Double.NaN;
        List<Double> levels=new ArrayList<>(up?i.swingResistances:i.swingSupports);
        Candle prior=snap.closed.get(snap.closed.size()-1);
        if(prior!=null&&!prior.isOpen&&prior.timeframe==CandleTimeframe.D1&&prior.closeTimeMs()==cutoff&&
                prior.receivedAtMs<=now&&CandleEngine.isValid(prior,now)){
            double pivot=(prior.high+prior.low+prior.close)/3d;
            double range=prior.high-prior.low;
            levels.add(up?2*pivot-prior.low:2*pivot-prior.high);
            levels.add(up?pivot+range:pivot-range);
            levels.add(up?prior.high+2*(pivot-prior.low):prior.low-2*(prior.high-pivot));
        }
        if(zones!=null&&"D1".equals(zones.timeframe)&&zones.updatedAtMs>=cutoff&&zones.updatedAtMs<=now&&
                zones.validity!=null&&zones.validity.startsWith("VALID CLOSED OHLC")){
            for(SupplyDemandEngine.Zone z:zones.activeZones()){
                if(z.confirmedAtMs<=0||z.confirmedAtMs>cutoff||z.lower>=z.upper)continue;
                if(up&&z.type==SupplyDemandEngine.ZoneType.SUPPLY)levels.add(z.lower);
                if(!up&&z.type==SupplyDemandEngine.ZoneType.DEMAND)levels.add(z.upper);
            }
        }
        return dailyLevel(direction,mid,i.atr14,snap.running,now,levels);
    }

    // ATR is a historical range scale, not a guaranteed price or probability.
    // Pick a real level around 75% of remaining-session ATR scale, within a
    // bounded daily range. Reject nearby levels rather than calling them D1 targets.
    static double dailyLevel(CandleForecastEngine.Direction direction,double mid,double atr,
            Candle running,long now,Collection<Double> levels){
        boolean up=direction==CandleForecastEngine.Direction.BULLISH;
        if((!up&&direction!=CandleForecastEngine.Direction.BEARISH)||
                !CandleForecastEngine.positive(mid)||!CandleForecastEngine.positive(atr)||
                running==null||!running.isOpen||running.timeframe!=CandleTimeframe.D1||
                !CandleEngine.isValid(running,now)||running.receivedAtMs<running.openTimeMs||
                running.receivedAtMs>now||levels==null)return Double.NaN;
        double fraction=(running.closeTimeMs()-now)/(double)CandleTimeframe.D1.durationMs;
        if(fraction<=0||fraction>1)return Double.NaN;
        double scale=atr*Math.sqrt(fraction);
        double room=up?Math.min(mid,running.low)+1.25*atr-mid:
                mid-(Math.max(mid,running.high)-1.25*atr);
        double min=Math.max(.02,.35*scale),max=Math.min(scale,room);
        double ideal=.75*scale,best=Double.NaN,bestError=Double.POSITIVE_INFINITY;
        for(Double level:levels){
            if(!CandleForecastEngine.positive(level))continue;
            double rounded=Math.round(level*100d)/100d;
            double gap=up?rounded-mid:mid-rounded;
            if(gap<min||gap>max)continue;
            double error=Math.abs(gap-ideal);
            if(error<bestError||(error==bestError&&(up?rounded<best:rounded>best))){
                best=rounded;bestError=error;
            }
        }
        return best;
    }

    // A support/demand or resistance/supply retest is only a conditional
    // directional starting point, not the live reference or a claim of tick order.
    static double conditionalStart(CandleForecastEngine.Direction direction,double mid,double target,double candidate,double atr,double fraction){
        boolean up=direction==CandleForecastEngine.Direction.BULLISH;
        if((!up&&direction!=CandleForecastEngine.Direction.BEARISH)||!CandleForecastEngine.positive(mid)||
                !CandleForecastEngine.positive(target)||!CandleForecastEngine.positive(candidate)||
                !CandleForecastEngine.positive(atr)||!Double.isFinite(fraction)||fraction<=0||fraction>1)return Double.NaN;
        double scale=atr*Math.sqrt(fraction);
        double approach=up?mid-candidate:candidate-mid;
        double leg=up?target-candidate:candidate-target;
        if((up?target<=mid:target>=mid)||approach<.02||approach>.35*scale||
                leg<=0||approach+leg>1.35*scale)return Double.NaN;
        return candidate;
    }

    public double trendTarget(MarketAlertEngine.Input in,CandleTimeframe tf,long now,double mid,String trend){
        if(!supports(tf)||!CandleForecastEngine.positive(mid)||in==null||in.indicators==null||
                in.candles==null)return Double.NaN;
        CandleForecastEngine.Direction direction="bullish".equals(trend)?CandleForecastEngine.Direction.BULLISH:
                "bearish".equals(trend)?CandleForecastEngine.Direction.BEARISH:CandleForecastEngine.Direction.MIXED;
        if(direction==CandleForecastEngine.Direction.MIXED)return Double.NaN;
        IndicatorEngine.Result i=in.indicators.get(tf);
        CandleEngine.Snapshot s=in.candles.get(tf);
        if(i==null||s==null||s.closed.isEmpty()||!CandleForecastEngine.positive(i.atr14))return Double.NaN;
        return CandleForecastEngine.technicalTarget(direction,mid,i.atr14,i,in.zones==null?null:in.zones.get(tf),
                s.closed.get(s.closed.size()-1).closeTimeMs(),now);
    }
}
