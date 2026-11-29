package com.xauusdpro99.session;
import org.junit.Test;
import static org.junit.Assert.*;
import java.time.*;
public class SessionPreferencePolicyTest {
    @Test public void individualKeys(){
        assertEquals("session_sydney",SessionPreferencePolicy.keyFor("Sydney:2026"));
        assertEquals("session_tokyo",SessionPreferencePolicy.keyFor("Tokyo:2026"));
        assertEquals("session_london",SessionPreferencePolicy.keyFor("London:2026"));
        assertEquals("session_new_york",SessionPreferencePolicy.keyFor("New York:2026"));
        assertEquals("session_overlap",SessionPreferencePolicy.keyFor("London–New York:2026"));
    }
    @Test public void rejectsMalformed(){
        for(String id:new String[]{null,"","London",":x","Unknown:x","London–Unknown:x","London–London:x"})
            assertNull(SessionPreferencePolicy.keyFor(id));
    }
    @Test public void realScheduleIdsMap(){
        TradingSessionEngine engine=new TradingSessionEngine();
        Instant start=Instant.parse("2026-12-07T00:00:00Z");
        int count=0;
        for(int i=0;i<1440;i+=15)for(TradingSessionEngine.Alert a:engine.due(start.plusSeconds(i*60L),Duration.ZERO)){
            assertNotNull(a.id,SessionPreferencePolicy.keyFor(a.id));count++;
        }
        assertTrue(count>=24);
    }
}
