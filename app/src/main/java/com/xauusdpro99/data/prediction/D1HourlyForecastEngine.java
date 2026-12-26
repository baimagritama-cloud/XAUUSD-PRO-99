package com.xauusdpro99.data.prediction;

import com.xauusdpro99.data.candle.Candle;
import com.xauusdpro99.data.candle.CandleEngine;
import com.xauusdpro99.data.candle.CandleTimeframe;
import java.time.*;
import java.util.*;

/**
 * Causal, horizon-specific historical analog ensemble. Estimates hourly OPEN and
 * CLOSE, not intrabar touch order. No synthetic candles or live-price reanchoring.
 * Validation uses an expanding chronological training window, with embargo through
 * the last target close. Report empirical held-out hit rate, not a guaranteed probability.
 */
public final class D1HourlyForecastEngine {
    public static final long HOUR=3_600_000L;
    public static final int MIN_ANALOGS=20, MIN_VALIDATION=20;
    /** Approximately 100 calendar days of native H1, bounded for the background worker. */
    public static final int HISTORY_LIMIT=2400;
    private static final int FEATURES=24, MAX_ANALOGS=32, VALIDATION_ORIGINS=72;
    private static final ZoneId WIB=ZoneId.of("Asia/Jakarta");
    public enum Direction { BULLISH, BEARISH, SIDEWAYS, UNAVAILABLE }
    public static final class Row {
        public final long start, end, origin;
        public final Direction direction;
        public final double initial,target,lower,upper,analogSupport,validationHit,baselineHit,mae,baselineMae,atrReference;
        public final int analogs,validationCount;
        public final String status,volatility;
        Row(long start,long origin,Direction d,double initial,double target,double lower,double upper,
            double support,double hit,double baselineHit,double mae,double baselineMae,int analogs,int count,String status,String volatility,double atrReference){
            this.start=start;end=start+HOUR;this.origin=origin;direction=d;this.initial=initial;this.target=target;
            this.lower=lower;this.upper=upper;analogSupport=support;validationHit=hit;this.baselineHit=baselineHit;
            this.mae=mae;this.baselineMae=baselineMae;this.analogs=analogs;validationCount=count;this.status=status;this.volatility=volatility;this.atrReference=atrReference;
        }
        public boolean valid(){return direction!=Direction.UNAVAILABLE;}
        public Row withheld(String reason){return new Row(start,origin,Direction.UNAVAILABLE,Double.NaN,Double.NaN,
                Double.NaN,Double.NaN,analogSupport,validationHit,baselineHit,mae,baselineMae,analogs,validationCount,reason,"BELUM VALID",atrReference);}
        public Row annotated(String reason){return new Row(start,origin,direction,initial,target,lower,upper,analogSupport,validationHit,baselineHit,mae,baselineMae,analogs,validationCount,reason,volatility,atrReference);}
        public String window(){return time(start)+"–"+time(end);}
        public String probability(){return validationCount>0&&Double.isFinite(validationHit)?"Prob. "+Math.round(100*validationHit)+"% (n="+validationCount+")":"Prob. —";}
        public String line(){return window()+" WIB • "+(valid()?direction+" • "+price(initial)+" → "+price(target)
                +" • "+probability()+" • VOL "+volatility+(status.startsWith("Syarat target:")?" • BERSYARAT":""):status+" • "+probability());}
        public String explanation(){return valid()?ForecastEvidenceReview.hourly(analogSupport,analogs,validationHit,baselineHit,validationCount,mae,baselineMae):"Prediksi ditahan: "+status;}
        public String speech(){return "Prediksi harian, pukul "+time(start)+" sampai "+time(end)+
            ", "+(direction==Direction.BULLISH?"potensi naik":direction==Direction.BEARISH?"potensi turun":"potensi sideways")+
            " dari "+price(initial)+" ke "+price(target)+", volatilitas "+volatility.toLowerCase(Locale.ROOT)+". "+(validationCount>0&&Double.isFinite(validationHit)?"Uji arah "+Math.round(100*validationHit)+" persen dari "+validationCount+" sampel. ":"")+(status.startsWith("Syarat target:")?status.substring(0,status.indexOf(";"))+". ":"")+"Estimasi, bukan kepastian.";}
    }
    public static String time(long t){return Instant.ofEpochMilli(t).atZone(WIB).toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm",Locale.ROOT));}
    public static String price(double x){return String.format(Locale.US,"%.2f",x);}
    public static int color(long t){ // 24 distinct readable accents, stable by WIB hour.
        int hour=Instant.ofEpochMilli(t).atZone(WIB).getHour();
        return COLORS[hour];
    }
    private static final int[] COLORS={0xffffd166,0xff5eead4,0xffc4b5fd,0xfffda4af,0xff93c5fd,0xffbef264,
        0xfffdba74,0xff67e8f9,0xfff0abfc,0xff86efac,0xffffe08a,0xffa5b4fc,0xfff9a8d4,0xff7dd3fc,
        0xffa7f3d0,0xfffca5a5,0xffd9f99d,0xffe9d5ff,0xffffcc9c,0xff99f6ff,0xfff5d0fe,0xffbbf7d0,0xfffef08a,0xffbfdbfe};
    public static Row unavailable(long start,long origin,String reason){
        return new Row(start,origin,Direction.UNAVAILABLE,Double.NaN,Double.NaN,Double.NaN,Double.NaN,
                Double.NaN,Double.NaN,Double.NaN,Double.NaN,Double.NaN,0,0,reason,"BELUM VALID",Double.NaN);
    }
    private static final class State {
        final long at; final double anchor,atr,fast,medium,slow,vol,body; final int hour,session;
        State(long at,double anchor,double atr,double fast,double medium,double slow,double vol,double body){
            this.at=at;this.anchor=anchor;this.atr=atr;this.fast=fast;this.medium=medium;this.slow=slow;this.vol=vol;this.body=body;
            hour=Instant.ofEpochMilli(at).atZone(WIB).getHour();session=sessionMask(at);
        }
    }
    private static int sessionMask(long t){
        Instant i=Instant.ofEpochMilli(t);
        int tokyo=i.atZone(ZoneId.of("Asia/Tokyo")).getHour(),london=i.atZone(ZoneId.of("Europe/London")).getHour(),
                ny=i.atZone(ZoneId.of("America/New_York")).getHour();
        return (tokyo>=9&&tokyo<18?1:0)|(london>=8&&london<17?2:0)|(ny>=8&&ny<17?4:0);
    }
    private static State state(List<Candle> b,int i){
        if(i<FEATURES-1)return null;
        Candle c=b.get(i),first=b.get(i-FEATURES+1);
        if(c.closeTimeMs()-first.openTimeMs>36*HOUR)return null;
        if(c.closeTimeMs()-b.get(i-3).openTimeMs>6*HOUR)return null;
        double atr=0,shortAtr=0;
        for(int j=i-13;j<=i;j++){
            Candle x=b.get(j); double prev=b.get(j-1).close;
            double tr=Math.max(x.high-x.low,Math.max(Math.abs(x.high-prev),Math.abs(x.low-prev)));
            atr+=tr;if(j>i-4)shortAtr+=tr;
        }
        atr/=14d;shortAtr/=4d;
        if(!Double.isFinite(atr)||atr<=0.02)return null;
        return new State(c.closeTimeMs(),c.close,atr,(c.close-b.get(i-1).close)/atr,
                (c.close-b.get(i-3).open)/atr,(c.close-first.open)/atr,shortAtr/atr,(c.close-c.open)/atr);
    }
    private static double distance(State a,State b){
        int h=Math.abs(a.hour-b.hour);h=Math.min(h,24-h);
        return Math.abs(a.fast-b.fast)*.7+Math.abs(a.medium-b.medium)*.65+Math.abs(a.slow-b.slow)*.25+
                Math.abs(a.vol-b.vol)*.9+Math.abs(a.body-b.body)*.35+h*.22+Integer.bitCount(a.session^b.session)*.45;
    }
    private static final class Sample {
        final double distance,weight,open,close,delta,range;
        final int index;
        Sample(double d,int index,State s,Candle y){distance=d;this.index=index;weight=1d/(1d+d*d);
            open=(y.open-s.anchor)/s.atr;close=(y.close-s.anchor)/s.atr;delta=(y.close-y.open)/s.atr;range=(y.high-y.low)/s.atr;}
    }
    private static final class Raw {
        double initial,target,lower,upper,support,range; int count; Direction direction;
    }
    private static double quantile(List<Sample> list,java.util.function.ToDoubleFunction<Sample> value,double q){
        ArrayList<Sample> x=new ArrayList<>(list);x.sort(Comparator.comparingDouble(value));
        double total=0,sum=0;for(Sample a:x)total+=a.weight;
        for(Sample a:x){sum+=a.weight;if(sum>=q*total)return value.applyAsDouble(a);}
        return value.applyAsDouble(x.get(x.size()-1));
    }
    static String volatility(double ratio){return ratio<.75?"RENDAH":ratio>1.25?"TINGGI":"SEDANG";}
    static Direction direction(double delta,double atr){
        return delta>.15*atr?Direction.BULLISH:delta<-.15*atr?Direction.BEARISH:Direction.SIDEWAYS;
    }
    // Stable old sort order: smallest distance first, chronological iteration index breaks ties.
    static int compareNeighbor(double da,int ia,double db,int ib){
        int d=Double.compare(da,db);return d!=0?d:Integer.compare(ia,ib);
    }
    private static final Comparator<Sample> NEAR_ORDER=(a,b)->compareNeighbor(a.distance,a.index,b.distance,b.index);
    static <T> void retainNearest(PriorityQueue<T> queue,T item,Comparator<T> rank){
        if(queue.size()<MAX_ANALOGS)queue.add(item);
        else if(rank.compare(item,queue.peek())<0){queue.poll();queue.add(item);}
    }
    private static Raw fit(List<Candle>b,State[] states,int origin,int horizon){
        State s=states[origin];if(s==null)return null;
        PriorityQueue<Sample> best=new PriorityQueue<>(MAX_ANALOGS,NEAR_ORDER.reversed());
        for(int j=FEATURES-1;j+horizon+1<=origin;j++){
            State p=states[j];if(p==null)continue;
            Candle y=b.get(j+horizon+1);
            // Strict calendar horizon and no unobserved hour in the target path.
            if(y.openTimeMs!=p.at+horizon*HOUR)continue;
            if(y.closeTimeMs()!=p.at+(horizon+1)*HOUR||y.closeTimeMs()>s.at)continue;
            double d=distance(s,p);
            if(Double.isFinite(d)&&d<=9d&&(best.size()<MAX_ANALOGS||compareNeighbor(d,j,best.peek().distance,best.peek().index)<0))
                retainNearest(best,new Sample(d,j,p,y),NEAR_ORDER);
        }
        if(best.size()<MIN_ANALOGS)return null;
        ArrayList<Sample> near=new ArrayList<>(best);near.sort(NEAR_ORDER);
        double total=0,up=0,down=0,flat=0,sq=0;
        for(Sample a:near){total+=a.weight;sq+=a.weight*a.weight;
            switch(direction(a.delta,1)){case BULLISH:up+=a.weight;break;case BEARISH:down+=a.weight;break;default:flat+=a.weight;}}
        if(total*total/sq<15)return null;
        Raw r=new Raw();r.count=near.size();r.initial=quantile(near,x->x.open,.5);r.target=quantile(near,x->x.close,.5);
        r.range=quantile(near,x->x.range,.5);r.lower=quantile(near,x->x.close,.1);r.upper=quantile(near,x->x.close,.9);
        r.direction=direction(r.target-r.initial,1);r.support=(r.direction==Direction.BULLISH?up:r.direction==Direction.BEARISH?down:flat)/total;
        return r.support>=.60?r:null;
    }
    private static Row forecast(List<Candle>b,State[] states,int origin,long start){
        State s=states[origin];long at=b.get(origin).closeTimeMs();
        int horizon=(int)((start-at)/HOUR);
        if(s==null||horizon<0||horizon>23||start!=at+horizon*HOUR)return unavailable(start,at,"DATA BELUM CUKUP");
        Raw raw=fit(b,states,origin,horizon);
        if(raw==null)return unavailable(start,at,"ANALOG SEARAH BELUM CUKUP");
        int n=0,hit=0,baseHit=0;
        double error=0,baseError=0;
        // Every held-out prediction is fitted only using data observed by its own origin.
        for(int v=Math.max(FEATURES-1,origin-VALIDATION_ORIGINS);v+horizon+1<=origin;v++){
            State p=states[v];if(p==null)continue;
            Candle outcome=b.get(v+horizon+1);
            if(outcome.openTimeMs!=p.at+horizon*HOUR||outcome.closeTimeMs()>at)continue;
            Raw test=fit(b,states,v,horizon);
            if(test==null||test.direction!=raw.direction)continue;
            Direction actual=direction(outcome.close-outcome.open,p.atr);
            n++;if(test.direction==actual)hit++;
            if(direction(p.body,1)==actual)baseHit++;
            error+=Math.abs((p.anchor+test.target*p.atr-outcome.close)/p.atr);
            baseError+=Math.abs((p.anchor-outcome.close)/p.atr);
        }
        double rate=n==0?Double.NaN:(double)hit/n;
        double baseline=n==0?Double.NaN:(double)baseHit/n;
        // Wilson lower bound, not a confidence claim on temporally correlated market data.
        double lower=n==0?0:(rate+1.96*1.96/(2*n)-1.96*Math.sqrt(rate*(1-rate)/n+1.96*1.96/(4d*n*n)))/(1+1.96*1.96/n);
        Row r=new Row(start,at,raw.direction,rounded(s.anchor+raw.initial*s.atr),rounded(s.anchor+raw.target*s.atr),
                rounded(s.anchor+raw.lower*s.atr),rounded(s.anchor+raw.upper*s.atr),raw.support,rate,baseline,
                n==0?Double.NaN:error/n,n==0?Double.NaN:baseError/n,raw.count,n,"ESTIMASI",volatility(raw.range),s.atr);
        if(n<MIN_VALIDATION||lower<=.5||rate<=baseline||error>baseError||r.initial<=0||r.lower<=0||r.target<=0
            ||!Double.isFinite(r.upper)||direction(r.target-r.initial,s.atr)!=r.direction)
            return r.withheld("UJI HISTORIS BELUM LULUS (n="+n+")");
        return r;
    }
    private static double rounded(double x){return Math.round(x*100d)/100d;}
    public static boolean nativeClosed(Candle c,long cutoff){
        return c!=null&&c.timeframe==CandleTimeframe.H1&&c.isClosedAt(cutoff)&&CandleEngine.isValid(c,cutoff)
            &&"BiQuote OHLC REST".equals(c.source)&&c.receivedAtMs>=c.closeTimeMs()&&c.receivedAtMs<=cutoff;
    }
    private static boolean nativeCached(Candle c,long cutoff){
        return c!=null&&c.timeframe==CandleTimeframe.H1&&c.isClosedAt(cutoff)&&CandleEngine.isValid(c,cutoff)
            &&"BiQuote OHLC SQLite".equals(c.source)&&c.receivedAtMs>=c.closeTimeMs()&&c.receivedAtMs<=cutoff;
    }
    /** A live REST origin is mandatory. SQLite is older native history only; never a LIVE anchor.
     *  The database accessor must be CandleStore.loadNative; candidate/aggregated input is excluded.
     */
    public static List<Candle> extendNativeHistory(List<Candle> rest,List<Candle> sqlite,long cutoff){
        TreeMap<Long,Candle> accepted=new TreeMap<>();
        for(Candle c:rest)if(nativeClosed(c,cutoff)){
            Candle old=accepted.putIfAbsent(c.openTimeMs,c);
            if(old!=null)return Collections.emptyList();
        }
        if(accepted.isEmpty())return Collections.emptyList();
        long first=accepted.firstKey();
        for(Candle c:sqlite)if(nativeCached(c,cutoff)&&c.openTimeMs<first){
            Candle old=accepted.putIfAbsent(c.openTimeMs,c);
            if(old!=null)return Collections.emptyList();
        }
        while(accepted.size()>HISTORY_LIMIT)accepted.pollFirstEntry();
        return Collections.unmodifiableList(new ArrayList<>(accepted.values()));
    }
    public static List<Row> build(List<Candle> history,long session,long now){
        // Chronological retrospective snapshot validation, not a pre-recorded real-time backtest.
        // Every receivedAt must be <= actual issuance cutoff; historical validation still uses
        // only candles closed by each simulated origin. Forward audit is separate in the store.
        ArrayList<Candle>b=new ArrayList<>();
        for(Candle c:history)if(nativeClosed(c,now)||nativeCached(c,now))b.add(c);
        b.sort(Comparator.comparingLong(c->c.openTimeMs));
        for(int i=1;i<b.size();i++)if(b.get(i-1).openTimeMs>=b.get(i).openTimeMs)return Collections.emptyList();
        if(session<=0||now<session||now>=session+24*HOUR||Math.floorMod(session,HOUR)!=0)return Collections.emptyList();
        State[] states=new State[b.size()];for(int i=FEATURES-1;i<b.size();i++)states[i]=state(b,i);
        int last=b.size()-1;long at=last<0?0:b.get(last).closeTimeMs();
        boolean fresh=at>0&&at==Math.floorDiv(now,HOUR)*HOUR&&nativeClosed(b.get(last),now);
        ArrayList<Row> rows=new ArrayList<>(24);
        for(int h=0;h<24;h++){
            long start=session+h*HOUR;
            if(start<=now)rows.add(unavailable(start,at,"JAM BERJALAN / SUDAH LEWAT"));
            else if(!fresh)rows.add(unavailable(start,at,"MENUNGGU CLOSE H1 TERBARU"));
            else rows.add(forecast(b,states,last,start));
        }
        return Collections.unmodifiableList(rows);
    }
}
