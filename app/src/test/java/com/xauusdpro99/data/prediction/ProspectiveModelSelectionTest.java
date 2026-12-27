package com.xauusdpro99.data.prediction;

import java.util.*;
import com.xauusdpro99.data.candle.CandleTimeframe;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ProspectiveModelSelectionTest {
    private static final long START=1_699_920_000_000L,STEP=60_000L;
    private static final String S="BIQUOTE_NATIVE_MID";
    private static final ProspectiveModelSelection.Scope BASE=
            new ProspectiveModelSelection.Scope("NEXT_CLOSE","M1","TREND_UP",S,"old-v1","new-v1",0,-1);
    private static final long AS_OF=START+1000*86_400_000L;
    private ProspectiveDirectionEvidence.Row row(ProspectiveModelSelection.Scope s,int n,int old,int fresh,int actual,
                                                long issueDelay,long settleDelay,double score){
        boolean hour="D1_HOUR".equals(s.kind);
        long duration=hour?3_600_000L:CandleTimeframe.valueOf(s.timeframe).durationMs;
        long open=hour?START+n*86_400_000L+Math.floorMod(s.clockHour-7,24)*3_600_000L:START+n*duration;
        long close=open+duration,issued=open+issueDelay;
        long origin=hour?open-s.lead*3_600_000L:open;
        long settled=actual==3?0:close+settleDelay;
        long actualReceipt=actual>=-1&&actual<=1?close:0;
        String actualSource=actualReceipt==0?"":s.source.equals("BIQUOTE_AGG_M1_MID")?"AGGREGATED dari BiQuote M1":
                s.source.equals("BIQUOTE_AGG_H4_MID")?"AGGREGATED dari BiQuote H4":"BiQuote OHLC REST";
        return new ProspectiveDirectionEvidence.Row(s.kind,s.timeframe,s.regime,s.source,s.incumbentVersion,
                s.challengerVersion,s.lead,s.clockHour,old,fresh,actual,issued,open,close,
                settled,score,issued,origin,origin,actualReceipt,hour?1.0:Double.NaN,
                actualReceipt==0?Double.NaN:100,actualReceipt==0?Double.NaN:100+actual, "",actualSource);
    }
    private List<ProspectiveDirectionEvidence.Row> strong(ProspectiveModelSelection.Scope s,int total){
        List<ProspectiveDirectionEvidence.Row> rows=new ArrayList<>();
        for(int n=0;n<total;n++){
            int actual=n%2==0?1:-1,old=n%4<2?actual:-actual;
            int challenger=n%10<9?actual:-actual;
            rows.add(row(s,n,old,challenger,actual,250,0,.67));
        }
        return rows;
    }
    @Test public void strongMatchedChronologicalEvidenceOnlyEligibleForReview(){
        ProspectiveModelSelection.Result r=ProspectiveModelSelection.evaluate(BASE,strong(BASE,200),AS_OF);
        assertTrue(r.reasons.toString(),r.eligibleForReview);
        assertEquals(200,r.overall.paired);
        assertEquals(120,r.early.paired);
        assertEquals(80,r.holdout.paired);
        assertEquals(180,r.overall.challengerHits);
        assertEquals(100,r.overall.incumbentHits);
        assertEquals(.40,r.overall.gain,.00001);
        assertTrue(r.overall.challengerLower95>=.60);
        assertFalse(r.calibratedProbabilityAvailable);
        assertTrue(r.render().contains("SHADOW"));
    }
    @Test public void smallSampleNotPromotedEvenIfAllCorrect(){
        List<ProspectiveDirectionEvidence.Row> rows=new ArrayList<>();
        for(int i=0;i<50;i++)rows.add(row(BASE,i,-1,1,1,1,0,Double.NaN));
        ProspectiveModelSelection.Result r=ProspectiveModelSelection.evaluate(BASE,rows,AS_OF);
        assertFalse(r.eligibleForReview);
        assertEquals(1.0,r.overall.challengerAccuracy,.00001);
        assertTrue(r.reasons.contains("sampel pasangan belum cukup"));
        assertFalse(r.calibratedProbabilityAvailable);
    }
    @Test public void recentHoldoutFailureCannotHideBehindEarlyWins(){
        List<ProspectiveDirectionEvidence.Row> rows=new ArrayList<>();
        for(int n=0;n<200;n++){
            rows.add(row(BASE,n,n%4<2?1:-1,n<120?1:-1,1,1,0,.8));
        }
        ProspectiveModelSelection.Result r=ProspectiveModelSelection.evaluate(BASE,rows,AS_OF);
        assertFalse(r.eligibleForReview);
        assertEquals(1.0,r.early.challengerAccuracy,.00001);
        assertEquals(0,r.holdout.challengerAccuracy,.00001);
    }
    @Test public void cherryPickedPerfectDirectionCannotHideAbstentions(){
        List<ProspectiveDirectionEvidence.Row> rows=new ArrayList<>();
        for(int n=0;n<500;n++)rows.add(row(BASE,n,-1,n%3==0?1:0,1,1,0,Double.NaN));
        ProspectiveModelSelection.Result r=ProspectiveModelSelection.evaluate(BASE,rows,AS_OF);
        assertEquals(1.0,r.overall.challengerAccuracy,.00001);
        assertTrue(r.overall.paired>=100);
        assertFalse(r.eligibleForReview);
        assertTrue(r.reasons.contains("cakupan/abstain/hasil unknown tidak lulus"));
    }
    @Test public void versionsSourcesLeadRegimeAndAuditScopeNeverPool(){
        List<ProspectiveDirectionEvidence.Row> rows=strong(BASE,40);
        ProspectiveModelSelection.Scope old2=new ProspectiveModelSelection.Scope("NEXT_CLOSE","M1","TREND_UP",S,"old-v2","new-v1",0,-1);
        ProspectiveModelSelection.Scope sideways=new ProspectiveModelSelection.Scope("NEXT_CLOSE","M1","SIDEWAYS",S,"old-v1","new-v1",0,-1);
        ProspectiveModelSelection.Scope audit=new ProspectiveModelSelection.Scope("AUDIT_NEXT_CLOSE","M1","TREND_UP",S,"old-v1","new-v1",0,-1);
        ProspectiveModelSelection.Scope agg=new ProspectiveModelSelection.Scope("NEXT_CLOSE","M2","TREND_UP","BIQUOTE_AGG_M1_MID","old-v1","new-v1",0,-1);
        rows.addAll(strong(old2,200));rows.addAll(strong(sideways,200));rows.addAll(strong(audit,200));rows.addAll(strong(agg,200));
        ProspectiveModelSelection.Result r=ProspectiveModelSelection.evaluate(BASE,rows,AS_OF);
        assertEquals(40,r.overall.paired);assertFalse(r.eligibleForReview);
        ProspectiveModelSelection.Result a=ProspectiveModelSelection.evaluate(audit,rows,AS_OF);
        assertEquals(200,a.overall.paired);assertEquals(ProspectiveModelSelection.Decision.AUDIT_ONLY,a.decision);
        assertFalse(a.eligibleForReview);assertTrue(a.eligibleForResearch);
        assertEquals(5,ProspectiveModelSelection.evaluateAll(rows,AS_OF).size());
    }
    @Test public void sameTargetDuplicateWithheldButFutureDuplicateDoesNotLeak(){
        List<ProspectiveDirectionEvidence.Row> rows=strong(BASE,200);
        rows.add(row(BASE,3,1,1,-1,2,0,.5));
        ProspectiveModelSelection.Result r=ProspectiveModelSelection.evaluate(BASE,rows,AS_OF);
        assertEquals(2,r.duplicateRows);assertEquals(199,r.overall.paired);
        assertFalse(r.eligibleForReview);
        rows=strong(BASE,200);
        long cutoff=START+200*STEP;
        // A future forecast with a past target is malformed, but not known as of cutoff.
        long o=START+3*STEP;
        rows.add(new ProspectiveDirectionEvidence.Row(BASE.kind,BASE.timeframe,BASE.regime,BASE.source,
            BASE.incumbentVersion,BASE.challengerVersion,0,-1,1,1,-1,cutoff+1,o,o+STEP,cutoff+2,.4));
        r=ProspectiveModelSelection.evaluate(BASE,rows,cutoff);
        assertTrue(r.eligibleForReview);assertEquals(1,r.futureRows);assertEquals(0,r.duplicateRows);
    }
    @Test public void unknownPendingAndLateSettlementsAreNotFabricatedMisses(){
        List<ProspectiveDirectionEvidence.Row> rows=strong(BASE,200);
        for(int n=200;n<240;n++)rows.add(row(BASE,n,1,1,n%2==0?2:3,1,0,.7));
        long cutoff=START+240*STEP;
        ProspectiveModelSelection.Result r=ProspectiveModelSelection.evaluate(BASE,rows,cutoff);
        assertEquals(240,r.overall.due);assertEquals(200,r.overall.known);
        assertEquals(40,r.overall.unknown);assertEquals(180,r.overall.challengerHits);
        assertFalse(r.eligibleForReview);
        rows=strong(BASE,200);
        rows.set(199,row(BASE,199,1,1,1,1,100000,.7));
        r=ProspectiveModelSelection.evaluate(BASE,rows,START+200*STEP);
        assertEquals(199,r.overall.known);assertEquals(1,r.overall.unknown);
    }
    @Test public void neutralActualIsKnownAndDirectionalForecastsMiss(){
        List<ProspectiveDirectionEvidence.Row> rows=new ArrayList<>();
        rows.add(row(BASE,0,1,-1,0,0,0,Double.NaN));
        ProspectiveModelSelection.Result r=ProspectiveModelSelection.evaluate(BASE,rows,AS_OF);
        assertEquals(1,r.overall.paired);assertEquals(1,r.overall.known);
        assertEquals(0,r.overall.incumbentHits);assertEquals(0,r.overall.challengerHits);
    }
    @Test public void lateEarlyLabelPurgedBeforeChronologicalHoldout(){
        List<ProspectiveDirectionEvidence.Row> rows=strong(BASE,120);
        for(int n=0;n<30;n++)rows.set(n,row(BASE,n,-1,1,1,1,1000*STEP,.8));
        ProspectiveModelSelection.Result r=ProspectiveModelSelection.evaluate(BASE,rows,AS_OF);
        assertEquals(120,r.overall.paired);assertEquals(30,r.purgedEarlyRows);
        assertEquals(42,r.early.paired);assertFalse(r.eligibleForReview);
    }
    @Test public void invalidProbabilityOrOpeningWindowRefusesScope(){
        List<ProspectiveDirectionEvidence.Row> rows=strong(BASE,200);
        rows.set(1,row(BASE,1,1,1,1,30001,0,.5));
        rows.set(2,row(BASE,2,1,1,1,1,0,1.5));
        ProspectiveModelSelection.Result r=ProspectiveModelSelection.evaluate(BASE,rows,AS_OF);
        assertEquals(2,r.invalidRows);assertFalse(r.eligibleForReview);
    }
    @Test public void hourlyLeadAndClockScopesSeparateAndRequireBeforeOpen(){
        ProspectiveModelSelection.Scope hour1=new ProspectiveModelSelection.Scope("D1_HOUR","D1","TREND_UP",S,"old-v1","new-v1",2,10);
        ProspectiveModelSelection.Scope hour2=new ProspectiveModelSelection.Scope("D1_HOUR","D1","TREND_UP",S,"old-v1","new-v1",3,11);
        List<ProspectiveDirectionEvidence.Row> rows=new ArrayList<>();
        for(int n=0;n<200;n++){
            rows.add(row(hour1,n,-1,1,1,-100,0,.7));
            rows.add(row(hour2,n,-1,1,1,0,0,.7));
        }
        ProspectiveModelSelection.Result a=ProspectiveModelSelection.evaluate(hour1,rows,AS_OF);
        assertEquals(200,a.overall.paired);assertTrue(a.eligibleForReview);
        ProspectiveModelSelection.Result b=ProspectiveModelSelection.evaluate(hour2,rows,AS_OF);
        assertEquals(200,b.invalidRows);assertFalse(b.eligibleForReview);
    }
    @Test public void boundsAndExactDiscordantTail(){
        assertTrue(Double.isNaN(ProspectiveModelSelection.wilsonLower(0,0)));
        assertTrue(ProspectiveModelSelection.wilsonLower(60,100)<.60);
        assertTrue(ProspectiveModelSelection.wilsonLower(80,100)>.60);
        assertEquals(.5,ProspectiveModelSelection.signTail(1,0),1e-10);
        assertEquals(.25,ProspectiveModelSelection.signTail(2,0),1e-10);
        assertEquals(.3125,ProspectiveModelSelection.signTail(3,1),1e-10);
        assertEquals(.875,ProspectiveModelSelection.signTail(1,2),1e-10);
    }
    @Test public void incumbentValidatedOnlyOnMatchedEvidenceWithLowerBoundAndCoverage(){
        List<ProspectiveDirectionEvidence.Row> rows=new ArrayList<>();
        for(int n=0;n<300;n++)rows.add(row(BASE,n,n%10<8?1:-1,n%10<9?1:-1,1,250,0,.7));
        ProspectiveModelSelection.Result r=ProspectiveModelSelection.evaluate(BASE,rows,AS_OF);
        assertTrue(r.incumbentValidated);
        assertTrue(r.eligibleForResearch);
        assertTrue(r.eligibleForReview);
    }
    @Test public void sourceReceiptProofRequiredForKnownActual(){
        List<ProspectiveDirectionEvidence.Row> rows=strong(BASE,200);
        long o=START+STEP;
        // The short constructor lacks origin and actual receipt/source/OHLC evidence.
        rows.set(1,new ProspectiveDirectionEvidence.Row(BASE.kind,BASE.timeframe,BASE.regime,BASE.source,
                BASE.incumbentVersion,BASE.challengerVersion,0,-1,1,1,1,o+250,o,o+STEP,o+STEP,.8));
        ProspectiveModelSelection.Result r=ProspectiveModelSelection.evaluate(BASE,rows,AS_OF);
        assertEquals(1,r.invalidRows);assertFalse(r.eligibleForReview);
    }
}
