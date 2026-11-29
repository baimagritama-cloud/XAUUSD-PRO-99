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
    private void opens(String name,String utc){
        assertTrue(engine.due(Instant.parse(utc),Duration.ZERO).stream()
            .anyMatch(a->a.message.equals("Sesi "+name+" telah dibuka.")));
    }
    @Test public void sydneyDstTransitions(){
        opens("Sydney","2026-04-02T21:00:00Z");
        opens("Sydney","2026-04-05T22:00:00Z");
        opens("Sydney","2026-10-01T22:00:00Z");
        opens("Sydney","2026-10-04T21:00:00Z");
    }
    @Test public void newYorkDstTransitions(){
        opens("New York","2026-03-06T13:00:00Z");
        opens("New York","2026-03-09T12:00:00Z");
        opens("New York","2026-10-30T12:00:00Z");
        opens("New York","2026-11-02T13:00:00Z");
    }
    @Test public void tokyoNoDst(){
        opens("Tokyo","2026-03-09T00:00:00Z");
        opens("Tokyo","2026-11-02T00:00:00Z");
    }
    @Test public void londonNewYorkOverlapDuringDifferentDstDates(){
        opens("London–New York","2026-03-06T13:00:00Z");
        opens("London–New York","2026-03-09T12:00:00Z");
        opens("London–New York","2026-11-02T13:00:00Z");
    }
}
