package com.xauusdpro99.data.candle;

import com.xauusdpro99.data.indicator.IndicatorEngine;
import com.xauusdpro99.data.pattern.CandlePatternEngine;
import com.xauusdpro99.data.structure.MarketStructureEngine;
import com.xauusdpro99.data.structure.SupplyDemandEngine;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Deterministic, synthetic unit fixtures only; never consumed by the LIVE path. */
public class IncrementalClosedAnalysisTest {
    private static final long NOW=1_798_243_200_000L;
    private static CandleEngine.Snapshot sample(CandleTimeframe tf,long now,int seed) {
        long end=now-now%tf.durationMs;
        while(!tf.isAligned(end))end-=86_400_000L;
        Random r=new Random(seed);
        List<Candle> bars=new ArrayList<>();
        double p=2600;
        for(int i=0;i<300;i++){
            double next=p+(r.nextDouble()-.47)*10;
            long open=end-(300-i)*tf.durationMs;
            bars.add(new Candle("XAUUSD",tf,open,p,Math.max(p,next)+r.nextDouble()*2,
                    Math.min(p,next)-r.nextDouble()*2,next,100,10,false,
                    tf.nativeSupported?"BiQuote OHLC REST":"Agregasi",now));
            p=next;
        }
        return snapshot(tf,bars,CandleEngine.SourceStatus.LIVE,now);
    }
    private static CandleEngine.Snapshot snapshot(CandleTimeframe tf,List<Candle> bars,CandleEngine.SourceStatus status,long now){
        return new CandleEngine.Snapshot(tf,bars,null,tf.nativeSupported?CandleEngine.DataKind.NATIVE:CandleEngine.DataKind.AGGREGATED,
                status,tf.nativeSupported?"BiQuote OHLC REST":"Agregasi",now,bars.isEmpty()?0:bars.get(bars.size()-1).openTimeMs,0,0);
    }
    private static CandleEngine.Snapshot repoll(CandleEngine.Snapshot s,long now,boolean corrected,boolean provenance){
        List<Candle> rows=new ArrayList<>();
        for(int i=0;i<s.closed.size();i++){
            Candle a=s.closed.get(i);
            double d=corrected&&i==s.closed.size()-1?.75:0;
            rows.add(new Candle(a.symbol,a.timeframe,a.openTimeMs,a.open+d,a.high+d,a.low+d,a.close+d,a.volume,a.tickVolume,a.isOpen,
                    provenance&&i==0?"BiQuote OHLC SQLite":a.source,now));
        }
        return snapshot(s.timeframe,rows,s.sourceStatus,now);
    }

    private static void same(Object a,Object b)throws Exception {
        if(a==b)return;
        assertNotNull(a);assertNotNull(b);
        if(a instanceof List){assertTrue(b instanceof List);List<?> x=(List<?>)a,y=(List<?>)b;assertEquals(x.size(),y.size());for(int i=0;i<x.size();i++)same(x.get(i),y.get(i));return;}
        if(a instanceof Number||a instanceof String||a instanceof Enum||a instanceof Boolean){assertEquals(a,b);return;}
        assertEquals(a.getClass(),b.getClass());
        for(Field f:a.getClass().getFields())if(!Modifier.isStatic(f.getModifiers()))same(f.get(a),f.get(b));
    }
    private static List<CandlePatternEngine.PriceZone> zones(SupplyDemandEngine.Result result){
        List<CandlePatternEngine.PriceZone> out=new ArrayList<>();
        for(SupplyDemandEngine.Zone z:result.activeZones())out.add(new CandlePatternEngine.PriceZone(
            z.type==SupplyDemandEngine.ZoneType.DEMAND?CandlePatternEngine.ZoneType.DEMAND:CandlePatternEngine.ZoneType.SUPPLY,z.lower,z.upper,z.label));
        return out;
    }
    private static double price(CandleEngine.Snapshot s){return s.closed.get(s.closed.size()-1).close;}

