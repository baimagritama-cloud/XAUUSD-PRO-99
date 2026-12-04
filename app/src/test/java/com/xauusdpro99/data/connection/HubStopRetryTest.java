package com.xauusdpro99.data.connection;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class HubStopRetryTest {
    @Test public void failuresRetainLeaseUntilSuccessfulStop() {
        ArrayDeque<Runnable> pending = new ArrayDeque<>();
        List<Long> delays = new ArrayList<>();
        AtomicInteger attempts = new AtomicInteger(), releases = new AtomicInteger(), failures = new AtomicInteger();
        HubStopRetry.attempt(() -> {
            if (attempts.incrementAndGet() <= 8) throw new IllegalStateException("test stop failure");
        }, releases::incrementAndGet, (task, delay) -> {
            pending.add(task); delays.add(delay);
        }, error -> failures.incrementAndGet(), 1000L);
        for (int i=0;i<8;i++) {
            assertEquals(0, releases.get());
            assertEquals(1, pending.size());
            pending.remove().run();
        }
        assertEquals(9, attempts.get());
        assertEquals(8, failures.get());
        assertEquals(1, releases.get());
        assertTrue(pending.isEmpty());
        assertEquals(Arrays.asList(1000L,2000L,4000L,8000L,16000L,32000L,60000L,60000L),delays);
    }
    @Test public void immediateSuccessDoesNotRetry() {
        AtomicInteger releases = new AtomicInteger();
        HubStopRetry.attempt(() -> {}, releases::incrementAndGet,
            (task, delay) -> fail("unexpected retry"), error -> fail("unexpected failure"), 1000L);
        assertEquals(1,releases.get());
    }
}
