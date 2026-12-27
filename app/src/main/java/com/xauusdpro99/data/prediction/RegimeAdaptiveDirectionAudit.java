package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.util.*;

/**
 * Fixed regime-specific challengers selected only by already settled, same-regime
 * paired evidence. Closed-candle retrospective analysis only: even a passing
 * gate cannot change LIVE forecasts, alerts, targets, or trading eligibility.
 */
public final class RegimeAdaptiveDirectionAudit {
    private static final int LONG_WINDOW=36, TRAIN_WINDOW=360, MAX_BARS=2400, MAX_ORIGINS=180;
    /** Fixed independent context cohort by timeframe; never silently fall back within a timeframe. */
    public static int featureWindow(CandleTimeframe tf){
        return tf==CandleTimeframe.H1||tf==CandleTimeframe.H4?18:tf==CandleTimeframe.H8?12:tf==CandleTimeframe.H12?8:LONG_WINDOW;
    }
    private static final int MIN_SELECT=20, MIN_PROBABILITY=20;
    private RegimeAdaptiveDirectionAudit(){}
    public static final String ARCHIVE_SCOPE="RETROSPEKTIF NEXT-CLOSE";
    public static final String HOURLY_SCOPE="RISET H1 HORIZON BERGULIR (BUKAN SESI D1)";
    public static final String W1_WITHHELD="Kalender sesi W1 belum terverifikasi; tidak mengasumsikan kelengkapan minggu.";

