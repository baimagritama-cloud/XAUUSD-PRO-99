package com.xauusdpro99.data.candle;

import com.xauusdpro99.data.indicator.IndicatorEngine;
import org.junit.Test;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;
import static com.xauusdpro99.data.candle.CandleQualityAlignment.*;

public class CandleQualityAlignmentTest {
    private static final long NOW=1_800_000_001_000L;

    private static long bucket(CandleTimeframe tf,long now){
        long offset=tf==CandleTimeframe.W1?4*86_400_000L:0;
        return Math.floorDiv(now+offset,tf.durationMs)*tf.durationMs-offset;
    }
    private static String source(CandleTimeframe tf){
        if(tf.nativeSupported)return "BiQuote OHLC REST";
        if(tf.isAggregatedFromM1())return "AGGREGATED dari BiQuote M1";
        if(tf.isAggregatedFromH4())return "AGGREGATED dari BiQuote H4";
        return "AGGREGATED D1 Minggu-Jumat UTC (historical)";
    }
    private List<Candle> bars(CandleTimeframe tf,int count,double step,int lag){
        ArrayList<Candle> list=new ArrayList<>();
        long end=bucket(tf,NOW)-lag*tf.durationMs;
        for(int i=0;i<count;i++){
            double price=2300d+i*step;
            list.add(new Candle("XAUUSD",tf,end-(count-i)*tf.durationMs,
                    price,price+1d,price-1d,price,1,1,false,source(tf),NOW));
        }
        return list;
    }
    private CandleEngine.Snapshot snap(CandleTimeframe tf,int count,double step,int lag){
        CandleEngine engine=new CandleEngine(tf);
        List<Candle> list=bars(tf,count,step,lag);
        if(tf.nativeSupported)engine.replaceFromServer(list,NOW,source(tf));
        else engine.replaceAggregated(list,NOW,source(tf),NOW);
        return engine.snapshot(NOW);
    }
    private Map<CandleTimeframe,IndicatorEngine.Result> indicators(
            Map<CandleTimeframe,CandleEngine.Snapshot> ss,long now){
        IndicatorEngine engine=new IndicatorEngine();
        Map<CandleTimeframe,IndicatorEngine.Result> out=new EnumMap<>(CandleTimeframe.class);
        for(CandleTimeframe tf:CandleTimeframe.values())
            out.put(tf,engine.calculate(ss.get(tf),ss.get(CandleTimeframe.D1),now));
        return out;
    }

    @Test public void twelveFramesAndOpposingH1H4References(){
        Map<CandleTimeframe,CandleEngine.Snapshot> frames=new EnumMap<>(CandleTimeframe.class);
        for(CandleTimeframe tf:CandleTimeframe.values())
            frames.put(tf,snap(tf,90,tf==CandleTimeframe.H4||tf==CandleTimeframe.M5?-1d:
                    tf==CandleTimeframe.M15?0d:1d,0));
        Report report=audit(frames,indicators(frames,NOW),NOW);
        assertEquals(12,report.rows.size());
        assertEquals(Direction.BULLISH,report.rows.get(CandleTimeframe.H1).direction);
        assertEquals(Direction.BEARISH,report.rows.get(CandleTimeframe.H4).direction);
        assertEquals(Relation.SELARAS,report.rows.get(CandleTimeframe.M3).h1);
        assertEquals(Relation.KONFLIK,report.rows.get(CandleTimeframe.M3).h4);
        assertEquals(Relation.KONFLIK,report.rows.get(CandleTimeframe.M5).h1);
        assertEquals(Relation.SELARAS,report.rows.get(CandleTimeframe.M5).h4);
        assertEquals(Direction.SIDEWAYS,report.rows.get(CandleTimeframe.M15).direction);
        assertEquals(Relation.NETRAL,report.rows.get(CandleTimeframe.M15).h1);
        assertEquals(Relation.REFERENSI,report.rows.get(CandleTimeframe.H1).h1);
        assertEquals(Direction.UNAVAILABLE,report.rows.get(CandleTimeframe.W1).direction);
        for(CandleTimeframe tf:CandleTimeframe.values())
            assertTrue("Missing "+tf,report.render().contains(tf+" |"));
        assertTrue(report.render().contains("bukan status harga LIVE"));
        assertTrue(report.render().contains("Bukan prediksi atau BUY/SELL"));
        try{report.rows.clear();fail("Mutable report");}catch(UnsupportedOperationException expected){}
    }

