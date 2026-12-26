package com.xauusdpro99.data.prediction;
import com.xauusdpro99.data.candle.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class RegimeAdaptiveDirectionAuditTest {
    private static String source(CandleTimeframe tf){
        return tf.nativeSupported?"BiQuote OHLC SQLite":HistoricalDirectionTransfer.DERIVED;
    }
    private static List<Candle> series(CandleTimeframe tf,int n,double step,boolean alternate,boolean late){
        List<Candle> out=new ArrayList<>();long start=1000L*tf.durationMs;
        double open=3000;
        for(int i=0;i<n;i++){
            double close=open+(alternate?(i%2==0?step:-step):step);
            long t=start+i*tf.durationMs;
            out.add(new Candle("XAUUSD",tf,t,open,Math.max(open,close)+.05,Math.min(open,close)-.05,close,
                0,0,false,source(tf),late?start+(n+1)*tf.durationMs:t+tf.durationMs));
            open=close;
        }
        return out;
    }
    private static long now(List<Candle> b){return b.get(b.size()-1).closeTimeMs()+b.get(0).timeframe.durationMs;}
    private static RegimeAdaptiveDirectionAudit.Observation origin(RegimeAdaptiveDirectionAudit.Report r,int index){
        for(RegimeAdaptiveDirectionAudit.Observation o:r.observations)if(o.originIndex==index)return o;
        throw new AssertionError("missing origin "+index);
    }
    @Test public void allTimeframesExplicitWithheldWeekly(){
        for(CandleTimeframe tf:CandleTimeframe.values()){
            List<Candle> b=series(tf,120,1,false,false);
            RegimeAdaptiveDirectionAudit.Report r=RegimeAdaptiveDirectionAudit.evaluate(tf,b,now(b));
            assertEquals(tf,r.timeframe);
            if(tf==CandleTimeframe.W1){assertTrue(r.withheldReason.contains("W1"));assertEquals(0,r.eligible);continue;}
            assertTrue(tf.name(),r.eligible>0);
            assertEquals(RegimeAdaptiveDirectionAudit.featureWindow(tf),r.featureWindow);
            assertEquals(r.eligible,r.directional);assertEquals(r.directional,r.hits);
            assertFalse("equal persistence cannot qualify",r.researchGatePassed());
            assertEquals(1,r.observations.get(0).direction);
            assertEquals(MarketRegimeEngine.Regime.TREND_UP,r.observations.get(0).regime);
        }
    }
    @Test public void trendingDownAndRangeMethodsDiffer(){
        List<Candle> b=series(CandleTimeframe.M15,100,-1,false,false);
        RegimeAdaptiveDirectionAudit.Report down=RegimeAdaptiveDirectionAudit.evaluate(CandleTimeframe.M15,b,now(b));
        assertEquals(MarketRegimeEngine.Regime.TREND_DOWN,down.observations.get(0).regime);
        assertEquals(-1,down.observations.get(0).direction);
        List<Candle> range=series(CandleTimeframe.M15,100,1,true,false);
        RegimeAdaptiveDirectionAudit.Report rr=RegimeAdaptiveDirectionAudit.evaluate(CandleTimeframe.M15,range,now(range));
        assertTrue(rr.directional>0);
        for(RegimeAdaptiveDirectionAudit.Observation o:rr.observations){
            assertEquals(MarketRegimeEngine.Regime.SIDEWAYS,o.regime);
            assertEquals(-o.persistence,o.direction);
        }
    }
    @Test public void transitionAndHighVolatilityUseDifferentFeatures(){
        CandleTimeframe tf=CandleTimeframe.M5;
        List<Candle> b=series(tf,24,.2,true,false);
        double[] changes=new double[13];
        Arrays.fill(changes,0,9,1);Arrays.fill(changes,9,12,-2);changes[12]=-1;
        append(b,changes);
        RegimeAdaptiveDirectionAudit.Report r=RegimeAdaptiveDirectionAudit.evaluate(tf,b,now(b));
        // A quiet baseline would classify this as extreme volatility; construct
        // normal-range earlier candles for the reversal case separately.
        assertEquals(MarketRegimeEngine.Regime.EXTREME_VOLATILITY,origin(r,35).regime);
        List<Candle> t=series(tf,24,1.1,true,false);
        append(t,changes);
        RegimeAdaptiveDirectionAudit.Observation reversal=origin(RegimeAdaptiveDirectionAudit.evaluate(tf,t,now(t)),35);
        assertEquals(MarketRegimeEngine.Regime.TRANSITION,reversal.regime);
        assertEquals(-1,reversal.direction);
        List<Candle> h=series(tf,36,.3,true,false);
        append(h,new double[]{3,3,3,3,3,1});
        RegimeAdaptiveDirectionAudit.Observation breakout=origin(RegimeAdaptiveDirectionAudit.evaluate(tf,h,now(h)),40);
        assertEquals(MarketRegimeEngine.Regime.EXTREME_VOLATILITY,breakout.regime);
        assertEquals(1,breakout.direction);
    }
    private static void append(List<Candle> b,double[] changes){
        Candle p=b.get(b.size()-1);long time=p.closeTimeMs();double open=p.close;CandleTimeframe tf=p.timeframe;
        for(double change:changes){
            double close=open+change;
            b.add(new Candle("XAUUSD",tf,time,open,Math.max(open,close)+.05,Math.min(open,close)-.05,close,0,0,false,
                    source(tf),time+tf.durationMs));
            open=close;time+=tf.durationMs;
        }
    }
    @Test public void noFutureOutcomeLeakAndProbabilityUsesPriorOnly(){
        List<Candle> original=series(CandleTimeframe.M5,120,1,false,false);
        List<Candle> changed=new ArrayList<>(original.subList(0,91));
        double[] moves=new double[29];Arrays.fill(moves,-1);
        append(changed,moves);
        RegimeAdaptiveDirectionAudit.Report a=RegimeAdaptiveDirectionAudit.evaluate(CandleTimeframe.M5,original,now(original));
        RegimeAdaptiveDirectionAudit.Report b=RegimeAdaptiveDirectionAudit.evaluate(CandleTimeframe.M5,changed,now(changed));
        RegimeAdaptiveDirectionAudit.Observation x=origin(a,90),y=origin(b,90);
        assertEquals(x.direction,y.direction);assertEquals(x.model,y.model);
        assertEquals(x.trainingN,y.trainingN);assertEquals(x.probability,y.probability,0);
        assertNotEquals(x.actual,y.actual);
        assertEquals(91,a.prefix(x).size());assertEquals(x.origin,a.prefix(x).get(90));
        RegimeAdaptiveDirectionAudit.Observation warm=origin(a,35);
        assertEquals(0,warm.trainingN);assertTrue(Double.isNaN(warm.probability));
    }
    @Test public void hourlyUsesExactSeparateHorizonsAndNeverCrossesMissingHour(){
        CandleTimeframe tf=CandleTimeframe.H1;
        List<Candle> b=series(tf,200,1,false,false);long gap=b.get(120).openTimeMs;
        b.remove(120);
        List<RegimeAdaptiveDirectionAudit.Report> reports=RegimeAdaptiveDirectionAudit.evaluateHourly(b,now(b));
        assertEquals(24,reports.size());
        for(int h=0;h<24;h++){
            RegimeAdaptiveDirectionAudit.Report r=reports.get(h);
            assertEquals(h,r.horizon);assertTrue(r.scope.contains("BUKAN SESI D1"));
            assertTrue(r.eligible>0);
            for(RegimeAdaptiveDirectionAudit.Observation o:r.observations){
                assertEquals(o.issue+h*tf.durationMs,o.outcome.openTimeMs);
                assertEquals(o.outcome.closeTimeMs(),o.expiry);
                assertFalse(o.issue<=gap&&gap<o.expiry);
                assertTrue(o.trainingN<=Math.max(0,o.originIndex-(r.featureWindow-1)-h));
            }
        }
    }
    @Test public void hourlyClassificationUsesFrozenOriginAtrNotTargetRange(){
        CandleTimeframe tf=CandleTimeframe.H1;
        List<Candle> bars=series(tf,100,1,false,false);
        append(bars,new double[]{.12});
        RegimeAdaptiveDirectionAudit.Observation next=origin(RegimeAdaptiveDirectionAudit.evaluate(tf,bars,now(bars)),99);
        RegimeAdaptiveDirectionAudit.Observation hourly=origin(RegimeAdaptiveDirectionAudit.evaluateHourly(bars,now(bars)).get(0),99);
        assertEquals(1,next.actual); assertEquals(0,hourly.actual);
        assertTrue(hourly.atrReference>.8);
    }
    @Test public void strictHourlyForecastUsesReceiptsAndSettledIndependentHorizon(){
        CandleTimeframe tf=CandleTimeframe.H1;
        List<Candle> bars=series(tf,100,1,false,false);
        long origin=bars.get(99).closeTimeMs();long issued=origin+100;
        RegimeAdaptiveDirectionAudit.FrozenForecast f=RegimeAdaptiveDirectionAudit.forecastHourly(bars,origin,issued,23);
        assertTrue(f.reason,f.directional());assertEquals(1,f.direction);
        assertEquals(origin+23*tf.durationMs,f.start);assertEquals(f.start+tf.durationMs,f.end);
        assertEquals(100-RegimeAdaptiveDirectionAudit.featureWindow(tf)-23,f.trainingN);assertEquals(1d,f.probability,0);
        // Historical evaluations must not borrow a receipt obtained after the actual issuance.
        Candle c=bars.get(0);bars.set(0,new Candle(c.symbol,tf,c.openTimeMs,c.open,c.high,c.low,c.close,
            0,0,false,c.source,issued+1));
        assertFalse(RegimeAdaptiveDirectionAudit.forecastHourly(bars,origin,issued,23).directional());
        List<Candle> late=series(tf,100,1,false,true);
        long actualIssued=now(late);
        // Origin must match latest closed hourly; at a late timestamp, h0 is already underway.
        assertFalse(RegimeAdaptiveDirectionAudit.forecastHourly(late,origin,actualIssued,0).directional());
    }
    @Test public void receiptsNeverConfusedWithMarketTimeAndInvalidSourceWithheld(){
        CandleTimeframe tf=CandleTimeframe.H1;
        List<Candle> b=series(tf,100,1,false,true);
        RegimeAdaptiveDirectionAudit.Report replay=RegimeAdaptiveDirectionAudit.evaluate(tf,b,now(b));
        assertEquals(replay.eligible,replay.lateReceipts);
        for(RegimeAdaptiveDirectionAudit.Observation o:replay.observations){
            assertTrue(o.receiptLate);assertTrue(o.settledReceipt>o.settled);
        }
        Candle c=b.get(0);
        b.set(0,new Candle(c.symbol,tf,c.openTimeMs,c.open,c.high,c.low,c.close,0,0,false,"EVTradeLabs candidate BID",c.receivedAtMs));
        assertFalse(RegimeAdaptiveDirectionAudit.evaluate(tf,b,now(b)).withheldReason.isEmpty());
        assertFalse(RegimeAdaptiveDirectionAudit.evaluateHourly(b,now(b)).get(23).withheldReason.isEmpty());
    }
}