    /** Observation's origin index refers to Report.rows. Selection and probability
     * are frozen before the outcome is examined. probability = prior same-regime,
     * same-model, same-direction hit frequency, not a calibrated trade probability.
     */
    public static final class Observation {
        public final long issue,expiry,settled,settledReceipt;
        public final MarketRegimeEngine.Regime regime;
        public final Candle origin,outcome;
        public final int persistence,direction,actual,model,trainingN,horizon,originIndex,selectionN;
        public final double probability,atrReference;
        public final boolean receiptLate;
        private Observation(Candle origin,Candle outcome,MarketRegimeEngine.Regime regime,int persistence,
                int direction,int actual,int model,int trainingN,double probability,boolean receiptLate,
                int horizon,int originIndex,int selectionN,double atrReference){
            this.origin=origin;this.outcome=outcome;this.regime=regime;
            issue=origin.closeTimeMs();expiry=outcome.closeTimeMs();
            settled=expiry;settledReceipt=outcome.receivedAtMs;
            this.persistence=persistence;this.direction=direction;this.actual=actual;
            this.model=model;this.trainingN=trainingN;this.probability=probability;
            this.receiptLate=receiptLate;this.horizon=horizon;this.originIndex=originIndex;
            this.selectionN=selectionN;this.atrReference=atrReference;
        }
    }
    private static final class Cohort {
        int eligible,directional,hits,paired,pairedHits,pairedBaselineHits,wins,losses;
        void add(Observation o){
            eligible++;
            if(o.direction==0)return;
            directional++;if(o.direction==o.actual)hits++;
            if(o.persistence==0)return;
            paired++;boolean a=o.direction==o.actual,b=o.persistence==o.actual;
            if(a)pairedHits++;if(b)pairedBaselineHits++;
            if(a&&!b)wins++;if(b&&!a)losses++;
        }
        boolean passes(){
            return CausalForecastCalibration.passes(pairedHits,paired,pairedBaselineHits)
                    &&wins>losses&&directional*2L>=eligible;
        }
        String render(){
            return "cakupan "+rate(directional,eligible)+" | arah "+rate(hits,directional)
                +" | pasangan "+paired+" | adaptif "+rate(pairedHits,paired)
                +" | candle lalu "+rate(pairedBaselineHits,paired)
                +" | menang/kalah "+wins+"/"+losses;
        }
    }
    public static final class Report {
        public final CandleTimeframe timeframe;
        public final int horizon,featureWindow;
        public final String scope,withheldReason;
        public final List<Candle> rows;
        public final List<Observation> observations;
        private final EnumMap<MarketRegimeEngine.Regime,Cohort> byRegime=new EnumMap<>(MarketRegimeEngine.Regime.class);
        private final Cohort total=new Cohort();
        public final int eligible,directional,hits,paired,pairedHits,pairedBaselineHits,wins,losses,gapSkipped,featureSkipped,lateReceipts;
        private Report(CandleTimeframe tf,int horizon,String scope,String reason,List<Candle> rows,
                       List<Observation> observations,int gaps,int features){
            timeframe=tf;this.horizon=horizon;featureWindow=featureWindow(tf);this.scope=scope;withheldReason=reason;
            this.rows=rows;this.observations=Collections.unmodifiableList(new ArrayList<>(observations));
            int late=0;for(Observation o:this.observations){
                total.add(o);byRegime.computeIfAbsent(o.regime,k->new Cohort()).add(o);
                if(o.receiptLate)late++;
            }
            eligible=total.eligible;directional=total.directional;hits=total.hits;paired=total.paired;
            pairedHits=total.pairedHits;pairedBaselineHits=total.pairedBaselineHits;
            wins=total.wins;losses=total.losses;gapSkipped=gaps;featureSkipped=features;lateReceipts=late;
        }
        public boolean researchGatePassed(){return withheldReason.isEmpty()&&total.passes();}
        public List<Candle> prefix(Observation o){
            if(o==null||o.originIndex<0||o.originIndex>=rows.size()||rows.get(o.originIndex)!=o.origin)
                return Collections.emptyList();
            return Collections.unmodifiableList(rows.subList(0,o.originIndex+1));
        }
        public String render(){
            String label=scope+" "+timeframe+(HOURLY_SCOPE.equals(scope)?" +"+horizon+" jam":"")+" | window="+featureWindow;
            if(!withheldReason.isEmpty())return label+" | DITAHAN: "+withheldReason+"\n";
            StringBuilder out=new StringBuilder(label+" | SHADOW\n"+total.render()
                +" | gap="+gapSkipped+" | fitur kurang="+featureSkipped+" | receipt terlambat="+lateReceipts+"\n");
            for(MarketRegimeEngine.Regime regime:MarketRegimeEngine.Regime.values()){
                if(regime==MarketRegimeEngine.Regime.UNAVAILABLE)continue;
                Cohort c=byRegime.get(regime);
                out.append(regime).append(" | ").append(c==null?"n=0":c.render()).append('\n');
            }
            return out.append(researchGatePassed()?"LOLOS GERBANG RETROSPEKTIF":"BELUM LOLOS / DATA BELUM CUKUP")
                .append(" | baseline candle terakhir, bukan mesin LIVE; tetap SHADOW\n").toString();
        }
    }
    private static String rate(int h,int n){
        return n==0?"— (0/0)":String.format(Locale.US,"%.1f%% (%d/%d)",100d*h/n,h,n);
    }
    private static boolean sourceValid(Candle c,CandleTimeframe tf){
        if(tf.nativeSupported)return "BiQuote OHLC REST".equals(c.source)||"BiQuote OHLC SQLite".equals(c.source);
        if(tf.isAggregatedFromM1())return "AGGREGATED dari BiQuote M1".equals(c.source)||HistoricalDirectionTransfer.DERIVED.equals(c.source);
        if(tf.isAggregatedFromH4())return "AGGREGATED dari BiQuote H4".equals(c.source)||HistoricalDirectionTransfer.DERIVED.equals(c.source);
        return false;
    }
    private static boolean valid(Candle c,CandleTimeframe tf,long asOf){
        return c!=null&&c.timeframe==tf&&!c.isOpen&&CandleEngine.isValid(c,asOf)
            &&sourceValid(c,tf)&&c.receivedAtMs>=c.closeTimeMs()&&c.receivedAtMs<=asOf;
    }
    private static boolean adjacent(Candle a,Candle b){
        return HistoricalDirectionTransfer.adjacent(a,b); // exact span or documented UTC D1 Fri→Sun; not a session calendar
    }
    private static boolean contiguous(List<Candle> bars,int begin,int end){
        for(int j=begin;j<end;j++)if(!adjacent(bars.get(j),bars.get(j+1)))return false;
        return true;
    }
    private static int actual(Candle c){
        double range=c.high-c.low,body=c.close-c.open;
        return range<=0||Math.abs(body)<=range*.1?0:body>0?1:-1;
    }
    private static int sign(double x,double min){return x>min?1:x<-min?-1:0;}
    private static final class State {
        final MarketRegimeEngine.Regime regime;final int primary,secondary;final long latestReceipt;final double atrReference;
        State(MarketRegimeEngine.Regime regime,int a,int b,long receipt,double atrReference){
            this.regime=regime;primary=a;secondary=b;latestReceipt=receipt;this.atrReference=atrReference;
        }
        int at(int m){return m==0?primary:secondary;}
    }
    /** Short-window context is a fixed independent research cohort, with
     * shorter observed-bar spans for H1/H4/H8/H12; no gap-filling or adaptive
     * window fallback. All target paths still require actual contiguous bars. */
    private static MarketRegimeEngine.Regime shortRegime(List<Candle> b,int i,int window){
        int base=window*2/3,trend=Math.max(3,window/3),recent=Math.max(2,window/4);
        double[] ranges=new double[base];
        for(int j=0;j<base;j++){Candle c=b.get(i-window+1+j);ranges[j]=c.high-c.low;}
        Arrays.sort(ranges);double median=(ranges[(base-1)/2]+ranges[base/2])*.5;
        if(!Double.isFinite(median)||median<=.02)return MarketRegimeEngine.Regime.UNAVAILABLE;
        double recentRange=0,walk=0;
        for(int j=i-recent+1;j<=i;j++)recentRange+=b.get(j).high-b.get(j).low;
        for(int j=i-trend+1;j<=i;j++)walk+=Math.abs(b.get(j).close-b.get(j-1).close);
        double displacement=(b.get(i).close-b.get(i-trend).close)/median;
        double efficiency=walk>0?Math.abs(displacement*median)/walk:0;
        double ratio=recentRange/(recent*median);
        if(!Double.isFinite(displacement)||!Double.isFinite(efficiency)||!Double.isFinite(ratio))
            return MarketRegimeEngine.Regime.UNAVAILABLE;
        if(ratio>=2.5)return MarketRegimeEngine.Regime.EXTREME_VOLATILITY;
        if(efficiency>=.60&&Math.abs(displacement)>=1.25)
            return displacement>0?MarketRegimeEngine.Regime.TREND_UP:MarketRegimeEngine.Regime.TREND_DOWN;
        if(efficiency<=.35&&Math.abs(displacement)<=1.25)return MarketRegimeEngine.Regime.SIDEWAYS;
        return MarketRegimeEngine.Regime.TRANSITION;
    }
    /** Independent hypotheses. All comparisons are dimensionless relative to
     * the prior ranges, not price magnitudes or future movements.
     */
    private static State state(List<Candle> b,CandleTimeframe tf,int i,long asOf){
        int window=featureWindow(tf),history=Math.min(12,window-1),mom=Math.min(3,window/3);
        if(i<window-1||!contiguous(b,i-window+1,i))return null;
        MarketRegimeEngine.Regime regime=window==LONG_WINDOW?MarketRegimeEngine.evaluatePrefix(b,tf,i+1,asOf).regime:
                shortRegime(b,i,window);
        if(regime==MarketRegimeEngine.Regime.UNAVAILABLE)return null;
        Candle c=b.get(i);double scale=0,mean=0,hh=Double.NEGATIVE_INFINITY,ll=Double.POSITIVE_INFINITY;
        double recentHigh=Double.NEGATIVE_INFINITY,recentLow=Double.POSITIVE_INFINITY;
        long receipt=0;
        for(int j=i-window+1;j<=i;j++){
            Candle x=b.get(j);receipt=Math.max(receipt,x.receivedAtMs);
            if(j>=i-history&&j<i){scale+=x.high-x.low;mean+=x.close;}
            if(j>=i-Math.min(5,history)&&j<i){hh=Math.max(hh,x.high);ll=Math.min(ll,x.low);}
            if(j>=i-mom&&j<i){recentHigh=Math.max(recentHigh,x.high);recentLow=Math.min(recentLow,x.low);}
        }
        scale/=history;mean/=history;
        if(!Double.isFinite(scale)||scale<=.02)return null;
        int momentum=sign((c.close-b.get(i-mom).close)/scale,.35);
        int priorTrend=sign((b.get(i-mom).close-b.get(i-history).close)/scale,.75);
        int deviation=sign((c.close-mean)/scale,.35);
        double body=(c.close-c.open)/scale;
        double wick=((Math.min(c.open,c.close)-c.low)-(c.high-Math.max(c.open,c.close)))/scale;
        int wickDirection=sign(wick,.35);
        int primary=0,secondary=0;
        switch(regime){
            case TREND_UP:case TREND_DOWN:
                int trend=regime==MarketRegimeEngine.Regime.TREND_UP?1:-1;
                primary=trend;
                secondary=momentum==trend&&sign(body,.12)==trend?trend:0;
                break;
            case SIDEWAYS:
                primary=-deviation;
                secondary=c.close>mean&&wickDirection<0?-1:c.close<mean&&wickDirection>0?1:0;
                break;
            case TRANSITION:
                primary=priorTrend!=0&&momentum==-priorTrend?momentum:0;
                secondary=priorTrend>0&&c.close<recentLow&&body<-.25?-1:
                    priorTrend<0&&c.close>recentHigh&&body>.25?1:0;
                break;
            case EXTREME_VOLATILITY:
                primary=c.close>hh&&body>.35?1:c.close<ll&&body<-.35?-1:0;
                secondary=c.high>hh&&c.close<hh&&wickDirection<0?-1:
                    c.low<ll&&c.close>ll&&wickDirection>0?1:0;
                break;
            default:break;
        }
        // Hourly uses the same frozen 14-TR ATR definition as D1HourlyForecastEngine.
        // H8/H12 short context does not borrow additional disjoint bars for ATR.
        double atr=Double.NaN;
        if(window>=15){
            atr=0;
            for(int j=i-13;j<=i;j++){
                Candle x=b.get(j);double prev=b.get(j-1).close;
                atr+=Math.max(x.high-x.low,Math.max(Math.abs(x.high-prev),Math.abs(x.low-prev)));
            }
            atr/=14d;
            if(!Double.isFinite(atr)||atr<=.02)return null;
        }
        return new State(regime,primary,secondary,receipt,atr);
    }
    private static Report withheld(CandleTimeframe tf,int horizon,String scope,String reason,List<Candle> rows){
        return new Report(tf,horizon,scope,reason,rows,Collections.emptyList(),0,0);
    }
    private static List<Candle> validate(CandleTimeframe tf,List<Candle> bars,long asOf){
        if(tf==null||tf==CandleTimeframe.W1||bars==null||asOf<=0||bars.size()>MAX_BARS)return null;
        long last=0;
        for(Candle c:bars){
            if(!valid(c,tf,asOf)||c.openTimeMs<=last)return null;
            last=c.openTimeMs;
        }
        return Collections.unmodifiableList(new ArrayList<>(bars));
    }
    private static State[] states(List<Candle> rows,CandleTimeframe tf,long asOf){
        State[] out=new State[rows.size()];
        for(int i=featureWindow(tf)-1;i<out.length;i++){
            if(Thread.currentThread().isInterrupted())throw new IllegalStateException("Audit interrupted");
            out[i]=state(rows,tf,i,asOf);
        }
        return out;
    }
    private static int label(Candle c,State origin,boolean hourly){
        return hourly?sign(c.close-c.open,.15*origin.atrReference):actual(c);
    }
    private static boolean[] targetEligibility(List<Candle> rows,int horizon){
        boolean[] eligible=new boolean[rows.size()];
        for(int i=rows.isEmpty()?0:featureWindow(rows.get(0).timeframe)-1;i+horizon+1<rows.size();i++)
            eligible[i]=contiguous(rows,i,i+horizon+1);
        return eligible;
    }
    private static final class Selection {
        final int model,direction,n,paired;final double probability;final boolean late;
        Selection(int model,int direction,int n,int hits,int paired,boolean late){
            this.model=model;this.direction=direction;this.n=n;this.paired=paired;this.late=late;
            probability=n>=MIN_PROBABILITY?(double)hits/n:Double.NaN;
        }
    }
    private static boolean settledBefore(List<Candle> rows,State[] states,int j,int i,int horizon,long issued,boolean strict){
        Candle result=rows.get(j+horizon+1);
        if(result.closeTimeMs()>rows.get(i).closeTimeMs())return false;
        // Strict receipt-locked forecast only credits historical training features that
        // were available at their simulated origin (and outcomes available by issuance).
        return !strict||states[j].latestReceipt<=rows.get(j).closeTimeMs()&&result.receivedAtMs<=issued;
    }
    private static Selection select(List<Candle> rows,State[] states,boolean[] eligible,int i,int horizon,
                                    boolean hourly,long issued,boolean strict){
        State s=states[i];long issue=rows.get(i).closeTimeMs();int paired=0,primaryHits=0,secondaryHits=0;
        boolean late=s.latestReceipt>issue;
        // Select using common past directional observations only; labels settle by current origin.
        for(int j=Math.max(featureWindow(rows.get(i).timeframe)-1,i-TRAIN_WINDOW);j+horizon+1<=i;j++){
            State p=states[j];
            if(!eligible[j]||p==null||p.regime!=s.regime||p.primary==0||p.secondary==0||
                    !settledBefore(rows,states,j,i,horizon,issued,strict))continue;
            Candle result=rows.get(j+horizon+1);
            late|=p.latestReceipt>issue||result.receivedAtMs>issue;
            int a=label(result,p,hourly);
            paired++;if(p.primary==a)primaryHits++;if(p.secondary==a)secondaryHits++;
        }
        int model=s.primary==0?(s.secondary==0?-1:1):
            s.secondary!=0&&paired>=MIN_SELECT&&secondaryHits>primaryHits?1:0;
        int direction=model<0?0:s.at(model),n=0,hits=0;
        if(direction!=0){
            for(int j=Math.max(featureWindow(rows.get(i).timeframe)-1,i-TRAIN_WINDOW);j+horizon+1<=i;j++){
                State p=states[j];
                if(!eligible[j]||p==null||p.regime!=s.regime||p.at(model)!=direction||
                        !settledBefore(rows,states,j,i,horizon,issued,strict))continue;
                Candle result=rows.get(j+horizon+1);
                late|=p.latestReceipt>issue||result.receivedAtMs>issue;
                n++;if(label(result,p,hourly)==direction)hits++;
            }
        }
        return new Selection(model,direction,n,hits,paired,late);
    }
    private static Report evaluateHorizon(CandleTimeframe tf,List<Candle> rows,State[] states,int horizon,String scope){
        // An explicit contiguous path is mandatory, including each rolling H1 interval.
        boolean[] eligible=targetEligibility(rows,horizon);
        boolean hourly=HOURLY_SCOPE.equals(scope);
        List<Observation> out=new ArrayList<>();int gaps=0,features=0;
        for(int i=Math.max(featureWindow(tf)-1,rows.size()-horizon-1-MAX_ORIGINS);i+horizon+1<rows.size();i++){
            if(Thread.currentThread().isInterrupted())throw new IllegalStateException("Audit interrupted");
            State s=states[i];if(s==null){features++;continue;}
            if(!eligible[i]){gaps++;continue;}
            Candle origin=rows.get(i),outcome=rows.get(i+horizon+1);
            Selection forecast=select(rows,states,eligible,i,horizon,hourly,origin.closeTimeMs(),false);
            out.add(new Observation(origin,outcome,s.regime,label(origin,s,hourly),forecast.direction,
                label(outcome,s,hourly),forecast.model,forecast.n,forecast.probability,forecast.late,horizon,i,
                forecast.paired,s.atrReference));
        }
        return new Report(tf,horizon,scope,"",rows,out,gaps,features);
    }
    /** Receipt-locked reconstruction/future shadow candidate, not an issued LIVE notification. */
    public static final class FrozenForecast {
        public final long origin,issued,start,end;
        public final int horizon,direction,model,trainingN,selectionN;
        public final double probability,atrReference;
        public final MarketRegimeEngine.Regime regime;
        public final String reason;
        FrozenForecast(long origin,long issued,int horizon,State s,Selection f,String reason){
            this.origin=origin;this.issued=issued;this.horizon=horizon;
            start=origin+horizon*CandleTimeframe.H1.durationMs;end=start+CandleTimeframe.H1.durationMs;
            regime=s==null?MarketRegimeEngine.Regime.UNAVAILABLE:s.regime;
            atrReference=s==null?Double.NaN:s.atrReference;
            direction=f==null?0:f.direction;model=f==null?-1:f.model;
            trainingN=f==null?0:f.n;selectionN=f==null?0:f.paired;probability=f==null?Double.NaN:f.probability;
            this.reason=reason;
        }
        public boolean directional(){return direction!=0&&reason.isEmpty();}
    }
    public static FrozenForecast forecastHourly(List<Candle> closedNativeH1,long origin,long issued,int horizon){
        long hour=CandleTimeframe.H1.durationMs;
        if(origin<=0||issued<origin||issued-origin>=hour||horizon<0||horizon>23||
                origin+horizon*hour<issued)
            return new FrozenForecast(origin,issued,horizon,null,null,"Origin/horizon tidak valid.");
        List<Candle> rows=validate(CandleTimeframe.H1,closedNativeH1,issued);
        if(rows==null||rows.isEmpty()||rows.get(rows.size()-1).closeTimeMs()!=origin)
            return new FrozenForecast(origin,issued,horizon,null,null,"Prefix native atau receipt tidak valid.");
        State[] states=states(rows,CandleTimeframe.H1,issued);
        int i=rows.size()-1;State s=states[i];
        if(s==null||s.latestReceipt>issued)
            return new FrozenForecast(origin,issued,horizon,null,null,"Fitur origin belum tersedia.");
        Selection f=select(rows,states,targetEligibility(rows,horizon),i,horizon,true,issued,true);
        return new FrozenForecast(origin,issued,horizon,s,f,f.direction==0?"Tidak ada arah.":"");
    }
    /** Fixed next-candle shadow hypothesis using only the frozen prefix at issue.
     *  First publication still requires the independent prospective ledger's
     *  receipt/target/clock checks. No incumbent or actual future candle read. */
    public static final class FrozenNext {
        public final MarketRegimeEngine.Regime regime;
        public final int direction, model;
        public final double probability;
        public final String reason;
        private FrozenNext(State state,Selection selection,String reason){
            regime=state==null?MarketRegimeEngine.Regime.UNAVAILABLE:state.regime;
            direction=selection==null?0:selection.direction;model=selection==null?-1:selection.model;
            probability=selection==null?Double.NaN:selection.probability;
            this.reason=reason;
        }
    }
    public static FrozenNext forecastNext(CandleTimeframe tf,List<Candle> closed,long origin,long issued){
        if(tf==null||tf==CandleTimeframe.W1||origin<=0||issued<origin||issued-origin>CandleForecastEngine.MAX_DELAY_MS)
            return new FrozenNext(null,null,"Origin atau kalender belum valid.");
        List<Candle> rows=validate(tf,closed,issued);
        if(rows==null||rows.isEmpty()||rows.get(rows.size()-1).closeTimeMs()!=origin)
            return new FrozenNext(null,null,"Prefix tidak tersedia pada waktu terbit.");
        int i=rows.size()-1,window=featureWindow(tf);
        if(i<window-1)return new FrozenNext(null,null,"Fitur origin belum tersedia.");
        // Retrospective D1 archive convention does not prove a LIVE session.
        // Require exact continuous observed feature windows for prospective origin.
        for(int j=i-window+1;j<i;j++)if(rows.get(j).closeTimeMs()!=rows.get(j+1).openTimeMs)
            return new FrozenNext(null,null,"Gap kalender/fitur belum terverifikasi.");
        State[] state=states(rows,tf,issued);
        State s=state[i];
        if(s==null||s.latestReceipt>issued)return new FrozenNext(null,null,"Fitur origin belum tersedia.");
        boolean[] eligible=targetEligibility(rows,0);
        if(tf==CandleTimeframe.D1)for(int j=0;j<eligible.length;j++){
            if(!eligible[j])continue;
            if(j+1>=rows.size()||rows.get(j).closeTimeMs()!=rows.get(j+1).openTimeMs){eligible[j]=false;continue;}
            for(int k=Math.max(0,j-featureWindow(tf)+1);k<j;k++)if(rows.get(k).closeTimeMs()!=rows.get(k+1).openTimeMs){
                eligible[j]=false;break;
            }
        }
        Selection f=select(rows,state,eligible,i,0,false,issued,true);
        return new FrozenNext(s,f,f.direction==0?"Tidak ada arah.":"");
    }
    public static Report evaluate(CandleTimeframe tf,List<Candle> nativeRows,long asOf){
        if(tf==CandleTimeframe.W1)return withheld(tf,0,ARCHIVE_SCOPE,W1_WITHHELD,Collections.emptyList());
        List<Candle> rows=validate(tf,nativeRows,asOf);
        if(rows==null)return withheld(tf,0,ARCHIVE_SCOPE,"Sumber, receipt, urutan, OHLC atau batas histori tidak valid.",Collections.emptyList());
        return evaluateHorizon(tf,rows,states(rows,tf,asOf),0,ARCHIVE_SCOPE);
    }
    /**
     * Research only: H1 horizon h targets the candle opening issue + h hours.
     * This does not reconstruct the actual D1 provider OPEN event/session. Each
     * slot uses independently settled outcomes; no multi-horizon pooling.
     */
    public static List<Report> evaluateHourly(List<Candle> nativeH1,long asOf){
        List<Candle> rows=validate(CandleTimeframe.H1,nativeH1,asOf);
        List<Report> reports=new ArrayList<>(24);
        if(rows==null){
            for(int h=0;h<24;h++)reports.add(withheld(CandleTimeframe.H1,h,HOURLY_SCOPE,
                "Native H1 tidak valid.",Collections.emptyList()));
        }else{
            State[] states=states(rows,CandleTimeframe.H1,asOf);
            for(int h=0;h<24;h++)reports.add(evaluateHorizon(CandleTimeframe.H1,rows,states,h,HOURLY_SCOPE));
        }
        return Collections.unmodifiableList(reports);
    }
}