    @Test public void gapCountsObservedIntervalsNotProofOfTradedCandles(){
        List<Candle> list=bars(CandleTimeframe.M1,100,1d,0);
        list.subList(20,24).clear();
        list.remove(60);
        CandleEngine engine=new CandleEngine(CandleTimeframe.M1);
        engine.replaceFromServer(list,NOW,"BiQuote REST");
        Quality q=inspect(CandleTimeframe.M1,engine.snapshot(NOW),NOW);
        assertEquals(95,q.validBars);assertEquals(2,q.gapIntervals);
        assertEquals(5,q.unconfirmedSlots);assertTrue(q.depthShort);
        assertEquals(Freshness.CURRENT_CLOSED,q.freshness);
        Map<CandleTimeframe,CandleEngine.Snapshot> frames=new EnumMap<>(CandleTimeframe.class);
        frames.put(CandleTimeframe.M1,engine.snapshot(NOW));
        assertTrue(audit(frames,indicators(frames,NOW),NOW).render().contains("bisa jeda sesi/libur"));
    }

    @Test public void staleTypedSnapshotCannotStayCurrentAsClockAdvances(){
        CandleEngine.Snapshot s=snap(CandleTimeframe.M1,300,1d,0);
        assertEquals(Freshness.CURRENT_CLOSED,inspect(CandleTimeframe.M1,s,NOW).freshness);
        assertEquals(Freshness.LATE_OR_SESSION,inspect(CandleTimeframe.M1,s,NOW+60_000L).freshness);
        assertEquals(Freshness.STALE,inspect(CandleTimeframe.M1,s,NOW+120_001L).freshness);
        assertFalse(inspect(CandleTimeframe.M1,s,NOW).depthShort);
    }

    @Test public void latestResponseFreshButClosedBucketOldIsNotDirectional(){
        Map<CandleTimeframe,CandleEngine.Snapshot> frames=new EnumMap<>(CandleTimeframe.class);
        frames.put(CandleTimeframe.M3,snap(CandleTimeframe.M3,90,1d,1));
        assertEquals(CandleEngine.SourceStatus.LIVE,frames.get(CandleTimeframe.M3).sourceStatus);
        Report r=audit(frames,indicators(frames,NOW),NOW);
        assertEquals(Freshness.LATE_OR_SESSION,r.rows.get(CandleTimeframe.M3).quality.freshness);
        assertEquals(Direction.UNAVAILABLE,r.rows.get(CandleTimeframe.M3).direction);
    }

    @Test public void sparseFrameNeverGetsFalseAlignment(){
        Map<CandleTimeframe,CandleEngine.Snapshot> frames=new EnumMap<>(CandleTimeframe.class);
        frames.put(CandleTimeframe.M5,snap(CandleTimeframe.M5,30,1d,0));
        frames.put(CandleTimeframe.H1,snap(CandleTimeframe.H1,100,1d,0));
        Report r=audit(frames,indicators(frames,NOW),NOW);
        assertEquals(Freshness.CURRENT_CLOSED,r.rows.get(CandleTimeframe.M5).quality.freshness);
        assertEquals(Direction.UNAVAILABLE,r.rows.get(CandleTimeframe.M5).direction);
        assertEquals(Relation.MENUNGGU,r.rows.get(CandleTimeframe.M5).h1);
        assertEquals(Direction.UNAVAILABLE,r.rows.get(CandleTimeframe.H4).direction);
    }

