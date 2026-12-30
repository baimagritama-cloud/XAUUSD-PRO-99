package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.alert.MarketAlertEngine;
import com.xauusdpro99.data.alert.MonitoringTrendContext;
import com.xauusdpro99.data.candle.*;
import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.pattern.CandlePatternEngine;
import com.xauusdpro99.data.structure.*;
import java.util.*;

/** Initial rule-based, prospective one-candle forecast. No probability or trade authorization. */
public final class CandleForecastEngine {
    public static final long MAX_DELAY_MS=30_000L;
    public static final String VERSION="RULE_V2_HORIZON";
    static final CandleTimeframe[] FRAMES={CandleTimeframe.M3,CandleTimeframe.M5,CandleTimeframe.M15};
    public enum Direction{BULLISH,BEARISH,DOJI,MIXED}
    public static final class Forecast{
        public final CandleTimeframe frame;
        public final long targetOpen,generatedAt;
        public final Direction direction;
        public final String evidence,model,validationLabel,probabilityEstimate;
        public final int bullish,bearish;
        public final double targetPrice;
        Forecast(CandleTimeframe frame,long targetOpen,long generatedAt,Direction direction,int bullish,int bearish,String evidence){
            this(frame,targetOpen,generatedAt,direction,bullish,bearish,evidence,Double.NaN);
        }
        public Forecast(CandleTimeframe frame,long targetOpen,long generatedAt,Direction direction,int bullish,int bearish,String evidence,double targetPrice){
            this(frame,targetOpen,generatedAt,direction,bullish,bearish,evidence,targetPrice,VERSION,"UJI 60%: DATA BELUM CUKUP","Prob. —");
        }
        Forecast(CandleTimeframe frame,long targetOpen,long generatedAt,Direction direction,int bullish,int bearish,String evidence,double targetPrice,String model,String validationLabel,String probabilityEstimate){
            this.targetPrice=targetPrice;this.model=model;this.validationLabel=validationLabel;this.probabilityEstimate=probabilityEstimate;
            this.frame=frame;this.targetOpen=targetOpen;this.generatedAt=generatedAt;this.direction=direction;
            this.bullish=bullish;this.bearish=bearish;this.evidence=evidence;
        }
        public long targetClose(){return targetOpen+frame.durationMs;}
    }
    private CandleForecastEngine(){}
    public static boolean supports(CandleTimeframe tf){return tf==CandleTimeframe.M3||tf==CandleTimeframe.M5||tf==CandleTimeframe.M15;}
    static boolean onTime(long start,long now){return start>0&&now>=start&&now-start<=MAX_DELAY_MS;}
    static boolean positive(Double v){return v!=null&&Double.isFinite(v)&&v>0;}
    static boolean percentage(Double v){return v!=null&&Double.isFinite(v)&&v>=0&&v<=100;}
    /** Actual label uses the next candle's own open/close; doji is body <=10% of its range. */
    public static Direction actual(Candle bar){
        double range=bar.high-bar.low,body=Math.abs(bar.close-bar.open);
        if(range==0||body<=range*.10)return Direction.DOJI;
        return bar.close>bar.open?Direction.BULLISH:Direction.BEARISH;
    }
    private static int sign(Direction d){return d==Direction.BULLISH?1:d==Direction.BEARISH?-1:0;}
    public static List<Forecast> evaluate(MarketAlertEngine.Input in,long now,boolean live){
        if(!live||in==null||in.candles==null||in.indicators==null||in.structures==null||
                in.nowMs<=0||now<in.nowMs||now-in.nowMs>MAX_DELAY_MS)return Collections.emptyList();
        List<Forecast> out=new ArrayList<>();
        for(CandleTimeframe tf:FRAMES){Forecast f=forecast(in,tf,now);if(f!=null)out.add(f);}
        return Collections.unmodifiableList(out);
    }
    static Forecast forecast(MarketAlertEngine.Input in,CandleTimeframe tf,long now){
        if(!supports(tf))return null;
        return evaluateFrame(in,tf,now,false);
    }
    // Separate caller and timing rules for visual cards; no change to notification publication.
    static Forecast chartForecast(MarketAlertEngine.Input in,CandleTimeframe tf,long now){
        if(!ChartTimeframeForecast.supports(tf)||in==null||in.candles==null||in.indicators==null||
                in.structures==null||in.nowMs<=0||now<in.nowMs||now-in.nowMs>120_000L)return null;
        return evaluateFrame(in,tf,now,true);
    }
    /** Audit-only extension of the existing direction rules. Not a published chart,
     * notification, trade decision or a claim that a production forecast exists.
     * Require the exact next-candle window even for the larger frames. */
    static Forecast auditNextClose(MarketAlertEngine.Input in,CandleTimeframe tf,long now){
        if(tf==null||tf==CandleTimeframe.W1||in==null||in.candles==null||in.indicators==null||
                in.structures==null||in.nowMs<=0||now<in.nowMs||now-in.nowMs>MAX_DELAY_MS)return null;
        CandleEngine.Snapshot snap=in.candles.get(tf);
        if(snap==null||snap.closed.isEmpty()||!onTime(snap.closed.get(snap.closed.size()-1).closeTimeMs(),now))return null;
        Forecast f=evaluateFrame(in,tf,now,true,true);
        if(f==null||!onTime(f.targetOpen,now))return null;
        return new Forecast(tf,f.targetOpen,f.generatedAt,f.direction,f.bullish,f.bearish,
                f.evidence,Double.NaN,"AUDIT_NEXT_CLOSE_V1_"+f.model,f.validationLabel,f.probabilityEstimate);
    }
    private static Forecast evaluateFrame(MarketAlertEngine.Input in,CandleTimeframe tf,long now,boolean chart){
        return evaluateFrame(in,tf,now,chart,false);
    }
    static Forecast m5HorizonDirection(MarketAlertEngine.Input in,long now){
        if(in==null||in.candles==null||in.indicators==null||in.structures==null||in.nowMs<=0||in.nowMs>now||now-in.nowMs>120_000L)return null;
        return evaluateFrame(in,CandleTimeframe.M5,now,true,false,false);
    }
    private static Forecast evaluateFrame(MarketAlertEngine.Input in,CandleTimeframe tf,long now,boolean chart,boolean auditOnly){
        return evaluateFrame(in,tf,now,chart,auditOnly,true);
    }
    private static Forecast evaluateFrame(MarketAlertEngine.Input in,CandleTimeframe tf,long now,boolean chart,boolean auditOnly,boolean calibrateNextClose){
        CandleEngine.Snapshot snap=in.candles.get(tf);
        IndicatorEngine.Result i=in.indicators.get(tf);MarketStructureEngine.Result m=in.structures.get(tf);
        if(snap==null||snap.timeframe!=tf||snap.sourceStatus!=CandleEngine.SourceStatus.LIVE||snap.closed.size()<50||
            i==null||m==null||!tf.name().equals(i.timeframe)||!tf.name().equals(m.timeframe)||
            (i.validity!=IndicatorEngine.Validity.LIVE&&i.validity!=IndicatorEngine.Validity.NOT_ENOUGH_DATA)||
            m.validity==null||!m.validity.startsWith("VALID CLOSED OHLC")||
            !positive(i.ema20)||!positive(i.ema50)||!positive(i.atr14)||!positive(i.momentum14)||
            !percentage(i.adx14)||!percentage(i.plusDi14)||!percentage(i.minusDi14)||!percentage(i.rsi14))return null;

        // Only completed bars from the already-validated snapshot. Never read snap.running or the target bar.
        List<Candle> bars=snap.closed;
        Candle last=null;
        for(Candle bar:bars){
            if(bar==null||bar.isOpen||bar.timeframe!=tf||!CandleEngine.isValid(bar,now)||
                !bar.isClosedAt(now)||(last!=null&&bar.openTimeMs<=last.openTimeMs))return null;
            last=bar;
        }
        int n=bars.size();
        long target=last.closeTimeMs();
        boolean frameTime=chart?chartCloseIsCurrent(snap,tf,target,now):onTime(target,now);
        if(!frameTime||snap.lastResponseAtMs<target||snap.lastResponseAtMs>now||
            i.closedBars!=n||m.closedBars!=n||i.updatedAtMs<target||i.updatedAtMs>now||
            m.updatedAtMs<target||m.updatedAtMs>now)return null;
        for(int j=n-2;j<n;j++){
            long gap=bars.get(j).openTimeMs-bars.get(j-1).openTimeMs;
            // Native daily bars may skip non-trading days. Do not synthesize replacement candles.
            if(chart&&tf==CandleTimeframe.D1){if(gap<tf.durationMs||gap>4*tf.durationMs)return null;}
            else if(gap!=tf.durationMs)return null;
        }

        int body=0,doji=0;
        for(int j=n-3;j<n;j++){
            Direction d=actual(bars.get(j));body+=sign(d);if(d==Direction.DOJI)doji++;
        }
        int ohlc=Math.abs(body)>=2?Integer.signum(body):0;
        int ema=0;
        if(i.adx14>=20){
            if(i.ema20>i.ema50&&last.close>i.ema20&&i.plusDi14>i.minusDi14)ema=1;
            if(i.ema20<i.ema50&&last.close<i.ema20&&i.minusDi14>i.plusDi14)ema=-1;
        }
        int momentum=i.rsi14>55&&i.momentum14>100?1:i.rsi14<45&&i.momentum14<100?-1:0;
        int structure=m.trend==MarketStructureEngine.Trend.BULLISH&&!MarketStructureEngine.transitionOpposes(m.transition,true)?1:
                m.trend==MarketStructureEngine.Trend.BEARISH&&!MarketStructureEngine.transitionOpposes(m.transition,false)?-1:0;
        int pattern=patternVote(in,tf,target);
        int zone=zoneVote(in,tf,last,i.atr14,target,now);
        // A chart card must use higher-timeframe context, never vote twice
        // for its own frame. The independent M3/M5/M15 notification context
        // retains H1/H4.
        CandleTimeframe first=CandleTimeframe.H1,second=CandleTimeframe.H4;
        if(chart&&tf==CandleTimeframe.H1){first=CandleTimeframe.H4;second=CandleTimeframe.D1;}
        if(chart&&tf==CandleTimeframe.H4){first=CandleTimeframe.D1;second=CandleTimeframe.W1;}
        if(chart&&tf==CandleTimeframe.D1){first=CandleTimeframe.W1;second=null;}
        if(auditOnly&&(tf==CandleTimeframe.H8||tf==CandleTimeframe.H12)){first=CandleTimeframe.D1;second=CandleTimeframe.W1;}
        int h1=higher(in,first,target,now),h4=second==null?0:higher(in,second,target,now);
        int higher=second==null?h1:h1!=0&&h1==h4?h1:0;
        int[] votes={ohlc,ema,momentum,structure,pattern,zone,higher};
        String[] names={"OHLC 3 candle","ema/ADX/DI","RSI/momentum","struktur","pola candle","suplai/demand",first.name()+(second==null?"":"/"+second.name())};
        int bull=0,bear=0;
        StringBuilder notes=new StringBuilder();
        for(int j=0;j<votes.length;j++){
            if(votes[j]>0)bull++;else if(votes[j]<0)bear++;
            if(votes[j]!=0){if(notes.length()>0)notes.append("; ");notes.append(names[j]).append(votes[j]>0?" bullish":" bearish");}
        }
        Direction direction=choose(bull,bear,ohlc,ema,structure,doji,i.adx14,m.trend);
        CausalForecastCalibration.Result calibration=calibrateNextClose?CausalForecastCalibration.evaluate(snap,now):CausalForecastCalibration.insufficient();
        String model=VERSION;
        if(calibration.qualified){direction=calibration.direction>0?Direction.BULLISH:Direction.BEARISH;model="CAL_V1_WALK_FORWARD";}
        if(notes.length()==0)notes.append("Bukti arah belum cukup");
        notes.append("; ").append(first.name()).append(" ").append(h1>0?"bullish":h1<0?"bearish":"belum terkonfirmasi");
        if(second!=null)notes.append(", ").append(second.name()).append(" ").append(h4>0?"bullish":h4<0?"bearish":"belum terkonfirmasi");
        if(direction==Direction.DOJI)notes.append("; dua atau lebih doji dan ADX lemah");
        if(direction==Direction.MIXED)notes.append("; tidak memberi prediksi arah");
        // A prospective one-candle target is distinct from nearest support/resistance.
        // Real technical levels only, scaled by time remaining after the lock.
        double remaining=(target+tf.durationMs-now)/(double)tf.durationMs;
        double technicalTarget=chart?Double.NaN:horizonTechnicalTarget(direction,last.close,i.atr14,i,
                in.zones==null?null:in.zones.get(tf),target,now,remaining);
        String probability=calibration.probability(direction.name());
        notes.append("; ").append(calibration.label()).append("; model ").append(model).append("; ").append(probability);
        return new Forecast(tf,target,now,direction,bull,bear,notes.toString(),technicalTarget,model,calibration.label(),probability);
    }
    /** A target is an observed nearby level, never an invented ATR price or guaranteed close. */
    private static boolean chartCloseIsCurrent(CandleEngine.Snapshot snap,CandleTimeframe tf,long close,long now){
        if(close<=0||close>now)return false;
        if(tf!=CandleTimeframe.D1)return now-close<tf.durationMs;
        return snap.running!=null&&snap.running.openTimeMs>=close&&snap.running.openTimeMs-close<=4*tf.durationMs&&
                snap.running.openTimeMs<=now&&now<snap.running.closeTimeMs();
    }
    static double technicalTarget(Direction direction,double close,double atr,IndicatorEngine.Result i,SupplyDemandEngine.Result zones,long cutoff,long now){
        if(direction!=Direction.BULLISH&&direction!=Direction.BEARISH)return Double.NaN;
        return nearestTechnicalTarget(direction,close,atr,technicalLevels(direction,i,zones,cutoff,now));
    }
    static double horizonTechnicalTarget(Direction direction,double close,double atr,IndicatorEngine.Result i,SupplyDemandEngine.Result zones,long cutoff,long now,double fraction){
        if(direction!=Direction.BULLISH&&direction!=Direction.BEARISH)return Double.NaN;
        return horizonLevel(direction,close,atr,fraction,technicalLevels(direction,i,zones,cutoff,now));
    }
    private static List<Double> technicalLevels(Direction direction,IndicatorEngine.Result i,SupplyDemandEngine.Result zones,long cutoff,long now){
        List<Double> levels=new ArrayList<>(direction==Direction.BULLISH?i.swingResistances:i.swingSupports);
        if(zones!=null&&zones.updatedAtMs>=cutoff&&zones.updatedAtMs<=now&&zones.validity!=null&&zones.validity.startsWith("VALID CLOSED OHLC")){
            for(SupplyDemandEngine.Zone z:zones.activeZones())if(z.confirmedAtMs>0&&z.confirmedAtMs<=cutoff&&z.lower<z.upper){
                if(direction==Direction.BULLISH&&z.type==SupplyDemandEngine.ZoneType.SUPPLY)levels.add(z.lower);
                if(direction==Direction.BEARISH&&z.type==SupplyDemandEngine.ZoneType.DEMAND)levels.add(z.upper);
            }
        }
        return levels;
    }
    // Real technical levels around a horizon-appropriate fraction of ATR.
    // No near-level fallback labelled as a full-horizon target.
    static double horizonLevel(Direction direction,double close,double atr,double fraction,Collection<Double> levels){
        return ForecastHorizonLevel.select(sign(direction),close,atr,fraction,levels);
    }
    static double nearestTechnicalTarget(Direction direction,double close,double atr,Collection<Double> levels){
        if((direction!=Direction.BULLISH&&direction!=Direction.BEARISH)||!positive(close)||!positive(atr)||levels==null)return Double.NaN;
        double best=Double.NaN,minimum=Math.max(.02,atr*.05);
        for(Double level:levels){
            if(!positive(level))continue;
            double rounded=Math.round(level*100d)/100d;
            double distance=direction==Direction.BULLISH?rounded-close:close-rounded;
            if(distance<minimum||distance>atr)continue;
            if(!Double.isFinite(best)||(direction==Direction.BULLISH?rounded<best:rounded>best))best=rounded;
        }
        return best;
    }
    /** Checked again before bell and speech. An reached, stale or crossed target is never narrated. */
    public static boolean voiceTargetValid(Forecast f,Double bid,Double ask,Double spread,long now){
        if(f==null||!supports(f.frame)||!positive(f.targetPrice)||
            (f.direction!=Direction.BULLISH&&f.direction!=Direction.BEARISH)||
            !onTime(f.targetOpen,now)||now<f.generatedAt||now>=f.targetClose()||
            !positive(bid)||!positive(ask)||ask<bid)return false;
        double cost=ask-bid;
        if(spread!=null){if(!Double.isFinite(spread)||spread<0)return false;cost=Math.max(cost,spread);}
        return f.direction==Direction.BULLISH?f.targetPrice-ask>cost:bid-f.targetPrice>cost;
    }
    static Direction choose(int bull,int bear,int ohlc,int ema,int structure,int doji,double adx,MarketStructureEngine.Trend trend){
        if(bull>=3&&bull-bear>=2&&(ohlc==1||ema==1||structure==1))return Direction.BULLISH;
        if(bear>=3&&bear-bull>=2&&(ohlc==-1||ema==-1||structure==-1))return Direction.BEARISH;
        if(bull<=1&&bear<=1&&doji>=2&&adx<20&&trend==MarketStructureEngine.Trend.CONSOLIDATION)return Direction.DOJI;
        return Direction.MIXED;
    }
    private static int higher(MarketAlertEngine.Input in,CandleTimeframe tf,long cutoff,long now){
        CandleEngine.Snapshot snap=in.candles.get(tf);
        if(snap==null||snap.closed.isEmpty()||snap.closed.get(snap.closed.size()-1).closeTimeMs()>cutoff)return 0;
        String label=MonitoringTrendContext.label(in,tf,now);
        return "bullish".equals(label)?1:"bearish".equals(label)?-1:0;
    }
    private static int patternVote(MarketAlertEngine.Input in,CandleTimeframe tf,long cutoff){
        if(in.patterns==null||!CandlePatternEngine.supportsTimeframe(tf))return 0;
        List<CandlePatternEngine.Pattern> list=in.patterns.get(tf);
        if(list==null)return 0;
        boolean up=false,down=false;
        for(CandlePatternEngine.Pattern p:list){
            if(p==null||!tf.name().equals(p.timeframe)||p.timestampMs!=cutoff||
                p.confirmationTimestampMs>cutoff||
                (p.status!=CandlePatternEngine.Status.LOCATION_CONFIRMED&&p.status!=CandlePatternEngine.Status.ENTRY_CONFIRMED))continue;
            up|=p.direction==CandlePatternEngine.Direction.BULLISH;
            down|=p.direction==CandlePatternEngine.Direction.BEARISH;
        }
        return up==down?0:up?1:-1;
    }
    private static int zoneVote(MarketAlertEngine.Input in,CandleTimeframe tf,Candle last,double atr,long cutoff,long now){
        if(in.zones==null)return 0;
        SupplyDemandEngine.Result r=in.zones.get(tf);
        if(r==null||!tf.name().equals(r.timeframe)||r.updatedAtMs<cutoff||r.updatedAtMs>now||
                r.validity==null||!r.validity.startsWith("VALID CLOSED OHLC"))return 0;
        double body=Math.abs(last.close-last.open),lower=Math.min(last.open,last.close)-last.low,upper=last.high-Math.max(last.open,last.close);
        boolean bull=false,bear=false;double tolerance=atr*.05;
        for(SupplyDemandEngine.Zone z:r.activeZones()){
            if(z.confirmedAtMs<=0||z.confirmedAtMs>last.openTimeMs||z.lower>=z.upper)continue;
            if(last.high<z.lower-tolerance||last.low>z.upper+tolerance)continue;
            if(z.type==SupplyDemandEngine.ZoneType.DEMAND&&last.close>z.upper&&lower>body&&last.close>last.open)bull=true;
            if(z.type==SupplyDemandEngine.ZoneType.SUPPLY&&last.close<z.lower&&upper>body&&last.close<last.open)bear=true;
        }
        return bull==bear?0:bull?1:-1;
    }
}


