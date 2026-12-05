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
    private SignalScoringEngine.Result result(SignalScoringEngine.Direction d, SignalScoringEngine.Status st, long now) {
        return new SignalScoringEngine.Result(d,85,SignalScoringEngine.Quality.HIGH_QUALITY,st,
            Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),
            "Engulfing",d.name()+"|M5|Engulfing|"+(now-60000),2000,1990,2020,2,0.2,now-1);
    }
}
