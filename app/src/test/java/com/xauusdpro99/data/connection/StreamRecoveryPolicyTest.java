package com.xauusdpro99.data.connection;

import org.junit.Test;
import static org.junit.Assert.*;

public class StreamRecoveryPolicyTest {
    @Test public void stalePayloadsKeepTransportAliveWithoutDeclaringFreshness() {
        assertFalse(StreamRecoveryPolicy.reconnectForSilence(61_000,1_000,60_000,false,false));
        assertTrue(StreamRecoveryPolicy.probeDue(61_000,1_000,false,10_000));
    }
    @Test public void genuineSilenceRequiresThirtySecondsEvenWithoutFirstTick() {
        assertFalse(StreamRecoveryPolicy.reconnectForSilence(30_999,1_000,0,false,false));
        assertTrue(StreamRecoveryPolicy.reconnectForSilence(31_000,1_000,0,false,false));
        assertTrue(StreamRecoveryPolicy.reconnectForSilence(62_000,1_000,32_000,false,false));
    }
    @Test public void waitForInFlightProbeAndDoNotReconnectDuringProviderClosure() {
        assertFalse(StreamRecoveryPolicy.reconnectForSilence(90_000,1_000,1_000,false,true));
        assertFalse(StreamRecoveryPolicy.reconnectForSilence(90_000,1_000,1_000,true,false));
        assertTrue(StreamRecoveryPolicy.reconnectForSilence(90_000,1_000,1_000,false,false));
        assertFalse(StreamRecoveryPolicy.reconnectForSilence(90_000,0,0,false,false));
    }
    @Test public void earlyProbeAndBackoffAreBoundedOnMonotonicClock() {
        assertTrue(StreamRecoveryPolicy.probeDue(1_000,0,false,10_000));
        assertFalse(StreamRecoveryPolicy.probeDue(10_999,1_000,false,10_000));
        assertTrue(StreamRecoveryPolicy.probeDue(11_000,1_000,false,10_000));
        assertFalse(StreamRecoveryPolicy.probeDue(300_999,1_000,true,10_000));
        assertTrue(StreamRecoveryPolicy.probeDue(301_000,1_000,true,10_000));
        assertEquals(20_000,StreamRecoveryPolicy.nextProbeInterval(10_000,false));
        assertEquals(300_000,StreamRecoveryPolicy.nextProbeInterval(240_000,false));
        assertEquals(10_000,StreamRecoveryPolicy.nextProbeInterval(300_000,true));
    }
}
