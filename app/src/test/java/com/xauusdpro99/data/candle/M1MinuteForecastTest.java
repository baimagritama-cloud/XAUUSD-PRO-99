package com.xauusdpro99.data.candle;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class M1MinuteForecastTest {
    private static final long M=60_000L, OPEN=1_800_000L;
    private static final String MIXED="belum terkonfirmasi";

    private static CandleEngine.Snapshot snapshot(long open,boolean falling){
        CandleTimeframe tf=CandleTimeframe.M1;
        List<Candle> bars=new ArrayList<>();
        for(int i=0;i<8;i++){
            long t=open-(8-i)*M;
            double o=i<7?100:(falling?99.65:100.35);
            double c=i<6?100:i==6?(falling?99.65:100.35):(falling?99.18:100.82);
            double pad=i<6?.5:.08;
            bars.add(new Candle("XAUUSD",tf,t,o,Math.max(o,c)+pad,Math.min(o,c)-pad,c,
                    0,0,false,"fixture",t+M));
        }
        return new CandleEngine.Snapshot(tf,bars,null,CandleEngine.DataKind.NATIVE,CandleEngine.SourceStatus.LIVE,
                "fixture",open,open-M,0,0);
    }

    @Test public void fastNativeCloseKeepsValidatedSharedHistoricalPrefix(){
        CandleEngine.Snapshot fresh=snapshot(OPEN,false);
        List<Candle> old=new ArrayList<>();
        long first=fresh.closed.get(0).openTimeMs;
        for(int i=4;i>=1;i--){
            long t=first-i*M;old.add(new Candle("XAUUSD",CandleTimeframe.M1,t,100,101,99,100,1,1,false,"BiQuote OHLC SQLite",t+M));
        }
        old.add(new Candle("XAUUSD",CandleTimeframe.M1,first,99,100,98,99,1,1,false,"BiQuote OHLC REST",first+M));
        CandleEngine.Snapshot shared=new CandleEngine.Snapshot(CandleTimeframe.M1,old,null,CandleEngine.DataKind.NATIVE,CandleEngine.SourceStatus.STALE,"historical",first,first,0,0);
        CandleEngine.Snapshot merged=M1ForecastFeed.withHistoricalPrefix(fresh,shared,OPEN+1000);
        assertEquals(12,merged.closed.size());assertSame(fresh.closed.get(0),merged.closed.get(4));
        assertEquals(fresh.lastResponseAtMs,merged.lastResponseAtMs);
        assertEquals(fresh.sourceStatus,merged.sourceStatus);
        assertEquals(0,merged.gapCount);
    }
    @Test public void reforecastsAtMinuteRolloverAndDoesNotReusePreviousClose(){
        M1MinuteForecast f=new M1MinuteForecast();
        assertEquals("bearish",f.label(snapshot(OPEN,true),OPEN+2000,OPEN+1900,99.18));
        long next=OPEN+M;
        assertEquals(MIXED,f.label(snapshot(OPEN,true),next,next-100,99.15));
        assertEquals(MIXED,f.label(snapshot(OPEN,true),next+2000,next+1900,100.82));
        assertEquals("bullish",f.label(snapshot(next,false),next+5000,next+4900,100.82));
    }

    @Test public void cardTracksThreeMinuteBoundariesEvenIfDirectionDoesNotChange(){
        M1MinuteForecast f=new M1MinuteForecast();
        M1MinuteForecast.Reading a=f.update(snapshot(OPEN,true),OPEN+2000,OPEN+1900,99.18,null,null);
        assertEquals(OPEN,a.minuteOpenMs);
        assertEquals("bearish",a.direction);
        long second=OPEN+M, third=second+M;
        M1MinuteForecast.Reading waiting=f.update(snapshot(OPEN,true),second+1000,second+900,99.18,null,null);
        assertEquals(second,waiting.minuteOpenMs);
        assertEquals(M1MinuteForecast.DataStatus.CANDLE_PENDING,waiting.dataStatus);
        assertEquals(MIXED,waiting.direction);
        M1MinuteForecast.Reading b=f.update(snapshot(second,true),second+8500,second+8400,99.18,null,null);
        assertEquals(second,b.minuteOpenMs);
        assertEquals(M1MinuteForecast.DataStatus.EVALUATED,b.dataStatus);
        assertEquals(a.direction,b.direction);
        M1MinuteForecast.Reading c=f.update(snapshot(third,false),third+7000,third+6950,100.82,null,null);
        assertEquals(third,c.minuteOpenMs);
        assertEquals("bullish",c.direction);
    }

    @Test public void aGapIsNeverReportedAsAnEvaluatedMixedForecast(){
        CandleEngine.Snapshot base=snapshot(OPEN,false);
        List<Candle> gapped=new ArrayList<>(base.closed);
        Candle first=gapped.remove(0);
        gapped.remove(2);
        long earlier=first.openTimeMs-M;
        gapped.add(0,first);
        gapped.add(0,new Candle("XAUUSD",CandleTimeframe.M1,earlier,100,100.5,99.5,100,0,0,false,"fixture",earlier+M));
        CandleEngine.Snapshot bad=new CandleEngine.Snapshot(CandleTimeframe.M1,gapped,null,CandleEngine.DataKind.NATIVE,
                CandleEngine.SourceStatus.LIVE,"fixture",OPEN,OPEN-M,0,1);
        M1MinuteForecast f=new M1MinuteForecast();
        assertTrue(M1ForecastFeed.ready(bad,OPEN,OPEN+2000));
        assertFalse(M1ForecastFeed.usable(bad,OPEN,OPEN+2000));
        assertTrue(M1ForecastFeed.usable(base,OPEN,OPEN+2000));
        assertEquals(M1MinuteForecast.DataStatus.CANDLE_GAP,f.update(bad,OPEN+2000,OPEN+1900,100.82,null,null).dataStatus);
        assertEquals(M1MinuteForecast.DataStatus.EVALUATED,f.update(base,OPEN+7000,OPEN+6900,100.82,null,null).dataStatus);
    }

    @Test public void acceptsOneSecondSourceClockLeadButNeverBorrowsTicksAcrossMinutes(){
        long now=OPEN+7000, received=OPEN+6900;
        Long adjusted=M1MinuteForecast.quoteTimeForChart(received+1000,received,now);
        assertEquals(Long.valueOf(received),adjusted);
        assertEquals("bullish",new M1MinuteForecast().label(snapshot(OPEN,false),now,adjusted,100.82));
        Long previous=M1MinuteForecast.quoteTimeForChart(OPEN+500,OPEN-500,OPEN+600);
        assertEquals(MIXED,new M1MinuteForecast().label(snapshot(OPEN,false),OPEN+600,previous,100.82));
        assertNull(M1MinuteForecast.quoteTimeForChart(received+2001,received,now));
        assertEquals(Long.valueOf(received),M1MinuteForecast.quoteTimeForChart(received+2500,received,now,1d));
        assertNull(M1MinuteForecast.quoteTimeForChart(received+10001,received,now,1d));
        assertNull(M1MinuteForecast.quoteTimeForChart(received+2500,received,now,16d));
        assertNull(M1MinuteForecast.quoteTimeForChart(null,received,now));
        assertNull(M1MinuteForecast.quoteTimeForChart(now,now+1,now));
        Long stale=M1MinuteForecast.quoteTimeForChart(OPEN+1000,OPEN+18000,OPEN+18000);
        assertEquals(MIXED,new M1MinuteForecast().label(snapshot(OPEN,false),OPEN+18000,stale,100.82));
    }

    @Test public void dedicatedM1RefreshRetriesWithoutWaitingForOtherTimeframes(){
        M1ForecastFeed.Schedule s=new M1ForecastFeed.Schedule();
        assertFalse(s.claim(OPEN));
        assertFalse(s.claim(OPEN+249));
        assertTrue(s.claim(OPEN+250));
        assertFalse(s.claim(OPEN+1749));
        assertTrue(s.claim(OPEN+1750));
        assertTrue(s.claim(OPEN+3750));
        assertFalse(s.claim(OPEN+7749));
        assertTrue(s.claim(OPEN+7750));
        assertTrue(s.claim(OPEN+13750));
        assertFalse(s.claim(OPEN+23749));
        assertTrue(s.claim(OPEN+23750));
        assertTrue(s.claim(OPEN+35750));
        assertTrue(s.claim(OPEN+47750));
        assertFalse(s.claim(OPEN+55000));
        assertFalse(s.claim(OPEN+56000));
        assertTrue(s.claim(OPEN+M+26000));
        assertTrue(s.claim(OPEN+2*M+1000));
        assertFalse(s.claim(OPEN+M+1000));
        assertTrue(M1ForecastFeed.ready(snapshot(OPEN,false),OPEN,OPEN+7000));
        assertFalse(M1ForecastFeed.ready(snapshot(OPEN,false),OPEN+M,OPEN+M+7000));
    }

    @Test public void oneCallPerMinuteEvenIfPriceReversesAndNoStaleDisplay(){
        M1MinuteForecast f=new M1MinuteForecast();
        CandleEngine.Snapshot s=snapshot(OPEN,true);
        assertEquals("bearish",f.label(s,OPEN+2000,OPEN+1900,99.18));
        assertEquals("bearish",f.label(s,OPEN+8000,OPEN+7900,101));
        assertEquals(MIXED,f.label(s,OPEN+30000,OPEN+2000,101));
        assertEquals(MIXED,f.label(s,OPEN+34000,null,101));
        assertEquals("bearish",f.label(s,OPEN+50000,OPEN+49900,101));
    }

    @Test public void mixedWhenNoEvidenceOrNoTimelyOpeningData(){
        M1MinuteForecast f=new M1MinuteForecast();
        CandleEngine.Snapshot s=snapshot(OPEN,true);
        assertEquals(MIXED,f.label(s,OPEN+5000,OPEN+6000,99.18));
        assertEquals(MIXED,f.label(s,OPEN+8000,OPEN+7900,101));
        assertEquals(MIXED,f.label(s,OPEN+26000,OPEN+25900,99.18));
    }
    @Test public void evaluatedMixedSurvivesTheOpeningWindowButNotTheMinuteRollover(){
        M1MinuteForecast f=new M1MinuteForecast();
        CandleEngine.Snapshot s=snapshot(OPEN,true);
        M1MinuteForecast.Reading first=f.update(s,OPEN+8000,OPEN+7900,101,null,null);
        assertEquals(MIXED,first.direction);
        assertEquals(M1MinuteForecast.DataStatus.EVALUATED,first.dataStatus);
        M1MinuteForecast.Reading late=f.update(s,OPEN+56000,OPEN+55000,101,null,null);
        assertEquals(MIXED,late.direction);
        assertEquals(M1MinuteForecast.DataStatus.EVALUATED,late.dataStatus);
        assertEquals(OPEN,late.minuteOpenMs);
        assertEquals(M1MinuteForecast.DataStatus.TOO_LATE,
                new M1MinuteForecast().update(s,OPEN+56000,OPEN+55000,101,null,null).dataStatus);
        assertEquals(M1MinuteForecast.DataStatus.CANDLE_PENDING,
                f.update(s,OPEN+M+2000,OPEN+M+1900,101,null,null).dataStatus);
    }

    @Test public void mixedCanImproveBeforeTheWindowClosesButNotAfter(){
        M1MinuteForecast f=new M1MinuteForecast();
        CandleEngine.Snapshot s=snapshot(OPEN,true);
        assertEquals(MIXED,f.label(s,OPEN+8000,OPEN+7900,101));
        assertEquals("bearish",f.label(s,OPEN+12000,OPEN+11900,99.18));
        M1MinuteForecast another=new M1MinuteForecast();
        assertEquals(MIXED,another.label(s,OPEN+8000,OPEN+7900,101));
        assertEquals(MIXED,another.label(s,OPEN+30000,OPEN+29900,99.18));
    }

    @Test public void lateNativeCloseProducesExplicitRemainingMinuteEstimateAndExpires(){
        M1MinuteForecast f=new M1MinuteForecast();
        assertEquals(M1MinuteForecast.DataStatus.CANDLE_PENDING,
                f.update(snapshot(OPEN-M,true),OPEN+5000,OPEN+4900,99.18,null,null).dataStatus);
        M1MinuteForecast.Reading late=f.update(snapshot(OPEN,true),OPEN+49000,OPEN+48900,99.18,null,null);
        assertEquals("bearish",late.direction);
        assertEquals(M1MinuteForecast.DataStatus.EVALUATED,late.dataStatus);
        assertTrue(late.lateEstimate);
        assertTrue(f.update(snapshot(OPEN,true),OPEN+58000,OPEN+57900,99.18,null,null).lateEstimate);
        M1MinuteForecast.Reading next=f.update(snapshot(OPEN+M,false),OPEN+M+3000,OPEN+M+2900,100.82,null,null);
        assertEquals("bullish",next.direction);
        assertFalse(next.lateEstimate);
    }

    @Test public void lateEstimateRejectsTargetOutsideRemainingMinuteRange(){
        M1MinuteForecast f=new M1MinuteForecast();
        M1MinuteForecast.Reading late=f.update(snapshot(OPEN,true),OPEN+49000,OPEN+48900,99.18,
                java.util.Collections.emptyList(),java.util.Arrays.asList(98.30));
        assertEquals("bearish",late.direction);
        assertTrue(late.lateEstimate);
        assertTrue(Double.isNaN(late.target));
    }

    @Test public void lateEstimateNeverUsesMissingOrStaleData(){
        M1MinuteForecast f=new M1MinuteForecast();
        assertEquals(M1MinuteForecast.DataStatus.CANDLE_PENDING,
                f.update(snapshot(OPEN-M,false),OPEN+49000,OPEN+48900,100.82,null,null).dataStatus);
        assertEquals(M1MinuteForecast.DataStatus.QUOTE_PENDING,
                f.update(snapshot(OPEN,false),OPEN+49000,OPEN+30000,100.82,null,null).dataStatus);
        assertEquals(M1MinuteForecast.DataStatus.TOO_LATE,
                f.update(snapshot(OPEN,false),OPEN+56000,OPEN+55900,100.82,null,null).dataStatus);
    }

    @Test public void selectsOnlyAReachableLevelInTheForecastDirectionAndKeepsIt(){
        M1MinuteForecast f=new M1MinuteForecast();
        CandleEngine.Snapshot s=snapshot(OPEN,true);
        M1MinuteForecast.Reading first=f.update(s,OPEN+2000,OPEN+1900,99.18,
                java.util.Arrays.asList(99.50),java.util.Arrays.asList(99.16,99.60,94.00,98.85,98.60));
        assertEquals("bearish",first.direction);
        assertEquals(98.85,first.target,.001);
        assertEquals(99.18,first.anchor,.001);
        assertEquals(OPEN+1900,first.anchorAt);
        assertFalse(first.reached);
        M1MinuteForecast.Reading touched=f.update(s,OPEN+7000,OPEN+6900,98.80,
                java.util.Collections.emptyList(),java.util.Arrays.asList(98.05));
        assertEquals(98.85,touched.target,.001);
        assertEquals(first.anchor,touched.anchor,0);
        assertEquals(first.anchorAt,touched.anchorAt);
        assertTrue(touched.reached);
        long next=OPEN+M;
        M1MinuteForecast.Reading expired=f.update(s,next+1000,next+900,98.80,
                java.util.Collections.emptyList(),java.util.Collections.emptyList());
        assertTrue(Double.isNaN(expired.target));
        assertFalse(expired.reached);
    }

    @Test public void doesNotInventATargetWhenNoTechnicalLevelIsWithinReach(){
        M1MinuteForecast f=new M1MinuteForecast();
        M1MinuteForecast.Reading reading=f.update(snapshot(OPEN,false),OPEN+2000,OPEN+1900,100.82,
                java.util.Arrays.asList(105.00,99.00),java.util.Arrays.asList(100.20));
        assertEquals("bullish",reading.direction);
        assertTrue(Double.isNaN(reading.target));
    }
    @Test public void flatRangeIsSidewaysOnlyWithValidClosedCandlesAndLivePriceInside(){
        CandleEngine.Snapshot reference=snapshot(OPEN,true);
        List<Candle> bars=new ArrayList<>(reference.closed);
        for(int i=6;i<8;i++){
            long at=OPEN-(8-i)*M;
            bars.set(i,new Candle("XAUUSD",CandleTimeframe.M1,at,99.95,100.15,99.80,100.03,0,0,false,"fixture",at+M));
        }
        CandleEngine.Snapshot flat=new CandleEngine.Snapshot(CandleTimeframe.M1,bars,null,CandleEngine.DataKind.NATIVE,
                CandleEngine.SourceStatus.LIVE,"fixture",OPEN,OPEN-M,0,0);
        M1MinuteForecast f=new M1MinuteForecast();
        assertEquals("sideways",f.label(flat,OPEN+2000,OPEN+1900,100.01));
        assertEquals(MIXED,new M1MinuteForecast().label(flat,OPEN+2000,OPEN+1900,100.28));
    }

    private static CandleEngine.Snapshot closeSetup(boolean rejection,boolean mirror){
        List<Candle> bars=new ArrayList<>(snapshot(OPEN,false).closed);
        // Six ordinary one-dollar range candles followed by two specific closes.
        // Rejection: a small bullish body with a long upper wick rejects recent high.
        // Breakout: a moderate bullish body closes outside the prior two highs.
        double[][] values=rejection?new double[][]{{100.00,100.60,99.90,100.23},{100.20,101.03,100.15,100.26}}:
                new double[][]{{100.00,100.48,99.90,100.05},{100.06,100.70,100.04,100.62}};
        for(int i=0;i<2;i++){
            double[] a=values[i];
            long at=OPEN-(2-i)*M;
            double o=mirror?200-a[0]:a[0],h=mirror?200-a[2]:a[1],
                    l=mirror?200-a[1]:a[2],c=mirror?200-a[3]:a[3];
            bars.set(6+i,new Candle("XAUUSD",CandleTimeframe.M1,at,o,h,l,c,0,0,false,"fixture",at+M));
        }
        return new CandleEngine.Snapshot(CandleTimeframe.M1,bars,null,CandleEngine.DataKind.NATIVE,
                CandleEngine.SourceStatus.LIVE,"fixture",OPEN,OPEN-M,0,0);
    }

    @Test public void anticipatesRejectionFromClosedCandleBeforeNextPriceMoves(){
        for(boolean mirror:new boolean[]{false,true}){
            CandleEngine.Snapshot s=closeSetup(true,mirror);
            double mid=s.closed.get(s.closed.size()-1).close;
            assertNull("Old continuation gate does not identify this reversal",
                    FastTimeframeTrend.direction(s,CandleTimeframe.M1,OPEN+1000,mid));
            M1MinuteForecast f=new M1MinuteForecast();
            M1MinuteForecast.Reading first=f.update(s,OPEN+1000,OPEN+900,mid,null,null);
            assertEquals(mirror?"bullish":"bearish",first.direction);
            assertEquals(mirror?"BULLISH_REJECTION":"BEARISH_REJECTION",first.evidence);
            assertFalse(first.lateEstimate);
            assertEquals(mid,first.anchor,0);
            assertEquals(first.direction,f.label(s,OPEN+30000,OPEN+29900,mirror?mid-.8:mid+.8));
        }
    }

    @Test public void preclosePreviewIsIsolatedFromConfirmedForecastAndRejectsStaleOpenData(){
        long now=OPEN-2500;
        CandleEngine.Snapshot setup=closeSetup(true,false);
        java.util.List<Candle> bars=new java.util.ArrayList<>();
        // Add a ninth bar so eight verified closed candles precede the partial observation.
        Candle first=setup.closed.get(0);
        bars.add(new Candle("XAUUSD",CandleTimeframe.M1,first.openTimeMs-M,
                first.open,first.high,first.low,first.close,0,0,false,"BiQuote OHLC REST",first.openTimeMs));
        bars.addAll(setup.closed.subList(0,setup.closed.size()-1));
        Candle last=setup.closed.get(setup.closed.size()-1);
        Candle running=new Candle("XAUUSD",CandleTimeframe.M1,last.openTimeMs,last.open,last.high,last.low,last.close,
                0,0,true,"BiQuote OHLC REST",now);
        CandleEngine.Snapshot partial=new CandleEngine.Snapshot(CandleTimeframe.M1,bars,running,CandleEngine.DataKind.NATIVE,
                CandleEngine.SourceStatus.LIVE,"BiQuote OHLC REST",now,last.openTimeMs-M,0,0);
        M1MinuteForecast.Preview preview=M1MinuteForecast.preview(partial,now,now,last.close,null,null);
        assertNotNull(preview);
        assertEquals("bearish",preview.direction);
        assertEquals(OPEN,preview.targetMinute);
        assertNull(M1MinuteForecast.preview(partial,OPEN,OPEN,last.close,null,null));
        assertNull(M1MinuteForecast.preview(partial,now,now-6000,last.close,null,null));
        M1MinuteForecast f=new M1MinuteForecast();
        assertEquals(M1MinuteForecast.DataStatus.CANDLE_PENDING,
                f.update(partial,OPEN+250,OPEN+250,last.close,null,null).dataStatus);
        assertEquals("bearish",f.update(setup,OPEN+250,OPEN+250,last.close,null,null).direction);
    }

    @Test public void anticipatesModerateStructuralBreakoutWithoutTwoLargeCloses(){
        for(boolean mirror:new boolean[]{false,true}){
            CandleEngine.Snapshot s=closeSetup(false,mirror);
            double mid=s.closed.get(s.closed.size()-1).close;
            assertNull(FastTimeframeTrend.direction(s,CandleTimeframe.M1,OPEN+1000,mid));
            M1MinuteForecast.Reading r=new M1MinuteForecast().update(s,OPEN+1000,OPEN+900,mid,null,null);
            assertEquals(mirror?"bearish":"bullish",r.direction);
            assertEquals(mirror?"BEARISH_BREAKOUT":"BULLISH_BREAKOUT",r.evidence);
        }
    }

    @Test public void freshQuoteMayVetoClosedRejectionButNeverCreateOppositeForecast(){
        CandleEngine.Snapshot s=closeSetup(true,false);
        double mid=s.closed.get(s.closed.size()-1).close;
        M1MinuteForecast f=new M1MinuteForecast();
        M1MinuteForecast.Reading r=f.update(s,OPEN+1000,OPEN+900,mid+.40,null,null);
        assertEquals(MIXED,r.direction);
        assertEquals("CLOSED_SETUP_LIVE_VETO",r.evidence);
        assertEquals(M1MinuteForecast.DataStatus.EVALUATED,r.dataStatus);
        assertEquals(MIXED,f.label(s,OPEN+33000,OPEN+32900,mid-.80));
        // Do not convert a late observation into an opening forecast.
        M1MinuteForecast.Reading late=new M1MinuteForecast().update(s,OPEN+33000,OPEN+32900,mid,null,null);
        assertEquals("bearish",late.direction);
        assertTrue(late.lateEstimate);
    }
    @Test public void liveTouchLatchDoesNotRequireUiPolling(){
        M1MinuteForecast f=new M1MinuteForecast();
        CandleEngine.Snapshot s=snapshot(OPEN,true);
        M1MinuteForecast.Reading first=f.update(s,OPEN+2000,OPEN+1900,99.18,
                java.util.Arrays.asList(99.50),java.util.Arrays.asList(99.16,99.60,94.00,98.85,98.60));
        assertEquals(98.85,first.target,.001);
        assertFalse(f.observeQuote(OPEN+1900,OPEN+2200,98.80)); // pre-issuance
        assertTrue(f.observeQuote(OPEN+3000,OPEN+3100,98.80));
        M1MinuteForecast.Reading reversed=f.update(s,OPEN+4000,OPEN+3900,99.20,null,null);
        assertTrue(reversed.reached);assertEquals(first.target,reversed.target,0);
        assertFalse(f.observeQuote(OPEN+M,OPEN+M,98.80)); // expired
    }
}