    @Test public void unchangedAllTwelveFramesExactAndNoHeavyRecompute() throws Exception {
        IndicatorEngine i=new IndicatorEngine();
        MarketStructureEngine m=new MarketStructureEngine();
        SupplyDemandEngine z=new SupplyDemandEngine();
        CandlePatternEngine p=new CandlePatternEngine();
        Map<CandleTimeframe,CandleEngine.Snapshot> rows=new EnumMap<>(CandleTimeframe.class);
        for(CandleTimeframe tf:CandleTimeframe.values())rows.put(tf,sample(tf,NOW,tf.ordinal()+123));
        CandleEngine.Snapshot d=rows.get(CandleTimeframe.D1);
        for(CandleTimeframe tf:CandleTimeframe.values()){
            CandleEngine.Snapshot s=rows.get(tf);
            IndicatorEngine.Result ir=i.calculate(s,d,NOW);
            m.analyze(s,NOW);
            SupplyDemandEngine.Result zr=z.analyze(s,price(s),NOW);
            p.detect(s,new CandlePatternEngine.Context(ir,ir,zones(zr)),NOW);
        }
        long later=NOW+500L;
        CandleEngine.Snapshot nd=repoll(d,later,false,false);
        long savedStart=System.nanoTime();
        Map<CandleTimeframe,Object[]> results=new EnumMap<>(CandleTimeframe.class);
        for(CandleTimeframe tf:CandleTimeframe.values()){
            CandleEngine.Snapshot s=repoll(rows.get(tf),later,false,false);
            IndicatorEngine.Result ir=i.calculate(s,nd,later);
            MarketStructureEngine.Result mr=m.analyze(s,later);
            SupplyDemandEngine.Result zr=z.analyze(s,price(s)+.01,later);
            List<CandlePatternEngine.Pattern> pr=p.detect(s,new CandlePatternEngine.Context(ir,ir,zones(zr)),later);
            results.put(tf,new Object[]{s,ir,mr,zr,pr});
        }
        long cachedNanos=System.nanoTime()-savedStart;
        long freshNanos=0;
        for(CandleTimeframe tf:CandleTimeframe.values()){
            Object[] actual=results.get(tf);CandleEngine.Snapshot s=(CandleEngine.Snapshot)actual[0];
            long start=System.nanoTime();
            IndicatorEngine.Result ir=new IndicatorEngine().calculate(s,nd,later);
            MarketStructureEngine.Result mr=new MarketStructureEngine().analyze(s,later);
            SupplyDemandEngine.Result zr=new SupplyDemandEngine().analyze(s,price(s)+.01,later);
            List<CandlePatternEngine.Pattern> pr=new CandlePatternEngine().detect(s,new CandlePatternEngine.Context(ir,ir,zones(zr)),later);
            freshNanos+=System.nanoTime()-start;
            same(ir,actual[1]);same(mr,actual[2]);same(zr,actual[3]);same(pr,actual[4]);
        }
        assertEquals(12,i.cacheHits());assertEquals(12,m.cacheHits());assertEquals(12,z.cacheHits());assertEquals(9,p.cacheHits());
        System.out.println("INCREMENTAL_CLOSED_ANALYSIS_EQUIVALENCE_VERIFIED tf=12 hits=45 freshNs="+freshNanos+" cachedNs="+cachedNanos);
    }