    @Test public void chartRestoredHistoryRemainsStaleEvenAtRecentBoundary(){
        List<Candle> nativeBars=bars(CandleTimeframe.H4,60,1d,0);
        ArrayList<Candle> sqlite=new ArrayList<>();
        for(Candle c:nativeBars)sqlite.add(new Candle(c.symbol,c.timeframe,c.openTimeMs,c.open,c.high,c.low,c.close,
                c.volume,c.tickVolume,false,"BiQuote OHLC SQLite",c.receivedAtMs));
        CandleEngine local=new CandleEngine(CandleTimeframe.H4);local.restoreNativeHistory(sqlite,NOW);
        Quality q=inspect(CandleTimeframe.H4,local.snapshot(NOW),NOW);
        assertEquals(60,q.validBars);assertEquals(Freshness.STALE,q.freshness);assertEquals(-1L,q.responseAgeMs);
    }

    @Test public void sourceWhitelistingRejectsCandidateAndFutureReceiptEvenIfSnapshotFabricated(){
        List<Candle> candidate=bars(CandleTimeframe.M1,52,1d,0);
        Candle c=candidate.get(0);
        candidate.set(0,new Candle(c.symbol,c.timeframe,c.openTimeMs,c.open,c.high,c.low,c.close,
                c.volume,c.tickVolume,false,"EVTradingLabs BID candidate",NOW));
        c=candidate.get(1);
        candidate.set(1,new Candle(c.symbol,c.timeframe,c.openTimeMs,c.open,c.high,c.low,c.close,
                c.volume,c.tickVolume,false,c.source,NOW+1));
        CandleEngine.Snapshot s=new CandleEngine.Snapshot(CandleTimeframe.M1,candidate,null,
                CandleEngine.DataKind.NATIVE,CandleEngine.SourceStatus.LIVE,"untrusted fixture",NOW,0,0,0);
        Quality q=inspect(CandleTimeframe.M1,s,NOW);
        assertEquals(2,q.invalidBars);assertEquals(50,q.validBars);
        assertEquals(Freshness.INVALID,q.freshness);
    }

    @Test public void duplicateAndWrongFrameNeverCountAsValidCandles(){
        List<Candle> closed=bars(CandleTimeframe.M1,60,1d,0);
        closed.add(10,closed.get(9));
        closed.add(12,bars(CandleTimeframe.H1,1,1d,0).get(0));
        CandleEngine.Snapshot s=new CandleEngine.Snapshot(CandleTimeframe.M1,closed,null,
                CandleEngine.DataKind.NATIVE,CandleEngine.SourceStatus.LIVE,"fixture",NOW,0,0,0);
        Quality q=inspect(CandleTimeframe.M1,s,NOW);
        assertEquals(60,q.validBars);assertEquals(2,q.invalidBars);
        assertEquals(Freshness.INVALID,q.freshness);
    }

    @Test public void priorCohortResultNeverReusedAsCurrentMatrixDirection(){
        Map<CandleTimeframe,CandleEngine.Snapshot> frames=new EnumMap<>(CandleTimeframe.class);
        frames.put(CandleTimeframe.M3,snap(CandleTimeframe.M3,90,1d,0));
        Report r=audit(frames,indicators(frames,NOW),NOW+1);
        assertEquals(Freshness.CURRENT_CLOSED,r.rows.get(CandleTimeframe.M3).quality.freshness);
        assertEquals(Direction.UNAVAILABLE,r.rows.get(CandleTimeframe.M3).direction);
    }

    @Test public void rejectedServerBarVisibleAndEmptySourceExplicit(){
        CandleEngine engine=new CandleEngine(CandleTimeframe.M1);
        List<Candle> list=bars(CandleTimeframe.M1,60,1d,0);
        Candle c=list.get(0);
        list.add(new Candle(c.symbol,c.timeframe,c.openTimeMs,c.open,c.high,c.low,c.close,
                c.volume,c.tickVolume,false,"candidate",NOW));
        engine.replaceFromServer(list,NOW,"BiQuote REST");
        Quality q=inspect(CandleTimeframe.M1,engine.snapshot(NOW),NOW);
        assertEquals(1,q.rejectedLastResponse);
        assertEquals(60,q.validBars);
        Report r=audit(Collections.emptyMap(),Collections.emptyMap(),NOW);
        assertEquals(12,r.rows.size());assertEquals(Freshness.UNAVAILABLE,r.rows.get(CandleTimeframe.M1).quality.freshness);
    }
}
