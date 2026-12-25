package com.xauusdpro99.data.structure;
import com.xauusdpro99.data.candle.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class SupplyDemandOptimizationTest {
    private static final long NOW=1_800_000_000_000L, DAY=CandleTimeframe.D1.durationMs;
    private static CandleEngine daily(double[][] v){
        List<Candle> bars=new ArrayList<>();long end=Math.floorDiv(NOW,DAY)*DAY,start=end-v.length*DAY;
        for(int i=0;i<v.length;i++)bars.add(new Candle("XAUUSD",CandleTimeframe.D1,start+i*DAY,v[i][0],v[i][1],v[i][2],v[i][3],0,0,false,"BiQuote OHLC REST",NOW));
        CandleEngine e=new CandleEngine(CandleTimeframe.D1);e.replaceFromServer(bars,NOW,"TEST");return e;
    }
    private static double[][] fixture(){
        double[][] v=new double[23][4];for(int i=0;i<v.length;i++)v[i]=new double[]{100,101,99,100};
        v[17]=new double[]{100,105,100,104};v[18]=new double[]{104,106,103,105};v[19]=new double[]{105,106,104,105};
        v[20]=new double[]{100,101,98,98.5};v[21]=new double[]{98.5,100,97,98};v[22]=new double[]{98,100,97,98};return v;
    }
    private static void equal(SupplyDemandEngine.Result a,SupplyDemandEngine.Result b){
        assertEquals(a.timeframe,b.timeframe);assertEquals(a.validity,b.validity);assertEquals(a.updatedAtMs,b.updatedAtMs);
        assertEquals(a.zones.size(),b.zones.size());assertEquals(a.breakouts.size(),b.breakouts.size());
        for(int i=0;i<a.zones.size();i++){
            SupplyDemandEngine.Zone x=a.zones.get(i),y=b.zones.get(i);
            assertEquals(x.id,y.id);assertEquals(x.timeframe,y.timeframe);assertEquals(x.type,y.type);assertEquals(x.label,y.label);assertEquals(x.color,y.color);
            assertEquals(x.upper,y.upper,0);assertEquals(x.lower,y.lower,0);assertEquals(x.distance,y.distance,0);
            assertEquals(x.formedAtMs,y.formedAtMs);assertEquals(x.confirmedAtMs,y.confirmedAtMs);assertEquals(x.lastUpdatedAtMs,y.lastUpdatedAtMs);
            assertEquals(x.tests,y.tests);assertEquals(x.status,y.status);assertEquals(x.invalidationCondition,y.invalidationCondition);
        }
        for(int i=0;i<a.breakouts.size();i++){
            SupplyDemandEngine.Breakout x=a.breakouts.get(i),y=b.breakouts.get(i);
            assertEquals(x.type,y.type);assertEquals(x.level,y.level,0);assertEquals(x.close,y.close,0);assertEquals(x.timestampMs,y.timestampMs);
            assertEquals(x.retest,y.retest);assertEquals(x.note,y.note);
        }
    }
    @Test public void sameValidatedGeometryReusedButDistanceAndTimestampCurrent(){
        SupplyDemandEngine engine=new SupplyDemandEngine();double[][] v=fixture();
        SupplyDemandEngine.Result first=engine.analyze(daily(v).snapshot(NOW),98,NOW);
        assertFalse(first.zones.isEmpty());assertFalse(first.breakouts.isEmpty());
        CandleEngine.Snapshot second=daily(v).snapshot(NOW+1);
        SupplyDemandEngine.Result hit=engine.analyze(second,106,NOW+1);
        equal(new SupplyDemandEngine().analyze(second,106,NOW+1),hit);
        assertSame(first.breakouts.get(0),hit.breakouts.get(0));
        assertEquals(NOW+1,hit.updatedAtMs);assertEquals(NOW+1,hit.zones.get(0).lastUpdatedAtMs);
        assertNotEquals(first.zones.get(0).distance,hit.zones.get(0).distance,0d);
        SupplyDemandEngine.Result wide=engine.analyze(second,100000000,NOW+1);
        equal(new SupplyDemandEngine().analyze(second,100000000,NOW+1),wide);
        if(!wide.breakouts.isEmpty())assertNotSame(hit.breakouts.get(0),wide.breakouts.get(0));
    }
    @Test public void closedCorrectionAndStaleSnapshotNeverReuseLiveOutput(){
        SupplyDemandEngine engine=new SupplyDemandEngine();double[][] v=fixture();
        SupplyDemandEngine.Result before=engine.analyze(daily(v).snapshot(NOW),98,NOW);
        v[20][3]=100.5;
        CandleEngine e=daily(v);CandleEngine.Snapshot after=e.snapshot(NOW+1);
        SupplyDemandEngine.Result repaired=engine.analyze(after,98,NOW+1);
        equal(new SupplyDemandEngine().analyze(after,98,NOW+1),repaired);
        if(!repaired.breakouts.isEmpty())assertNotSame(before.breakouts.get(0),repaired.breakouts.get(0));
        assertTrue(engine.analyze(after,Double.NaN,NOW+1).zones.isEmpty());
        long staleAt=NOW+3*DAY;CandleEngine.Snapshot stale=e.snapshot(staleAt);
        assertEquals(CandleEngine.SourceStatus.STALE,stale.sourceStatus);
        assertTrue(engine.analyze(stale,98,staleAt).zones.isEmpty());
        SupplyDemandEngine.Result chart=engine.analyzeForChart(stale,98,staleAt);
        assertTrue(chart.validity.startsWith("STALE HISTORICAL CHART ONLY;"));
        equal(new SupplyDemandEngine().analyzeForChart(stale,98,staleAt),chart);
    }
}