    @Test public void revisionsProvenanceAndStaleLifecycleInvalidate()throws Exception{
        CandleTimeframe tf=CandleTimeframe.M15;
        CandleEngine.Snapshot first=sample(tf,NOW,824),d=sample(CandleTimeframe.D1,NOW,17);
        IndicatorEngine i=new IndicatorEngine();MarketStructureEngine m=new MarketStructureEngine();SupplyDemandEngine z=new SupplyDemandEngine();
        i.calculate(first,d,NOW);m.analyze(first,NOW);z.analyze(first,price(first),NOW);
        CandleEngine.Snapshot changed=repoll(first,NOW+1,true,false);
        same(new IndicatorEngine().calculate(changed,d,NOW+1),i.calculate(changed,d,NOW+1));
        same(new MarketStructureEngine().analyze(changed,NOW+1),m.analyze(changed,NOW+1));
        same(new SupplyDemandEngine().analyze(changed,price(changed),NOW+1),z.analyze(changed,price(changed),NOW+1));
        assertEquals(0,i.cacheHits());assertEquals(0,m.cacheHits());assertEquals(0,z.cacheHits());
        CandleEngine.Snapshot provenance=repoll(changed,NOW+2,false,true);
        same(new IndicatorEngine().calculate(provenance,d,NOW+2),i.calculate(provenance,d,NOW+2));
        same(new MarketStructureEngine().analyze(provenance,NOW+2),m.analyze(provenance,NOW+2));
        same(new SupplyDemandEngine().analyze(provenance,price(provenance),NOW+2),z.analyze(provenance,price(provenance),NOW+2));
        assertEquals(0,i.cacheHits());assertEquals(0,m.cacheHits());assertEquals(0,z.cacheHits());
        CandleEngine.Snapshot stale=snapshot(tf,provenance.closed,CandleEngine.SourceStatus.STALE,NOW+3);
        assertEquals(IndicatorEngine.Validity.STALE,i.calculate(stale,d,NOW+3).validity);
        assertEquals(MarketStructureEngine.Trend.UNKNOWN,m.analyze(stale,NOW+3).trend);
        assertTrue(z.analyze(stale,price(stale),NOW+3).zones.isEmpty());
        same(new IndicatorEngine().calculateForChart(stale,d,NOW+3),i.calculateForChart(stale,d,NOW+3));
        same(new SupplyDemandEngine().analyzeForChart(stale,price(stale),NOW+3),z.analyzeForChart(stale,price(stale),NOW+3));
        same(new IndicatorEngine().calculate(provenance,d,NOW+4),i.calculate(provenance,d,NOW+4));
        same(new MarketStructureEngine().analyze(provenance,NOW+4),m.analyze(provenance,NOW+4));
        same(new SupplyDemandEngine().analyze(provenance,price(provenance),NOW+4),z.analyze(provenance,price(provenance),NOW+4));
        assertEquals(0,i.cacheHits());assertEquals(0,m.cacheHits());assertEquals(0,z.cacheHits());
    }
    @Test public void pivotPriceContextAndClockChangesInvalidateIndependently()throws Exception{
        CandleEngine.Snapshot s=sample(CandleTimeframe.M15,NOW,30),d=sample(CandleTimeframe.D1,NOW,1);
        IndicatorEngine i=new IndicatorEngine(); MarketStructureEngine m=new MarketStructureEngine();
        SupplyDemandEngine z=new SupplyDemandEngine();CandlePatternEngine p=new CandlePatternEngine();
        IndicatorEngine.Result old=i.calculate(s,d,NOW);m.analyze(s,NOW);z.analyze(s,price(s),NOW);
        p.detect(s,new CandlePatternEngine.Context(old,old,Collections.emptyList()),NOW);
        CandleEngine.Snapshot changedDaily=repoll(d,NOW+1,true,false);
        IndicatorEngine.Result ni=i.calculate(s,changedDaily,NOW+1);
        same(new IndicatorEngine().calculate(s,changedDaily,NOW+1),ni);assertNotEquals(old.pivot,ni.pivot);assertEquals(0,i.cacheHits());
        same(new MarketStructureEngine().analyze(s,NOW+1),m.analyze(s,NOW+1));assertEquals(1,m.cacheHits());
        same(new SupplyDemandEngine().analyze(s,1e8,NOW+1),z.analyze(s,1e8,NOW+1));assertEquals(0,z.cacheHits());
        CandlePatternEngine.Context zoneContext=new CandlePatternEngine.Context(ni,ni,Collections.singletonList(
                new CandlePatternEngine.PriceZone(CandlePatternEngine.ZoneType.DEMAND,1000,5000,"DIFFERENT ZONE")));
        same(new CandlePatternEngine().detect(s,zoneContext,NOW+1),p.detect(s,zoneContext,NOW+1));assertEquals(0,p.cacheHits());
        long rollback=s.closed.get(s.closed.size()-1).openTimeMs;
        same(new IndicatorEngine().calculate(s,changedDaily,rollback),i.calculate(s,changedDaily,rollback));
        same(new MarketStructureEngine().analyze(s,rollback),m.analyze(s,rollback));
        same(new SupplyDemandEngine().analyze(s,price(s),rollback),z.analyze(s,price(s),rollback));
        same(new CandlePatternEngine().detect(s,zoneContext,rollback),p.detect(s,zoneContext,rollback));
        assertEquals(0,i.cacheHits());assertEquals(1,m.cacheHits());assertEquals(0,z.cacheHits());assertEquals(0,p.cacheHits());
    }
}
