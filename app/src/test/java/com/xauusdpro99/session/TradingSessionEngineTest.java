package com.xauusdpro99.session;
import java.time.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class TradingSessionEngineTest {
    private final TradingSessionEngine engine=new TradingSessionEngine();
    @Test public void londonDst(){
        assertTrue(engine.due(Instant.parse("2026-07-06T07:00:00Z"),Duration.ZERO).stream().anyMatch(a->a.message.equals("Sesi London telah dibuka.")));
        assertTrue(engine.due(Instant.parse("2026-12-07T08:00:00Z"),Duration.ZERO).stream().anyMatch(a->a.message.equals("Sesi London telah dibuka.")));
    }
    @Test public void closingWarning(){
        assertTrue(engine.due(Instant.parse("2026-12-07T16:30:00Z"),Duration.ZERO).stream().anyMatch(a->a.message.equals("Sesi London akan berakhir dalam 30 menit.")));
    }
    @Test public void weekend(){
        assertTrue(engine.due(Instant.parse("2026-12-05T08:00:00Z"),Duration.ZERO).isEmpty());
    }
}
