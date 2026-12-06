package com.xauusdpro99.data.signal;

import android.content.Context;
import android.database.Cursor;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SignalDecisionStoreTest {
    @Test public void atomicDecisionAcrossIndependentHelpers() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "signal_atomic_helpers_test.db";
        context.deleteDatabase(name);
        long now = 1800000000000L;
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try (SignalDecisionStore first = new SignalDecisionStore(context,name);
             SignalDecisionStore second = new SignalDecisionStore(context,name)) {
            first.getWritableDatabase();
            second.getWritableDatabase();
            SignalScoringEngine.Result buy = result(SignalScoringEngine.Direction.BUY,SignalScoringEngine.Status.BUY,now);
            java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.Future<Boolean> a = pool.submit(() -> {
                start.await();
                return first.processAtomically(Collections.singletonList(buy),now).get(0).published;
            });
            java.util.concurrent.Future<Boolean> b = pool.submit(() -> {
                start.await();
                return second.processAtomically(Collections.singletonList(buy),now).get(0).published;
            });
            start.countDown();
            assertNotEquals(a.get(30,java.util.concurrent.TimeUnit.SECONDS),
                            b.get(30,java.util.concurrent.TimeUnit.SECONDS));
            try (Cursor c = first.getReadableDatabase().rawQuery("SELECT COUNT(*),SUM(eligible) FROM decisions",null)) {
                assertTrue(c.moveToFirst());
                assertEquals(2,c.getInt(0));
                assertEquals(1,c.getInt(1));
            }
        } finally { pool.shutdownNow(); context.deleteDatabase(name); }
    }

    @Test public void atomicRollbackDoesNotConsumeEligibility() {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="signal_atomic_rollback_test.db";
        context.deleteDatabase(name);
        long now=1800000000000L;
        SignalScoringEngine.Result buy=result(SignalScoringEngine.Direction.BUY,SignalScoringEngine.Status.BUY,now);
        SignalScoringEngine.Result sell=result(SignalScoringEngine.Direction.SELL,SignalScoringEngine.Status.SELL,now);
        try {
            try(SignalDecisionStore store=new SignalDecisionStore(context,name)){
                store.getWritableDatabase().execSQL("CREATE TRIGGER reject_sell BEFORE INSERT ON decisions WHEN NEW.direction='SELL' BEGIN SELECT RAISE(ABORT,'test rollback'); END");
                try {
                    store.processAtomically(Arrays.asList(buy,sell),now);
                    fail("Expected SQLite transaction failure");
                } catch(android.database.sqlite.SQLiteException expected) {}
                try(Cursor c=store.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM decisions",null)){
                    assertTrue(c.moveToFirst());assertEquals(0,c.getInt(0));
                }
                store.getWritableDatabase().execSQL("DROP TRIGGER reject_sell");
            }
            try(SignalDecisionStore reopened=new SignalDecisionStore(context,name)){
                assertTrue(reopened.processAtomically(Collections.singletonList(buy),now).get(0).published);
            }
            try(SignalDecisionStore reopened=new SignalDecisionStore(context,name)){
                assertFalse(reopened.processAtomically(Collections.singletonList(buy),now+1000).get(0).published);
                assertFalse(reopened.processAtomically(Collections.singletonList(
                    result(SignalScoringEngine.Direction.BUY,SignalScoringEngine.Status.BUY,now+600000)),now+600000).get(0).published);
                assertTrue(reopened.processAtomically(Collections.singletonList(
                    result(SignalScoringEngine.Direction.BUY,SignalScoringEngine.Status.BUY,now+1800000)),now+1800000).get(0).published);
            }
        } finally {context.deleteDatabase(name);}
    }

    @Test public void persistsEligibleAndRejectedDecisions() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "signal_decision_test.db";
        context.deleteDatabase(name);
        long now = 1800000000000L;
        try {
            SignalScoringEngine.Result buy = result(SignalScoringEngine.Direction.BUY, SignalScoringEngine.Status.BUY, now);
            SignalScoringEngine.Result sell = result(SignalScoringEngine.Direction.SELL, SignalScoringEngine.Status.WAIT, now);
            SignalFrequencyController controller = new SignalFrequencyController();
            java.util.List<SignalFrequencyController.Decision> decisions = controller.process(Arrays.asList(buy, sell), now);
            assertTrue(decisions.get(0).published);
            assertFalse(decisions.get(1).published);
            try (SignalDecisionStore store = new SignalDecisionStore(context, name)) {
                store.save(decisions);
            }
            try (SignalDecisionStore store = new SignalDecisionStore(context, name);
                 Cursor c = store.getReadableDatabase().rawQuery("SELECT direction,timeframe,score,quality,engine_status,eligible,reason,evaluated_at,decided_at,setup_key FROM decisions ORDER BY id", null)) {
                assertEquals(2, c.getCount());
                for (int i = 0; i < 2; i++) {
                    assertTrue(c.moveToNext());
                    assertEquals(i == 0 ? "BUY" : "SELL", c.getString(0));
                    assertEquals("M5", c.getString(1));
                    assertEquals(85, c.getInt(2));
                    assertEquals("HIGH_QUALITY", c.getString(3));
                    assertEquals(i == 0 ? "BUY" : "WAIT", c.getString(4));
                    assertEquals(i == 0 ? 1 : 0, c.getInt(5));
                    assertEquals(decisions.get(i).reason, c.getString(6));
                    assertEquals(now - 1, c.getLong(7));
                    assertEquals(now, c.getLong(8));
                    assertEquals(decisions.get(i).result.setupKey, c.getString(9));
                }
            }
        } finally { context.deleteDatabase(name); }
    }
    @Test public void restoresReadOnlyHistoryAfterRecreation() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "signal_history_restore_test.db";
        context.deleteDatabase(name);
        long now = 1800000000000L;
        try {
            try (SignalDecisionStore store = new SignalDecisionStore(context,name)) {
                assertTrue(store.recentHistory(20).contains("Belum ada riwayat"));
                store.save(new SignalFrequencyController().process(Arrays.asList(
                    result(SignalScoringEngine.Direction.BUY,SignalScoringEngine.Status.BUY,now),
                    result(SignalScoringEngine.Direction.SELL,SignalScoringEngine.Status.WAIT,now)),now));
            }
            try (SignalDecisionStore reopened = new SignalDecisionStore(context,name)) {
                String history = reopened.recentHistory(20);
                assertTrue(history.contains("HISTORIS, BUKAN SINYAL BARU"));
                assertTrue(history.contains("BUY | M5 | SCORE 85"));
                assertTrue(history.contains("SELL | M5 | SCORE 85"));
                assertTrue(history.contains("ELIGIBLE (HISTORIS)"));
                assertTrue(history.contains("BLOCKED"));
                assertTrue(history.indexOf("SELL |") < history.indexOf("BUY |"));
                assertFalse(reopened.recentHistory(1).contains("BUY |"));
                assertEquals(history,reopened.recentHistory(20));
                try (Cursor c = reopened.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM decisions",null)) {
                    assertTrue(c.moveToFirst());
                    assertEquals(2,c.getInt(0));
                }
            }
        } finally { context.deleteDatabase(name); }
    }
    @Test public void restoresDedupAndDirectionalCooldown() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "signal_dedup_restore_test.db";
        context.deleteDatabase(name);
        long now = 1800000000000L;
        try {
            SignalScoringEngine.Result buy = result(SignalScoringEngine.Direction.BUY,SignalScoringEngine.Status.BUY,now);
            SignalScoringEngine.Result rejected = result(SignalScoringEngine.Direction.SELL,SignalScoringEngine.Status.WAIT,now);
            try (SignalDecisionStore store = new SignalDecisionStore(context,name)) {
                store.save(new SignalFrequencyController().process(Arrays.asList(buy,rejected),now));
            }
            try (SignalDecisionStore store = new SignalDecisionStore(context,name)) {
                SignalFrequencyController restored = new SignalFrequencyController();
                store.restoreController(restored,now+60000);
                SignalFrequencyController.Decision duplicate = restored.process(Collections.singletonList(buy),now+60000).get(0);
                assertFalse(duplicate.published);
                assertTrue(duplicate.reason.contains("Deduplikasi"));
                long later = now+600000;
                SignalFrequencyController.Decision cooldown = restored.process(Collections.singletonList(
                    result(SignalScoringEngine.Direction.BUY,SignalScoringEngine.Status.BUY,later)),later).get(0);
                assertFalse(cooldown.published);
                assertTrue(cooldown.reason.contains("Cooldown"));
                assertTrue(restored.process(Collections.singletonList(
                    result(SignalScoringEngine.Direction.SELL,SignalScoringEngine.Status.SELL,later)),later).get(0).published);
                long expired = now+SignalFrequencyController.COOLDOWN_MS;
                assertTrue(restored.process(Collections.singletonList(
                    result(SignalScoringEngine.Direction.BUY,SignalScoringEngine.Status.BUY,expired)),expired).get(0).published);
            }
        } finally { context.deleteDatabase(name); }
    }
    @Test public void aggregatesObservedDaysAcrossWibMidnight() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "signal_daily_stats_test.db";
        context.deleteDatabase(name);
        java.util.Calendar day=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Jakarta"));
        day.clear(); day.set(2026,11,1,23,59,0);
        long before=day.getTimeInMillis(), after=before+120000L;
        try {
            try (SignalDecisionStore store=new SignalDecisionStore(context,name)) {
                assertTrue(store.dailyStatistics(after,3).contains("NOT ENOUGH DATA"));
                store.save(new SignalFrequencyController().process(Arrays.asList(
                    result(SignalScoringEngine.Direction.BUY,SignalScoringEngine.Status.BUY,before),
                    result(SignalScoringEngine.Direction.SELL,SignalScoringEngine.Status.WAIT,before)),before));
                store.save(new SignalFrequencyController().process(Arrays.asList(
                    result(SignalScoringEngine.Direction.BUY,SignalScoringEngine.Status.BUY,after),
                    result(SignalScoringEngine.Direction.SELL,SignalScoringEngine.Status.SELL,after)),after));
            }
            try (SignalDecisionStore store=new SignalDecisionStore(context,name)) {
                String report=store.dailyStatistics(after,3);
                assertTrue(report.contains("2026-11-30 | NO RECORDS"));
                assertTrue(report.contains("2026-12-01 | BUY 1 SELL 0 ELIGIBLE 1 BLOCKED 1 ROWS 2"));
                assertTrue(report.contains("2026-12-02 | BUY 1 SELL 1 ELIGIBLE 2 BLOCKED 0 ROWS 2"));
                assertTrue(report.contains("Rata-rata 1.50 | Median 1.50"));
                assertTrue(report.contains("Hari lengkap terverifikasi: 0"));
                assertEquals(report,store.dailyStatistics(after,3));
                // A recorded blocked-only day is zero eligible, not missing coverage.
                long next=after+86400000L;
                store.save(new SignalFrequencyController().process(Collections.singletonList(
                    result(SignalScoringEngine.Direction.BUY,SignalScoringEngine.Status.WAIT,next)),next));
                String withZero=store.dailyStatistics(next,4);
                assertTrue(withZero.contains("2026-11-30 | NO RECORDS — COVERAGE UNKNOWN"));
                assertTrue(withZero.contains("2026-12-03 | BUY 0 SELL 0 ELIGIBLE 0 BLOCKED 1 ROWS 1"));
                assertTrue(withZero.contains("Hari tercatat: 3/4 | Rata-rata 1.00 | Median 1.00"));
                assertTrue(withZero.contains("Hari lengkap terverifikasi: 0"));
                assertEquals(report,store.dailyStatistics(after,3));
            }
        } finally { context.deleteDatabase(name); }
    }
    @Test public void aggregatesDistributionsAndDstSessions() {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="signal_distribution_test.db";
        context.deleteDatabase(name);
        long winter=java.time.Instant.parse("2026-12-01T12:30:00Z").toEpochMilli();
        long summer=java.time.Instant.parse("2026-07-01T12:30:00Z").toEpochMilli();
        com.xauusdpro99.session.TradingSessionEngine engine=new com.xauusdpro99.session.TradingSessionEngine();
        assertEquals("London",SignalDecisionStore.sessionBucket(winter,engine));
        assertEquals("London+New York",SignalDecisionStore.sessionBucket(summer,engine));
        assertEquals("London",SignalDecisionStore.sessionBucket(java.time.Instant.parse("2026-12-01T12:59:59Z").toEpochMilli(),engine));
        assertEquals("London+New York",SignalDecisionStore.sessionBucket(java.time.Instant.parse("2026-12-01T13:00:00Z").toEpochMilli(),engine));
        assertEquals("New York",SignalDecisionStore.sessionBucket(java.time.Instant.parse("2026-12-01T17:00:00Z").toEpochMilli(),engine));
        assertEquals("London",SignalDecisionStore.sessionBucket(java.time.Instant.parse("2026-07-01T11:59:59Z").toEpochMilli(),engine));
        assertEquals("London+New York",SignalDecisionStore.sessionBucket(java.time.Instant.parse("2026-07-01T12:00:00Z").toEpochMilli(),engine));
        assertEquals("New York",SignalDecisionStore.sessionBucket(java.time.Instant.parse("2026-07-01T16:00:00Z").toEpochMilli(),engine));
        assertEquals("OUTSIDE INDICATIVE SESSIONS",SignalDecisionStore.sessionBucket(
            java.time.Instant.parse("2026-12-05T13:30:00Z").toEpochMilli(),engine));
        try {
            try(SignalDecisionStore store=new SignalDecisionStore(context,name)){
                store.save(new SignalFrequencyController().process(Arrays.asList(
                    result(SignalScoringEngine.Direction.BUY,SignalScoringEngine.Status.BUY,winter),
                    result(SignalScoringEngine.Direction.SELL,SignalScoringEngine.Status.WAIT,winter)),winter));
            }
            try(SignalDecisionStore store=new SignalDecisionStore(context,name)){
                String report=store.distributionStatistics(winter,7);
                assertTrue(report.contains("Baris tercatat: 2"));
                assertTrue(report.contains("M5 | BUY 1 SELL 0 BLOCKED 1"));
                assertTrue(report.contains("W1 | BUY 0 SELL 0 BLOCKED 0"));
                assertTrue(report.contains("HIGH_QUALITY | BUY 1 SELL 0 BLOCKED 1"));
                assertTrue(report.contains("London | BUY 1 SELL 0 BLOCKED 1"));
                assertTrue(report.contains("COVERAGE UNVERIFIED"));
                assertEquals(report,store.distributionStatistics(winter,7));
            }
        }finally{context.deleteDatabase(name);}
    }
    @Test public void aggregatesTwelveEligibleDecisionsWithoutClaimingCoverage() {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="signal_frequency_fixture_test.db";
        context.deleteDatabase(name);
        long start=java.time.Instant.parse("2026-12-01T01:00:00Z").toEpochMilli();
        try {
            try(SignalDecisionStore store=new SignalDecisionStore(context,name)){
                SignalFrequencyController controller=new SignalFrequencyController();
                for(int i=0;i<12;i++){
                    long now=start+i*3600000L;
                    SignalScoringEngine.Direction direction=i%2==0?SignalScoringEngine.Direction.BUY:SignalScoringEngine.Direction.SELL;
                    SignalScoringEngine.Status status=i%2==0?SignalScoringEngine.Status.BUY:SignalScoringEngine.Status.SELL;
                    store.save(controller.process(Collections.singletonList(result(direction,status,now)),now));
                }
            }
            try(SignalDecisionStore store=new SignalDecisionStore(context,name)){
                String report=store.dailyStatistics(start+12*3600000L,2);
                assertTrue(report.contains("2026-11-30 | NO RECORDS"));
                assertTrue(report.contains("2026-12-01 | BUY 6 SELL 6 ELIGIBLE 12 BLOCKED 0 ROWS 12"));
                assertTrue(report.contains("Rata-rata 12.00 | Median 12.00"));
                assertTrue(report.contains("Hari lengkap terverifikasi: 0"));
            }
        }finally{context.deleteDatabase(name);}
    }
    @Test public void auditsDecisionLedgerGrowthAndQueryCost() {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="signal_growth_audit_test.db";
        context.deleteDatabase(name);
        long start=java.time.Instant.parse("2026-12-01T00:00:00Z").toEpochMilli();
        final int rows=100000;
        long begin=android.os.SystemClock.elapsedRealtime();
        try {
            try(SignalDecisionStore store=new SignalDecisionStore(context,name)){
                for(int offset=0;offset<rows;offset+=1000){
                    java.util.List<SignalFrequencyController.Decision> batch=new java.util.ArrayList<>();
                    SignalFrequencyController controller=new SignalFrequencyController();
                    for(int i=offset;i<offset+1000;i++){
                        long now=start+i*1000L;
                        batch.addAll(controller.process(Collections.singletonList(
                            result(SignalScoringEngine.Direction.BUY,SignalScoringEngine.Status.WAIT,now)),now));
                    }
                    store.save(batch);
                }
            }
            long writeMs=android.os.SystemClock.elapsedRealtime()-begin;
            long size=context.getDatabasePath(name).length();
            try(SignalDecisionStore store=new SignalDecisionStore(context,name)){
                long now=start+rows*1000L;
                try(Cursor c=store.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM decisions",null)){
                    assertTrue(c.moveToFirst());assertEquals(rows,c.getInt(0));
                }
                long t=android.os.SystemClock.elapsedRealtime();
                String daily=store.dailyStatistics(now,7);
                long dailyMs=android.os.SystemClock.elapsedRealtime()-t;
                t=android.os.SystemClock.elapsedRealtime();
                String distribution=store.distributionStatistics(now,7);
                long distributionMs=android.os.SystemClock.elapsedRealtime()-t;
                t=android.os.SystemClock.elapsedRealtime();
                String history=store.recentHistory(20);
                long historyMs=android.os.SystemClock.elapsedRealtime()-t;
                assertTrue(distribution.contains("Baris tercatat: 100000"));
                assertTrue(daily.contains("Hari lengkap terverifikasi: 0"));
                assertEquals(20,history.split("SCORE 85",-1).length-1);
                android.util.Log.i("SignalGrowthAudit","rows="+rows+" bytes="+size+" writeMs="+writeMs+
                    " dailyMs="+dailyMs+" distributionMs="+distributionMs+" historyMs="+historyMs);
            }
        } finally {context.deleteDatabase(name);}
    }
    @Test public void reportsSharedLedgerCoverageExplicitly() {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="signal_scope_audit_test.db";
        context.deleteDatabase(name);
        try(SignalDecisionStore store=new SignalDecisionStore(context,name)){
            String report=store.dailyStatistics(System.currentTimeMillis(),7);
            assertTrue(report.contains("CAKUPAN: ledger bersama MainActivity dan Background Monitoring; histori lama foreground saja; cakupan per jalur belum diukur."));
            assertTrue(report.contains("Hari lengkap terverifikasi: 0"));
        }finally{context.deleteDatabase(name);}
    }
    private SignalScoringEngine.Result result(SignalScoringEngine.Direction d, SignalScoringEngine.Status st, long now) {
        return new SignalScoringEngine.Result(d,85,SignalScoringEngine.Quality.HIGH_QUALITY,st,
            Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),
            "Engulfing",d.name()+"|M5|Engulfing|"+(now-60000),2000,1990,2020,2,0.2,now-1);
    }
}
