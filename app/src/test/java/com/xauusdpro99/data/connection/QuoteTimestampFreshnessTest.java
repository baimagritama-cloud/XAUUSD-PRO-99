package com.xauusdpro99.data.connection;
import org.junit.Test;
import static org.junit.Assert.*;
public class QuoteTimestampFreshnessTest {
    @Test public void boundedClockSkew() {
        long now=1800000000000L;
        assertTrue(QuoteTimestampFreshness.isFresh(now+1000,now));
        assertTrue(QuoteTimestampFreshness.isFresh(now+2000,now));
        assertFalse(QuoteTimestampFreshness.isFresh(now+2001,now));
        assertTrue(QuoteTimestampFreshness.isFresh(now-15000,now));
        assertFalse(QuoteTimestampFreshness.isFresh(now-15001,now));
        assertFalse(QuoteTimestampFreshness.isFresh(null,now));
        assertFalse(QuoteTimestampFreshness.isFresh(0L,now));
    }
    @Test public void providerAgeCorroboratesForwardSkewOnly(){
        long now=1800000000000L;
        assertTrue(QuoteTimestampFreshness.isFresh(now+5000,now,0d));
        assertFalse(QuoteTimestampFreshness.isFresh(now+5000,now,null));
        assertFalse(QuoteTimestampFreshness.isFresh(now+5000,now,16d));
        assertFalse(QuoteTimestampFreshness.isFresh(now+10001,now,0d));
        assertFalse(QuoteTimestampFreshness.isFresh(now-15001,now,0d));
        assertFalse(QuoteTimestampFreshness.isFresh(now,now,Double.NaN));
    }
}
